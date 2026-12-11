package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import edu.fcai.pp.parallel_merge_sort_fork_join.contracts.SortConfig;
import edu.fcai.pp.parallel_merge_sort_fork_join.parallel.ParallelMergeSort;
import edu.fcai.pp.parallel_merge_sort_fork_join.sequential.SequentialMergeSort;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Controller for the Split & Merge Visualizer tab.
 */
public class VisualizerController {

    private static final int MAX_ELEMENTS = 24;

    @FXML private TextField inputField;
    @FXML private ComboBox<String> algoBox;
    @FXML private TextField thresholdField;
    @FXML private Button playBtn;
    @FXML private Label statusLabel;
    @FXML private HBox tilesBox;
    @FXML private ListView<String> logListView;

    private Timeline timeline;
    private List<SortStep> steps = List.of();
    private int currentStep = -1;
    private boolean syncingList = false;

    @FXML
    private void initialize() {
        algoBox.getItems().addAll("Parallel Merge Sort", "Sequential Merge Sort");
        algoBox.setValue("Parallel Merge Sort");

        logListView.getSelectionModel().selectedIndexProperty().addListener((obs, oldIdx, idx) -> {
            if (!syncingList && idx != null && idx.intValue() >= 0) {
                stopPlayback();
                showStep(idx.intValue());
            }
        });

        timeline = new Timeline(new KeyFrame(Duration.millis(600), e -> {
            if (currentStep + 1 < steps.size()) {
                showStep(currentStep + 1);
            } else {
                stopPlayback();
            }
        }));
        timeline.setCycleCount(Animation.INDEFINITE);

        onReset();
    }

    @FXML
    private void onRandom() {
        String text = IntStream.range(0, 12)
                .mapToObj(i -> String.valueOf(ThreadLocalRandom.current().nextInt(1, 100)))
                .collect(Collectors.joining(", "));
        inputField.setText(text);
        onReset();
    }

    @FXML
    private void onRun() {
        stopPlayback();
        int[] data = parseInput();
        int threshold = parsePositiveInt(thresholdField.getText());
        if (data == null || threshold <= 0) {
            return;
        }

        int[] working = data.clone();
        SimpleStepRecorder recorder = new SimpleStepRecorder(working);
        if ("Parallel Merge Sort".equals(algoBox.getValue())) {
            SortConfig cfg = new SortConfig(threshold, Runtime.getRuntime().availableProcessors(), recorder);
            try (ParallelMergeSort sorter = new ParallelMergeSort(cfg)) {
                sorter.sort(working);
            }
        } else {
            new SequentialMergeSort(recorder).sort(working);
        }

        steps = recorder.getSteps();
        logListView.getItems().clear();
        for (int i = 0; i < steps.size(); i++) {
            logListView.getItems().add(steps.get(i).describe(i + 1, steps.size()));
        }
        if (steps.isEmpty()) {
            renderTiles(working, null);
            statusLabel.setText("Array has 1 element — already sorted (0 steps).");
        } else {
            showStep(0);
        }
    }

    @FXML
    private void onPrev() {
        stopPlayback();
        showStep(currentStep - 1);
    }

    @FXML
    private void onNext() {
        stopPlayback();
        showStep(currentStep + 1);
    }

    @FXML
    private void onTogglePlay() {
        if (steps.isEmpty()) {
            return;
        }
        if (timeline.getStatus() == Animation.Status.RUNNING) {
            stopPlayback();
        } else {
            if (currentStep >= steps.size() - 1) {
                showStep(0);
            }
            playBtn.setText("Pause");
            timeline.play();
        }
    }

    @FXML
    private void onReset() {
        stopPlayback();
        steps = List.of();
        currentStep = -1;
        logListView.getItems().clear();
        int[] data = parseInput();
        if (data != null) {
            renderTiles(data, null);
            statusLabel.setText("Ready — click Run to record Split & Merge steps.");
        }
    }

    private void showStep(int index) {
        if (steps.isEmpty() || index < 0 || index >= steps.size()) {
            return;
        }
        currentStep = index;
        SortStep step = steps.get(index);
        statusLabel.setText(step.describe(index + 1, steps.size()));
        renderTiles(step.snapshot(), step);
        syncingList = true;
        logListView.getSelectionModel().select(index);
        logListView.scrollTo(index);
        syncingList = false;
    }

    private void renderTiles(int[] arr, SortStep step) {
        tilesBox.getChildren().clear();
        for (int i = 0; i < arr.length; i++) {
            Label tile = new Label(String.valueOf(arr[i]));
            tile.getStyleClass().add("tile");
            if (step != null && i >= step.left() && i <= step.right()) {
                if ("SPLIT".equals(step.type())) {
                    tile.getStyleClass().add(i <= step.mid() ? "tile-split-left" : "tile-split-right");
                } else {
                    tile.getStyleClass().add("tile-merge");
                }
            }
            tilesBox.getChildren().add(tile);
            if (step != null && "SPLIT".equals(step.type()) && i == step.mid() && i < step.right()) {
                Label divider = new Label("|");
                divider.getStyleClass().add("split-divider");
                tilesBox.getChildren().add(divider);
            }
        }
    }

    private void stopPlayback() {
        timeline.stop();
        playBtn.setText("Play");
    }

    private int[] parseInput() {
        String raw = inputField.getText().trim();
        if (raw.isEmpty()) {
            statusLabel.setText("Enter between 1 and " + MAX_ELEMENTS + " comma-separated integers.");
            return null;
        }
        String[] parts = raw.split(",");
        if (parts.length > MAX_ELEMENTS) {
            statusLabel.setText("Please enter at most " + MAX_ELEMENTS + " elements for visualization.");
            return null;
        }
        int[] result = new int[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                result[i] = Integer.parseInt(parts[i].trim());
            }
            return result;
        } catch (NumberFormatException ex) {
            statusLabel.setText("Invalid integer input — use comma-separated whole numbers.");
            return null;
        }
    }

    private int parsePositiveInt(String text) {
        try {
            int val = Integer.parseInt(text.trim());
            if (val > 0) {
                return val;
            }
        } catch (NumberFormatException ignored) {
        }
        statusLabel.setText("Threshold must be a positive integer.");
        return -1;
    }
}
