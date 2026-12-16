package simulationControl;

import java.util.ArrayList;
import java.util.List;
import java.util.Vector;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import measurement.Measurements;
import network.Mesh;
import network.Pair;
import network.RequestGenerator;
import qkd.network.QKDMeshFactory;
import qkd.control.QKDControlPlane;
import qkd.metrics.QKDMetricsSnapshot;
import simulationControl.parsers.NetworkConfig;
import simulationControl.parsers.OthersConfig;
import simulationControl.parsers.PhysicalLayerConfig;
import simulationControl.parsers.SimulationConfig;
import simulationControl.parsers.SimulationRequest;
import simulationControl.parsers.TrafficConfig;
import simulationControl.resultManagers.ResultManager;
import simulator.Simulation;
import simulator.Simulator;

/**
 * Coordinates all load-point/replication executions.
 *
 * <p>Part 6 changes only mesh creation: when {@code network.qkd.enabled=true},
 * {@link QKDMeshFactory} creates a QKD-aware mesh whose runtime request
 * generators are {@code QKDRequestGenerator}s. Legacy scenarios still receive
 * the original {@link Mesh}.</p>
 */
public class SimulationManagement {

    private SimulationRequest simulationRequest;
    private List<List<Simulation>> simulations;
    private volatile int done;
    private volatile int failed;
    /** Parte 52: simulations stopped by a stop request (saved for the resume). */
    private volatile int stopped;
    /** Parte 52: save states of the last run (null = off). */
    private simulator.SaveStateStore saveStates;

    /** Parte 52: save states of the last run, or null. */
    public simulator.SaveStateStore getSaveStates() { return saveStates; }
    private int numOfSimulations;
    private List<List<Measurements>> mainMeasuremens;

    public interface SimulationProgressListener {
        void onSimulationProgressUpdate(double progress);
        void onSimulationFinished();
    }

    public List<List<Measurements>> getMainMeasuremens() {
        return mainMeasuremens;
    }

    /**
     * Parte 76: the simulations are created on demand, when a thread is about to run them, and released as soon as
     * they finish (only their results are kept). Before, the 105 to 150 simulations of a case were created at the
     * start, each with its own network and request generators, and all of them stayed in memory until the end: in a
     * network of 101 nodes (GigaCandanga, 37 410 generators per simulation) that took 1.4 GB before the first request,
     * and the 3 GB heap ran out. Each simulation keeps its own seeds, so the results do not change.
     */
    private Util util;
    private Mesh baseMesh;
    private final Object creationLock = new Object();
    private QKDMetricsSnapshot[][] qkdSnapshots;
    private qkd.metrics.BlockingDetailRecorder.Snapshot[][] blockingSnaps;
    private simulator.AlgorithmCostRecorder[][] costRecorders;
    private volatile boolean allQkd = true;
    private volatile boolean allBlocking = true;
    private volatile boolean anySpectrumUtilization = false;
    private java.io.File[][] slotBlockingParts;
    private java.io.File[][] channelSlotParts;
    private java.io.File[][] slotUtilizationParts;
    private int slotUtilizationSlots;

    public SimulationManagement(SimulationRequest simulationRequest) {
        this.simulationRequest = simulationRequest;
        this.util = newUtil(simulationRequest);
        this.baseMesh = createBaseMesh(simulationRequest, util);
        final SimulationConfig sc = simulationRequest.getSimulationConfig();
        this.simulations = new ArrayList<List<Simulation>>();
        for (int lp = 0; lp < sc.getLoadPoints(); lp++) {
            List<Simulation> row = new ArrayList<Simulation>();
            for (int rep = 0; rep < sc.getReplications(); rep++) row.add(null);
            simulations.add(row);
        }
        final int lps = sc.getLoadPoints(), reps = sc.getReplications();
        qkdSnapshots = new QKDMetricsSnapshot[lps][reps];
        blockingSnaps = new qkd.metrics.BlockingDetailRecorder.Snapshot[lps][reps];
        costRecorders = new simulator.AlgorithmCostRecorder[lps][reps];
        slotBlockingParts = new java.io.File[lps][reps];
        channelSlotParts = new java.io.File[lps][reps];
        slotUtilizationParts = new java.io.File[lps][reps];
        if (lps > 0 && reps > 0) {
            // the first simulation is created now, as before, because util.pairs comes from its network
            Simulation first = createSimulation(simulationRequest, util, baseMesh, 0, 0);
            simulations.get(0).set(0, first);
            util.pairs.addAll(first.getMesh().getPairList());
        }
        this.done = 0;
        this.numOfSimulations = 0;
        this.mainMeasuremens = new ArrayList<List<Measurements>>();

        for (List<Simulation> loadPoint : simulations) {
            List<Measurements> measurements = new ArrayList<Measurements>();
            mainMeasuremens.add(measurements);

            for (int i = 0; i < loadPoint.size(); i++) {
                measurements.add(null);
                numOfSimulations++;
            }
        }
    }

    public static List<List<Simulation>> createAllSimulations(
            SimulationRequest simulationRequest) {

        Util util = newUtil(simulationRequest);
        Mesh baseMesh = createBaseMesh(simulationRequest, util);
        SimulationConfig simulationConfig = simulationRequest.getSimulationConfig();

        List<List<Simulation>> simulations =
                new ArrayList<List<Simulation>>();

        for (int loadPoint = 0;
                loadPoint < simulationConfig.getLoadPoints();
                loadPoint++) {

            List<Simulation> replications = new ArrayList<Simulation>();

            for (int replication = 0;
                    replication < simulationConfig.getReplications();
                    replication++) {
                replications.add(createSimulation(simulationRequest, util, baseMesh, loadPoint, replication));
            }

            simulations.add(replications);
        }

        util.pairs.addAll(simulations.get(0).get(0).getMesh().getPairList());
        return simulations;
    }

    /** Parte 76: the Util shared by the simulations of a request. */
    private static Util newUtil(SimulationRequest simulationRequest) {
        Util util = new Util();
        String separator = System.getProperty("file.separator");
        util.projectPath = simulationRequest.getPath()
                + separator + simulationRequest.getName();
        return util;
    }

    /** Parte 76: the network used to compute the transmission ranges of the modulations (shared by all). */
    private static Mesh createBaseMesh(SimulationRequest simulationRequest, Util util) {
        System.out.println("Calculating the modulations transmission ranges");
        return QKDMeshFactory.create(
                simulationRequest.getNetworkConfig(),
                simulationRequest.getTrafficConfig(),
                simulationRequest.getPhysicalLayerConfig(),
                simulationRequest.getOthersConfig(),
                null,
                util,
                simulationRequest.getSimulationConfig());
    }

    /** Parte 76: one simulation (network, generators and tracer) of a load point and replication. */
    private static Simulation createSimulation(SimulationRequest simulationRequest, Util util, Mesh baseMesh,
            int loadPoint, int replication) {
        NetworkConfig networkConfig = simulationRequest.getNetworkConfig();
        SimulationConfig simulationConfig = simulationRequest.getSimulationConfig();
        TrafficConfig trafficConfig = simulationRequest.getTrafficConfig();
        PhysicalLayerConfig physicalLayerConfig =
                simulationRequest.getPhysicalLayerConfig();
        OthersConfig othersConfig = simulationRequest.getOthersConfig();

        Mesh mesh = QKDMeshFactory.create(
                networkConfig,
                trafficConfig,
                physicalLayerConfig,
                othersConfig,
                baseMesh.getModTrDistance(),
                util,
                simulationConfig,
                loadPoint,
                replication);

        incArrivedRate(mesh.getPairList(), loadPoint);

        Simulation simulation = new Simulation(
                simulationConfig,
                mesh,
                loadPoint,
                replication,
                util);
        // Parte 66: event trace for the simulation viewer (only the chosen load point and replication)
        final simulationControl.parsers.SimulationConfig.Trace trace = simulationConfig.getTrace();
        if (trace != null && trace.isEnabled() && trace.getLoadPoint() == loadPoint
                && trace.getReplication() == replication) {
            simulation.setTracer(new simulator.SimulationTracer(
                    new java.io.File(simulationRequest.getPath(), simulationRequest.getName()),
                    simulationRequest.getName(), loadPoint, replication,
                    trace.getFirstRequest(), trace.getMaxRequests(),
                    trace.isInternalAttempts(), trace.getMaxAttemptsPerRequest()));
        }
        return simulation;
    }

    /** Parte 76: the simulation of a load point and replication, created now if it does not exist yet. */
    private Simulation simulationFor(int loadPoint, int replication) {
        synchronized (simulations) {
            Simulation s = simulations.get(loadPoint).get(replication);
            if (s != null) return s;
        }
        Simulation created;
        synchronized (creationLock) {
            created = createSimulation(simulationRequest, util, baseMesh, loadPoint, replication);
        }
        synchronized (simulations) {
            simulations.get(loadPoint).set(replication, created);
        }
        return created;
    }

    private static void incArrivedRate(Vector<Pair> pairs, int mult) {
        for (Pair pair : pairs) {
            for (RequestGenerator generator : pair.getRequestGenerators()) {
                generator.incArrivedRate(mult);
            }
        }
    }

    public void startSimulations(
            final SimulationProgressListener simulationProgressListener) {

        final ExecutorService executor = Executors.newScheduledThreadPool(
                simulationRequest.getSimulationConfig().getThreads());
        done = 0;
        failed = 0;
        stopped = 0;
        // Parte 45: save states (simulation.saveState). Parte 52: on unless "enabled": false
        final simulator.SaveStateStore saveStates = simulator.SaveStateStore.forRequest(simulationRequest);
        this.saveStates = saveStates;
        final int loadPoints = simulations.size();
        final int replications = loadPoints == 0 ? 0 : simulations.get(0).size();
        if (saveStates != null) saveStates.begin(loadPoints, replications, simulationRequest.getSimulationConfig().getRequests());

        // Parte 54 (desempenho): with more than one thread, the simulations of the highest load points (the slowest)
        // are started first, so the last ones to finish are short and the threads are not left idle at the end of the
        // run. Each simulation is independent and keeps its own seed, so the results do not change. With one thread
        // the original order is kept.
        final List<Integer> order = new java.util.ArrayList<Integer>();
        for (int lp = 0; lp < loadPoints; lp++) order.add(lp);
        if (simulationRequest.getSimulationConfig().getThreads() > 1 && simulator.PerfChecks.ENABLED) {
            java.util.Collections.reverse(order);
        }
        for (final int lp : order) {
            for (int index = 0; index < replications; index++) {
                final int rep = index;
                final simulator.SaveStateStore.State state = saveStates == null ? null
                        : saveStates.load(lp, rep, util);
                if (state != null) {
                    synchronized (simulations) {
                        simulations.get(lp).set(rep, state.getSimulation());
                    }
                    System.out.println("Save state: carga " + state.getSimulation().getLoadPoint() + ", replicacao "
                            + state.getSimulation().getReplication() + (state.isFinished() ? " ja concluida"
                            : " retomada do ponto salvo"));
                }
                if (state != null && state.isFinished()) {
                    final Simulation finishedSim = state.getSimulation();
                    mainMeasuremens.get(finishedSim.getLoadPoint()).set(finishedSim.getReplication(),
                            finishedSim.getMeasurements());
                    retire(finishedSim); // Parte 76
                    synchronized (SimulationManagement.this) {
                        done++;
                    }
                    continue;
                }
                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        // Parte 52: a stop was requested before this simulation started: it is left for the resume
                        if (simulator.SaveStateStore.isStopRequested()) {
                            synchronized (SimulationManagement.this) {
                                stopped++;
                                done++;
                            }
                            return;
                        }
                        try {
                            final Simulation replication = simulationFor(lp, rep); // Parte 76: created on demand
                            Simulator simulator = new Simulator(replication);
                            simulator.setSaveStates(saveStates);

                            final long wall0 = System.nanoTime(); // Parte 45
                            mainMeasuremens
                                .get(replication.getLoadPoint())
                                .set(replication.getReplication(),
                                        state != null ? simulator.resume(state) : simulator.start());
                            if (replication.getCostRecorder() != null) {
                                replication.getCostRecorder().setWallNanos(System.nanoTime() - wall0);
                            }
                            if (replication.getTracer() != null) replication.getTracer().simulationFinished(); // Parte 66
                            retire(replication); // Parte 76

                            int finished;
                            synchronized (SimulationManagement.this) {
                                finished = ++done;
                            }
                            simulationProgressListener.onSimulationProgressUpdate(
                                    ((double) finished) / ((double) numOfSimulations));
                        } catch (simulator.SaveStateStore.Stopped st) {
                            synchronized (SimulationManagement.this) {
                                stopped++;
                                done++;
                            }
                        } catch (Throwable ex) {
                            ex.printStackTrace();
                            /*
                             * Count the failed replication so that the wait loop
                             * below terminates instead of hanging forever.
                             */
                            synchronized (SimulationManagement.this) {
                                failed++;
                                done++;
                            }
                        }
                    }
                });
            }
        }

        while (done < numOfSimulations) {
            try {
                Thread.sleep(200L);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }

        executor.shutdown();
        if (stopped > 0) {
            // Parte 52: stopped on request (launcher, Ctrl+C): the progress stays in savestate/, no results are
            // written and the process ends with exit code 3
            if (saveStates != null) saveStates.writeProgress("stopped");
            System.out.println("[snets] execucao interrompida: " + stopped + " de " + numOfSimulations
                    + " simulacoes paradas" + (saveStates != null ? "; progresso salvo em " + saveStates.getDir()
                    : " (save states desligados: nada foi salvo)"));
            System.out.println("[snets] rode o mesmo caso de novo para continuar de onde parou.");
            System.out.flush();
            simulator.SaveStateStore.markExitHandled();
            if (!Boolean.getBoolean("snets.noExitOnStop")) System.exit(simulator.SaveStateStore.EXIT_STOPPED);
            throw new simulator.SaveStateStore.Stopped(stopped + " of " + numOfSimulations + " simulations stopped");
        }
        if (failed > 0) {
            throw new IllegalStateException(failed + " of " + numOfSimulations
                    + " simulations failed; see the stack traces above. No results were saved.");
        }

        ResultManager resultManager = new ResultManager(mainMeasuremens);
        SimulationRequest.Result finalResult = resultManager.getResults();
        finalResult.qkdStatistics = buildQkdStatisticsCsv();
        finalResult.algorithmCost = buildAlgorithmCostCsv();
        finalResult.qkdMetrics = buildQkdMetricsCsv();
        finalResult.blockingDetails = buildBlockingDetailsCsv();
        finalResult.qkdChannelBlocking = buildChannelCsv(false);
        if (simulationRequest.getSimulationConfig().getActiveMetrics().SpectrumUtilization
                && simulationRequest.getSimulationConfig().getActiveMetrics().SlotUtilization) {
            finalResult.slotUtilization = buildSlotUtilizationCsv();
        }
        if (simulationRequest.getSimulationConfig().getActiveMetrics().BlockingProbability
                && simulationRequest.getSimulationConfig().getActiveMetrics().SlotBlocking) {
            finalResult.slotBlocking = buildSlotBlockingCsv();
            finalResult.qkdChannelSlotBlocking = buildChannelCsv(true);
        }
        blockingSnapshotsCache = null;
        simulationRequest.setResult(finalResult);
        // Parte 52: every simulation finished; the save states are deleted when the results are on disk
        if (saveStates != null) saveStates.caseFinished();
        simulationProgressListener.onSimulationFinished();
    }

    /**
     * Parte 76: a simulation finished (run now or read from a finished save state). Keeps what the result files need
     * (QKD metrics, blocking details, algorithm cost) and writes its rows of SlotBlocking, QKDChannelSlotBlocking and
     * SlotUtilization to temporary files, in the same format as before; then releases the simulation and its network.
     * The per-slot counters (links x cores x slots per cause) were the largest part of a finished simulation.
     */
    private void retire(Simulation sim) {
        final int lp = sim.getLoadPoint();
        final int rep = sim.getReplication();
        final SimulationConfig.Metrics active = simulationRequest.getSimulationConfig().getActiveMetrics();
        final Object cp = sim.getControlPlane();
        if (cp instanceof QKDControlPlane) {
            qkdSnapshots[lp][rep] = ((QKDControlPlane) cp).snapshotQkdMetrics(lp, rep);
        } else {
            allQkd = false;
        }
        costRecorders[lp][rep] = sim.getCostRecorder();
        qkd.metrics.BlockingDetailRecorder.Snapshot snap = null;
        if (cp instanceof QKDControlPlane) snap = ((QKDControlPlane) cp).snapshotBlockingDetails();
        else if (cp instanceof qkd.metrics.ObservedClassicalControlPlane) snap = ((qkd.metrics.ObservedClassicalControlPlane) cp).snapshotBlockingDetails();
        else allBlocking = false;
        if (snap != null) {
            if (active.BlockingProbability && active.SlotBlocking) {
                List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> one = oneHot(snap, lp, rep);
                slotBlockingParts[lp][rep] = part("SlotBlocking", qkd.metrics.BlockingDetailRecorder.toSlotCsv(one));
                channelSlotParts[lp][rep] = part("QKDChannelSlotBlocking", qkd.metrics.BlockingDetailRecorder.toChannelSlotCsv(one));
            }
            snap.slotAttempts = null;
            snap.slotBlocked.clear();
            snap.chSlotAttempts = null;
            snap.chSlotBlocked.clear();
            blockingSnaps[lp][rep] = snap;
        }
        final Measurements ms = sim.getMeasurements();
        if (ms != null) {
            if (active.SpectrumUtilization && active.SlotUtilization) {
                for (measurement.Measurement m : ms.getMetrics()) {
                    if (!(m instanceof measurement.SpectrumUtilization)) continue;
                    measurement.SpectrumUtilization su = (measurement.SpectrumUtilization) m;
                    anySpectrumUtilization = true;
                    synchronized (this) {
                        slotUtilizationSlots = Math.max(slotUtilizationSlots, su.getMaxSlotsByLinks());
                    }
                    StringBuilder sb = new StringBuilder();
                    su.appendSlotUtilizationRows(sb, su.getMaxSlotsByLinks());
                    slotUtilizationParts[lp][rep] = part("SlotUtilization", sb.length() == 0 ? null : sb.toString());
                    su.releaseSlotCounters();
                }
            }
            ms.releaseMesh();
        }
        synchronized (simulations) {
            simulations.get(lp).set(rep, null);
        }
    }

    /** Parte 76: a list with the shape of the run and only this simulation's snapshot (the rows keep lp and rep). */
    private List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> oneHot(qkd.metrics.BlockingDetailRecorder.Snapshot snap,
            int lp, int rep) {
        List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> one =
                new ArrayList<List<qkd.metrics.BlockingDetailRecorder.Snapshot>>(simulations.size());
        for (int l = 0; l < simulations.size(); l++) {
            List<qkd.metrics.BlockingDetailRecorder.Snapshot> row =
                    new ArrayList<qkd.metrics.BlockingDetailRecorder.Snapshot>(simulations.get(l).size());
            for (int r = 0; r < simulations.get(l).size(); r++) row.add(l == lp && r == rep ? snap : null);
            one.add(row);
        }
        return one;
    }

    /** Parte 76: writes one simulation's piece of a CSV to a temporary file (null when there is nothing). */
    private static java.io.File part(String name, String text) {
        if (text == null) return null;
        try {
            java.io.File f = java.io.File.createTempFile("snets-" + name + "-part-", ".csv");
            f.deleteOnExit();
            try (java.io.Writer w = new java.io.BufferedWriter(new java.io.OutputStreamWriter(
                    new java.io.FileOutputStream(f), java.nio.charset.StandardCharsets.UTF_8), 1 << 16)) {
                w.write(text);
            }
            return f;
        } catch (java.io.IOException e) {
            throw new IllegalStateException("cannot write a piece of " + name + ": " + e, e);
        }
    }

    /**
     * Parte 76: joins the pieces in load point and replication order into one spooled CSV (Parte 73). With
     * {@code header} null, the first piece keeps its header line and the others lose theirs.
     */
    private String joinParts(String name, final java.io.File[][] parts, final String header) {
        return CsvSpool.spool(name, new CsvSpool.Source() {
            @Override
            public boolean write(java.io.Writer w) throws java.io.IOException {
                boolean any = false;
                if (header != null) {
                    w.write(header);
                    any = true;
                }
                for (int lp = 0; lp < parts.length; lp++) {
                    for (int rep = 0; rep < parts[lp].length; rep++) {
                        java.io.File f = parts[lp][rep];
                        if (f == null) continue;
                        try (java.io.Reader in = new java.io.BufferedReader(new java.io.InputStreamReader(
                                new java.io.FileInputStream(f), java.nio.charset.StandardCharsets.UTF_8), 1 << 16)) {
                            boolean skip = header == null && any;
                            char[] buf = new char[1 << 16];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                int from = 0;
                                if (skip) {
                                    while (from < n && buf[from] != '\n') from++;
                                    if (from < n) {
                                        from++;
                                        skip = false;
                                    } else {
                                        continue;
                                    }
                                }
                                w.write(buf, from, n - from);
                            }
                        }
                        f.delete();
                        parts[lp][rep] = null;
                        any = true;
                    }
                }
                return any;
            }
        });
    }

    private interface QkdValue { double of(QKDMetricsSnapshot m); }

    /**
     * Part 27: SlotUtilization.csv. One row per load point, link, core and replication; the columns
     * 1..S are the fraction of the observations in which that slot was occupied (data and guard bands,
     * QChs and PIChs included), i.e. the time average sampled at each arrival, like SpectrumUtilization.
     */
    private String buildSlotUtilizationCsv() {
        // Parte 76: the rows of each simulation were written to a piece when it finished
        if (!anySpectrumUtilization) return null;
        StringBuilder sb = new StringBuilder();
        sb.append("Metrics,LoadPoint,Link,Core,Replication");
        for (int s = 1; s <= slotUtilizationSlots; s++) sb.append(',').append(s);
        sb.append('\n');
        return joinParts("SlotUtilization", slotUtilizationParts, sb.toString());
    }

    /**
     * Parte 73: a CSV of BlockingDetailRecorder written one load point and replication at a time to a temporary file.
     * Each call gets the snapshots with every other position set to null (same indices), so the rows keep their
     * LoadPoint and Replication; the header of the pieces after the first is dropped.
     */
    private static String spoolPerSimulation(String name, final List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> snaps,
            final boolean channel) {
        return CsvSpool.spool(name, new CsvSpool.Source() {
            @Override
            public boolean write(java.io.Writer w) throws java.io.IOException {
                boolean header = false;
                for (int lp = 0; lp < snaps.size(); lp++) {
                    for (int rep = 0; rep < snaps.get(lp).size(); rep++) {
                        if (snaps.get(lp).get(rep) == null) continue;
                        List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> one =
                                new ArrayList<List<qkd.metrics.BlockingDetailRecorder.Snapshot>>(snaps.size());
                        for (int l = 0; l < snaps.size(); l++) {
                            List<qkd.metrics.BlockingDetailRecorder.Snapshot> row =
                                    new ArrayList<qkd.metrics.BlockingDetailRecorder.Snapshot>(snaps.get(l).size());
                            for (int r = 0; r < snaps.get(l).size(); r++) row.add(l == lp && r == rep ? snaps.get(l).get(r) : null);
                            one.add(row);
                        }
                        String part = channel ? qkd.metrics.BlockingDetailRecorder.toChannelSlotCsv(one)
                                : qkd.metrics.BlockingDetailRecorder.toSlotCsv(one);
                        if (part == null) continue;
                        if (header) {
                            int nl = part.indexOf('\n');
                            w.write(part, nl + 1, part.length() - nl - 1);
                        } else {
                            w.write(part);
                            header = true;
                        }
                    }
                }
                return header;
            }
        });
    }

    /** Part 25: BlockingDetails.csv (observation-only counters of the control plane). */
    private String buildBlockingDetailsCsv() {
        List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> snaps = blockingSnapshots();
        if (snaps == null) return null;
        try {
            return qkd.metrics.BlockingDetailRecorder.toCsv(snaps);
        } catch (RuntimeException e) {
            e.printStackTrace();
            return null;
        }
    }

    /** Parte 39: QKDChannelBlocking.csv / QKDChannelSlotBlocking.csv (channel that failed in the protected requests). */
    private String buildChannelCsv(boolean slots) {
        List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> snaps = blockingSnapshots();
        if (snaps == null) return null;
        try {
            return slots ? joinParts("QKDChannelSlotBlocking", channelSlotParts, null) // Parte 76: pieces
                    : qkd.metrics.BlockingDetailRecorder.toChannelCsv(snaps);
        } catch (RuntimeException e) {
            e.printStackTrace();
            return null;
        }
    }

    /** Part 29: SlotBlocking.csv (where in the spectrum the requests were tried and blocked). */
    private String buildSlotBlockingCsv() {
        List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> snaps = blockingSnapshots();
        if (snaps == null) return null;
        try {
            return joinParts("SlotBlocking", slotBlockingParts, null); // Parte 76: pieces written at the end of each simulation
        } catch (RuntimeException e) {
            e.printStackTrace();
            return null;
        }
    }

    private List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> blockingSnapshotsCache;

    private List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> blockingSnapshots() {
        if (blockingSnapshotsCache != null) return blockingSnapshotsCache;
        // Parte 76: the snapshots were taken when each simulation finished (without the per-slot counters)
        if (!allBlocking) return null;
        List<List<qkd.metrics.BlockingDetailRecorder.Snapshot>> snaps =
                new ArrayList<List<qkd.metrics.BlockingDetailRecorder.Snapshot>>();
        for (int lp = 0; lp < blockingSnaps.length; lp++) {
            List<qkd.metrics.BlockingDetailRecorder.Snapshot> row =
                    new ArrayList<qkd.metrics.BlockingDetailRecorder.Snapshot>();
            for (int rep = 0; rep < blockingSnaps[lp].length; rep++) row.add(blockingSnaps[lp][rep]);
            snaps.add(row);
        }
        blockingSnapshotsCache = snaps;
        return snaps;
    }

    private static double ratio(double a, double b) { return b > 0 ? a / b : Double.NaN; }

    private static double sumEquip(QKDMetricsSnapshot m, int k) {
        double t = 0;
        for (double[] v : m.qEquipment.values()) t += v[k];
        return t;
    }

    /**
     * Part 23: QKD metrics in the standard SNetS layout
     * (Metrics,LoadPoint,src,dest, ,rep0..repN), one row per metric and load
     * point, so they can be averaged/plotted like the classical CSVs.
     */
    private String buildQkdMetricsCsv() {
        List<List<QKDMetricsSnapshot>> snaps = new ArrayList<List<QKDMetricsSnapshot>>();
        int reps = 0;
        if (!allQkd) return null; // Parte 76: snapshots taken when each simulation finished
        for (int lp = 0; lp < qkdSnapshots.length; lp++) {
            List<QKDMetricsSnapshot> row = new ArrayList<QKDMetricsSnapshot>();
            for (int rep = 0; rep < qkdSnapshots[lp].length; rep++) row.add(qkdSnapshots[lp][rep]);
            reps = Math.max(reps, row.size());
            snaps.add(row);
        }
        if (snaps.isEmpty() || reps == 0) return null;
        java.util.LinkedHashMap<String, QkdValue> metrics = new java.util.LinkedHashMap<String, QkdValue>();
        metrics.put("QKD blocking probability", m -> ratio(m.rejected, m.protectedAttempts));
        metrics.put("QKD blocking probability by classical resources", m -> ratio(m.blockedClassical, m.protectedAttempts));
        metrics.put("QKD blocking probability by QCh spectrum", m -> ratio(m.blockedSpectrum, m.protectedAttempts));
        metrics.put("QKD blocking probability by SKR", m -> ratio(m.blockedSkr, m.protectedAttempts));
        metrics.put("QKD blocking probability by PICh", m -> ratio(m.blockedPich, m.protectedAttempts));
        metrics.put("QKD blocking probability by lack of QTx/QRx", m -> ratio(m.blockedQtrx, m.protectedAttempts));
        metrics.put("QKD blocking probability by other", m -> ratio(m.blockedOther, m.protectedAttempts));
        metrics.put("QKD acceptance ratio", m -> ratio(m.accepted, m.protectedAttempts));
        metrics.put("Fraction of QKD-protected requests", m -> ratio(m.protectedAttempts, m.totalRequestAttempts));
        metrics.put("Classical candidates rejected to protect QKD (per request)", m -> ratio(m.classicalRejectionsByQkdImpact, m.totalRequestAttempts));
        metrics.put("Alternative QKD route ratio", m -> ratio(m.alternativeRouteAccepted, m.accepted));
        metrics.put("Mean admission SKR (Mbit/s)", m -> m.accepted > 0 ? m.meanAdmissionRawSkrMbps : Double.NaN);
        metrics.put("Minimum admission SKR (Mbit/s)", m -> m.accepted > 0 ? m.minimumAdmissionRawSkrMbps : Double.NaN);
        metrics.put("Mean admission QBER", m -> m.accepted > 0 ? m.meanAdmissionQber : Double.NaN);
        metrics.put("Maximum admission QBER", m -> m.accepted > 0 ? m.maximumAdmissionQber : Double.NaN);
        if (snaps.get(0).get(0).multiband) { // Parte 44: only with qkdPhysicalLayer.multiband
            metrics.put("Mean admission SpRS background probability", m -> m.accepted > 0 ? m.meanAdmissionRamanProbability : Double.NaN);
            metrics.put("Maximum admission SpRS background probability", m -> m.accepted > 0 ? m.maximumAdmissionRamanProbability : Double.NaN);
            metrics.put("Maximum admission SpRS power (W)", m -> m.accepted > 0 ? m.maximumAdmissionRamanPowerW : Double.NaN);
        }
        if (snaps.get(0).get(0).nli) { // Parte 45: only with multiband.nliModel = gn
            metrics.put("Mean admission NLI background probability", m -> m.accepted > 0 ? m.meanAdmissionNliProbability : Double.NaN);
            metrics.put("Maximum admission NLI background probability", m -> m.accepted > 0 ? m.maximumAdmissionNliProbability : Double.NaN);
        }
        metrics.put("Mean key demand (Mbit/s)", m -> m.accepted > 0 ? m.totalDemandMbps / m.accepted : Double.NaN);
        metrics.put("Mean active QChs", m -> m.meanActiveQchs);
        metrics.put("Mean active Q-TRx pairs", m -> m.meanActiveQTrxPairs);
        metrics.put("Mean active QKD sessions", m -> m.meanActiveSessions);
        metrics.put("Peak active QChs", m -> m.peakActiveQchs);
        metrics.put("Peak Q-TRx pairs", m -> m.peakQTrxPairs);
        metrics.put("Mean Q-TRx pairs per admitted session", m -> m.meanQTrxPerSession);
        metrics.put("Mean hops per admitted session", m -> m.meanHopsPerSession);
        metrics.put("Mean QKD route length (km)", m -> m.meanRouteKmPerSession);
        metrics.put("Planned trusted nodes", m -> m.plannedTrustedNodes);
        metrics.put("Planned QKD spans (directed links)", m -> m.plannedQkdSpans);
        metrics.put("QTND (km)", m -> m.qtndKm);
        // Part 26: shared PIChs (pichMode = segment) and QTx/QRx totals
        metrics.put("Mean open PIChs", m -> m.meanOpenPichs);
        metrics.put("Peak open PIChs", m -> m.peakOpenPichs < 0 ? Double.NaN : m.peakOpenPichs);
        if (snaps.get(0).get(0).pichPhysical) { // Parte 65: PICh as a classical channel
            metrics.put("PIChs opened", m -> m.pichOpened);
            metrics.put("Mean slots per PICh opened", m -> m.pichMeanSlots);
            metrics.put("PICh failures by spectrum", m -> m.pichFailSpectrum);
            metrics.put("PICh failures by QoT of the PICh", m -> m.pichFailQot);
            metrics.put("PICh failures by interference on classical channels", m -> m.pichFailClassical);
            metrics.put("PICh failures by interference on QChs", m -> m.pichFailQkd);
            metrics.put("Mean slots per open PICh", m -> m.pichMeanOpenSlots);
            java.util.TreeSet<String> pmods = new java.util.TreeSet<String>();
            for (List<QKDMetricsSnapshot> row : snaps) for (QKDMetricsSnapshot m : row) pmods.addAll(m.pichOpenByModulation.keySet());
            for (final String mod : pmods) {
                metrics.put("Mean open PIChs with " + mod, m -> {
                    Double v = m.pichOpenByModulation.get(mod);
                    return v == null ? 0.0 : v.doubleValue();
                });
            }
        }
        metrics.put("Mean QTx in use (network)", m -> sumEquip(m, 0));
        metrics.put("Mean QRx in use (network)", m -> sumEquip(m, 1));

        StringBuilder sb = new StringBuilder("Metrics,LoadPoint,src,dest, ");
        for (int r = 0; r < reps; r++) sb.append(",rep").append(r);
        sb.append('\n');
        for (java.util.Map.Entry<String, QkdValue> e : metrics.entrySet()) {
            for (int lp = 0; lp < snaps.size(); lp++) {
                sb.append(e.getKey()).append(',').append(lp).append(",all,all, ");
                for (QKDMetricsSnapshot m : snaps.get(lp)) sb.append(',').append(e.getValue().of(m));
                sb.append('\n');
            }
        }
        sb.append('\n');
        // Part 26: QTx/QRx per QKD node (network nodes and in-line trusted nodes)
        java.util.TreeSet<String> qnodes = new java.util.TreeSet<String>();
        for (List<QKDMetricsSnapshot> row : snaps) for (QKDMetricsSnapshot m : row) qnodes.addAll(m.qEquipment.keySet());
        String[] eqNames = {"Mean QTx in use per node", "Mean QRx in use per node", "Peak QTx in use per node", "Peak QRx in use per node"};
        for (int k = 0; k < eqNames.length; k++) {
            for (String node : qnodes) {
                for (int lp = 0; lp < snaps.size(); lp++) {
                    sb.append(eqNames[k]).append(',').append(lp).append(',').append(node).append(",all, ");
                    for (QKDMetricsSnapshot m : snaps.get(lp)) {
                        double[] v = m.qEquipment.get(node);
                        sb.append(',').append(v == null ? 0.0 : v[k]);
                    }
                    sb.append('\n');
                }
            }
        }
        // per pair (only pairs with QKD-protected attempts)
        java.util.TreeSet<String> pairs = new java.util.TreeSet<String>();
        for (List<QKDMetricsSnapshot> row : snaps) for (QKDMetricsSnapshot m : row) pairs.addAll(m.perPair.keySet());
        for (String pair : pairs) {
            String[] sd = pair.split("\\|", 2);
            for (int lp = 0; lp < snaps.size(); lp++) {
                sb.append("QKD blocking probability per pair,").append(lp).append(',').append(sd[0]).append(',').append(sd.length > 1 ? sd[1] : "").append(", ");
                for (QKDMetricsSnapshot m : snaps.get(lp)) {
                    long[] v = m.perPair.get(pair);
                    sb.append(',').append(v == null ? Double.NaN : ratio(v[1], v[0]));
                }
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    /** Parte 45: AlgorithmCost.csv (activeMetrics.AlgorithmCost), or null when the metric is off. */
    private String buildAlgorithmCostCsv() {
        StringBuilder sb = new StringBuilder(simulator.AlgorithmCostRecorder.header());
        boolean any = false;
        long requests = simulationRequest.getSimulationConfig().getRequests();
        for (int lp = 0; lp < costRecorders.length; lp++) { // Parte 76
            for (int rep = 0; rep < costRecorders[lp].length; rep++) {
                if (costRecorders[lp][rep] == null) continue;
                any = true;
                sb.append(costRecorders[lp][rep].rows(lp, rep, requests));
            }
        }
        return any ? sb.toString() : null;
    }

    private String buildQkdStatisticsCsv() {
        boolean anyQkd = false;
        StringBuilder sb = new StringBuilder();
        sb.append("LoadPoint,Replication,TotalRequestAttempts,ProtectedAttempts,Accepted,Rejected,Released,"
                + "ExistingSessionImpactChecks,ClassicalRejectionsByQKDImpact,ActiveRefreshes,"
                + "PrecommitAdmissionChecks,PrecommitAdmissionRejections,"
                + "ActivatedQChs,DeactivatedQChs,TDMReuses,CapacityFailures,PeakActiveQChs,PeakQTRxPairs,"
                + "AcceptedDemand_Mbps,MeanAdmissionRawSKR_Mbps,MinimumAdmissionRawSKR_Mbps,"
                + "MeanAdmissionQBER,MaximumAdmissionQBER,MaximumAdmissionPXT_W,"
                + "QKDAcceptanceRatio,QKDBlockingProbability,MeanActiveQChs,MeanActiveQTRxPairs,"
                + "MeanActiveQKDSessions,QTND_km,WarmupArrivals\n");
        for (int lp = 0; lp < qkdSnapshots.length; lp++) { // Parte 76
            for (int rep = 0; rep < qkdSnapshots[lp].length; rep++) {
                if (qkdSnapshots[lp][rep] == null) continue;
                anyQkd = true;
                QKDMetricsSnapshot m = qkdSnapshots[lp][rep];
                sb.append(m.loadPoint).append(',').append(m.replication).append(',')
                  .append(m.totalRequestAttempts).append(',').append(m.protectedAttempts).append(',').append(m.accepted).append(',')
                  .append(m.rejected).append(',').append(m.released).append(',')
                  .append(m.existingSessionImpactChecks).append(',')
                  .append(m.classicalRejectionsByQkdImpact).append(',').append(m.activeRefreshes).append(',')
                  .append(m.precommitAdmissionChecks).append(',').append(m.precommitAdmissionRejections).append(',')
                  .append(m.activatedQchs).append(',').append(m.deactivatedQchs).append(',')
                  .append(m.tdmReuses).append(',').append(m.capacityFailures).append(',')
                  .append(m.peakActiveQchs).append(',').append(m.peakQTrxPairs).append(',')
                  .append(m.totalDemandMbps).append(',').append(m.meanAdmissionRawSkrMbps).append(',')
                  .append(m.minimumAdmissionRawSkrMbps).append(',').append(m.meanAdmissionQber).append(',')
                  .append(m.maximumAdmissionQber).append(',').append(m.maximumAdmissionPxtW).append(',')
                  .append(m.acceptanceRatio).append(',').append(m.blockingProbability).append(',')
                  .append(m.meanActiveQchs).append(',').append(m.meanActiveQTrxPairs).append(',')
                  .append(m.meanActiveSessions).append(',').append(m.qtndKm).append(',')
                  .append(m.warmupArrivals).append('\n');
            }
        }
        return anyQkd ? sb.toString() : null;
    }
}
