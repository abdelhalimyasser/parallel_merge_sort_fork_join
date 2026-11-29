```mermaid
classDiagram
    direction TB

    namespace core {
        class Sorter {                                       <!-- interface for sorting algorithms -->
            <<interface>>
            +sort(int[] array) void                          <!-- sorts int array -->
            +sort(T[] array, Comparator~T~ comparator) void  <!-- sorts any type of generic array -->
            +getSortName() String                            <!-- returns the name of the sorting algorithm -->
        }

        class SortObserver {  <!-- interface for observing sorting operations -->
            <<interface>>
            +NO_OP SortObserver$                           <!-- default no-op observer, changed when there are gui-->
            +onSplit(int left, int mid, int right) void    <!-- observed when the array is split into two halves -->
            +onMerge(int left, int mid, int right) void    <!-- observed when two halves are merged back together -->
        }

        class contracts.edu.fcai.pp.parallel_merge_sort_fork_join.SortConfig {    <!-- configuration for parallel sorting -->
            <<record>>
            +int threshold                <!-- threshold for switching to sequential sort -->
            +int threadCount              <!-- number of threads to use -->
            +SortObserver observer        <!-- observer for sorting operations -->
            +defaultConfig()$ contracts.edu.fcai.pp.parallel_merge_sort_fork_join.SortConfig  <!-- returns a default configuration -->
        }

        class MergeHelper {   <!-- utility class for merging arrays -->
            <<utility>>
            +merge(int[] arr, int[] aux, int left, int mid, int right)$ void                     <!-- merges two halves of an int array -->
            +merge(T[] arr, T[] aux, int left, int mid, int right, Comparator~T~ comp)$ void     <!-- merges two halves of a generic array -->
        }

        class ArrayGenerator {  <!-- utility class for generating test arrays -->
            <<utility>>
            +randomIntArray(int size)$ int[]                        <!-- generates a random int array -->
            +sortedIntArray(int size)$ int[]                        <!-- generates a sorted int array -->
            +reverseIntArray(int size)$ int[]                       <!-- generates a reverse sorted int array -->
            +duplicatesIntArray(int size, int uniqueCount)$ int[]   <!-- generates an int array with duplicates -->
        }

        class SortValidator {  <!-- utility class for validating sorted arrays -->
            <<utility>>
            +isSorted(int[] array)$ boolean                        <!-- checks if an int array is sorted -->
            +isSorted(T[] array, Comparator~T~ comp)$ boolean      <!-- checks if a generic array is sorted -->
            +arrayEquals(int[] actual, int[] original)$ boolean    <!-- checks if two int arrays are equal -->
        }
    }

    namespace sequential {
        class SequentialMergeSort {  <!-- implementation of sequential merge sort -->
            -SortObserver observer                                       <!-- observer for sorting operations -->
            +SequentialMergeSort()                                       <!-- default constructor -->
            +SequentialMergeSort(SortObserver observer)                  <!-- constructor with observer -->
            +sort(int[] array) void                                      <!-- sorts an int array -->
            +sort(T[] array, Comparator~T~ comparator) void              <!-- sorts a generic array -->
            -mergeSort(int[] arr, int[] aux, int left, int right) void   <!-- recursive helper method for merge sort for int array -->
        }
    }

    namespace parallel {
        class ParallelMergeSort {  <!-- implementation of parallel merge sort -->
            -contracts.edu.fcai.pp.parallel_merge_sort_fork_join.SortConfig config
            -ForkJoinPool pool
            +ParallelMergeSort(contracts.edu.fcai.pp.parallel_merge_sort_fork_join.SortConfig config)      <!-- constructor with configuration -->
            +sort(int[] array) void                    <!-- sorts an int array in parallel -->
            +sort(T[] array, Comparator~T~ comparator) void  <!-- sorts a generic array in parallel -->
        }

        class MergeSortTask {   <!-- task for parallel merge sort -->
            -int[] arr
            -int[] aux
            -int left
            -int right
            -const contracts.edu.fcai.pp.parallel_merge_sort_fork_join.SortConfig config
            #compute() void
        }
    }

    namespace benchmark {
        class BenchmarkResult {   <!-- record for storing benchmark results -->
            <<record>>
            +String algorithm
            +String distribution
            +int size
            +int threshold
            +double timeMs
            +double speedup
        }

        class BenchmarkRunner {  <!-- class for running benchmarks -->
            -List~Sorter~ sorters                                          <!-- list of sorters to benchmark -->
            +runAll(int[] sizes, int[] thresholds) List~BenchmarkResult~   <!-- runs benchmarks for all sorters and returns results -->
            -measure(Sorter sorter, int[] data) double                     <!-- measures the time taken by a sorter to sort an array -->
            -measureArraysParallelSort(int[] data) double                  <!-- measures the time taken by ParallelMergeSort to sort an array -->
        }

        class CsvExporter {
            <<utility>>
            +export(List~BenchmarkResult~ results, Path outputPath)$ void    <!-- exports benchmark results to a CSV file -->
        }
    }


    %% Inheritance & Implementations
    Sorter <|.. SequentialMergeSort : implements
    Sorter <|.. ParallelMergeSort : implements
    RecursiveAction <|-- MergeSortTask : extends
    SortObserver <|.. MainController : implements

    %% Core & Sorting Relationships
    contracts.edu.fcai.pp.parallel_merge_sort_fork_join.SortConfig o-- SortObserver : holds
    SequentialMergeSort --> SortObserver : notifies
    SequentialMergeSort ..> MergeHelper : uses
    ParallelMergeSort *-- contracts.edu.fcai.pp.parallel_merge_sort_fork_join.SortConfig : configured by
    ParallelMergeSort ..> MergeSortTask : invokes via ForkJoinPool
    MergeSortTask ..> MergeHelper : uses
    MergeSortTask ..> SequentialMergeSort : threshold fallback
    MergeSortTask --> SortObserver : notifies

    %% Benchmark Relationships
    BenchmarkRunner o-- Sorter : benchmarks
    BenchmarkRunner ..> ArrayGenerator : generates data
    BenchmarkRunner ..> SortValidator : validates output
    BenchmarkRunner ..> BenchmarkResult : produces
    CsvExporter ..> BenchmarkResult : exports
```