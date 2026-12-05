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

    private static final int NPM_KETUA = 25099;
    private static final int DEFAULT_SEED_COUNT = 30;

    private static final String BOARD_DIR = "board";
    private static final String OUTPUT_DIR = "output";
    private static final String DEFAULT_CONFIG_FILE = "config.txt";

    private static final int[] VALID_SIZES = {6, 10, 15, 20};
    private static final long MAX_TIME_PER_RUN_MS = 15_000L;
    private static final int STAGNATION_LIMIT_GENERATIONS = 200;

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

        Selection createSelection() {
            return "Rank".equals(selectionName) ? new RankSelection() : new TournamentSelection(4);
        }

        Crossover createCrossover() {
            return "Uniform".equals(crossoverName) ? new UniformCrossover() : new BlockCrossover();
        }

        Mutation createMutation() {
            return "MultiReset".equals(mutationName)
                    ? new MultiCellRandomResetMutation()
                    : new SinglePointTweakMutation();
        }
    }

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

        static String csvHeader() {
            return "case_id,grid_size,difficulty,case_num,model_id,model_code,"
                 + "chromosome_type,selection,crossover,mutation,"
                 + "pop_size,crossover_rate,mutation_rate,elitism_rate,eval_budget,"
                 + "seed_index,seed_value,lollipops_placed,best_cost,best_fitness,"
                 + "solved,evaluations_used,generations_run,elapsed_ms";
        }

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

    // ==================== ENTRY POINT (FULL CLI) ====================

    public static void main(String[] args) {
        Locale.setDefault(Locale.US);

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

        if (selectedCases.isEmpty()) {
            System.err.println("[ERROR] Tidak ada file test case yang ditemukan di folder '" + BOARD_DIR + "/'.");
            System.err.println("Pastikan format nama file sesuai: n{ukuran}_{kesulitan}_{nomor}.txt (contoh: n6_normal_01.txt)");
            return;
        }

        // Parsing argumen opsional: <N>seed dan config=<file>
        int seedCount = DEFAULT_SEED_COUNT;
        String configPath = DEFAULT_CONFIG_FILE;

        for (int i = optionStartIndex; i < args.length; i++) {
            String token = args[i].trim();
            String lower = token.toLowerCase();

            if (lower.startsWith("config=")) {
                configPath = token.substring("config=".length()).trim();
            } else {
                int parsedSeeds = parseSeedCount(lower, -1);
                if (parsedSeeds > 0) {
                    seedCount = parsedSeeds;
                }
            }
        }

        GAConfig config = loadConfig(configPath);
        List<ModelConfig> all16Models = buildAll16Models();
        int[] seedsToRun = generateExperimentSeeds(NPM_KETUA, seedCount);

        new File(OUTPUT_DIR).mkdirs();

        System.out.println("=================================================================");
        System.out.println("     GENETIC ALGORITHM SOLVER & EXPERIMENT - PUZZLE LOLLIPOPS    ");
        System.out.println("=================================================================");
        System.out.println("Config File  : " + configPath + " -> " + config);
        System.out.println("Model GA     : Semua 16 Kombinasi Model (M01 - M16)");
        System.out.println("Mode Kasus   : " + mode.toUpperCase() + " (" + selectedCases.size() + " papan)");
        System.out.println("Jumlah Seed  : " + seedCount + " seed");
        System.out.println("CPU Threads  : " + Runtime.getRuntime().availableProcessors() + " core tersedia");

        System.out.println("\nDaftar Test Case yang Dijalankan:");
        for (BoardCase bc : selectedCases) {
            System.out.printf("  - %-20s (Ukuran: %dx%d, Tipe: %-6s, Budget: %d)%n",
                    bc.fileName, bc.gridSize, bc.gridSize, bc.difficulty, bc.evaluationBudget);
        }

        List<RunResult> allResults = executeParallelExperiments(selectedCases, all16Models, config, seedsToRun);

        String csvPath = OUTPUT_DIR + File.separator + "hasil_eksperimen.csv";
        saveResultsToCsv(csvPath, allResults);

        boolean printBoardToConsole = (seedCount == 1 || selectedCases.size() == 1);
        exportBestSolutionsPerCase(selectedCases, allResults, printBoardToConsole);

        printModelRanking(all16Models, allResults);
    }

    private static void printUsage() {
        System.out.println("Penggunaan CLI:");
        System.out.println("  java -cp bin Main [mode] [parameter] [opsi_seed] [config=<file>]");
        System.out.println("\nDefault (tanpa argumen):");
        System.out.println("  java -cp bin Main    : Menjalankan SEMUA test case x SEMUA 16 model x 30 seed");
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
        System.out.println("  java -cp bin Main all 30seed config=config_pop250.txt");
    }

    // ==================== EKSEKUSI MULTITHREADING ====================

    private static List<RunResult> executeParallelExperiments(List<BoardCase> cases,
                                                            List<ModelConfig> models,
                                                            GAConfig config,
                                                            int[] seeds) {
        int totalTasks = cases.size() * models.size() * seeds.length;
        int numThreads = Runtime.getRuntime().availableProcessors();
        ExecutorService executor = Executors.newFixedThreadPool(numThreads);

        System.out.printf("%nMemulai eksekusi %d percobaan menggunakan %d thread...%n", totalTasks, numThreads);
        long batchStartTime = System.currentTimeMillis();

        List<Callable<RunResult>> callables = new ArrayList<>(totalTasks);
        AtomicInteger completedCounter = new AtomicInteger(0);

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

    private static RunResult runSingleGA(BoardCase bc, ModelConfig model, GAConfig config,
                                         int seedIndex, int seedValue) {
        long startTime = System.currentTimeMillis();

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

        Population population = new Population(config.populationSize);
        for (int i = 0; i < config.populationSize; i++) {
            population.setIndividual(i, ga.createRandomIndividual(model.chromosomeType));
        }

        ga.evaluatePopulation(population);
        population.sortByFitness();

        Individual globalBest = population.getIndividual(0).getClone();
        double lastBestCost = globalBest.getCost();
        int stagnantGenerations = 0;
        int generationsRun = 0;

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

            if (currentBest.getCost() < globalBest.getCost()) {
                globalBest = currentBest.getClone();
            }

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

                    list.add(new LollipopPlacement(r + 1, c + 1, dir));
                }
            }
        }
        return list;
    }

    private static void exportBestSolutionsPerCase(List<BoardCase> cases,
                                                   List<RunResult> allResults,
                                                   boolean printBoardToConsole) {
        System.out.println("\n=== RINGKASAN HASIL PER TEST CASE ===");
        System.out.printf("%-18s %-8s %-12s %-12s %-12s %-10s%n",
                "Test Case", "Grid", "Mean Cost", "Best Cost", "Solve Rate", "Lollipops");
        System.out.println("----------------------------------------------------------------------------");

        for (BoardCase bc : cases) {
            List<RunResult> caseResults = new ArrayList<>();
            for (RunResult r : allResults) {
                if (r.boardCase.caseId.equals(bc.caseId)) {
                    caseResults.add(r);
                }
            }
            if (caseResults.isEmpty()) continue;

            RunResult bestRun = Collections.min(caseResults, Comparator.comparingDouble(r -> r.bestCost));
            double meanCost = caseResults.stream().mapToDouble(r -> r.bestCost).average().orElse(0.0);
            double solveRate = 100.0 * caseResults.stream().filter(r -> r.solved).count() / caseResults.size();

            String gridStr = bc.gridSize + "x" + bc.gridSize;
            String solveRateStr = String.format(Locale.US, "%.1f%%", solveRate);

            System.out.printf(Locale.US, "%-18s %-8s %-12.5f %-12.5f %-12s %-10d%n",
                    bc.caseId, gridStr, meanCost, bestRun.bestCost, solveRateStr, bestRun.lollipops.size());

            String outFileName = OUTPUT_DIR + File.separator + "solusi_" + bc.caseId + ".txt";
            writeSolutionFile(outFileName, bestRun);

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

    private static void writeSolutionFile(String filePath, RunResult bestRun) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(filePath))) {
            pw.printf(Locale.US, "%d %.5f%n", bestRun.lollipops.size(), bestRun.bestCost);
            for (LollipopPlacement lp : bestRun.lollipops) {
                pw.printf("%d %d %s%n", lp.row1Based, lp.col1Based, lp.stickDir);
            }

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

    private static void printModelRanking(List<ModelConfig> models, List<RunResult> results) {
        Map<Integer, List<RunResult>> grouped = new LinkedHashMap<>();
        for (ModelConfig m : models) grouped.put(m.modelId, new ArrayList<>());
        for (RunResult r : results) grouped.get(r.model.modelId).add(r);

        List<ModelConfig> sorted = new ArrayList<>(models);
        sorted.sort(Comparator.comparingDouble(m ->
                grouped.get(m.modelId).stream().mapToDouble(r -> r.bestCost).average().orElse(Double.MAX_VALUE)));

        System.out.println("\n=== PERINGKAT KOMBINASI MODEL (RATA-RATA COST TERENDAH) ===");
        System.out.printf("%-6s %-48s %-12s %-12s%n", "Rank", "Model Code", "Mean Cost", "Solve Rate");
        System.out.println("--------------------------------------------------------------------------------");
        for (int i = 0; i < sorted.size(); i++) {
            ModelConfig m = sorted.get(i);
            List<RunResult> list = grouped.get(m.modelId);
            double meanCost = list.stream().mapToDouble(r -> r.bestCost).average().orElse(0.0);
            double solveRate = 100.0 * list.stream().filter(r -> r.solved).count() / list.size();
            String solveRateStr = String.format(Locale.US, "%.1f%%", solveRate);

            System.out.printf(Locale.US, "%-6d %-48s %-12.5f %-12s%n",
                    (i + 1), m.modelCode, meanCost, solveRateStr);
        }
    }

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

    // ==================== PEMBACAAN CONFIG & FILE BOARD ====================

    private static GAConfig loadConfig(String configPath) {
        GAConfig cfg = new GAConfig();
        File file = new File(configPath);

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
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue;

                if (line.contains("=") || line.contains(":")) {
                    String[] parts = line.split("[=:]", 2);
                    String key = parts[0].trim().toLowerCase();
                    double val = Double.parseDouble(parts[1].trim());

                    if (key.contains("pop")) cfg.populationSize = (int) Math.round(val);
                    else if (key.contains("cross") || key.equals("pc")) cfg.crossoverRate = val;
                    else if (key.contains("mut") || key.equals("pm")) cfg.mutationRate = val;
                    else if (key.contains("elit") || key.equals("e")) cfg.elitismRate = val;
                } else {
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

    private static List<BoardCase> loadAllBoards() {
        List<BoardCase> all = new ArrayList<>();
        for (int size : VALID_SIZES) {
            all.addAll(loadBoardsBySizeGroup(size));
        }
        return all;
    }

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

    private static BoardCase parseBoardFile(File file) {
        String fileName = file.getName();
        String caseId = fileName.endsWith(".txt")
                ? fileName.substring(0, fileName.length() - 4)
                : fileName;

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

            int gridSize = Integer.parseInt(firstLine.trim().split("\\s+")[0]);
            int[] clues = new int[gridSize * gridSize];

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

    private static int getBudgetForSize(int gridSize) {
        if (gridSize <= 6) return 10_000;
        if (gridSize <= 10) return 50_000;
        if (gridSize <= 15) return 200_000;
        return 500_000;
    }

    // ==================== HELPER & VISUALISASI ====================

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

    private static int[] generateExperimentSeeds(int npmKetua, int count) {
        Random rand = new Random(npmKetua);
        int[] seeds = new int[count];
        int batas = 1 << 16; // 2^16 = 65536
        for (int i = 0; i < count; i++) {
            seeds[i] = rand.nextInt(batas + 1);
        }
        return seeds;
    }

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

    private static void printDecodedBoard(int[][] grid, int n) {
        for (int r = 0; r < n; r++) {
            StringBuilder sb = new StringBuilder("  ");
            for (int c = 0; c < n; c++) {
                sb.append(cellToChar(grid[r][c])).append(' ');
            }
            System.out.println(sb);
        }
    }

    private static char cellToChar(int cellVal) {
        switch (cellVal) {
            case Individual.CELL_CIRCLE: return 'O';
            case Individual.CELL_H_LINE: return '-';
            case Individual.CELL_V_LINE: return '|';
            default:                     return '.';
        }
    }
}