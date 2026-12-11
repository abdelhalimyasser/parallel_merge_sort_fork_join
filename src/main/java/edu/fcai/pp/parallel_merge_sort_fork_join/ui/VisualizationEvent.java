package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import java.util.Objects;

/**
 * Immutable runtime event recorded by {@link VisualizationObserver} during an actual
 * Sequential or Parallel Merge Sort execution.
 */
public record VisualizationEvent(
        int eventIndex,
        long sequenceNumber,
        EventType type,
        int left,
        int mid,
        int right,
        String threadName,
        long timestampNanos,
        long elapsedNanos,
        int[] snapshot
) {

    public enum EventType {
        SPLIT,
        MERGE
    }

    public VisualizationEvent {
        Objects.requireNonNull(type, "Event type must not be null");
        Objects.requireNonNull(threadName, "Thread name must not be null");
        snapshot = snapshot != null ? snapshot.clone() : null;
    }

    @Override
    public int[] snapshot() {
        return snapshot != null ? snapshot.clone() : null;
    }

    public boolean hasSnapshot() {
        return snapshot != null;
    }

    public int rangeLength() {
        return right - left + 1;
    }

    public String rangeText() {
        return "[" + left + ".." + right + "]";
    }

    public String rangeKey() {
        return rangeKey(left, right);
    }

    public static String rangeKey(int left, int right) {
        return left + ":" + right;
    }

    public VisualizationEvent withEventIndex(int index) {
        return new VisualizationEvent(
                index,
                sequenceNumber,
                type,
                left,
                mid,
                right,
                threadName,
                timestampNanos,
                elapsedNanos,
                snapshot
        );
    }

    /**
     * Formats the recorded snapshot for compact display without fabricating values when absent.
     */
    public String formatSnapshot(int maxItems) {
        if (snapshot == null) {
            return "Unavailable (local fallback buffer)";
        }
        return formatIntSlice(snapshot, maxItems);
    }

    public static String formatIntSlice(int[] values, int maxItems) {
        if (values == null) {
            return "Unavailable";
        }
        if (values.length == 0) {
            return "[]";
        }
        int limit = Math.max(2, maxItems);
        StringBuilder sb = new StringBuilder("[");
        if (values.length <= limit) {
            for (int i = 0; i < values.length; i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(values[i]);
            }
        } else {
            int head = Math.max(1, limit - 2);
            for (int i = 0; i < head; i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(values[i]);
            }
            sb.append(", ..., ").append(values[values.length - 1]);
        }
        sb.append(']');
        return sb.toString();
    }

    public static String formatNanos(long nanos) {
        if (nanos < 1_000L) {
            return nanos + " ns";
        }
        if (nanos < 1_000_000L) {
            return String.format("%.2f us", nanos / 1_000.0);
        }
        return String.format("%.3f ms", nanos / 1_000_000.0);
    }
}
