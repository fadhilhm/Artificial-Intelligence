package mutation;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import model.Individual;

/**
 * Implementasi mutasi dengan metode Multi-Cell Random Reset (Exploration).
 * Mengacak ulang beberapa gen non-clue secara bebas dalam satu kali pemanggilan
 * untuk melompat keluar dari local optima dan memunculkan variasi pola lolipop baru.
 */
public class MultiCellRandomResetMutation implements Mutation {

    @Override
    public void mutate(Individual individual, double mutationRate,
                       int[] initialClues, Random rand) {
        if (individual.getType() == Individual.ChromosomeType.CELL_STATE) {
            mutateCellState(individual, mutationRate, initialClues, rand);
        } else {
            mutateLollipopAnchor(individual, mutationRate, initialClues, rand);
        }
    }

    /**
     * Logika CELL_STATE:
     * Sel yang merupakan clue awal dikunci. Sel bebas yang terkena mutationRate
     * diacak ulang ke nilai 0..3 yang berbeda dari nilai sebelumnya.
     */
    private void mutateCellState(Individual individual, double mutationRate,
                                 int[] initialClues, Random rand) {
        int[] chromosome = individual.getChromosome();
        boolean isMutated = false;

        for (int i = 0; i < chromosome.length; i++) {
            // Lewati sel jika merupakan petunjuk awal (clue)
            if (initialClues != null && initialClues[i] != Individual.CELL_EMPTY) {
                continue;
            }

            if (rand.nextDouble() < mutationRate) {
                int currentVal = chromosome[i];
                int newVal;
                do {
                    newVal = rand.nextInt(4); // 0..3
                } while (newVal == currentVal);

                chromosome[i] = newVal;
                isMutated = true;
            }
        }

        if (isMutated) {
            individual.setChromosome(chromosome);
            individual.setCost(0.0);
            individual.setFitness(0.0);
        }
    }

    /**
     * Logika LOLLIPOP_ANCHOR:
     * - Jika sel adalah clue LINGKARAN (O), kepala tetap dipertahankan dan hanya arah tangkainya (1..4) yang diacak.
     * - Jika sel adalah clue GARIS (— atau |), sel tidak boleh menjadi kepala (tetap ANCHOR_NONE).
     * - Jika sel bebas, diacak ke kandidat valid (0 atau arah 1..4 yang tidak keluar batas papan).
     */
    private void mutateLollipopAnchor(Individual individual, double mutationRate,
                                      int[] initialClues, Random rand) {
        int[] chromosome = individual.getChromosome();
        int gridSize = individual.getGridSize();
        boolean isMutated = false;

        for (int i = 0; i < chromosome.length; i++) {
            int clue = (initialClues != null) ? initialClues[i] : Individual.CELL_EMPTY;

            // Sel clue garis tidak pernah boleh ditempati kepala lingkaran
            if (clue == Individual.CELL_H_LINE || clue == Individual.CELL_V_LINE) {
                continue;
            }

            if (rand.nextDouble() < mutationRate) {
                int r = i / gridSize;
                int c = i % gridSize;
                List<Integer> candidates = getValidAnchorCandidates(r, c, gridSize, clue);

                // Hapus nilai saat ini dari kandidat jika masih ada pilihan lain
                int currentVal = chromosome[i];
                if (candidates.size() > 1) {
                    candidates.remove(Integer.valueOf(currentVal));
                }

                if (!candidates.isEmpty()) {
                    chromosome[i] = candidates.get(rand.nextInt(candidates.size()));
                    isMutated = true;
                }
            }
        }

        if (isMutated) {
            individual.setChromosome(chromosome);
            individual.setCost(0.0);
            individual.setFitness(0.0);
        }
    }

    /**
     * Mengembalikan daftar gen anchor yang valid secara batas papan dan sesuai dengan clue di sel (r, c).
     */
    private List<Integer> getValidAnchorCandidates(int r, int c, int gridSize, int clue) {
        List<Integer> candidates = new ArrayList<>();

        // Jika bukan clue lingkaran, opsi kosong (0) diperbolehkan
        if (clue != Individual.CELL_CIRCLE) {
            candidates.add(Individual.ANCHOR_NONE);
        }

        // Filter arah tangkai agar tidak keluar dari batas papan
        if (r > 0) candidates.add(Individual.ANCHOR_UP);
        if (r < gridSize - 1) candidates.add(Individual.ANCHOR_DOWN);
        if (c > 0) candidates.add(Individual.ANCHOR_LEFT);
        if (c < gridSize - 1) candidates.add(Individual.ANCHOR_RIGHT);

        return candidates;
    }
}