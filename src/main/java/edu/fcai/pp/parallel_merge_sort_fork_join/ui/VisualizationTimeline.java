package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Compact Execution Timeline plotting actual recorded worker threads on a shared chronological time axis.
 *
 * <ul>
 *   <li>Displays SPLIT callbacks as circles and MERGE callbacks as squares.</li>
 *   <li>Groups events exclusively into actual recorded {@code Thread.currentThread().getName()} lanes.</li>
 *   <li>Draws {@link SubproblemInterval} lifetime bars only when Split and Merge ran on the same worker thread.</li>
 *   <li>Highlights genuine overlapping sibling lifetimes without fabricating concurrency.</li>
 * </ul>
 */
public class VisualizationTimeline extends Region {

    private static final double LABEL_COLUMN_W = 190.0;
    private static final double RIGHT_MARGIN = 22.0;
    private static final double AXIS_HEIGHT = 26.0;
    private static final double OVERLAP_BAND_HEIGHT = 20.0;
    private static final double LANE_HEIGHT = 34.0;
    private static final double BOTTOM_PADDING = 14.0;
    private static final double MIN_HEIGHT = 145.0;
    private static final double MAX_CANVAS_DIM = 4096.0;

    private static final Color BG_COLOR = Color.web("#111827");
    private static final Color HEADER_BG = Color.web("#182132");
    private static final Color LANE_EVEN = Color.web("#161F2E");
    private static final Color LANE_ODD = Color.web("#1B2538");
    private static final Color GRID_LINE = Color.web("#2A364B");
    private static final Color BORDER_COLOR = Color.web("#374151");
    private static final Color TEXT_MAIN = Color.web("#F3F4F6");
    private static final Color TEXT_MUTED = Color.web("#9CA3AF");
    private static final Color LEFT_COLOR = Color.web("#60A5FA");
    private static final Color RIGHT_COLOR = Color.web("#34D399");
    private static final Color MERGE_COLOR = Color.web("#FBBF24");
    private static final Color OVERLAP_FILL = Color.web("#F59E0B", 0.30);
    private static final Color OVERLAP_STROKE = Color.web("#FBBF24");
    private static final Color CURSOR_COLOR = Color.web("#F8FAFC");

    private static final Font FONT_AXIS = Font.font("Monospaced", FontWeight.NORMAL, 10);
    private static final Font FONT_LANE = Font.font("Monospaced", FontWeight.BOLD, 10.5);
    private static final Font FONT_BADGE = Font.font("SansSerif", FontWeight.BOLD, 9.5);

    private record MarkerHitBox(double cx, double cy, VisualizationEvent event) {
    }

    private final Canvas canvas = new Canvas(760, MIN_HEIGHT);
    private ScrollPane scrollPane;
    private final Tooltip hoverTooltip = new Tooltip();

    private SortRunCoordinator.RecordedSortRun attachedRun;
    private int currentEventIndex = -1;
    private final Map<String, Integer> branchSideMap = new HashMap<>(); // -1 left, +1 right, 0 root
    private final Map<String, Integer> depthMap = new HashMap<>();
    private final List<MarkerHitBox> hitBoxes = new ArrayList<>();

    public VisualizationTimeline() {
        setFocusTraversable(false);
        setPickOnBounds(true);

        canvas.setManaged(false);
        canvas.setMouseTransparent(true);
        canvas.setFocusTraversable(false);
        getChildren().add(canvas);

        hoverTooltip.setWrapText(true);
        hoverTooltip.setMaxWidth(340);

        addEventHandler(MouseEvent.MOUSE_MOVED, this::handleMouseMoved);
        addEventHandler(MouseEvent.MOUSE_EXITED, e -> Tooltip.uninstall(this, hoverTooltip));
    }

    public void attachToScrollPane(ScrollPane pane) {
        this.scrollPane = pane;
        pane.setFocusTraversable(false);
        pane.setFitToWidth(true);
        pane.setContent(this);

        pane.viewportBoundsProperty().addListener((obs, oldVal, newVal) -> {
            updateDimensions();
            redraw();
        });
        widthProperty().addListener((obs, oldVal, newVal) -> redraw());
    }

    public void attachRun(SortRunCoordinator.RecordedSortRun run) {
        this.attachedRun = run;
        this.currentEventIndex = -1;
        this.branchSideMap.clear();
        this.depthMap.clear();

        if (run != null && run.initialArray().length > 0) {
            indexTreeMetadata(0, run.initialArray().length - 1, 0, 0);
        }

        updateDimensions();
        redraw();
    }

    public void applyPlaybackStep(int eventIndex) {
        this.currentEventIndex = eventIndex;
        redraw();
    }

    private void indexTreeMetadata(int left, int right, int depth, int side) {
        String key = VisualizationEvent.rangeKey(left, right);
        branchSideMap.put(key, side);
        depthMap.put(key, depth);
        if (left < right) {
            int mid = left + (right - left) / 2;
            indexTreeMetadata(left, mid, depth + 1, -1);
            indexTreeMetadata(mid + 1, right, depth + 1, 1);
        }
    }

    private void updateDimensions() {
        int laneCount = (attachedRun == null)
                ? 0
                : attachedRun.timelineAnalysis().participatingThreads().size();
        double desiredHeight = Math.max(
                MIN_HEIGHT,
                AXIS_HEIGHT + OVERLAP_BAND_HEIGHT + Math.max(1, laneCount) * LANE_HEIGHT + BOTTOM_PADDING
        );
        setMinHeight(desiredHeight);
        setPrefHeight(desiredHeight);
        setMaxHeight(desiredHeight);

        if (scrollPane != null && scrollPane.getViewportBounds() != null) {
            double vpW = Math.max(520.0, scrollPane.getViewportBounds().getWidth());
            setMinWidth(vpW);
            setPrefWidth(vpW);
        }
    }

    private void handleMouseMoved(MouseEvent event) {
        if (hitBoxes.isEmpty()) {
            Tooltip.uninstall(this, hoverTooltip);
            return;
        }
        double mx = event.getX();
        double my = event.getY();
        MarkerHitBox best = null;
        double bestDist = 9.0;
        for (MarkerHitBox box : hitBoxes) {
            double dist = Math.hypot(mx - box.cx(), my - box.cy());
            if (dist <= bestDist) {
                bestDist = dist;
                best = box;
            }
        }
        if (best != null) {
            VisualizationEvent evt = best.event();
            StringBuilder sb = new StringBuilder();
            sb.append(evt.type()).append(" ").append(evt.rangeText())
                    .append(" (mid=").append(evt.mid()).append(")")
                    .append("\nEvent #").append(evt.eventIndex() + 1)
                    .append(" (Seq #").append(evt.sequenceNumber()).append(")")
                    .append("\nThread: ").append(evt.threadName())
                    .append("\nElapsed: +").append(VisualizationEvent.formatNanos(evt.elapsedNanos()));
            if (evt.hasSnapshot()) {
                sb.append("\nSnapshot: ").append(evt.formatSnapshot(8));
            } else if (evt.type() == VisualizationEvent.EventType.MERGE) {
                sb.append("\nSnapshot: Unavailable (sequential fallback local buffer)");
            }
            hoverTooltip.setText(sb.toString());
            Tooltip.install(this, hoverTooltip);
        } else {
            Tooltip.uninstall(this, hoverTooltip);
        }
    }

    public void redraw() {
        double w = Math.min(MAX_CANVAS_DIM, Math.max(520.0, getWidth() > 1 ? getWidth() : getPrefWidth()));
        double h = Math.min(MAX_CANVAS_DIM, Math.max(MIN_HEIGHT, getPrefHeight()));
        if (Math.abs(canvas.getWidth() - w) >= 1.0) {
            canvas.setWidth(w);
        }
        if (Math.abs(canvas.getHeight() - h) >= 1.0) {
            canvas.setHeight(h);
        }
        canvas.setLayoutX(0);
        canvas.setLayoutY(0);

        hitBoxes.clear();
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setFill(BG_COLOR);
        gc.fillRect(0, 0, w, h);

        if (attachedRun == null || attachedRun.events().isEmpty()) {
            gc.setFill(TEXT_MUTED);
            gc.setFont(FONT_LANE);
            gc.setTextAlign(TextAlignment.CENTER);
            gc.setTextBaseline(VPos.CENTER);
            String emptyMsg = (attachedRun != null && attachedRun.initialArray().length == 1)
                    ? "Single-element base case: 0 Split/Merge events recorded."
                    : "Run Start or Step to record real worker thread events and subproblem lifetimes.";
            gc.fillText(emptyMsg, w / 2.0, h / 2.0);
            return;
        }

        SubproblemInterval.TimelineAnalysis analysis = attachedRun.timelineAnalysis();
        List<String> threads = analysis.participatingThreads();
        List<VisualizationEvent> events = attachedRun.events();
        long totalDuration = Math.max(1L, analysis.totalDurationNanos());

        double trackStartX = LABEL_COLUMN_W;
        double trackWidth = Math.max(140.0, w - trackStartX - RIGHT_MARGIN);

        // 1. Header time axis
        gc.setFill(HEADER_BG);
        gc.fillRect(0, 0, w, AXIS_HEIGHT + OVERLAP_BAND_HEIGHT);
        gc.setStroke(BORDER_COLOR);
        gc.setLineWidth(1.0);
        gc.strokeLine(0, AXIS_HEIGHT, w, AXIS_HEIGHT);
        gc.strokeLine(0, AXIS_HEIGHT + OVERLAP_BAND_HEIGHT, w, AXIS_HEIGHT + OVERLAP_BAND_HEIGHT);
        gc.strokeLine(LABEL_COLUMN_W, 0, LABEL_COLUMN_W, h);

        gc.setFont(FONT_BADGE);
        gc.setFill(TEXT_MUTED);
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setTextBaseline(VPos.CENTER);
        gc.fillText("WORKER THREAD (" + threads.size() + ")", 10, AXIS_HEIGHT / 2.0);

        int tickCount = 5;
        gc.setFont(FONT_AXIS);
        for (int i = 0; i <= tickCount; i++) {
            double frac = (double) i / tickCount;
            double x = trackStartX + frac * trackWidth;
            long tickNanos = Math.round(frac * totalDuration);

            gc.setStroke(GRID_LINE);
            gc.setLineWidth(1.0);
            gc.strokeLine(x, AXIS_HEIGHT, x, h);

            gc.setFill(TEXT_MUTED);
            gc.setTextAlign(i == tickCount ? TextAlignment.RIGHT : (i == 0 ? TextAlignment.LEFT : TextAlignment.CENTER));
            gc.fillText(VisualizationEvent.formatNanos(tickNanos), x, AXIS_HEIGHT / 2.0);
        }

        // 2. Sibling overlap summary strip
        double overlapTopY = AXIS_HEIGHT;
        List<SubproblemInterval.SiblingOverlap> overlaps = analysis.siblingOverlaps();
        gc.setFont(FONT_BADGE);
        gc.setFill(overlaps.isEmpty() ? TEXT_MUTED : MERGE_COLOR);
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setTextBaseline(VPos.CENTER);
        String overlapLabel = overlaps.isEmpty()
                ? "SIBLING OVERLAPS: 0"
                : "SIBLING OVERLAPS: " + overlaps.size();
        gc.fillText(overlapLabel, 10, overlapTopY + OVERLAP_BAND_HEIGHT / 2.0);

        for (SubproblemInterval.SiblingOverlap overlap : overlaps) {
            double x1 = timeToX(overlap.overlapStartNanos(), totalDuration, trackStartX, trackWidth);
            double x2 = timeToX(overlap.overlapEndNanos(), totalDuration, trackStartX, trackWidth);
            double barW = Math.max(2.5, x2 - x1);
            gc.setFill(OVERLAP_FILL);
            gc.fillRect(x1, overlapTopY + 3, barW, OVERLAP_BAND_HEIGHT - 6);
            gc.setStroke(OVERLAP_STROKE);
            gc.setLineWidth(1.0);
            gc.strokeRect(x1, overlapTopY + 3, barW, OVERLAP_BAND_HEIGHT - 6);
        }

        // 3. Worker thread lanes
        Map<String, Integer> threadLaneIndex = new HashMap<>();
        double lanesStartY = AXIS_HEIGHT + OVERLAP_BAND_HEIGHT;
        for (int i = 0; i < threads.size(); i++) {
            String threadName = threads.get(i);
            threadLaneIndex.put(threadName, i);
            double laneY = lanesStartY + i * LANE_HEIGHT;

            gc.setFill((i % 2 == 0) ? LANE_EVEN : LANE_ODD);
            gc.fillRect(0, laneY, w, LANE_HEIGHT);
            gc.setStroke(GRID_LINE);
            gc.setLineWidth(0.8);
            gc.strokeLine(0, laneY + LANE_HEIGHT, w, laneY + LANE_HEIGHT);

            gc.setFont(FONT_LANE);
            gc.setFill(TEXT_MAIN);
            gc.setTextAlign(TextAlignment.LEFT);
            gc.setTextBaseline(VPos.CENTER);
            gc.fillText(abbreviateThread(threadName, 24), 10, laneY + LANE_HEIGHT / 2.0);
        }

        // Vertical divider line over lanes
        gc.setStroke(BORDER_COLOR);
        gc.setLineWidth(1.0);
        gc.strokeLine(LABEL_COLUMN_W, 0, LABEL_COLUMN_W, h);

        VisualizationEvent activeEvent = (currentEventIndex >= 0 && currentEventIndex < events.size())
                ? events.get(currentEventIndex)
                : null;
        Set<String> activeOverlapRanges = new HashSet<>();
        if (activeEvent != null) {
            for (SubproblemInterval.SiblingOverlap ov : analysis.activeOverlapsAt(activeEvent)) {
                activeOverlapRanges.add(ov.leftSibling().rangeKey());
                activeOverlapRanges.add(ov.rightSibling().rangeKey());
            }
        }

        // 4. Draw subproblem lifetime bars (ONLY when Split and Merge ran on the SAME worker thread)
        for (SubproblemInterval interval : analysis.intervals()) {
            if (!interval.sameWorkerThread()) {
                continue;
            }
            Integer laneIdx = threadLaneIndex.get(interval.splitThreadName());
            if (laneIdx == null) {
                continue;
            }
            double x1 = timeToX(interval.startNanos(), totalDuration, trackStartX, trackWidth);
            double x2 = timeToX(interval.endNanos(), totalDuration, trackStartX, trackWidth);
            double barW = Math.max(2.0, x2 - x1);

            int depth = depthMap.getOrDefault(interval.rangeKey(), 0);
            int side = branchSideMap.getOrDefault(interval.rangeKey(), 0);
            double laneTop = lanesStartY + laneIdx * LANE_HEIGHT;
            double barY = laneTop + 5.0 + (depth % 3) * 8.0;
            double barH = 6.5;

            boolean started = currentEventIndex >= interval.splitEvent().eventIndex();
            boolean activeNow = currentEventIndex >= interval.splitEvent().eventIndex()
                    && currentEventIndex <= interval.mergeEvent().eventIndex();
            boolean overlappingNow = activeOverlapRanges.contains(interval.rangeKey());

            Color base = side < 0 ? LEFT_COLOR : (side > 0 ? RIGHT_COLOR : Color.web("#94A3B8"));
            double alpha = activeNow ? 0.85 : (started ? 0.42 : 0.16);
            gc.setFill(Color.color(base.getRed(), base.getGreen(), base.getBlue(), alpha));
            gc.fillRoundRect(x1, barY, barW, barH, 3, 3);

            if (overlappingNow) {
                gc.setStroke(MERGE_COLOR);
                gc.setLineWidth(1.4);
                gc.strokeRoundRect(x1, barY, barW, barH, 3, 3);
            }
        }

        // 5. Draw event markers: SPLIT = circle, MERGE = square
        // For very large event counts, keep markers crisp and record hit boxes for nearby events.
        boolean dense = events.size() > 300;
        double markerRadius = dense ? 2.8 : 4.2;

        for (VisualizationEvent evt : events) {
            Integer laneIdx = threadLaneIndex.get(evt.threadName());
            if (laneIdx == null) {
                continue;
            }
            double cx = timeToX(evt.elapsedNanos(), totalDuration, trackStartX, trackWidth);
            double cy = lanesStartY + laneIdx * LANE_HEIGHT + LANE_HEIGHT / 2.0;

            boolean reached = (currentEventIndex >= evt.eventIndex());
            boolean isCurrent = (activeEvent != null && evt.eventIndex() == activeEvent.eventIndex());
            double alpha = isCurrent ? 1.0 : (reached ? 0.90 : 0.25);

            if (evt.type() == VisualizationEvent.EventType.SPLIT) {
                int side = branchSideMap.getOrDefault(evt.rangeKey(), 0);
                Color color = side > 0 ? RIGHT_COLOR : LEFT_COLOR;
                gc.setFill(Color.color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
                gc.fillOval(cx - markerRadius, cy - markerRadius, markerRadius * 2, markerRadius * 2);
            } else {
                gc.setFill(Color.color(MERGE_COLOR.getRed(), MERGE_COLOR.getGreen(), MERGE_COLOR.getBlue(), alpha));
                gc.fillRect(cx - markerRadius, cy - markerRadius, markerRadius * 2, markerRadius * 2);
            }

            if (isCurrent) {
                gc.setStroke(CURSOR_COLOR);
                gc.setLineWidth(2.0);
                double ring = markerRadius + 3.0;
                if (evt.type() == VisualizationEvent.EventType.SPLIT) {
                    gc.strokeOval(cx - ring, cy - ring, ring * 2, ring * 2);
                } else {
                    gc.strokeRect(cx - ring, cy - ring, ring * 2, ring * 2);
                }
            }

            if (!dense || isCurrent || (evt.eventIndex() % 3 == 0)) {
                hitBoxes.add(new MarkerHitBox(cx, cy, evt));
            }
        }

        // 6. Playback chronological cursor line
        if (activeEvent != null) {
            double cursorX = timeToX(activeEvent.elapsedNanos(), totalDuration, trackStartX, trackWidth);
            gc.setStroke(CURSOR_COLOR);
            gc.setLineWidth(1.5);
            gc.strokeLine(cursorX, AXIS_HEIGHT, cursorX, h);

            String stamp = "+" + VisualizationEvent.formatNanos(activeEvent.elapsedNanos());
            gc.setFont(FONT_BADGE);
            double badgeW = stamp.length() * 6.0 + 10.0;
            double badgeX = Math.clamp(cursorX - badgeW / 2.0, trackStartX + 2.0, w - RIGHT_MARGIN - badgeW);
            gc.setFill(Color.web("#334155"));
            gc.fillRoundRect(badgeX, 3, badgeW, AXIS_HEIGHT - 6, 4, 4);
            gc.setStroke(MERGE_COLOR);
            gc.setLineWidth(1.0);
            gc.strokeRoundRect(badgeX, 3, badgeW, AXIS_HEIGHT - 6, 4, 4);
            gc.setFill(TEXT_MAIN);
            gc.setTextAlign(TextAlignment.CENTER);
            gc.setTextBaseline(VPos.CENTER);
            gc.fillText(stamp, badgeX + badgeW / 2.0, AXIS_HEIGHT / 2.0);
        }
    }

    private static double timeToX(long elapsedNanos, long totalDuration, double trackStartX, double trackWidth) {
        double frac = totalDuration > 0 ? Math.clamp((double) elapsedNanos / totalDuration, 0.0, 1.0) : 0.0;
        return trackStartX + frac * trackWidth;
    }

    private static String abbreviateThread(String threadName, int maxChars) {
        if (threadName == null) {
            return "";
        }
        String text = threadName;
        if (text.length() <= maxChars) {
            return text;
        }
        if (text.startsWith("ForkJoinPool-")) {
            text = text.replace("ForkJoinPool-", "FJP-");
        }
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars - 3) + "...";
    }
}
