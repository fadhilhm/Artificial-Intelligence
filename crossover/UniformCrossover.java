package crossover;

import java.util.Random;
import model.Individual;

/**
 * Implementasi interface Crossover menggunakan metode Uniform Crossover (Exploration).
 * Setiap gen pada kromosom diundi secara independen (peluang 50%) untuk diwarisi
 * dari Parent 1 atau Parent 2, sehingga menghasilkan variasi kombinasi papan yang tinggi.
 */
public class UniformCrossover implements Crossover {

    @Override
    public Individual[] crossover(Individual parent1, Individual parent2, double crossoverRate,
                                  int[] initialClues, Random rand) {
        Individual[] offsprings = new Individual[2];

        int[] g1 = parent1.getChromosome();
        int[] g2 = parent2.getChromosome();
        int len = g1.length;
        int gridSize = parent1.getGridSize();

        if (rand.nextDouble() < crossoverRate && len > 1) {
            int[] c1 = new int[len];
            int[] c2 = new int[len];

            // Setiap indeks gen diundi secara bebas dengan probabilitas 50%
            for (int i = 0; i < len; i++) {
                if (rand.nextDouble() < 0.5) {
                    c1[i] = g1[i];
                    c2[i] = g2[i];
                } else {
                    c1[i] = g2[i];
                    c2[i] = g1[i];
                }
            }

            offsprings[0] = buildChild(c1, g1, gridSize, initialClues, parent1.getType());
            offsprings[1] = buildChild(c2, g2, gridSize, initialClues, parent1.getType());
        } else {
            // Jika tidak terjadi crossover, kembalikan salinan (clone) dari masing-masing parent
            offsprings[0] = parent1.getClone();
            offsprings[1] = parent2.getClone();
        }

        return offsprings;
    }

    /**
     * Membungkus array kromosom anak menjadi objek Individual dan memastikan
     * petunjuk awal (clues) tidak rusak.
     */
    private Individual buildChild(int[] raw, int[] fallbackParent, int gridSize,
                                  int[] initialClues, Individual.ChromosomeType type) {
        int[] repaired = enforceClues(raw, fallbackParent, initialClues, type);
        return new Individual(repaired, gridSize, type);
    }

    /**
     * Penjaga integritas clue awal agar tetap konsisten pada kromosom anak.
     */
    private int[] enforceClues(int[] raw, int[] fallbackParent, int[] initialClues,
                               Individual.ChromosomeType type) {
        if (initialClues == null) return raw;

        int[] fixed = raw.clone();
        for (int i = 0; i < fixed.length; i++) {
            int clue = initialClues[i];
            if (clue == Individual.CELL_EMPTY) continue;

            if (type == Individual.ChromosomeType.CELL_STATE) {
                fixed[i] = clue;
            } else {
                // LOLLIPOP_ANCHOR: clue garis tidak boleh menjadi kepala, clue lingkaran tidak boleh kosong
                if (clue == Individual.CELL_H_LINE || clue == Individual.CELL_V_LINE) {
                    fixed[i] = Individual.ANCHOR_NONE;
                } else if (clue == Individual.CELL_CIRCLE && fixed[i] == Individual.ANCHOR_NONE) {
                    fixed[i] = fallbackParent[i];
                }
            }
        }
        return fixed;
    }
}