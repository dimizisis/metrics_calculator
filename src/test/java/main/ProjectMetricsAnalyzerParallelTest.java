package main;

import infrastructure.entities.JavaClass;
import infrastructure.entities.JavaFile;
import infrastructure.entities.Project;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks that the parallel analysis produces exactly the same metrics as the sequential one.
 * <p>
 * Uses this repository's own sources by default; run against any other project with
 * {@code mvn test -Dtest=ProjectMetricsAnalyzerParallelTest -Dparity.project=/path/to/project}.
 */
class ProjectMetricsAnalyzerParallelTest {

    private static final String PROJECT = Path.of(System.getProperty("parity.project", "src")).toAbsolutePath().toString();
    private static final int PARALLEL_THREADS = Math.max(4, Runtime.getRuntime().availableProcessors());
    private static final String DELIMITER = "\t";

    private static Map<String, String> sequential;

    @BeforeAll
    static void analyseSequentially() {
        assertTrue(Files.isDirectory(Path.of(PROJECT)), "Not a directory: " + PROJECT);
        sequential = analyse(1);
    }

    @Test
    void sequentialBaselineIsNotTrivial() {
        assertTrue(sequential.size() > 20, "Expected a meaningful number of files and classes, got " + sequential.size());
        // Guard against a vacuous comparison where symbol resolution silently failed everywhere:
        // CBO (column 3) and MPC (column 8) are only non-zero when types/method calls were resolved.
        assertTrue(sequential.values().stream()
                        .map(row -> row.split(DELIMITER))
                        .anyMatch(cols -> Double.parseDouble(cols[3]) > 0 || Double.parseDouble(cols[8]) > 0),
                "No class has CBO or MPC > 0; symbol resolution probably failed");
    }

    @RepeatedTest(3)
    void parallelMatchesSequential() {
        Map<String, String> parallel = analyse(PARALLEL_THREADS);

        assertEquals(sequential.keySet(), parallel.keySet(), "Different files/classes were analysed");
        sequential.forEach((key, expected) ->
                assertEquals(expected, parallel.get(key), "Metrics differ for " + key));
    }

    /** Snapshot of every file- and class-level metric, keyed by file path and qualified class name. */
    private static Map<String, String> analyse(int threads) {
        ProjectMetricsAnalyzer analyzer = new ProjectMetricsAnalyzer(new Project(PROJECT), threads);
        assertEquals(0, analyzer.start(), "Analysis failed with " + threads + " thread(s)");

        Map<String, String> snapshot = new TreeMap<>();
        for (JavaFile file : analyzer.getProject().getJavaFiles()) {
            snapshot.put("file " + file.getPath(), file.getQualityMetrics().toString(DELIMITER));
            for (JavaClass javaClass : file.getClasses()) {
                snapshot.put("class " + file.getPath() + " " + javaClass.getQualifiedName(),
                        javaClass.getQualityMetrics().toString(DELIMITER));
            }
        }
        return snapshot;
    }
}
