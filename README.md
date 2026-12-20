# metrics_calculator

This is a project that calculates code metrics on Java Source Code (```.java``` files).

## Citing MetricsCalculator
If you use ```MetricsCalculator``` in your research or project, please consider citing it. Proper citation helps acknowledge the authors' contributions and allows others to locate the tool easily. You can cite MetricsCalculator as follows:

### Example Citation in LaTeX

```bibtex
@software{MetricsCalculator,
  author = {Dimitrios Zisis},
  title = {MetricsCalculator: A Tool for Calculating Software Metrics for Java Source Code},
  year = {2024},
  url = {https://github.com/dimizisis/metrics_calculator},
  version = {v0.0.1},
  license = {MIT},
  note = {Available at: https://github.com/dimizisis/metrics_calculator}
}
```

### Plain Text Citation
Alternatively, you can use this plain text citation format:

```
Zisis, Dimitrios.
MetricsCalculator: A Tool for Calculating Software Metrics for Java Source Code (v0.0.1).
Available at: https://github.com/dimizisis/metrics_calculator. 2024.
Licensed under MIT.
```

## Requirements
- [JDK 25](https://adoptium.net/) or newer.
- [Apache Maven](https://maven.apache.org/) project management and comprehension tool.  

## Build
This is a maven project. To compile the project execute the following command:  
  ```mvn package```

## Run

### 1. Instructions for use via Command Line

Open a cmd window in the directory where ```MetricsCalculator.jar``` is located and run the following command:

```
java -XX:+UseCompactObjectHeaders -jar MetricsCalculator.jar [-t <n>] <project_root_absolute_path> <outfilename>.csv
```

```-XX:+UseCompactObjectHeaders``` is optional but recommended: it shrinks every object header (JDK 25+), which noticeably lowers memory usage on large projects. To enable it for every launch, including the GUI, set the environment variable ```JDK_JAVA_OPTIONS=-XX:+UseCompactObjectHeaders```.

where ```project_root_absolute_path``` and ```outfilename``` are the full path to the root folder of the project you want to parse (ie before the src folders) and the name of the CSV file in which the metric results will be stored, respectively (see also the screenshot below).

Alternatively, instead of specifying ```<outfilename>.csv```, you can use the keyword ```str``` to print the metrics directly to the console:

```
java -XX:+UseCompactObjectHeaders -jar MetricsCalculator.jar <project_root_absolute_path> str
```

![alt_text](https://i.imgur.com/D4dIlmf.png)

If you want the results file to be saved in a specific folder, then you also enter the complete path to that folder and then ```<outfilename> .csv``` (eg ```C:/Users/results.csv```)

Once the process is complete, the results file should be created.

#### Multithreading

By default, the analysis uses one worker thread per available processor, up to 4 (each worker needs its own memory, and more workers bring little extra speed). Use the ```-t``` (or ```--threads```) option to change this; ```-t 1``` runs the analysis sequentially:

```
java -XX:+UseCompactObjectHeaders -jar MetricsCalculator.jar -t 4 <project_root_absolute_path> <outfilename>.csv
java -XX:+UseCompactObjectHeaders -jar MetricsCalculator.jar -t 1 <project_root_absolute_path> <outfilename>.csv
```

The results are identical regardless of the number of threads. Each worker keeps its own parser and symbol solver, so memory usage grows with the thread count; if you run out of memory on a large project, lower ```-t``` or raise the heap size (e.g. ```java -XX:+UseCompactObjectHeaders -Xmx8g -jar ...```).

The GUI always uses the default.

### 2. Instructions for use via GUI

Double-clicking on ```MetricsCalculator.jar``` (or running it without arguments) opens the Metrics Calculator window:

![alt_text](https://i.imgur.com/OOVfE6T.png)

1. **Project folder**: the root folder of the project you want to analyze (the one that contains the ```src``` folders). Use **Browse…**, paste a path (quotes from Windows' *Copy as path* are fine), or simply **drag and drop the folder onto the window**.
2. **Output folder** (optional): where the ```CSV``` file is saved. Leave it empty to save it in the project folder. The filename is auto-generated: ```analysis_xxx.csv```.
3. Click **Analyze** or press **Enter**. The button is only enabled once the folders exist; otherwise the window tells you what is missing.

While the analysis runs, a progress bar shows the current phase and the elapsed time. When it finishes, the window shows a summary, and the **Open CSV** and **Open folder** buttons open the result directly.

![alt_text](https://i.imgur.com/iDKLpCz.png)

The window remembers the last folders you used. It always analyses with the default number of threads (one per processor, up to 4); use the command line's ```-t``` option to choose a different number.

## Calculated metrics
The generated comma separated values (```.csv```) file contains 27 (+1 extra) metrics from four different metrics suites. The order of the extracted metrics along with the metrics suite that they belong to is presented in the following table.  

| Field | Metric Suite        | Metric | Description                                                  |
|-------|---------------------|--------|--------------------------------------------------------------|
| 1     | Chidamber & Kemerer | WMC    | Weighted methods per class (Number of methods)               |
| 2     | Chidamber & Kemerer | DIT    | Depth of inheritance tree                                    |
| 3     | Chidamber & Kemerer | NOCC   | Number of Class Children                                     |
| 4     | Chidamber & Kemerer | CBO    | Coupling between object classes (Coupling between every user-defined class, except its inner & nested classes). Coupling: Method invocation, inheritance, exception handling, method parameters, class field access,                               |
| 5     | Chidamber & Kemerer | RFC    | Response for class (WMC + Size of Response Set). The Response set for a class is defined by C&K as 'a set of methods that can potentially be executed in response to a message received by an object of that class               |
| 6     | Chidamber & Kemerer | LCOM   | Lack of cohesion in methods (LCOM1)                          |
| 7     | Li & Henry          | WMC*   | Weighted methods complexity (Avg Cyclomatic Complexity of Class (#SelectionStructures / #Methods))          |
| 8    | Li & Henry          | NOM    | Number of methods                                            |
| 9    | Li & Henry          | MPC    | Message-passing couple (Total Number of Methods Called)      |
| 10    | Li & Henry          | DAC    | Data abstraction coupling (Number of user-defined classes as class properties)                                   |
| 11    | Li & Henry          | SIZE1  | Lines of code (LOC)                                          |
| 12    | Li & Henry          | SIZE2  | Number of properties                                         |
| 13    | Bansyia             | DSC    | Design size in classes (Number of classes in the design)     |
| 14    | Bansyia             | NOH    | Number of hierarchies (if NOCC > 0 && ANA == 0, NOH = 1)     |
| 15    | Bansyia             | ANA    | Average number of ancestors                                  |
| 16    | Bansyia             | DAM    | Data access metric ((#Total_Attributes - #Public_Attributes) / #Total_Attributes)                                           |
| 17    | Bansyia             | DCC    | Direct class coupling (Same as CBO)                          |
| 18    | Bansyia             | CAMC   | Cohesion among methods in class (The summation of number of different types of method parameters in every method divided by a multiplication of number of different method parameter types in whole class and number of methods)                              |
| 19    | Bansyia             | MOA    | Measure of aggregation (Count of the number of class fields whose types are user-defined classes)  |
| 20    | Bansyia             | MFA    | Measure of functional abstraction (The ratio of the number of methods inherited by a class to the total number of methods accessible by members in the class)                            |
| 21    | Bansyia             | NOP    | Number of polymorphic methods (Number of abstract methods)   |
| 22    | Bansyia             | CIS    | Class interface size (Number of Public Methods)              |
| 23    | Bansyia             | NPM    | Number of Public Methods (Same as CIS metric)                |
| 24    | QMOOD               | -      | Reusability (-0.25\*CBO + 0.25\*CAMC + 0.5\*NPM + 0.5\*DSC)        |
| 25    | QMOOD               | -      | Flexibility (+0.25\*DAN - 0.25\*CBO + 0.5\*MOA + 0.5\*NOP)                                                 |
| 26    | QMOOD               | -      | Understandability (-0.33\*ANA + 0.33\*DAM + 0.33\*CAMC - 0.33\*DCC - 0.33\*NOP - 0.33\*NOM - 0.33\*DSC)                           |
| 27    | QMOOD               | -      | Functionality (0.12\*CAMC + 0.22\*NOP + 0.22\*NPM + 0.22\*DSC + 0.22\*NOH)  |
| 28    | QMOOD               | -      | Extendability  (0.5\*ANA - 0.5\*DCC + 0.5\*MFA + 0.5\*NOP)      |
| 29    | QMOOD               | -      | Effectiveness (0.2\*ANA + 0.2\*DAM + 0.2\*MOA + 0.2\*MFA + 0.2\*NOP)                                               |
| 30    | Other               | FanIn  | Afferent coupling (referred as Ca  in the C&K metrics suite) |


## How to Add a New Metric

> **Using [Claude Code](https://claude.com/claude-code)?** The repository ships an `add-metric` skill (`.claude/skills/add-metric/SKILL.md`) that walks through all the steps below. Ask Claude to add a metric, or run `/add-metric`.

### Step 1: Determine Calculator Type

Ask: **Does this metric need information from multiple classes?**
- **Yes** → Aggregate Calculator
- **No** → Single Calculator

### Step 2: Choose the Category

Place the calculator in the appropriate package:
- `cohesion/` - Metrics about how methods relate within a class
- `complexity/` - Metrics about code complexity
- `coupling/` - Metrics about dependencies between classes
- `size/` - Metrics about class/method size
- `inheritance/` - Metrics about inheritance relationships
- `encapsulation/` - Metrics about data hiding
- `design/` - Metrics about composition and architecture
- `responsibility/` - Metrics about class responsibilities

### Step 3: Implement the Calculator

#### For Single Metrics:

```java
package calculator.single.impl.<category>;

import calculator.single.ClassMetricCalculator;
import context.ClassData;
import infrastructure.metrics.QualityMetrics;

/**
 * Computes the [Metric Name] ([ACRONYM]) metric.
 *
 * [Description of what the metric measures]
 *
 * Formula: [Mathematical formula if applicable]
 *
 * Returns [special values, e.g., -1 for edge cases]
 */
public class MyMetricCalculator implements ClassMetricCalculator {
    @Override
    public void compute(ClassData classData, QualityMetrics metrics) {
        // 1. Extract data from classData
        // 2. Perform calculation
        // 3. Set result: metrics.setMyMetric(value);
    }
}
```

#### For Aggregate Metrics:

```java
package calculator.aggregate.impl.<category>;

import calculator.aggregate.AggregateMetricCalculator;
import repository.MetricsRepository;

/**
 * Computes the [Metric Name] ([ACRONYM]) metric.
 *
 * [Description - mention it's aggregate]
 *
 * Note: [Any dependencies on other metrics]
 */
public class MyMetricCalculator implements AggregateMetricCalculator {
    @Override
    public void compute(MetricsRepository repository) {
        for (String className : repository.getProjectClassNames()) {
            ClassData classData = repository.getClassData(className);
            if (classData == null) continue;

            // 1. Compute metric using repository data
            // 2. Update metrics: repository.getMetrics(className).setMyMetric(value);
        }
    }
}
```

### Step 4: Add Tests

Create `MyMetricCalculatorTest.java` with minimum 3 tests:

```java
package calculator.<single|aggregate>.impl.<category>;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MyMetricCalculatorTest {

    @Test
    void testNoData_ReturnsExpectedValue() {
        // Test edge case: empty/minimal input
    }

    @Test
    void testTypicalCase_ReturnsCorrectValue() {
        // Test normal scenario
    }

    @Test
    void testComplexCase_HandlesCorrectly() {
        // Test complex scenario
    }
}
```

### Step 5: Register the Calculator

**For Single Metrics**, add to `ProjectMetricsAnalyzer.buildCalculators()`:

```java
private List<ClassMetricCalculator> buildCalculators() {
    return List.of(
        // ... existing calculators ...
        new MyMetricCalculator()  // Add here
    );
}
```

**For Aggregate Metrics**, add to `ProjectMetricsAnalyzer.aggregateProjectMetrics()`:

```java
private void aggregateProjectMetrics() {
    // ... existing code ...

    new NoccCalculator().compute(repository);
    new AnaCalculator().compute(repository);
    new MyMetricCalculator().compute(repository);  // Add here
    new NohCalculator().compute(repository);
}
```

⚠️ **Important**: If your metric depends on other metrics, ensure it runs after them!

⚠️ **Thread safety**: Single calculators are created once and shared by all analysis threads, so they must be stateless: keep all intermediate data in local variables, never in fields. Aggregate calculators run on a single thread after the per-class analysis has finished.

### Step 6: Add the Metric to QualityMetrics and the CSV

`QualityMetrics` uses Lombok's `@Data`, so getters and setters are generated; just add the field:

```java
private double myMetric;
```

Then, so the metric shows up correctly in the output:

1. **File-level totals**: add it to `QualityMetrics.add(QualityMetrics o)`. Use `performAdditionWithSanityCheck(...)` if the metric can be negative (e.g. `-1` for undefined), plain `+=` otherwise. Without this, every file row reports 0.
2. **CSV value**: append it to `QualityMetrics.toString(String delimiter)`.
3. **CSV header**: add its name to `ResultPrinter.HEADERS` at the **same position**. Add new metrics after `fanIn` (just before `ClassNames`) so existing columns keep their positions.
4. If it is part of a QMOOD formula, update `JavaFile.computeQMOOD()`.
5. Add a row to the [Calculated metrics](#calculated-metrics) table above.

### Step 7: Update ClassData (if needed)

If your metric needs data not currently in `ClassData`:

1. **Option A** (Recommended): Pre-compute during AST analysis
   ```java
   // In ClassData.java
   private final int myPrecomputedValue;

   // In ClassVisitor.java
   int value = computeMyValue(node);
   builder.myPrecomputedValue(value);
   ```

2. **Option B**: Add AST nodes directly (only if necessary)
   ```java
   // In ClassData.java
   private final List<SomeDeclaration> declarations;
   ```

### Step 8: Run Tests

```bash
mvn test
```

The test suite includes `ProjectMetricsAnalyzerParallelTest`, which checks that the parallel analysis produces exactly the same metrics as the sequential one (using this repository's sources). To run the same check against another project:

```bash
mvn test -Dtest=ProjectMetricsAnalyzerParallelTest -Dparity.project=/path/to/project
```
