package edu.fcai.pp.parallel_merge_sort_fork_join.contracts;


public record SortConfig(
        int threshold,
        int threadCount,
        SortObserver observer
) {
    public SortConfig {
        if (threshold <= 0) {
            throw new IllegalArgumentException("Threshold must be positive, got: " + threshold);
        }
        if (threadCount <= 0) {
            throw new IllegalArgumentException("Thread count must be positive, got: " + threadCount);
        }
        if (observer == null) {
            observer = SortObserver.NO_OP;
        }
    }

    public static SortConfig defaultConfig() {
        return new SortConfig(
                10_000,
                Runtime.getRuntime().availableProcessors(),
                SortObserver.NO_OP
        );
    }

    public static SortConfig withThreshold(int threshold) {
        return new SortConfig(
                threshold,
                Runtime.getRuntime().availableProcessors(),
                SortObserver.NO_OP
        );
    }
}