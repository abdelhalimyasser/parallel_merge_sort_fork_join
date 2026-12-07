package edu.fcai.pp.parallel_merge_sort_fork_join.benchmark;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.Sorter;
import edu.fcai.pp.parallel_merge_sort_fork_join.parallel.ParallelMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.sequential.SequentialMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.ArrayGenerator;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.SortValidator;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;

/** Runs sorting benchmarks for several input sizes and fork/join thresholds. */
public class BenchmarkRunner {

    private static final int DUPLICATE_VALUE_COUNT = 10;
    private static final String ARRAYS_PARALLEL_SORT = "Arrays.parallelSort";
    private static final List<Distribution> DISTRIBUTIONS = List.of(
            new Distribution("random", ArrayGenerator::randomIntArray),
            new Distribution("sorted", ArrayGenerator::sortedIntArray),
            new Distribution("reverse", ArrayGenerator::reverseIntArray),
            new Distribution("duplicates", size -> ArrayGenerator.duplicatesIntArray(
                    size, Math.clamp(size, 1, DUPLICATE_VALUE_COUNT)))
    );

    private final List<Sorter> sorters;

    public BenchmarkRunner() {
        this(List.of(new SequentialMergeSort()));
    }

    public BenchmarkRunner(List<Sorter> sorters) {
        if (sorters == null) {
            throw new IllegalArgumentException("Sorters must not be null");
        }
        if (sorters.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Sorters must not contain null");
        }
        this.sorters = List.copyOf(sorters);
    }

    public List<BenchmarkResult> runAll(int[] sizes, int[] thresholds) {
        validateInputs(sizes, thresholds);
        if (sizes.length == 0 || thresholds.length == 0) {
            return List.of();
        }

        SequentialMergeSort baselineSorter = sorters.stream()
                .filter(SequentialMergeSort.class::isInstance)
                .map(SequentialMergeSort.class::cast)
                .findFirst()
                .orElseGet(SequentialMergeSort::new);

        List<BenchmarkResult> results = new ArrayList<>();
        for (int size : sizes) {
            for (Distribution distribution : DISTRIBUTIONS) {
                int[] input = distribution.generator().apply(size);
                int[] baselineCopy = input.clone();
                double baselineTimeMs = measure(baselineSorter, baselineCopy);
                validateSorted(baselineSorter.getSortName(), distribution.name(), input, baselineCopy);
                results.add(new BenchmarkResult(baselineSorter.getSortName(), distribution.name(), size,
                        0, baselineTimeMs, 1.0));

                for (Sorter sorter : sorters) {
                    if (sorter instanceof SequentialMergeSort) {
                        continue;
                    }
                    String algorithm = sorter.getSortName();
                    int[] copy = input.clone();
                    double timeMs = measure(sorter, copy);
                    validateSorted(algorithm, distribution.name(), input, copy);
                    results.add(new BenchmarkResult(algorithm, distribution.name(), size,
                            0, timeMs, speedup(baselineTimeMs, timeMs)));
                }

                int[] parallelSortCopy = input.clone();
                double parallelSortTimeMs = measureArraysParallelSort(parallelSortCopy);
                validateSorted(ARRAYS_PARALLEL_SORT, distribution.name(), input, parallelSortCopy);
                results.add(new BenchmarkResult(ARRAYS_PARALLEL_SORT, distribution.name(), size,
                        0, parallelSortTimeMs, speedup(baselineTimeMs, parallelSortTimeMs)));

                for (int threshold : thresholds) {
                    int[] copy = input.clone();
                    double timeMs;
                    String algorithm;
                    try (ParallelMergeSort sorter = new ParallelMergeSort(SortConfig.withThreshold(threshold))) {
                        algorithm = sorter.getSortName();
                        timeMs = measure(sorter, copy);
                    }
                    validateSorted(algorithm, distribution.name(), input, copy);
                    results.add(new BenchmarkResult(algorithm, distribution.name(), size,
                            threshold, timeMs, speedup(baselineTimeMs, timeMs)));
                }
            }
        }
        return List.copyOf(results);
    }

    private static double measure(Sorter sorter, int[] data) {
        long start = System.nanoTime();
        sorter.sort(data);
        return (System.nanoTime() - start) / 1_000_000.0;
    }

    private static double measureArraysParallelSort(int[] data) {
        long start = System.nanoTime();
        java.util.Arrays.parallelSort(data);
        return (System.nanoTime() - start) / 1_000_000.0;
    }

    private static void validateInputs(int[] sizes, int[] thresholds) {
        if (sizes == null || thresholds == null) {
            throw new IllegalArgumentException("Sizes and thresholds must not be null");
        }
        for (int size : sizes) {
            if (size < 0) {
                throw new IllegalArgumentException("Array sizes cannot be negative");
            }
        }
        for (int threshold : thresholds) {
            if (threshold <= 0) {
                throw new IllegalArgumentException("Thresholds must be positive");
            }
        }
    }

    private static void validateSorted(String algorithm, String distribution,
                                       int[] original, int[] sorted) {
        if (!SortValidator.arrayEquals(sorted, original)) {
            throw new IllegalStateException(algorithm + " produced an incorrect result for "
                    + distribution + " input of size " + original.length);
        }
    }

    private static double speedup(double baselineTimeMs, double timeMs) {
        if (baselineTimeMs <= 0.0 || timeMs <= 0.0) {
            return 1.0;
        }
        return baselineTimeMs / timeMs;
    }

    private record Distribution(String name, IntFunction<int[]> generator) {}
}
