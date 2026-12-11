package edu.fcai.pp.parallel_merge_sort_fork_join.ui;

import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Interactive Split/Merge recursive tree canvas hosted inside a {@link ScrollPane}.
 *
 * <p>Key design guarantees:
 * <ul>
 *   <li>Uses a single unmanaged, viewport-windowed {@link Canvas} so trees of 1,024+ elements
 *       render smoothly with zero GPU texture overflow and zero scene-graph rebuilds on playback ticks.</li>
 *   <li>Never automatically scrolls, pans, zooms, or expands collapsed subtrees during Start,
 *       Playback, Pause, Resume, or Step.</li>
 *   <li>Supports explicit user-controlled zoom, fit-view, manual subtree collapse/expand
 *       (anchored to preserve the user's surrounding viewport), and one-shot "Locate Current Event".</li>
 * </ul>
 */
public class MergeSortTreeView extends Region {

    public enum BranchSide {
        ROOT, LEFT, RIGHT
    }

    public enum NodeState {
        WAITING,
        CURRENT_SPLIT,
        PROCESSING,
        CURRENT_MERGE,
        COMPLETED,
        BASE_CASE
    }

    public enum ScaleMode {
        DETAILED,
        COMPACT,
        LARGE_ADAPTIVE
    }

    public static final class TreeNode {
        public final int left;
        public final int right;
        public final int mid;
        public final int depth;
        public final BranchSide branchSide;
        public final boolean leaf;
        public final boolean sequentialFallback;
        public final TreeNode parent;

        public TreeNode leftChild;
        public TreeNode rightChild;
        public int descendantCount;

        public boolean collapsed;
        public VisualizationEvent splitEvent;
        public VisualizationEvent mergeEvent;
        public SubproblemInterval interval;

        public NodeState state = NodeState.WAITING;
        public boolean concurrentSiblingHighlight;
        public boolean containsActiveEvent;
        public boolean containsProcessingDescendant;
        public String collapsedActiveSummary = "";

        public int[] displaySnapshot;
        public boolean snapshotUnavailableFallback;
        public String displayThreadName = "";

        // World layout coordinates (unscaled)
        double worldX;
        double worldY;
        double cardW;
        double cardH;
        double toggleX;
        double toggleY;
        double toggleW;
        double toggleH;

        TreeNode(int left, int right, int mid, int depth, BranchSide branchSide,
                 boolean sequentialFallback, TreeNode parent) {
            this.left = left;
            this.right = right;
            this.mid = mid;
            this.depth = depth;
            this.branchSide = branchSide;
            this.leaf = (left == right);
            this.sequentialFallback = sequentialFallback;
            this.parent = parent;
        }

        public int length() {
            return right - left + 1;
        }

        public String rangeText() {
            return "[" + left + ".." + right + "]";
        }

        public String rangeKey() {
            return VisualizationEvent.rangeKey(left, right);
        }
    }

    private static final double MIN_ZOOM = 0.25;
    private static final double MAX_ZOOM = 2.50;
    private static final double ZOOM_STEP = 1.20;
    private static final double PADDING = 28.0;
    private static final double MAX_CANVAS_DIM = 4096.0;
    private static final int LARGE_INITIAL_EXPAND_DEPTH = 5;

    // Restrained dark theme palette
    private static final Color BG_COLOR = Color.web("#111827");
    private static final Color CARD_WAITING_BG = Color.web("#1B2433");
    private static final Color CARD_PROCESSING_LEFT_BG = Color.web("#1C2F4A");
    private static final Color CARD_PROCESSING_RIGHT_BG = Color.web("#163830");
    private static final Color CARD_PROCESSING_ROOT_BG = Color.web("#253146");
    private static final Color CARD_MERGE_BG = Color.web("#3D2F14");
    private static final Color CARD_COMPLETED_BG = Color.web("#152E28");
    private static final Color CARD_BASE_CASE_BG = Color.web("#1F2937");

    private static final Color BORDER_WAITING = Color.web("#374151");
    private static final Color BORDER_LEFT = Color.web("#60A5FA");
    private static final Color BORDER_RIGHT = Color.web("#34D399");
    private static final Color BORDER_MERGE = Color.web("#FBBF24");
    private static final Color BORDER_COMPLETED = Color.web("#10B981");
    private static final Color BORDER_ACTIVE = Color.web("#F3F4F6");
    private static final Color BADGE_FALLBACK = Color.web("#A78BFA");

    private static final Color EDGE_MUTED = Color.web("#334155");
    private static final Color TEXT_MAIN = Color.web("#F3F4F6");
    private static final Color TEXT_SECONDARY = Color.web("#9CA3AF");
    private static final Color TOGGLE_BG = Color.web("#273449");

    private static final Font FONT_TITLE = Font.font("Monospaced", FontWeight.BOLD, 12);
    private static final Font FONT_TITLE_SMALL = Font.font("Monospaced", FontWeight.BOLD, 10.5);
    private static final Font FONT_BODY = Font.font("Monospaced", FontWeight.NORMAL, 11);
    private static final Font FONT_BODY_SMALL = Font.font("Monospaced", FontWeight.NORMAL, 9.5);
    private static final Font FONT_BADGE = Font.font("SansSerif", FontWeight.BOLD, 9.5);

    private final Canvas canvas = new Canvas(800, 500);
    private ScrollPane scrollPane;
    private Tooltip hoverTooltip;

    private int[] initialArray = new int[0];
    private boolean parallelMode;
    private int threshold = 2;
    private ScaleMode scaleMode = ScaleMode.DETAILED;

    private TreeNode rootNode;
    private final Map<String, TreeNode> nodesByRange = new HashMap<>();
    private final List<TreeNode> visibleNodes = new ArrayList<>();

    private SortRunCoordinator.RecordedSortRun attachedRun;
    private int currentEventIndex = -1;
    private TreeNode currentEventNode;
    private TreeNode inspectedNode;

    private double nodeWidth = 172.0;
    private double nodeHeight = 82.0;
    private double hGap = 16.0;
    private double vGap = 42.0;

    private double worldWidth = 800.0;
    private double worldHeight = 400.0;
    private double zoom = 1.0;

    private double pressScreenX;
    private double pressScreenY;
    private double nextLeafX;
    private double maxWorldY;

    private Consumer<TreeNode> onNodeInspected;
    private Consumer<Double> onZoomChanged;

    public MergeSortTreeView() {
        setFocusTraversable(false);
        setPickOnBounds(true);

        canvas.setManaged(false);
        canvas.setMouseTransparent(true);
        canvas.setFocusTraversable(false);
        getChildren().add(canvas);

        hoverTooltip = new Tooltip();
        hoverTooltip.setWrapText(true);
        hoverTooltip.setMaxWidth(340);

        addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            pressScreenX = e.getScreenX();
            pressScreenY = e.getScreenY();
        });

        addEventHandler(MouseEvent.MOUSE_CLICKED, this::handleMouseClicked);
        addEventHandler(MouseEvent.MOUSE_MOVED, this::handleMouseMoved);
        addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            setCursor(Cursor.DEFAULT);
            Tooltip.uninstall(this, hoverTooltip);
        });
    }

    public void attachToScrollPane(ScrollPane pane) {
        this.scrollPane = pane;
        pane.setPannable(true);
        pane.setFocusTraversable(false);
        pane.setContent(this);

        pane.hvalueProperty().addListener((obs, oldVal, newVal) -> redraw());
        pane.vvalueProperty().addListener((obs, oldVal, newVal) -> redraw());
        pane.viewportBoundsProperty().addListener((obs, oldVal, newVal) -> redraw());
        widthProperty().addListener((obs, oldVal, newVal) -> redraw());
        heightProperty().addListener((obs, oldVal, newVal) -> redraw());

        // Support Shift + vertical wheel for horizontal scrolling on Linux desktops.
        pane.addEventFilter(ScrollEvent.SCROLL, event -> {
            if (event.isShiftDown() && event.getDeltaX() == 0 && event.getDeltaY() != 0) {
                Bounds vp = pane.getViewportBounds();
                if (vp != null && getPrefWidth() > vp.getWidth()) {
                    double scrollable = getPrefWidth() - vp.getWidth();
                    double deltaH = (-event.getDeltaY() * 2.5) / scrollable;
                    double range = pane.getHmax() - pane.getHmin();
                    double next = Math.clamp(pane.getHvalue() + deltaH * range, pane.getHmin(), pane.getHmax());
                    pane.setHvalue(next);
                    event.consume();
                }
            }
        });
    }

    public void setOnNodeInspected(Consumer<TreeNode> listener) {
        this.onNodeInspected = listener;
    }

    public void setOnZoomChanged(Consumer<Double> listener) {
        this.onZoomChanged = listener;
    }

    public double getZoom() {
        return zoom;
    }

    public ScaleMode getScaleMode() {
        return scaleMode;
    }

    public int getTotalLogicalNodeCount() {
        return nodesByRange.size();
    }

    public int getVisibleNodeCount() {
        return visibleNodes.size();
    }

    public boolean matchesConfiguration(int[] array, boolean parallel, int configuredThreshold) {
        return rootNode != null
                && Arrays.equals(this.initialArray, array)
                && this.parallelMode == parallel
                && (!parallel || this.threshold == configuredThreshold);
    }

    /**
     * Builds the complete logical recursive tree for previewing before Start is clicked.
     * Never moves scroll position automatically.
     */
    public void setPreviewArray(int[] array, boolean parallelMode, int threshold) {
        this.attachedRun = null;
        this.currentEventIndex = -1;
        this.currentEventNode = null;
        this.inspectedNode = null;
        buildLogicalTree(array != null ? array.clone() : new int[0], parallelMode, threshold);
        applyPlaybackStep(-1);
    }

    /**
     * Attaches a newly recorded sort run. If the logical tree structure already matches
     * the preview tree, existing nodes, collapse state, zoom, and viewport scroll are preserved.
     */
    public void attachRecordedRun(SortRunCoordinator.RecordedSortRun run) {
        this.attachedRun = run;
        if (run == null) {
            this.currentEventIndex = -1;
            this.currentEventNode = null;
            redraw();
            return;
        }

        if (!matchesConfiguration(run.initialArray(), run.parallelMode(), run.threshold())) {
            buildLogicalTree(run.initialArray(), run.parallelMode(), run.threshold());
        } else {
            clearEventBindings(rootNode);
        }

        // Bind recorded events and matched intervals onto the logical tree nodes.
        for (VisualizationEvent event : run.events()) {
            TreeNode node = nodesByRange.get(event.rangeKey());
            if (node != null) {
                if (event.type() == VisualizationEvent.EventType.SPLIT) {
                    node.splitEvent = event;
                } else {
                    node.mergeEvent = event;
                }
            }
        }
        for (SubproblemInterval interval : run.timelineAnalysis().intervals()) {
            TreeNode node = nodesByRange.get(interval.rangeKey());
            if (node != null) {
                node.interval = interval;
            }
        }

        applyPlaybackStep(-1);
    }

    private void clearEventBindings(TreeNode node) {
        if (node == null) {
            return;
        }
        node.splitEvent = null;
        node.mergeEvent = null;
        node.interval = null;
        clearEventBindings(node.leftChild);
        clearEventBindings(node.rightChild);
    }

    private void buildLogicalTree(int[] array, boolean parallelMode, int threshold) {
        this.initialArray = array.clone();
        this.parallelMode = parallelMode;
        this.threshold = threshold;
        this.nodesByRange.clear();

        if (array.length == 0) {
            this.rootNode = null;
            this.visibleNodes.clear();
            this.worldWidth = 600.0;
            this.worldHeight = 320.0;
            updatePreferredDimensions();
            return;
        }

        configureScaleMode(array.length);
        this.rootNode = buildRecursive(0, array.length - 1, 0, BranchSide.ROOT, null);
        recomputeLayout();
    }

    private void configureScaleMode(int size) {
        if (size <= 16) {
            this.scaleMode = ScaleMode.DETAILED;
            this.nodeWidth = 172.0;
            this.nodeHeight = 82.0;
            this.hGap = 16.0;
            this.vGap = 42.0;
        } else if (size <= 128) {
            this.scaleMode = ScaleMode.COMPACT;
            this.nodeWidth = 128.0;
            this.nodeHeight = 68.0;
            this.hGap = 10.0;
            this.vGap = 34.0;
        } else {
            this.scaleMode = ScaleMode.LARGE_ADAPTIVE;
            this.nodeWidth = 108.0;
            this.nodeHeight = 58.0;
            this.hGap = 8.0;
            this.vGap = 30.0;
        }
    }

    private TreeNode buildRecursive(int left, int right, int depth, BranchSide side, TreeNode parent) {
        int mid = (left < right) ? left + (right - left) / 2 : left;
        int len = right - left + 1;
        boolean fallback = parallelMode && len > 1 && len <= threshold;

        TreeNode node = new TreeNode(left, right, mid, depth, side, fallback, parent);
        node.displaySnapshot = Arrays.copyOfRange(initialArray, left, right + 1);
        nodesByRange.put(node.rangeKey(), node);

        if (left < right) {
            node.leftChild = buildRecursive(left, mid, depth + 1, BranchSide.LEFT, node);
            node.rightChild = buildRecursive(mid + 1, right, depth + 1, BranchSide.RIGHT, node);
            node.descendantCount = 2 + node.leftChild.descendantCount + node.rightChild.descendantCount;

            if (scaleMode == ScaleMode.LARGE_ADAPTIVE && depth >= LARGE_INITIAL_EXPAND_DEPTH) {
                node.collapsed = true;
            }
        }
        return node;
    }

    private void recomputeLayout() {
        visibleNodes.clear();
        if (rootNode == null) {
            worldWidth = 600.0;
            worldHeight = 320.0;
            updatePreferredDimensions();
            return;
        }

        nextLeafX = PADDING;
        maxWorldY = PADDING;
        layoutSubtree(rootNode);

        worldWidth = Math.max(600.0, nextLeafX - hGap + PADDING);
        worldHeight = Math.max(320.0, maxWorldY + nodeHeight + PADDING);
        updatePreferredDimensions();
    }

    private void layoutSubtree(TreeNode node) {
        node.cardW = nodeWidth;
        node.cardH = nodeHeight;
        node.worldY = PADDING + node.depth * (nodeHeight + vGap);
        if (node.worldY > maxWorldY) {
            maxWorldY = node.worldY;
        }

        visibleNodes.add(node);

        if (node.leaf || node.collapsed || node.leftChild == null || node.rightChild == null) {
            node.worldX = nextLeafX;
            nextLeafX += nodeWidth + hGap;
        } else {
            layoutSubtree(node.leftChild);
            layoutSubtree(node.rightChild);
            node.worldX = (node.leftChild.worldX + node.rightChild.worldX) / 2.0;
        }

        if (!node.leaf) {
            node.toggleW = 24.0;
            node.toggleH = 16.0;
            node.toggleX = node.worldX + node.cardW - node.toggleW - 6.0;
            node.toggleY = node.worldY + 5.0;
        } else {
            node.toggleW = 0.0;
            node.toggleH = 0.0;
        }
    }

    private void updatePreferredDimensions() {
        double scaledW = Math.ceil(worldWidth * zoom);
        double scaledH = Math.ceil(worldHeight * zoom);
        setMinWidth(scaledW);
        setPrefWidth(scaledW);
        setMaxWidth(scaledW);
        setMinHeight(scaledH);
        setPrefHeight(scaledH);
        setMaxHeight(scaledH);
    }

    /**
     * Updates logical node visual states for {@code eventIndex} and redraws the canvas.
     * Strictly preserves the user's scroll position, zoom level, and subtree collapse flags.
     */
    public void applyPlaybackStep(int eventIndex) {
        this.currentEventIndex = eventIndex;
        this.currentEventNode = null;

        if (rootNode == null) {
            redraw();
            return;
        }

        VisualizationEvent activeEvent = null;
        Set<String> overlappingRangeKeys = new HashSet<>();
        boolean runCompleted = false;

        if (attachedRun != null && eventIndex >= 0 && eventIndex < attachedRun.events().size()) {
            activeEvent = attachedRun.events().get(eventIndex);
            this.currentEventNode = nodesByRange.get(activeEvent.rangeKey());
            runCompleted = (eventIndex == attachedRun.events().size() - 1);
            for (SubproblemInterval.SiblingOverlap overlap : attachedRun.timelineAnalysis().activeOverlapsAt(activeEvent)) {
                overlappingRangeKeys.add(overlap.leftSibling().rangeKey());
                overlappingRangeKeys.add(overlap.rightSibling().rangeKey());
            }
        }

        updateNodeStates(rootNode, eventIndex, activeEvent, overlappingRangeKeys, runCompleted);
        propagateCollapsedActivity(rootNode, activeEvent);
        redraw();
    }

    private void updateNodeStates(
            TreeNode node,
            int eventIndex,
            VisualizationEvent activeEvent,
            Set<String> overlappingRangeKeys,
            boolean runCompleted
    ) {
        if (node == null) {
            return;
        }

        node.containsActiveEvent = false;
        node.containsProcessingDescendant = false;
        node.collapsedActiveSummary = "";
        node.concurrentSiblingHighlight = overlappingRangeKeys.contains(node.rangeKey());
        node.snapshotUnavailableFallback = false;

        if (node.leaf) {
            node.displaySnapshot = Arrays.copyOfRange(initialArray, node.left, node.right + 1);
            node.displayThreadName = "";

            if (initialArray.length == 1) {
                node.state = NodeState.BASE_CASE;
            } else if (eventIndex < 0 || node.parent == null || node.parent.splitEvent == null) {
                node.state = NodeState.WAITING;
            } else if (node.parent.mergeEvent != null && node.parent.mergeEvent.eventIndex() <= eventIndex) {
                node.state = NodeState.COMPLETED;
                node.displayThreadName = node.parent.mergeEvent.threadName();
            } else if (node.parent.splitEvent.eventIndex() <= eventIndex) {
                node.state = NodeState.BASE_CASE;
                node.displayThreadName = node.parent.splitEvent.threadName();
            } else {
                node.state = NodeState.WAITING;
            }
            return;
        }

        if (eventIndex < 0 || attachedRun == null) {
            node.state = NodeState.WAITING;
            node.displaySnapshot = Arrays.copyOfRange(initialArray, node.left, node.right + 1);
            node.displayThreadName = "";
        } else if (activeEvent != null && activeEvent.left() == node.left && activeEvent.right() == node.right) {
            if (activeEvent.type() == VisualizationEvent.EventType.SPLIT) {
                node.state = NodeState.CURRENT_SPLIT;
                node.displaySnapshot = activeEvent.hasSnapshot()
                        ? activeEvent.snapshot()
                        : Arrays.copyOfRange(initialArray, node.left, node.right + 1);
            } else {
                node.state = NodeState.CURRENT_MERGE;
                applyMergeSnapshotToNode(node, activeEvent, runCompleted);
            }
            node.displayThreadName = activeEvent.threadName();
        } else if (node.mergeEvent != null && node.mergeEvent.eventIndex() <= eventIndex) {
            node.state = NodeState.COMPLETED;
            applyMergeSnapshotToNode(node, node.mergeEvent, runCompleted);
            node.displayThreadName = node.mergeEvent.threadName();
        } else if (node.splitEvent != null && node.splitEvent.eventIndex() <= eventIndex) {
            node.state = NodeState.PROCESSING;
            node.displaySnapshot = node.splitEvent.hasSnapshot()
                    ? node.splitEvent.snapshot()
                    : Arrays.copyOfRange(initialArray, node.left, node.right + 1);
            node.displayThreadName = node.splitEvent.threadName();
        } else {
            node.state = NodeState.WAITING;
            node.displaySnapshot = Arrays.copyOfRange(initialArray, node.left, node.right + 1);
            node.displayThreadName = "";
        }

        updateNodeStates(node.leftChild, eventIndex, activeEvent, overlappingRangeKeys, runCompleted);
        updateNodeStates(node.rightChild, eventIndex, activeEvent, overlappingRangeKeys, runCompleted);
    }

    private void applyMergeSnapshotToNode(TreeNode node, VisualizationEvent mergeEvt, boolean runCompleted) {
        if (mergeEvt.hasSnapshot()) {
            node.displaySnapshot = mergeEvt.snapshot();
            node.snapshotUnavailableFallback = false;
        } else if (runCompleted && attachedRun != null && node.depth == 0 && attachedRun.verified()) {
            node.displaySnapshot = attachedRun.sortedArray();
            node.snapshotUnavailableFallback = false;
        } else {
            node.displaySnapshot = null;
            node.snapshotUnavailableFallback = true;
        }
    }

    private boolean[] propagateCollapsedActivity(TreeNode node, VisualizationEvent activeEvent) {
        // returns {hasActiveDescendant, hasProcessingDescendant}
        if (node == null) {
            return new boolean[]{false, false};
        }
        boolean selfActive = (node == currentEventNode);
        boolean selfProcessing = (node.state == NodeState.PROCESSING
                || node.state == NodeState.CURRENT_SPLIT
                || node.state == NodeState.CURRENT_MERGE);

        if (node.leaf) {
            return new boolean[]{selfActive, selfProcessing};
        }

        boolean[] leftFlags = propagateCollapsedActivity(node.leftChild, activeEvent);
        boolean[] rightFlags = propagateCollapsedActivity(node.rightChild, activeEvent);

        boolean descActive = leftFlags[0] || rightFlags[0];
        boolean descProcessing = leftFlags[1] || rightFlags[1];

        if (node.collapsed) {
            if (descActive && activeEvent != null) {
                node.containsActiveEvent = true;
                node.collapsedActiveSummary = activeEvent.type() + " " + activeEvent.rangeText();
            }
            if (descProcessing) {
                node.containsProcessingDescendant = true;
            }
        }

        return new boolean[]{selfActive || descActive, selfProcessing || descProcessing};
    }

    // ---------- Explicit user-triggered navigation & zoom controls ----------

    public void zoomIn() {
        setZoomCentered(Math.min(MAX_ZOOM, zoom * ZOOM_STEP));
    }

    public void zoomOut() {
        setZoomCentered(Math.max(MIN_ZOOM, zoom / ZOOM_STEP));
    }

    public void fitView() {
        if (scrollPane == null || rootNode == null) {
            return;
        }
        Bounds vp = scrollPane.getViewportBounds();
        if (vp == null || vp.getWidth() <= 20 || vp.getHeight() <= 20) {
            return;
        }
        double scaleX = (vp.getWidth() - 16.0) / Math.max(1.0, worldWidth);
        double scaleY = (vp.getHeight() - 16.0) / Math.max(1.0, worldHeight);
        double targetZoom = Math.clamp(Math.min(scaleX, scaleY), MIN_ZOOM, 1.25);
        this.zoom = targetZoom;
        updatePreferredDimensions();
        notifyZoomChanged();
        redraw();
    }

    private void setZoomCentered(double newZoom) {
        if (Math.abs(newZoom - this.zoom) < 0.001) {
            return;
        }
        if (scrollPane == null) {
            this.zoom = newZoom;
            updatePreferredDimensions();
            notifyZoomChanged();
            redraw();
            return;
        }

        Bounds vp = scrollPane.getViewportBounds();
        double oldZoom = this.zoom;
        double viewW = vp != null ? vp.getWidth() : 0;
        double viewH = vp != null ? vp.getHeight() : 0;
        double oldScrollX = currentScrollX(viewW);
        double oldScrollY = currentScrollY(viewH);

        double centerWorldX = (oldScrollX + viewW / 2.0) / oldZoom;
        double centerWorldY = (oldScrollY + viewH / 2.0) / oldZoom;

        this.zoom = newZoom;
        updatePreferredDimensions();
        notifyZoomChanged();
        scrollPane.layout();

        double targetScrollX = centerWorldX * newZoom - viewW / 2.0;
        double targetScrollY = centerWorldY * newZoom - viewH / 2.0;
        applyScrollOffsets(targetScrollX, targetScrollY, viewW, viewH);
        redraw();
    }

    public void expandAll() {
        if (rootNode == null) {
            return;
        }
        setCollapsedRecursive(rootNode, false, Integer.MAX_VALUE);
        recomputeLayout();
        redraw();
    }

    public void collapseDeep() {
        if (rootNode == null) {
            return;
        }
        int targetDepth = scaleMode == ScaleMode.DETAILED ? 2 : (scaleMode == ScaleMode.COMPACT ? 3 : LARGE_INITIAL_EXPAND_DEPTH);
        setCollapsedRecursive(rootNode, true, targetDepth);
        recomputeLayout();
        redraw();
    }

    private void setCollapsedRecursive(TreeNode node, boolean collapseFromDepth, int depthThreshold) {
        if (node == null || node.leaf) {
            return;
        }
        node.collapsed = collapseFromDepth && node.depth >= depthThreshold;
        setCollapsedRecursive(node.leftChild, collapseFromDepth, depthThreshold);
        setCollapsedRecursive(node.rightChild, collapseFromDepth, depthThreshold);
    }

    /**
     * One-shot explicit navigation invoked ONLY when the user clicks "Locate Current Event".
     * Centers the viewport on the active node (or its nearest visible collapsed ancestor)
     * without enabling continuous auto-follow or expanding collapsed subtrees.
     */
    public String locateCurrentEvent() {
        if (scrollPane == null || currentEventNode == null) {
            return "No active event to locate yet.";
        }
        TreeNode target = findVisibleNodeOrCollapsedAncestor(currentEventNode);
        if (target == null) {
            return "No visible node found.";
        }

        Bounds vp = scrollPane.getViewportBounds();
        if (vp == null || vp.getWidth() <= 1 || vp.getHeight() <= 1) {
            return null;
        }

        double centerX = (target.worldX + target.cardW / 2.0) * zoom;
        double centerY = (target.worldY + target.cardH / 2.0) * zoom;
        applyScrollOffsets(centerX - vp.getWidth() / 2.0, centerY - vp.getHeight() / 2.0, vp.getWidth(), vp.getHeight());
        redraw();

        if (target != currentEventNode) {
            return "Located collapsed ancestor " + target.rangeText() + " containing " + currentEventNode.rangeText() + ".";
        }
        return "Located " + target.rangeText() + ".";
    }

    private TreeNode findVisibleNodeOrCollapsedAncestor(TreeNode node) {
        TreeNode cursor = node;
        TreeNode highestCollapsed = null;
        while (cursor != null) {
            if (cursor.parent != null && cursor.parent.collapsed) {
                highestCollapsed = cursor.parent;
            }
            cursor = cursor.parent;
        }
        return highestCollapsed != null ? highestCollapsed : node;
    }

    public boolean hasCollapsedNodes() {
        for (TreeNode node : nodesByRange.values()) {
            if (node.collapsed) {
                return true;
            }
        }
        return false;
    }

    public int countCollapsedNodes() {
        int count = 0;
        for (TreeNode node : nodesByRange.values()) {
            if (node.collapsed) {
                count++;
            }
        }
        return count;
    }

    // ---------- Mouse interaction ----------

    private void handleMouseClicked(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        double dragDistance = Math.hypot(event.getScreenX() - pressScreenX, event.getScreenY() - pressScreenY);
        if (dragDistance >= 5.0) {
            return;
        }

        double worldClickX = event.getX() / zoom;
        double worldClickY = event.getY() / zoom;
        TreeNode hit = hitTestVisibleNode(worldClickX, worldClickY);
        if (hit == null) {
            return;
        }

        if (!hit.leaf && isInsideToggle(hit, worldClickX, worldClickY)) {
            toggleCollapseAnchoringViewport(hit);
            event.consume();
            return;
        }

        this.inspectedNode = hit;
        if (onNodeInspected != null) {
            onNodeInspected.accept(hit);
        }
        redraw();
    }

    private void handleMouseMoved(MouseEvent event) {
        double worldX = event.getX() / zoom;
        double worldY = event.getY() / zoom;
        TreeNode hit = hitTestVisibleNode(worldX, worldY);
        if (hit == null) {
            setCursor(Cursor.DEFAULT);
            Tooltip.uninstall(this, hoverTooltip);
            return;
        }

        if (!hit.leaf && isInsideToggle(hit, worldX, worldY)) {
            setCursor(Cursor.HAND);
        } else {
            setCursor(Cursor.OPEN_HAND);
        }

        hoverTooltip.setText(buildNodeTooltip(hit));
        Tooltip.install(this, hoverTooltip);
    }

    private void toggleCollapseAnchoringViewport(TreeNode node) {
        double viewW = 0.0;
        double viewH = 0.0;
        double anchorScreenX = 0.0;
        double anchorScreenY = 0.0;

        if (scrollPane != null && scrollPane.getViewportBounds() != null) {
            Bounds vp = scrollPane.getViewportBounds();
            viewW = vp.getWidth();
            viewH = vp.getHeight();
            anchorScreenX = node.worldX * zoom - currentScrollX(viewW);
            anchorScreenY = node.worldY * zoom - currentScrollY(viewH);
        }

        node.collapsed = !node.collapsed;
        recomputeLayout();
        if (attachedRun != null && currentEventIndex >= 0 && currentEventIndex < attachedRun.events().size()) {
            propagateCollapsedActivity(rootNode, attachedRun.events().get(currentEventIndex));
        } else {
            propagateCollapsedActivity(rootNode, null);
        }

        if (scrollPane != null && viewW > 1 && viewH > 1) {
            scrollPane.layout();
            double newScrollX = node.worldX * zoom - anchorScreenX;
            double newScrollY = node.worldY * zoom - anchorScreenY;
            applyScrollOffsets(newScrollX, newScrollY, viewW, viewH);
        }
        redraw();
    }

    private TreeNode hitTestVisibleNode(double wx, double wy) {
        for (int i = visibleNodes.size() - 1; i >= 0; i--) {
            TreeNode node = visibleNodes.get(i);
            if (wx >= node.worldX && wx <= node.worldX + node.cardW
                    && wy >= node.worldY && wy <= node.worldY + node.cardH) {
                return node;
            }
        }
        return null;
    }

    private static boolean isInsideToggle(TreeNode node, double wx, double wy) {
        return wx >= node.toggleX - 3.0 && wx <= node.toggleX + node.toggleW + 3.0
                && wy >= node.toggleY - 3.0 && wy <= node.toggleY + node.toggleH + 3.0;
    }

    private String buildNodeTooltip(TreeNode node) {
        StringBuilder sb = new StringBuilder();
        sb.append("Range ").append(node.rangeText())
                .append(" (length ").append(node.length()).append(")");
        if (node.leaf) {
            sb.append("\nBase case: single element is already sorted.");
            sb.append("\nValue: ").append(VisualizationEvent.formatIntSlice(node.displaySnapshot, 4));
            return sb.toString();
        }
        sb.append(" | mid = ").append(node.mid);
        sb.append("\nState: ").append(formatStateName(node.state));
        if (parallelMode) {
            sb.append("\nMode: ").append(node.sequentialFallback
                    ? "Sequential Fallback (len <= threshold " + threshold + ")"
                    : "Parallel Task (len > threshold " + threshold + ")");
        }
        if (node.displayThreadName != null && !node.displayThreadName.isEmpty()) {
            sb.append("\nThread: ").append(node.displayThreadName);
        }
        if (node.snapshotUnavailableFallback) {
            sb.append("\nSnapshot: Unavailable during sequential fallback (sorted in local buffer before copy-back).");
        } else if (node.displaySnapshot != null) {
            sb.append("\nValues: ").append(VisualizationEvent.formatIntSlice(node.displaySnapshot, 12));
        }
        if (node.collapsed) {
            sb.append("\nCollapsed (+").append(node.descendantCount).append(" hidden nodes). Click [+] to expand.");
        }
        return sb.toString();
    }

    // ---------- Viewport-windowed rendering ----------

    private double currentScrollX(double viewW) {
        if (scrollPane == null) {
            return 0.0;
        }
        double contentW = Math.max(viewW, getPrefWidth());
        double hRange = scrollPane.getHmax() - scrollPane.getHmin();
        double normH = hRange > 0 ? Math.clamp((scrollPane.getHvalue() - scrollPane.getHmin()) / hRange, 0.0, 1.0) : 0.0;
        return Math.round(normH * Math.max(0.0, contentW - viewW));
    }

    private double currentScrollY(double viewH) {
        if (scrollPane == null) {
            return 0.0;
        }
        double contentH = Math.max(viewH, getPrefHeight());
        double vRange = scrollPane.getVmax() - scrollPane.getVmin();
        double normV = vRange > 0 ? Math.clamp((scrollPane.getVvalue() - scrollPane.getVmin()) / vRange, 0.0, 1.0) : 0.0;
        return Math.round(normV * Math.max(0.0, contentH - viewH));
    }

    private void applyScrollOffsets(double targetScrollX, double targetScrollY, double viewW, double viewH) {
        double maxScrollX = Math.max(0.0, getPrefWidth() - viewW);
        double maxScrollY = Math.max(0.0, getPrefHeight() - viewH);
        double hRange = scrollPane.getHmax() - scrollPane.getHmin();
        double vRange = scrollPane.getVmax() - scrollPane.getVmin();

        if (maxScrollX > 0.0) {
            double normH = Math.clamp(targetScrollX / maxScrollX, 0.0, 1.0);
            scrollPane.setHvalue(scrollPane.getHmin() + normH * hRange);
        } else {
            scrollPane.setHvalue(scrollPane.getHmin());
        }

        if (maxScrollY > 0.0) {
            double normV = Math.clamp(targetScrollY / maxScrollY, 0.0, 1.0);
            scrollPane.setVvalue(scrollPane.getVmin() + normV * vRange);
        } else {
            scrollPane.setVvalue(scrollPane.getVmin());
        }
    }

    private void notifyZoomChanged() {
        if (onZoomChanged != null) {
            onZoomChanged.accept(zoom);
        }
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
        double viewH = vp.getHeight();
        double scrollX = currentScrollX(viewW);
        double scrollY = currentScrollY(viewH);

        double targetW = Math.min(MAX_CANVAS_DIM, Math.ceil(viewW) + 2.0);
        double targetH = Math.min(MAX_CANVAS_DIM, Math.ceil(viewH) + 2.0);
        if (Math.abs(canvas.getWidth() - targetW) >= 1.0) {
            canvas.setWidth(targetW);
        }
        if (Math.abs(canvas.getHeight() - targetH) >= 1.0) {
            canvas.setHeight(targetH);
        }
        canvas.setLayoutX(scrollX);
        canvas.setLayoutY(scrollY);

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setFill(BG_COLOR);
        gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());

        if (rootNode == null) {
            gc.setFill(TEXT_SECONDARY);
            gc.setFont(FONT_TITLE);
            gc.setTextAlign(TextAlignment.CENTER);
            gc.setTextBaseline(VPos.CENTER);
            gc.fillText("Enter a valid integer array and press Start to visualize Merge Sort.",
                    canvas.getWidth() / 2.0, canvas.getHeight() / 2.0);
            return;
        }

        double visMinX = (scrollX - 40.0) / zoom;
        double visMaxX = (scrollX + viewW + 40.0) / zoom;
        double visMinY = (scrollY - 60.0) / zoom;
        double visMaxY = (scrollY + viewH + 60.0) / zoom;

        gc.save();
        gc.translate(-scrollX, -scrollY);
        gc.scale(zoom, zoom);

        // Pass 1: Draw visible parent -> child connectors
        for (TreeNode node : visibleNodes) {
            if (node.leaf || node.collapsed || node.leftChild == null || node.rightChild == null) {
                continue;
            }
            double parentX = node.worldX + node.cardW / 2.0;
            double parentBottomY = node.worldY + node.cardH;

            drawConnector(gc, node, node.leftChild, parentX, parentBottomY, visMinX, visMaxX, visMinY, visMaxY);
            drawConnector(gc, node, node.rightChild, parentX, parentBottomY, visMinX, visMaxX, visMinY, visMaxY);
        }

        // Pass 2: Draw visible node cards
        for (TreeNode node : visibleNodes) {
            if (node.worldX + node.cardW < visMinX || node.worldX > visMaxX
                    || node.worldY + node.cardH < visMinY || node.worldY > visMaxY) {
                continue;
            }
            drawNodeCard(gc, node);
        }

        gc.restore();
    }

    private void drawConnector(
            GraphicsContext gc,
            TreeNode parent,
            TreeNode child,
            double pX,
            double pY,
            double visMinX,
            double visMaxX,
            double visMinY,
            double visMaxY
    ) {
        double cX = child.worldX + child.cardW / 2.0;
        double cY = child.worldY;

        double minX = Math.min(pX, cX);
        double maxX = Math.max(pX, cX);
        if (maxX < visMinX || minX > visMaxX || cY < visMinY || pY > visMaxY) {
            return;
        }

        Color edgeColor;
        double lineWidth = 1.4;
        if (parent.state == NodeState.CURRENT_MERGE) {
            edgeColor = BORDER_MERGE;
            lineWidth = 2.2;
        } else if (parent.state == NodeState.CURRENT_SPLIT
                || child.state == NodeState.PROCESSING
                || child.state == NodeState.CURRENT_SPLIT
                || child.state == NodeState.CURRENT_MERGE
                || child.containsActiveEvent
                || child.containsProcessingDescendant) {
            edgeColor = child.branchSide == BranchSide.LEFT ? BORDER_LEFT : BORDER_RIGHT;
            lineWidth = 2.0;
        } else if (child.state == NodeState.COMPLETED) {
            edgeColor = Color.web("#1E5A49");
            lineWidth = 1.4;
        } else {
            edgeColor = EDGE_MUTED;
        }

        gc.setStroke(edgeColor);
        gc.setLineWidth(lineWidth);
        double midY = (pY + cY) / 2.0;
        gc.beginPath();
        gc.moveTo(pX, pY);
        gc.bezierCurveTo(pX, midY, cX, midY, cX, cY);
        gc.stroke();
    }

    private void drawNodeCard(GraphicsContext gc, TreeNode node) {
        double x = node.worldX;
        double y = node.worldY;
        double w = node.cardW;
        double h = node.cardH;

        Color fill = resolveFillColor(node);
        Color border = resolveBorderColor(node);
        double borderWidth = resolveBorderWidth(node);

        // Card fill
        gc.setFill(fill);
        gc.fillRoundRect(x, y, w, h, 8, 8);

        // Left / right branch accent bar along top edge
        if (node.branchSide != BranchSide.ROOT) {
            gc.setFill(node.branchSide == BranchSide.LEFT ? BORDER_LEFT : BORDER_RIGHT);
            gc.fillRoundRect(x + 1, y + 1, w - 2, 3.0, 3, 3);
        }

        // Card border
        gc.setStroke(border);
        gc.setLineWidth(borderWidth);
        gc.strokeRoundRect(x + 0.5, y + 0.5, w - 1.0, h - 1.0, 8, 8);

        // Extra crisp highlight ring for the exact current event or active collapsed ancestor
        if (node.state == NodeState.CURRENT_SPLIT || node.state == NodeState.CURRENT_MERGE || node.containsActiveEvent) {
            gc.setStroke(node.state == NodeState.CURRENT_MERGE ? BORDER_MERGE : BORDER_ACTIVE);
            gc.setLineWidth(2.0);
            gc.strokeRoundRect(x - 2.0, y - 2.0, w + 4.0, h + 4.0, 10, 10);
        } else if (node == inspectedNode) {
            gc.setStroke(Color.web("#93C5FD"));
            gc.setLineWidth(1.5);
            gc.strokeRoundRect(x - 1.5, y - 1.5, w + 3.0, h + 3.0, 9, 9);
        }

        boolean detailed = (scaleMode == ScaleMode.DETAILED);
        boolean compact = (scaleMode == ScaleMode.COMPACT);

        // Row 1: Range header + branch indicator + collapse toggle
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setTextBaseline(VPos.TOP);
        gc.setFont(detailed ? FONT_TITLE : FONT_TITLE_SMALL);
        gc.setFill(TEXT_MAIN);
        String headerText = node.rangeText();
        if (!detailed && !node.leaf) {
            headerText += " (" + node.length() + ")";
        }
        gc.fillText(headerText, x + 8, y + 7);

        // Sequential fallback indicator pill (Parallel mode, length <= threshold)
        if (node.sequentialFallback && detailed) {
            double badgeW = 30;
            double badgeX = node.toggleX - badgeW - 4;
            gc.setFill(Color.web("#2E2448"));
            gc.fillRoundRect(badgeX, y + 6, badgeW, 14, 4, 4);
            gc.setStroke(BADGE_FALLBACK);
            gc.setLineWidth(0.9);
            gc.strokeRoundRect(badgeX, y + 6, badgeW, 14, 4, 4);
            gc.setFont(FONT_BADGE);
            gc.setFill(BADGE_FALLBACK);
            gc.setTextAlign(TextAlignment.CENTER);
            gc.setTextBaseline(VPos.CENTER);
            gc.fillText("SEQ", badgeX + badgeW / 2.0, y + 13);
        }

        // Collapse/expand toggle button on internal nodes
        if (!node.leaf) {
            gc.setFill(TOGGLE_BG);
            gc.fillRoundRect(node.toggleX, node.toggleY, node.toggleW, node.toggleH, 4, 4);
            gc.setStroke(BORDER_WAITING);
            gc.setLineWidth(1.0);
            gc.strokeRoundRect(node.toggleX, node.toggleY, node.toggleW, node.toggleH, 4, 4);
            gc.setFont(FONT_BADGE);
            gc.setFill(TEXT_MAIN);
            gc.setTextAlign(TextAlignment.CENTER);
            gc.setTextBaseline(VPos.CENTER);
            gc.fillText(node.collapsed ? "+" : "-", node.toggleX + node.toggleW / 2.0, node.toggleY + node.toggleH / 2.0);
        }

        // Row 2: Subarray contents or collapsed info
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setTextBaseline(VPos.TOP);
        gc.setFont(detailed ? FONT_BODY : FONT_BODY_SMALL);

        double row2Y = detailed ? (y + 27) : (compact ? y + 24 : y + 22);
        if (node.collapsed) {
            gc.setFill(node.containsActiveEvent ? BORDER_MERGE : TEXT_SECONDARY);
            String collapsedLine = node.containsActiveEvent
                    ? node.collapsedActiveSummary
                    : "+" + node.descendantCount + " nodes hidden";
            gc.fillText(truncateText(collapsedLine, detailed ? 22 : 16), x + 8, row2Y);
        } else if (node.leaf) {
            gc.setFill(TEXT_MAIN);
            String leafVal = VisualizationEvent.formatIntSlice(node.displaySnapshot, 1);
            gc.fillText(detailed ? leafVal + " (base case)" : leafVal + " base", x + 8, row2Y);
        } else if (node.snapshotUnavailableFallback) {
            gc.setFill(BADGE_FALLBACK);
            gc.fillText(detailed ? "Local fallback buffer" : "Local buffer", x + 8, row2Y);
        } else {
            gc.setFill(TEXT_MAIN);
            int maxItems = detailed ? 6 : (compact ? 4 : 3);
            String sliceText = VisualizationEvent.formatIntSlice(node.displaySnapshot, maxItems);
            gc.fillText(truncateText(sliceText, detailed ? 23 : (compact ? 17 : 14)), x + 8, row2Y);
        }

        // Row 3: State label + actual worker thread
        double row3Y = detailed ? (y + 49) : (compact ? y + 43 : y + 38);
        gc.setFont(FONT_BADGE);
        gc.setFill(resolveStateTextColor(node));
        String stateText = formatStateName(node.state);
        if (node.concurrentSiblingHighlight && node.state == NodeState.PROCESSING) {
            stateText = "Parallel Active";
        } else if (node.sequentialFallback && !detailed) {
            stateText = stateText + " (Seq)";
        }
        gc.fillText(truncateText(stateText, detailed ? 22 : 15), x + 8, row3Y);

        if (detailed && node.displayThreadName != null && !node.displayThreadName.isEmpty()) {
            gc.setFont(FONT_BODY_SMALL);
            gc.setFill(TEXT_SECONDARY);
            gc.fillText(truncateText(compactThreadName(node.displayThreadName), 24), x + 8, y + 64);
        } else if (compact && node.displayThreadName != null && !node.displayThreadName.isEmpty()) {
            gc.setFont(FONT_BODY_SMALL);
            gc.setFill(TEXT_SECONDARY);
            gc.fillText(truncateText(compactThreadName(node.displayThreadName), 17), x + 8, y + 54);
        }
    }

    private Color resolveFillColor(TreeNode node) {
        if (node.containsActiveEvent) {
            return CARD_MERGE_BG;
        }
        return switch (node.state) {
            case CURRENT_MERGE -> CARD_MERGE_BG;
            case CURRENT_SPLIT, PROCESSING -> switch (node.branchSide) {
                case LEFT -> CARD_PROCESSING_LEFT_BG;
                case RIGHT -> CARD_PROCESSING_RIGHT_BG;
                case ROOT -> CARD_PROCESSING_ROOT_BG;
            };
            case COMPLETED -> CARD_COMPLETED_BG;
            case BASE_CASE -> CARD_BASE_CASE_BG;
            case WAITING -> node.containsProcessingDescendant ? CARD_PROCESSING_ROOT_BG : CARD_WAITING_BG;
        };
    }

    private Color resolveBorderColor(TreeNode node) {
        if (node.containsActiveEvent) {
            return BORDER_MERGE;
        }
        if (node.concurrentSiblingHighlight) {
            return node.branchSide == BranchSide.LEFT ? BORDER_LEFT : BORDER_RIGHT;
        }
        return switch (node.state) {
            case CURRENT_MERGE -> BORDER_MERGE;
            case CURRENT_SPLIT, PROCESSING -> switch (node.branchSide) {
                case LEFT -> BORDER_LEFT;
                case RIGHT -> BORDER_RIGHT;
                case ROOT -> BORDER_LEFT;
            };
            case COMPLETED -> BORDER_COMPLETED;
            case BASE_CASE -> node.branchSide == BranchSide.LEFT ? BORDER_LEFT : BORDER_RIGHT;
            case WAITING -> node.sequentialFallback ? BADGE_FALLBACK : BORDER_WAITING;
        };
    }

    private double resolveBorderWidth(TreeNode node) {
        if (node.state == NodeState.CURRENT_SPLIT
                || node.state == NodeState.CURRENT_MERGE
                || node.concurrentSiblingHighlight
                || node.containsActiveEvent) {
            return 2.0;
        }
        return 1.2;
    }

    private Color resolveStateTextColor(TreeNode node) {
        if (node.containsActiveEvent) {
            return BORDER_MERGE;
        }
        return switch (node.state) {
            case CURRENT_MERGE -> BORDER_MERGE;
            case CURRENT_SPLIT, PROCESSING -> node.branchSide == BranchSide.RIGHT ? BORDER_RIGHT : BORDER_LEFT;
            case COMPLETED -> BORDER_COMPLETED;
            case BASE_CASE -> Color.web("#CBD5E1");
            case WAITING -> TEXT_SECONDARY;
        };
    }

    public static String formatStateName(NodeState state) {
        return switch (state) {
            case WAITING -> "Waiting";
            case CURRENT_SPLIT -> "Splitting";
            case PROCESSING -> "Processing";
            case CURRENT_MERGE -> "Merging";
            case COMPLETED -> "Completed";
            case BASE_CASE -> "Base Case";
        };
    }

    private static String compactThreadName(String full) {
        if (full == null) {
            return "";
        }
        if (full.startsWith("ForkJoinPool-")) {
            return full.replace("ForkJoinPool-", "FJP-");
        }
        return full;
    }

    private static String truncateText(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) {
            return text == null ? "" : text;
        }
        return text.substring(0, Math.max(1, maxChars - 3)) + "...";
    }
}
