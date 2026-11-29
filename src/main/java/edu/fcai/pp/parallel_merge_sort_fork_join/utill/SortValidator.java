package edu.fcai.pp.parallel_merge_sort_fork_join.utill;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Objects;

public final class SortValidator {

    private SortValidator() {}

    public static boolean isSorted(int[] array) {
        Objects.requireNonNull(array, "Array must not be null");
        for (int i = 1; i < array.length; i++) {
            if (array[i] < array[i - 1]) {
                return false;
            }
        }
        return true;
    }

    public static <T> boolean isSorted(T[] array, Comparator<T> comp) {
        Objects.requireNonNull(array, "Array must not be null");
        Objects.requireNonNull(comp, "Comparator must not be null");
        for (int i = 1; i < array.length; i++) {
            if (comp.compare(array[i], array[i - 1]) < 0) {
                return false;
            }
        }
        return true;
    }

    public static boolean arrayEquals(int[] actual, int[] original) {
        if (actual == null || original == null) {
            return actual == original;
        }
        if (actual.length != original.length) {
            return false;
        }

        int[] expected = original.clone();
        Arrays.sort(expected);
        return Arrays.equals(actual, expected);
    }
}