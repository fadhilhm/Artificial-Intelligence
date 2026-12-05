package mutation;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import model.Individual;

/**
 * Implementasi mutasi dengan metode Single-Point Fine-Tune (Exploitation).
 * Mengubah 1 sel non-clue per individu (atau memutar arah tangkai 1 lolipop)
 * agar struktur papan yang sudah baik tidak rusak dan konvergensi lebih stabil.
 */
public class SinglePointTweakMutation implements Mutation {

    @Override
    public void mutate(Individual individual, double mutationRate,
                       int[] initialClues, Random rand) {
        // Probabilitas berlaku per individu (bukan per sel)
        if (rand.nextDouble() >= mutationRate) {
            return;
        }

        int[] chromosome = individual.getChromosome();
        int gridSize = individual.getGridSize();

        // Kumpulkan semua indeks sel yang boleh diubah (bukan clue yang terkunci)
        List<Integer> modifiableIndices = new ArrayList<>();
        for (int i = 0; i < chromosome.length; i++) {
            int clue = (initialClues != null) ? initialClues[i] : Individual.CELL_EMPTY;

            if (individual.getType() == Individual.ChromosomeType.CELL_STATE) {
                if (clue == Individual.CELL_EMPTY) {
                    modifiableIndices.add(i);
                }
            } else {
                // Pada LOLLIPOP_ANCHOR, hanya clue garis yang terkunci sepenuhnya
                if (clue != Individual.CELL_H_LINE && clue != Individual.CELL_V_LINE) {
                    modifiableIndices.add(i);
                }
            }
        }

        if (modifiableIndices.isEmpty()) return;

        // Pilih TEPAT 1 sel secara acak untuk disesuaikan
        int targetIdx = modifiableIndices.get(rand.nextInt(modifiableIndices.size()));

        if (individual.getType() == Individual.ChromosomeType.CELL_STATE) {
            tweakCellState(chromosome, targetIdx, rand);
        } else {
            int clue = (initialClues != null) ? initialClues[targetIdx] : Individual.CELL_EMPTY;
            tweakLollipopAnchor(chromosome, targetIdx, gridSize, clue, rand);
        }

        individual.setChromosome(chromosome);
        individual.setCost(0.0);
        individual.setFitness(0.0);
    }

    /**
     * Mengubah 1 sel bebas ke status lain (0..3).
     */
    private void tweakCellState(int[] chromosome, int idx, Random rand) {
        int currentVal = chromosome[idx];
        int newVal;
        do {
            newVal = rand.nextInt(4);
        } while (newVal == currentVal);

        chromosome[idx] = newVal;
    }

    /**
     * Penyesuaian halus pada 1 sel LOLLIPOP_ANCHOR:
     * - Jika sudah ada kepala lolipop (1..4), putar arah tangkainya ke arah valid lain.
     * - Jika sel masih kosong (0), pasang 1 lolipop baru dengan arah tangkai valid.
     */
    private void tweakLollipopAnchor(int[] chromosome, int idx, int gridSize, int clue, Random rand) {
        int r = idx / gridSize;
        int c = idx % gridSize;
        int currentVal = chromosome[idx];

        // Kumpulkan semua arah tangkai (1..4) yang tidak keluar batas papan
        List<Integer> validDirs = new ArrayList<>();
        if (r > 0) validDirs.add(Individual.ANCHOR_UP);
        if (r < gridSize - 1) validDirs.add(Individual.ANCHOR_DOWN);
        if (c > 0) validDirs.add(Individual.ANCHOR_LEFT);
        if (c < gridSize - 1) validDirs.add(Individual.ANCHOR_RIGHT);

        if (currentVal != Individual.ANCHOR_NONE) {
            // Putar arah tangkai ke arah lain tanpa menghapus kepalanya
            validDirs.remove(Integer.valueOf(currentVal));
            if (!validDirs.isEmpty()) {
                chromosome[idx] = validDirs.get(rand.nextInt(validDirs.size()));
            } else if (clue != Individual.CELL_CIRCLE) {
                chromosome[idx] = Individual.ANCHOR_NONE;
            }
        } else {
            // Jika sebelumnya kosong (0), coba pasang lolipop baru
            if (!validDirs.isEmpty()) {
                chromosome[idx] = validDirs.get(rand.nextInt(validDirs.size()));
            }
        }
    }
}