package crossover;

import java.util.Random;
import model.Individual;

/**
 * Interface ini mendefinisikan kontrak utama untuk berbagai strategi
 * persilangan (crossover) pada Algoritma Genetik puzzle Lollipops.
 */
public interface Crossover {
    /**
     * Melakukan persilangan antara dua individu induk (parent) untuk menghasilkan
     * dua individu keturunan (offspring/children).
     *
     * @param parent1       Individu induk pertama (Parent 1)
     * @param parent2       Individu induk kedua (Parent 2)
     * @param crossoverRate Probabilitas crossover (misal 0.8 atau 80%)
     * @param initialClues  Array 1D petunjuk awal papan (0 = kosong, 1 = lingkaran, 2 = garis H, 3 = garis V).
     *                      Dapat bernilai null jika tidak ada clue awal.
     * @param rand          Objek Random untuk pengundian peluang acak
     * @return              Array berisi dua objek Individual baru hasil keturunan
     */
    Individual[] crossover(Individual parent1, Individual parent2, double crossoverRate,
                           int[] initialClues, Random rand);
}