package edu.fcai.pp.parallel_merge_sort_fork_join.benchmark;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.Sorter;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BenchmarkRunnerTest {

    private final BenchmarkRunner runner = new BenchmarkRunner();

    @Test
    void returnsResultsForEveryDistributionAlgorithmSizeAndThreshold() {
        int[] sizes = {0, 8};
        int[] thresholds = {2, 5};

        List<BenchmarkResult> results = runner.runAll(sizes, thresholds);

        assertEquals(4 * sizes.length * (2 + thresholds.length), results.size());
        assertEquals(Set.of("random", "sorted", "reverse", "duplicates"),
                results.stream().map(BenchmarkResult::distribution).collect(Collectors.toSet()));
        assertEquals(Set.of("Sequential Merge Sort", "Arrays.parallelSort",
                        "Parallel Merge Sort (Fork/Join)"),
                results.stream().map(BenchmarkResult::algorithm).collect(Collectors.toSet()));
        assertTrue(results.stream()
                .filter(result -> result.algorithm().equals("Parallel Merge Sort (Fork/Join)"))
                .map(BenchmarkResult::threshold)
                .collect(Collectors.toSet())
                .containsAll(Set.of(2, 5)));
        assertTrue(results.stream()
                .filter(result -> !result.algorithm().equals("Parallel Merge Sort (Fork/Join)"))
                .allMatch(result -> result.threshold() == 0));
    }

    @Test
    void usesSequentialMergeSortAsFiniteSpeedupBaseline() {
        List<BenchmarkResult> results = runner.runAll(new int[]{1, 16}, new int[]{4});

        assertTrue(results.stream()
                .filter(result -> result.algorithm().equals("Sequential Merge Sort"))
                .allMatch(result -> result.speedup() == 1.0));
        assertTrue(results.stream().allMatch(result -> Double.isFinite(result.speedup())));
        assertTrue(results.stream().allMatch(result -> result.speedup() >= 0.0));
    }

    @Test
    void returnsNoResultsForEmptySizesOrThresholds() {
        assertTrue(runner.runAll(new int[0], new int[]{1}).isEmpty());
        assertTrue(runner.runAll(new int[]{5}, new int[0]).isEmpty());
    }

    @Test
    void rejectsNullOrInvalidSizesAndThresholds() {
        assertThrows(IllegalArgumentException.class, () -> runner.runAll(null, new int[]{1}));
        assertThrows(IllegalArgumentException.class, () -> runner.runAll(new int[]{1}, null));
        assertThrows(IllegalArgumentException.class, () -> runner.runAll(new int[]{-1}, new int[]{1}));
        assertThrows(IllegalArgumentException.class, () -> runner.runAll(new int[]{1}, new int[]{0}));
        assertThrows(IllegalArgumentException.class, () -> runner.runAll(new int[]{1}, new int[]{-1}));
        assertThrows(IllegalArgumentException.class, () -> runner.runAll(new int[0], new int[]{0}));
    }

    @Test
    void rejectsIncorrectCustomSorterOutput() {
        Sorter brokenSorter = new Sorter() {
            @Override
            public void sort(int[] array) {
                array[0] = 1;
                array[1] = 0;
            }

            @Override
            public <T> void sort(T[] array, java.util.Comparator<? super T> comparator) {
                Arrays.sort(array, comparator);
            }

            @Override
            public String getSortName() {
                return "Broken Sorter";
            }
        };

        BenchmarkRunner customRunner = new BenchmarkRunner(List.of(brokenSorter));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> customRunner.runAll(new int[]{2}, new int[]{1}));
        assertFalse(exception.getMessage().isBlank());
    }
}