package edu.fcai.pp.parallel_merge_sort_fork_join.parallel;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;
import edu.fcai.pp.parallel_merge_sort_fork_join.sequential.SequentialMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.ArrayGenerator;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.SortValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParallelMergeSortTest {

    // small threshold so that even small arrays are really split into several tasks
    private final ParallelMergeSort sorter =
            new ParallelMergeSort(new SortConfig(4, 4, SortObserver.NO_OP));

    @AfterEach
    void tearDown() {
        sorter.close();
    }

    // ---------- int[] : basic cases ----------

    @Test
    void sortsEmptyArray() {
        assertSorts(new int[]{}, new int[]{});
    }

    @Test
    void sortsSingleElementArray() {
        assertSorts(new int[]{7}, new int[]{7});
    }

    @Test
    void sortsTwoElementArray() {
        assertSorts(new int[]{2, 1}, new int[]{1, 2});
    }

    @Test
    void sortsAlreadySortedArray() {
        assertSorts(
                new int[]{-5, -1, 0, 3, 8, 12, 20, 21, 22, 30},
                new int[]{-5, -1, 0, 3, 8, 12, 20, 21, 22, 30}
        );
    }

    @Test
    void sortsReverseSortedArray() {
        assertSorts(
                new int[]{9, 8, 7, 6, 5, 4, 3, 2, 1},
                new int[]{1, 2, 3, 4, 5, 6, 7, 8, 9}
        );
    }

    @Test
    void sortsArrayWithDuplicates() {
        assertSorts(
                new int[]{4, 2, 4, 1, 2, 4, 1, 3, 3, 4, 2},
                new int[]{1, 1, 2, 2, 2, 3, 3, 4, 4, 4, 4}
        );
    }

    @Test
    void sortsArrayWithAllEqualElements() {
        int[] input = new int[50];
        Arrays.fill(input, 5);
        assertSorts(input, input.clone());
    }

    @Test
    void sortsNegativeAndZeroValues() {
        assertSorts(
                new int[]{0, -10, 5, -3, 0, 2, -1, 7, -8},
                new int[]{-10, -8, -3, -1, 0, 0, 2, 5, 7}
        );
    }

    @Test
    void sortsExtremeValues() {
        assertSorts(
                new int[]{Integer.MAX_VALUE, 0, Integer.MIN_VALUE, -1, 1, Integer.MAX_VALUE, Integer.MIN_VALUE},
                new int[]{Integer.MIN_VALUE, Integer.MIN_VALUE, -1, 0, 1, Integer.MAX_VALUE, Integer.MAX_VALUE}
        );
    }

    // ---------- int[] : generated distributions ----------

    @Test
    void sortsRandomArrayAndMatchesArraysSort() {
        assertMatchesArraysSort(ArrayGenerator.randomIntArray(5_000));
    }

    @Test
    void sortsSortedArrayFromGenerator() {
        assertMatchesArraysSort(ArrayGenerator.sortedIntArray(5_000));
    }

    @Test
    void sortsReverseArrayFromGenerator() {
        assertMatchesArraysSort(ArrayGenerator.reverseIntArray(5_000));
    }

    @Test
    void sortsArrayWithManyDuplicatesFromGenerator() {
        assertMatchesArraysSort(ArrayGenerator.duplicatesIntArray(5_000, 10));
    }

    @Test
    void sortsLargeArray() {
        int[] actual = new Random(12345L)
                .ints(1_000_000, -1_000_000, 1_000_000)
                .toArray();
        int[] expected = actual.clone();
        Arrays.sort(expected);

        try (ParallelMergeSort big = new ParallelMergeSort(SortConfig.defaultConfig())) {
            big.sort(actual);
        }

        assertArrayEquals(expected, actual);
    }

    @Test
    void parallelResultMatchesSequentialResult() {
        int[] data = ArrayGenerator.randomIntArray(20_000);

        int[] parallel = data.clone();
        int[] sequential = data.clone();

        sorter.sort(parallel);
        new SequentialMergeSort().sort(sequential);

        assertArrayEquals(sequential, parallel);
    }

    // ---------- configuration: threshold & thread count ----------

    @Test
    void worksWithThresholdOfOne() {
        assertSortsWithConfig(new SortConfig(1, 4, SortObserver.NO_OP), 2_000);
    }

    @Test
    void worksWhenThresholdIsLargerThanArray() {
        assertSortsWithConfig(new SortConfig(1_000_000, 4, SortObserver.NO_OP), 2_000);
    }

    @Test
    void worksWithSingleThread() {
        assertSortsWithConfig(new SortConfig(8, 1, SortObserver.NO_OP), 5_000);
    }

    @Test
    void worksWithManyThreads() {
        assertSortsWithConfig(new SortConfig(8, 16, SortObserver.NO_OP), 5_000);
    }

    @Test
    void worksWithDifferentThresholds() {
        for (int threshold : new int[]{1, 2, 3, 7, 16, 100, 1_000}) {
            assertSortsWithConfig(new SortConfig(threshold, 4, SortObserver.NO_OP), 3_001);
        }
    }

    @Test
    void sortsRepeatedlyWithTheSameSorter() {
        for (int i = 0; i < 20; i++) {
            assertMatchesArraysSort(ArrayGenerator.randomIntArray(1_000));
        }
    }

    // ---------- object arrays ----------

    @Test
    void sortsObjectsUsingComparatorAndKeepsEqualItemsStable() {
        Item firstTwo = new Item(2, "first 2");
        Item firstOne = new Item(1, "first 1");
        Item secondTwo = new Item(2, "second 2");
        Item secondOne = new Item(1, "second 1");

        Item[] actual = {firstTwo, firstOne, secondTwo, secondOne};
        Item[] expected = {firstOne, secondOne, firstTwo, secondTwo};

        // threshold 1 forces the stable merge to happen across task boundaries
        try (ParallelMergeSort tiny = new ParallelMergeSort(new SortConfig(1, 4, SortObserver.NO_OP))) {
            tiny.sort(actual, Comparator.comparingInt(item -> item.key));
        }

        assertSame(expected[0], actual[0]);
        assertArrayEquals(expected, actual);
    }

    @Test
    void sortsStringsWithNaturalOrder() {
        String[] actual = {"pear", "apple", "fig", "banana", "cherry", "date", "apple"};
        String[] expected = actual.clone();
        Arrays.sort(expected);

        sorter.sort(actual, Comparator.naturalOrder());

        assertArrayEquals(expected, actual);
    }

    @Test
    void sortsWithReversedComparator() {
        Integer[] actual = {5, 3, 9, 1, 7, 2, 8, 4, 6, 0};

        sorter.sort(actual, Comparator.reverseOrder());

        assertArrayEquals(new Integer[]{9, 8, 7, 6, 5, 4, 3, 2, 1, 0}, actual);
    }

    @Test
    void sortsEmptyObjectArray() {
        String[] actual = {};

        sorter.sort(actual, Comparator.naturalOrder());

        assertArrayEquals(new String[]{}, actual);
    }

    @Test
    void sortsSingleObjectArray() {
        String[] actual = {"only"};

        sorter.sort(actual, Comparator.naturalOrder());

        assertArrayEquals(new String[]{"only"}, actual);
    }

    @Test
    void sortsLargeObjectArrayStablyAndMatchesArraysSort() {
        int size = 50_000;
        Random random = new Random(54321L);
        Item[] actual = new Item[size];

        for (int i = 0; i < size; i++) {
            actual[i] = new Item(random.nextInt(11), "item-" + i, i);
        }

        Comparator<Item> byKey = Comparator.comparingInt(item -> item.key);

        Item[] expected = actual.clone();
        Arrays.sort(expected, byKey); // Arrays.sort on objects is stable too

        sorter.sort(actual, byKey);

        assertArrayEquals(expected, actual);
        assertTrue(SortValidator.isSorted(actual, byKey));

        for (int i = 1; i < actual.length; i++) {
            if (actual[i - 1].key == actual[i].key) {
                assertTrue(
                        actual[i - 1].originalIndex < actual[i].originalIndex,
                        "Items with equal keys should keep their original order"
                );
            }
        }
    }

    // ---------- argument validation ----------

    @Test
    void rejectsNullIntegerArray() {
        assertThrows(NullPointerException.class, () -> sorter.sort((int[]) null));
    }

    @Test
    void rejectsNullObjectArray() {
        assertThrows(
                NullPointerException.class,
                () -> sorter.sort((Item[]) null, Comparator.comparingInt(item -> item.key))
        );
    }

    @Test
    void rejectsNullComparator() {
        Item[] items = {new Item(2, "A"), new Item(1, "B")};

        assertThrows(NullPointerException.class, () -> sorter.sort(items, null));
    }

    @Test
    void rejectsNullConfig() {
        assertThrows(NullPointerException.class, () -> new ParallelMergeSort(null));
    }

    // ---------- metadata / lifecycle ----------

    @Test
    void defaultConstructorUsesDefaultConfig() {
        try (ParallelMergeSort defaultSorter = new ParallelMergeSort()) {
            assertEquals(SortConfig.defaultConfig().threshold(), defaultSorter.getConfig().threshold());
            assertEquals(SortConfig.defaultConfig().threadCount(), defaultSorter.getConfig().threadCount());
        }
    }

    @Test
    void exposesTheConfigItWasCreatedWith() {
        SortConfig config = new SortConfig(16, 2, SortObserver.NO_OP);
        try (ParallelMergeSort custom = new ParallelMergeSort(config)) {
            assertSame(config, custom.getConfig());
        }
    }

    @Test
    void hasAReadableSortName() {
        assertNotNull(sorter.getSortName());
        assertTrue(sorter.getSortName().contains("Parallel"));
    }

    @Test
    void closeCanBeCalledTwice() {
        ParallelMergeSort s = new ParallelMergeSort();
        s.close();
        s.close();
    }

    @Test
    void sortingAfterCloseIsRejected() {
        ParallelMergeSort s = new ParallelMergeSort(new SortConfig(4, 2, SortObserver.NO_OP));
        s.close();

        assertThrows(RejectedExecutionException.class, () -> s.sort(ArrayGenerator.randomIntArray(100)));
    }

    // ---------- observer ----------

    @Test
    void notifiesObserverAboutSplitsAndMergesLikeTheSequentialSort() {
        int[] data = {4, 3, 2, 1};

        CountingObserver observer = new CountingObserver();
        try (ParallelMergeSort observed = new ParallelMergeSort(new SortConfig(1, 4, observer))) {
            observed.sort(data);
        }

        // same numbers as SequentialMergeSortTest: n - 1 splits and n - 1 merges
        assertEquals(3, observer.splits.get());
        assertEquals(3, observer.merges.get());
    }

    @Test
    void observerCountsDoNotDependOnThreshold() {
        int n = 1_000;

        for (int threshold : new int[]{1, 10, 100, 5_000}) {
            CountingObserver observer = new CountingObserver();
            try (ParallelMergeSort observed = new ParallelMergeSort(new SortConfig(threshold, 4, observer))) {
                observed.sort(ArrayGenerator.randomIntArray(n));
            }

            assertEquals(n - 1, observer.splits.get(), "splits, threshold=" + threshold);
            assertEquals(n - 1, observer.merges.get(), "merges, threshold=" + threshold);
        }
    }

    @Test
    void observerIsAlsoUsedWhenSortingObjects() {
        CountingObserver observer = new CountingObserver();
        Integer[] data = {5, 4, 3, 2, 1, 0, 9, 8};

        try (ParallelMergeSort observed = new ParallelMergeSort(new SortConfig(2, 4, observer))) {
            observed.sort(data, Comparator.naturalOrder());
        }

        assertEquals(data.length - 1, observer.splits.get());
        assertEquals(data.length - 1, observer.merges.get());
    }

    @Test
    void exceptionFromObserverIsPropagatedToTheCaller() {
        SortObserver failing = new SortObserver() {
            @Override
            public void onSplit(int left, int mid, int right) {
                throw new IllegalStateException("boom");
            }

            @Override
            public void onMerge(int left, int mid, int right) {
            }
        };

        try (ParallelMergeSort broken = new ParallelMergeSort(new SortConfig(2, 4, failing))) {
            assertThrows(IllegalStateException.class, () -> broken.sort(new int[]{3, 2, 1, 0, 5, 4}));
        }
    }

    // ---------- helpers ----------

    private void assertSorts(int[] input, int[] expected) {
        int[] actual = input.clone();

        sorter.sort(actual);

        assertArrayEquals(expected, actual);
        assertTrue(SortValidator.isSorted(actual));
    }

    private void assertMatchesArraysSort(int[] data) {
        int[] actual = data.clone();
        int[] expected = data.clone();
        Arrays.sort(expected);

        sorter.sort(actual);

        assertArrayEquals(expected, actual);
        assertTrue(SortValidator.isSorted(actual));
        assertTrue(SortValidator.arrayEquals(actual, data));
    }

    private void assertSortsWithConfig(SortConfig config, int size) {
        int[] data = ArrayGenerator.randomIntArray(size);
        int[] expected = data.clone();
        Arrays.sort(expected);

        try (ParallelMergeSort custom = new ParallelMergeSort(config)) {
            custom.sort(data);
        }

        assertArrayEquals(expected, data);
    }

    /** Thread-safe, because the parallel sort calls the observer from several worker threads. */
    private static class CountingObserver implements SortObserver {
        final AtomicInteger splits = new AtomicInteger();
        final AtomicInteger merges = new AtomicInteger();

        @Override
        public void onSplit(int left, int mid, int right) {
            splits.incrementAndGet();
        }

        @Override
        public void onMerge(int left, int mid, int right) {
            merges.incrementAndGet();
        }
    }

    private static class Item {
        private final int key;
        private final String name;
        private final int originalIndex;

        private Item(int key, String name) {
            this(key, name, -1);
        }

        private Item(int key, String name, int originalIndex) {
            this.key = key;
            this.name = name;
            this.originalIndex = originalIndex;
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
