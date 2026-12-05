package model;

import java.util.Arrays;

public class Individual implements Comparable<Individual> {

    // Tipe representasi kromosom. Default LOLLIPOP_ANCHOR agar struktur lolipop otomatis valid.
    public enum ChromosomeType { CELL_STATE, LOLLIPOP_ANCHOR }

    // Konstanta isi sel pada papan hasil decode (dipakai oleh kedua tipe & evaluator)
    public static final int CELL_EMPTY  = 0; // Kosong (·)
    public static final int CELL_CIRCLE = 1; // Kepala lingkaran (O)
    public static final int CELL_H_LINE = 2; // Tangkai horizontal (—)
    public static final int CELL_V_LINE = 3; // Tangkai vertikal (|)

    // Konstanta nilai gen khusus untuk tipe LOLLIPOP_ANCHOR
    public static final int ANCHOR_NONE  = 0; // Tidak ada kepala lolipop di sel ini
    public static final int ANCHOR_UP    = 1; // Kepala di (r, c), tangkai ke Atas (r-1, c)
    public static final int ANCHOR_DOWN  = 2; // Kepala di (r, c), tangkai ke Bawah (r+1, c)
    public static final int ANCHOR_LEFT  = 3; // Kepala di (r, c), tangkai ke Kiri (r, c-1)
    public static final int ANCHOR_RIGHT = 4; // Kepala di (r, c), tangkai ke Kanan (r, c+1)

    // chromosome: panjang = gridSize * gridSize (misal papan 6x6 -> panjang 36)
    // - CELL_STATE     : isi 0..3 (merepresentasikan status sel secara langsung)
    // - LOLLIPOP_ANCHOR: isi 0..4 (merepresentasikan posisi kepala O & arah tangkainya)
    private int[] chromosome;
    private int gridSize;
    private double cost;
    private double fitness;
    private ChromosomeType type;

    /**
     * Objek pembungkus hasil terjemahan kromosom ke papan 2D beserta jumlah
     * tabrakan geometris (khusus LOLLIPOP_ANCHOR saat tangkai keluar papan/tumpang tindih).
     */
    public static class DecodedBoard {
        public final int[][] grid;
        public final int collisions;

        public DecodedBoard(int[][] grid, int collisions) {
            this.grid = grid;
            this.collisions = collisions;
        }
    }

    /**
     * @param gridSize ukuran sisi papan (misal 6 untuk papan 6x6)
     */
    public Individual(int gridSize) {
        this.gridSize = gridSize;
        this.chromosome = new int[gridSize * gridSize];
        this.cost = 0.0;
        this.fitness = 0.0;
        this.type = ChromosomeType.LOLLIPOP_ANCHOR;
    }

    /**
     * Konstruktor kosong dengan tipe representasi eksplisit
     */
    public Individual(int gridSize, ChromosomeType type) {
        this.gridSize = gridSize;
        this.chromosome = new int[gridSize * gridSize];
        this.cost = 0.0;
        this.fitness = 0.0;
        this.type = type;
    }

    /**
     * @param chromosome kromosom dari input luar (default LOLLIPOP_ANCHOR)
     * @param gridSize   ukuran sisi papan
     */
    public Individual(int[] chromosome, int gridSize) {
        this.chromosome = chromosome;
        this.gridSize = gridSize;
        this.cost = 0.0;
        this.fitness = 0.0;
        this.type = ChromosomeType.LOLLIPOP_ANCHOR;
    }

    /**
     * Konstruktor dengan tipe eksplisit, dipakai oleh crossover/mutation
     * supaya anak membawa tipe yang sama dengan parent.
     */
    public Individual(int[] chromosome, int gridSize, ChromosomeType type) {
        this.chromosome = chromosome;
        this.gridSize = gridSize;
        this.cost = 0.0;
        this.fitness = 0.0;
        this.type = type;
    }

    public void setChromosome(int[] chromosome) {
        this.chromosome = chromosome;
    }

    public int[] getChromosome() {
        return chromosome;
    }

    public int getGridSize() {
        return gridSize;
    }

    public ChromosomeType getType() {
        return type;
    }

    /**
     * Menerjemahkan kromosom menjadi papan 2D.
     * - CELL_STATE     : langsung memetakan array 1D ke grid 2D (collisions selalu 0).
     * - LOLLIPOP_ANCHOR: menggambar kepala O dan tangkai sesuai arah, sekaligus
     *                    menghitung penalti jika tangkai keluar batas atau menabrak bagian lain.
     */
    public DecodedBoard decodeBoard() {
        int[][] grid = new int[gridSize][gridSize];

        if (type == ChromosomeType.CELL_STATE) {
            for (int i = 0; i < chromosome.length; i++) {
                grid[i / gridSize][i % gridSize] = chromosome[i];
            }
            return new DecodedBoard(grid, 0);
        }

        // Proses decoding untuk tipe LOLLIPOP_ANCHOR
        int collisions = 0;

        for (int i = 0; i < chromosome.length; i++) {
            int gene = chromosome[i];
            if (gene == ANCHOR_NONE) continue;

            int r = i / gridSize;
            int c = i % gridSize;

            // Tentukan koordinat dan jenis garis tangkai berdasarkan arah
            int stickR = r;
            int stickC = c;
            int stickType = CELL_EMPTY;

            switch (gene) {
                case ANCHOR_UP:
                    stickR = r - 1;
                    stickType = CELL_V_LINE;
                    break;
                case ANCHOR_DOWN:
                    stickR = r + 1;
                    stickType = CELL_V_LINE;
                    break;
                case ANCHOR_LEFT:
                    stickC = c - 1;
                    stickType = CELL_H_LINE;
                    break;
                case ANCHOR_RIGHT:
                    stickC = c + 1;
                    stickType = CELL_H_LINE;
                    break;
            }

            // Validasi batas papan & tabrakan secara atomik agar tidak menggambar tangkai tanpa kepala
            boolean headOccupied = (grid[r][c] != CELL_EMPTY);
            boolean stickOutOfBounds = (stickR < 0 || stickR >= gridSize || stickC < 0 || stickC >= gridSize);
            boolean stickOccupied = !stickOutOfBounds && (grid[stickR][stickC] != CELL_EMPTY);

            if (headOccupied) {
                collisions++; // Tabrakan: sel kepala sudah ditempati tangkai/kepala lolipop lain
            }
            if (stickOutOfBounds || stickOccupied) {
                collisions++; // Tangkai keluar dari batas papan atau menabrak bagian lain
            }

            if (!headOccupied && !stickOutOfBounds && !stickOccupied) {
                grid[r][c] = CELL_CIRCLE;
                grid[stickR][stickC] = stickType;
            }
        }

        return new DecodedBoard(grid, collisions);
    }

    public double getCost() {
        return cost;
    }

    public void setCost(double cost) {
        this.cost = cost;
    }

    public double getFitness() {
        return fitness;
    }

    public void setFitness(double fitness) {
        this.fitness = fitness;
    }

    /**
     * @return objek Individual yang baru dan identik
     */
    public Individual getClone() {
        Individual clone = new Individual(
            Arrays.copyOf(this.chromosome, this.chromosome.length),
            this.gridSize,
            this.type
        );
        clone.setCost(this.cost);
        clone.setFitness(this.fitness);
        return clone;
    }

    // Sort dari fitness terbesar ke terkecil
    @Override
    public int compareTo(Individual other) {
        return Double.compare(other.fitness, this.fitness);
    }
}