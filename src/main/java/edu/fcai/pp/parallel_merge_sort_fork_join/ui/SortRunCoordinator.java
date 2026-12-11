package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.Sorter;
import edu.fcai.pp.parallel_merge_sort_fork_join.parallel.ParallelMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.sequential.SequentialMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.ArrayGenerator;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.SortValidator;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Coordinates input validation, execution of the existing {@link SequentialMergeSort} and
 * {@link ParallelMergeSort} implementations with {@link VisualizationObserver}, and isolated
 * {@link SortObserver#NO_OP} performance comparisons.
 */
public class SortRunCoordinator {

    public static final int MAX_ARRAY_SIZE = 4096;
    public static final int MAX_THRESHOLD = 1_000_000;
    public static final String ALGORITHM_SEQUENTIAL = "Sequential Merge Sort";
    public static final String ALGORITHM_PARALLEL = "Parallel Merge Sort (Fork/Join)";

    public record ParsedInput(
            boolean valid,
            int[] values,
            String message,
            boolean singleElementBaseCase
    ) {
        public ParsedInput {
            values = values != null ? values.clone() : new int[0];
        }

        @Override
        public int[] values() {
            return values.clone();
        }
    }

    public record ParsedThreshold(
            boolean valid,
            int threshold,
            String message
    ) {
    }

    public record RecordedSortRun(
            String algorithmName,
            boolean parallelMode,
            int threshold,
            int threadCount,
            int[] initialArray,
            int[] sortedArray,
            List<VisualizationEvent> events,
            SubproblemInterval.TimelineAnalysis timelineAnalysis,
            boolean verified
    ) {
        public RecordedSortRun {
            initialArray = initialArray.clone();
            sortedArray = sortedArray.clone();
            events = List.copyOf(events);
        }

        @Override
        public int[] initialArray() {
            return initialArray.clone();
        }

        @Override
        public int[] sortedArray() {
            return sortedArray.clone();
        }

        public int splitCount() {
            int count = 0;
            for (VisualizationEvent event : events) {
                if (event.type() == VisualizationEvent.EventType.SPLIT) {
                    count++;
                }
            }
            return count;
        }

        public int mergeCount() {
            int count = 0;
            for (VisualizationEvent event : events) {
                if (event.type() == VisualizationEvent.EventType.MERGE) {
                    count++;
                }
            }
            return count;
        }
    }

    public record PerformanceSummary(
            double sequentialMs,
            double parallelMs,
            double jdkParallelSortMs,
            double speedup,
            int arraySize,
            int threshold,
            int warmupRuns,
            int measuredRuns
    ) {
    }

    /**
     * Parses comma- or whitespace-separated integers (optionally enclosed in {@code [...]}).
     * Accepts negative numbers and duplicates; flags single-element base case; rejects empty input,
     * invalid integers, and sizes exceeding {@link #MAX_ARRAY_SIZE} without truncation.
     */
    public ParsedInput parseAndValidateInput(String rawInput) {
        if (rawInput == null) {
            return new ParsedInput(false, new int[0],
                    "Input is empty. Enter comma- or space-separated integers (e.g., 8, 3, 5, 1, 9, 2, 6, 4).",
                    false);
        }

        String cleaned = rawInput.trim();
        if (cleaned.startsWith("[") && cleaned.endsWith("]")) {
            cleaned = cleaned.substring(1, cleaned.length() - 1).trim();
        }

        if (cleaned.isEmpty()) {
            return new ParsedInput(false, new int[0],
                    "Input is empty. Enter comma- or space-separated integers (e.g., 8, 3, 5, 1, 9, 2, 6, 4).",
                    false);
        }

        String[] tokens = cleaned.split("[,;\\s]+");
        int count = 0;
        for (String token : tokens) {
            if (!token.isEmpty()) {
                count++;
            }
        }

        if (count == 0) {
            return new ParsedInput(false, new int[0],
                    "Input is empty. Enter at least one integer value.",
                    false);
        }

        if (count > MAX_ARRAY_SIZE) {
            return new ParsedInput(false, new int[0],
                    "Input contains " + count + " elements, exceeding the maximum visualization limit of "
                            + MAX_ARRAY_SIZE + ". Input was not truncated.",
                    false);
        }

        int[] parsed = new int[count];
        int index = 0;
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            try {
                parsed[index] = Integer.parseInt(token);
                index++;
            } catch (NumberFormatException ex) {
                return new ParsedInput(false, new int[0],
                        "Invalid integer \"" + token + "\" at position " + (index + 1) + ".",
                        false);
            }
        }

        if (parsed.length == 1) {
            return new ParsedInput(true, parsed,
                    "Single-element array [" + parsed[0] + "]: already sorted (base case — 0 split/merge events).",
                    true);
        }

        return new ParsedInput(true, parsed, "", false);
    }

    public ParsedThreshold parseAndValidateThreshold(String rawThreshold) {
        if (rawThreshold == null || rawThreshold.trim().isEmpty()) {
            return new ParsedThreshold(false, 0, "Threshold must be a positive integer (>= 1).");
        }
        String trimmed = rawThreshold.trim();
        try {
            int value = Integer.parseInt(trimmed);
            if (value <= 0) {
                return new ParsedThreshold(false, 0, "Threshold must be greater than 0.");
            }
            if (value > MAX_THRESHOLD) {
                return new ParsedThreshold(false, 0, "Threshold must be <= " + MAX_THRESHOLD + ".");
            }
            return new ParsedThreshold(true, value, "");
        } catch (NumberFormatException ex) {
            return new ParsedThreshold(false, 0, "Invalid threshold \"" + trimmed + "\". Enter a positive integer.");
        }
    }

    /**
     * Runs the selected existing sorter on a defensive clone of {@code initialArray},
     * recording real Split/Merge events via {@link VisualizationObserver}.
     */
    public RecordedSortRun executeObservedRun(int[] initialArray, boolean parallelMode, int threshold) {
        int[] initialCopy = initialArray.clone();
        int[] workingCopy = initialArray.clone();
        int workerCount = Runtime.getRuntime().availableProcessors();

        VisualizationObserver observer = new VisualizationObserver(workingCopy, parallelMode, threshold);
        String algorithmName;

        if (parallelMode) {
            SortConfig config = new SortConfig(threshold, workerCount, observer);
            try (ParallelMergeSort parallelSorter = new ParallelMergeSort(config)) {
                algorithmName = parallelSorter.getSortName();
                parallelSorter.sort(workingCopy);
            }
        } else {
            Sorter sequentialSorter = new SequentialMergeSort(observer);
            algorithmName = sequentialSorter.getSortName();
            sequentialSorter.sort(workingCopy);
        }

        boolean verified = SortValidator.isSorted(workingCopy) && SortValidator.arrayEquals(workingCopy, initialCopy);
        if (!verified) {
            throw new IllegalStateException(algorithmName + " failed sorting verification.");
        }

        List<VisualizationEvent> events = observer.buildChronologicalEvents();
        SubproblemInterval.TimelineAnalysis analysis = SubproblemInterval.analyze(events);

        return new RecordedSortRun(
                algorithmName,
                parallelMode,
                threshold,
                parallelMode ? workerCount : 1,
                initialCopy,
                workingCopy,
                events,
                analysis,
                true
        );
    }

    /**
     * Measures pure sorting performance on identical clones of {@code initialArray} using
     * {@link SortObserver#NO_OP}, warm-up iterations, and median timing across repeated runs.
     * Excludes observer recording, UI rendering, and playback overhead.
     */
    public PerformanceSummary measurePerformance(int[] initialArray, int threshold) {
        int size = initialArray.length;
        int effectiveThreshold = Math.max(1, threshold);
        int warmupRuns = size <= 1024 ? 3 : 2;
        int measuredRuns = size <= 1024 ? 7 : 5;

        SequentialMergeSort seqSorter = new SequentialMergeSort(SortObserver.NO_OP);
        double seqMedianMs;
        double parMedianMs;
        double jdkMedianMs;

        try (ParallelMergeSort parSorter = new ParallelMergeSort(SortConfig.withThreshold(effectiveThreshold))) {
            // Warm-up passes (unmeasured)
            for (int w = 0; w < warmupRuns; w++) {
                seqSorter.sort(initialArray.clone());
                parSorter.sort(initialArray.clone());
                Arrays.parallelSort(initialArray.clone());
            }

            long[] seqNanos = new long[measuredRuns];
            long[] parNanos = new long[measuredRuns];
            long[] jdkNanos = new long[measuredRuns];

            for (int r = 0; r < measuredRuns; r++) {
                int[] seqCopy = initialArray.clone();
                long t0 = System.nanoTime();
                seqSorter.sort(seqCopy);
                seqNanos[r] = System.nanoTime() - t0;
                if (!SortValidator.isSorted(seqCopy)) {
                    throw new IllegalStateException("Sequential benchmark verification failed.");
                }

                int[] parCopy = initialArray.clone();
                long t1 = System.nanoTime();
                parSorter.sort(parCopy);
                parNanos[r] = System.nanoTime() - t1;
                if (!SortValidator.isSorted(parCopy)) {
                    throw new IllegalStateException("Parallel benchmark verification failed.");
                }

                int[] jdkCopy = initialArray.clone();
                long t2 = System.nanoTime();
                Arrays.parallelSort(jdkCopy);
                jdkNanos[r] = System.nanoTime() - t2;
                if (!SortValidator.isSorted(jdkCopy)) {
                    throw new IllegalStateException("Arrays.parallelSort benchmark verification failed.");
                }
            }

            seqMedianMs = median(seqNanos) / 1_000_000.0;
            parMedianMs = median(parNanos) / 1_000_000.0;
            jdkMedianMs = median(jdkNanos) / 1_000_000.0;
        }

        double speedup = (seqMedianMs > 0.0 && parMedianMs > 0.0) ? (seqMedianMs / parMedianMs) : 1.0;

        return new PerformanceSummary(
                seqMedianMs,
                parMedianMs,
                jdkMedianMs,
                speedup,
                size,
                effectiveThreshold,
                warmupRuns,
                measuredRuns
        );
    }

    private static double median(long[] samples) {
        long[] copy = samples.clone();
        Arrays.sort(copy);
        int mid = copy.length / 2;
        if (copy.length % 2 == 1) {
            return copy[mid];
        }
        return (copy[mid - 1] + copy[mid]) / 2.0;
    }

    /**
     * Generates convenient preset inputs using the existing {@link ArrayGenerator} where appropriate
     * (bounded to compact readable ranges for educational visualization).
     */
    public int[] generatePreset(String presetName) {
        if (presetName == null) {
            return new int[]{8, 3, 5, 1, 9, 2, 6, 4};
        }
        return switch (presetName) {
            case "Sample (8)" -> new int[]{8, 3, 5, 1, 9, 2, 6, 4};
            case "Random (32)" -> boundedRandom(32, -50, 100);
            case "Random (128)" -> boundedRandom(128, -99, 200);
            case "Random (256)" -> boundedRandom(256, -250, 500);
            case "Random (512)" -> boundedRandom(512, -500, 999);
            case "Random (1024)" -> boundedRandom(1024, -999, 1999);
            case "Already Sorted (32)" -> ArrayGenerator.sortedIntArray(32);
            case "Reverse Sorted (32)" -> ArrayGenerator.reverseIntArray(32);
            case "Duplicates & Negatives (32)" -> {
                int[] base = ArrayGenerator.duplicatesIntArray(32, 9);
                for (int i = 0; i < base.length; i++) {
                    base[i] -= 4;
                }
                yield base;
            }
            case "Single Element (1)" -> new int[]{42};
            default -> new int[]{8, 3, 5, 1, 9, 2, 6, 4};
        };
    }

    private static int[] boundedRandom(int size, int minInclusive, int maxExclusive) {
        Random rng = new Random();
        int[] values = new int[size];
        int bound = maxExclusive - minInclusive;
        for (int i = 0; i < size; i++) {
            values[i] = minInclusive + rng.nextInt(bound);
        }
        return values;
    }

    public static String formatFullArray(int[] values) {
        if (values == null || values.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(values.length * 5);
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(values[i]);
        }
        return sb.toString();
    }
}
