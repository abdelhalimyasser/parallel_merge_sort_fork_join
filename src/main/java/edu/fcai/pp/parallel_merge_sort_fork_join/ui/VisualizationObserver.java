package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe {@link SortObserver} that records real Split and Merge callbacks,
 * monotonic {@link System#nanoTime()} timestamps, actual worker thread names,
 * and safe defensive subarray snapshots.
 *
 * <p>Snapshot safety:
 * <ul>
 *   <li>On {@code onSplit(left, mid, right)}, no merge has yet modified {@code workingArray[left..right]},
 *       so a defensive slice copy is always safe and accurate.</li>
 *   <li>On {@code onMerge(left, mid, right)} in {@code SequentialMergeSort}, {@code workingArray[left..right]}
 *       has just been merged in place on the single thread, so a defensive copy is safe.</li>
 *   <li>On {@code onMerge(left, mid, right)} in {@code ParallelMergeSort}, when {@code length > threshold},
 *       both child tasks have completed and {@code MergeHelper.merge} has written directly to
 *       {@code workingArray[left..right]} with happens-before visibility, so a defensive copy is safe.</li>
 *   <li>On {@code onMerge(left, mid, right)} in {@code ParallelMergeSort} when {@code length <= threshold},
 *       {@code MergeSortTask.sequentialSort} sorts a private local {@code part} array and invokes the observer
 *       before {@code System.arraycopy} copies {@code part} back to {@code workingArray}. Reading
 *       {@code workingArray} at that callback would yield pre-merge values, so {@code null} is recorded
 *       instead of inventing or capturing stale contents.</li>
 * </ul>
 */
public class VisualizationObserver implements SortObserver {

    private final int[] workingArray;
    private final boolean parallelMode;
    private final int threshold;
    private final long runStartNanos;
    private final AtomicLong sequenceCounter = new AtomicLong(0);
    private final ConcurrentLinkedQueue<VisualizationEvent> rawEvents = new ConcurrentLinkedQueue<>();

    public VisualizationObserver(int[] workingArray, boolean parallelMode, int threshold) {
        this.workingArray = Objects.requireNonNull(workingArray, "Working array must not be null");
        this.parallelMode = parallelMode;
        this.threshold = threshold;
        this.runStartNanos = System.nanoTime();
    }

    @Override
    public void onSplit(int left, int mid, int right) {
        record(VisualizationEvent.EventType.SPLIT, left, mid, right);
    }

    @Override
    public void onMerge(int left, int mid, int right) {
        record(VisualizationEvent.EventType.MERGE, left, mid, right);
    }

    private void record(VisualizationEvent.EventType type, int left, int mid, int right) {
        long now = System.nanoTime();
        long elapsed = Math.max(0L, now - runStartNanos);
        long sequence = sequenceCounter.incrementAndGet();
        String threadName = Thread.currentThread().getName();

        int[] snapshot = null;
        if (isSnapshotSafe(type, left, right)) {
            snapshot = Arrays.copyOfRange(workingArray, left, right + 1);
        }

        rawEvents.add(new VisualizationEvent(
                0,
                sequence,
                type,
                left,
                mid,
                right,
                threadName,
                now,
                elapsed,
                snapshot
        ));
    }

    private boolean isSnapshotSafe(VisualizationEvent.EventType type, int left, int right) {
        if (left < 0 || right < left || right >= workingArray.length) {
            return false;
        }
        if (type == VisualizationEvent.EventType.SPLIT) {
            return true;
        }
        if (!parallelMode) {
            return true;
        }
        int rangeLength = right - left + 1;
        return rangeLength > threshold;
    }

    public long getRunStartNanos() {
        return runStartNanos;
    }

    /**
     * Returns all recorded events ordered chronologically by real {@code System.nanoTime()}
     * timestamp (tie-broken by atomic sequence number) with 0-based chronological indices.
     */
    public List<VisualizationEvent> buildChronologicalEvents() {
        List<VisualizationEvent> ordered = new ArrayList<>(rawEvents);
        ordered.sort(Comparator
                .comparingLong(VisualizationEvent::timestampNanos)
                .thenComparingLong(VisualizationEvent::sequenceNumber));

        List<VisualizationEvent> indexed = new ArrayList<>(ordered.size());
        for (int i = 0; i < ordered.size(); i++) {
            indexed.add(ordered.get(i).withEventIndex(i));
        }
        return List.copyOf(indexed);
    }
}
