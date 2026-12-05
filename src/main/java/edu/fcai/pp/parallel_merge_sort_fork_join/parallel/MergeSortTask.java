package edu.fcai.pp.parallel_merge_sort_fork_join.parallel;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;
import edu.fcai.pp.parallel_merge_sort_fork_join.sequential.SequentialMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.MergeHelper;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Objects;
import java.util.concurrent.RecursiveAction;

/**
 * Fork/Join task that sorts the inclusive range {@code [left, right]} of an {@code int[]}.
 *
 * <p>If the range length is {@code <= config.threshold()} the range is sorted sequentially
 * (so we don't pay task-creation overhead for tiny ranges). Otherwise the range is split in
 * the middle, the two halves are sorted in parallel, and then merged with {@link MergeHelper}.
 *
 * <p>All tasks share one {@code arr} and one {@code aux} array. This is safe because
 * sibling tasks always work on disjoint index ranges, and a parent only merges after
 * both children have been joined.
 *
 * <p><b>Note:</b> the {@link SortObserver} may be called concurrently from several
 * worker threads, so observers must be thread-safe.
 */
@SuppressWarnings("serial") // tasks are never serialized
public class MergeSortTask extends RecursiveAction {

    private final int[] arr;
    private final int[] aux;
    private final int left;
    private final int right;
    private final SortConfig config;

    public MergeSortTask(int[] arr, int[] aux, int left, int right, SortConfig config) {
        Objects.requireNonNull(arr, "Array must not be null");
        Objects.requireNonNull(aux, "Auxiliary array must not be null");
        Objects.requireNonNull(config, "Config must not be null");
        checkRange(arr.length, aux.length, left, right);

        this.arr = arr;
        this.aux = aux;
        this.left = left;
        this.right = right;
        this.config = config;
    }

    @Override
    protected void compute() {
        int length = right - left + 1;

        if (length <= config.threshold()) {
            sequentialSort(arr, left, right, config.observer());
            return;
        }

        int mid = left + (right - left) / 2;
        SortObserver observer = config.observer();

        observer.onSplit(left, mid, right);

        MergeSortTask leftTask = new MergeSortTask(arr, aux, left, mid, config);
        MergeSortTask rightTask = new MergeSortTask(arr, aux, mid + 1, right, config);

        rightTask.fork();      // run the right half in another worker
        leftTask.compute();    // run the left half in the current thread
        rightTask.join();      // wait for the right half

        MergeHelper.merge(arr, aux, left, mid, right);

        observer.onMerge(left, mid, right);
    }

    /**
     * Sorts {@code [left, right]} using the team's {@link SequentialMergeSort}.
     * The range is copied out, sorted, and copied back. Observer indices are shifted
     * by {@code left} so they still refer to positions in the original array.
     */
    private static void sequentialSort(int[] arr, int left, int right, SortObserver observer) {
        int[] part = Arrays.copyOfRange(arr, left, right + 1);
        new SequentialMergeSort(shifted(observer, left)).sort(part);
        System.arraycopy(part, 0, arr, left, part.length);
    }

    private static SortObserver shifted(SortObserver observer, int offset) {
        return new SortObserver() {
            @Override
            public void onSplit(int left, int mid, int right) {
                observer.onSplit(left + offset, mid + offset, right + offset);
            }

            @Override
            public void onMerge(int left, int mid, int right) {
                observer.onMerge(left + offset, mid + offset, right + offset);
            }
        };
    }

    private static void checkRange(int arrLength, int auxLength, int left, int right) {
        if (auxLength < arrLength) {
            throw new IllegalArgumentException("Auxiliary array must be at least as long as the array");
        }
        if (left < 0 || right >= arrLength || left > right) {
            throw new IllegalArgumentException(
                    "Invalid range [" + left + ", " + right + "] for array of length " + arrLength);
        }
    }

    /**
     * Same task but for object arrays sorted with a {@link Comparator}.
     * The merge is stable, so equal elements keep their original order.
     */
    @SuppressWarnings("serial")
    public static class ForObjects<T> extends RecursiveAction {

        private final T[] arr;
        private final T[] aux;
        private final int left;
        private final int right;
        private final Comparator<? super T> comparator;
        private final SortConfig config;

        public ForObjects(T[] arr, T[] aux, int left, int right,
                          Comparator<? super T> comparator, SortConfig config) {
            Objects.requireNonNull(arr, "Array must not be null");
            Objects.requireNonNull(aux, "Auxiliary array must not be null");
            Objects.requireNonNull(comparator, "Comparator must not be null");
            Objects.requireNonNull(config, "Config must not be null");
            checkRange(arr.length, aux.length, left, right);

            this.arr = arr;
            this.aux = aux;
            this.left = left;
            this.right = right;
            this.comparator = comparator;
            this.config = config;
        }

        @Override
        protected void compute() {
            int length = right - left + 1;

            if (length <= config.threshold()) {
                sequentialSort(arr, left, right, comparator, config.observer());
                return;
            }

            int mid = left + (right - left) / 2;
            SortObserver observer = config.observer();

            observer.onSplit(left, mid, right);

            ForObjects<T> leftTask = new ForObjects<>(arr, aux, left, mid, comparator, config);
            ForObjects<T> rightTask = new ForObjects<>(arr, aux, mid + 1, right, comparator, config);

            rightTask.fork();
            leftTask.compute();
            rightTask.join();

            MergeHelper.merge(arr, aux, left, mid, right, comparator);

            observer.onMerge(left, mid, right);
        }

        private static <T> void sequentialSort(T[] arr, int left, int right,
                                               Comparator<? super T> comparator, SortObserver observer) {
            T[] part = Arrays.copyOfRange(arr, left, right + 1);
            new SequentialMergeSort(shifted(observer, left)).sort(part, comparator);
            System.arraycopy(part, 0, arr, left, part.length);
        }
    }
}
