package mutation;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import model.Individual;

/**
 * Implementasi mutasi dengan metode Single-Point Fine-Tune (Exploitation).
 * Mengubah 1 sel non-clue per individu (memutar arah tangkai, menggeser 1 petak,
 * atau menghapus/menambah 1 lolipop) agar struktur papan yang sudah baik tidak rusak
 * dan konvergensi lebih stabil.
 */
public class SinglePointTweakMutation implements Mutation {

    @Override
    public void mutate(Individual individual, double mutationRate,
                       int[] initialClues, Random rand) {
        // Probabilitas berlaku per individu (diperkuat minimal 3x mutationRate agar seimbang dengan mutasi per-sel)
        double effectiveRate = Math.min(0.85, mutationRate * 3.0);
        if (rand.nextDouble() >= effectiveRate) {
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
            tweakLollipopAnchor(chromosome, targetIdx, gridSize, initialClues, rand);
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
     * - Jika sudah ada kepala lolipop (1..4):
     *   1) Geser kepala lolipop 1 petak ke tetangga kosong (jika bukan clue O) untuk memutus Line of Sight, ATAU
     *   2) Putar arah tangkainya ke arah valid lain, ATAU
     *   3) Hapus lolipop tersebut (ANCHOR_NONE) jika bukan clue lingkaran.
     * - Jika sel masih kosong (0), pasang 1 lolipop baru dengan arah tangkai valid.
     */
    private void tweakLollipopAnchor(int[] chromosome, int idx, int gridSize, int[] initialClues, Random rand) {
        int r = idx / gridSize;
        int c = idx % gridSize;
        int currentVal = chromosome[idx];
        int clue = (initialClues != null) ? initialClues[idx] : Individual.CELL_EMPTY;

        List<Integer> validDirs = getValidDirs(r, c, gridSize);

        if (currentVal != Individual.ANCHOR_NONE) {
            // Jika bukan clue lingkaran, coba peluang 50% menggeser posisi kepala 1 petak ke tetangga kosong
            if (clue == Individual.CELL_EMPTY && rand.nextDouble() < 0.50) {
                List<Integer> emptyNeighbors = new ArrayList<>();
                int[][] deltas = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
                for (int[] d : deltas) {
                    int nr = r + d[0];
                    int nc = c + d[1];
                    if (nr >= 0 && nr < gridSize && nc >= 0 && nc < gridSize) {
                        int nIdx = nr * gridSize + nc;
                        int nClue = (initialClues != null) ? initialClues[nIdx] : Individual.CELL_EMPTY;
                        if (nClue == Individual.CELL_EMPTY && chromosome[nIdx] == Individual.ANCHOR_NONE) {
                            emptyNeighbors.add(nIdx);
                        }
                    }
                }

                if (!emptyNeighbors.isEmpty()) {
                    int targetNeighbor = emptyNeighbors.get(rand.nextInt(emptyNeighbors.size()));
                    int nr = targetNeighbor / gridSize;
                    int nc = targetNeighbor % gridSize;
                    List<Integer> neighborDirs = getValidDirs(nr, nc, gridSize);
                    if (!neighborDirs.isEmpty()) {
                        chromosome[idx] = Individual.ANCHOR_NONE;
                        chromosome[targetNeighbor] = neighborDirs.get(rand.nextInt(neighborDirs.size()));
                        return;
                    }
                }
            }

            // Putar arah tangkai ke arah lain atau hapus kepalanya (jika bukan clue O)
            List<Integer> options = new ArrayList<>(validDirs);
            options.remove(Integer.valueOf(currentVal));
            if (clue != Individual.CELL_CIRCLE) {
                options.add(Individual.ANCHOR_NONE);
            }
            if (!options.isEmpty()) {
                chromosome[idx] = options.get(rand.nextInt(options.size()));
            }
        } else {
            // Jika sebelumnya kosong (0), coba pasang lolipop baru
            if (!validDirs.isEmpty()) {
                chromosome[idx] = validDirs.get(rand.nextInt(validDirs.size()));
            }
        }
    }

    /**
     * Mengembalikan daftar arah tangkai (1..4) yang tidak keluar batas papan dari sel (r, c).
     */
    private List<Integer> getValidDirs(int r, int c, int gridSize) {
        List<Integer> validDirs = new ArrayList<>();
        if (r > 0) validDirs.add(Individual.ANCHOR_UP);
        if (r < gridSize - 1) validDirs.add(Individual.ANCHOR_DOWN);
        if (c > 0) validDirs.add(Individual.ANCHOR_LEFT);
        if (c < gridSize - 1) validDirs.add(Individual.ANCHOR_RIGHT);
        return validDirs;
    }
}