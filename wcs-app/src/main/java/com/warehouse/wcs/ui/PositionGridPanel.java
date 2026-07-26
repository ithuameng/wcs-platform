package com.warehouse.wcs.ui;

import com.warehouse.wcs.model.AisleDockConfig;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.config.AisleDockConfigService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.*;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.StrokeLineCap;

import javafx.util.Duration;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 库位网格可视化面板（巷道×排×列 三维网格视图）
 * <p>
 * 职责：
 *   - 网格区域构建（层选择器、图例、ScrollPane + GridPane）
 *   - 鼠标拖动平移
 *   - 单元格渲染（状态着色、区域左侧色条、悬停高亮、选中发光）
 *   - 单元格选中回调、右键菜单
 */
public class PositionGridPanel {

    // ── 层选择器状态 ──
    private int gridLayer = 1;
    private ToggleGroup gridLayerGroup;

    // ── 网格组件 ──
    private final VBox gridArea;
    private ScrollPane gridScrollPane;
    private GridPane gridGrid;
    private Position selectedGridPos;
    private StackPane selectedGridCell;
    private final Map<String, StackPane> gridCellMap = new HashMap<>();
    private final Map<StackPane, String> cellBaseStyleMap = new HashMap<>();

    // ── 鼠标拖动平移 ──
    private double dragStartX, dragStartY, dragStartH, dragStartV;

    // ── 回调 ──
    private final Consumer<Position> onCellSelected;
    private final Function<Position, ContextMenu> contextMenuFactory;
    private final Consumer<String> onCopy;
    private final Consumer<Integer> onLayerChanged;

    // ── 接驳位配置服务（可为null，独立测试模式下不可用） ──
    private final AisleDockConfigService aisleDockConfigService;

    // ── 搜索高亮 ──
    private String searchKeyword = "";
    private final Map<StackPane, Timeline> searchPulses = new HashMap<>();

    // ── 单元格尺寸 ──
    private static final double CELL_W = 28;
    private static final double CELL_H = 24;

    // ── 增量渲染 ──
    private final Map<String, Integer> lastStateHashes = new HashMap<>();
    private int lastRenderedLayer = -1;

    // ── 锁定闪烁 ──
    private final Map<StackPane, Timeline> lockPulses = new HashMap<>();

    // ── 任务路径连线（搜索任务号时绘制）──
    private final TaskPlanStore taskPlanStore;
    private StackPane gridContainer;          // 叠加容器：网格 + 连线层
    private Pane lineOverlay;                 // 透明连线覆盖层（不可交互）
    private String highlightTaskNo = null;    // 当前高亮路径对应的任务号（搜索模式，全程显示）
    private boolean autoPathEnabled = false;   // 自动连线开关：开启时绘制所有活跃任务的执行中步骤
    private final List<Timeline> pathAnims = new ArrayList<>();  // 路径动画（流动/脉冲）
    private Timeline pathRefreshTimer;        // 任务状态轮询定时器
    private final Map<String, Integer> posLayerMap = new HashMap<>(); // positionCode → layerNo（跨层角标用）
    private final List<ToggleButton> layerButtons = new ArrayList<>(); // 层选择器按钮引用（联动高亮用）


    // ==================== 网格样式常量 ====================

    private static final String GRID_CELL_BORDER = "-fx-border-color: #30363d; -fx-border-width: 0.5; ";
    private static final String EMPTY_CELL_STYLE = "-fx-background-radius: 3; " + GRID_CELL_BORDER;

    private static final String COL_HDR_STYLE = "-fx-text-fill: #e6edf3; -fx-font-size: 10px; -fx-font-weight: bold; "
            + "-fx-font-family: 'Consolas', monospace; -fx-min-width: 28; -fx-min-height: 24; "
            + "-fx-alignment: center; "
            + "-fx-background-color: linear-gradient(to bottom, #2d333b, #21262d); "
            + "-fx-border-color: #161b22; -fx-border-width: 0 0 2 0;"
            + "-fx-background-radius: 0;";

    private static final String ROW_HDR_STYLE = "-fx-text-fill: #b0b8c4; -fx-font-size: 10px; -fx-font-weight: bold; "
            + "-fx-font-family: 'Consolas', monospace; -fx-min-width: 38; -fx-min-height: 24; "
            + "-fx-alignment: center; "
            + "-fx-background-color: linear-gradient(to right, #2d333b, #21262d); "
            + "-fx-border-color: #161b22; -fx-border-width: 0 1 0 0;"
            + "-fx-background-radius: 0;";

    private static final String CORRIDOR_STYLE = "-fx-text-fill: #a78bfa; -fx-font-size: 10px; -fx-font-weight: bold; "
            + "-fx-font-family: 'Consolas', monospace; -fx-min-height: 24; "
            + "-fx-alignment: center; -fx-padding: 3 0 3 0; "
            + "-fx-background-color: linear-gradient(to bottom, #1c2128, #161b22 50%, #1c2128); "
            + "-fx-border-color: #30363d; -fx-border-width: 1 0 1 0;"
            + "-fx-background-radius: 0;";

    private static final String CORNER_STYLE = "-fx-background-color: #21262d; "
            + "-fx-border-color: #30363d; -fx-border-width: 0 0.5 0.5 0.5;"
            + "-fx-background-radius: 0;";

    private static final String ROW_BG_EVEN = "-fx-background-color: #161b22; " + EMPTY_CELL_STYLE;
    private static final String ROW_BG_ODD = "-fx-background-color: #1c2128; " + EMPTY_CELL_STYLE;

    // ── 状态样式常量池 ──
    private static final String COMMON_CSS = "-fx-background-radius: 3; -fx-cursor: hand; " + GRID_CELL_BORDER;
    private static final String HOVER_BORDER_FMT = "-fx-border-color: %s; -fx-border-width: 1; ";
    private static final String SEL_GLOW = "-fx-effect: dropshadow(gaussian, #e2e8f0, 10, 0.6, 0, 0); "
            + "-fx-border-color: #e2e8f0; -fx-border-width: 1.5; ";

    private static final Map<PositionState, String[]> STATE_STYLES = new EnumMap<>(PositionState.class);
    private static final Map<ZoneType, String> ZONE_BORDERS = new EnumMap<>(ZoneType.class);
    private static final Map<PositionState, String> CELL_TEXT_STYLES = new EnumMap<>(PositionState.class);
    private static final Map<PositionState, String> HOVER_BORDERS = new EnumMap<>(PositionState.class);
    static {
        STATE_STYLES.put(PositionState.HAS_RACK_GOODS, new String[]{
            "#10b981", "linear-gradient(to bottom, #34d399 0%, #10b981 50%, #059669 100%)"});
        STATE_STYLES.put(PositionState.HAS_RACK, new String[]{
            "#6366f1", "linear-gradient(to bottom, #818cf8 0%, #6366f1 50%, #4f46e5 100%)"});
        STATE_STYLES.put(PositionState.LOCKED, new String[]{
            "#f59e0b", "linear-gradient(to bottom, #fbbf24 0%, #f59e0b 50%, #d97706 100%)"});
        STATE_STYLES.put(PositionState.FREE, new String[]{
            "#4b5563", "linear-gradient(to bottom, #6b7280 0%, #4b5563 50%, #374151 100%)"});

        ZONE_BORDERS.put(ZoneType.DOCK,
                "-fx-border-color: #30363d #30363d #30363d #a78bfa; -fx-border-width: 0.5 0.5 0.5 2;");
        ZONE_BORDERS.put(ZoneType.INBOUND_BUFFER,
                "-fx-border-color: #30363d #30363d #30363d #fb923c; -fx-border-width: 0.5 0.5 0.5 2;");
        ZONE_BORDERS.put(ZoneType.OUTBOUND_BUFFER,
                "-fx-border-color: #30363d #30363d #30363d #38bdf8; -fx-border-width: 0.5 0.5 0.5 2;");
        ZONE_BORDERS.put(ZoneType.OUTBOUND_RACK_BUFFER,
                "-fx-border-color: #30363d #30363d #30363d #e879f9; -fx-border-width: 0.5 0.5 0.5 2;");
        ZONE_BORDERS.put(ZoneType.STORAGE,
                "-fx-border-color: #30363d #30363d #30363d #4b5563; -fx-border-width: 0.5 0.5 0.5 2;");

        CELL_TEXT_STYLES.put(PositionState.FREE,
                "-fx-font-size: 9px; -fx-text-fill: #6b7280; -fx-font-weight: bold;");
        CELL_TEXT_STYLES.put(PositionState.HAS_RACK,
                "-fx-font-size: 8px; -fx-text-fill: #e0e7ff; -fx-font-weight: bold;");
        CELL_TEXT_STYLES.put(PositionState.HAS_RACK_GOODS,
                "-fx-font-size: 8px; -fx-text-fill: #d1fae5; -fx-font-weight: bold;");

        HOVER_BORDERS.put(PositionState.HAS_RACK_GOODS, "#34d399");
        HOVER_BORDERS.put(PositionState.HAS_RACK, "#818cf8");
        HOVER_BORDERS.put(PositionState.LOCKED, "#fbbf24");
        HOVER_BORDERS.put(PositionState.FREE, "#9ca3af");
    }

    private static final String LOCK_ICON_STYLE = "-fx-font-size: 9px; -fx-text-fill: #78350f;";
    private static final String DOT_STYLE = "-fx-font-size: 7px; -fx-text-fill: #34d399;";

    // ── DOCK 接驳位方向色条（底部色条，清晰直观）──
    private static final String DOCK_BAR_IN_STYLE = "-fx-background-color: #34d399;";
    private static final String DOCK_BAR_OUT_STYLE = "-fx-background-color: #60a5fa;";

    // ==================== 构造函数 ====================

    public PositionGridPanel(Consumer<Position> onCellSelected,
                             Function<Position, ContextMenu> contextMenuFactory,
                             Consumer<String> onCopy,
                             Consumer<Integer> onLayerChanged,
                             AisleDockConfigService aisleDockConfigService,
                             TaskPlanStore taskPlanStore) {
        this.onCellSelected = onCellSelected;
        this.contextMenuFactory = contextMenuFactory;
        this.onCopy = onCopy;
        this.onLayerChanged = onLayerChanged;
        this.aisleDockConfigService = aisleDockConfigService;
        this.taskPlanStore = taskPlanStore;
        this.gridArea = buildGridArea();
    }

    // ==================== 获取节点 ====================

    public VBox getNode() {
        return gridArea;
    }

    public int getGridLayer() {
        return gridLayer;
    }

    public Position getSelectedPosition() {
        return selectedGridPos;
    }

    // ==================== 网格区域构建 ====================

    private VBox buildGridArea() {
        VBox area = new VBox(0);

        // ── 工具栏：层选择器 + 图例 ──
        HBox gridToolbar = new HBox(10);
        gridToolbar.setAlignment(Pos.CENTER_LEFT);
        gridToolbar.setPadding(new Insets(4, 8, 4, 8));
        gridToolbar.setStyle("-fx-background-color: #1a1f2e; -fx-background-radius: 8 8 0 0; "
                + "-fx-border-color: #2a3550; -fx-border-width: 0 0 1 0;");

        Label layerLbl = new Label("层:");
        layerLbl.getStyleClass().add("form-label");
        gridLayerGroup = new ToggleGroup();
        HBox layerBtns = new HBox(2);
        layerBtns.setAlignment(Pos.CENTER_LEFT);

        String layerBaseStyle = "-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 3 12; "
                + "-fx-background-radius: 4; -fx-text-fill: #8899b4; "
                + "-fx-background-color: #222839; -fx-border-color: #2a3550; -fx-border-width: 1; -fx-cursor: hand;";
        String layerSelStyle = "-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 3 12; "
                + "-fx-background-radius: 4; -fx-text-fill: #fff; "
                + "-fx-background-color: #6366f1; -fx-border-color: #818cf8; -fx-border-width: 1; "
                + "-fx-effect: dropshadow(gaussian, #6366f1, 6, 0.35, 0, 0); -fx-cursor: hand;";

        for (int i = 1; i <= 4; i++) {
            ToggleButton btn = new ToggleButton(String.valueOf(i));
            btn.setToggleGroup(gridLayerGroup);
            btn.setStyle(layerBaseStyle);
            btn.setMinWidth(32);
            btn.setUserData(i);
            if (i == 1) {
                btn.setSelected(true);
                btn.setStyle(layerSelStyle);
            }
            btn.selectedProperty().addListener((obs, old, sel) ->
                    btn.setStyle(sel ? layerSelStyle : layerBaseStyle));
            btn.setOnAction(e -> {
                gridLayer = (int) btn.getUserData();
                if (onLayerChanged != null) onLayerChanged.accept(gridLayer);
            });
            layerButtons.add(btn);
            layerBtns.getChildren().add(btn);
        }

        Region toolbarSpacer = new Region();
        HBox.setHgrow(toolbarSpacer, Priority.ALWAYS);

        // 图例
        HBox legend = new HBox(10);
        legend.setAlignment(Pos.CENTER_RIGHT);
        legend.getChildren().addAll(
                legendItem("#10b981", "有货"),
                legendItem("#6366f1", "空架"),
                legendItem("#f59e0b", "锁定"),
                legendItem("#4b5563", "空闲")
        );

        gridToolbar.getChildren().addAll(layerLbl, layerBtns, toolbarSpacer, legend);

        // ── 网格 ScrollPane ──
        gridGrid = new GridPane();
        gridGrid.setHgap(3);
        gridGrid.setVgap(3);
        gridGrid.setPadding(new Insets(8));
        gridGrid.setStyle("-fx-background-color: #0d1117;");

        // ── 任务路径连线覆盖层（透明、不拦截鼠标，叠在网格之上）──
        lineOverlay = new Pane();
        lineOverlay.setMouseTransparent(true);
        lineOverlay.setPickOnBounds(false);

        // ScrollPane 内容改为 StackPane：网格 + 连线层 同原点叠放
        gridContainer = new StackPane(gridGrid, lineOverlay);
        StackPane.setAlignment(gridGrid, Pos.TOP_LEFT);
        StackPane.setAlignment(lineOverlay, Pos.TOP_LEFT);
        // 覆盖层尺寸跟随网格，保证坐标系统一
        lineOverlay.prefWidthProperty().bind(gridGrid.widthProperty());
        lineOverlay.prefHeightProperty().bind(gridGrid.heightProperty());
        lineOverlay.minWidthProperty().bind(gridGrid.widthProperty());
        lineOverlay.minHeightProperty().bind(gridGrid.heightProperty());

        gridScrollPane = new ScrollPane(gridContainer);
        gridScrollPane.setFitToWidth(false);
        gridScrollPane.setFitToHeight(false);
        gridScrollPane.getStyleClass().add("monitor-scroll");
        gridScrollPane.setStyle("-fx-background-color: #0d1117; "
                + "-fx-border-color: #2a3550; -fx-border-width: 1; "
                + "-fx-background-radius: 0 0 8 8; -fx-border-radius: 0 0 8 8;");
        VBox.setVgrow(gridScrollPane, Priority.ALWAYS);

        // 鼠标拖动平移
        gridScrollPane.setCursor(javafx.scene.Cursor.HAND);
        gridGrid.setCursor(javafx.scene.Cursor.HAND);
        gridScrollPane.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            dragStartX = e.getX();
            dragStartY = e.getY();
            dragStartH = gridScrollPane.getHvalue();
            dragStartV = gridScrollPane.getVvalue();
            gridScrollPane.setCursor(javafx.scene.Cursor.CLOSED_HAND);
            gridGrid.setCursor(javafx.scene.Cursor.CLOSED_HAND);
        });
        gridScrollPane.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, e -> {
            double dx = e.getX() - dragStartX;
            double dy = e.getY() - dragStartY;
            double cw = gridGrid.getWidth();
            double vw = gridScrollPane.getViewportBounds().getWidth();
            double ch = gridGrid.getHeight();
            double vh = gridScrollPane.getViewportBounds().getHeight();
            if (cw > vw) {
                gridScrollPane.setHvalue(clamp(dragStartH - dx / (cw - vw)));
            }
            if (ch > vh) {
                gridScrollPane.setVvalue(clamp(dragStartV - dy / (ch - vh)));
            }
        });
        gridScrollPane.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
            gridScrollPane.setCursor(javafx.scene.Cursor.HAND);
            gridGrid.setCursor(javafx.scene.Cursor.HAND);
        });

        // Ctrl+C 复制
        gridScrollPane.setOnKeyPressed(event -> {
            if (event.isControlDown() && event.getCode() == javafx.scene.input.KeyCode.C) {
                if (selectedGridPos != null) {
                    onCopy.accept(selectedGridPos.getPositionCode());
                }
                event.consume();
            }
        });

        area.getChildren().addAll(gridToolbar, gridScrollPane);
        return area;
    }

    /** 图例项 */
    private static Label legendItem(String color, String text) {
        Region swatch = new Region();
        swatch.setPrefSize(10, 10);
        swatch.setMinSize(10, 10);
        swatch.setMaxSize(10, 10);
        swatch.setStyle("-fx-background-color: " + color + "; -fx-background-radius: 3; "
                + "-fx-border-color: rgba(255,255,255,0.15); -fx-border-width: 0.5;");
        Label txt = new Label(text);
        txt.setStyle("-fx-text-fill: #8b949e; -fx-font-size: 10px;");
        HBox item = new HBox(4);
        item.setAlignment(Pos.CENTER_LEFT);
        item.getChildren().addAll(swatch, txt);
        Label wrapper = new Label();
        wrapper.setGraphic(item);
        return wrapper;
    }

    private static double clamp(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    // ==================== 网格渲染 ====================

    /**
     * 渲染网格：按巷道分组，垂直堆叠展示。
     * 由 PositionManagePanel 在数据刷新或层切换时调用。
     * 同层刷新走增量路径（仅更新变化单元格），切层/缩放时全量重建。
     */
    public void render(Collection<Position> allPositions) {

        // ── 构建全量位置→层级映射（供层按钮联动高亮使用）──
        for (Position p : allPositions) {
            if (p.getLayerNo() != null && p.getPositionCode() != null) {
                posLayerMap.put(p.getPositionCode(), p.getLayerNo());
            }
        }

        // ── 按巷道分组 ──
        Map<String, Map<Integer, Map<Integer, Position>>> aisleData = new LinkedHashMap<>();
        Map<String, Set<Integer>> aisleRows = new LinkedHashMap<>();
        Set<Integer> allCols = new TreeSet<>();

        for (Position p : allPositions) {
            if (p.getLayerNo() != null && p.getLayerNo() == gridLayer) {
                String a = p.getAisleCode() != null ? p.getAisleCode() : "-";
                int r = p.getRowNo() != null ? p.getRowNo() : 0;
                int c = p.getColumnNo() != null ? p.getColumnNo() : 0;
                aisleData.computeIfAbsent(a, k -> new TreeMap<>())
                        .computeIfAbsent(r, k -> new TreeMap<>())
                        .put(c, p);
                aisleRows.computeIfAbsent(a, k -> new TreeSet<>()).add(r);
                allCols.add(c);
            }
        }

        if (aisleData.isEmpty()) {
            gridGrid.getChildren().clear();
            gridCellMap.clear();
            cellBaseStyleMap.clear();
            stopAllPulses();
            lastStateHashes.clear();
            Label emptyLbl = new Label("该层无库位数据");
            emptyLbl.setStyle("-fx-text-fill: #8b949e; -fx-font-size: 12px; -fx-padding: 20;");
            gridGrid.add(emptyLbl, 0, 0);
            scheduleDrawPath();
            return;
        }

        // ── 增量路径：同层刷新，仅更新变化单元格 ──
        if (lastRenderedLayer == gridLayer && !gridCellMap.isEmpty()
                && !lastStateHashes.isEmpty()) {
            doIncrementalUpdate(allPositions);
            return;
        }

        // ── 全量重建 ──
        gridGrid.getChildren().clear();
        gridCellMap.clear();
        cellBaseStyleMap.clear();
        stopAllPulses();
        lastStateHashes.clear();

        List<String> aisleOrder = new ArrayList<>(aisleData.keySet());
        Collections.sort(aisleOrder);

        Map<Integer, Integer> colMap = new LinkedHashMap<>();
        int colCount = 0;
        for (int c : allCols) {
            colCount++;
            colMap.put(c, colCount);
        }

        int gridRow = 0;

        // ── 全局列头行 ──
        {
            StackPane corner = new StackPane();
            corner.setPrefSize(38, 24);
            corner.setMinSize(38, 24);
            corner.setStyle(CORNER_STYLE);
            gridGrid.add(corner, 0, gridRow);

            for (Map.Entry<Integer, Integer> entry : colMap.entrySet()) {
                int colNo = entry.getKey();
                int gc = entry.getValue();
                Label colHdr = new Label(String.valueOf(colNo));
                colHdr.setStyle(COL_HDR_STYLE);
                gridGrid.add(colHdr, gc, gridRow);
            }
            gridRow++;
        }

        // ── 巷道渲染 ──
        for (String aisle : aisleOrder) {
            Set<Integer> rows = aisleRows.get(aisle);
            Map<Integer, Map<Integer, Position>> rowData = aisleData.get(aisle);
            List<Integer> rowList = new ArrayList<>(rows);

            for (int ri = 0; ri < rowList.size(); ri++) {
                int rowNo = rowList.get(ri);
                Map<Integer, Position> colPos = rowData != null ? rowData.get(rowNo) : null;

                Label rowHdr = new Label("排" + rowNo);
                rowHdr.setStyle(ROW_HDR_STYLE);
                gridGrid.add(rowHdr, 0, gridRow);

                for (Map.Entry<Integer, Integer> entry : colMap.entrySet()) {
                    int colNo = entry.getKey();
                    int gc = entry.getValue();
                    Position p = colPos != null ? colPos.get(colNo) : null;

                    StackPane cell = new StackPane();
                    cell.setPrefSize(CELL_W, CELL_H);
                    cell.setMinSize(CELL_W, CELL_H);

                    if (p == null) {
                        cell.setStyle((rowNo % 2 == 0) ? ROW_BG_EVEN : ROW_BG_ODD);
                    } else {
                        renderPositionCell(cell, p);
                        gridCellMap.put(p.getPositionCode(), cell);
                        lastStateHashes.put(p.getPositionCode(), hashPosition(p));
                    }
                    gridGrid.add(cell, gc, gridRow);
                }
                gridRow++;

                if (ri < rowList.size() - 1) {
                    Label aisleLbl = new Label("\u2500\u2500 " + aisle + " \u2500\u2500");
                    aisleLbl.setStyle(CORRIDOR_STYLE);
                    aisleLbl.setMaxWidth(Double.MAX_VALUE);
                    gridGrid.add(aisleLbl, 0, gridRow);
                    if (colCount > 0) {
                        GridPane.setColumnSpan(aisleLbl, colCount + 1);
                    }
                    gridRow++;
                }
            }
        }

        // 恢复选中态
        if (selectedGridPos != null) {
            StackPane prev = gridCellMap.get(selectedGridPos.getPositionCode());
            if (prev != null) {
                String base = cellBaseStyleMap.get(prev);
                if (base != null) {
                    selectGridCell(selectedGridPos, prev,
                            base + "-fx-effect: dropshadow(gaussian, #fff, 8, 0.6, 0, 0);");
                }
            }
        }

        lastRenderedLayer = gridLayer;
        scheduleDrawPath();
    }

    // ==================== 单元格渲染 ====================

    private void renderPositionCell(StackPane cell, Position p) {
        String[] styles = STATE_STYLES.getOrDefault(p.getState(), STATE_STYLES.get(PositionState.FREE));
        String baseColor = styles[0];
        String gradient = styles[1];

        String border = ZONE_BORDERS.getOrDefault(p.getZoneType(), "");

        // ── 搜索高亮：青色发光边框，避免和锁定（琥珀色）混淆 ──
        boolean matchSearch = !searchKeyword.isEmpty()
                && (matchesKeyword(p.getPositionCode()) || matchesKeyword(p.getAisleCode())
                    || matchesKeyword(p.getPalletCode()) || matchesKeyword(p.getLockedByTask()));
        String searchGlow = matchSearch
                ? "-fx-border-color: #22d3ee; -fx-border-width: 2.5; "
                + "-fx-effect: dropshadow(gaussian, #22d3ee, 12, 0.70, 0, 0); "
                : "";

        String baseStyle = "-fx-background-color: rgba(0,0,0,0.20), " + gradient + "; "
                + "-fx-background-insets: 0 0 1 0, 0; "
                + "-fx-background-radius: 3, 3; "
                + COMMON_CSS + border + searchGlow;

        String hoverBorderColor = HOVER_BORDERS.getOrDefault(p.getState(), "#9ca3af");
        String hoverStyle = "-fx-background-color: rgba(0,0,0,0.20), " + gradient + "; "
                + "-fx-background-insets: 0 0 1 0, 0; "
                + "-fx-background-radius: 3, 3; "
                + COMMON_CSS
                + String.format(HOVER_BORDER_FMT, hoverBorderColor)
                + searchGlow;

        String selGlowStyle = "-fx-background-color: " + baseColor + "; "
                + COMMON_CSS + SEL_GLOW + searchGlow;

        cell.setStyle(baseStyle);
        cellBaseStyleMap.put(cell, baseStyle);

        // 状态文字
        PositionState state = p.getState();
        String textStyle = CELL_TEXT_STYLES.get(state);
        if (state == PositionState.LOCKED) {
            Label lockIcon = new Label("\uD83D\uDD12");
            lockIcon.setStyle(LOCK_ICON_STYLE);
            cell.getChildren().add(lockIcon);
            startLockPulse(cell);
        } else {
            String labelText;
            switch (state) {
                case HAS_RACK:       labelText = "空"; break;
                case HAS_RACK_GOODS: labelText = "货"; break;
                default:             labelText = "·"; break;
            }
            Label statusLbl = new Label(labelText);
            statusLbl.setStyle(textStyle);
            cell.getChildren().add(statusLbl);

            if (state == PositionState.HAS_RACK_GOODS && p.getPalletCode() != null) {
                Label dot = new Label("\u25CF");
                dot.setStyle(DOT_STYLE);
                StackPane.setAlignment(dot, Pos.BOTTOM_CENTER);
                StackPane.setMargin(dot, new Insets(0, 0, 2, 0));
                cell.getChildren().add(dot);
            }
        }

        // DOCK 接驳位方向色条（底部色条替代三角箭头，直观清晰）
        if (p.getZoneType() == ZoneType.DOCK && p.getState() == PositionState.FREE
                && aisleDockConfigService != null) {
            AisleDockConfig dockCfg = aisleDockConfigService.getByAisle(p.getAisleCode());
            boolean isIn = dockCfg.isInboundActive() && dockCfg.getInboundDockCodes().contains(p.getPositionCode());
            boolean isOut = dockCfg.isOutboundActive() && dockCfg.getOutboundDockCodes().contains(p.getPositionCode());

            if (isIn && isOut) {
                HBox barBox = new HBox();
                barBox.setMaxHeight(3);
                Region inBar = new Region();
                inBar.setStyle(DOCK_BAR_IN_STYLE);
                inBar.setPrefSize(CELL_W / 2, 3);
                inBar.setMaxSize(CELL_W / 2, 3);
                Region outBar = new Region();
                outBar.setStyle(DOCK_BAR_OUT_STYLE);
                outBar.setPrefSize(CELL_W / 2, 3);
                outBar.setMaxSize(CELL_W / 2, 3);
                barBox.getChildren().addAll(inBar, outBar);
                StackPane.setAlignment(barBox, Pos.BOTTOM_CENTER);
                cell.getChildren().add(barBox);
            } else if (isIn) {
                Region bar = new Region();
                bar.setStyle(DOCK_BAR_IN_STYLE);
                bar.setPrefSize(CELL_W, 3);
                bar.setMaxSize(CELL_W, 3);
                StackPane.setAlignment(bar, Pos.BOTTOM_CENTER);
                cell.getChildren().add(bar);
            } else if (isOut) {
                Region bar = new Region();
                bar.setStyle(DOCK_BAR_OUT_STYLE);
                bar.setPrefSize(CELL_W, 3);
                bar.setMaxSize(CELL_W, 3);
                StackPane.setAlignment(bar, Pos.BOTTOM_CENTER);
                cell.getChildren().add(bar);
            }
        }

        // 悬停高亮
        cell.setUserData(p);
        cell.setOnMouseEntered(e -> {
            if (p != selectedGridPos) cell.setStyle(hoverStyle);
        });
        cell.setOnMouseExited(e -> {
            if (p == selectedGridPos) {
                cell.setStyle(selGlowStyle);
            } else {
                cell.setStyle(baseStyle);
            }
        });

        // 左右键：选中 + 右键菜单
        cell.setOnMousePressed(e -> {
            if (e.isSecondaryButtonDown()) {
                selectGridCell(p, cell, selGlowStyle);
                onCellSelected.accept(p);
                ContextMenu menu = contextMenuFactory.apply(p);
                if (menu != null) {
                    menu.show(cell, e.getScreenX(), e.getScreenY());
                }
                return;
            }
            if (e.isPrimaryButtonDown()) {
                selectGridCell(p, cell, selGlowStyle);
                onCellSelected.accept(p);
                gridScrollPane.requestFocus();
            }
        });

        // 搜索匹配的单元格开呼吸动画
        if (matchSearch) startSearchPulse(cell);
    }

    /** 选中网格单元格 */
    private void selectGridCell(Position p, StackPane cell, String selGlowStyle) {
        if (selectedGridCell != null && selectedGridCell != cell) {
            String oldBase = cellBaseStyleMap.get(selectedGridCell);
            if (oldBase != null) selectedGridCell.setStyle(oldBase);
        }
        cell.setStyle(selGlowStyle);
        selectedGridPos = p;
        selectedGridCell = cell;
    }

    // ==================== 增量渲染 ====================

    private int hashPosition(Position p) {
        int hash = java.util.Objects.hash(p.getState(), p.getPalletCode(), p.getZoneType());
        if (p.getZoneType() == ZoneType.DOCK && aisleDockConfigService != null) {
            AisleDockConfig dockCfg = aisleDockConfigService.getByAisle(p.getAisleCode());
            boolean isIn = dockCfg.isInboundActive() && dockCfg.getInboundDockCodes().contains(p.getPositionCode());
            boolean isOut = dockCfg.isOutboundActive() && dockCfg.getOutboundDockCodes().contains(p.getPositionCode());
            hash = java.util.Objects.hash(hash, isIn, isOut);
        }
        return hash;
    }

    private void doIncrementalUpdate(Collection<Position> allPositions) {
        // 收集当前层库位编码
        Set<String> currentCodes = new HashSet<>();
        for (Position p : allPositions) {
            if (p.getLayerNo() != null && p.getLayerNo() == gridLayer) {
                currentCodes.add(p.getPositionCode());
            }
        }
        // 移除不再存在的库位
        Iterator<Map.Entry<String, StackPane>> iter = gridCellMap.entrySet().iterator();
        while (iter.hasNext()) {
            Map.Entry<String, StackPane> entry = iter.next();
            String code = entry.getKey();
            if (!currentCodes.contains(code)) {
                StackPane cell = entry.getValue();
                cell.getChildren().clear();
                cell.setStyle(EMPTY_CELL_STYLE);
                cell.setUserData(null);
                stopLockPulse(cell);
                stopSearchPulse(cell);
                cellBaseStyleMap.remove(cell);
                iter.remove();
                lastStateHashes.remove(code);
            }
        }
        // 更新变化的库位
        for (Position p : allPositions) {
            if (p.getLayerNo() == null || p.getLayerNo() != gridLayer) continue;
            StackPane cell = gridCellMap.get(p.getPositionCode());
            int newHash = hashPosition(p);
            int oldHash = lastStateHashes.getOrDefault(p.getPositionCode(), -1);
            if (cell != null && newHash != oldHash) {
                stopLockPulse(cell);
                stopSearchPulse(cell);
                cell.getChildren().clear();
                renderPositionCell(cell, p);
                lastStateHashes.put(p.getPositionCode(), newHash);
            }
        }
        // 恢复选中态
        if (selectedGridPos != null) {
            StackPane prev = gridCellMap.get(selectedGridPos.getPositionCode());
            if (prev != null) {
                String base = cellBaseStyleMap.get(prev);
                if (base != null) {
                    selectGridCell(selectedGridPos, prev,
                            base + "-fx-effect: dropshadow(gaussian, #fff, 8, 0.6, 0, 0);");
                }
            }
        }
    }

    // ==================== 搜索辅助 ====================

    private boolean matchesKeyword(String text) {
        if (text == null || searchKeyword.isEmpty()) return false;
        return text.toLowerCase().contains(searchKeyword.toLowerCase());
    }

    /** 设置搜索关键字（外部调用，触发下次渲染时高亮）。
     *  关键字变化时强制全量重建（跳过增量路径），确保高亮正确覆盖。 */
    public void setSearchKeyword(String keyword) {
        String newKw = (keyword != null) ? keyword.trim() : "";
        if (!newKw.equals(this.searchKeyword)) {
            this.searchKeyword = newKw;
            this.lastRenderedLayer = -1; // 强制全量重建
        }
    }

    /** 强制下次 render() 全量重建（如接驳位配置变更后调用） */
    public void forceReload() {
        this.lastRenderedLayer = -1;
    }

    // ==================== 锁定闪烁动画 ====================

    private void startLockPulse(StackPane cell) {
        Timeline pulse = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(cell.opacityProperty(), 1.0)),
                new KeyFrame(Duration.millis(800),
                        new KeyValue(cell.opacityProperty(), 0.5)),
                new KeyFrame(Duration.millis(1600),
                        new KeyValue(cell.opacityProperty(), 1.0))
        );
        pulse.setCycleCount(Timeline.INDEFINITE);
        pulse.play();
        lockPulses.put(cell, pulse);
    }

    private void stopLockPulse(StackPane cell) {
        Timeline pulse = lockPulses.remove(cell);
        if (pulse != null) {
            pulse.stop();
            cell.setOpacity(1.0);
        }
    }

    // ==================== 搜索高亮呼吸动画 ====================

    private void startSearchPulse(StackPane cell) {
        Timeline pulse = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(cell.opacityProperty(), 1.0)),
                new KeyFrame(Duration.millis(600),
                        new KeyValue(cell.opacityProperty(), 0.45)),
                new KeyFrame(Duration.millis(1200),
                        new KeyValue(cell.opacityProperty(), 1.0))
        );
        pulse.setCycleCount(Timeline.INDEFINITE);
        pulse.play();
        searchPulses.put(cell, pulse);
    }

    private void stopSearchPulse(StackPane cell) {
        Timeline pulse = searchPulses.remove(cell);
        if (pulse != null) {
            pulse.stop();
            cell.setOpacity(1.0);
        }
    }

    // ==================== 动画清理 ====================

    private void stopAllPulses() {
        for (Timeline t : lockPulses.values()) t.stop();
        for (Timeline t : searchPulses.values()) t.stop();
        lockPulses.clear();
        searchPulses.clear();
        stopPathAnimations();
        if (lineOverlay != null) lineOverlay.getChildren().clear();
    }

    // ==================== 任务路径连线（搜索任务号时绘制）====================

    /**
     * 设置需要高亮路径的任务号。为 null / 空时清除连线。
     * 外部（PositionManagePanel 搜索框）在识别到任务号时调用。
     */
    public void setTaskPath(String taskNo) {
        this.highlightTaskNo = (taskNo != null && !taskNo.trim().isEmpty()) ? taskNo.trim() : null;
        scheduleDrawPath();
        updatePathRefreshTimer();
    }

    /** 设置/取消自动连线：开启时每秒刷新，绘制所有活跃任务「执行中」步骤的连线 */
    public void setAutoPathEnabled(boolean enabled) {
        this.autoPathEnabled = enabled;
        scheduleDrawPath();
        updatePathRefreshTimer();
    }

    public boolean isAutoPathEnabled() {
        return autoPathEnabled;
    }

    /** 启动/停止任务状态轮询：搜索模式或自动连线模式存在时每秒刷新一次 */
    private void updatePathRefreshTimer() {
        if (pathRefreshTimer != null) {
            pathRefreshTimer.stop();
            pathRefreshTimer = null;
        }
        if (taskPlanStore == null) return;
        if (highlightTaskNo == null && !autoPathEnabled) return;

        pathRefreshTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> scheduleDrawPath()));
        pathRefreshTimer.setCycleCount(Timeline.INDEFINITE);
        pathRefreshTimer.play();
    }

    /** 在布局完成后的下一帧绘制。网格布局固定不变，无需强制 layout。 */
    private void scheduleDrawPath() {
        Platform.runLater(this::drawTaskPath);
    }

    /** 绘制位置流向连线。三种模式：搜索单任务全程 / 自动连线（仅执行中步骤）/ 无 */
    private void drawTaskPath() {
        if (lineOverlay == null) return;
        lineOverlay.getChildren().clear();
        stopPathAnimations();

        // 模式1：搜索单任务（优先，全程显示）
        if (highlightTaskNo != null && taskPlanStore != null) {
            drawSinglePlanPath(highlightTaskNo);
            return;
        }
        // 模式2：自动连线（所有活跃任务的「执行中」步骤，按 AGV 类型着色）
        if (autoPathEnabled && taskPlanStore != null) {
            drawAutoPaths();
            return;
        }
        // 模式3：无任何连线
        updateLayerButtonHighlights(Collections.emptySet());
    }

    /** 搜索模式：绘制单个任务的完整路径（沿用原逻辑，全程 + 状态分级） */
    private void drawSinglePlanPath(String taskNo) {
        TaskPlan plan = taskPlanStore.getPlan(taskNo);
        if (plan == null || !isPlanActive(plan)) {
            updateLayerButtonHighlights(Collections.emptySet());
            return;
        }

        List<TaskStep> steps = plan.getAllSteps();
        if (steps.isEmpty()) return;

        // 收集所有涉及点位（用于节点标记）和涉及层级
        Set<String> involved = new LinkedHashSet<>();
        Set<Integer> involvedLayers = new TreeSet<>();
        for (TaskStep step : steps) {
            if (step.getFromPosition() != null) {
                involved.add(step.getFromPosition());
                Integer layer = posLayerMap.get(step.getFromPosition());
                if (layer != null) involvedLayers.add(layer);
            }
            if (step.getToPosition() != null) {
                involved.add(step.getToPosition());
                Integer layer = posLayerMap.get(step.getToPosition());
                if (layer != null) involvedLayers.add(layer);
            }
        }

        // 起点 / 终点 / 失败点 判定
        String startCode = steps.get(0).getFromPosition();
        String endCode   = steps.get(steps.size() - 1).getToPosition();
        Set<String> failedCodes = new HashSet<>();
        for (TaskStep step : steps) {
            if (step.getStatus() == StepStatus.FAILED && step.getToPosition() != null) {
                failedCodes.add(step.getToPosition());
            }
        }

        // 逐段绘制（只画两端都在当前层的线段，跨层的通过层按钮高亮引导）
        for (TaskStep step : steps) {
            StackPane fc = (step.getFromPosition() != null) ? gridCellMap.get(step.getFromPosition()) : null;
            StackPane tc = (step.getToPosition() != null) ? gridCellMap.get(step.getToPosition()) : null;
            if (fc != null && tc != null) {
                drawSegment(fc, tc, step.getStepType(), step.getStatus());
            }
        }

        // 节点标记（区分 起点 / 终点 / 途经 / 失败）
        for (String code : involved) {
            StackPane cell = gridCellMap.get(code);
            if (cell == null) continue;
            NodeRole role;
            if (failedCodes.contains(code))        role = NodeRole.FAILED;
            else if (code.equals(startCode))       role = NodeRole.START;
            else if (code.equals(endCode))         role = NodeRole.END;
            else                                    role = NodeRole.VIA;
            drawNodeMarker(cell, role);
        }

        // 层按钮联动高亮（只高亮非当前层）
        involvedLayers.remove(gridLayer);
        updateLayerButtonHighlights(involvedLayers);
    }

    /** 自动连线模式：遍历所有活跃任务，只绘制「执行中」步骤的线段，按 AGV 类型着色 */
    private void drawAutoPaths() {
        Set<Integer> involvedLayers = new TreeSet<>();
        for (TaskPlan plan : taskPlanStore.getAllPlans()) {
            if (!isPlanActive(plan)) continue;
            for (TaskStep step : plan.getAllSteps()) {
                if (step.getStatus() != StepStatus.EXECUTING) continue;
                StackPane fc = (step.getFromPosition() != null) ? gridCellMap.get(step.getFromPosition()) : null;
                StackPane tc = (step.getToPosition() != null) ? gridCellMap.get(step.getToPosition()) : null;
                if (fc != null && tc != null) {
                    drawSegment(fc, tc, step.getStepType(), StepStatus.EXECUTING);
                    drawNodeMarker(fc, NodeRole.START);
                    drawNodeMarker(tc, NodeRole.END);
                }
                Integer fl = (step.getFromPosition() != null) ? posLayerMap.get(step.getFromPosition()) : null;
                if (fl != null) involvedLayers.add(fl);
                Integer tl = (step.getToPosition() != null) ? posLayerMap.get(step.getToPosition()) : null;
                if (tl != null) involvedLayers.add(tl);
            }
        }
        involvedLayers.remove(gridLayer);
        updateLayerButtonHighlights(involvedLayers);
    }

    /**
     * 绘制一段连接线，按步骤状态分级：
     *  DONE      → 淡实线（已走过，弱化）
     *  EXECUTING → 高亮流动虚线（当前焦点）
     *  PENDING   → 淡虚线慢流动（待执行）
     *  FAILED    → 红色虚线（异常）
     *  CANCELLED → 不绘制
     */
    private void drawSegment(StackPane fc, StackPane tc, StepType stepType, StepStatus status) {
        if (status == StepStatus.CANCELLED) return;

        Bounds fb = fc.getBoundsInParent();
        Bounds tb = tc.getBoundsInParent();
        double x1 = fb.getMinX() + fb.getWidth() / 2;
        double y1 = fb.getMinY() + fb.getHeight() / 2;
        double x2 = tb.getMinX() + tb.getWidth() / 2;
        double y2 = tb.getMinY() + tb.getHeight() / 2;

        double dx = x2 - x1, dy = y2 - y1;
        double dist = Math.hypot(dx, dy);
        if (dist < 1) return;
        double ux = dx / dist, uy = dy / dist;
        double pad = 13; // 退到单元格边缘，避免被节点标记遮挡
        double sx = x1 + ux * pad, sy = y1 + uy * pad;
        double ex = x2 - ux * pad, ey = y2 - uy * pad;

        // ── 按 AGV 类型选主配色（潜伏=橙，搬运=青），失败统一红色 ──
        boolean latent = (stepType == StepType.LATENT);
        String C_DARK  = latent ? ThemeConstants.PATH_LATENT_DARK  : ThemeConstants.PATH_CYAN_DARK;
        String C_SOFT  = latent ? ThemeConstants.PATH_LATENT_SOFT  : ThemeConstants.PATH_CYAN_SOFT;
        String C_LIGHT = latent ? ThemeConstants.PATH_LATENT_LIGHT : ThemeConstants.PATH_CYAN_LIGHT;
        String C_MAIN  = latent ? ThemeConstants.PATH_LATENT       : ThemeConstants.PATH_CYAN;
        String C_PALE  = latent ? ThemeConstants.PATH_LATENT_PALE  : ThemeConstants.PATH_CYAN_PALE;

        // ── 按状态确定线型 / 透明度和发光 ──
        boolean flowing = (status == StepStatus.EXECUTING || status == StepStatus.PENDING);
        boolean dashed  = (status != StepStatus.DONE);
        double baseAlpha, lineAlpha, glowAlpha, glowBlur, flowDur;
        String baseCol, lineCol1, lineCol2, arrowCol, arrowStroke, glowCol;
        switch (status) {
            case DONE:
                baseAlpha = 0.10; lineAlpha = 0.35; glowAlpha = 0; glowBlur = 0; flowDur = 0.9;
                baseCol = C_DARK; lineCol1 = C_SOFT; lineCol2 = C_SOFT;
                arrowCol = C_SOFT; arrowStroke = C_PALE; glowCol = C_DARK;
                break;
            case PENDING:
                baseAlpha = 0.08; lineAlpha = 0.45; glowAlpha = 0.4; glowBlur = 6; flowDur = 2.2;
                baseCol = C_DARK; lineCol1 = C_SOFT; lineCol2 = C_LIGHT;
                arrowCol = C_LIGHT; arrowStroke = C_PALE; glowCol = C_SOFT;
                break;
            case FAILED:
                baseAlpha = 0.20; lineAlpha = 0.85; glowAlpha = 0.5; glowBlur = 8; flowDur = 0.9;
                baseCol = ThemeConstants.PATH_RED; lineCol1 = ThemeConstants.PATH_RED; lineCol2 = ThemeConstants.PATH_RED_LIGHT;
                arrowCol = ThemeConstants.PATH_RED; arrowStroke = ThemeConstants.PATH_RED_PALE; glowCol = ThemeConstants.PATH_RED;
                break;
            case EXECUTING:
            default:
                baseAlpha = 0.16; lineAlpha = 1.0; glowAlpha = 0.6; glowBlur = 6; flowDur = 0.9;
                baseCol = C_MAIN; lineCol1 = C_MAIN; lineCol2 = C_LIGHT;
                arrowCol = C_MAIN; arrowStroke = C_PALE; glowCol = C_SOFT;
                break;
        }

        // 底层光晕（粗、半透明、模糊）
        Line base = new Line(sx, sy, ex, ey);
        base.setStroke(Color.web(baseCol, baseAlpha));
        base.setStrokeWidth(8);
        base.setStrokeLineCap(StrokeLineCap.ROUND);
        if (glowBlur > 0) base.setEffect(new DropShadow(glowBlur + 8, 0, 0, Color.web(glowCol, glowAlpha)));
        lineOverlay.getChildren().add(base);

        // 主线（渐变 + 线型）
        Line line = new Line(sx, sy, ex, ey);
        line.setStroke(new LinearGradient(sx, sy, ex, ey, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web(lineCol1, lineAlpha)),
                new Stop(1, Color.web(lineCol2, lineAlpha))));
        line.setStrokeWidth(2.6);
        line.setStrokeLineCap(StrokeLineCap.ROUND);
        if (dashed) line.getStrokeDashArray().setAll(10.0, 9.0);
        if (glowBlur > 0) line.setEffect(new DropShadow(glowBlur, 0, 0, Color.web(glowCol, glowAlpha)));
        lineOverlay.getChildren().add(line);

        if (flowing) {
            Timeline flow = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(line.strokeDashOffsetProperty(), 0.0)),
                    new KeyFrame(Duration.seconds(flowDur),
                            new KeyValue(line.strokeDashOffsetProperty(), -19.0))
            );
            flow.setCycleCount(Timeline.INDEFINITE);
            flow.play();
            pathAnims.add(flow);
        }

        // 方向箭头（指向目标位边缘）
        double ang = Math.atan2(uy, ux);
        double al = 11;
        Polygon arrow = new Polygon(
                ex, ey,
                ex - al * Math.cos(ang - Math.PI / 7), ey - al * Math.sin(ang - Math.PI / 7),
                ex - al * Math.cos(ang + Math.PI / 7), ey - al * Math.sin(ang + Math.PI / 7)
        );
        arrow.setFill(Color.web(arrowCol, dashed ? 0.85 : 1.0));
        arrow.setStroke(Color.web(arrowStroke));
        arrow.setStrokeWidth(0.6);
        if (glowBlur > 0) arrow.setEffect(new DropShadow(glowBlur, 0, 0, Color.web(glowCol, glowAlpha)));
        lineOverlay.getChildren().add(arrow);
    }

    /** 节点角色：起点 / 终点 / 途经 / 失败 */
    private enum NodeRole { START, END, VIA, FAILED }

    /** 点位标记：按角色区分样式（起点/终点带文字，途经脉冲环，失败红色叉） */
    private void drawNodeMarker(StackPane cell, NodeRole role) {
        Bounds b = cell.getBoundsInParent();
        double cx = b.getMinX() + b.getWidth() / 2;
        double cy = b.getMinY() + b.getHeight() / 2;

        switch (role) {
            case START:
                drawEndpoint(cx, cy, ThemeConstants.PATH_CYAN_SOFT, ThemeConstants.PATH_CYAN_LIGHT,
                        ThemeConstants.PATH_CYAN_SOFT);
                break;
            case END:
                drawEndpoint(cx, cy, ThemeConstants.PATH_GREEN, ThemeConstants.PATH_GREEN_LIGHT,
                        ThemeConstants.PATH_GREEN);
                break;
            case FAILED:
                Circle fr = new Circle(cx, cy, 6);
                fr.setFill(Color.web(ThemeConstants.PATH_RED, 0.0));
                fr.setStroke(Color.web(ThemeConstants.PATH_RED));
                fr.setStrokeWidth(2);
                fr.setEffect(new DropShadow(8, 0, 0, Color.web(ThemeConstants.PATH_RED, 0.6)));
                lineOverlay.getChildren().add(fr);
                Line l1 = new Line(cx - 4, cy - 4, cx + 4, cy + 4);
                Line l2 = new Line(cx - 4, cy + 4, cx + 4, cy - 4);
                for (Line l : new Line[]{l1, l2}) {
                    l.setStroke(Color.web(ThemeConstants.PATH_RED_PALE));
                    l.setStrokeWidth(1.6);
                    l.setStrokeLineCap(StrokeLineCap.ROUND);
                    lineOverlay.getChildren().add(l);
                }
                break;
            case VIA:
            default:
                Circle ring = new Circle(cx, cy, 4);
                ring.setFill(Color.web(ThemeConstants.PATH_CYAN, 0.0));
                ring.setStroke(Color.web(ThemeConstants.PATH_CYAN_LIGHT));
                ring.setStrokeWidth(2);
                ring.setEffect(new DropShadow(8, 0, 0, Color.web(ThemeConstants.PATH_CYAN_SOFT)));
                lineOverlay.getChildren().add(ring);

                Timeline pulse = new Timeline(
                        new KeyFrame(Duration.ZERO,
                                new KeyValue(ring.radiusProperty(), 4.0),
                                new KeyValue(ring.opacityProperty(), 1.0)),
                        new KeyFrame(Duration.millis(750),
                                new KeyValue(ring.radiusProperty(), 9.0),
                                new KeyValue(ring.opacityProperty(), 0.25))
                );
                pulse.setCycleCount(Timeline.INDEFINITE);
                pulse.play();
                pathAnims.add(pulse);
                break;
        }
    }

    /** 起点/终点：实心发光点 + 外发光环（仅以颜色区分起终点，无文字标记） */
    private void drawEndpoint(double cx, double cy, String fill, String stroke, String glow) {
        double r = 6;
        Circle c = new Circle(cx, cy, r);
        c.setFill(Color.web(fill, 0.9));
        c.setStroke(Color.web(stroke));
        c.setStrokeWidth(1.5);
        c.setEffect(new DropShadow(10, 0, 0, Color.web(glow, 0.7)));
        lineOverlay.getChildren().add(c);

        Circle halo = new Circle(cx, cy, r + 3);
        halo.setFill(Color.web(fill, 0.0));
        halo.setStroke(Color.web(glow, 0.5));
        halo.setStrokeWidth(1);
        lineOverlay.getChildren().add(halo);
    }

    /** 层按钮联动高亮：涉及层按钮加呼吸光晕，无任务时恢复默认 */
    private void updateLayerButtonHighlights(Set<Integer> involvedLayers) {
        for (ToggleButton btn : layerButtons) {
            int layer = (int) btn.getUserData();
            if (involvedLayers.contains(layer)) {
                btn.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 3 12; "
                        + "-fx-background-radius: 4; -fx-text-fill: #cffafe; "
                        + "-fx-background-color: #164e63; -fx-border-color: #06b6d4; -fx-border-width: 1.5; "
                        + "-fx-effect: dropshadow(gaussian, #22d3ee, 8, 0.5, 0, 0); -fx-cursor: hand;");
            } else if (!btn.isSelected()) {
                btn.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 3 12; "
                        + "-fx-background-radius: 4; -fx-text-fill: #8899b4; "
                        + "-fx-background-color: #222839; -fx-border-color: #2a3550; -fx-border-width: 1; -fx-cursor: hand;");
            }
        }
    }

    /** 判断任务计划是否仍活跃（未全部完成、未取消） */
    private static boolean isPlanActive(TaskPlan plan) {
        if (plan == null) return false;
        List<TaskStep> steps = plan.getAllSteps();
        if (steps.isEmpty()) return false;
        boolean allDone = true;
        for (TaskStep step : steps) {
            StepStatus st = step.getStatus();
            if (st == StepStatus.CANCELLED) return false;
            if (st != StepStatus.DONE) allDone = false;
        }
        return !allDone;
    }

    /** 停止流动虚线、节点脉冲等路径动画（但不停止刷新定时器） */
    private void stopPathAnimations() {
        for (Timeline t : pathAnims) t.stop();
        pathAnims.clear();
    }

    /** 停止任务状态轮询定时器 */
    private void stopPathRefreshTimer() {
        if (pathRefreshTimer != null) {
            pathRefreshTimer.stop();
            pathRefreshTimer = null;
        }
    }
}
