package qkd.algorithms.coreSpectrumAssignment;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import gprmcsa.coreSpectrumAssignment.CoreAndSpectrumAssignmentAlgorithmInterface;
import network.Circuit;
import network.ControlPlane;
import network.Core;
import network.Link;
import network.Mesh;
import qkd.network.QKDMesh;
import qkd.network.QKDNetworkParameters;
import util.IntersectionFreeSpectrum;

/**
 * Parte 79: first fit and random fit adapted to the QKD core, used as baselines for QUASAR
 * ({@code coreAndSpectrumAssignment = "qfirstfitadj"} and {@code "qrandomfitadj"}).
 *
 * <p>The plain {@code "qfirstfit"} and {@code "qrandomfit"} ignore the quantum channels: with the QCh first fit on the
 * QKD core, a classical circuit placed from slot 1 of an adjacent core overlaps the QCh that the same request opens
 * next, the inter-core crosstalk sets its secret key rate to zero and almost every QKD session is refused, even in an
 * empty network. Following the adjacency constraint of Ahmed et al. (2026), which forbids the same slots in adjacent
 * cores, these versions never place a classical circuit, in a core adjacent to the QKD core, on a slot that is
 * protected on any link of the route. The protected slots of a link are the slots used by QChs on its QKD core plus
 * the slot where its next QCh goes (the first free slot of the QKD core with qchSlotPolicy "firstfit", the last one
 * with "lastfit"; none with the other policies). Cores not adjacent to the QKD core have no constraint.</p>
 *
 * <ul>
 * <li>{@code "qfirstfitadj"}: the lowest starting slot that fits, ties to the lowest core (as qfirstfit);</li>
 * <li>{@code "qrandomfitadj"}: one starting position drawn with equal probability among all the positions (core,
 * starting slot) where the request fits; fixed seed, so a case gives the same results every time.</li>
 * </ul>
 *
 * <p>Unlike QUASAR, these baselines have no core rotation, no search from the side opposite to the QChs, no
 * fallback onto the QCh slots and protect only the next QCh slot (QUASAR's growth reserve of 1 slot plays that role
 * there).</p>
 *
 * <p>Refer\u00eancias: [AHMED26] I. Ahmed, B. C. Chatterjee, E. Oki, "QKD-Analytical: Analytical Model for Blocking
 * Probabilities in Priority-Aware Quantum Key Distribution over Space Division Multiplexed Elastic Optical Networks",
 * IEEE INFOCOM 2026 (CS-FF, CS-RF and the adjacency constraint); [CHAT15] B. C. Chatterjee, N. Sarma, E. Oki,
 * "Routing and Spectrum Allocation in Elastic Optical Networks: A Tutorial", IEEE COMST 17(3), 2015.</p>
 */
public class QKDAdjacencyFit implements CoreAndSpectrumAssignmentAlgorithmInterface {

    private static final long serialVersionUID = 1L;

    /** Fixed seed of the draws of the random version (reproducible cases). */
    static final long SEED = 790002L;

    private final boolean random;
    private final Random generator = new Random(SEED);
    private boolean ready;
    private int qkdCoreId = -1;
    private boolean[] adjacentToQkd = new boolean[0];
    /** +1: next QCh at the first free slot (firstfit); -1: at the last free slot (lastfit); 0: not protected. */
    private int nextSide;

    /**
     * @param random false = first fit ("qfirstfitadj"), true = random fit ("qrandomfitadj")
     */
    public QKDAdjacencyFit(boolean random) {
        this.random = random;
    }

    @Override
    public boolean assignCoreAndSpectrum(int numberOfSlots, Circuit circuit, ControlPlane cp) {
        if (circuit.getRoute() == null || circuit.getRoute().getLinkList().isEmpty()) {
            return false;
        }
        Link first = circuit.getRoute().getLinkList().get(0);
        ensureLayout(first, cp);
        int k = numberOfSlots;
        List<int[]> candidates = new ArrayList<int[]>(); // {core, start}
        int bestCore = -1, bestStart = -1;
        if (k > 0) {
            int n = 0;
            for (Core core : first.getCores()) n = Math.max(n, core.getNumOfSlots());
            int[] prot = protectedMask(circuit, n);
            for (Core core : first.getCores()) {
                if (core.isQkdReserved() || core.isDisabled()) continue;
                boolean adj = core.getId() < adjacentToQkd.length && adjacentToQkd[core.getId()];
                List<int[]> free = IntersectionFreeSpectrum.merge(circuit.getRoute(), circuit.getGuardBand(),
                        core.getId());
                for (int[] b : free) {
                    for (int s = b[0]; s + k - 1 <= b[1]; s++) {
                        int e = s + k - 1;
                        if (adj && prot[Math.min(e, n)] - prot[Math.max(s, 1) - 1] > 0) continue;
                        if (random) {
                            candidates.add(new int[] {core.getId(), s});
                        } else {
                            if (bestStart < 0 || s < bestStart) {
                                bestStart = s;
                                bestCore = core.getId();
                            }
                            break; // the first valid start of this band is the lowest one in it
                        }
                    }
                }
            }
        }
        if (random && !candidates.isEmpty()) {
            int[] c = candidates.get(generator.nextInt(candidates.size()));
            bestCore = c[0];
            bestStart = c[1];
        }
        if (bestStart < 0) {
            circuit.setIndexCore(firstClassicalCore(first));
            circuit.setSpectrumAssigned(null);
            return false;
        }
        circuit.setIndexCore(bestCore);
        circuit.setSpectrumAssigned(new int[] {bestStart, bestStart + k - 1});
        return true;
    }

    /** Prefix sums (index 0..n) of the protected slots (QChs plus the next QCh slot) of all links of the route. */
    private int[] protectedMask(Circuit circuit, int n) {
        int[] o = new int[n + 2];
        if (qkdCoreId >= 0) {
            for (Link link : circuit.getRoute().getLinkList()) {
                Core q = link.getCore(qkdCoreId);
                if (q == null) continue;
                int m = Math.min(n, q.getNumOfSlots());
                List<int[]> free = q.getFreeSpectrumBandsForQKD(0);
                int prev = 1;
                for (int[] b : free) {
                    for (int s = prev; s < Math.min(b[0], m + 1); s++) o[s] = 1;
                    prev = Math.max(prev, b[1] + 1);
                }
                for (int s = prev; s <= m; s++) o[s] = 1;
                if (!free.isEmpty()) {
                    int next = nextSide > 0 ? free.get(0)[0] : (nextSide < 0 ? free.get(free.size() - 1)[1] : -1);
                    if (next >= 1 && next <= m) o[next] = 1;
                }
            }
        }
        for (int s = 1; s <= n + 1; s++) o[s] += o[s - 1];
        return o;
    }

    private void ensureLayout(Link first, ControlPlane cp) {
        if (ready) return;
        qkdCoreId = -1;
        for (Core c : first.getCores()) if (c.isQkdReserved()) { qkdCoreId = c.getId(); break; }
        int maxId = 0;
        for (Core c : first.getCores()) maxId = Math.max(maxId, c.getId());
        adjacentToQkd = new boolean[maxId + 1];
        if (qkdCoreId >= 0) {
            for (Core c : first.getAdjacentCores(qkdCoreId)) {
                if (c.getId() <= maxId) adjacentToQkd[c.getId()] = true;
            }
        }
        nextSide = 0;
        Mesh mesh = cp == null ? null : cp.getMesh();
        if (mesh instanceof QKDMesh && qkdCoreId >= 0) {
            QKDNetworkParameters np = ((QKDMesh) mesh).getQkdNetworkParameters();
            String p = np == null ? null : np.getQchSlotPolicy();
            if ("firstfit".equals(p)) nextSide = 1;
            else if ("lastfit".equals(p)) nextSide = -1;
        }
        ready = true;
    }

    private static int firstClassicalCore(Link link) {
        for (Core core : link.getCores()) {
            if (!core.isQkdReserved()) {
                return core.getId();
            }
        }
        return 0;
    }

    @Override
    public int coreAssignment() {
        return 0;
    }

    /** First fit (or random fit) inside one list of free bands, with no QCh constraint (callers that chose the core). */
    @Override
    public int[] policy(int numberOfSlots, List<int[]> freeSpectrumBands, Circuit circuit, ControlPlane cp) {
        if (numberOfSlots <= 0) return null;
        List<int[]> fit = new ArrayList<int[]>();
        for (int[] band : freeSpectrumBands) {
            if (band[1] - band[0] + 1 >= numberOfSlots) fit.add(band);
        }
        if (fit.isEmpty()) return null;
        int[] band = random ? fit.get(generator.nextInt(fit.size())) : fit.get(0);
        return new int[] {band[0], band[0] + numberOfSlots - 1};
    }
}
