package qkd.algorithms.coreSpectrumAssignment;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import gprmcsa.coreSpectrumAssignment.CoreAndSpectrumAssignmentAlgorithmInterface;
import network.Circuit;
import network.ControlPlane;
import network.Core;
import network.Link;
import util.IntersectionFreeSpectrum;

/**
 * Parte 79: QKD-addon random-fit core and spectrum assignment ({@code coreAndSpectrumAssignment = "qrandomfit"}).
 *
 * <p>Among the classical cores of the route (the core reserved for QKD is never a candidate), collects every pair
 * (core, free band of the route) where the request fits and draws one of them with equal probability; the circuit
 * takes the first slots of the drawn band, as the classical RandomFit of SNetS. It is the core-spectrum random fit
 * (CS-RF) used as an allocation policy by Ahmed et al. (2026) for QKD over SDM-EONs, adapted to the reserved QKD
 * core of this simulator; {@code "qfirstfit"} (QKDFirstFit) is the matching core-spectrum first fit (CS-FF).</p>
 *
 * <p>The draws come from a generator with a fixed seed created with the algorithm, so a case gives the same results
 * every time it runs; the generator is serialized with the algorithm, so a resumed save state continues the same
 * sequence.</p>
 *
 * <p>Refer\u00eancias: [AHMED26] I. Ahmed, B. C. Chatterjee, E. Oki, "QKD-Analytical: Analytical Model for Blocking
 * Probabilities in Priority-Aware Quantum Key Distribution over Space Division Multiplexed Elastic Optical Networks",
 * IEEE INFOCOM 2026 (CS-RF and CS-FF); [CHAT15] B. C. Chatterjee, N. Sarma, E. Oki, "Routing and Spectrum Allocation
 * in Elastic Optical Networks: A Tutorial", IEEE COMST 17(3), 2015 (random fit).</p>
 */
public class QKDRandomFit implements CoreAndSpectrumAssignmentAlgorithmInterface {

    private static final long serialVersionUID = 1L;

    /** Fixed seed of the draws (reproducible cases). */
    static final long SEED = 790001L;

    private final Random generator = new Random(SEED);

    @Override
    public boolean assignCoreAndSpectrum(int numberOfSlots, Circuit circuit, ControlPlane cp) {
        if (circuit.getRoute() == null || circuit.getRoute().getLinkList().isEmpty()) {
            return false;
        }
        Link first = circuit.getRoute().getLinkList().get(0);
        List<int[]> candidates = new ArrayList<int[]>(); // {core, start of the band}
        if (numberOfSlots > 0) {
            for (Core core : first.getCores()) {
                if (core.isQkdReserved()) {
                    continue;
                }
                List<int[]> free = IntersectionFreeSpectrum.merge(circuit.getRoute(),
                        circuit.getGuardBand(), core.getId());
                for (int[] band : free) {
                    if (band[1] - band[0] + 1 >= numberOfSlots) {
                        candidates.add(new int[] {core.getId(), band[0]});
                    }
                }
            }
        }
        if (candidates.isEmpty()) {
            circuit.setIndexCore(firstClassicalCore(first));
            circuit.setSpectrumAssigned(null);
            return false;
        }
        int[] c = candidates.get(generator.nextInt(candidates.size()));
        circuit.setIndexCore(c[0]);
        circuit.setSpectrumAssigned(new int[] {c[1], c[1] + numberOfSlots - 1});
        return true;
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

    /** Random fit inside one list of free bands (used by callers that already chose the core). */
    @Override
    public int[] policy(int numberOfSlots, List<int[]> freeSpectrumBands, Circuit circuit,
            ControlPlane cp) {
        if (numberOfSlots <= 0) {
            return null;
        }
        List<int[]> fit = new ArrayList<int[]>();
        for (int[] band : freeSpectrumBands) {
            if (band[1] - band[0] + 1 >= numberOfSlots) {
                fit.add(band);
            }
        }
        if (fit.isEmpty()) {
            return null;
        }
        int[] band = fit.get(generator.nextInt(fit.size()));
        return new int[] {band[0], band[0] + numberOfSlots - 1};
    }
}
