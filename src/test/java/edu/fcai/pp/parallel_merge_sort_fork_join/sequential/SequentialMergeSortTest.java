package edu.fcai.pp.parallel_merge_sort_fork_join.sequential;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.SortValidator;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SequentialMergeSortTest {

    private final SequentialMergeSort sorter = new SequentialMergeSort();

    @Test
    void sortsEmptyArray() {
        assertSorts(new int[]{}, new int[]{});
    }

    @Test
    void sortsSingleElementArray() {
        assertSorts(new int[]{7}, new int[]{7});
    }

    @Test
    void sortsAlreadySortedArray() {
        assertSorts(
                new int[]{-5, -1, 0, 3, 8, 12},
                new int[]{-5, -1, 0, 3, 8, 12}
        );
    }

    @Test
    void sortsReverseSortedArray() {
        assertSorts(
                new int[]{9, 7, 5, 3, 1},
                new int[]{1, 3, 5, 7, 9}
        );
    }

    @Test
    void sortsArrayWithDuplicates() {
        assertSorts(
                new int[]{4, 2, 4, 1, 2, 4, 1},
                new int[]{1, 1, 2, 2, 4, 4, 4}
        );
    }

    @Test
    void sortsNegativeAndZeroValues() {
        assertSorts(
                new int[]{0, -10, 5, -3, 0, 2, -1},
                new int[]{-10, -3, -1, 0, 0, 2, 5}
        );
    }

    @Test
    void sortsLargeArray() {
        int[] actual = new Random(12345L)
                .ints(100_000, -100_000, 100_000)
                .toArray();

        int[] expected = actual.clone();
        Arrays.sort(expected);

        sorter.sort(actual);

        assertArrayEquals(expected, actual);
    }

    @Test
    void rejectsNullIntegerArray() {
        assertThrows(
                NullPointerException.class,
                () -> sorter.sort((int[]) null)
        );
    }

    @Test
    void rejectsNullObjectArray() {
        assertThrows(
                NullPointerException.class,
                () -> sorter.sort(
                        (Item[]) null,
                        Comparator.comparingInt(item -> item.key)
                )
        );
    }

    @Test
    void rejectsNullComparator() {
        Item[] items = {
                new Item(2, "A"),
                new Item(1, "B")
        };

        assertThrows(
                NullPointerException.class,
                () -> sorter.sort(items, null)
        );
    }

    @Test
    void sortsObjectsUsingComparatorAndKeepsEqualItemsStable() {
        Item firstTwo = new Item(2, "first 2");
        Item firstOne = new Item(1, "first 1");
        Item secondTwo = new Item(2, "second 2");
        Item secondOne = new Item(1, "second 1");

        Item[] actual = {firstTwo, firstOne, secondTwo, secondOne};
        Item[] expected = {firstOne, secondOne, firstTwo, secondTwo};

        Comparator<Item> byKey = Comparator.comparingInt(item -> item.key);

        sorter.sort(actual, byKey);

        assertArrayEquals(expected, actual);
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
        int size = 10_000;
        Random random = new Random(54321L);
        Item[] actual = new Item[size];

        for (int i = 0; i < size; i++) {
            int key = random.nextInt(11);
            actual[i] = new Item(key, "item-" + i, i);
        }

        Comparator<Item> byKey = Comparator.comparingInt(item -> item.key);

        Item[] expected = actual.clone();
        Arrays.sort(expected, byKey);

        sorter.sort(actual, byKey);

        assertArrayEquals(expected, actual);

        for (int i = 1; i < actual.length; i++) {
            if (actual[i - 1].key == actual[i].key) {
                assertTrue(
                        actual[i - 1].originalIndex < actual[i].originalIndex,
                        "Items with equal keys should keep their original order"
                );
            }
        }
    }

    @Test
    void notifiesObserverAboutSplitsAndMerges() {
        int[] splitCount = {0};
        int[] mergeCount = {0};

        SortObserver observer = new SortObserver() {
            @Override
            public void onSplit(int left, int mid, int right) {
                splitCount[0]++;
            }

            @Override
            public void onMerge(int left, int mid, int right) {
                mergeCount[0]++;
            }
        };

        SequentialMergeSort observedSorter =
                new SequentialMergeSort(observer);

        observedSorter.sort(new int[]{4, 3, 2, 1});

        assertEquals(3, splitCount[0]);
        assertEquals(3, mergeCount[0]);
    }

    private void assertSorts(int[] input, int[] expected) {
        int[] actual = input.clone();

        sorter.sort(actual);

        assertArrayEquals(expected, actual);
        assertTrue(SortValidator.isSorted(actual));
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