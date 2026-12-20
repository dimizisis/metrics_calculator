package main;

import analysis.AnalysisBounds;
import analysis.ProjectAnalysisBounds;
import calculator.single.ClassMetricCalculator;
import calculator.single.impl.cohesion.CamcCalculator;
import calculator.single.impl.cohesion.LcomCalculator;
import calculator.single.impl.complexity.CyclomaticComplexityCalculator;
import calculator.single.impl.complexity.DitCalculator;
import calculator.single.impl.complexity.MpcCalculator;
import calculator.single.impl.complexity.WmcCalculator;
import calculator.single.impl.coupling.CboCalculator;
import calculator.single.impl.coupling.DacCalculator;
import calculator.single.impl.coupling.RfcCalculator;
import calculator.single.impl.design.MoaCalculator;
import calculator.single.impl.encapsulation.CisCalculator;
import calculator.single.impl.encapsulation.DamCalculator;
import calculator.single.impl.inheritance.NopCalculator;
import calculator.single.impl.size.DscCalculator;
import calculator.single.impl.size.Size1Calculator;
import calculator.single.impl.size.Size2Calculator;
import calculator.aggregate.impl.coupling.NoccCalculator;
import calculator.aggregate.impl.inheritance.MfaCalculator;
import calculator.aggregate.impl.inheritance.NohCalculator;
import calculator.aggregate.impl.responsibility.AnaCalculator;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.JavaParserTypeSolver;
import com.github.javaparser.symbolsolver.utils.SymbolSolverCollectionStrategy;
import com.github.javaparser.utils.ProjectRoot;
import com.github.javaparser.utils.SourceRoot;
import infrastructure.entities.JavaClass;
import infrastructure.entities.JavaFile;
import infrastructure.entities.Project;
import repository.InMemoryMetricsRepository;
import repository.MetricsRepository;
import lombok.Getter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import visitors.ClassVisitor;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

public class ProjectMetricsAnalyzer {

    @Getter
    private final Project project;

    private final List<ClassMetricCalculator> calculators; // build once

    /**
     * Default number of analysis workers: the processor count, capped at 4. Every worker keeps its own
     * symbol solver and caches, so memory grows with the worker count while the speed-up flattens out.
     */
    public static final int DEFAULT_THREADS = Math.min(4, Runtime.getRuntime().availableProcessors());

    /** Number of analysis workers; 1 runs the original sequential path. */
    @Getter
    private final int threads;

    /** Project class names; built once after indexing, read-only afterwards. */
    private AnalysisBounds bounds;

    private final AtomicInteger fileAnalysisProgressPercentage = new AtomicInteger(1);

    private static final Logger logger = LogManager.getLogger(ProjectMetricsAnalyzer.class);

    /**
     * Creates an analyzer that uses {@link #DEFAULT_THREADS} workers.
     */
    public ProjectMetricsAnalyzer(Project project) {
        this(project, DEFAULT_THREADS);
    }

    /**
     * @param threads number of analysis workers; 1 analyses files sequentially.
     */
    public ProjectMetricsAnalyzer(Project project, int threads) {
        this.project = project;
        this.threads = Math.max(1, threads);
        this.calculators = buildCalculators();
    }

    /** *
     * Start the analysis of the project.
     *
     * @return 0 if the analysis was successful, -1 otherwise.
     */
    public int start() {
        ProjectRoot projectRoot = getProjectRoot(project.getClonePath());
        List<SourceRoot> sourceRoots = projectRoot.getSourceRoots();
        try {
            createSymbolSolver(project.getClonePath());
        } catch (IllegalStateException e) {
            return -1;
        }
        if (indexProjectClasses(sourceRoots) == 0) {
            logger.error("No classes could be identified! Exiting...");
            return -1;
        }
        bounds = new ProjectAnalysisBounds(project.getJavaFiles());
        if (threads == 1) {
            analyzeSourceRoots(sourceRoots);
        } else {
            analyzeSourceRootsInParallel(sourceRoots);
        }
        aggregateProjectMetrics();
        return 0;
    }

    private void aggregateProjectMetrics() {
        // First aggregate metrics at file level
        project.getJavaFiles().forEach(JavaFile::aggregateMetrics);

        // Create repository with all classes
        List<JavaClass> allClasses = project.getJavaFiles().stream()
                .flatMap(f -> f.getClasses().stream())
                .toList();
        MetricsRepository repository = new InMemoryMetricsRepository(allClasses);

        // Run aggregate metric calculators in order
        // NOH depends on NOCC and ANA, so it must run last
        new NoccCalculator().compute(repository);
        new AnaCalculator().compute(repository);
        new MfaCalculator().compute(repository);
        new NohCalculator().compute(repository); // Must be last
    }

    private ProjectRoot getProjectRoot(String projectDir) {
        logger.info("Collecting source roots...");
        return new SymbolSolverCollectionStrategy().collect(Paths.get(projectDir));
    }

    private static void createSymbolSolver(String projectDir) {
        TypeSolver javaParserTypeSolver = new JavaParserTypeSolver(new File(projectDir));
        JavaSymbolSolver symbolSolver = new JavaSymbolSolver(javaParserTypeSolver);
        ParserConfiguration parserConfiguration = new ParserConfiguration();
        parserConfiguration
                .setSymbolResolver(symbolSolver)
                .setAttributeComments(false)
                .setDetectOriginalLineSeparator(true);
        StaticJavaParser
                .setConfiguration(parserConfiguration);
    }

    private int indexProjectClasses(List<SourceRoot> sourceRoots) {
        Path root = Paths.get(project.getClonePath());
        try {
            sourceRoots.forEach(sourceRoot -> {
                try {
                    sourceRoot.tryToParse().stream()
                            .filter(res -> res.getResult().isPresent())
                            .filter(res -> res.getResult().get().getStorage().isPresent())
                            .forEach(res -> {
                                try {
                                    Path absolute = res.getResult().get().getStorage().get().getPath();
                                    String relPath = root.relativize(absolute).toString();
                                    project.getJavaFiles().add(new JavaFile(
                                            relPath,
                                            res.getResult().get().findAll(ClassOrInterfaceDeclaration.class).stream()
                                                    .filter(d -> d.getFullyQualifiedName().isPresent())
                                                    .map(d -> d.getFullyQualifiedName().get())
                                                    .map(JavaClass::new)
                                                    .collect(Collectors.toSet())
                                    ));
                                } catch (Throwable ignored) {
                                }
                            });
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
        return project.getJavaFiles().size();
    }

    private void analyzeSourceRoots(List<SourceRoot> sourceRoots) {
        AtomicInteger srcRootProgress = new AtomicInteger(1);
        AtomicInteger overallFileAnalysisProgress = new AtomicInteger(1);

        sourceRoots.forEach(sourceRoot -> {
            logger.info("Analysing Source Root: {} ({}/{})...",
                    sourceRoot.getRoot().toString(), srcRootProgress.get(), sourceRoots.size());

            AtomicInteger fileAnalysisProgress = new AtomicInteger(1);

            try {
                List<ParseResult<CompilationUnit>> parseResults = sourceRoot.tryToParse();

                parseResults.stream()
                        .filter(res -> res.getResult().isPresent())
                        .forEach(res -> {
                            int filePct = fileAnalysisProgress.getAndIncrement() * 100 / Math.max(1, parseResults.size());
                            logger.info("Analysing Source Root: {} ({}%) ({}/{})...",
                                    sourceRoot.getRoot().toString(), filePct, srcRootProgress.get(), sourceRoots.size());

                            analyzeCompilationUnit(res.getResult().get());

                            int totalPct = overallFileAnalysisProgress.getAndIncrement() * 100 / Math.max(1, getProject().getJavaFiles().size());
                            setOverallProgress(totalPct != 0 ? totalPct : 1);
                        });
            } catch (Exception ignored) {
            }

            srcRootProgress.getAndIncrement();
        });
    }

    /**
     * Analyses files concurrently. JavaParser's symbol resolution (type-solver caches, data cached on AST
     * nodes) is not thread-safe, so every worker gets its own parser configuration, symbol solver and
     * freshly parsed compilation units. Nothing JavaParser-related is shared between workers; the only shared
     * state is the project model, which is read-only here except for each class's own metrics, and each file
     * (and therefore each class) is handled by exactly one worker.
     */
    private void analyzeSourceRootsInParallel(List<SourceRoot> sourceRoots) {
        List<Path> files = new ArrayList<>();
        for (SourceRoot sourceRoot : sourceRoots) {
            try {
                // Served from SourceRoot's cache filled during indexing; no re-parse.
                sourceRoot.tryToParse().stream()
                        .map(ParseResult::getResult)
                        .flatMap(Optional::stream)
                        .map(CompilationUnit::getStorage)
                        .flatMap(Optional::stream)
                        .map(CompilationUnit.Storage::getPath)
                        .forEach(files::add);
            } catch (Exception ignored) {
            }
        }

        Queue<Path> queue = new ConcurrentLinkedQueue<>(files);
        AtomicInteger analysedFiles = new AtomicInteger(1);
        int workers = Math.clamp(files.size(), 1, threads);
        logger.info("Analysing {} files with {} workers...", files.size(), workers);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                futures.add(executor.submit(() -> runAnalysisWorker(queue, analysedFiles)));
            }
            for (Future<?> future : futures) {
                awaitWorker(future);
            }
        }
    }

    private void runAnalysisWorker(Queue<Path> queue, AtomicInteger analysedFiles) {
        // Same setup the sequential path gets from getProjectRoot(), but private to this worker.
        SymbolSolverCollectionStrategy strategy = new SymbolSolverCollectionStrategy();
        strategy.collect(Paths.get(project.getClonePath()));
        JavaParser parser = new JavaParser(strategy.getParserConfiguration());

        Path file;
        while ((file = queue.poll()) != null) {
            try {
                parser.parse(file).getResult().ifPresent(this::analyzeCompilationUnit);
            } catch (Exception ignored) {
            }
            int totalPct = analysedFiles.getAndIncrement() * 100 / Math.max(1, project.getJavaFiles().size());
            logger.info("Analysing files ({}%)...", totalPct);
            // Workers finish out of order; never let the reported progress go backwards.
            fileAnalysisProgressPercentage.accumulateAndGet(totalPct != 0 ? totalPct : 1, Math::max);
        }
    }

    private static void awaitWorker(Future<?> future) {
        try {
            future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for analysis workers", e);
        } catch (ExecutionException e) {
            // Mirror the sequential path: errors escaping per-file handling abort the analysis.
            switch (e.getCause()) {
                case Error error -> throw error;
                case RuntimeException runtimeException -> throw runtimeException;
                default -> throw new IllegalStateException(e.getCause());
            }
        }
    }

    private void analyzeCompilationUnit(CompilationUnit cu) {
        if (cu.getStorage().isEmpty()) return;
        analyzeClassOrInterfaces(cu);
        analyzeEnums(cu);
    }

    private List<ClassMetricCalculator> buildCalculators() {
        return List.of(
                // Cohesion
                new LcomCalculator(),
                new CamcCalculator(),
                // Complexity
                new CyclomaticComplexityCalculator(),
                new WmcCalculator(),
                new DitCalculator(),
                new MpcCalculator(),
                // Coupling
                new CboCalculator(),
                new DacCalculator(),
                new RfcCalculator(),
                // Size
                new Size1Calculator(),
                new Size2Calculator(),
                new DscCalculator(),
                // Encapsulation
                new CisCalculator(),
                new DamCalculator(),
                // Inheritance
                new NopCalculator(),
                // Design
                new MoaCalculator()
        );
    }

    private void analyzeClassOrInterfaces(CompilationUnit cu) {
        if (cu.getStorage().isEmpty()) {
            return;
        }
        String rel = Paths.get(project.getClonePath()).relativize(cu.getStorage().get().getPath()).toString();

        cu.findAll(ClassOrInterfaceDeclaration.class).forEach(cl -> {
            try {
                cl.accept(new ClassVisitor(
                        project.getJavaFiles(),
                        bounds,
                        rel,
                        calculators
                ), null);
            } catch (Exception ignored) {
            }
        });
    }

    private void analyzeEnums(CompilationUnit cu) {
        if (cu.getStorage().isEmpty()) return;
        String rel = Paths.get(project.getClonePath()).relativize(cu.getStorage().get().getPath()).toString();

        cu.findAll(EnumDeclaration.class).forEach(en -> {
            try {
                en.accept(new ClassVisitor(
                        project.getJavaFiles(),
                        bounds,
                        rel,
                        calculators
                ), null);
            } catch (Exception ignored) {
            }
        });
    }

    /** *
     * Get the overall progress of the file analysis.
     *
     * @return AtomicInteger representing the overall progress percentage.
     */
    public AtomicInteger getOverallProgress() {
        return fileAnalysisProgressPercentage;
    }

    /** *
     * Set the overall progress of the file analysis.
     *
     * @param percentage the overall progress percentage.
     */
    public void setOverallProgress(int percentage) {
        fileAnalysisProgressPercentage.set(percentage);
    }
}