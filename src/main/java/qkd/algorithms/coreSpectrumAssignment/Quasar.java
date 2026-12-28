package qkd.algorithms.coreSpectrumAssignment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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
 * QUASAR (QUAntum-aware Spatial And spectral Resource allocation): core and spectrum assignment aware of the
 * quantum channels ({@code coreAndSpectrumAssignment = "quasar"}). Parte 71 created it as "qchaware"; Parte 78 renamed
 * it to QUASAR and made the 1-slot soft growth reserve its default.
 *
 * <p>The goal is to avoid the classical candidates that would be rejected by the protection of the active quantum
 * channels (QKDExistingSessionImpactEvaluator): the inter-core crosstalk only reaches a QCh from the cores adjacent to
 * the QKD core and only on overlapping slots. "Away from the QChs" means: on an adjacent core, a band that does not
 * overlap the slots used by QChs on the QKD core of any link of the route (union along the route), searched from the
 * side opposite to the QChs (QCh first fit: classical from the end; QCh last fit: from the start; the central core
 * from the middle towards that side). The side comes from qchSlotPolicy (firstfit, lastfit, abne) or, for the other
 * policies, from where the QChs of the route are.</p>
 *
 * <p>Names (Parte 78): "quasar" = this algorithm with the default reserve of 1 slot, soft; "qchaware" = the same
 * algorithm under its old name, default reserve 0 (the behaviour of Partes 71-77, so the old cases give the same
 * results). The variables are read as quasarMode / quasarReserve / quasarReserveMode, with the old names
 * qchAwareMode / qchAwareReserve / qchAwareReserveMode accepted when the new ones are absent; a value given in
 * the case always wins over the default of the name.</p>
 *
 * <p>others.variables.quasarMode (old: qchAwareMode):</p>
 * <ul>
 * <li>"rr" (default): the core of the turn is the qABNE round-robin over all classical cores (non-adjacent cores keep
 * their ABNE rule, adjacent ones go away from the QChs); if it has no band, the non-adjacent cores are tried, then the
 * adjacent ones away from the QChs, and only at the end a band overlapping the QChs (the protection test decides);</li>
 * <li>"rr1": only the core of the turn (one core per call, as qABNE);</li>
 * <li>"groups": the non-adjacent cores first (G1, ABNE rules), then the central core (G2) and the adjacent outer
 * cores (G3) away from the QChs. In the 7-core metro test this concentrates the load in the 3 non-adjacent cores and
 * the classical crosstalk (XTO) grows, so it is not the default.</li>
 * </ul>
 * <p>Parte 77: others.variables.quasarReserve (old: qchAwareReserve; slots, default 1 for "quasar" and 0 for
 * "qchaware") and quasarReserveMode (old: qchAwareReserveMode; "soft" default, or "hard") keep clear, in the adjacent cores, the slots where the next QChs of each link go (growth reserve).</p>
 * <p>Without a QKD core all classical cores are non-adjacent (multi-core qABNE). The cost is O(cores x slots) per
 * call (prefix sums of the free slots and of the QCh slots).</p>
 */
public class Quasar implements CoreAndSpectrumAssignmentAlgorithmInterface {

    private static final long serialVersionUID = 1L;

    private boolean ready;
    private int qkdCoreId = -1;
    private int centralCoreId;
    private int[] g1 = new int[0];
    private int g2 = -1;
    private int[] g3 = new int[0];
    private int rotation;
    /** +1: QChs at the start of the QKD core (classical goes up from the middle); -1: QChs at the end; 0: from the mask. */
    private int qchSide;

    /** Classical cores in round-robin order (as qABNE) and the cores adjacent to the QKD core. */
    private int[] all = new int[0];
    private boolean[] adjacentToQkd = new boolean[0];
    /** others.variables.quasarMode (old: qchAwareMode): "rr" (default), "rr1" (one core per call) or "groups". */
    private String mode = "rr";
    /**
     * Parte 77: others.variables.quasarReserve (old: qchAwareReserve) = number of slots of the QKD core, after the QChs of each link of the
     * route on their growth side (where the next QCh goes), that the adjacent cores also keep clear (default: see
     * {@link #defaultReserve}; 0 = off, same behaviour as Parte 71). Modes "rr" and "rr1" only.
     */
    private int reserve;
    /**
     * Parte 77: others.variables.quasarReserveMode (old: qchAwareReserveMode): "soft" (default) = the reserved slots are the last choice before
     * a band overlapping active QChs, so no classical circuit is refused because of the reserve; "hard" = the adjacent
     * cores never use the reserved slots.
     */
    private boolean hardReserve;
    /** Parte 78: reserve used when the case gives none: 1 for the name "quasar", 0 for the old name "qchaware". */
    private final int defaultReserve;

    /** QUASAR with its default reserve of 1 slot, soft (name "quasar"). */
    public Quasar() {
        this(1);
    }

    /**
     * @param defaultReserve reserve used when the case does not set quasarReserve / qchAwareReserve (0 reproduces the
     *        old "qchaware" of Partes 71-77)
     */
    public Quasar(int defaultReserve) {
        this.defaultReserve = Math.max(0, defaultReserve);
        this.reserve = this.defaultReserve;
    }

    @Override
    public boolean assignCoreAndSpectrum(int numberOfSlots, Circuit circuit, ControlPlane cp) {
        ensureLayout(circuit, cp);
        if (!"groups".equals(mode)) return roundRobin(numberOfSlots, circuit);
        int maxAmplitude = circuit.getPair().getSource().getTxs().getMaxSpectralAmplitude();
        int firstCore = g1.length > 0 ? g1[rotation % g1.length] : (g2 >= 0 ? g2 : (g3.length > 0 ? g3[0] : -1));
        if (g1.length > 0) rotation = (rotation + 1) % g1.length;
        if (firstCore < 0 || numberOfSlots > maxAmplitude) {
            circuit.setSpectrumAssigned(null);
            circuit.setIndexCore(firstCore);
            return false;
        }
        final int guardBand = circuit.getGuardBand();
        final int n = circuit.getRoute().getLink(0).getCore(firstCore).getNumOfSlots();

        // G1: not adjacent to the QKD core, no crosstalk on the QChs
        final int start = indexOf(g1, firstCore);
        for (int i = 0; i < g1.length; i++) {
            int core = g1[(start + i) % g1.length];
            List<int[]> free = IntersectionFreeSpectrum.merge(circuit.getRoute(), guardBand, core);
            int rule = core == centralCoreId ? 0 : (core % 2 == 0 ? 2 : 1);
            int[] band = abne(free, numberOfSlots, rule, n);
            if (band != null) return done(circuit, core, band);
        }
        if (g2 < 0 && g3.length == 0) return done(circuit, firstCore, null);

        // QCh occupancy of the QKD core along the route (prefix sums)
        int[] occ = qchMask(circuit, n);
        int side = qchSide;
        if (side == 0) side = occupiedCentroidLow(occ, n) ? 1 : -1;

        for (int pass = 0; pass < 2; pass++) {
            boolean avoid = pass == 0;
            if (g2 >= 0) {
                int[] free = freeMask(IntersectionFreeSpectrum.merge(circuit.getRoute(), guardBand, g2), n);
                int[] band = fromMiddle(free, occ, numberOfSlots, n, side, avoid);
                if (band != null) return done(circuit, g2, band);
            }
            for (int i = 0; i < g3.length; i++) {
                int core = g3[(rotation + i) % g3.length];
                int[] free = freeMask(IntersectionFreeSpectrum.merge(circuit.getRoute(), guardBand, core), n);
                int[] band = fromEdge(free, occ, numberOfSlots, n, side, avoid);
                if (band != null) return done(circuit, core, band);
            }
        }
        return done(circuit, firstCore, null);
    }

    /**
     * Mode "rr": the core of the turn is the qABNE round-robin over all classical cores. A core not adjacent to the
     * QKD core uses its ABNE rule; an adjacent core takes a band that does not overlap the QChs of the route (central:
     * from the middle towards the side opposite to the QChs; outer: from the edge opposite to the QChs). When the core
     * of the turn has no such band, the other cores are tried: non-adjacent ones first, then the adjacent ones, and
     * only at the end a band overlapping the QChs (mode "rr1" stops after the core of the turn).
     */
    private boolean roundRobin(int k, Circuit circuit) {
        if (all.length == 0) return done(circuit, -1, null);
        final int turn = rotation % all.length;
        rotation = (rotation + 1) % all.length;
        final int c0 = all[turn];
        if (k > circuit.getPair().getSource().getTxs().getMaxSpectralAmplitude()) return done(circuit, c0, null);
        final int guardBand = circuit.getGuardBand();
        final int n = circuit.getRoute().getLink(0).getCore(c0).getNumOfSlots();
        int[] occ = null;
        int[] res = null;
        int side = qchSide;
        int[] band = null;
        if (!adjacentToQkd[c0]) {
            band = abne(IntersectionFreeSpectrum.merge(circuit.getRoute(), guardBand, c0), k, abneRule(c0), n);
            if (band != null || "rr1".equals(mode)) return done(circuit, c0, band);
        } else {
            occ = qchMask(circuit, n);
            if (side == 0) side = occupiedCentroidLow(occ, n) ? 1 : -1;
            res = reserveMask(circuit, n, side);
            band = adjacentBand(circuit, c0, guardBand, occ, res, k, n, side, true, true);
            if (band != null) return done(circuit, c0, band);
            if ("rr1".equals(mode)) {
                // Parte 77: soft reserve: the reserved slots before a band overlapping the QChs
                if (res != null && !hardReserve) {
                    band = adjacentBand(circuit, c0, guardBand, occ, res, k, n, side, true, false);
                    if (band != null) return done(circuit, c0, band);
                }
                return done(circuit, c0, adjacentBand(circuit, c0, guardBand, occ, res, k, n, side, false, hardReserve));
            }
        }
        for (int i = 1; i < all.length; i++) {
            int c = all[(turn + i) % all.length];
            if (adjacentToQkd[c]) continue;
            band = abne(IntersectionFreeSpectrum.merge(circuit.getRoute(), guardBand, c), k, abneRule(c), n);
            if (band != null) return done(circuit, c, band);
        }
        if (occ == null) {
            occ = qchMask(circuit, n);
            if (side == 0) side = occupiedCentroidLow(occ, n) ? 1 : -1;
            res = reserveMask(circuit, n, side);
        }
        for (int i = 0; i < all.length; i++) {
            int c = all[(turn + i) % all.length];
            if (!adjacentToQkd[c] || c == c0) continue;
            band = adjacentBand(circuit, c, guardBand, occ, res, k, n, side, true, true);
            if (band != null) return done(circuit, c, band);
        }
        // Parte 77: soft reserve: every adjacent core, now allowed to use the reserved slots (still away from the QChs)
        if (res != null && !hardReserve) {
            for (int i = 0; i < all.length; i++) {
                int c = all[(turn + i) % all.length];
                if (!adjacentToQkd[c]) continue;
                band = adjacentBand(circuit, c, guardBand, occ, res, k, n, side, true, false);
                if (band != null) return done(circuit, c, band);
            }
        }
        for (int i = 0; i < all.length; i++) {
            int c = all[(turn + i) % all.length];
            if (!adjacentToQkd[c]) continue;
            band = adjacentBand(circuit, c, guardBand, occ, res, k, n, side, false, hardReserve);
            if (band != null) return done(circuit, c, band);
        }
        return done(circuit, c0, null);
    }

    /**
     * Parte 77: prefix sums (index 0..n) of the reserved slots: on each link of the route, the first {@code reserve}
     * slots of the QKD core still free for QChs, on the growth side of the QChs (side +1: from slot 1 up, as the QCh
     * first fit; side -1: from slot n down). Null when the reserve is off.
     */
    private int[] reserveMask(Circuit circuit, int n, int side) {
        if (reserve <= 0 || qkdCoreId < 0) return null;
        int[] r = new int[n + 2];
        for (Link link : circuit.getRoute().getLinkList()) {
            Core q = link.getCore(qkdCoreId);
            if (q == null) continue;
            int m = Math.min(n, q.getNumOfSlots());
            List<int[]> free = q.getFreeSpectrumBandsForQKD(0);
            int left = reserve;
            if (side >= 0) {
                for (int i = 0; i < free.size() && left > 0; i++) {
                    int[] b = free.get(i);
                    for (int s = Math.max(1, b[0]); s <= Math.min(m, b[1]) && left > 0; s++, left--) r[s] = 1;
                }
            } else {
                for (int i = free.size() - 1; i >= 0 && left > 0; i--) {
                    int[] b = free.get(i);
                    for (int s = Math.min(m, b[1]); s >= Math.max(1, b[0]) && left > 0; s--, left--) r[s] = 1;
                }
            }
        }
        for (int s = 1; s <= n + 1; s++) r[s] += r[s - 1];
        return r;
    }

    private int abneRule(int core) {
        return core == centralCoreId ? 0 : (core % 2 == 0 ? 2 : 1);
    }

    /**
     * A band of an adjacent core: {@code avoid} keeps it off the QCh slots of the route; Parte 77: {@code avoidReserve}
     * also keeps it off the reserved slots ({@code res} null = no reserve, same as Parte 71).
     */
    private int[] adjacentBand(Circuit circuit, int core, int guardBand, int[] occ, int[] res, int k, int n, int side,
            boolean avoid, boolean avoidReserve) {
        int[] free = freeMask(IntersectionFreeSpectrum.merge(circuit.getRoute(), guardBand, core), n);
        if (res != null && avoidReserve) free = withoutReserved(free, res, n);
        return core == centralCoreId ? fromMiddle(free, occ, k, n, side, avoid) : fromEdge(free, occ, k, n, side, avoid);
    }

    /** Parte 77: the free-slot prefix sums with the reserved slots taken out (as if they were occupied). */
    private static int[] withoutReserved(int[] free, int[] res, int n) {
        int[] f = new int[n + 2];
        for (int s = 1; s <= n + 1; s++) {
            int isFree = free[s] - free[s - 1];
            int isRes = res[s] - res[s - 1];
            f[s] = f[s - 1] + (isFree > 0 && isRes == 0 ? 1 : 0);
        }
        return f;
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return 0;
    }

    private static boolean done(Circuit circuit, int core, int[] band) {
        circuit.setSpectrumAssigned(band);
        circuit.setIndexCore(core);
        return band != null;
    }

    /** ABNE rule on the free bands: 0 medium fit, 1 first fit, 2 last fit. */
    private static int[] abne(List<int[]> free, int k, int rule, int n) {
        if (rule == 1) {
            for (int[] b : free) if (b[1] - b[0] + 1 >= k) return new int[] {b[0], b[0] + k - 1};
            return null;
        }
        if (rule == 2) {
            for (int i = free.size() - 1; i >= 0; i--) {
                int[] b = free.get(i);
                if (b[1] - b[0] + 1 >= k) return new int[] {b[1] - k + 1, b[1]};
            }
            return null;
        }
        final int ref = n / 2;
        int best = -1;
        for (int[] b : free) {
            for (int s = b[0]; s + k - 1 <= b[1]; s++) {
                if (best < 0 || Math.abs(ref - s) < Math.abs(ref - best)) best = s;
            }
        }
        return best < 0 ? null : new int[] {best, best + k - 1};
    }

    /** Prefix sums (index 0..n) of the free slots 1..n. */
    private static int[] freeMask(List<int[]> free, int n) {
        int[] f = new int[n + 2];
        for (int[] b : free) for (int s = Math.max(1, b[0]); s <= Math.min(n, b[1]); s++) f[s] = 1;
        for (int s = 1; s <= n + 1; s++) f[s] += f[s - 1];
        return f;
    }

    /** Prefix sums (index 0..n) of the slots used by QChs on the QKD core of any link of the route. */
    private int[] qchMask(Circuit circuit, int n) {
        int[] o = new int[n + 2];
        if (qkdCoreId >= 0) {
            for (Link link : circuit.getRoute().getLinkList()) {
                Core q = link.getCore(qkdCoreId);
                if (q == null) continue;
                int m = Math.min(n, q.getNumOfSlots());
                int prev = 1;
                for (int[] b : q.getFreeSpectrumBandsForQKD(0)) {
                    for (int s = prev; s < Math.min(b[0], m + 1); s++) o[s] = 1;
                    prev = Math.max(prev, b[1] + 1);
                }
                for (int s = prev; s <= m; s++) o[s] = 1;
            }
        }
        for (int s = 1; s <= n + 1; s++) o[s] += o[s - 1];
        return o;
    }

    private static boolean occupiedCentroidLow(int[] occ, int n) {
        long sum = 0;
        int cnt = 0;
        for (int s = 1; s <= n; s++) if (occ[s] - occ[s - 1] > 0) { sum += s; cnt++; }
        return cnt == 0 || sum <= (long) cnt * n / 2;
    }

    private static boolean fits(int[] free, int[] occ, int s, int k, boolean avoid) {
        int e = s + k - 1;
        if (free[e] - free[s - 1] != k) return false;
        return !avoid || occ[e] - occ[s - 1] == 0;
    }

    /** Central core: from the middle towards the side opposite to the QChs, then the other half (towards the middle). */
    private static int[] fromMiddle(int[] free, int[] occ, int k, int n, int side, boolean avoid) {
        int mid = n / 2 + 1;
        if (side > 0) {
            for (int s = mid; s + k - 1 <= n; s++) if (fits(free, occ, s, k, avoid)) return new int[] {s, s + k - 1};
            for (int s = Math.min(mid - 1, n - k + 1); s >= 1; s--) if (fits(free, occ, s, k, avoid)) return new int[] {s, s + k - 1};
        } else {
            for (int s = Math.min(mid, n + 1) - k; s >= 1; s--) if (fits(free, occ, s, k, avoid)) return new int[] {s, s + k - 1};
            for (int s = Math.max(1, mid - k + 1); s + k - 1 <= n; s++) if (fits(free, occ, s, k, avoid)) return new int[] {s, s + k - 1};
        }
        return null;
    }

    /** Adjacent outer cores: from the edge opposite to the QChs (QCh first fit: last fit here, and vice versa). */
    private static int[] fromEdge(int[] free, int[] occ, int k, int n, int side, boolean avoid) {
        if (side > 0) {
            for (int s = n - k + 1; s >= 1; s--) if (fits(free, occ, s, k, avoid)) return new int[] {s, s + k - 1};
        } else {
            for (int s = 1; s + k - 1 <= n; s++) if (fits(free, occ, s, k, avoid)) return new int[] {s, s + k - 1};
        }
        return null;
    }

    /** Parte 78: the value of the new variable name, or of the old one when the new one is absent. */
    private static String variable(java.util.Map<String, String> v, String name, String oldName) {
        String x = v.get(name);
        return x != null ? x : v.get(oldName);
    }

    private void ensureLayout(Circuit circuit, ControlPlane cp) {
        if (ready) return;
        Link first = circuit.getRoute().getLink(0);
        centralCoreId = first.getNumberOfCores() == 19 ? 18 : 0;
        for (Core c : first.getCores()) if (c.isQkdReserved()) { qkdCoreId = c.getId(); break; }
        List<Integer> adjacent = new ArrayList<Integer>();
        if (qkdCoreId >= 0) for (Core c : first.getAdjacentCores(qkdCoreId)) adjacent.add(Integer.valueOf(c.getId()));
        List<Integer> l1 = new ArrayList<Integer>();
        List<Integer> l3 = new ArrayList<Integer>();
        g2 = -1;
        for (Core c : first.getCores()) {
            if (c.isQkdReserved() || c.isDisabled()) continue;
            Integer id = Integer.valueOf(c.getId());
            if (!adjacent.contains(id)) l1.add(id);
            else if (c.getId() == centralCoreId) g2 = c.getId();
            else l3.add(id);
        }
        Collections.sort(l1);
        Collections.sort(l3);
        g1 = toArray(l1);
        g3 = toArray(l3);
        List<Integer> la = new ArrayList<Integer>(l1);
        la.addAll(l3);
        if (g2 >= 0) la.add(Integer.valueOf(g2));
        Collections.sort(la);
        all = toArray(la);
        int maxId = 0;
        for (Core c : first.getCores()) maxId = Math.max(maxId, c.getId());
        adjacentToQkd = new boolean[maxId + 1];
        for (Integer a : adjacent) if (a.intValue() <= maxId) adjacentToQkd[a.intValue()] = true;
        qchSide = 0;
        Mesh mesh = cp == null ? null : cp.getMesh();
        reserve = defaultReserve;
        hardReserve = false;
        if (mesh != null && mesh.getOthersConfig() != null && mesh.getOthersConfig().getVariables() != null) {
            java.util.Map<String, String> v = mesh.getOthersConfig().getVariables();
            String m = variable(v, "quasarMode", "qchAwareMode");
            if (m != null && !m.trim().isEmpty()) mode = m.trim().toLowerCase();
            // Parte 77: reserve of slots for the next QChs (Parte 78: new names, old names still accepted)
            String r = variable(v, "quasarReserve", "qchAwareReserve");
            if (r != null && !r.trim().isEmpty()) {
                try {
                    reserve = Math.max(0, (int) Math.round(Double.parseDouble(r.trim())));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("others.variables.quasarReserve must be a number: " + r);
                }
            }
            String rm = variable(v, "quasarReserveMode", "qchAwareReserveMode");
            hardReserve = rm != null && "hard".equals(rm.trim().toLowerCase());
        }
        if (mesh instanceof QKDMesh && qkdCoreId >= 0) {
            QKDNetworkParameters np = ((QKDMesh) mesh).getQkdNetworkParameters();
            String p = np == null ? null : np.getQchSlotPolicy();
            if ("firstfit".equals(p)) qchSide = 1;
            else if ("lastfit".equals(p)) qchSide = -1;
            else if ("abne".equals(p)) {
                int r = QKDNetworkParameters.abneRule(qkdCoreId, first.getNumberOfCores());
                qchSide = r == 1 ? 1 : (r == 2 ? -1 : 0);
            }
        }
        rotation = 0;
        ready = true;
    }

    private static int[] toArray(List<Integer> l) {
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i).intValue();
        return a;
    }

    @Override
    public int coreAssignment() {
        return all.length > 0 ? all[rotation % all.length] : -1;
    }

    @Override
    public int[] policy(int numberOfSlots, List<int[]> freeSpectrumBands, Circuit circuit, ControlPlane cp) {
        return abne(freeSpectrumBands, numberOfSlots, 1, Integer.MAX_VALUE);
    }
}
