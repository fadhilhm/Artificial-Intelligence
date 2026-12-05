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
     * diacak ulang ke nilai 0..3 yang berbeda dari nilai sebelumnya (dengan
     * kecenderungan kembali ke sel kosong agar papan tidak terlalu padat).
     */
    private void mutateCellState(Individual individual, double mutationRate,
                                 int[] initialClues, Random rand) {
        int[] chromosome = individual.getChromosome();
        boolean isMutated = false;

        // Normalisasi probabilitas per sel terhadap luas papan agar jumlah sel bermutasi
        // tetap proporsional (~3-4 sel) pada ukuran grid 6x6 hingga 20x20
        double normalizedCellRate = Math.min(mutationRate, (mutationRate * 36.0) / chromosome.length);

        for (int i = 0; i < chromosome.length; i++) {
            // Lewati sel jika merupakan petunjuk awal (clue)
            if (initialClues != null && initialClues[i] != Individual.CELL_EMPTY) {
                continue;
            }

            if (rand.nextDouble() < normalizedCellRate) {
                int currentVal = chromosome[i];
                int newVal;

                // Beri kecenderungan 60% kembali ke CELL_EMPTY agar papan tidak penuh sesak
                if (currentVal != Individual.CELL_EMPTY && rand.nextDouble() < 0.60) {
                    newVal = Individual.CELL_EMPTY;
                } else {
                    do {
                        newVal = rand.nextInt(4); // 0..3
                    } while (newVal == currentVal);
                }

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
     * - Jika sel bebas, diacak ke kandidat valid (0 atau arah 1..4 yang tidak keluar batas papan)
     *   dengan peluang penghapusan berlebih agar kepadatan lolipop tetap terjaga.
     */
    private void mutateLollipopAnchor(Individual individual, double mutationRate,
                                      int[] initialClues, Random rand) {
        int[] chromosome = individual.getChromosome();
        int gridSize = individual.getGridSize();
        boolean isMutated = false;

        // Normalisasi probabilitas per sel terhadap luas papan agar tidak merusak struktur papan besar
        double normalizedCellRate = Math.min(mutationRate, (mutationRate * 36.0) / chromosome.length);

        for (int i = 0; i < chromosome.length; i++) {
            int clue = (initialClues != null) ? initialClues[i] : Individual.CELL_EMPTY;

            // Sel clue garis tidak pernah boleh ditempati kepala lingkaran
            if (clue == Individual.CELL_H_LINE || clue == Individual.CELL_V_LINE) {
                continue;
            }

            if (rand.nextDouble() < normalizedCellRate) {
                int r = i / gridSize;
                int c = i % gridSize;
                int currentVal = chromosome[i];
                List<Integer> validDirs = getValidDirections(r, c, gridSize);

                if (clue == Individual.CELL_CIRCLE) {
                    // Clue lingkaran wajib tetap punya tangkai: pilih arah lain yang valid
                    validDirs.remove(Integer.valueOf(currentVal));
                    if (!validDirs.isEmpty()) {
                        chromosome[i] = validDirs.get(rand.nextInt(validDirs.size()));
                        isMutated = true;
                    }
                } else if (currentVal != Individual.ANCHOR_NONE) {
                    // Hapus nilai saat ini dari kandidat jika masih ada pilihan lain
                    validDirs.remove(Integer.valueOf(currentVal));

                    // Jika sudah berisi lolipop: 65% peluang dihapus (ANCHOR_NONE), 35% diputar arahnya
                    if (validDirs.isEmpty() || rand.nextDouble() < 0.65) {
                        chromosome[i] = Individual.ANCHOR_NONE;
                    } else {
                        chromosome[i] = validDirs.get(rand.nextInt(validDirs.size()));
                    }
                    isMutated = true;
                } else {
                    // Jika sebelumnya kosong (ANCHOR_NONE): pasang lolipop baru dengan arah valid
                    if (!validDirs.isEmpty()) {
                        chromosome[i] = validDirs.get(rand.nextInt(validDirs.size()));
                        isMutated = true;
                    }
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
     * Mengembalikan daftar arah tangkai (1..4) yang valid secara batas papan dari sel (r, c).
     */
    private List<Integer> getValidDirections(int r, int c, int gridSize) {
        List<Integer> candidates = new ArrayList<>();

        // Filter arah tangkai agar tidak keluar dari batas papan
        if (r > 0) candidates.add(Individual.ANCHOR_UP);
        if (r < gridSize - 1) candidates.add(Individual.ANCHOR_DOWN);
        if (c > 0) candidates.add(Individual.ANCHOR_LEFT);
        if (c < gridSize - 1) candidates.add(Individual.ANCHOR_RIGHT);

        return candidates;
    }
}