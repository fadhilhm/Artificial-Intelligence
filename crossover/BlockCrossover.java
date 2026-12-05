package crossover;

import java.util.Random;
import model.Individual;

/**
 * Implementasi interface Crossover menggunakan metode 2D Block / Sub-Grid Crossover (Exploitation).
 * Memilih area persegi panjang acak pada papan 2D dan menukarnya secara utuh antar-induk
 * agar pasangan kepala-tangkai serta jarak aman lolipop di dalam area tersebut tetap terjaga.
 */
public class BlockCrossover implements Crossover {

    @Override
    public Individual[] crossover(Individual parent1, Individual parent2, double crossoverRate,
                                  int[] initialClues, Random rand) {
        Individual[] offsprings = new Individual[2];

        int[] g1 = parent1.getChromosome();
        int[] g2 = parent2.getChromosome();
        int len = g1.length;
        int gridSize = parent1.getGridSize();

        if (rand.nextDouble() < crossoverRate && gridSize > 1) {
            int[] c1 = new int[len];
            int[] c2 = new int[len];

            // Tentukan ukuran blok persegi panjang acak (minimal 1x1, maksimal (N-1)x(N-1))
            int blockHeight = rand.nextInt(gridSize - 1) + 1;
            int blockWidth = rand.nextInt(gridSize - 1) + 1;

            // Tentukan titik sudut kiri atas blok
            int startRow = rand.nextInt(gridSize - blockHeight + 1);
            int startCol = rand.nextInt(gridSize - blockWidth + 1);
            int endRow = startRow + blockHeight - 1;
            int endCol = startCol + blockWidth - 1;

            for (int i = 0; i < len; i++) {
                int r = i / gridSize;
                int c = i % gridSize;

                boolean insideBlock = (r >= startRow && r <= endRow) && (c >= startCol && c <= endCol);

                if (insideBlock) {
                    // Di dalam area blok: tukar gen antar parent
                    c1[i] = g2[i];
                    c2[i] = g1[i];
                } else {
                    // Di luar area blok: pertahankan gen dari parent masing-masing
                    c1[i] = g1[i];
                    c2[i] = g2[i];
                }
            }

            offsprings[0] = buildChild(c1, g1, gridSize, initialClues, parent1.getType());
            offsprings[1] = buildChild(c2, g2, gridSize, initialClues, parent1.getType());
        } else {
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