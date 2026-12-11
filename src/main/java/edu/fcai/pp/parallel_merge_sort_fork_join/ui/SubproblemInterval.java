package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Matches recorded {@code SPLIT(left, mid, right)} and {@code MERGE(left, mid, right)}
 * events into subproblem lifetimes and identifies genuine overlapping sibling lifetimes.
 *
 * <p>Note: A {@code SubproblemInterval} spans from a range's SPLIT callback to its matching
 * MERGE callback. It represents the subproblem's wall-clock lifetime (including recursive
 * child processing and possible Join wait), not uninterrupted CPU execution time.
 */
public record SubproblemInterval(
        int left,
        int mid,
        int right,
        VisualizationEvent splitEvent,
        VisualizationEvent mergeEvent
) {

    public SubproblemInterval {
        Objects.requireNonNull(splitEvent, "Split event must not be null");
        Objects.requireNonNull(mergeEvent, "Merge event must not be null");
    }

    public long startNanos() {
        return splitEvent.elapsedNanos();
    }

    public long endNanos() {
        return mergeEvent.elapsedNanos();
    }

    public long durationNanos() {
        return Math.max(0L, endNanos() - startNanos());
    }

    public String splitThreadName() {
        return splitEvent.threadName();
    }

    public String mergeThreadName() {
        return mergeEvent.threadName();
    }

    public boolean sameWorkerThread() {
        return splitThreadName().equals(mergeThreadName());
    }

    public String rangeKey() {
        return VisualizationEvent.rangeKey(left, right);
    }

    public String rangeText() {
        return "[" + left + ".." + right + "]";
    }

    public int rangeLength() {
        return right - left + 1;
    }

    /**
     * Represents a genuine chronological overlap between two disjoint sibling subproblems
     * {@code [parentLeft..parentMid]} and {@code [parentMid+1..parentRight]}.
     */
    public record SiblingOverlap(
            int parentLeft,
            int parentMid,
            int parentRight,
            SubproblemInterval leftSibling,
            SubproblemInterval rightSibling,
            long overlapStartNanos,
            long overlapEndNanos
    ) {
        public long overlapDurationNanos() {
            return Math.max(0L, overlapEndNanos - overlapStartNanos);
        }

        public boolean containsTimestamp(long elapsedNanos) {
            return overlapStartNanos <= elapsedNanos && elapsedNanos <= overlapEndNanos;
        }

        public String summaryText() {
            return leftSibling.rangeText() + " (" + shortThread(leftSibling.splitThreadName()) + ") & "
                    + rightSibling.rangeText() + " (" + shortThread(rightSibling.splitThreadName()) + ")";
        }

        private static String shortThread(String full) {
            if (full == null) {
                return "?";
            }
            int workerIdx = full.indexOf("worker-");
            if (workerIdx >= 0) {
                return full.substring(workerIdx);
            }
            return full;
        }
    }

    /**
     * Aggregated timeline analysis derived strictly from recorded events.
     */
    public record TimelineAnalysis(
            Map<String, SubproblemInterval> intervalsByRange,
            List<SubproblemInterval> intervals,
            List<VisualizationEvent> unmatchedEvents,
            List<SiblingOverlap> siblingOverlaps,
            List<String> participatingThreads,
            long totalDurationNanos
    ) {
        public List<SiblingOverlap> activeOverlapsAt(VisualizationEvent currentEvent) {
            if (currentEvent == null || siblingOverlaps.isEmpty()) {
                return List.of();
            }
            int idx = currentEvent.eventIndex();
            long t = currentEvent.elapsedNanos();
            List<SiblingOverlap> active = new ArrayList<>();
            for (SiblingOverlap overlap : siblingOverlaps) {
                SubproblemInterval left = overlap.leftSibling();
                SubproblemInterval right = overlap.rightSibling();
                boolean leftOpen = left.splitEvent().eventIndex() <= idx && idx <= left.mergeEvent().eventIndex();
                boolean rightOpen = right.splitEvent().eventIndex() <= idx && idx <= right.mergeEvent().eventIndex();
                if (leftOpen && rightOpen && overlap.containsTimestamp(t)) {
                    active.add(overlap);
                }
            }
            return List.copyOf(active);
        }

        public boolean isIntervalOverlappingAt(SubproblemInterval interval, VisualizationEvent currentEvent) {
            if (interval == null || currentEvent == null) {
                return false;
            }
            for (SiblingOverlap overlap : activeOverlapsAt(currentEvent)) {
                if (overlap.leftSibling().rangeKey().equals(interval.rangeKey())
                        || overlap.rightSibling().rangeKey().equals(interval.rangeKey())) {
                    return true;
                }
            }
            return false;
        }
    }

    public static TimelineAnalysis analyze(List<VisualizationEvent> events) {
        if (events == null || events.isEmpty()) {
            return new TimelineAnalysis(
                    Map.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    0L
            );
        }

        Set<String> threads = new LinkedHashSet<>();
        Map<String, Deque<VisualizationEvent>> openSplits = new HashMap<>();
        List<SubproblemInterval> matchedIntervals = new ArrayList<>();
        Map<String, SubproblemInterval> byRange = new LinkedHashMap<>();
        List<VisualizationEvent> unmatched = new ArrayList<>();
        long maxElapsed = 0L;

        for (VisualizationEvent event : events) {
            threads.add(event.threadName());
            if (event.elapsedNanos() > maxElapsed) {
                maxElapsed = event.elapsedNanos();
            }

            String tripleKey = event.left() + ":" + event.mid() + ":" + event.right();
            if (event.type() == VisualizationEvent.EventType.SPLIT) {
                openSplits.computeIfAbsent(tripleKey, k -> new ArrayDeque<>()).addLast(event);
            } else {
                Deque<VisualizationEvent> queue = openSplits.get(tripleKey);
                if (queue != null && !queue.isEmpty()) {
                    VisualizationEvent split = queue.removeFirst();
                    SubproblemInterval interval = new SubproblemInterval(
                            event.left(),
                            event.mid(),
                            event.right(),
                            split,
                            event
                    );
                    matchedIntervals.add(interval);
                    byRange.put(interval.rangeKey(), interval);
                } else {
                    unmatched.add(event);
                }
            }
        }

        for (Deque<VisualizationEvent> remaining : openSplits.values()) {
            unmatched.addAll(remaining);
        }
        unmatched.sort(Comparator.comparingInt(VisualizationEvent::eventIndex));

        matchedIntervals.sort(Comparator
                .comparingLong(SubproblemInterval::startNanos)
                .thenComparingInt(i -> i.splitEvent().eventIndex()));

        List<SiblingOverlap> overlaps = new ArrayList<>();
        for (SubproblemInterval parent : matchedIntervals) {
            int pLeft = parent.left();
            int pMid = parent.mid();
            int pRight = parent.right();

            // Only disjoint direct children of parent with length >= 2 have Split/Merge intervals.
            if (pLeft < pMid && (pMid + 1) < pRight) {
                SubproblemInterval leftChild = byRange.get(VisualizationEvent.rangeKey(pLeft, pMid));
                SubproblemInterval rightChild = byRange.get(VisualizationEvent.rangeKey(pMid + 1, pRight));
                if (leftChild != null && rightChild != null) {
                    long overlapStart = Math.max(leftChild.startNanos(), rightChild.startNanos());
                    long overlapEnd = Math.min(leftChild.endNanos(), rightChild.endNanos());
                    if (overlapStart < overlapEnd) {
                        overlaps.add(new SiblingOverlap(
                                pLeft,
                                pMid,
                                pRight,
                                leftChild,
                                rightChild,
                                overlapStart,
                                overlapEnd
                        ));
                    }
                }
            }
        }

        overlaps.sort(Comparator.comparingLong(SiblingOverlap::overlapStartNanos));

        return new TimelineAnalysis(
                Collections.unmodifiableMap(byRange),
                List.copyOf(matchedIntervals),
                List.copyOf(unmatched),
                List.copyOf(overlaps),
                List.copyOf(threads),
                maxElapsed
        );
    }
}
