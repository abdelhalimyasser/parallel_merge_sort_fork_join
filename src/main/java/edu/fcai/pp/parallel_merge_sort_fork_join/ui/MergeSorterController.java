package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;
import edu.fcai.pp.parallel_merge_sort_fork_join.parallel.ParallelMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.sequential.SequentialMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.ArrayGenerator;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.SortValidator;

import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MergeSorterController {

    private static final int ITERATIONS = 3;
    private static final int WARMUP_SIZE = 50_000;
    private static final int MAX_ARRAY_SIZE = 5_000_000;
    private static final int MAX_THREAD_COUNT = 256;

    @FXML private TextField arraySizeField;
    @FXML private ComboBox<String> distributionChoice;
    @FXML private TextField threadCountField;
    @FXML private TextField thresholdField;

    @FXML private Button runButton;
    @FXML private ProgressBar progressBar;
    @FXML private Label statusLabel;
    @FXML private Label runtimeInfoLabel;

    @FXML private Label sequentialTimeValueLabel;
    @FXML private Label parallelTimeValueLabel;
    @FXML private Label speedupValueLabel;
    @FXML private Label efficiencyValueLabel;

    @FXML private Label sequentialBarValueLabel;
    @FXML private Label parallelBarValueLabel;
    @FXML private ProgressBar sequentialBar;
    @FXML private ProgressBar parallelBar;

    @FXML private Label resultStatusLabel;
    @FXML private TextArea inputPreviewArea;
    @FXML private TextArea sortedPreviewArea;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "merge-sort-gui-worker");
        thread.setDaemon(true);
        return thread;
    });

    @FXML
    private void initialize() {
        int processors = Runtime.getRuntime().availableProcessors();

        arraySizeField.setText("1000000");
        distributionChoice.setItems(FXCollections.observableArrayList(
                "Random", "Sorted", "Reverse sorted", "Duplicates"));
        distributionChoice.setValue("Random");
        threadCountField.setText(Integer.toString(processors));
        thresholdField.setText("8192");

        runtimeInfoLabel.setText(processors + " logical processors available");
        statusLabel.setText("Ready. Configure the input and run a comparison.");
        progressBar.setProgress(0);
    }

    @FXML
    private void handleRun() {
        final int arraySize;
        final int threadCount;
        final int threshold;
        final String distribution = distributionChoice.getValue();

        try {
            arraySize = parseInteger(arraySizeField, "Array size");
            threadCount = parseInteger(threadCountField, "Worker threads");
            threshold = parseInteger(thresholdField, "Fork/Join threshold");

            if (arraySize < 2 || arraySize > MAX_ARRAY_SIZE) {
                throw new IllegalArgumentException(
                        "Array size must be between 2 and " + String.format("%,d", MAX_ARRAY_SIZE) + ".");
            }
            if (threadCount < 1 || threadCount > MAX_THREAD_COUNT) {
                throw new IllegalArgumentException("Worker threads must be between 1 and " + MAX_THREAD_COUNT + ".");
            }
            if (threshold < 1 || threshold > MAX_ARRAY_SIZE) {
                throw new IllegalArgumentException("Threshold must be between 1 and " + MAX_ARRAY_SIZE + ".");
            }
            if (distribution == null) {
                throw new IllegalArgumentException("Choose an input distribution.");
            }
        } catch (IllegalArgumentException exception) {
            showStatus(exception.getMessage(), true);
            return;
        }

        setBusy(true);
        clearResult();
        progressBar.progressProperty().unbind();
        statusLabel.textProperty().unbind();

        Task<ComparisonResult> task = new Task<>() {
            @Override
            protected ComparisonResult call() {
                updateMessage("Generating " + String.format("%,d", arraySize) + " values...");
                updateProgress(0, ITERATIONS);

                int[] input = generateInput(arraySize, distribution);
                SequentialMergeSort sequential = new SequentialMergeSort();
                SortConfig config = new SortConfig(threadCount > 0 ? threshold : threshold,
                        threadCount, SortObserver.NO_OP);

                updateMessage("Warming up both implementations...");
                int warmupSize = Math.min(arraySize, WARMUP_SIZE);
                int[] warmup = ArrayGenerator.randomIntArray(warmupSize);
                int[] warmupSequential = warmup.clone();
                int[] warmupParallel = warmup.clone();

                sequential.sort(warmupSequential);

                double[] sequentialTimes = new double[ITERATIONS];
                double[] parallelTimes = new double[ITERATIONS];
                int[] finalSorted = null;

                try (ParallelMergeSort parallel = new ParallelMergeSort(config)) {
                    parallel.sort(warmupParallel);

                    for (int iteration = 0; iteration < ITERATIONS; iteration++) {
                        if (isCancelled()) {
                            return null;
                        }

                        updateMessage("Benchmarking · run " + (iteration + 1) + " of " + ITERATIONS);
                        int[] sequentialCopy = input.clone();
                        int[] parallelCopy = input.clone();

                        // Alternate execution order to reduce consistent order-related bias.
                        if ((iteration & 1) == 0) {
                            sequentialTimes[iteration] = measure(sequential, sequentialCopy);
                            parallelTimes[iteration] = measure(parallel, parallelCopy);
                        } else {
                            parallelTimes[iteration] = measure(parallel, parallelCopy);
                            sequentialTimes[iteration] = measure(sequential, sequentialCopy);
                        }

                        if (!SortValidator.isSorted(sequentialCopy)
                                || !SortValidator.isSorted(parallelCopy)
                                || !Arrays.equals(sequentialCopy, parallelCopy)) {
                            throw new IllegalStateException("The implementations returned different or unsorted results.");
                        }

                        finalSorted = parallelCopy;
                        updateProgress(iteration + 1, ITERATIONS);
                    }
                }

                updateMessage("Preparing results...");
                double sequentialMedian = median(sequentialTimes);
                double parallelMedian = median(parallelTimes);
                double speedup = parallelMedian > 0.0
                        ? sequentialMedian / parallelMedian
                        : 1.0;

                return new ComparisonResult(
                        input,
                        finalSorted,
                        sequentialMedian,
                        parallelMedian,
                        speedup,
                        threadCount,
                        distribution
                );
            }
        };

        progressBar.progressProperty().bind(task.progressProperty());
        statusLabel.textProperty().bind(task.messageProperty());

        task.setOnSucceeded(event -> {
            unbindTask(task);
            setBusy(false);

            ComparisonResult result = task.getValue();
            if (result == null) {
                showStatus("Run cancelled.", false);
                return;
            }

            displayResult(result);
            showStatus("Completed · both outputs verified as sorted and identical.", false);
        });

        task.setOnFailed(event -> {
            unbindTask(task);
            setBusy(false);
            Throwable error = task.getException();
            String message = error == null || error.getMessage() == null
                    ? "The comparison failed."
                    : "Comparison failed: " + error.getMessage();
            showStatus(message, true);
            resultStatusLabel.setText("RUN FAILED");
        });

        task.setOnCancelled(event -> {
            unbindTask(task);
            setBusy(false);
            showStatus("Run cancelled.", false);
        });

        executor.execute(task);
    }

    private static int parseInteger(TextField field, String fieldName) {
        try {
            return Integer.parseInt(field.getText().trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(fieldName + " must be a valid whole number.");
        }
    }

    private static int[] generateInput(int size, String distribution) {
        return switch (distribution) {
            case "Sorted" -> ArrayGenerator.sortedIntArray(size);
            case "Reverse sorted" -> ArrayGenerator.reverseIntArray(size);
            case "Duplicates" -> ArrayGenerator.duplicatesIntArray(size, Math.min(size, 16));
            default -> ArrayGenerator.randomIntArray(size);
        };
    }

    private static double measure(SequentialMergeSort sorter, int[] values) {
        long start = System.nanoTime();
        sorter.sort(values);
        return (System.nanoTime() - start) / 1_000_000.0;
    }

    private static double measure(ParallelMergeSort sorter, int[] values) {
        long start = System.nanoTime();
        sorter.sort(values);
        return (System.nanoTime() - start) / 1_000_000.0;
    }

    private static double median(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }

    private void displayResult(ComparisonResult result) {
        sequentialTimeValueLabel.setText(formatTime(result.sequentialMs()));
        parallelTimeValueLabel.setText(formatTime(result.parallelMs()));
        speedupValueLabel.setText(String.format(Locale.US, "%.2f×", result.speedup()));

        double efficiency = result.speedup() / result.threadCount() * 100.0;
        efficiencyValueLabel.setText(String.format(Locale.US, "%.1f%%", efficiency));

        double maxTime = Math.max(result.sequentialMs(), result.parallelMs());
        sequentialBar.setProgress(maxTime > 0.0 ? result.sequentialMs() / maxTime : 0.0);
        parallelBar.setProgress(maxTime > 0.0 ? result.parallelMs() / maxTime : 0.0);
        sequentialBarValueLabel.setText(formatTime(result.sequentialMs()));
        parallelBarValueLabel.setText(formatTime(result.parallelMs()));

        inputPreviewArea.setText(formatPreview(result.input()));
        sortedPreviewArea.setText(formatPreview(result.sorted()));
        resultStatusLabel.setText("SORT VERIFIED");
    }

    private static String formatTime(double milliseconds) {
        return String.format(Locale.US, "%.3f ms", milliseconds);
    }

    private static String formatPreview(int[] values) {
        int visibleValues = Math.min(values.length, 18);
        StringBuilder preview = new StringBuilder("[");
        for (int index = 0; index < visibleValues; index++) {
            if (index > 0) {
                preview.append(", ");
            }
            preview.append(values[index]);
        }
        if (values.length > visibleValues) {
            preview.append(", …  (").append(values.length - visibleValues).append(" more)");
        }
        return preview.append(']').toString();
    }

    private void clearResult() {
        sequentialTimeValueLabel.setText("—");
        parallelTimeValueLabel.setText("—");
        speedupValueLabel.setText("—");
        efficiencyValueLabel.setText("—");
        sequentialBarValueLabel.setText("—");
        parallelBarValueLabel.setText("—");
        sequentialBar.setProgress(0);
        parallelBar.setProgress(0);
        inputPreviewArea.clear();
        sortedPreviewArea.clear();
        resultStatusLabel.setText("WAITING FOR RUN");
    }

    private void setBusy(boolean busy) {
        arraySizeField.setDisable(busy);
        distributionChoice.setDisable(busy);
        threadCountField.setDisable(busy);
        thresholdField.setDisable(busy);
        runButton.setDisable(busy);
        runButton.setText(busy ? "Running comparison..." : "Run comparison");
    }

    private void unbindTask(Task<?> task) {
        progressBar.progressProperty().unbind();
        statusLabel.textProperty().unbind();
        progressBar.setProgress(task.isDone() ? 1.0 : 0.0);
    }

    private void showStatus(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.getStyleClass().removeAll("status-error", "status-success");
        statusLabel.getStyleClass().add(error ? "status-error" : "status-success");
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    private record ComparisonResult(
            int[] input,
            int[] sorted,
            double sequentialMs,
            double parallelMs,
            double speedup,
            int threadCount,
            String distribution
    ) {}
}
