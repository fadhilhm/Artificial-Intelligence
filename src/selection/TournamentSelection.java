package selection;

import java.util.Random;

import model.Individual;
import model.Population;

/**
 * Kelas ini mengimplementasikan teknik Tournament Selection (Seleksi Turnamen).
 * Cara kerjanya adalah mengambil sejumlah kecil individu secara acak dari populasi 
 * (sebanyak ukuran turnamen / k), lalu membandingkan nilai fitness mereka. 
 * Individu dengan nilai fitness tertinggi di kelompok kecil tersebut akan keluar sebagai pemenang.
 */
public class TournamentSelection implements Selection{
    private  int tournamentSize;

    /**
     * Konstruktor default dengan ukuran turnamen k = 4.
     */
    public TournamentSelection() {
        this.tournamentSize = 4;
    }

    public TournamentSelection(int tournamentSize){
        this.tournamentSize = tournamentSize;
    }

    @Override
    public Individual select(Population population, Random rand){
        int populationSize = population.getPopulationSize();

        // jika ukuran populasi lebih kecil, maka k menggunakan ukuran populasi
        int actualTournamentSize = Math.min(this.tournamentSize, populationSize);

        // individu terbaik
        Individual best = null;

        // melakukan perulangan sebanyak ukuran turnamen (k) untuk mengambil kandidat secara acak
        for(int i = 0; i < actualTournamentSize; i++){
            // Pilih indeks individu secara acak dari seluruh total populasi
            int randomIndex = rand.nextInt(populationSize);
            Individual competitor = population.getIndividual(randomIndex);
            
            // bandingkan fitness individu terbaik dengan individu lain
            if (best == null || competitor.getFitness() > best.getFitness()){
                best=competitor;
            }
        }

        return best;
    }
}