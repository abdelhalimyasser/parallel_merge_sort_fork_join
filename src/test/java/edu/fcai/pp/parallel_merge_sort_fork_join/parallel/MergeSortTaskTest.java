package edu.fcai.pp.parallel_merge_sort_fork_join.parallel;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ForkJoinPool;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MergeSortTaskTest {

    private static final ForkJoinPool POOL = new ForkJoinPool(4);

    @AfterAll
    static void shutDownPool() {
        POOL.shutdown();
    }

    private static SortConfig config(int threshold) {
        return new SortConfig(threshold, 4, SortObserver.NO_OP);
    }

    // ---------- int[] task ----------

    @Test
    void sortsTheWholeRange() {
        int[] actual = {5, 2, 9, 1, 5, 6, 0, -3};
        int[] expected = actual.clone();
        Arrays.sort(expected);

        POOL.invoke(new MergeSortTask(actual, new int[actual.length], 0, actual.length - 1, config(2)));

        assertArrayEquals(expected, actual);
    }

    @Test
    void sortsOnlyTheGivenRangeAndLeavesTheRestUntouched() {
        int[] actual = {90, 80, 7, 3, 9, 1, 5, 2, 70, 60};

        // sort indices 2..7 only
        POOL.invoke(new MergeSortTask(actual, new int[actual.length], 2, 7, config(2)));

        assertArrayEquals(new int[]{90, 80, 1, 2, 3, 5, 7, 9, 70, 60}, actual);
    }

    @Test
    void sortsASingleElementRangeWithoutChangingAnything() {
        int[] actual = {3, 2, 1};

        POOL.invoke(new MergeSortTask(actual, new int[3], 1, 1, config(1)));

        assertArrayEquals(new int[]{3, 2, 1}, actual);
    }

    @Test
    void sortsInlineWhenRangeIsNotLargerThanThreshold() {
        // threshold >= length means the task never forks; it must still sort correctly
        int[] actual = {4, 3, 2, 1, 0};

        POOL.invoke(new MergeSortTask(actual, new int[5], 0, 4, config(5)));

        assertArrayEquals(new int[]{0, 1, 2, 3, 4}, actual);
    }

    @Test
    void sortsLargeRandomRangeLikeArraysSort() {
        int[] actual = new Random(7L).ints(200_000, -50_000, 50_000).toArray();
        int[] expected = actual.clone();
        Arrays.sort(expected);

        POOL.invoke(new MergeSortTask(actual, new int[actual.length], 0, actual.length - 1, config(512)));

        assertArrayEquals(expected, actual);
    }

    @Test
    void worksWithoutAnExplicitPoolByRunningInTheCommonPool() {
        int[] actual = {8, 7, 6, 5, 4, 3, 2, 1};

        new MergeSortTask(actual, new int[8], 0, 7, config(2)).invoke();

        assertArrayEquals(new int[]{1, 2, 3, 4, 5, 6, 7, 8}, actual);
    }

    @Test
    void reportsEverySplitWithAValidRangeAndMiddle() {
        List<int[]> splits = Collections.synchronizedList(new ArrayList<>());
        List<int[]> merges = Collections.synchronizedList(new ArrayList<>());

        SortObserver recorder = new SortObserver() {
            @Override
            public void onSplit(int left, int mid, int right) {
                splits.add(new int[]{left, mid, right});
            }

            @Override
            public void onMerge(int left, int mid, int right) {
                merges.add(new int[]{left, mid, right});
            }
        };

        int[] actual = {8, 7, 6, 5, 4, 3, 2, 1};
        POOL.invoke(new MergeSortTask(actual, new int[8], 0, 7, new SortConfig(2, 4, recorder)));

        assertEquals(7, splits.size());
        assertEquals(7, merges.size());

        for (int[] s : splits) {
            assertTrue(s[0] <= s[1] && s[1] < s[2], "bad split " + Arrays.toString(s));
        }

        // every split must have a matching merge with the same range
        List<String> splitKeys = splits.stream().map(Arrays::toString).sorted().toList();
        List<String> mergeKeys = merges.stream().map(Arrays::toString).sorted().toList();
        assertEquals(splitKeys, mergeKeys);
    }

    @Test
    void mergeOfARangeHappensAfterTheMergesOfItsChildren() {
        // the root range [0, 7] must be the very last merge reported
        List<int[]> merges = Collections.synchronizedList(new ArrayList<>());

        SortObserver recorder = new SortObserver() {
            @Override
            public void onSplit(int left, int mid, int right) {
            }

            @Override
            public void onMerge(int left, int mid, int right) {
                merges.add(new int[]{left, mid, right});
            }
        };

        POOL.invoke(new MergeSortTask(
                new int[]{8, 7, 6, 5, 4, 3, 2, 1}, new int[8], 0, 7, new SortConfig(1, 4, recorder)));

        int[] last = merges.get(merges.size() - 1);
        assertArrayEquals(new int[]{0, 3, 7}, last);
    }

    @Test
    void rejectsNullArguments() {
        int[] arr = {1, 2};

        assertThrows(NullPointerException.class, () -> new MergeSortTask(null, arr, 0, 1, config(1)));
        assertThrows(NullPointerException.class, () -> new MergeSortTask(arr, null, 0, 1, config(1)));
        assertThrows(NullPointerException.class, () -> new MergeSortTask(arr, arr, 0, 1, null));
    }

    @Test
    void rejectsInvalidRanges() {
        int[] arr = {1, 2, 3};
        int[] aux = new int[3];

        assertThrows(IllegalArgumentException.class, () -> new MergeSortTask(arr, aux, -1, 2, config(1)));
        assertThrows(IllegalArgumentException.class, () -> new MergeSortTask(arr, aux, 0, 3, config(1)));
        assertThrows(IllegalArgumentException.class, () -> new MergeSortTask(arr, aux, 2, 1, config(1)));
    }

    @Test
    void rejectsTooSmallAuxiliaryArray() {
        int[] arr = {1, 2, 3};

        assertThrows(IllegalArgumentException.class, () -> new MergeSortTask(arr, new int[2], 0, 2, config(1)));
    }

    // ---------- object task ----------

    @Test
    void objectTaskSortsTheWholeRange() {
        String[] actual = {"delta", "alpha", "echo", "charlie", "bravo"};
        String[] expected = actual.clone();
        Arrays.sort(expected);

        POOL.invoke(new MergeSortTask.ForObjects<>(
                actual, actual.clone(), 0, actual.length - 1, Comparator.<String>naturalOrder(), config(1)));

        assertArrayEquals(expected, actual);
    }

    @Test
    void objectTaskSortsOnlyTheGivenRange() {
        Integer[] actual = {9, 8, 5, 4, 3, 2, 1, 0};

        POOL.invoke(new MergeSortTask.ForObjects<>(
                actual, actual.clone(), 2, 5, Comparator.<Integer>naturalOrder(), config(1)));

        assertArrayEquals(new Integer[]{9, 8, 2, 3, 4, 5, 1, 0}, actual);
    }

    @Test
    void objectTaskIsStable() {
        int size = 5_000;
        Random random = new Random(99L);
        int[][] pairs = new int[size][];
        for (int i = 0; i < size; i++) {
            pairs[i] = new int[]{random.nextInt(7), i}; // {key, originalIndex}
        }

        Comparator<int[]> byKey = Comparator.comparingInt(p -> p[0]);

        POOL.invoke(new MergeSortTask.ForObjects<>(
                pairs, pairs.clone(), 0, size - 1, byKey, config(4)));

        for (int i = 1; i < size; i++) {
            assertTrue(pairs[i - 1][0] <= pairs[i][0], "not sorted at " + i);
            if (pairs[i - 1][0] == pairs[i][0]) {
                assertTrue(pairs[i - 1][1] < pairs[i][1], "stability broken at " + i);
            }
        }
    }

    @Test
    void objectTaskRejectsNullArguments() {
        String[] arr = {"a", "b"};
        Comparator<String> cmp = Comparator.naturalOrder();

        assertThrows(NullPointerException.class,
                () -> new MergeSortTask.ForObjects<>(null, arr, 0, 1, cmp, config(1)));
        assertThrows(NullPointerException.class,
                () -> new MergeSortTask.ForObjects<>(arr, null, 0, 1, cmp, config(1)));
        assertThrows(NullPointerException.class,
                () -> new MergeSortTask.ForObjects<>(arr, arr, 0, 1, null, config(1)));
        assertThrows(NullPointerException.class,
                () -> new MergeSortTask.ForObjects<>(arr, arr, 0, 1, cmp, null));
    }

    @Test
    void objectTaskRejectsInvalidRanges() {
        String[] arr = {"a", "b", "c"};
        Comparator<String> cmp = Comparator.naturalOrder();

        assertThrows(IllegalArgumentException.class,
                () -> new MergeSortTask.ForObjects<>(arr, arr.clone(), -1, 2, cmp, config(1)));
        assertThrows(IllegalArgumentException.class,
                () -> new MergeSortTask.ForObjects<>(arr, arr.clone(), 0, 3, cmp, config(1)));
        assertThrows(IllegalArgumentException.class,
                () -> new MergeSortTask.ForObjects<>(arr, new String[2], 0, 2, cmp, config(1)));
    }
}
