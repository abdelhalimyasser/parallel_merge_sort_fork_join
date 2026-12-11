package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

/**
 * Snapshot of one Split or Merge event captured during visualization.
 */
public record SortStep(
        String type,
        int left,
        int mid,
        int right,
        String threadName,
        int[] snapshot
) {
    public String describe(int stepNum, int total) {
        if ("SPLIT".equals(type)) {
            return String.format("Step %d/%d — SPLIT [%d..%d] into [%d..%d] & [%d..%d] on %s",
                    stepNum, total, left, right, left, mid, mid + 1, right, threadName);
        }
        return String.format("Step %d/%d — MERGE [%d..%d] & [%d..%d] -> [%d..%d] on %s",
                stepNum, total, left, mid, mid + 1, right, left, right, threadName);
    }
}
