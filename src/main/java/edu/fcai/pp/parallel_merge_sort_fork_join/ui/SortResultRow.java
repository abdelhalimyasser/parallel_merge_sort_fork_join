package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

/**
 * One benchmark measurement row displayed in the Benchmark tab table.
 */
public record SortResultRow(
        String algorithm,
        int size,
        String distribution,
        int threshold,
        int threads,
        double timeMs,
        double speedup,
        boolean valid
) {
}
