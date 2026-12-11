package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.Arrays;
import java.util.List;

/**
 * Horizontally scrollable Working Array strip rendered with a viewport-windowed Canvas.
 * Handles large arrays (up to 4,096 elements) without GPU texture overflow or layout churn,
 * and never alters the user's horizontal scroll position during playback.
 */
public class WorkingArrayView extends Region {

    private static final double CELL_WIDTH = 52.0;
    private static final double CELL_HEIGHT = 34.0;
    private static final double CELL_GAP = 4.0;
    private static final double PADDING_X = 12.0;
    private static final double INDEX_TOP_Y = 12.0;
    private static final double CELL_TOP_Y = 22.0;
    private static final double VIEW_HEIGHT = 64.0;
    private static final double MAX_CANVAS_DIM = 4096.0;

    private static final Color BG_COLOR = Color.web("#111827");
    private static final Color CELL_BG = Color.web("#1F2937");
    private static final Color CELL_BORDER = Color.web("#374151");
    private static final Color LEFT_FILL = Color.web("#1E3A5F");
    private static final Color LEFT_BORDER = Color.web("#60A5FA");
    private static final Color RIGHT_FILL = Color.web("#144237");
    private static final Color RIGHT_BORDER = Color.web("#34D399");
    private static final Color MERGE_FILL = Color.web("#4A3514");
    private static final Color MERGE_BORDER = Color.web("#FBBF24");
    private static final Color FALLBACK_BORDER = Color.web("#A78BFA");
    private static final Color TEXT_MAIN = Color.web("#F3F4F6");
    private static final Color TEXT_MUTED = Color.web("#9CA3AF");

    private static final Font INDEX_FONT = Font.font("Monospaced", FontWeight.NORMAL, 10);
    private static final Font VALUE_FONT = Font.font("Monospaced", FontWeight.BOLD, 12);
    private static final Font VALUE_FONT_SMALL = Font.font("Monospaced", FontWeight.BOLD, 10);

    private final Canvas canvas = new Canvas(600, VIEW_HEIGHT);
    private ScrollPane scrollPane;

    private int[] displayValues = new int[0];
    private boolean[] fallbackPendingMask = new boolean[0];
    private VisualizationEvent currentEvent;
    private SortRunCoordinator.RecordedSortRun attachedRun;
    private int lastAppliedIndex = -2;

    public WorkingArrayView() {
        setFocusTraversable(false);
        setPickOnBounds(true);

        canvas.setManaged(false);
        canvas.setMouseTransparent(true);
        canvas.setFocusTraversable(false);
        getChildren().add(canvas);

        setMinHeight(VIEW_HEIGHT);
        setPrefHeight(VIEW_HEIGHT);
        setMaxHeight(VIEW_HEIGHT);
    }

    public void attachToScrollPane(ScrollPane pane) {
        this.scrollPane = pane;
        pane.setFocusTraversable(false);
        pane.setContent(this);

        pane.hvalueProperty().addListener((obs, oldVal, newVal) -> redraw());
        pane.viewportBoundsProperty().addListener((obs, oldVal, newVal) -> redraw());
        widthProperty().addListener((obs, oldVal, newVal) -> redraw());

        // Allow smooth mouse-wheel scrolling along the horizontal array strip.
        pane.addEventFilter(ScrollEvent.SCROLL, event -> {
            if (event.getDeltaX() == 0 && event.getDeltaY() != 0) {
                Bounds vp = pane.getViewportBounds();
                if (vp != null && getPrefWidth() > vp.getWidth()) {
                    double scrollable = getPrefWidth() - vp.getWidth();
                    double deltaH = (-event.getDeltaY() * 2.2) / scrollable;
                    double range = pane.getHmax() - pane.getHmin();
                    double next = Math.clamp(pane.getHvalue() + deltaH * range, pane.getHmin(), pane.getHmax());
                    pane.setHvalue(next);
                    event.consume();
                }
            }
        });
    }

    public void setPreviewArray(int[] array) {
        this.attachedRun = null;
        this.currentEvent = null;
        this.lastAppliedIndex = -1;
        this.displayValues = array != null ? array.clone() : new int[0];
        this.fallbackPendingMask = new boolean[displayValues.length];
        updateContentWidth();
        redraw();
    }

    public void attachRun(SortRunCoordinator.RecordedSortRun run) {
        this.attachedRun = run;
        this.currentEvent = null;
        this.lastAppliedIndex = -2;
        if (run == null) {
            this.displayValues = new int[0];
            this.fallbackPendingMask = new boolean[0];
        } else {
            this.displayValues = run.initialArray();
            this.fallbackPendingMask = new boolean[displayValues.length];
        }
        updateContentWidth();
        redraw();
    }

    /**
     * Updates cell values strictly from verified recorded snapshots without moving the viewport.
     */
    public void applyPlaybackStep(int eventIndex) {
        if (attachedRun == null) {
            redraw();
            return;
        }

        List<VisualizationEvent> events = attachedRun.events();
        if (events.isEmpty() || eventIndex < 0) {
            this.displayValues = attachedRun.initialArray();
            Arrays.fill(this.fallbackPendingMask, false);
            this.currentEvent = null;
            this.lastAppliedIndex = -1;
            redraw();
            return;
        }

        int clampedIndex = Math.min(eventIndex, events.size() - 1);

        if (lastAppliedIndex < 0 || clampedIndex < lastAppliedIndex) {
            this.displayValues = attachedRun.initialArray();
            Arrays.fill(this.fallbackPendingMask, false);
            for (int i = 0; i <= clampedIndex; i++) {
                applySingleEventToState(events.get(i));
            }
        } else {
            for (int i = lastAppliedIndex + 1; i <= clampedIndex; i++) {
                applySingleEventToState(events.get(i));
            }
        }

        // At the final completed event, show the verified final sorted array cleanly.
        if (clampedIndex == events.size() - 1 && attachedRun.verified()) {
            this.displayValues = attachedRun.sortedArray();
            Arrays.fill(this.fallbackPendingMask, false);
        }

        this.currentEvent = events.get(clampedIndex);
        this.lastAppliedIndex = clampedIndex;
        redraw();
    }

    private void applySingleEventToState(VisualizationEvent event) {
        if (event.type() != VisualizationEvent.EventType.MERGE) {
            return;
        }
        int left = event.left();
        int right = event.right();
        if (left < 0 || right >= displayValues.length || left > right) {
            return;
        }
        if (event.hasSnapshot()) {
            int[] snap = event.snapshot();
            int len = Math.min(snap.length, right - left + 1);
            System.arraycopy(snap, 0, displayValues, left, len);
            Arrays.fill(fallbackPendingMask, left, left + len, false);
        } else {
            // Sequential fallback sorted in a private local buffer; do not invent values.
            Arrays.fill(fallbackPendingMask, left, right + 1, true);
        }
    }

    private void updateContentWidth() {
        double width = Math.max(200.0, PADDING_X * 2 + displayValues.length * (CELL_WIDTH + CELL_GAP));
        setMinWidth(width);
        setPrefWidth(width);
        setMaxWidth(width);
    }

    public void redraw() {
        if (scrollPane == null) {
            return;
        }
        Bounds vp = scrollPane.getViewportBounds();
        if (vp == null || vp.getWidth() <= 1.0 || vp.getHeight() <= 1.0) {
            return;
        }

        double viewW = vp.getWidth();
        double viewH = Math.max(VIEW_HEIGHT, vp.getHeight());
        double contentW = Math.max(viewW, getPrefWidth());
        double hRange = scrollPane.getHmax() - scrollPane.getHmin();
        double normH = hRange > 0 ? Math.clamp((scrollPane.getHvalue() - scrollPane.getHmin()) / hRange, 0.0, 1.0) : 0.0;
        double scrollX = Math.round(normH * Math.max(0.0, contentW - viewW));

        double targetW = Math.min(MAX_CANVAS_DIM, Math.ceil(viewW) + 2.0);
        double targetH = Math.min(MAX_CANVAS_DIM, Math.ceil(viewH));
        if (Math.abs(canvas.getWidth() - targetW) >= 1.0) {
            canvas.setWidth(targetW);
        }
        if (Math.abs(canvas.getHeight() - targetH) >= 1.0) {
            canvas.setHeight(targetH);
        }
        canvas.setLayoutX(scrollX);
        canvas.setLayoutY(0.0);

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setFill(BG_COLOR);
        gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());

        if (displayValues.length == 0) {
            gc.setFill(TEXT_MUTED);
            gc.setFont(VALUE_FONT_SMALL);
            gc.setTextAlign(TextAlignment.LEFT);
            gc.setTextBaseline(VPos.CENTER);
            gc.fillText("Enter integers to preview the working array.", 12, VIEW_HEIGHT / 2.0);
            return;
        }

        gc.save();
        gc.translate(-scrollX, 0.0);

        double step = CELL_WIDTH + CELL_GAP;
        int firstIndex = Math.max(0, (int) Math.floor((scrollX - PADDING_X) / step) - 1);
        int lastIndex = Math.min(displayValues.length - 1, (int) Math.ceil((scrollX + viewW - PADDING_X) / step) + 1);

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);

        for (int i = firstIndex; i <= lastIndex; i++) {
            double x = PADDING_X + i * step;
            Color fill = CELL_BG;
            Color border = CELL_BORDER;
            double lineWidth = 1.0;

            if (currentEvent != null && i >= currentEvent.left() && i <= currentEvent.right()) {
                lineWidth = 1.75;
                if (currentEvent.type() == VisualizationEvent.EventType.SPLIT) {
                    if (i <= currentEvent.mid()) {
                        fill = LEFT_FILL;
                        border = LEFT_BORDER;
                    } else {
                        fill = RIGHT_FILL;
                        border = RIGHT_BORDER;
                    }
                } else {
                    fill = MERGE_FILL;
                    border = MERGE_BORDER;
                }
            } else if (i < fallbackPendingMask.length && fallbackPendingMask[i]) {
                border = FALLBACK_BORDER;
            }

            // Index label above the cell
            gc.setFont(INDEX_FONT);
            gc.setFill(TEXT_MUTED);
            gc.fillText(Integer.toString(i), x + CELL_WIDTH / 2.0, INDEX_TOP_Y);

            // Cell box
            gc.setFill(fill);
            gc.fillRoundRect(x, CELL_TOP_Y, CELL_WIDTH, CELL_HEIGHT, 6, 6);
            gc.setStroke(border);
            gc.setLineWidth(lineWidth);
            gc.strokeRoundRect(x + 0.5, CELL_TOP_Y + 0.5, CELL_WIDTH - 1.0, CELL_HEIGHT - 1.0, 6, 6);

            // Small violet indicator corner dot when cell is awaiting local fallback copy-back
            if (i < fallbackPendingMask.length && fallbackPendingMask[i]) {
                gc.setFill(FALLBACK_BORDER);
                gc.fillOval(x + CELL_WIDTH - 8, CELL_TOP_Y + 4, 4, 4);
            }

            // Value text
            String valueText = Integer.toString(displayValues[i]);
            gc.setFont(valueText.length() > 5 ? VALUE_FONT_SMALL : VALUE_FONT);
            gc.setFill(TEXT_MAIN);
            gc.fillText(valueText, x + CELL_WIDTH / 2.0, CELL_TOP_Y + CELL_HEIGHT / 2.0);
        }

        gc.restore();
    }
}
