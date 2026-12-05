import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import crossover.BlockCrossover;
import crossover.Crossover;
import crossover.UniformCrossover;
import model.EvolutionModel;
import model.GeneticAlgorithm;
import model.Individual;
import model.Population;
import mutation.MultiCellRandomResetMutation;
import mutation.Mutation;
import mutation.SinglePointTweakMutation;
import selection.RankSelection;
import selection.Selection;
import selection.TournamentSelection;

/**
 * Kelas utama berbasis Command-Line (CLI) untuk menjalankan eksperimen dan pemecahan
 * Puzzle Lollipops menggunakan Genetic Algorithm dengan dukungan multithreading.
 */
public class Main {

    // ==================== KONSTANTA EKSPERIMEN & DIREKTORI ====================

    /** NPM ketua kelompok yang digunakan sebagai seed utama generator angka acak */
    private static final int NPM_KETUA = 25099;

    /** Jumlah random seed default per kombinasi (test case x model) */
    private static final int DEFAULT_SEED_COUNT = 30;

    /** Nama folder input papan, folder output hasil, dan file konfigurasi default */
    private static final String BOARD_DIR = "board";
    private static final String OUTPUT_DIR = "output";
    private static final String DEFAULT_CONFIG_FILE = "config.txt";
    private static final String DEFAULT_MODEL_FILE = "model.txt";

    /** Daftar ukuran grid papan yang didukung dalam dataset */
    private static final int[] VALID_SIZES = {6, 10, 15, 20};

    /** Batas waktu maksimal per satu kali percobaan GA (dalam milidetik) */
    private static final long MAX_TIME_PER_RUN_MS = 15_000L;

    /** Batas generasi stagnan tanpa peningkatan cost (diatur maksimal agar budget evaluasi terpakai penuh) */
    private static final int STAGNATION_LIMIT_GENERATIONS = Integer.MAX_VALUE;

    // ==================== STRUKTUR DATA INTERNAL ====================

    /**
     * Menyimpan hyperparameter Genetic Algorithm yang dibaca dari file konfigurasi.
     */
    static class GAConfig {
        int populationSize = 100;
        double crossoverRate = 0.80;
        double mutationRate = 0.05;
        double elitismRate = 0.20;

        @Override
        public String toString() {
            return String.format(Locale.US,
                    "PopSize=%d, Pc=%.2f, Pm=%.2f, Elitism=%.2f",
                    populationSize, crossoverRate, mutationRate, elitismRate);
        }
    }

    /**
     * Merepresentasikan satu file test case papan Puzzle Lollipops beserta metadata-nya.
     */
    static class BoardCase {
        final String fileName;
        final String caseId;
        final int gridSize;
        final String difficulty;
        final int caseNumber;
        final int evaluationBudget;
        final int[] initialClues;

        BoardCase(String fileName, String caseId, int gridSize, String difficulty,
                  int caseNumber, int evaluationBudget, int[] initialClues) {
            this.fileName = fileName;
            this.caseId = caseId;
            this.gridSize = gridSize;
            this.difficulty = difficulty;
            this.caseNumber = caseNumber;
            this.evaluationBudget = evaluationBudget;
            this.initialClues = initialClues;
        }
    }

    /**
     * Merepresentasikan satu kombinasi arsitektur/operator Genetic Algorithm
     * (Chromosome Representation, Parent Selection, Crossover, dan Mutation).
     */
    static class ModelConfig {
        final int modelId;
        final String modelCode;
        final Individual.ChromosomeType chromosomeType;
        final String selectionName;
        final String crossoverName;
        final String mutationName;

        ModelConfig(int modelId, Individual.ChromosomeType chromosomeType,
                    String selectionName, String crossoverName, String mutationName) {
            this.modelId = modelId;
            this.chromosomeType = chromosomeType;
            this.selectionName = selectionName;
            this.crossoverName = crossoverName;
            this.mutationName = mutationName;
            this.modelCode = String.format("M%02d_%s_%s_%s_%s",
                    modelId,
                    chromosomeType == Individual.ChromosomeType.CELL_STATE ? "CellState" : "Anchor",
                    selectionName,
                    crossoverName,
                    mutationName);
        }

        /** Membuat instance strategi seleksi sesuai konfigurasi model */
        Selection createSelection() {
            return "Rank".equals(selectionName) ? new RankSelection() : new TournamentSelection(4);
        }

        /** Membuat instance strategi crossover sesuai konfigurasi model */
        Crossover createCrossover() {
            return "Uniform".equals(crossoverName) ? new UniformCrossover() : new BlockCrossover();
        }

        /** Membuat instance strategi mutasi sesuai konfigurasi model */
        Mutation createMutation() {
            return "MultiReset".equals(mutationName)
                    ? new MultiCellRandomResetMutation()
                    : new SinglePointTweakMutation();
        }
    }

    /**
     * Menyimpan koordinat kepala lolipop (1-based) dan arah tangkainya untuk format output solusi.
     */
    static class LollipopPlacement {
        final int row1Based;
        final int col1Based;
        final String stickDir;

        LollipopPlacement(int row1Based, int col1Based, String stickDir) {
            this.row1Based = row1Based;
            this.col1Based = col1Based;
            this.stickDir = stickDir;
        }
    }

    /**
     * Menyimpan seluruh metrik hasil eksekusi dari satu percobaan GA (1 papan x 1 model x 1 seed).
     */
    static class RunResult {
        final BoardCase boardCase;
        final ModelConfig model;
        final GAConfig config;
        final int seedIndex;
        final int seedValue;
        final double bestCost;
        final double bestFitness;
        final boolean solved;
        final int evaluationsUsed;
        final int generationsRun;
        final long elapsedMs;
        final Individual bestIndividual;
        final List<LollipopPlacement> lollipops;

        RunResult(BoardCase boardCase, ModelConfig model, GAConfig config,
                  int seedIndex, int seedValue, double bestCost, double bestFitness,
                  boolean solved, int evaluationsUsed, int generationsRun, long elapsedMs,
                  Individual bestIndividual, List<LollipopPlacement> lollipops) {
            this.boardCase = boardCase;
            this.model = model;
            this.config = config;
            this.seedIndex = seedIndex;
            this.seedValue = seedValue;
            this.bestCost = bestCost;
            this.bestFitness = bestFitness;
            this.solved = solved;
            this.evaluationsUsed = evaluationsUsed;
            this.generationsRun = generationsRun;
            this.elapsedMs = elapsedMs;
            this.bestIndividual = bestIndividual;
            this.lollipops = lollipops;
        }

        /** Mengembalikan baris header untuk file rekap CSV */
        static String csvHeader() {
            return "case_id,grid_size,difficulty,case_num,model_id,model_code,"
                 + "chromosome_type,selection,crossover,mutation,"
                 + "pop_size,crossover_rate,mutation_rate,elitism_rate,eval_budget,"
                 + "seed_index,seed_value,lollipops_placed,best_cost,best_fitness,"
                 + "solved,evaluations_used,generations_run,elapsed_ms";
        }

        /** Mengonversi hasil satu percobaan menjadi satu baris format CSV */
        String toCsvRow() {
            return String.format(Locale.US,
                    "%s,%d,%s,%d,%d,%s,%s,%s,%s,%s,%d,%.4f,%.4f,%.4f,%d,%d,%d,%d,%.5f,%.8f,%b,%d,%d,%d",
                    boardCase.caseId,
                    boardCase.gridSize,
                    boardCase.difficulty,
                    boardCase.caseNumber,
                    model.modelId,
                    model.modelCode,
                    model.chromosomeType.name(),
                    model.selectionName,
                    model.crossoverName,
                    model.mutationName,
                    config.populationSize,
                    config.crossoverRate,
                    config.mutationRate,
                    config.elitismRate,
                    boardCase.evaluationBudget,
                    seedIndex,
                    seedValue,
                    lollipops.size(),
                    bestCost,
                    bestFitness,
                    solved,
                    evaluationsUsed,
                    generationsRun,
                    elapsedMs);
        }
    }

    /**
     * Menyimpan ringkasan metrik agregat per model atau per komponen operator untuk keperluan evaluasi.
     */
    static class ModelSummary {
        final ModelConfig model;
        final int totalRuns;
        final long solvedCount;
        final double solveRate;
        final double bestCost;
        final double meanCost;
        final double stdDevCost;
        final double avgEvaluations;
        final double avgElapsedMs;

        ModelSummary(ModelConfig model, List<RunResult> list) {
            this.model = model;
            this.totalRuns = list.size();
            this.solvedCount = list.stream().filter(r -> r.solved).count();
            this.solveRate = totalRuns == 0 ? 0.0 : (100.0 * solvedCount / totalRuns);
            this.bestCost = list.stream().mapToDouble(r -> r.bestCost).min().orElse(Double.MAX_VALUE);
            this.meanCost = list.stream().mapToDouble(r -> r.bestCost).average().orElse(0.0);

            double variance = list.stream()
                    .mapToDouble(r -> Math.pow(r.bestCost - this.meanCost, 2))
                    .average()
                    .orElse(0.0);
            this.stdDevCost = Math.sqrt(variance);
            this.avgEvaluations = list.stream().mapToDouble(r -> r.evaluationsUsed).average().orElse(0.0);
            this.avgElapsedMs = list.stream().mapToDouble(r -> r.elapsedMs).average().orElse(0.0);
        }
    }

    // ==================== ENTRY POINT (FULL CLI) ====================

    /**
     * Titik masuk utama program CLI.
     * Mem-parsing argumen perintah, memuat test case & konfigurasi, menjalankan eksperimen
     * secara paralel, lalu mengekspor log CSV dan file solusi terbaik per papan.
     */
    public static void main(String[] args) {
        // Gunakan Locale.US agar pemisah desimal selalu titik (.) pada output dan CSV
        Locale.setDefault(Locale.US);

        // Tampilkan panduan penggunaan jika pengguna meminta bantuan
        if (args.length > 0 && ("--help".equalsIgnoreCase(args[0]) || "-h".equalsIgnoreCase(args[0]))) {
            printUsage();
            return;
        }

        String mode;
        List<BoardCase> selectedCases = new ArrayList<>();
        int optionStartIndex;

        if (args.length == 0) {
            // Default tanpa opsi apa pun: jalankan seluruh test case di board/
            mode = "all";
            selectedCases = loadAllBoards();
            optionStartIndex = 0;
        } else {
            mode = args[0].toLowerCase();
            switch (mode) {
                case "single":
                    if (args.length < 2) {
                        System.err.println("[ERROR] Mode 'single' membutuhkan nama file board. Contoh: single n10_normal_02.txt 30seed");
                        printUsage();
                        return;
                    }
                    BoardCase single = loadSingleBoardByName(args[1]);
                    if (single != null) {
                        selectedCases.add(single);
                    }
                    optionStartIndex = 2;
                    break;

                case "size":
                    if (args.length < 2) {
                        System.err.println("[ERROR] Mode 'size' membutuhkan ukuran grid [6|10|15|20]. Contoh: size 6 30seed");
                        printUsage();
                        return;
                    }
                    try {
                        int targetSize = Integer.parseInt(args[1]);
                        selectedCases = loadBoardsBySizeGroup(targetSize);
                    } catch (NumberFormatException e) {
                        System.err.println("[ERROR] Ukuran grid harus berupa angka (6, 10, 15, atau 20).");
                        return;
                    }
                    optionStartIndex = 2;
                    break;

                case "random":
                    selectedCases = loadRandomMixedSizeBoards(NPM_KETUA);
                    optionStartIndex = 1;
                    break;

                case "all":
                    selectedCases = loadAllBoards();
                    optionStartIndex = 1;
                    break;

                default:
                    System.err.println("[ERROR] Mode tidak dikenal: '" + args[0] + "'");
                    printUsage();
                    return;
            }
        }

        // Validasi keberadaan file test case sebelum memulai eksperimen
        if (selectedCases.isEmpty()) {
            System.err.println("[ERROR] Tidak ada file test case yang ditemukan di folder '" + BOARD_DIR + "/'.");
            System.err.println("Pastikan format nama file sesuai: n{ukuran}_{kesulitan}_{nomor}.txt (contoh: n6_normal_01.txt)");
            return;
        }

        // Parsing argumen opsional: <N>seed, config=<file>, dan model=<file>
        int seedCount = DEFAULT_SEED_COUNT;
        String configPath = DEFAULT_CONFIG_FILE;
        String modelPath = DEFAULT_MODEL_FILE;

        for (int i = optionStartIndex; i < args.length; i++) {
            String token = args[i].trim();
            String lower = token.toLowerCase();

            if (lower.startsWith("config=")) {
                configPath = token.substring("config=".length()).trim();
            } else if (lower.startsWith("model=")) {
                modelPath = token.substring("model=".length()).trim();
            } else {
                int parsedSeeds = parseSeedCount(lower, -1);
                if (parsedSeeds > 0) {
                    seedCount = parsedSeeds;
                }
            }
        }

        // Muat hyperparameter, baca daftar model terpilih dari model.txt, dan bangkitkan array seed deterministik
        GAConfig config = loadConfig(configPath);
        List<ModelConfig> selectedModels = loadSelectedModels(modelPath);
        int[] seedsToRun = generateExperimentSeeds(NPM_KETUA, seedCount);

        // Pastikan folder output tersedia
        new File(OUTPUT_DIR).mkdirs();

        // Tampilkan ringkasan konfigurasi eksperimen di konsol
        System.out.println("=================================================================");
        System.out.println("     GENETIC ALGORITHM SOLVER & EXPERIMENT - PUZZLE LOLLIPOPS    ");
        System.out.println("=================================================================");
        System.out.println("Config File  : " + configPath + " -> " + config);
        System.out.println("Model File   : " + modelPath + " -> " + formatSelectedModelsSummary(selectedModels));
        System.out.println("Mode Kasus   : " + mode.toUpperCase() + " (" + selectedCases.size() + " papan)");
        System.out.println("Jumlah Seed  : " + seedCount + " seed");
        System.out.println("CPU Threads  : " + Runtime.getRuntime().availableProcessors() + " threads tersedia, dipakai " 
                            + (Runtime.getRuntime().availableProcessors() / 2 + 1) + " threads");

        System.out.println("\nDaftar Test Case yang Dijalankan:");
        for (BoardCase bc : selectedCases) {
            System.out.printf("  - %-20s (Ukuran: %dx%d, Tipe: %-6s, Budget: %d)%n",
                    bc.fileName, bc.gridSize, bc.gridSize, bc.difficulty, bc.evaluationBudget);
        }

        // Jalankan seluruh kombinasi percobaan secara multithreading
        List<RunResult> allResults = executeParallelExperiments(selectedCases, selectedModels, config, seedsToRun);

        // Simpan log lengkap eksperimen ke file CSV
        String csvPath = OUTPUT_DIR + File.separator + "hasil_eksperimen.csv";
        saveResultsToCsv(csvPath, allResults);

        // Ekspor file solusi terbaik untuk masing-masing test case (cetak grid jika 1 seed atau 1 papan)
        boolean printBoardToConsole = (seedCount == 1 || selectedCases.size() == 1);
        exportBestSolutionsPerCase(selectedCases, allResults, printBoardToConsole);

        // Tampilkan peringkat performa kombinasi model yang dijalankan
        printModelRanking(selectedModels, allResults);
    }

    /**
     * Menampilkan informasi sintaks dan contoh perintah CLI di terminal.
     */
    private static void printUsage() {
        System.out.println("Penggunaan CLI:");
        System.out.println("  java -cp bin Main [mode] [parameter] [opsi_seed] [config=<file>] [model=<file>]");
        System.out.println("\nDefault (tanpa argumen):");
        System.out.println("  java -cp bin Main    : Menjalankan SEMUA test case x model di model.txt x 30 seed");
        System.out.println("\nMode yang tersedia:");
        System.out.println("  single <nama_file>   : Jalankan 1 test case (misal: n10_normal_02.txt)");
        System.out.println("  size <6|10|15|20>    : Jalankan semua test case pada ukuran grid tertentu");
        System.out.println("  random               : Jalankan 3 kasus normal + 2 kasus hard acak dari berbagai ukuran");
        System.out.println("  all                  : Jalankan seluruh test case di folder board/");
        System.out.println("\nContoh Perintah:");
        System.out.println("  java -cp bin Main");
        System.out.println("  java -cp bin Main single n6_hard_01.txt 1seed");
        System.out.println("  java -cp bin Main size 6 30seed");
        System.out.println("  java -cp bin Main random 20seed");
        System.out.println("  java -cp bin Main all 30seed config=config_pop250.txt model=model.txt");
    }

    // ==================== EKSEKUSI MULTITHREADING ====================

    /**
     * Menjalankan seluruh kombinasi (test case x model x seed) secara paralel
     * memanfaatkan seluruh core CPU yang tersedia melalui FixedThreadPool.
     */
    private static List<RunResult> executeParallelExperiments(List<BoardCase> cases,
                                                            List<ModelConfig> models,
                                                            GAConfig config,
                                                            int[] seeds) {
        int totalTasks = cases.size() * models.size() * seeds.length;
        int numThreads = Runtime.getRuntime().availableProcessors() / 2 + 1;
        ExecutorService executor = Executors.newFixedThreadPool(numThreads);

        System.out.printf("%nMemulai eksekusi %d percobaan menggunakan %d thread...%n", totalTasks, numThreads);
        long batchStartTime = System.currentTimeMillis();

        List<Callable<RunResult>> callables = new ArrayList<>(totalTasks);
        AtomicInteger completedCounter = new AtomicInteger(0);

        // Daftarkan setiap kombinasi (papan, model, seed) sebagai tugas paralel independen
        for (BoardCase bc : cases) {
            for (ModelConfig model : models) {
                for (int sIdx = 0; sIdx < seeds.length; sIdx++) {
                    final int seedIndex = sIdx;
                    final int seedVal = seeds[sIdx];

                    callables.add(() -> {
                        RunResult res = runSingleGA(bc, model, config, seedIndex, seedVal);
                        int done = completedCounter.incrementAndGet();
                        if (done % 100 == 0 || done == totalTasks) {
                            System.out.printf("  [Progres] %d / %d selesai (%.1f%%)%n",
                                    done, totalTasks, (100.0 * done / totalTasks));
                        }
                        return res;
                    });
                }
            }
        }

        List<RunResult> results = new ArrayList<>(totalTasks);
        try {
            // Eksekusi seluruh antrean tugas dan kumpulkan hasilnya
            List<Future<RunResult>> futures = executor.invokeAll(callables);
            for (Future<RunResult> f : futures) {
                results.add(f.get());
            }
        } catch (InterruptedException | ExecutionException e) {
            System.err.println("Terjadi kesalahan saat eksekusi multithreading: " + e.getMessage());
            Thread.currentThread().interrupt();
        } finally {
            executor.shutdown();
        }

        long totalElapsed = System.currentTimeMillis() - batchStartTime;
        System.out.printf("Eksekusi paralel selesai dalam %.2f detik.%n", totalElapsed / 1000.0);
        return results;
    }

    /**
     * Menjalankan satu siklus hidup lengkap Genetic Algorithm untuk satu test case,
     * satu kombinasi operator model, dan satu random seed.
     */
    private static RunResult runSingleGA(BoardCase bc, ModelConfig model, GAConfig config,
                                         int seedIndex, int seedValue) {
        long startTime = System.currentTimeMillis();

        // Inisialisasi mesin GA dengan parameter dan operator yang ditentukan
        GeneticAlgorithm ga = new GeneticAlgorithm(
                bc.gridSize,
                bc.initialClues,
                config.crossoverRate,
                config.mutationRate,
                config.elitismRate,
                seedValue,
                model.createSelection(),
                model.createCrossover(),
                model.createMutation(),
                EvolutionModel.GENERATIONAL
        );

        // Bangkitkan populasi awal secara acak sesuai tipe representasi kromosom
        Population population = new Population(config.populationSize);
        for (int i = 0; i < config.populationSize; i++) {
            population.setIndividual(i, ga.createRandomIndividual(model.chromosomeType));
        }

        // Evaluasi populasi awal dan urutkan dari fitness tertinggi
        ga.evaluatePopulation(population);
        population.sortByFitness();

        Individual globalBest = population.getIndividual(0).getClone();
        double lastBestCost = globalBest.getCost();
        int stagnantGenerations = 0;
        int generationsRun = 0;

        // Loop evolusi hingga budget evaluasi habis, solusi valid ditemukan, atau timeout
        while (ga.getEvaluationCount() < bc.evaluationBudget) {
            if (ga.isSolved(globalBest)) {
                break;
            }
            if ((System.currentTimeMillis() - startTime) >= MAX_TIME_PER_RUN_MS) {
                break;
            }
            if (stagnantGenerations >= STAGNATION_LIMIT_GENERATIONS) {
                break;
            }

            ga.evolveStep(population);
            generationsRun++;

            population.sortByFitness();
            Individual currentBest = population.getIndividual(0);

            // Simpan individu terbaik sepanjang sejarah evolusi (elitism global)
            if (currentBest.getCost() < globalBest.getCost()) {
                globalBest = currentBest.getClone();
            }

            // Pantau jumlah generasi stagnan
            if (Math.abs(globalBest.getCost() - lastBestCost) < 1e-9) {
                stagnantGenerations++;
            } else {
                lastBestCost = globalBest.getCost();
                stagnantGenerations = 0;
            }
        }

        long elapsedMs = System.currentTimeMillis() - startTime;
        List<LollipopPlacement> lollipops = extractLollipops(globalBest, bc.gridSize);

        return new RunResult(
                bc, model, config, seedIndex, seedValue,
                globalBest.getCost(), globalBest.getFitness(),
                ga.isSolved(globalBest), ga.getEvaluationCount(),
                generationsRun, elapsedMs, globalBest, lollipops
        );
    }

    // ==================== OUTPUT SOLUSI & REKAP CSV ====================

    /**
     * Mengekstrak daftar posisi lolipop (koordinat kepala 1-based & arah tangkai)
     * dari papan 2D hasil terjemahan kromosom individu terbaik.
     */
    private static List<LollipopPlacement> extractLollipops(Individual ind, int n) {
        int[][] grid = ind.decodeBoard().grid;
        List<LollipopPlacement> list = new ArrayList<>();

        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                if (grid[r][c] == Individual.CELL_CIRCLE) {
                    String dir = "NONE";
                    if (r > 0 && grid[r - 1][c] == Individual.CELL_V_LINE) dir = "UP";
                    else if (r < n - 1 && grid[r + 1][c] == Individual.CELL_V_LINE) dir = "DOWN";
                    else if (c > 0 && grid[r][c - 1] == Individual.CELL_H_LINE) dir = "LEFT";
                    else if (c < n - 1 && grid[r][c + 1] == Individual.CELL_H_LINE) dir = "RIGHT";

                    // Konversi indeks 0-based ke koordinat 1-based sesuai spesifikasi output
                    list.add(new LollipopPlacement(r + 1, c + 1, dir));
                }
            }
        }
        return list;
    }

    /**
     * Menampilkan ringkasan statistik per test case di konsol serta menyimpan
     * file solusi terbaik (solusi_<case_id>.txt) ke folder output/.
     */
    private static void exportBestSolutionsPerCase(List<BoardCase> cases,
                                                   List<RunResult> allResults,
                                                   boolean printBoardToConsole) {
        System.out.println("\n=== RINGKASAN HASIL PER TEST CASE ===");
        System.out.printf("%-18s %-8s %12s %12s %12s %10s%n",
                "Test Case", "Grid", "Mean Cost", "Best Cost", "Solve Rate", "Lollipops");
        System.out.println("-----------------------------------------------------------------------------");

        for (BoardCase bc : cases) {
            List<RunResult> caseResults = new ArrayList<>();
            for (RunResult r : allResults) {
                if (r.boardCase.caseId.equals(bc.caseId)) {
                    caseResults.add(r);
                }
            }
            if (caseResults.isEmpty()) continue;

            // Cari run dengan bestCost terendah di antara seluruh model dan seed untuk papan ini
            RunResult bestRun = Collections.min(caseResults, Comparator.comparingDouble(r -> r.bestCost));
            double meanCost = caseResults.stream().mapToDouble(r -> r.bestCost).average().orElse(0.0);
            double solveRate = 100.0 * caseResults.stream().filter(r -> r.solved).count() / caseResults.size();

            String gridStr = bc.gridSize + "x" + bc.gridSize;
            String solveRateStr = String.format(Locale.US, "%.1f%%", solveRate);

            System.out.printf(Locale.US, "%-18s %-8s %12.5f %12.5f %12s %10d%n",
                    bc.caseId, gridStr, meanCost, bestRun.bestCost, solveRateStr, bestRun.lollipops.size());

            // Tulis solusi terbaik ke file teks
            String outFileName = OUTPUT_DIR + File.separator + "solusi_" + bc.caseId + ".txt";
            writeSolutionFile(outFileName, bestRun);

            // Cetak detail koordinat & visualisasi ASCII papan jika dijalankan dalam mode ringkas
            if (printBoardToConsole) {
                System.out.println("\n--- Detail Keluaran Solusi (" + bc.caseId + " | Model: " + bestRun.model.modelCode + ") ---");
                System.out.printf(Locale.US, "%d %.5f%n", bestRun.lollipops.size(), bestRun.bestCost);
                for (LollipopPlacement lp : bestRun.lollipops) {
                    System.out.printf("%d %d %s%n", lp.row1Based, lp.col1Based, lp.stickDir);
                }
                System.out.println("\nVisualisasi Papan Solusi Terbaik:");
                printDecodedBoard(bestRun.bestIndividual.decodeBoard().grid, bc.gridSize);
            }
        }
    }

    /**
     * Menulis file output solusi individual sesuai format tugas beserta komentar visualisasi grid.
     */
    private static void writeSolutionFile(String filePath, RunResult bestRun) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(filePath))) {
            // Baris pertama: jumlah lolipop terpasang dan nilai best cost (5 desimal)
            pw.printf(Locale.US, "%d %.5f%n", bestRun.lollipops.size(), bestRun.bestCost);

            // Baris berikutnya: daftar koordinat dan arah tangkai setiap lolipop
            for (LollipopPlacement lp : bestRun.lollipops) {
                pw.printf("%d %d %s%n", lp.row1Based, lp.col1Based, lp.stickDir);
            }

            // Tambahkan informasi model dan visualisasi papan sebagai referensi tambahan
            pw.println("\n# Model: " + bestRun.model.modelCode);
            pw.println("# Visualisasi Grid Solusi:");
            int[][] grid = bestRun.bestIndividual.decodeBoard().grid;
            int n = bestRun.boardCase.gridSize;
            for (int r = 0; r < n; r++) {
                StringBuilder sb = new StringBuilder();
                for (int c = 0; c < n; c++) {
                    sb.append(cellToChar(grid[r][c]));
                }
                pw.println(sb);
            }
        } catch (IOException e) {
            System.err.println("Gagal menulis file solusi " + filePath + ": " + e.getMessage());
        }
    }

    /**
     * Mengelompokkan hasil berdasarkan kombinasi model dan mencetak tabel peringkat
     * lengkap dengan metrik Solve Rate, Best Cost, Mean Cost, Std Dev, Avg Evals, dan Avg Time,
     * serta ringkasan evaluasi per komponen operator.
     */
    private static void printModelRanking(List<ModelConfig> models, List<RunResult> results) {
        Map<Integer, List<RunResult>> grouped = new LinkedHashMap<>();
        for (ModelConfig m : models) grouped.put(m.modelId, new ArrayList<>());
        for (RunResult r : results) grouped.get(r.model.modelId).add(r);

        // Hitung ringkasan statistik untuk setiap kombinasi model
        List<ModelSummary> summaries = new ArrayList<>();
        for (ModelConfig m : models) {
            summaries.add(new ModelSummary(m, grouped.get(m.modelId)));
        }

        // Urutkan berdasarkan Solve Rate tertinggi -> Mean Cost terendah -> Best Cost terendah -> Avg Evals terendah
        summaries.sort(Comparator
                .comparingDouble((ModelSummary s) -> s.solveRate).reversed()
                .thenComparingDouble(s -> s.meanCost)
                .thenComparingDouble(s -> s.bestCost)
                .thenComparingDouble(s -> s.avgEvaluations));

        System.out.println("\n=== PERINGKAT KOMBINASI MODEL (PRIORITAS: SOLVE RATE TERTINGGI, LALU MEAN COST TERENDAH) ===");
        System.out.printf("%-4s %-47s %-16s %11s %11s %11s %10s %11s%n",
                "Rank", "Model Code", "Solve Rate", "Best Cost", "Mean Cost", "Std Dev", "Avg Evals", "Avg Time");
        System.out.println("--------------------------------------------------------------------------------------------------------------------------------");
        for (int i = 0; i < summaries.size(); i++) {
            ModelSummary s = summaries.get(i);
            String ratioStr = "(" + s.solvedCount + "/" + s.totalRuns + ")";
            String solveInfo = String.format(Locale.US, "%5.1f%% %-9s", s.solveRate, ratioStr);
            String timeInfo = String.format(Locale.US, "%.1f ms", s.avgElapsedMs);

            System.out.printf(Locale.US, "%-4d %-47s %-16s %11.5f %11.5f %11.5f %10.0f %11s%n",
                    (i + 1),
                    s.model.modelCode,
                    solveInfo,
                    s.bestCost,
                    s.meanCost,
                    s.stdDevCost,
                    s.avgEvaluations,
                    timeInfo);
        }

        // Cetak perbandingan agregat per kategori operator (Kromosom, Seleksi, Crossover, Mutasi)
        printOperatorBreakdown(results);
    }

    /**
     * Mencetak ringkasan performa rata-rata berdasarkan masing-masing faktor operator GA
     * untuk mempermudah analisis perbandingan antar-komponen.
     */
    private static void printOperatorBreakdown(List<RunResult> results) {
        System.out.println("\n=== EVALUASI RATA-RATA PER KOMPONEN OPERATOR ===");
        System.out.printf("%-22s %-15s %11s %12s %12s %11s %11s%n",
                "Kategori", "Komponen", "Solve Rate", "Best Cost", "Mean Cost", "Avg Evals", "Avg Time");
        System.out.println("----------------------------------------------------------------------------------------------------");

        printCategoryRows("Representasi Kromosom", results,
                r -> r.model.chromosomeType == Individual.ChromosomeType.CELL_STATE ? "CellState" : "Anchor");
        printCategoryRows("Parent Selection", results, r -> r.model.selectionName);
        printCategoryRows("Crossover", results, r -> r.model.crossoverName);
        printCategoryRows("Mutation", results, r -> r.model.mutationName);
    }

    /**
     * Helper untuk mengelompokkan dan mencetak baris statistik per nilai komponen dalam satu kategori.
     */
    private static void printCategoryRows(String categoryName,
                                          List<RunResult> results,
                                          Function<RunResult, String> classifier) {
        Map<String, List<RunResult>> byComponent = new LinkedHashMap<>();
        for (RunResult r : results) {
            String key = classifier.apply(r);
            byComponent.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
        }

        boolean firstRow = true;
        for (Map.Entry<String, List<RunResult>> entry : byComponent.entrySet()) {
            List<RunResult> list = entry.getValue();
            long solvedCount = list.stream().filter(r -> r.solved).count();
            double solveRate = list.isEmpty() ? 0.0 : (100.0 * solvedCount / list.size());
            double bestCost = list.stream().mapToDouble(r -> r.bestCost).min().orElse(0.0);
            double meanCost = list.stream().mapToDouble(r -> r.bestCost).average().orElse(0.0);
            double avgEvals = list.stream().mapToDouble(r -> r.evaluationsUsed).average().orElse(0.0);
            double avgTimeMs = list.stream().mapToDouble(r -> r.elapsedMs).average().orElse(0.0);

            String solveStr = String.format(Locale.US, "%.1f%%", solveRate);
            String timeStr = String.format(Locale.US, "%.1f ms", avgTimeMs);

            System.out.printf(Locale.US, "%-22s %-15s %11s %12.5f %12.5f %11.0f %11s%n",
                    firstRow ? categoryName : "",
                    entry.getKey(),
                    solveStr,
                    bestCost,
                    meanCost,
                    avgEvals,
                    timeStr);
            firstRow = false;
        }
        System.out.println("----------------------------------------------------------------------------------------------------");
    }

    /**
     * Menyimpan seluruh baris catatan eksperimen ke dalam satu file CSV.
     */
    private static void saveResultsToCsv(String filePath, List<RunResult> results) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(filePath))) {
            pw.println(RunResult.csvHeader());
            for (RunResult r : results) {
                pw.println(r.toCsvRow());
            }
            System.out.println("\n[CSV] Seluruh hasil eksperimen disimpan ke: " + filePath
                    + " (" + results.size() + " baris)");
        } catch (IOException e) {
            System.err.println("Gagal menyimpan CSV: " + e.getMessage());
        }
    }

    // ==================== PEMBACAAN CONFIG, MODEL & FILE BOARD ====================

    /**
     * Membaca hyperparameter GA dari file konfigurasi (format key=value maupun 4 angka berurutan).
     * Jika file tidak ditemukan, otomatis membuat file config.txt berisi nilai default.
     */
    private static GAConfig loadConfig(String configPath) {
        GAConfig cfg = new GAConfig();
        File file = new File(configPath);

        // Buat file konfigurasi default otomatis jika belum tersedia
        if (!file.exists()) {
            System.out.println("[INFO] File '" + configPath + "' tidak ditemukan. Membuat konfigurasi default...");
            try (PrintWriter pw = new PrintWriter(new FileWriter(file))) {
                pw.println("# Konfigurasi Hyperparameter Genetic Algorithm - Puzzle Lollipops");
                pw.println("population_size=100");
                pw.println("crossover_rate=0.80");
                pw.println("mutation_rate=0.05");
                pw.println("elitism_rate=0.20");
            } catch (IOException ignored) {
            }
            return cfg;
        }

        List<Double> rawNumbers = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                // Abaikan baris kosong dan komentar
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue;

                if (line.contains("=") || line.contains(":")) {
                    // Parsing format key=value atau key:value
                    String[] parts = line.split("[=:]", 2);
                    String key = parts[0].trim().toLowerCase();
                    double val = Double.parseDouble(parts[1].trim());

                    if (key.contains("pop")) cfg.populationSize = (int) Math.round(val);
                    else if (key.contains("cross") || key.equals("pc")) cfg.crossoverRate = val;
                    else if (key.contains("mut") || key.equals("pm")) cfg.mutationRate = val;
                    else if (key.contains("elit") || key.equals("e")) cfg.elitismRate = val;
                } else {
                    // Alternatif: parsing daftar angka mentah berurutan
                    for (String token : line.split("\\s+")) {
                        rawNumbers.add(Double.parseDouble(token));
                    }
                }
            }

            if (rawNumbers.size() >= 4) {
                cfg.populationSize = (int) Math.round(rawNumbers.get(0));
                cfg.crossoverRate = rawNumbers.get(1);
                cfg.mutationRate = rawNumbers.get(2);
                cfg.elitismRate = rawNumbers.get(3);
            }
        } catch (Exception e) {
            System.err.println("[PERINGATAN] Format " + configPath + " kurang valid (" + e.getMessage()
                    + "), menggunakan nilai default.");
        }
        return cfg;
    }

    /**
     * Membaca daftar kombinasi model yang akan dijalankan dari file model.txt.
     * Mendukung nilai 'all' (semua 16 model), kode pendek (M01..M16 / 1..16),
     * maupun nama lengkap (misal M09_Anchor_Rank_Uniform_MultiReset).
     * Jika file tidak ditemukan, otomatis membuat model.txt default berisi 'all'.
     */
    private static List<ModelConfig> loadSelectedModels(String modelPath) {
        List<ModelConfig> all16 = buildAll16Models();
        File file = new File(modelPath);

        // Buat file model.txt default otomatis jika belum tersedia
        if (!file.exists()) {
            System.out.println("[INFO] File '" + modelPath + "' tidak ditemukan. Membuat konfigurasi model default (all)...");
            try (PrintWriter pw = new PrintWriter(new FileWriter(file))) {
                pw.println("# Pilihan Model Genetic Algorithm - Puzzle Lollipops");
                pw.println("# Tulis 'all' untuk menjalankan seluruh 16 kombinasi model (M01 - M16),");
                pw.println("# atau tulis daftar kode model yang diinginkan (dipisahkan baris baru / koma).");
                pw.println("# Contoh:");
                pw.println("#   M09");
                pw.println("#   M11");
                pw.println("#   M15");
                pw.println("#");
                pw.println("# Daftar Kode Model Tersedia:");
                for (ModelConfig m : all16) {
                    pw.println("#   " + m.modelCode);
                }
                pw.println("all");
            } catch (IOException ignored) {
            }
            return all16;
        }

        Map<Integer, ModelConfig> selectedMap = new LinkedHashMap<>();
        Pattern idPattern = Pattern.compile("(?i)^m?0?(\\d{1,2})(?:_.*)?$");

        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                // Hapus komentar inline (# atau //) jika ada
                int hashIdx = line.indexOf('#');
                if (hashIdx >= 0) line = line.substring(0, hashIdx);
                int slashIdx = line.indexOf("//");
                if (slashIdx >= 0) line = line.substring(0, slashIdx);

                line = line.trim();
                if (line.isEmpty()) continue;

                for (String rawToken : line.split("[,\\s]+")) {
                    String token = rawToken.trim();
                    if (token.isEmpty()) continue;

                    if ("all".equalsIgnoreCase(token)) {
                        return all16;
                    }

                    ModelConfig matched = null;

                    // Cocokkan berdasarkan nama lengkap modelCode terlebih dahulu
                    for (ModelConfig m : all16) {
                        if (m.modelCode.equalsIgnoreCase(token)) {
                            matched = m;
                            break;
                        }
                    }

                    // Jika belum cocok, ekstrak nomor ID model (misal M09, m9, atau 9)
                    if (matched == null) {
                        Matcher matcher = idPattern.matcher(token);
                        if (matcher.matches()) {
                            int id = Integer.parseInt(matcher.group(1));
                            if (id >= 1 && id <= all16.size()) {
                                matched = all16.get(id - 1);
                            }
                        }
                    }

                    if (matched != null) {
                        selectedMap.put(matched.modelId, matched);
                    } else {
                        System.err.println("[PERINGATAN] Kode model '" + token + "' di " + modelPath + " tidak dikenal dan dilewati.");
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[PERINGATAN] Gagal membaca " + modelPath + " (" + e.getMessage()
                    + "), menjalankan semua 16 model.");
            return all16;
        }

        if (selectedMap.isEmpty()) {
            System.err.println("[PERINGATAN] Tidak ada model valid yang dipilih di " + modelPath
                    + ", menjalankan semua 16 model.");
            return all16;
        }

        return new ArrayList<>(selectedMap.values());
    }

    /**
     * Memuat satu file test case berdasarkan nama file di dalam folder board/.
     */
    private static BoardCase loadSingleBoardByName(String rawInput) {
        String cleanName = new File(rawInput).getName();
        if (!cleanName.endsWith(".txt")) {
            cleanName += ".txt";
        }
        File f = new File(BOARD_DIR, cleanName);
        if (!f.exists()) {
            System.err.println("[ERROR] File tidak ditemukan: " + f.getPath());
            return null;
        }
        return parseBoardFile(f);
    }

    /**
     * Memuat seluruh test case (3 normal + 2 hard) untuk ukuran grid tertentu.
     */
    private static List<BoardCase> loadBoardsBySizeGroup(int size) {
        List<BoardCase> list = new ArrayList<>();
        for (int num = 1; num <= 3; num++) {
            BoardCase bc = resolveAndLoadBoard(size, "normal", num);
            if (bc != null) list.add(bc);
        }
        for (int num = 1; num <= 2; num++) {
            BoardCase bc = resolveAndLoadBoard(size, "hard", num);
            if (bc != null) list.add(bc);
        }
        return list;
    }

    /**
     * Memilih 3 papan normal dan 2 papan hard secara acak (deterministik berdasarkan seed)
     * dari seluruh ukuran grid yang tersedia.
     */
    private static List<BoardCase> loadRandomMixedSizeBoards(int seed) {
        List<BoardCase> all = loadAllBoards();
        List<BoardCase> normals = new ArrayList<>();
        List<BoardCase> hards = new ArrayList<>();

        for (BoardCase bc : all) {
            if ("normal".equalsIgnoreCase(bc.difficulty)) normals.add(bc);
            else if ("hard".equalsIgnoreCase(bc.difficulty)) hards.add(bc);
        }

        Random rnd = new Random(seed);
        Collections.shuffle(normals, rnd);
        Collections.shuffle(hards, rnd);

        List<BoardCase> selected = new ArrayList<>();
        selected.addAll(normals.subList(0, Math.min(3, normals.size())));
        selected.addAll(hards.subList(0, Math.min(2, hards.size())));
        return selected;
    }

    /**
     * Memuat seluruh 20 test case dari semua ukuran grid (6, 10, 15, dan 20).
     */
    private static List<BoardCase> loadAllBoards() {
        List<BoardCase> all = new ArrayList<>();
        for (int size : VALID_SIZES) {
            all.addAll(loadBoardsBySizeGroup(size));
        }
        return all;
    }

    /**
     * Mencari file papan dengan penamaan 2 digit (01) maupun 1 digit (1) lalu mem-parsing isinya.
     */
    private static BoardCase resolveAndLoadBoard(int size, String difficulty, int num) {
        String nameTwoDigits = String.format("n%d_%s_%02d.txt", size, difficulty, num);
        File f1 = new File(BOARD_DIR, nameTwoDigits);
        if (f1.exists()) {
            return parseBoardFile(f1);
        }

        String nameOneDigit = String.format("n%d_%s_%d.txt", size, difficulty, num);
        File f2 = new File(BOARD_DIR, nameOneDigit);
        if (f2.exists()) {
            return parseBoardFile(f2);
        }
        return null;
    }

    /**
     * Membaca file teks papan Puzzle Lollipops menjadi objek BoardCase berisi array initialClues 1D.
     */
    private static BoardCase parseBoardFile(File file) {
        String fileName = file.getName();
        String caseId = fileName.endsWith(".txt")
                ? fileName.substring(0, fileName.length() - 4)
                : fileName;

        // Ekstrak tingkat kesulitan dan nomor kasus dari nama file (n{size}_{difficulty}_{num})
        String difficulty = "normal";
        int caseNumber = 1;
        String[] nameParts = caseId.split("_");
        if (nameParts.length >= 3) {
            difficulty = nameParts[1].toLowerCase();
            try {
                caseNumber = Integer.parseInt(nameParts[2]);
            } catch (NumberFormatException ignored) {
            }
        }

        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String firstLine = br.readLine();
            if (firstLine == null) return null;

            // Baris pertama berisi ukuran sisi grid N
            int gridSize = Integer.parseInt(firstLine.trim().split("\\s+")[0]);
            int[] clues = new int[gridSize * gridSize];

            // Baca N baris berikutnya dan konversi simbol karakter menjadi kode konstanta sel
            for (int r = 0; r < gridSize; r++) {
                String rowStr = br.readLine();
                if (rowStr == null) {
                    throw new IOException("Baris grid kurang dari " + gridSize + " pada " + fileName);
                }
                rowStr = rowStr.trim();
                for (int c = 0; c < gridSize; c++) {
                    char ch = rowStr.charAt(c);
                    int val = Individual.CELL_EMPTY;
                    if (ch == 'O' || ch == 'o') val = Individual.CELL_CIRCLE;
                    else if (ch == '-') val = Individual.CELL_H_LINE;
                    else if (ch == '|') val = Individual.CELL_V_LINE;
                    clues[r * gridSize + c] = val;
                }
            }

            int budget = getBudgetForSize(gridSize);
            return new BoardCase(fileName, caseId, gridSize, difficulty, caseNumber, budget, clues);
        } catch (Exception e) {
            System.err.println("Gagal membaca file board " + fileName + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * Menentukan batas maksimal evaluasi fitness (evaluation budget) berdasarkan ukuran grid papan.
     */
    private static int getBudgetForSize(int gridSize) {
        if (gridSize <= 6) return 20_000;
        if (gridSize <= 10) return 100_000;
        if (gridSize <= 15) return 400_000;
        return 1_000_000;
    }

    // ==================== HELPER & VISUALISASI ====================

    /**
     * Membuat ringkasan teks daftar model yang terpilih untuk ditampilkan pada header konsol.
     */
    private static String formatSelectedModelsSummary(List<ModelConfig> selectedModels) {
        if (selectedModels.size() == 16) {
            return "Semua 16 Kombinasi Model (M01 - M16)";
        }
        List<String> codes = new ArrayList<>();
        for (ModelConfig m : selectedModels) {
            codes.add(String.format("M%02d", m.modelId));
        }
        return selectedModels.size() + " Model Terpilih (" + String.join(", ", codes) + ")";
    }

    /**
     * Mengekstrak jumlah seed dari argumen CLI berpola '<N>seed' (misal '30seed' -> 30).
     */
    private static int parseSeedCount(String scopeArg, int fallback) {
        if ("single_seed".equals(scopeArg)) {
            return 1;
        }
        Matcher m = Pattern.compile("(\\d+)seed").matcher(scopeArg);
        if (m.find()) {
            return Math.max(1, Integer.parseInt(m.group(1)));
        }
        return fallback;
    }

    /**
     * Membangkitkan daftar random seed eksperimen secara deterministik menggunakan NPM ketua
     * pada rentang [0, 2^16].
     */
    private static int[] generateExperimentSeeds(int npmKetua, int count) {
        Random rand = new Random(npmKetua);
        int[] seeds = new int[count];
        int batas = 1 << 16; // 2^16 = 65536
        for (int i = 0; i < count; i++) {
            seeds[i] = rand.nextInt(batas + 1);
        }
        return seeds;
    }

    /**
     * Membentuk seluruh 16 kombinasi model Genetic Algorithm (2^4) dari hasil
     * perkalian kartesian 2 representasi kromosom, 2 seleksi, 2 crossover, dan 2 mutasi.
     */
    private static List<ModelConfig> buildAll16Models() {
        Individual.ChromosomeType[] types = {
            Individual.ChromosomeType.CELL_STATE,
            Individual.ChromosomeType.LOLLIPOP_ANCHOR
        };
        String[] selections = {"Rank", "Tournament4"};
        String[] crossovers = {"Uniform", "Block"};
        String[] mutations = {"MultiReset", "SingleTweak"};

        List<ModelConfig> models = new ArrayList<>();
        int id = 1;
        for (Individual.ChromosomeType t : types) {
            for (String s : selections) {
                for (String c : crossovers) {
                    for (String m : mutations) {
                        models.add(new ModelConfig(id++, t, s, c, m));
                    }
                }
            }
        }
        return models;
    }

    /**
     * Mencetak representasi visual grid papan solusi ke terminal dalam bentuk karakter ASCII.
     */
    private static void printDecodedBoard(int[][] grid, int n) {
        for (int r = 0; r < n; r++) {
            StringBuilder sb = new StringBuilder("  ");
            for (int c = 0; c < n; c++) {
                sb.append(cellToChar(grid[r][c])).append(' ');
            }
            System.out.println(sb);
        }
    }

    /**
     * Mengonversi kode konstanta nilai sel menjadi karakter tampilan papan ('O', '-', '|', atau '.').
     */
    private static char cellToChar(int cellVal) {
        switch (cellVal) {
            case Individual.CELL_CIRCLE: return 'O';
            case Individual.CELL_H_LINE: return '-';
            case Individual.CELL_V_LINE: return '|';
            default:                     return '.';
        }
    }
}