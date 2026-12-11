package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.util.Duration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * FXML Controller for {@code visualizer.fxml}.
 *
 * <p>Coordinates user controls, background execution of the existing Sequential and Parallel
 * Merge Sort implementations, chronological recorded-event playback, and independent
 * {@code SortObserver.NO_OP} performance comparisons without ever stealing scroll control
 * from the user.
 */
public class MergeSortVisualizerController {

    private enum PlaybackState {
        IDLE,
        RUNNING_SORT,
        READY,
        PLAYING,
        PAUSED,
        COMPLETED
    }

    @FXML private BorderPane rootPane;
    @FXML private Label headerModeLabel;

    // Input & Configuration
    @FXML private Label parsedSizeLabel;
    @FXML private TextArea arrayInputArea;
    @FXML private ComboBox<String> presetComboBox;
    @FXML private Button loadPresetButton;
    @FXML private Label validationLabel;
    @FXML private ComboBox<String> algorithmComboBox;
    @FXML private Label thresholdLabel;
    @FXML private TextField thresholdField;
    @FXML private Label thresholdHintLabel;

    // Playback controls
    @FXML private Button startButton;
    @FXML private Button pauseResumeButton;
    @FXML private Button stepButton;
    @FXML private Button resetButton;
    @FXML private Slider speedSlider;
    @FXML private Label speedValueLabel;
    @FXML private ProgressBar playbackProgressBar;
    @FXML private Label playbackStepLabel;

    // Performance comparison
    @FXML private Button benchmarkButton;
    @FXML private Label seqTimeLabel;
    @FXML private Label parTimeLabel;
    @FXML private Label jdkTimeLabel;
    @FXML private Label speedupLabel;
    @FXML private Label perfSizeLabel;
    @FXML private Label perfThresholdLabel;
    @FXML private Label perfNoteLabel;

    // Center visualization
    @FXML private ScrollPane workingArrayScrollPane;
    @FXML private Label treeScaleInfoLabel;
    @FXML private Button expandAllButton;
    @FXML private Button collapseDeepButton;
    @FXML private Button zoomOutButton;
    @FXML private Label zoomValueLabel;
    @FXML private Button zoomInButton;
    @FXML private Button fitViewButton;
    @FXML private Button locateEventButton;
    @FXML private ScrollPane treeScrollPane;
    @FXML private Label timelineSummaryLabel;
    @FXML private ScrollPane timelineScrollPane;

    // Final sorted output
    @FXML private Label verificationBadgeLabel;
    @FXML private TextArea finalSortedArea;

    private final SortRunCoordinator coordinator = new SortRunCoordinator();
    private final WorkingArrayView workingArrayView = new WorkingArrayView();
    private final MergeSortTreeView treeView = new MergeSortTreeView();
    private final VisualizationTimeline timelineView = new VisualizationTimeline();

    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Sequential-MergeSort-Worker");
        thread.setDaemon(true);
        return thread;
    });

    private Timeline playbackTimer;
    private PlaybackState playbackState = PlaybackState.IDLE;
    private SortRunCoordinator.RecordedSortRun recordedRun;
    private SortRunCoordinator.PerformanceSummary latestPerformance;
    private int currentEventIndex = -1;
    private long runGeneration = 0L;
    private boolean userAdjustedSpeed = false;
    private boolean updatingSliderProgrammatically = false;

    @FXML
    public void initialize() {
        workingArrayView.attachToScrollPane(workingArrayScrollPane);
        treeView.attachToScrollPane(treeScrollPane);
        timelineView.attachToScrollPane(timelineScrollPane);

        treeView.setOnZoomChanged(z -> zoomValueLabel.setText(Math.round(z * 100.0) + "%"));

        algorithmComboBox.setItems(FXCollections.observableArrayList(
                SortRunCoordinator.ALGORITHM_SEQUENTIAL,
                SortRunCoordinator.ALGORITHM_PARALLEL
        ));
        algorithmComboBox.setValue(SortRunCoordinator.ALGORITHM_PARALLEL);

        presetComboBox.setItems(FXCollections.observableArrayList(
                "Sample (8)",
                "Random (32)",
                "Random (128)",
                "Random (256)",
                "Random (512)",
                "Random (1024)",
                "Already Sorted (32)",
                "Reverse Sorted (32)",
                "Duplicates & Negatives (32)",
                "Single Element (1)"
        ));
        presetComboBox.setValue("Sample (8)");

        algorithmComboBox.valueProperty().addListener((obs, oldVal, newVal) -> {
            updateThresholdControlState();
            if (playbackState == PlaybackState.IDLE) {
                refreshPreviewFromInputs();
            }
        });

        arrayInputArea.textProperty().addListener((obs, oldVal, newVal) -> {
            if (playbackState == PlaybackState.IDLE) {
                refreshPreviewFromInputs();
            } else {
                updateParsedSizePreviewOnly();
            }
        });

        thresholdField.textProperty().addListener((obs, oldVal, newVal) -> {
            if (playbackState == PlaybackState.IDLE) {
                refreshPreviewFromInputs();
            }
        });

        speedSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (!updatingSliderProgrammatically) {
                userAdjustedSpeed = true;
            }
            updateSpeedReadoutAndTimer();
        });

        updateThresholdControlState();
        updateSpeedReadoutAndTimer();
        refreshPreviewFromInputs();
        updateControlAvailability();
    }

    // ---------- FXML Action Handlers ----------

    @FXML
    public void handleLoadPreset() {
        String selected = presetComboBox.getValue();
        int[] presetValues = coordinator.generatePreset(selected);
        stopPlaybackTimer();
        runGeneration++;
        recordedRun = null;
        currentEventIndex = -1;
        playbackState = PlaybackState.IDLE;

        arrayInputArea.setText(SortRunCoordinator.formatFullArray(presetValues));
        // Recommend a sensible default threshold for larger presets while keeping it editable.
        if (isParallelSelected()) {
            int suggested = suggestDefaultThreshold(presetValues.length);
            thresholdField.setText(Integer.toString(suggested));
        }

        clearRunOutputs();
        refreshPreviewFromInputs();
        updateControlAvailability();
    }

    @FXML
    public void handleStart() {
        ValidatedConfig validated = validateCurrentInputs();
        if (validated == null) {
            return;
        }
        launchObservedRun(validated, true);
    }

    @FXML
    public void handlePauseResume() {
        if (recordedRun == null || recordedRun.events().isEmpty()) {
            return;
        }
        if (playbackState == PlaybackState.PLAYING) {
            stopPlaybackTimer();
            playbackState = PlaybackState.PAUSED;
            updateControlAvailability();
        } else if (playbackState == PlaybackState.PAUSED || playbackState == PlaybackState.READY) {
            if (currentEventIndex >= recordedRun.events().size() - 1) {
                currentEventIndex = -1;
            }
            startPlaybackTimer();
            playbackState = PlaybackState.PLAYING;
            updateControlAvailability();
        }
    }

    @FXML
    public void handleStep() {
        if (playbackState == PlaybackState.RUNNING_SORT) {
            return;
        }

        // If no recorded run matches yet (or user reset), record a run and pause on Event 1.
        if (recordedRun == null || playbackState == PlaybackState.IDLE) {
            ValidatedConfig validated = validateCurrentInputs();
            if (validated == null) {
                return;
            }
            launchObservedRun(validated, false);
            return;
        }

        if (recordedRun.events().isEmpty()) {
            return;
        }

        if (playbackState == PlaybackState.PLAYING) {
            stopPlaybackTimer();
            playbackState = PlaybackState.PAUSED;
        }

        if (currentEventIndex < recordedRun.events().size() - 1) {
            advanceToEventIndex(currentEventIndex + 1);
            if (currentEventIndex >= recordedRun.events().size() - 1) {
                playbackState = PlaybackState.COMPLETED;
            } else {
                playbackState = PlaybackState.PAUSED;
            }
            updateControlAvailability();
        }
    }

    @FXML
    public void handleReset() {
        stopPlaybackTimer();
        runGeneration++;
        recordedRun = null;
        currentEventIndex = -1;
        playbackState = PlaybackState.IDLE;

        clearRunOutputs();
        refreshPreviewFromInputs();
        updateControlAvailability();
    }

    @FXML
    public void handleRunBenchmark() {
        SortRunCoordinator.ParsedInput parsed = coordinator.parseAndValidateInput(arrayInputArea.getText());
        if (!parsed.valid()) {
            showValidationError(parsed.message());
            return;
        }

        int threshold = resolveBenchmarkThreshold();
        if (threshold <= 0) {
            return;
        }

        int[] inputSnapshot = parsed.values();
        long generation = ++runGeneration;
        benchmarkButton.setDisable(true);
        perfNoteLabel.setText("Measuring Sequential, Parallel, and Arrays.parallelSort with SortObserver.NO_OP...");

        backgroundExecutor.submit(() -> {
            try {
                SortRunCoordinator.PerformanceSummary summary = coordinator.measurePerformance(inputSnapshot, threshold);
                Platform.runLater(() -> {
                    if (generation != runGeneration) {
                        return;
                    }
                    latestPerformance = summary;
                    applyPerformanceSummary(summary);
                    benchmarkButton.setDisable(false);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (generation != runGeneration) {
                        return;
                    }
                    perfNoteLabel.setText("Benchmark error: " + ex.getMessage());
                    benchmarkButton.setDisable(false);
                });
            }
        });
    }

    @FXML
    public void handleExpandAll() {
        treeView.expandAll();
        updateTreeScaleBadge();
    }

    @FXML
    public void handleCollapseDeep() {
        treeView.collapseDeep();
        updateTreeScaleBadge();
    }

    @FXML
    public void handleZoomIn() {
        treeView.zoomIn();
    }

    @FXML
    public void handleZoomOut() {
        treeView.zoomOut();
    }

    @FXML
    public void handleFitView() {
        treeView.fitView();
    }

    @FXML
    public void handleLocateCurrentEvent() {
        treeView.locateCurrentEvent();
    }

    // ---------- Core Execution & Playback ----------

    private record ValidatedConfig(int[] values, boolean parallelMode, int threshold, boolean singleElementBaseCase) {
    }

    private ValidatedConfig validateCurrentInputs() {
        SortRunCoordinator.ParsedInput parsed = coordinator.parseAndValidateInput(arrayInputArea.getText());
        updateParsedSizeLabel(parsed);
        if (!parsed.valid()) {
            showValidationError(parsed.message());
            return null;
        }

        boolean parallel = isParallelSelected();
        int threshold = 1;
        if (parallel) {
            SortRunCoordinator.ParsedThreshold parsedThreshold = coordinator.parseAndValidateThreshold(thresholdField.getText());
            if (!parsedThreshold.valid()) {
                showValidationError(parsedThreshold.message());
                return null;
            }
            threshold = parsedThreshold.threshold();
        } else {
            SortRunCoordinator.ParsedThreshold maybeThreshold = coordinator.parseAndValidateThreshold(thresholdField.getText());
            threshold = maybeThreshold.valid() ? maybeThreshold.threshold() : 2;
        }

        if (parsed.singleElementBaseCase()) {
            showValidationInfo(parsed.message());
        } else {
            hideValidationMessage();
        }

        return new ValidatedConfig(parsed.values(), parallel, threshold, parsed.singleElementBaseCase());
    }

    private void launchObservedRun(ValidatedConfig config, boolean autoPlayAfterRecord) {
        stopPlaybackTimer();
        long generation = ++runGeneration;
        playbackState = PlaybackState.RUNNING_SORT;
        playbackStepLabel.setText("Sorting...");
        updateControlAvailability();

        int[] inputCopy = config.values().clone();
        boolean parallel = config.parallelMode();
        int threshold = config.threshold();

        backgroundExecutor.submit(() -> {
            try {
                SortRunCoordinator.RecordedSortRun run = coordinator.executeObservedRun(inputCopy, parallel, threshold);
                SortRunCoordinator.PerformanceSummary perf = coordinator.measurePerformance(inputCopy, threshold);

                Platform.runLater(() -> {
                    if (generation != runGeneration) {
                        return;
                    }
                    onRunRecorded(run, perf, autoPlayAfterRecord);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (generation != runGeneration) {
                        return;
                    }
                    playbackState = PlaybackState.IDLE;
                    playbackStepLabel.setText("Event 0 / 0");
                    showValidationError("Sorting failed: " + ex.getMessage());
                    updateControlAvailability();
                });
            }
        });
    }

    private void onRunRecorded(
            SortRunCoordinator.RecordedSortRun run,
            SortRunCoordinator.PerformanceSummary perf,
            boolean autoPlay
    ) {
        this.recordedRun = run;
        this.latestPerformance = perf;
        this.currentEventIndex = -1;

        // Attach recorded run without altering user's scroll position, zoom, or manual collapse state.
        treeView.attachRecordedRun(run);
        workingArrayView.attachRun(run);
        timelineView.attachRun(run);
        applyPerformanceSummary(perf);

        updateTreeScaleBadge();
        updateTimelineSummaryBadge(run);

        // Complete, untruncated final sorted array in scrollable read-only text area.
        finalSortedArea.setText(SortRunCoordinator.formatFullArray(run.sortedArray()));
        verificationBadgeLabel.setText(run.verified() ? "Verified" : "Unverified");
        verificationBadgeLabel.getStyleClass().setAll(run.verified() ? "verified-badge" : "validation-error");

        if (run.events().isEmpty()) {
            // Single-element base case
            treeView.applyPlaybackStep(-1);
            workingArrayView.applyPlaybackStep(-1);
            timelineView.applyPlaybackStep(-1);
            playbackState = PlaybackState.COMPLETED;
            playbackProgressBar.setProgress(1.0);
            playbackStepLabel.setText("Event 0 / 0 (Base Case)");
            updateControlAvailability();
            return;
        }

        // Choose a sensible default speed for large event sequences if user has not moved the slider.
        if (!userAdjustedSpeed) {
            double recommendedSlider = recommendSliderForEvents(run.events().size());
            updatingSliderProgrammatically = true;
            speedSlider.setValue(recommendedSlider);
            updatingSliderProgrammatically = false;
            updateSpeedReadoutAndTimer();
        }

        // Advance immediately to Event 0 (never scrolling the viewport).
        advanceToEventIndex(0);

        if (autoPlay && run.events().size() > 1) {
            playbackState = PlaybackState.PLAYING;
            startPlaybackTimer();
        } else if (run.events().size() == 1) {
            playbackState = PlaybackState.COMPLETED;
        } else {
            playbackState = PlaybackState.PAUSED;
        }
        updateControlAvailability();
    }

    private void advanceToEventIndex(int nextIndex) {
        if (recordedRun == null || recordedRun.events().isEmpty()) {
            return;
        }
        int total = recordedRun.events().size();
        int clamped = Math.clamp(nextIndex, 0, total - 1);
        this.currentEventIndex = clamped;

        // Update all views without touching any ScrollPane viewport position.
        treeView.applyPlaybackStep(clamped);
        workingArrayView.applyPlaybackStep(clamped);
        timelineView.applyPlaybackStep(clamped);

        playbackProgressBar.setProgress((double) (clamped + 1) / total);
        playbackStepLabel.setText("Event " + (clamped + 1) + " / " + total);
    }

    private void startPlaybackTimer() {
        stopPlaybackTimer();
        double eventsPerSec = sliderToEventsPerSecond(speedSlider.getValue());
        double periodMs = Math.max(4.0, 1000.0 / eventsPerSec);

        playbackTimer = new Timeline(new KeyFrame(Duration.millis(periodMs), e -> onPlaybackTick()));
        playbackTimer.setCycleCount(Timeline.INDEFINITE);
        playbackTimer.play();
    }

    private void stopPlaybackTimer() {
        if (playbackTimer != null) {
            playbackTimer.stop();
            playbackTimer = null;
        }
    }

    private void onPlaybackTick() {
        if (recordedRun == null || recordedRun.events().isEmpty()) {
            stopPlaybackTimer();
            return;
        }
        int lastIndex = recordedRun.events().size() - 1;
        if (currentEventIndex >= lastIndex) {
            stopPlaybackTimer();
            playbackState = PlaybackState.COMPLETED;
            updateControlAvailability();
            return;
        }
        advanceToEventIndex(currentEventIndex + 1);
        if (currentEventIndex >= lastIndex) {
            stopPlaybackTimer();
            playbackState = PlaybackState.COMPLETED;
            updateControlAvailability();
        }
    }

    // ---------- Preview & UI Helpers ----------

    private void refreshPreviewFromInputs() {
        SortRunCoordinator.ParsedInput parsed = coordinator.parseAndValidateInput(arrayInputArea.getText());
        updateParsedSizeLabel(parsed);

        if (!parsed.valid()) {
            showValidationError(parsed.message());
            workingArrayView.setPreviewArray(new int[0]);
            treeView.setPreviewArray(new int[0], isParallelSelected(), 2);
            timelineView.attachRun(null);
            updateTreeScaleBadge();
            return;
        }

        boolean parallel = isParallelSelected();
        int threshold = 2;
        if (parallel) {
            SortRunCoordinator.ParsedThreshold pt = coordinator.parseAndValidateThreshold(thresholdField.getText());
            if (!pt.valid()) {
                showValidationError(pt.message());
            } else {
                threshold = pt.threshold();
                if (parsed.singleElementBaseCase()) {
                    showValidationInfo(parsed.message());
                } else {
                    hideValidationMessage();
                }
            }
        } else {
            if (parsed.singleElementBaseCase()) {
                showValidationInfo(parsed.message());
            } else {
                hideValidationMessage();
            }
        }

        int[] values = parsed.values();
        workingArrayView.setPreviewArray(values);
        treeView.setPreviewArray(values, parallel, threshold);
        timelineView.attachRun(null);
        updateTreeScaleBadge();
        timelineSummaryLabel.setText("Workers: 0 | Overlaps: 0");
    }

    private void updateParsedSizePreviewOnly() {
        SortRunCoordinator.ParsedInput parsed = coordinator.parseAndValidateInput(arrayInputArea.getText());
        updateParsedSizeLabel(parsed);
    }

    private void updateParsedSizeLabel(SortRunCoordinator.ParsedInput parsed) {
        if (parsed.valid()) {
            int n = parsed.values().length;
            parsedSizeLabel.setText("Size: " + n + (n == 1 ? " element" : " elements"));
        } else {
            parsedSizeLabel.setText("Size: invalid");
        }
    }

    private void updateThresholdControlState() {
        boolean parallel = isParallelSelected();
        thresholdField.setDisable(!parallel);
        if (parallel) {
            thresholdHintLabel.setText("Subarrays with length <= threshold use sequential fallback.");
        } else {
            thresholdHintLabel.setText("Not applicable in Sequential Merge Sort mode.");
        }
    }

    private void updateSpeedReadoutAndTimer() {
        double eps = sliderToEventsPerSecond(speedSlider.getValue());
        if (eps < 10.0) {
            speedValueLabel.setText(String.format("%.1f events/s", eps));
        } else {
            speedValueLabel.setText(String.format("%.0f events/s", eps));
        }
        if (playbackState == PlaybackState.PLAYING) {
            startPlaybackTimer();
        }
    }

    private void updateControlAvailability() {
        boolean sorting = (playbackState == PlaybackState.RUNNING_SORT);
        boolean hasEvents = recordedRun != null && !recordedRun.events().isEmpty();

        startButton.setDisable(sorting);
        loadPresetButton.setDisable(sorting);
        stepButton.setDisable(sorting || (playbackState == PlaybackState.COMPLETED && hasEvents));
        resetButton.setDisable(sorting);
        benchmarkButton.setDisable(sorting);

        if (playbackState == PlaybackState.PLAYING) {
            pauseResumeButton.setDisable(false);
            pauseResumeButton.setText("Pause");
        } else if (playbackState == PlaybackState.PAUSED || playbackState == PlaybackState.READY) {
            pauseResumeButton.setDisable(!hasEvents);
            pauseResumeButton.setText("Resume");
        } else {
            pauseResumeButton.setDisable(true);
            pauseResumeButton.setText("Pause");
        }
    }

    private void clearRunOutputs() {
        playbackProgressBar.setProgress(0.0);
        playbackStepLabel.setText("Event 0 / 0");
        finalSortedArea.clear();
        verificationBadgeLabel.setText("Not run");
        verificationBadgeLabel.getStyleClass().setAll("muted-badge");
    }

    private void applyPerformanceSummary(SortRunCoordinator.PerformanceSummary summary) {
        seqTimeLabel.setText(formatMs(summary.sequentialMs()));
        parTimeLabel.setText(formatMs(summary.parallelMs()));
        jdkTimeLabel.setText(formatMs(summary.jdkParallelSortMs()));
        speedupLabel.setText(String.format("%.2fx", summary.speedup()));
        perfSizeLabel.setText(Integer.toString(summary.arraySize()));
        perfThresholdLabel.setText(Integer.toString(summary.threshold()));

        String overheadMsg = summary.speedup() < 1.0
                ? String.format("Median of %d NO_OP runs (%d warm-ups). Parallel was slower here (%.2fx) because Fork/Join task creation and thread scheduling overhead outweighs parallelism on smaller inputs.",
                summary.measuredRuns(), summary.warmupRuns(), summary.speedup())
                : String.format("Median of %d NO_OP runs (%d warm-ups). Measured %.2fx speedup excluding observer recording and GUI playback.",
                summary.measuredRuns(), summary.warmupRuns(), summary.speedup());
        perfNoteLabel.setText(overheadMsg);
    }

    private void updateTreeScaleBadge() {
        int total = treeView.getTotalLogicalNodeCount();
        int visible = treeView.getVisibleNodeCount();
        if (visible < total) {
            treeScaleInfoLabel.setText("Showing " + visible + " / " + total + " nodes");
        } else {
            treeScaleInfoLabel.setText("Nodes: " + total);
        }
    }

    private void updateTimelineSummaryBadge(SortRunCoordinator.RecordedSortRun run) {
        int workers = run.timelineAnalysis().participatingThreads().size();
        int overlaps = run.timelineAnalysis().siblingOverlaps().size();
        timelineSummaryLabel.setText("Workers: " + workers + " | Sibling Overlaps: " + overlaps);
    }

    private int resolveBenchmarkThreshold() {
        SortRunCoordinator.ParsedThreshold pt = coordinator.parseAndValidateThreshold(thresholdField.getText());
        if (!pt.valid()) {
            showValidationError(pt.message());
            return -1;
        }
        hideValidationMessage();
        return pt.threshold();
    }

    private boolean isParallelSelected() {
        return SortRunCoordinator.ALGORITHM_PARALLEL.equals(algorithmComboBox.getValue());
    }

    private void showValidationError(String message) {
        validationLabel.setText(message);
        validationLabel.getStyleClass().setAll("validation-error");
        validationLabel.setManaged(true);
        validationLabel.setVisible(true);
    }

    private void showValidationInfo(String message) {
        validationLabel.setText(message);
        validationLabel.getStyleClass().setAll("validation-info");
        validationLabel.setManaged(true);
        validationLabel.setVisible(true);
    }

    private void hideValidationMessage() {
        validationLabel.setText("");
        validationLabel.setManaged(false);
        validationLabel.setVisible(false);
    }

    private static double sliderToEventsPerSecond(double sliderValue) {
        // Maps 0..100 logarithmically onto 0.5 .. 250.0 events/second.
        double normalized = Math.clamp(sliderValue / 100.0, 0.0, 1.0);
        return 0.5 * Math.pow(500.0, normalized);
    }

    private static double recommendSliderForEvents(int eventCount) {
        if (eventCount <= 30) {
            return 28.0; // ~2.8 events/s
        }
        if (eventCount <= 120) {
            return 52.0; // ~12.6 events/s
        }
        if (eventCount <= 600) {
            return 74.0; // ~50 events/s
        }
        return 88.0; // ~120 events/s
    }

    private static int suggestDefaultThreshold(int size) {
        if (size <= 16) {
            return 2;
        }
        if (size <= 64) {
            return 4;
        }
        if (size <= 256) {
            return 16;
        }
        return 32;
    }

    private static String formatMs(double ms) {
        if (ms < 0.01) {
            return String.format("%.4f ms", ms);
        }
        return String.format("%.3f ms", ms);
    }

    public void shutdown() {
        stopPlaybackTimer();
        runGeneration++;
        backgroundExecutor.shutdownNow();
    }

    // ---------- Package-private accessors for verification ----------

    MergeSortTreeView getTreeView() {
        return treeView;
    }

    WorkingArrayView getWorkingArrayView() {
        return workingArrayView;
    }

    VisualizationTimeline getTimelineView() {
        return timelineView;
    }

    ScrollPane getTreeScrollPane() {
        return treeScrollPane;
    }

    ScrollPane getWorkingArrayScrollPane() {
        return workingArrayScrollPane;
    }

    ScrollPane getTimelineScrollPane() {
        return timelineScrollPane;
    }

    TextArea getArrayInputArea() {
        return arrayInputArea;
    }

    TextField getThresholdField() {
        return thresholdField;
    }

    ComboBox<String> getAlgorithmComboBox() {
        return algorithmComboBox;
    }

    TextArea getFinalSortedArea() {
        return finalSortedArea;
    }

    Label getValidationLabel() {
        return validationLabel;
    }

    BorderPane getRootPane() {
        return rootPane;
    }

    SortRunCoordinator.RecordedSortRun getRecordedRun() {
        return recordedRun;
    }

    SortRunCoordinator.PerformanceSummary getLatestPerformance() {
        return latestPerformance;
    }

    int getCurrentEventIndex() {
        return currentEventIndex;
    }

    boolean isPlaying() {
        return playbackState == PlaybackState.PLAYING;
    }
}
