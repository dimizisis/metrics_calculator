---
name: add-metric
description: Add a new code metric to MetricsCalculator end to end (calculator, ClassData/ClassVisitor data, QualityMetrics field, file-level aggregation, CSV column, registration, tests, README table). Use when the user asks to add, implement or introduce a new metric.
---

# Add a metric to MetricsCalculator

Ask for anything you can't infer: metric name/acronym, definition or formula, suite (C&K, Li & Henry, Bansiya, QMOOD, Other), and the value for edge cases (e.g. `-1` when undefined, `0` when empty). Then work through every step; a metric that misses one of them compiles fine but is silently wrong or missing in the CSV.

## 1. Single or aggregate?

- **Single** (`calculator.single.impl.<category>`, implements `ClassMetricCalculator`): needs only the class's own `ClassData`.
- **Aggregate** (`calculator.aggregate.impl.<category>`, implements `AggregateMetricCalculator`): needs other classes, via `MetricsRepository` (`getProjectClassNames()`, `getClassData()`, `getMetrics()`, `isProjectClass()`).

Categories: `cohesion`, `complexity`, `coupling`, `size`, `inheritance`, `encapsulation`, `design`, `responsibility`. Mirror an existing calculator in the same category for style (Javadoc with formula and edge-case values).

## 2. Data the calculator needs

Calculators get no AST access beyond `ClassData`. If the data isn't there yet:
- Prefer a **pre-computed value**: add a `final` field to `ClassData`, a setter on `ClassData.Builder`, and compute it in `ClassVisitor.analyze(...)` with a `computeXxx(node)` helper next to the existing ones. Wrap symbol resolution (`resolve()`) in `try/catch (Throwable)` like the existing helpers; unresolvable code is normal.
- Store AST nodes in `ClassData` only when the calculator truly needs the tree.
- To check whether a type belongs to the project, use `bounds.contains(qualifiedName)`.

## 3. Thread safety (important)

The analysis runs on several worker threads (`ProjectMetricsAnalyzer`, `-t` option). Single calculators are created **once and shared by all workers**, and `ClassVisitor` runs on the workers:
- No fields holding intermediate state in calculators; locals only.
- No new `static` mutable state, no `StaticJavaParser` in main code, no shared caches.
- Aggregate calculators run single-threaded after analysis; if one depends on another metric, register it after that one (NOH must stay last).

## 4. QualityMetrics (`infrastructure/metrics/QualityMetrics.java`)

- Add the field (`int` or `double`). It is `@Data`, so do **not** write getters/setters.
- Add it to `add(QualityMetrics o)`; this builds the file-level row from its classes. Use `performAdditionWithSanityCheck` if the metric can be negative/sentinel (`-1`), plain `+=` otherwise. Skipping this makes every file row report 0.
- Append it to `toString(String delimiter)`.

## 5. CSV column (`output/ResultPrinter.java`)

Add the header to `HEADERS` at the **same position** as in `toString(delimiter)`. Append new metrics **after `fanIn`** (just before `"ClassNames"`) so existing column positions don't shift for users' scripts; `ProjectMetricsAnalyzerParallelTest` also reads CBO/MPC by column index.

If the metric feeds a QMOOD formula, update `JavaFile.computeQMOOD()`.

## 6. Register

- Single: add to `ProjectMetricsAnalyzer.buildCalculators()` under its category comment.
- Aggregate: add to `ProjectMetricsAnalyzer.aggregateProjectMetrics()` respecting dependencies.

## 7. Tests

Create `src/test/java/<same package>/<Name>CalculatorTest.java`, at least 3 tests (empty/edge case, typical, complex), Arrange/Act/Assert style like `Size2CalculatorTest` (single: build `ClassData` with `ClassData.builder(...)`, parse snippets with `StaticJavaParser.parseMethodDeclaration`, fine in tests) or `NoccCalculatorTest` (aggregate: `JavaClass` + `InMemoryMetricsRepository`). If you added a `ClassVisitor` helper, cover it in `ClassVisitorTest`.

## 8. README

Add a row to the "Calculated metrics" table (next field number, suite, acronym, description) and update the metric count in the sentence above it.

## 9. Verify

Run `mvn test` (requires JDK 25; on this machine `JAVA_HOME` may need to point to `~/.jdks/openjdk-25`). It must pass, including `ProjectMetricsAnalyzerParallelTest`, which proves the new metric is identical in sequential and parallel runs. Then report the files changed and the new CSV column position.
