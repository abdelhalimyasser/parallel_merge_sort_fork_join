package edu.fcai.pp.parallel_merge_sort_fork_join.parallel;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.Sorter;

import java.util.Comparator;
import java.util.Objects;
import java.util.concurrent.ForkJoinPool;

/**
 * Parallel merge sort built on the Fork/Join framework.
 *
 * <p>The sort runs inside a private {@link ForkJoinPool} sized by
 * {@link SortConfig#threadCount()}, so the number of threads is under our control
 * (important for benchmarking). Ranges smaller than {@link SortConfig#threshold()}
 * are sorted sequentially to limit task-creation overhead.
 *
 * <p>The sorter owns a thread pool, so call {@link #close()} when you are done
 * (or use try-with-resources). Worker threads are daemon threads, so forgetting
 * to close will not keep the JVM alive, but closing releases them immediately.
 * Calling {@code sort} after {@code close} throws
 * {@link java.util.concurrent.RejectedExecutionException}.
 */
public class ParallelMergeSort implements Sorter, AutoCloseable {

    private final SortConfig config;
    private final ForkJoinPool pool;

    public ParallelMergeSort() {
        this(SortConfig.defaultConfig());
    }

    public ParallelMergeSort(SortConfig config) {
        this.config = Objects.requireNonNull(config, "Config must not be null");
        this.pool = new ForkJoinPool(config.threadCount());
    }

    @Override
    public void sort(int[] array) {
        Objects.requireNonNull(array, "Array must not be null");

        if (array.length < 2) {
            return;
        }

        int[] auxiliary = new int[array.length];
        pool.invoke(new MergeSortTask(array, auxiliary, 0, array.length - 1, config));
    }

    @Override
    public <T> void sort(T[] array, Comparator<? super T> comparator) {
        Objects.requireNonNull(array, "Array must not be null");
        Objects.requireNonNull(comparator, "Comparator must not be null");

        if (array.length < 2) {
            return;
        }

        T[] auxiliary = array.clone();
        pool.invoke(new MergeSortTask.ForObjects<>(
                array, auxiliary, 0, array.length - 1, comparator, config));
    }

    @Override
    public String getSortName() {
        return "Parallel Merge Sort (Fork/Join)";
    }

    public SortConfig getConfig() {
        return config;
    }

    /** Shuts down the internal pool. Safe to call more than once. */
    @Override
    public void close() {
        pool.shutdown();
    }
}
