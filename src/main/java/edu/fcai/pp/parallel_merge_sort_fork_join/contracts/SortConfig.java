package edu.fcai.pp.parallel_merge_sort_fork_join.contracts;


public record SortConfig(
        final int threshold,
        final int threadCount,
        final SortObserver observer
) {
    public SortConfig {
        if (threshold <= 0) {
            throw new IllegalArgumentException("Threshold must be positive");
        }
        if (threadCount <= 0) {
            throw new IllegalArgumentException("Thread count must be positive");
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

    public static SortConfig withThreshold(final int threshold) {
        return new SortConfig(
                threshold,
                Runtime.getRuntime().availableProcessors(),
                SortObserver.NO_OP
        );
    }
}