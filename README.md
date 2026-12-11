# Parallel Merge Sort (Fork/Join) — CS-471 Course Project

<img width="130" height="145" alt="capital-university" src="https://github.com/user-attachments/assets/9a940f0b-d3d3-454e-9413-dd7fd88d9f2e" align="right" />

**Faculty of Computing and Artificial Intelligence**  
**Capital University** *~(Formerly Helwan University)*

**Course:** Parallel Processing (CS-471)  
**Instructor:** Dr. Ahmed Hesham Moustafa  
**Academic Year:** 2026/2027

<br>

---

## Project Overview

This project implements **Sequential** and **Parallel Merge Sort** in **Java 21** using the Java **Fork/Join Framework** (`ForkJoinPool` and `RecursiveAction`). It supports both primitive `int[]` arrays and generic object arrays (`T[]`) ordered by any custom `Comparator<? super T>`, paired with:

- A **3-tab Scene Builder-compatible JavaFX GUI** (`Split & Merge Visualizer`, `Benchmark & Compare`, and `Custom Objects (Comparator)`).
- An **automated benchmarking & CSV export suite** comparing `SequentialMergeSort`, `ParallelMergeSort`, and `Arrays.parallelSort()`.
- A **76-test JUnit 5 verification suite** validating correctness across random, sorted, reverse, duplicate, edge-case (empty/single-element), large, and generic object arrays.

---

## Project Documentation & Technical Report

### 1. Architecture & OOP Design

The codebase follows clean separation of concerns across six packages (see [docs/class-diagram.md](docs/class-diagram.md) for the UML class diagram):

| Package | Key Classes | Responsibility |
|---------|-------------|----------------|
| `contracts` | `Sorter`, `SortObserver`, `SortConfig` | Common sorting contract (`sort(int[])`, `sort(T[], Comparator)`), observer hook (`onSplit`, `onMerge`, `NO_OP`), and immutable configuration record (`threshold`, `threadCount`, `observer`). |
| `utill` | `MergeHelper`, `ArrayGenerator`, `SortValidator` | Stable merge routines with sorted-boundary short-circuiting, deterministic/random dataset generators, and verification utilities (`isSorted`, `arrayEquals` against `Arrays.sort`). |
| `sequential` | `SequentialMergeSort` | Baseline top-down recursive Merge Sort (`O(n log n)` time, `O(n)` auxiliary buffer) supporting both `int[]` and `T[]`. |
| `parallel` | `ParallelMergeSort`, `MergeSortTask`, `MergeSortTask.ForObjects<T>` | `AutoCloseable` Fork/Join sorter managing a dedicated `ForkJoinPool(threadCount)` and recursive divide-and-conquer `RecursiveAction` tasks with a sequential cutoff threshold. |
| `benchmark` | `BenchmarkRunner`, `BenchmarkResult`, `CsvExporter` | Automated performance measurement across multiple sizes, distributions (`random`, `sorted`, `reverse`, `duplicates`), and thresholds with speedup calculation and CSV export. |
| `ui` | `SortApp`, `Launcher`, `VisualizerController`, `BenchmarkController`, `CustomObjectsController`, `SimpleStepRecorder`, `SortStep`, `SortResultRow`, `Student` | JavaFX 21 FXML presentation layer (`main.fxml`, `visualizer-tab.fxml`, `benchmark-tab.fxml`, `custom-objects-tab.fxml`, `style.css`) with thin MVC controllers. |

---

### 2. Algorithm & Parallel Fork/Join Design

#### Why Merge Sort is Naturally Parallel
Merge Sort recursively divides an array slice `[left..right]` at `mid = left + (right - left) / 2` into two **completely independent, non-overlapping subproblems** `[left..mid]` and `[mid + 1..right]`. Because the left and right halves never write to overlapping indices during their recursive sorts, both halves can execute concurrently on separate CPU cores without locks or synchronization.

#### Fork/Join Decomposition & Work-Stealing (`MergeSortTask`)
Each `MergeSortTask` (and `MergeSortTask.ForObjects<T>` for generic objects) extends `RecursiveAction`:

1. **Sequential Cutoff (`threshold`)**: When `right - left + 1 <= config.threshold()`, the task stops forking and falls back to `sequentialSort(...)` on the current thread. This prevents creating thousands of tiny tasks whose scheduling cost exceeds the sorting work.
2. **Fork-Compute-Join Optimization**:
   ```java
   rightTask.fork();    // Push right half onto the worker's deque for stealing
   leftTask.compute();  // Compute left half directly on the current thread
   rightTask.join();    // Wait for (or help execute) the right half
   MergeHelper.merge(arr, aux, left, mid, right);
   ```
   Running `leftTask.compute()` directly on the current worker thread instead of calling `fork()` on both halves cuts task-queuing overhead roughly in half while still exposing the right half to idle threads via `ForkJoinPool` work-stealing.
3. **Memory & Copying Strategy (`MergeHelper`)**:
   - **Single Auxiliary Allocation**: `ParallelMergeSort.sort(...)` allocates **one** auxiliary array `aux` of size `N` upfront and passes it down to all tasks. Because concurrent tasks operate on strictly disjoint index ranges `[left..right]`, sharing `aux` is completely race-free and eliminates per-task heap allocations and GC pressure.
   - **Already-Sorted Short-Circuit**: Before copying into `aux`, `MergeHelper.merge(...)` checks `if (arr[mid] <= arr[mid + 1]) return;` (or `comp.compare(arr[mid], arr[mid + 1]) <= 0`). When the two halves are already ordered relative to each other, `System.arraycopy` and the merge loop are skipped entirely in `O(1)` time.
   - **Stability**: Uses `<=` during merge comparisons (`aux[i] <= aux[j]`), preserving the relative order of equal elements.

---

### 3. Performance Report & Overhead Analysis

#### Experimental Setup
- **Runtime**: OpenJDK / Java 21, JIT-warmed (5 warmup iterations before measurement)
- **Hardware**: 24 logical processors (`Runtime.getRuntime().availableProcessors() = 24`)
- **Input Distribution**: Uniform random `int[]` arrays generated via `ArrayGenerator.randomIntArray(size)`
- **Validation**: Every output verified sorted via `SortValidator`

#### Table 1 — Execution Time & Speedup vs. Input Size (`threshold = 4,096`)

| Array Size (`N`) | `SequentialMergeSort` (ms) | `ParallelMergeSort` (ms) | Parallel Speedup | `Arrays.parallelSort` (ms) | JDK Speedup |
|---:|---:|---:|---:|---:|---:|
| 10,000 | 0.51 | 1.11 | **0.46x** | 0.48 | 1.08x |
| 100,000 | 6.15 | 4.61 | **1.33x** | 1.32 | 4.67x |
| 500,000 | 34.51 | 17.60 | **1.96x** | 4.83 | 7.15x |
| 1,000,000 | 79.22 | 24.04 | **3.29x** | 10.09 | 7.85x |
| 5,000,000 | 402.74 | 109.10 | **3.69x** | 46.31 | 8.70x |

#### Table 2 — Threshold Sensitivity Analysis (`N = 1,000,000`, Sequential Baseline = `75.55 ms`)

| Threshold (`SortConfig.threshold`) | `ParallelMergeSort` (ms) | Speedup vs. Sequential | Granularity Behavior |
|---:|---:|---:|---|
| 64 | 24.46 | 3.09x | Excessive `RecursiveAction` creation & queue contention |
| 512 | **19.91** | **3.80x** | High parallelism with manageable task overhead |
| 4,096 | 22.89 | 3.30x | Balanced general-purpose default |
| 10,000 | 24.17 | 3.13x | Low task overhead (`SortConfig.defaultConfig()` default) |
| 65,536 | 21.48 | 3.52x | Coarse chunks with minimal scheduling overhead |
| 250,000 | 39.81 | 1.90x | Too coarse (~4 leaf tasks); most CPU cores remain idle |

#### Key Findings & Discussion

1. **Small-Array Overhead (`N = 10,000`)**: Parallel Merge Sort (`1.11 ms`, `0.46x`) is slower than Sequential Merge Sort (`0.51 ms`) because creating/starting the `ForkJoinPool`, allocating `RecursiveAction` tasks, and synchronizing workers costs more time than sorting 10,000 integers sequentially. Parallelism pays off once `N >= 100,000`.
2. **Threshold Tradeoffs**:
   - **Too small (e.g., `64`)**: Causes task explosion—thousands of `MergeSortTask` instances are pushed/stolen across work queues, wasting CPU cycles on synchronization and scheduling.
   - **Too large (e.g., `250,000`)**: Produces too few parallel tasks to keep all CPU cores busy, dropping speedup from `3.80x` down to `1.90x`.
   - **Sweet spot (`512` – `65,536`)**: Keeps all worker threads saturated while amortizing fork/join scheduling overhead.
3. **Copying Overhead & Amdahl's Law**:
   - Every merge level copies `[left..right]` into the auxiliary buffer via `System.arraycopy` and writes back to `arr`, making large sorts **memory-bandwidth bound** (`O(N)` extra memory).
   - Although recursive subproblems execute in parallel, the **top-level merge** (combining the two `N/2` halves at the root) and the second level (two merges of size `N/2`) run sequentially on 1 and 2 threads respectively. By **Amdahl's Law**, this sequential merge tail caps total speedup well below the core count (`~3.7x–3.8x` on 24 threads).
4. **Comparison with `Arrays.parallelSort()`**:
   - `Arrays.parallelSort()` is faster (`10.09 ms` vs `24.04 ms` at `N = 1,000,000`) for three reasons: (a) it reuses the already-running `ForkJoinPool.commonPool()` instead of instantiating a new `ForkJoinPool` per run, (b) it sorts leaf partitions using in-place **Dual-Pivot Quicksort** (`Arrays.sort`), which has superior L1/L2 cache locality and no leaf copying, and (c) it **parallelizes the merge step itself** using binary-search partition splits across multiple threads.

---

### 4. JavaFX 3-Tab Application Features

1. **Split & Merge Visualizer (`visualizer-tab.fxml` + `VisualizerController`)**:
   - Records every `onSplit` and `onMerge` event using the thread-safe `SimpleStepRecorder`.
   - Color-codes active left split subarrays, right split subarrays (with a `|` midpoint divider), and merged ranges while displaying the executing Fork/Join worker thread name.
   - Supports custom comma-separated arrays (up to 24 elements), random 12-element generation, configurable algorithm & threshold, interactive stepping (`Prev`, `Next`, `Play`/`Pause`, `Reset`), and clickable step log synchronization.
2. **Benchmark & Compare (`benchmark-tab.fxml` + `BenchmarkController`)**:
   - Runs `SequentialMergeSort`, `ParallelMergeSort`, and `Arrays.parallelSort` asynchronously on a background daemon `Task` thread (keeping the UI responsive with a `ProgressIndicator`).
   - Supports configurable array size, input distribution (`Random`, `Sorted`, `Reverse`, `NearlySorted`), threshold, and thread count.
   - Displays results in a `TableView` (with `SortValidator` pass/fail column and speedup), visualizes latest run timings in a `BarChart`, shows a before/after array preview, and exports accumulated results to `.csv` via `CsvExporter`.
3. **Custom Objects (`custom-objects-tab.fxml` + `CustomObjectsController`)**:
   - Demonstrates generic `T[]` sorting on `Student(id, name, gpa, department)` records with 4 `Comparator<Student>` options: `GPA (High to Low)`, `Name (A to Z)`, `ID (Ascending)`, and `Department then GPA`.
   - Verifies sorted output via `SortValidator.isSorted(arr, comparator)` and reports execution time.

---

## Project Structure

```text
parallel_merge_sort_fork_join
├── pom.xml                                        # Maven config (Java 21, OpenJFX 21.0.6, JUnit 5.12.1)
├── mvnw / mvnw.cmd                                # Maven Wrapper scripts (Linux/macOS & Windows)
├── docs/
│   └── class-diagram.md                           # Mermaid UML class diagram
├── guidelines/
│   └── parallel_merge_sort_fork&join.pdf          # Course evaluation rubric & project guidelines
└── src/
    ├── main/
    │   ├── java/
    │   │   ├── module-info.java                   # JPMS module descriptor (requires javafx.controls, javafx.fxml)
    │   │   └── edu/fcai/pp/parallel_merge_sort_fork_join/
    │   │       ├── Launcher.java                  # Non-Application entry point for IDE / classpath launches
    │   │       ├── contracts/
    │   │       │   ├── SortConfig.java            # Immutable config record (threshold, threadCount, observer)
    │   │       │   ├── SortObserver.java          # Split/Merge callback interface (+ NO_OP default)
    │   │       │   └── Sorter.java                # Common sorter interface (int[] and generic T[])
    │   │       ├── sequential/
    │   │       │   └── SequentialMergeSort.java   # Baseline sequential Merge Sort
    │   │       ├── parallel/
    │   │       │   ├── ParallelMergeSort.java     # AutoCloseable Fork/Join sorter
    │   │       │   └── MergeSortTask.java         # RecursiveAction for int[] & ForObjects<T>
    │   │       ├── benchmark/
    │   │       │   ├── BenchmarkResult.java       # Immutable benchmark measurement record
    │   │       │   ├── BenchmarkRunner.java       # Multi-size/distribution/threshold runner
    │   │       │   └── CsvExporter.java           # CSV file exporter
    │   │       ├── utill/
    │   │       │   ├── ArrayGenerator.java        # Random, sorted, reverse, and duplicates generators
    │   │       │   ├── MergeHelper.java           # Stable merge helpers with sorted-boundary shortcut
    │   │       │   └── SortValidator.java         # Ordering & reference-equality validators
    │   │       └── ui/
    │   │           ├── SortApp.java               # JavaFX Application loading main.fxml & style.css
    │   │           ├── VisualizerController.java  # Controller for visualizer-tab.fxml
    │   │           ├── BenchmarkController.java   # Controller for benchmark-tab.fxml
    │   │           ├── CustomObjectsController.java # Controller for custom-objects-tab.fxml
    │   │           ├── SimpleStepRecorder.java    # Thread-safe SortObserver recording visualization snapshots
    │   │           ├── SortStep.java              # Recorded Split/Merge step snapshot
    │   │           ├── SortResultRow.java         # TableView row model for benchmark results
    │   │           └── Student.java               # Domain record for generic Comparator sorting
    │   └── resources/edu/fcai/pp/parallel_merge_sort_fork_join/ui/
    │       ├── main.fxml                          # Root TabPane including all 3 tabs
    │       ├── visualizer-tab.fxml                # Scene Builder-compatible Visualizer tab
    │       ├── benchmark-tab.fxml                 # Scene Builder-compatible Benchmark tab
    │       ├── custom-objects-tab.fxml            # Scene Builder-compatible Custom Objects tab
    │       └── style.css                          # Application stylesheet
    └── test/java/edu/fcai/pp/parallel_merge_sort_fork_join/
        ├── benchmark/BenchmarkRunnerTest.java     # 5 tests
        ├── parallel/MergeSortTaskTest.java        # 16 tests
        ├── parallel/ParallelMergeSortTest.java    # 40 tests
        └── sequential/SequentialMergeSortTest.java # 15 tests
```

---

## Setup, Build & Execution Instructions

### Prerequisites & Additional Setup Requirements

1. **Java Development Kit (JDK) 21 or newer**
   - Required by `pom.xml` (`maven-compiler-plugin` source/target `21`).
   - Verify your installation and `JAVA_HOME`:
     ```bash
     java -version
     ```
2. **Git** (to clone the repository).
3. **No manual Maven or JavaFX SDK installation required**
   - The repository includes the **Maven Wrapper** (`./mvnw` on Linux/macOS, `mvnw.cmd` on Windows), which automatically provisions Maven and downloads platform-specific **OpenJFX 21.0.6** (`javafx-controls`, `javafx-fxml`) and **JUnit Jupiter 5.12.1** dependencies on first build.
   - **Internet access** is required during the first build so Maven can download dependencies into your local `~/.m2/repository`.
4. **Desktop / Display Environment**
   - Running the JavaFX GUI requires an active graphical session (Windows/macOS desktop, or Linux with X11/Wayland `DISPLAY`).
   - On Linux, if `mvnw` is not executable, run `chmod +x mvnw` once.
5. ***(Optional)* JavaFX Scene Builder 21+**
   - All `.fxml` files under `src/main/resources/edu/fcai/pp/parallel_merge_sort_fork_join/ui/` use only standard built-in JavaFX controls and `stylesheets="@style.css"`, so every `.fxml` file can be opened directly in Scene Builder without configuring custom jars.

---

### 1. Clone the Repository

```bash
git clone https://github.com/abdelhalimyasser/parallel_merge_sort_fork_join.git
cd parallel_merge_sort_fork_join
```

### 2. Build & Run the Automated Unit Tests (76 Tests)

- **Linux / macOS:**
  ```bash
  ./mvnw clean test
  ```
- **Windows (Command Prompt / PowerShell):**
  ```powershell
  .\mvnw.cmd clean test
  ```

Expected result: `Tests run: 76, Failures: 0, Errors: 0, Skipped: 0` and `BUILD SUCCESS`.

### 3. Execute the JavaFX GUI Application

- **Linux / macOS (Recommended — via Maven JavaFX plugin):**
  ```bash
  ./mvnw javafx:run
  ```
- **Windows (Command Prompt / PowerShell):**
  ```powershell
  .\mvnw.cmd javafx:run
  ```
- **From an IDE (IntelliJ IDEA / Eclipse / VS Code):**
  1. Import the project as a **Maven** project and select **JDK 21+** as the Project SDK.
  2. Either run the Maven goal `javafx:run` from the Maven tool window, **or** run the `main` method in `edu.fcai.pp.parallel_merge_sort_fork_join.Launcher` (`Launcher.java` delegates to `Application.launch(SortApp.class, args)` so it runs cleanly without extra VM flags).

### 4. Package the Project

- **Linux / macOS:**
  ```bash
  ./mvnw clean package
  ```
- **Windows:**
  ```powershell
  .\mvnw.cmd clean package
  ```

This compiles the module, executes all JUnit 5 tests, and builds the JAR artifact under `target/parallel_merge_sort_fork_join-1.0-SNAPSHOT.jar`.

---

## Team Members & Responsibilities

| Name                  | GitHub                                                             | Module |
|-----------------------|--------------------------------------------------------------------|--------|
| Abdelhalim Yasser     | [@abdelhalimyasser](https://github.com/abdelhalimyasser)           | - Core - GUI |
| Ali Samy              | [@AliSamy12](https://github.com/Aly-Sami)                          | - Core - GUI |
| Nour Eldeen Shaban    | [@noureldeenshaaban](https://github.com/noureldeenshaaban)         | - Parallel Module |
| Yousef Mohamed        | [@yousefmass](https://github.com/yousefmass)                       | - Parallel Module |
| Basmalah Ahmed        | [@basmalah-2006](https://github.com/basmalah-2006)                 | - Sequential Module |
| Habiba Moamen         | [@habiba596](https://github.com/habiba596)                         | - Sequential Module |

---

## Team Git Workflow

1. Pull the latest changes before starting your work:
   ```bash
   git pull origin main
   ```
2. Stage and commit your work:
   ```bash
   git add .
   git commit -m "your commit message" -m "Co-authored-by: $(git config user.name) <$(git config user.email)>"
   ```
3. Push your changes:
   ```bash
   git push origin main
   ```

---
<p align="center">
  <strong>FCAI – Capital University ~ (Formerly Helwan University) </strong><br>
  Parallel Processing · CS-471 · Final Project · 2026/2027<br>
</p>
