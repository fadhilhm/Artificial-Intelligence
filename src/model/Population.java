package model;

import java.util.Arrays;

/**
 * Merepresentasikan sekumpulan individu (kandidat solusi papan Puzzle Lollipops)
 * dalam satu generasi Genetic Algorithm.
 */
public class Population {
    private Individual[] individuals;

    /**
     * Membuat populasi kosong dengan kapasitas tertentu.
     *
     * @param populationSize jumlah individu dalam populasi
     */
    public Population(int populationSize) {
        this.individuals = new Individual[populationSize];
    }

    /**
     * Membuat populasi dari array individu yang sudah ada.
     *
     * @param individuals array objek Individual
     */
    public Population(Individual[] individuals) {
        this.individuals = individuals;
    }

    /**
     * Menginisialisasi seluruh individu secara acak menggunakan tipe kromosom
     * default (LOLLIPOP_ANCHOR).
     *
     * @param ga instance GeneticAlgorithm yang menyimpan konfigurasi papan & RNG
     */
    public void initializeRandomPopulation(GeneticAlgorithm ga) {
        initializeRandomPopulation(ga, Individual.ChromosomeType.LOLLIPOP_ANCHOR);
    }

    /**
     * Menginisialisasi seluruh individu secara acak sesuai tipe representasi
     * kromosom Puzzle Lollipops (CELL_STATE atau LOLLIPOP_ANCHOR).
     *
     * @param ga   instance GeneticAlgorithm yang menyimpan konfigurasi papan & RNG
     * @param type tipe representasi kromosom
     */
    public void initializeRandomPopulation(GeneticAlgorithm ga, Individual.ChromosomeType type) {
        for (int i = 0; i < individuals.length; i++) {
            individuals[i] = ga.createRandomIndividual(type);
        }
    }

    public Individual getIndividual(int index) {
        return this.individuals[index];
    }

    public Individual[] getIndividuals() {
        return this.individuals;
    }

    public void setIndividual(int index, Individual individual) {
        this.individuals[index] = individual;
    }

    public int getPopulationSize() {
        return this.individuals.length;
    }

    /**
     * Mengurutkan individu berdasarkan fitness terbaik ke terburuk
     * (menggunakan implementasi Comparable pada kelas Individual).
     */
    public void sortByFitness() {
        Arrays.sort(this.individuals);
    }

    /**
     * Mengembalikan individu terbaik (indeks 0 setelah diurutkan).
     */
    public Individual getBestIndividual() {
        if (this.individuals == null || this.individuals.length == 0) {
            return null;
        }
        return this.individuals[0];
    }
}