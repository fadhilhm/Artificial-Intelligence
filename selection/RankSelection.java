package selection;

import java.util.Arrays;
import java.util.Random;

import model.Individual;
import model.Population;

/**
 * Kelas ini mengimplementasikan teknik Rank-Based Selection (Seleksi Berbasis Peringkat).
 * Cocok untuk menjaga Exploration karena peluang terpilih ditentukan oleh urutan peringkat,
 * bukan selisih nilai fitness mentah—sehingga individu super tidak langsung memonopoli populasi.
 */
public class RankSelection implements Selection {

    @Override
    public Individual select(Population population, Random rand) {
        int populationSize = population.getPopulationSize();
        if (populationSize == 0) {
            return null;
        }
        if (populationSize == 1) {
            return population.getIndividual(0);
        }

        // Salin referensi individu ke array lokal agar urutan asli di Population tidak berubah
        Individual[] rankedIndividuals = new Individual[populationSize];
        for (int i = 0; i < populationSize; i++) {
            rankedIndividuals[i] = population.getIndividual(i);
        }

        // Urutkan dari fitness terbesar (indeks 0) ke terkecil (indeks populationSize - 1)
        // sesuai implementasi compareTo() pada kelas Individual
        Arrays.sort(rankedIndividuals);

        // Hitung total bobot peringkat: 1 + 2 + ... + N = N * (N + 1) / 2
        double totalRank = (double) populationSize * (populationSize + 1) / 2.0;

        // Putar roulette berdasarkan bobot peringkat
        double randomSlice = rand.nextDouble() * totalRank;
        double cumulativeRank = 0.0;

        for (int i = 0; i < populationSize; i++) {
            // Indeks 0 (fitness tertinggi) mendapat peringkat tertinggi (populationSize)
            // Indeks terakhir (fitness terendah) mendapat peringkat terendah (1)
            int rank = populationSize - i;
            cumulativeRank += rank;

            if (cumulativeRank >= randomSlice) {
                return rankedIndividuals[i];
            }
        }

        // Fallback jika terjadi pembulatan floating-point
        return rankedIndividuals[0];
    }
}