package simulator;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import simulationControl.parsers.SimulationRequest;
import simulator.eventListeners.ArriveRequestForConexionListener;

/**
 * Parte 45: save states of an experiment (option {@code simulation.saveState}).
 *
 * <pre>
 * "saveState": { "enabled": true, "intervalMinutes": 10 }
 * </pre>
 *
 * <p>Every simulation (load point x replication) writes {@code <caso>/savestate/lp<L>_rep<R>.state} every
 * {@code intervalMinutes} of execution and once more when it finishes. A state is the whole simulation (mesh,
 * spectrum, active circuits, QKD sessions, random generators, measurements) plus the pending events, written with
 * Java serialization (gzip) between two events. When the same case is run again:</p>
 * <ul>
 *   <li>a finished state is loaded and the simulation is not run again (its results are reused);</li>
 *   <li>an unfinished state is loaded and the simulation continues from the saved event;</li>
 *   <li>a state written with other input files (network, traffic, physical layers, others or simulation, except
 *       {@code threads} and {@code saveState}) is ignored, because the hash of the inputs is stored with it.</li>
 * </ul>
 * <p>The random generators, the event list and the counters are restored exactly, so a resumed experiment gives the
 * same results as an uninterrupted one (checked by the regression test). The cost metric (AlgorithmCost) only
 * counts the part run after the last resume.</p>
 *
 * <p>Parte 52:</p>
 * <ul>
 *   <li>save states are on by default (no {@code saveState} block = on, every 10 min); {@code "enabled": false}
 *       turns them off;</li>
 *   <li>stop on request: the file {@code savestate/STOP} (written by the launcher when "Cancelar" is pressed),
 *       Ctrl+C or closing the console make every simulation save its state between two events and stop; the
 *       process ends with exit code 3 and writes no results. A power cut cannot be caught: the last periodic save
 *       is kept;</li>
 *   <li>{@code savestate/progresso.json} tells the launcher what is saved (finished, partial or pending
 *       simulations, requests already processed);</li>
 *   <li>the inputs hash also covers the simulator jar, so a state of another build is not resumed;</li>
 *   <li>when the whole case finishes and the results are written, the folder {@code savestate} is deleted
 *       ({@code "keepAfterFinish": true} keeps it).</li>
 * </ul>
 */
public final class SaveStateStore {

    /** Folder of the states inside the case folder. */
    public static final String FOLDER = "savestate";
    /** Parte 52: progress summary read by the launcher. */
    public static final String PROGRESS_FILE = "progresso.json";
    /** Parte 52: stop request written by the launcher. */
    public static final String STOP_FILE = "STOP";
    /** Parte 52: exit code of a run stopped on request (the progress is saved). */
    public static final int EXIT_STOPPED = 3;

    // ------------------------------------------------------------------ Parte 52: stop on request

    /** Thrown between two events when a stop was requested (after the state is saved). */
    public static final class Stopped extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public Stopped() {
            super("stop requested");
        }

        public Stopped(String msg) {
            super(msg);
        }
    }

    private static volatile boolean stopRequested;
    private static volatile boolean exitHandled;
    private static final AtomicInteger ACTIVE = new AtomicInteger();
    private static volatile SaveStateStore current;
    private static boolean hookInstalled;

    public static boolean isStopRequested() {
        return stopRequested;
    }

    /** Asks every running simulation to save and stop between two events. */
    public static void requestStop(String why) {
        if (!stopRequested) {
            stopRequested = true;
            System.out.println("[snets] parada solicitada (" + why + "): gravando o estado das simulacoes...");
            System.out.flush();
        }
    }

    /** The process is ending on its own terms (results written, or the stop already handled). */
    public static void markExitHandled() {
        exitHandled = true;
    }

    static void enter() {
        ACTIVE.incrementAndGet();
    }

    static void leave() {
        ACTIVE.decrementAndGet();
    }

    private static synchronized void installHook() {
        if (hookInstalled) return;
        hookInstalled = true;
        // Ctrl+C, closing the console window, a normal kill: save and stop the running simulations (a few seconds)
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                if (exitHandled || ACTIVE.get() == 0) return;
                requestStop("encerramento do processo");
                final long limit = System.currentTimeMillis() + 25000L;
                while (ACTIVE.get() > 0 && System.currentTimeMillis() < limit) {
                    try {
                        Thread.sleep(100L);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                final SaveStateStore s = current;
                if (s != null) s.writeProgress("stopped");
            }
        }, "snets-savestate-hook"));
    }

    private void startWatcher() {
        final File stop = new File(dir, STOP_FILE);
        if (stop.isFile() && !stop.delete()) {
            System.out.println("Nao foi possivel apagar " + stop + " (pedido de parada antigo)");
        }
        final Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                while (!stopRequested) {
                    if (stop.isFile()) {
                        requestStop("pedido do launcher");
                        return;
                    }
                    try {
                        Thread.sleep(500L);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, "snets-savestate-stop");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ Parte 52: progress summary

    private final Map<String, Map<String, Object>> progress = new TreeMap<String, Map<String, Object>>();
    private int totalSimulations;
    private double requestsPerSimulation;
    private final Map<String, Object> inputFiles = new LinkedHashMap<String, Object>();
    private boolean keepAfterFinish;
    private long startedAt;

    private static String key(int loadPoint, int replication) {
        return "lp" + loadPoint + "_rep" + replication;
    }

    /** Called before the simulations start: every simulation is pending until a state is loaded or saved. */
    public synchronized void begin(List<List<Simulation>> simulations, double requests) {
        final int loadPoints = simulations.size();
        final int replications = loadPoints == 0 ? 0 : simulations.get(0).size();
        begin(loadPoints, replications, requests);
    }

    /**
     * Parte 76: the same, from the numbers of load points and replications (the simulations are created on demand,
     * so they do not exist yet when the run begins).
     */
    public synchronized void begin(int loadPoints, int replications, double requests) {
        totalSimulations = 0;
        for (int lp = 0; lp < loadPoints; lp++) {
            for (int rep = 0; rep < replications; rep++) {
                totalSimulations++;
                final String k = key(lp, rep);
                if (!progress.containsKey(k)) {
                    final Map<String, Object> e = new LinkedHashMap<String, Object>();
                    e.put("loadPoint", lp);
                    e.put("replication", rep);
                    e.put("state", "pending");
                    e.put("requests", 0.0);
                    progress.put(k, e);
                }
            }
        }
        requestsPerSimulation = requests;
        startedAt = System.currentTimeMillis();
        current = this;
        installHook();
        startWatcher();
        writeProgress("running");
    }

    private synchronized void record(int loadPoint, int replication, boolean finished, double requests) {
        final Map<String, Object> e = new LinkedHashMap<String, Object>();
        e.put("loadPoint", loadPoint);
        e.put("replication", replication);
        e.put("state", finished ? "finished" : "partial");
        e.put("requests", requests);
        e.put("savedAt", System.currentTimeMillis());
        progress.put(key(loadPoint, replication), e);
    }

    /** Writes savestate/progresso.json (status: running, stopped or finished). */
    public synchronized void writeProgress(String status) {
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            int finished = 0, partial = 0;
            double reqs = 0.0;
            for (Map<String, Object> e : progress.values()) {
                final Object st = e.get("state");
                if ("finished".equals(st)) finished++;
                else if ("partial".equals(st)) partial++;
                final Object r = e.get("requests");
                if (r instanceof Number) reqs += "finished".equals(st) ? requestsPerSimulation : ((Number) r).doubleValue();
            }
            final Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("version", 1);
            m.put("status", status);
            m.put("updated", System.currentTimeMillis());
            m.put("started", startedAt);
            m.put("totalSimulations", totalSimulations);
            m.put("finishedSimulations", finished);
            m.put("partialSimulations", partial);
            m.put("requestsPerSimulation", requestsPerSimulation);
            m.put("fraction", totalSimulations > 0 && requestsPerSimulation > 0
                    ? Math.min(1.0, reqs / (totalSimulations * requestsPerSimulation)) : 0.0);
            m.put("intervalMinutes", intervalNanos / 60e9);
            m.put("inputHash", inputHash);
            m.put("simulatorJar", simulatorJarName());
            m.put("simulatorBuild", simulatorBuild().length() > 12 ? simulatorBuild().substring(0, 12) : simulatorBuild());
            m.put("inputFiles", inputFiles);
            m.put("simulations", new java.util.ArrayList<Object>(progress.values()));
            final File tmp = new File(dir, PROGRESS_FILE + ".tmp");
            Files.write(tmp.toPath(), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(m)
                    .getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), new File(dir, PROGRESS_FILE).toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable e) {
            System.out.println("Nao foi possivel gravar " + PROGRESS_FILE + ": " + e);
        }
    }

    private volatile boolean caseFinished;

    /**
     * Every simulation of the case finished. The results are written by Main after this call, so the states are
     * deleted when the process ends, and only if the result files were written during this run.
     */
    public void caseFinished() {
        caseFinished = true;
        exitHandled = true;
        writeProgress("finished");
        final SaveStateStore self = this;
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                final File caseDir = dir.getParentFile();
                final File[] res = caseDir == null ? null : caseDir.listFiles();
                boolean written = false;
                if (res != null) {
                    for (File f : res) {
                        if (f.isFile() && (f.getName().endsWith("_BlockingProbability.csv") || f.getName().endsWith("_BlockingProbability.csv.gz")) && f.lastModified() >= startedAt - 2000L) written = true; // Parte 80: .csv.gz
                    }
                }
                if (written) self.finishCase();
            }
        }, "snets-savestate-clean"));
    }

    /** The case finished and its results are written: the states are deleted (or kept, keepAfterFinish). */
    public synchronized void finishCase() {
        exitHandled = true;
        if (keepAfterFinish) {
            writeProgress("finished");
            return;
        }
        final File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && !f.delete()) System.out.println("Nao foi possivel apagar " + f);
            }
        }
        if (dir.isDirectory() && !dir.delete()) System.out.println("Nao foi possivel apagar " + dir);
    }

    public File getDir() {
        return dir;
    }

    /** Contents of one state file. */
    public static final class State implements Serializable {
        private static final long serialVersionUID = 1L;
        String inputHash;
        boolean finished;
        int circuitCounter;
        Simulation simulation;
        EventMachine eventMachine;
        ArriveRequestForConexionListener arriveListener;

        public boolean isFinished() { return finished; }

        public Simulation getSimulation() { return simulation; }
    }

    /**
     * Stands for the {@link simulationControl.Util} shared by all simulations of the experiment. That object holds
     * the pairs of the mesh of simulation (0, 0), so writing it would copy another simulation into every state and,
     * with several threads, read sets that the other simulation is changing (ConcurrentModificationException). It is
     * written as this marker and read back as the live object of the current run.
     */
    private static final class SharedUtil implements Serializable {
        private static final long serialVersionUID = 1L;
    }

    private final File dir;
    private final String inputHash;
    /**
     * Parte 73: input hashes of the same inputs with earlier builds whose simulation is identical to this one (only
     * the writing of the results changed), so their save states are resumed. Parte 71 jar:
     */
    private static final String[] COMPATIBLE_BUILDS = {
        "cc591d3a08311369a0f1efa99f0812e00eb872f6ab73cf3846dafe007861e056",
        "7ac261849eab92e176a9ac84dce916764a6015ebcb35c397dc5e5ba4d252b763", // Parte 76: JAR da Parte 73
        "ed3876dd41ebc533ccfd73d3467ef010b5d4f0c306339a3484f5050bdc22170e", // Parte 77: JAR da Parte 76
        "f081dc87e30157e3f705b09954d0bf8c223359a5ca0d8322e3e46bb41cd06207", // Parte 79: JAR da Parte 78
        "5bd9bc2f69dd4e0fa1ff58340412291fbef4b9d0f792d1931fe1f6883b9bccd2", // Parte 80: JAR da Parte 79
        "a0fbdaf3197af19a0d74b2cfc6e60255d41a7f4e0733974175a6edee0c5b3aa8", // Parte 81: JAR da Parte 80
    };
    private final java.util.Set<String> compatibleHashes = new java.util.HashSet<String>();
    private final long intervalNanos;

    private SaveStateStore(File dir, String inputHash, long intervalNanos) {
        this.dir = dir;
        this.inputHash = inputHash;
        this.intervalNanos = intervalNanos;
    }

    /** Store of a simulation request, or {@code null} when save states are off (Parte 52: on by default). */
    public static SaveStateStore forRequest(SimulationRequest sr) {
        final simulationControl.parsers.SimulationConfig.SaveState cfg = sr.getSimulationConfig().getSaveState();
        if (cfg != null && !cfg.isEnabled()) {
            return null;
        }
        final File caseDir = new File(sr.getPath(), sr.getName());
        final double minutes = cfg == null ? 10.0 : cfg.getIntervalMinutes();
        final long interval = (long) (Math.max(0.0, minutes) * 60e9);
        final SaveStateStore st = new SaveStateStore(new File(caseDir, FOLDER), inputHash(sr), interval);
        for (String b : COMPATIBLE_BUILDS) st.compatibleHashes.add(inputHash(sr, b)); // Parte 73
        st.keepAfterFinish = cfg != null && cfg.isKeepAfterFinish();
        final File[] files = caseDir.listFiles();
        if (files != null) {
            java.util.Arrays.sort(files);
            for (File f : files) {
                final String n = f.getName().toLowerCase();
                if (f.isFile() && !n.endsWith(".csv") && !n.endsWith(".csv.gz") && !n.endsWith(".txt")) st.inputFiles.put(f.getName(), f.lastModified()); // Parte 80: .csv.gz
            }
        }
        return st;
    }

    public long getIntervalNanos() {
        return intervalNanos;
    }

    private File file(int loadPoint, int replication) {
        return new File(dir, "lp" + loadPoint + "_rep" + replication + ".state");
    }

    /**
     * Stack of the thread that reads or writes a state. Java serialization is recursive and the object graph of a
     * large network (USA, many circuits) overflows the default stack of 512 KB-1 MB.
     */
    static final long STACK_BYTES = 1L << 30;

    /** Runs {@code task} in a thread with a large stack and waits for it. */
    private static <T> T withLargeStack(final java.util.concurrent.Callable<T> task) throws Exception {
        final Object[] result = new Object[1];
        final Throwable[] error = new Throwable[1];
        final Thread t = new Thread(null, new Runnable() {
            @Override
            public void run() {
                try {
                    result[0] = task.call();
                } catch (Throwable e) {
                    error[0] = e;
                }
            }
        }, "snets-savestate", STACK_BYTES);
        t.start();
        t.join();
        if (error[0] instanceof Exception) throw (Exception) error[0];
        if (error[0] != null) throw new IllegalStateException(error[0]);
        @SuppressWarnings("unchecked")
        final T r = (T) result[0];
        return r;
    }

    /** Saved state of a simulation, or {@code null} (absent, unreadable or written with other inputs). */
    public State load(final int loadPoint, final int replication, final simulationControl.Util sharedUtil) {
        try {
            return withLargeStack(new java.util.concurrent.Callable<State>() {
                @Override
                public State call() {
                    return loadInThisThread(loadPoint, replication, sharedUtil);
                }
            });
        } catch (Exception e) {
            System.out.println("Save state lp" + loadPoint + "_rep" + replication + " ignorado: " + e);
            return null;
        }
    }

    private State loadInThisThread(int loadPoint, int replication, final simulationControl.Util sharedUtil) {
        final File f = file(loadPoint, replication);
        if (!f.isFile()) {
            return null;
        }
        try (ObjectInputStream in = new ObjectInputStream(new GZIPInputStream(new BufferedInputStream(
                new FileInputStream(f)))) {
            {
                enableResolveObject(true);
            }

            @Override
            protected Object resolveObject(Object o) {
                return o instanceof SharedUtil ? sharedUtil : o;
            }
        }) {
            final State s = (State) in.readObject();
            if (!inputHash.equals(s.inputHash) && !compatibleHashes.contains(s.inputHash)) {
                System.out.println("Save state " + f.getName() + " ignorado: arquivos de entrada diferentes.");
                return null;
            }
            ensureCircuitCounter(s.circuitCounter);
            record(loadPoint, replication, s.finished, s.simulation.getMeasurements().getNumGeneratedReq());
            return s;
        } catch (Throwable e) {
            System.out.println("Save state " + f.getName() + " ignorado: " + e);
            return null;
        }
    }

    /** Writes a state atomically (temporary file, then rename), in a thread with a large stack. */
    public void save(final Simulation simulation, final EventMachine eventMachine,
            final ArriveRequestForConexionListener listener, final boolean finished) {
        try {
            withLargeStack(new java.util.concurrent.Callable<Object>() {
                @Override
                public Object call() {
                    saveInThisThread(simulation, eventMachine, listener, finished);
                    return null;
                }
            });
        } catch (Exception e) {
            System.out.println("Nao foi possivel gravar o save state: " + e);
        }
    }

    private void saveInThisThread(Simulation simulation, EventMachine eventMachine,
            ArriveRequestForConexionListener listener, boolean finished) {
        final State s = new State();
        s.inputHash = inputHash;
        s.finished = finished;
        s.circuitCounter = circuitCounter();
        s.simulation = simulation;
        s.eventMachine = finished ? null : eventMachine;
        s.arriveListener = finished ? null : listener;
        final File target = file(simulation.getLoadPoint(), simulation.getReplication());
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new IOException("cannot create " + dir);
            }
            final File tmp = new File(dir, target.getName() + ".tmp");
            final simulationControl.Util sharedUtil = simulation.getUtil();
            final SharedUtil marker = new SharedUtil();
            try (ObjectOutputStream out = new ObjectOutputStream(new GZIPOutputStream(new BufferedOutputStream(
                    new FileOutputStream(tmp)))) {
                {
                    enableReplaceObject(true);
                }

                @Override
                protected Object replaceObject(Object o) {
                    return o != null && o == sharedUtil ? marker : o;
                }
            }) {
                out.writeObject(s);
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            record(simulation.getLoadPoint(), simulation.getReplication(), finished,
                    simulation.getMeasurements().getNumGeneratedReq());
            writeProgress(stopRequested ? "stopping" : "running");
        } catch (Throwable e) {
            System.out.println("Nao foi possivel gravar o save state " + target.getName() + ": " + e);
        }
    }

    // ------------------------------------------------------------------ inputs hash and circuit ids

    /** SHA-256 of the input files that define the results (threads and saveState excluded). */
    static String inputHash(SimulationRequest sr) {
        return inputHash(sr, simulatorBuild());
    }

    static String inputHash(SimulationRequest sr, String build) {
        final Gson gson = new Gson();
        final StringBuilder sb = new StringBuilder();
        sb.append(gson.toJson(sr.getNetworkConfig())).append('|');
        sb.append(gson.toJson(sr.getTrafficConfig())).append('|');
        sb.append(gson.toJson(sr.getPhysicalLayerConfig())).append('|');
        if (sr.getPhysicalLayerConfig() != null && sr.getPhysicalLayerConfig().getQkdPhysicalLayer() != null) {
            sb.append(gson.toJson(sr.getPhysicalLayerConfig().getQkdPhysicalLayer()));
        }
        sb.append('|').append(gson.toJson(sr.getOthersConfig())).append('|');
        final JsonElement sim = gson.toJsonTree(sr.getSimulationConfig());
        if (sim.isJsonObject()) {
            final JsonObject o = sim.getAsJsonObject();
            o.remove("threads");
            o.remove("saveState");
            o.remove("trace"); // Parte 66: the trace does not change the simulation
        }
        sb.append(gson.toJson(sim));
        sb.append('|').append(build); // Parte 52: a state of another build of the simulator is not resumed
        try {
            final byte[] d = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            final StringBuilder hex = new StringBuilder();
            for (byte x : d) hex.append(String.format("%02x", x));
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Parte 52: file name of the simulator jar (the launcher runs a copy named name_size_date.jar). */
    static String simulatorJarName() {
        try {
            return new File(SaveStateStore.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getName();
        } catch (Throwable e) {
            return "";
        }
    }

    private static String buildHash;

    /** Parte 52: SHA-256 of the simulator jar (empty when running from a classes folder). */
    static synchronized String simulatorBuild() {
        if (buildHash != null) return buildHash;
        buildHash = "";
        try {
            final File jar = new File(SaveStateStore.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (jar.isFile()) {
                final MessageDigest md = MessageDigest.getInstance("SHA-256");
                try (java.io.InputStream in = new BufferedInputStream(new FileInputStream(jar))) {
                    final byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
                }
                final StringBuilder hex = new StringBuilder();
                for (byte x : md.digest()) hex.append(String.format("%02x", x));
                buildHash = hex.toString();
            }
        } catch (Throwable e) {
            buildHash = "";
        }
        return buildHash;
    }

    /** Current value of the global circuit-id counter (network.Circuit.quantity). */
    static int circuitCounter() {
        try {
            final java.lang.reflect.Field f = network.Circuit.class.getDeclaredField("quantity");
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Exception e) {
            return 0;
        }
    }

    /** Makes new circuit ids larger than every id of a loaded state (ids must stay unique). */
    static synchronized void ensureCircuitCounter(int atLeast) {
        try {
            final java.lang.reflect.Field f = network.Circuit.class.getDeclaredField("quantity");
            f.setAccessible(true);
            if (f.getInt(null) < atLeast) f.setInt(null, atLeast);
        } catch (Exception e) {
            // field not found: ids of new circuits could repeat ids of the loaded state
        }
    }
}
