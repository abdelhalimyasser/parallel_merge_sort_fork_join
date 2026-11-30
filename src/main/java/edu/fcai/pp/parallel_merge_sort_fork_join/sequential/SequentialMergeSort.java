package edu.fcai.pp.parallel_merge_sort_fork_join.sequential;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.Sorter;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.MergeHelper;

import java.util.Comparator;
import java.util.Objects;

public class SequentialMergeSort implements Sorter {

    private final SortObserver observer;

    public SequentialMergeSort() {
        this(SortObserver.NO_OP);
    }

    public SequentialMergeSort(SortObserver observer) {
        this.observer = observer == null ? SortObserver.NO_OP : observer;
    }

    @Override
    public void sort(int[] array) {
        Objects.requireNonNull(array, "Array must not be null");

        int[] auxiliary = new int[array.length];
        mergeSort(array, auxiliary, 0, array.length - 1);
    }

    private void mergeSort(int[] array, int[] auxiliary, int left, int right) {
        if (left >= right) {
            return;
        }

        int middle = left + (right - left) / 2;

        observer.onSplit(left, middle, right);

        mergeSort(array, auxiliary, left, middle);
        mergeSort(array, auxiliary, middle + 1, right);

        MergeHelper.merge(array, auxiliary, left, middle, right);

        observer.onMerge(left, middle, right);
    }

    @Override
    public <T> void sort(T[] array, Comparator<? super T> comparator) {
        Objects.requireNonNull(array, "Array must not be null");
        Objects.requireNonNull(comparator, "Comparator must not be null");

        T[] auxiliary = array.clone();
        mergeSort(array, auxiliary, 0, array.length - 1, comparator);
    }

    private <T> void mergeSort(T[] array, T[] auxiliary, int left, int right, Comparator<? super T> comparator
    ) {
        if (left >= right) {
            return;
        }

        int middle = left + (right - left) / 2;

        observer.onSplit(left, middle, right);

        mergeSort(array, auxiliary, left, middle, comparator);
        mergeSort(array, auxiliary, middle + 1, right, comparator);

        MergeHelper.merge(array, auxiliary, left, middle, right, comparator);

        observer.onMerge(left, middle, right);
    }

    @Override
    public String getSortName() {
        return "Sequential Merge Sort";
    }
}