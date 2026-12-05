package model;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import crossover.Crossover;
import mutation.Mutation;
import selection.Selection;

public class GeneticAlgorithm {

    // Bobot penalti pelanggaran aturan Lollipops (cost = 0 berarti solusi valid 100%)
    private static final double PENALTY_CLUE_MISMATCH = 100.0; // Clue awal berubah / tidak terpenuhi
    private static final double PENALTY_COLLISION     = 50.0;  // Tangkai keluar batas / menabrak bagian lain
    private static final double PENALTY_INCOMPLETE    = 30.0;  // Lingkaran atau garis tidak membentuk 1 lolipop utuh
    private static final double PENALTY_TOUCHING      = 25.0;  // Dua lolipop berbeda bersentuhan secara ortogonal
    private static final double PENALTY_LINE_OF_SIGHT = 15.0;  // Bagian sejenis saling melihat dalam 1 baris/kolom

    // Parameter masalah puzzle Lollipops
    private int gridSize;
    private int[] initialClues;

    // Hyperparameter GA
    private double crossoverRate;
    private double mutationRate;
    private double elitismRate;
    private Random rand;

    // Strategi modular
    private Selection selectionStrategy;
    private Crossover crossoverStrategy;
    private Mutation mutationStrategy;
    private EvolutionModel evolutionModel;

    // State runtime (evaluationCount hanya untuk logging, bukan penghenti)
    private int evaluationCount;

    /**
     * Menginisialisasi mesin GA untuk puzzle Lollipops dengan parameter masalah,
     * hyperparameter, dan strategi operator.
     */
    public GeneticAlgorithm(int gridSize, int[] initialClues,
                            double crossoverRate, double mutationRate, double elitismRate, long seed,
                            Selection selectionStrategy, Crossover crossoverStrategy, Mutation mutationStrategy,
                            EvolutionModel evolutionModel) {
        this.gridSize = gridSize;
        this.initialClues = initialClues;
        this.crossoverRate = crossoverRate;
        this.mutationRate = mutationRate;
        this.elitismRate = elitismRate;
        this.rand = new Random(seed);

        this.selectionStrategy = selectionStrategy;
        this.crossoverStrategy = crossoverStrategy;
        this.mutationStrategy = mutationStrategy;
        this.evolutionModel = evolutionModel;

        this.evaluationCount = 0;
    }

    // ==================== INISIALISASI INDIVIDU ====================

    /**
     * Helper untuk membangkitkan satu individu acak awal yang sudah mematuhi
     * clue awal dan batas papan (berguna saat membentuk populasi awal).
     */
    public Individual createRandomIndividual(Individual.ChromosomeType type) {
        int len = gridSize * gridSize;
        int[] chromosome = new int[len];

        double anchorSpawnProb = 0.20; // ~20% sel menjadi kepala lolipop di generasi awal
        double cellEmptyProb = 0.65;   // ~65% sel kosong di generasi awal

        for (int i = 0; i < len; i++) {
            int clue = (initialClues != null) ? initialClues[i] : Individual.CELL_EMPTY;

            if (type == Individual.ChromosomeType.CELL_STATE) {
                if (clue != Individual.CELL_EMPTY) {
                    chromosome[i] = clue;
                } else if (rand.nextDouble() < cellEmptyProb) {
                    chromosome[i] = Individual.CELL_EMPTY;
                } else {
                    chromosome[i] = 1 + rand.nextInt(3); // CIRCLE (1), H_LINE (2), atau V_LINE (3)
                }
            } else {
                // LOLLIPOP_ANCHOR
                if (clue == Individual.CELL_H_LINE || clue == Individual.CELL_V_LINE) {
                    chromosome[i] = Individual.ANCHOR_NONE;
                } else if (clue != Individual.CELL_CIRCLE && rand.nextDouble() >= anchorSpawnProb) {
                    chromosome[i] = Individual.ANCHOR_NONE;
                } else {
                    int r = i / gridSize;
                    int c = i % gridSize;
                    List<Integer> candidates = new ArrayList<>();
                    if (r > 0) candidates.add(Individual.ANCHOR_UP);
                    if (r < gridSize - 1) candidates.add(Individual.ANCHOR_DOWN);
                    if (c > 0) candidates.add(Individual.ANCHOR_LEFT);
                    if (c < gridSize - 1) candidates.add(Individual.ANCHOR_RIGHT);

                    chromosome[i] = candidates.isEmpty()
                            ? Individual.ANCHOR_NONE
                            : candidates.get(rand.nextInt(candidates.size()));
                }
            }
        }

        return new Individual(chromosome, gridSize, type);
    }

    // ==================== EVALUASI ====================

    /**
     * Mengevaluasi satu individu berdasarkan seluruh aturan puzzle Lollipops:
     * 1. Kesesuaian dengan petunjuk awal (initialClues)
     * 2. Bebas tabrakan geometris (collisions pada LOLLIPOP_ANCHOR)
     * 3. Setiap lingkaran dan garis membentuk tepat 1 lolipop utuh (1 kepala + 1 tangkai)
     * 4. Antar-lolipop tidak bersentuhan secara ortogonal
     * 5. Aturan pandangan (line of sight) di setiap baris dan kolom
     */
    private void evaluateIndividual(Individual ind) {
        Individual.DecodedBoard decoded = ind.decodeBoard();
        int[][] grid = decoded.grid;
        double cost = 0.0;

        // 1. Penalti tabrakan saat decoding (khusus LOLLIPOP_ANCHOR)
        cost += decoded.collisions * PENALTY_COLLISION;

        // 2. Cek kesesuaian petunjuk awal (initialClues)
        if (initialClues != null) {
            for (int i = 0; i < initialClues.length; i++) {
                int clue = initialClues[i];
                if (clue != Individual.CELL_EMPTY) {
                    int r = i / gridSize;
                    int c = i % gridSize;
                    if (grid[r][c] != clue) {
                        cost += PENALTY_CLUE_MISMATCH;
                    }
                }
            }
        }

        // 3. Cek keutuhan setiap lolipop (Aturan 1) & larangan bersentuhan ortogonal (Aturan 2)
        for (int r = 0; r < gridSize; r++) {
            for (int c = 0; c < gridSize; c++) {
                int cell = grid[r][c];
                if (cell == Individual.CELL_EMPTY) continue;

                if (cell == Individual.CELL_CIRCLE) {
                    int validSticks = 0;
                    int invalidTouches = 0;

                    // Atas & Bawah hanya sah jika berisi garis vertikal (|)
                    if (r > 0 && grid[r - 1][c] != Individual.CELL_EMPTY) {
                        if (grid[r - 1][c] == Individual.CELL_V_LINE) validSticks++;
                        else invalidTouches++;
                    }
                    if (r < gridSize - 1 && grid[r + 1][c] != Individual.CELL_EMPTY) {
                        if (grid[r + 1][c] == Individual.CELL_V_LINE) validSticks++;
                        else invalidTouches++;
                    }
                    // Kiri & Kanan hanya sah jika berisi garis horizontal (—)
                    if (c > 0 && grid[r][c - 1] != Individual.CELL_EMPTY) {
                        if (grid[r][c - 1] == Individual.CELL_H_LINE) validSticks++;
                        else invalidTouches++;
                    }
                    if (c < gridSize - 1 && grid[r][c + 1] != Individual.CELL_EMPTY) {
                        if (grid[r][c + 1] == Individual.CELL_H_LINE) validSticks++;
                        else invalidTouches++;
                    }

                    if (validSticks == 0) {
                        cost += PENALTY_INCOMPLETE; // Lingkaran tanpa tangkai
                    } else if (validSticks > 1) {
                        cost += (validSticks - 1) * PENALTY_INCOMPLETE; // Satu kepala terhubung > 1 tangkai
                    }
                    cost += invalidTouches * PENALTY_TOUCHING;

                } else if (cell == Individual.CELL_H_LINE) {
                    int validHeads = 0;
                    int invalidTouches = 0;

                    // Kiri & Kanan sah jika berisi kepala lingkaran (O)
                    if (c > 0 && grid[r][c - 1] != Individual.CELL_EMPTY) {
                        if (grid[r][c - 1] == Individual.CELL_CIRCLE) validHeads++;
                        else invalidTouches++;
                    }
                    if (c < gridSize - 1 && grid[r][c + 1] != Individual.CELL_EMPTY) {
                        if (grid[r][c + 1] == Individual.CELL_CIRCLE) validHeads++;
                        else invalidTouches++;
                    }
                    // Atas & Bawah tidak boleh menyentuh bagian apa pun
                    if (r > 0 && grid[r - 1][c] != Individual.CELL_EMPTY) invalidTouches++;
                    if (r < gridSize - 1 && grid[r + 1][c] != Individual.CELL_EMPTY) invalidTouches++;

                    if (validHeads == 0) {
                        cost += PENALTY_INCOMPLETE; // Garis horizontal tanpa kepala
                    } else if (validHeads > 1) {
                        cost += (validHeads - 1) * PENALTY_INCOMPLETE; // Garis diapit 2 kepala
                    }
                    cost += invalidTouches * PENALTY_TOUCHING;

                } else if (cell == Individual.CELL_V_LINE) {
                    int validHeads = 0;
                    int invalidTouches = 0;

                    // Atas & Bawah sah jika berisi kepala lingkaran (O)
                    if (r > 0 && grid[r - 1][c] != Individual.CELL_EMPTY) {
                        if (grid[r - 1][c] == Individual.CELL_CIRCLE) validHeads++;
                        else invalidTouches++;
                    }
                    if (r < gridSize - 1 && grid[r + 1][c] != Individual.CELL_EMPTY) {
                        if (grid[r + 1][c] == Individual.CELL_CIRCLE) validHeads++;
                        else invalidTouches++;
                    }
                    // Kiri & Kanan tidak boleh menyentuh bagian apa pun
                    if (c > 0 && grid[r][c - 1] != Individual.CELL_EMPTY) invalidTouches++;
                    if (c < gridSize - 1 && grid[r][c + 1] != Individual.CELL_EMPTY) invalidTouches++;

                    if (validHeads == 0) {
                        cost += PENALTY_INCOMPLETE; // Garis vertikal tanpa kepala
                    } else if (validHeads > 1) {
                        cost += (validHeads - 1) * PENALTY_INCOMPLETE; // Garis diapit 2 kepala
                    }
                    cost += invalidTouches * PENALTY_TOUCHING;
                }
            }
        }

        // 4. Cek aturan pandangan / Line of Sight (Aturan 3)
        // Per baris
        for (int r = 0; r < gridSize; r++) {
            int lastSeenType = Individual.CELL_EMPTY;
            for (int c = 0; c < gridSize; c++) {
                int current = grid[r][c];
                if (current == Individual.CELL_EMPTY) continue; // Kotak kosong bukan penghalang

                if (current == lastSeenType) {
                    cost += PENALTY_LINE_OF_SIGHT;
                }
                lastSeenType = current;
            }
        }

        // Per kolom
        for (int c = 0; c < gridSize; c++) {
            int lastSeenType = Individual.CELL_EMPTY;
            for (int r = 0; r < gridSize; r++) {
                int current = grid[r][c];
                if (current == Individual.CELL_EMPTY) continue;

                if (current == lastSeenType) {
                    cost += PENALTY_LINE_OF_SIGHT;
                }
                lastSeenType = current;
            }
        }

        ind.setCost(cost);
        // Jika cost == 0 (solusi ditemukan), fitness bernilai tepat 1.0
        ind.setFitness(1.0 / (1.0 + cost));

        evaluationCount++;
    }

    /**
     * Mengevaluasi seluruh individu di dalam populasi.
     */
    public void evaluatePopulation(Population population) {
        Individual[] individuals = population.getIndividuals();
        for (int i = 0; i < individuals.length; i++) {
            evaluateIndividual(individuals[i]);
        }
    }

    /**
     * Mengecek apakah individu sudah menyelesaikan puzzle tanpa satu pun pelanggaran.
     */
    public boolean isSolved(Individual ind) {
        return ind.getCost() == 0.0;
    }

    public int getEvaluationCount() {
        return evaluationCount;
    }

    private int computeEliteCount(int populationSize) {
        return (int) (populationSize * elitismRate);
    }

    // ==================== EVOLUSI ====================

    /**
     * Menjalankan satu langkah evolusi sesuai model yang dipilih:
     * generational atau steady-state.
     */
    public void evolveStep(Population population) {
        if (evolutionModel == EvolutionModel.GENERATIONAL) {
            evolveGenerational(population);
        } else {
            evolveSteadyState(population);
        }
    }

    /**
     * Evolusi model generational:
     * 1. Individu elite disalin langsung tanpa evaluasi ulang.
     * 2. Sisa populasi diisi anak hasil seleksi, crossover, dan mutasi.
     * 3. Setiap anak baru dievaluasi.
     * 4. Populasi lama digantikan seluruhnya oleh generasi baru.
     */
    private void evolveGenerational(Population population) {
        int populationSize = population.getPopulationSize();
        Population nextGen = new Population(populationSize);

        population.sortByFitness();
        int eliteCount = computeEliteCount(populationSize);

        // Elitism: salin individu terbaik tanpa evaluasi ulang
        for (int i = 0; i < eliteCount; i++) {
            nextGen.setIndividual(i, population.getIndividual(i).getClone());
        }

        int idx = eliteCount;
        while (idx < populationSize) {
            Individual p1 = selectionStrategy.select(population, rand);
            Individual p2 = selectionStrategy.select(population, rand);

            Individual[] children = crossoverStrategy.crossover(p1, p2, crossoverRate, initialClues, rand);

            mutationStrategy.mutate(children[0], mutationRate, initialClues, rand);
            if (idx + 1 < populationSize) {
                mutationStrategy.mutate(children[1], mutationRate, initialClues, rand);
            }

            evaluateIndividual(children[0]);
            nextGen.setIndividual(idx++, children[0]);

            if (idx < populationSize) {
                evaluateIndividual(children[1]);
                nextGen.setIndividual(idx++, children[1]);
            }
        }

        for (int i = 0; i < populationSize; i++) {
            population.setIndividual(i, nextGen.getIndividual(i));
        }
    }

    /**
     * Evolusi model steady-state:
     * 1. Dua induk dipilih, lalu crossover dan mutasi menghasilkan satu anak.
     * 2. Anak dievaluasi.
     * 3. Jika anak lebih baik dari individu terburuk dan bukan bagian elite,
     *    anak menggantikan individu terburuk tersebut.
     */
    private void evolveSteadyState(Population population) {
        Individual p1 = selectionStrategy.select(population, rand);
        Individual p2 = selectionStrategy.select(population, rand);

        Individual[] children = crossoverStrategy.crossover(
                p1, p2, crossoverRate, initialClues, rand);

        mutationStrategy.mutate(children[0], mutationRate, initialClues, rand);

        evaluateIndividual(children[0]);

        population.sortByFitness();
        int populationSize = population.getPopulationSize();
        int worstIdx = populationSize - 1;
        int eliteCount = computeEliteCount(populationSize);

        // Individu top e% tidak boleh digantikan
        if (worstIdx < eliteCount) {
            return;
        }

        if (children[0].getFitness() > population.getIndividual(worstIdx).getFitness()) {
            population.setIndividual(worstIdx, children[0]);
        }
    }
}