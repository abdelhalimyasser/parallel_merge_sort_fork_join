package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import edu.fcai.pp.parallel_merge_sort_fork_join.benchmark.BenchmarkResult;
import edu.fcai.pp.parallel_merge_sort_fork_join.benchmark.CsvExporter;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortObserver;
import edu.fcai.pp.parallel_merge_sort_fork_join.parallel.ParallelMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.sequential.SequentialMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.ArrayGenerator;
import edu.fcai.pp.parallel_merge_sort_fork_join.utill.SortValidator;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/**
 * Controller for the Benchmark & Compare tab.
 */
public class BenchmarkController {

    @FXML private ComboBox<String> sizeBox;
    @FXML private ComboBox<String> distBox;
    @FXML private TextField thresholdField;
    @FXML private TextField threadsField;
    @FXML private Button runBtn;
    @FXML private ProgressIndicator spinner;
    @FXML private TableView<SortResultRow> table;
    @FXML private TableColumn<SortResultRow, String> algoCol;
    @FXML private TableColumn<SortResultRow, Integer> sizeCol;
    @FXML private TableColumn<SortResultRow, String> distCol;
    @FXML private TableColumn<SortResultRow, Integer> thresholdCol;
    @FXML private TableColumn<SortResultRow, Integer> threadsCol;
    @FXML private TableColumn<SortResultRow, String> timeCol;
    @FXML private TableColumn<SortResultRow, String> speedupCol;
    @FXML private TableColumn<SortResultRow, String> validCol;
    @FXML private BarChart<String, Number> chart;
    @FXML private Label previewLabel;

    @FXML
    private void initialize() {
        sizeBox.getItems().addAll("10000", "100000", "500000", "1000000");
        sizeBox.setValue("100000");
        sizeBox.getEditor().setText("100000");

        distBox.getItems().addAll("Random", "Sorted", "Reverse", "NearlySorted");
        distBox.setValue("Random");

        threadsField.setText(String.valueOf(Runtime.getRuntime().availableProcessors()));

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        bindColumn(algoCol, SortResultRow::algorithm);
        bindColumn(sizeCol, SortResultRow::size);
        bindColumn(distCol, SortResultRow::distribution);
        bindColumn(thresholdCol, SortResultRow::threshold);
        bindColumn(threadsCol, SortResultRow::threads);
        bindColumn(timeCol, r -> String.format("%.2f", r.timeMs()));
        bindColumn(speedupCol, r -> String.format("%.2fx", r.speedup()));
        bindColumn(validCol, r -> r.valid() ? "Yes" : "No");
    }

    @FXML
    private void onRunCompare() {
        int size, threshold, threads;
        try {
            String sizeText = sizeBox.getEditor().getText();
            if (sizeText == null || sizeText.isBlank()) {
                sizeText = sizeBox.getValue();
            }
            if (sizeText == null) {
                throw new NumberFormatException();
            }
            size = Integer.parseInt(sizeText.trim());
            threshold = Integer.parseInt(thresholdField.getText().trim());
            threads = Integer.parseInt(threadsField.getText().trim());
            if (size <= 0 || threshold <= 0 || threads <= 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            previewLabel.setText("Size, threshold, and threads must be positive integers.");
            return;
        }

        String dist = distBox.getValue();
        runBtn.setDisable(true);
        spinner.setVisible(true);
        previewLabel.setText("Running benchmark on " + size + " (" + dist + ") elements...");

        Task<RunOutput> task = new Task<>() {
            @Override
            protected RunOutput call() {
                int[] base = generateArray(size, dist);
                String before = preview(base);

                int[] seq = base.clone();
                double seqMs = measure(() -> new SequentialMergeSort().sort(seq));

                int[] par = base.clone();
                SortConfig cfg = new SortConfig(threshold, threads, SortObserver.NO_OP);
                double parMs = measure(() -> {
                    try (ParallelMergeSort sorter = new ParallelMergeSort(cfg)) {
                        sorter.sort(par);
                    }
                });

                int[] jdk = base.clone();
                double jdkMs = measure(() -> Arrays.parallelSort(jdk));

                int jdkThreads = Runtime.getRuntime().availableProcessors();
                List<SortResultRow> rows = List.of(
                        new SortResultRow("Sequential Merge Sort", size, dist, 0, 1, seqMs, 1.0, SortValidator.isSorted(seq)),
                        new SortResultRow("Parallel Merge Sort", size, dist, threshold, threads, parMs, speedup(seqMs, parMs), SortValidator.isSorted(par)),
                        new SortResultRow("Arrays.parallelSort", size, dist, 0, jdkThreads, jdkMs, speedup(seqMs, jdkMs), SortValidator.isSorted(jdk))
                );
                return new RunOutput(rows, "Before: " + before + "  |  After: " + preview(par));
            }
        };

        task.setOnSucceeded(e -> {
            RunOutput out = task.getValue();
            table.getItems().addAll(out.rows());
            updateChart(out.rows());
            previewLabel.setText(out.preview());
            runBtn.setDisable(false);
            spinner.setVisible(false);
        });
        task.setOnFailed(e -> {
            previewLabel.setText("Benchmark failed: " + task.getException().getMessage());
            runBtn.setDisable(false);
            spinner.setVisible(false);
        });
        Thread worker = new Thread(task, "benchmark-runner");
        worker.setDaemon(true);
        worker.start();
    }

    @FXML
    private void onExportCsv() {
        if (table.getItems().isEmpty()) {
            previewLabel.setText("No benchmark rows to export yet.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Benchmark Results");
        chooser.setInitialFileName("benchmark_results.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files", "*.csv"));
        File file = chooser.showSaveDialog(table.getScene().getWindow());
        if (file == null) {
            return;
        }
        List<BenchmarkResult> results = table.getItems().stream()
                .map(r -> new BenchmarkResult(r.algorithm(), r.distribution(), r.size(), r.threshold(), r.timeMs(), r.speedup()))
                .toList();
        try {
            CsvExporter.export(results, file.toPath());
            previewLabel.setText("Exported " + results.size() + " rows to " + file.getName());
        } catch (IOException ex) {
            previewLabel.setText("CSV export failed: " + ex.getMessage());
        }
    }

    @FXML
    private void onClear() {
        table.getItems().clear();
        chart.getData().clear();
        previewLabel.setText("Cleared.");
    }

    private static <T> void bindColumn(TableColumn<SortResultRow, T> column, Function<SortResultRow, T> fn) {
        column.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(fn.apply(d.getValue())));
    }

    private void updateChart(List<SortResultRow> rows) {
        chart.getData().clear();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (SortResultRow r : rows) {
            series.getData().add(new XYChart.Data<>(r.algorithm().replace(" Merge Sort", ""), r.timeMs()));
        }
        chart.getData().add(series);
    }

    private static double measure(Runnable action) {
        long start = System.nanoTime();
        action.run();
        return (System.nanoTime() - start) / 1_000_000.0;
    }

    private static int[] generateArray(int size, String dist) {
        return switch (dist) {
            case "Sorted" -> ArrayGenerator.sortedIntArray(size);
            case "Reverse" -> ArrayGenerator.reverseIntArray(size);
            case "NearlySorted" -> {
                int[] arr = ArrayGenerator.sortedIntArray(size);
                int swaps = Math.max(1, size / 50);
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                for (int i = 0; i < swaps; i++) {
                    int a = rng.nextInt(size), b = rng.nextInt(size);
                    int tmp = arr[a];
                    arr[a] = arr[b];
                    arr[b] = tmp;
                }
                yield arr;
            }
            default -> ArrayGenerator.randomIntArray(size);
        };
    }

    private static double speedup(double baseMs, double timeMs) {
        return (baseMs > 0 && timeMs > 0) ? baseMs / timeMs : 1.0;
    }

    private static String preview(int[] arr) {
        int limit = Math.min(15, arr.length);
        return Arrays.toString(Arrays.copyOf(arr, limit)) + (arr.length > limit ? " ..." : "");
    }

    private record RunOutput(List<SortResultRow> rows, String preview) {
    }
}
