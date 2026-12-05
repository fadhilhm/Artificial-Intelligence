package mutation;

import java.util.Random;
import model.Individual;

/**
 * Interface untuk operasi mutasi pada algoritma genetika puzzle Lollipops.
 */
public interface Mutation {

    /**
     * Melakukan mutasi pada kromosom sebuah individu dengan tetap menjaga petunjuk awal (clues).
     *
     * @param individual   Individu yang kromosomnya akan dimutasi.
     * @param mutationRate Probabilitas terjadinya mutasi (0.0 hingga 1.0).
     * @param initialClues Array 1D petunjuk awal papan (0 = kosong, 1 = lingkaran, 2 = garis H, 3 = garis V).
     *                     Dapat bernilai null jika tidak ada clue awal.
     * @param rand         Objek Random untuk membangkitkan angka acak.
     */
    void mutate(Individual individual, double mutationRate, int[] initialClues, Random rand);
}