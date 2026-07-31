package com.warehouse.wcs.ui;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.model.ZoneTypeConfig;
import com.warehouse.wcs.service.config.AisleDockConfigService;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.config.ZoneTypeConfigService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 库位管理面板（主容器 — 协调表格/网格/编辑/CRUD）
 * <p>
 * 拆分为三个子组件：
 *   - PositionTablePanel  — 表格视图 + 分页
 *   - PositionGridPanel   — 网格可视化视图
 *   - 本类保留编辑表单、搜索过滤、CRUD 操作、统计、Toast 等协调逻辑
 */
public class PositionManagePanel {

    private final PositionService positionService;
    private final ZoneTypeConfigService zoneTypeConfigService;
    private final AisleDockConfigService aisleDockConfigService;
    private final TaskPlanStore taskPlanStore;
    private final Pane pane;
    private final Runnable onRefresh;

    // ── 数据层 ──
    private final ObservableList<Position> sourceItems = FXCollections.observableArrayList();
    private final FilteredList<Position> filteredItems;
    private final SortedList<Position> sortedItems;

    // ── 子面板 ──
    private PositionTablePanel tablePanel;
    private PositionGridPanel gridPanel;

    // ── 搜索 & 过滤 ──
    private TextField searchField;
    private ToggleButton autoPathToggle;
    private Circle autoPathDot;
    private Label autoPathLabel;
    private Timeline autoPathPulse;
    private ComboBox<String> filterZoneCombo;
    private ComboBox<String> filterStateCombo;
    private Label filterZoneLabel;
    private Label filterStateLabel;
    private Label gridHintLabel;

    // ── 编辑表单 ──
    private TextField codeField;
    private ComboBox<String> zoneCombo;
    private TextField aisleField;
    private TextField rowNoField;
    private TextField columnNoField;
    private TextField layerNoField;
    private ComboBox<String> stateCombo;
    private TextField palletField;

    // ── 视图切换 ──
    private boolean gridMode = false;
    private Button toggleViewBtn;
    private VBox tableArea;
    private VBox gridArea;

    // ── 统计 & 锁定信息 ──
    private HBox statsBox;
    private Label lockInfoLabel;
    private Button forceUnlockBtn;

    // ── 复制 Toast ──
    private Label copyToast;
    private SequentialTransition toastAnim;

    // ── 数据库区域配置缓存（zoneLabel → ZoneTypeConfig） ──
    private volatile Map<String, ZoneTypeConfig> zoneLabelMap = Collections.emptyMap();
    // ── 旧枚举映射保留，用于 Position.zoneType 仍为 ZoneType 枚举的场景 ──
    private volatile Map<String, ZoneType> legacyZoneLabelMap = Collections.emptyMap();

    // ==================== 构造函数 ====================

    public PositionManagePanel(PositionService positionService,
                               ZoneTypeConfigService zoneTypeConfigService,
                               AisleDockConfigService aisleDockConfigService,
                               TaskPlanStore taskPlanStore,
                               Runnable onRefresh) {
        this.positionService = positionService;
        this.zoneTypeConfigService = zoneTypeConfigService;
        this.aisleDockConfigService = aisleDockConfigService;
        this.taskPlanStore = taskPlanStore;
        this.onRefresh = onRefresh;
        this.filteredItems = new FilteredList<>(sourceItems, p -> true);
        this.sortedItems = new SortedList<>(filteredItems);
        this.pane = buildUI();
    }

    public Pane getPane() {
        return pane;
    }

    public void refreshList() {
        if (positionService == null) return;
        reloadZoneConfigs();
        reloadDataAndStats();
        applyFilters();
        if (gridMode) {
            gridPanel.setSearchKeyword(searchField.getText());
            gridPanel.render(sourceItems);
        }
        tablePanel.resetPage();
    }

    /**
     * 仅刷新网格视图（自动定时调用）。
     * 更新库位数据、统计徽章、网格渲染，不触发表格刷新和区域配置重载。
     */
    public void refreshGrid() {
        if (positionService == null) return;
        if (!gridMode) return;
        reloadDataAndStats();
        gridPanel.setSearchKeyword(searchField.getText());
        gridPanel.render(sourceItems);
    }

    /** 重新加载库位数据并更新统计徽章（网格和表格共用） */
    private void reloadDataAndStats() {
        sourceItems.clear();
        sourceItems.addAll(positionService.getAllPositions().values());

        // 统计
        Map<String, Integer> zoneCounts = new LinkedHashMap<>();
        for (String label : zoneLabelMap.keySet()) zoneCounts.put(label, 0);
        Map<PositionState, Integer> stateCounts = new LinkedHashMap<>();
        for (PositionState st : PositionState.values()) stateCounts.put(st, 0);

        for (Position p : sourceItems) {
            String label = zoneToLabel(p.getZoneType());
            if (label != null) {
                zoneCounts.merge(label, 1, Integer::sum);
            }
            stateCounts.merge(p.getState(), 1, Integer::sum);
        }

        int total = sourceItems.size();
        int lockedCount = stateCounts.getOrDefault(PositionState.LOCKED, 0);
        int goodsCount = stateCounts.getOrDefault(PositionState.HAS_RACK_GOODS, 0);
        int rackCount = stateCounts.getOrDefault(PositionState.HAS_RACK, 0);
        int freeCount = stateCounts.getOrDefault(PositionState.FREE, 0);

        // 彩色胶囊徽章统计栏
        statsBox.getChildren().clear();
        statsBox.getChildren().add(statBadge(total + " 条", "#1e293b", "#94a3b8"));
        statsBox.getChildren().add(statBadge("\uD83D\uDD12 " + lockedCount + " 锁定", "#451a03", "#fbbf24"));
        if (goodsCount > 0)
            statsBox.getChildren().add(statBadge("\uD83D\uDCE6 " + goodsCount + " 有货", "#052e16", "#4ade80"));
        if (rackCount > 0)
            statsBox.getChildren().add(statBadge("\uD83D\uDCD0 " + rackCount + " 空架", "#1e3a5f", "#60a5fa"));
        if (freeCount > 0)
            statsBox.getChildren().add(statBadge("○ " + freeCount + " 空闲", "#1e293b", "#64748b"));

        applyFilters();
        if (gridMode) {
            gridPanel.setSearchKeyword(searchField.getText());
            gridPanel.render(sourceItems);
        }
        tablePanel.resetPage();
    }

    // ==================== UI 构建 ====================

    @SuppressWarnings("unchecked")
    private Pane buildUI() {
        VBox box = new VBox(6);
        box.setPadding(new Insets(8));
        box.getStyleClass().add("panel-card");

        // ── 标题 + 统计 + 视图切换按钮 ──
        HBox header = buildHeader();

        // ── 搜索 + 过滤行 ──
        HBox searchRow = buildSearchRow();

        // ── 创建子面板 ──
        tablePanel = new PositionTablePanel(sortedItems,
                this::onRowSelected,
                this::buildRowContextMenu,
                this::onCopy);
        gridPanel = new PositionGridPanel(
                this::onGridCellSelected,
                this::buildRowContextMenu,
                this::onCopy,
                layer -> gridPanel.render(sourceItems),
                aisleDockConfigService,
                taskPlanStore);

        tableArea = tablePanel.getNode();
        gridArea = gridPanel.getNode();
        gridArea.setVisible(false);
        gridArea.setManaged(false);

        // ── 内容叠加层（表格/网格 + Toast） ──
        StackPane contentStack = new StackPane();
        contentStack.getChildren().addAll(tableArea, gridArea, copyToast = buildCopyToast());
        StackPane.setAlignment(copyToast, Pos.TOP_CENTER);
        StackPane.setMargin(copyToast, new Insets(8, 0, 0, 0));
        VBox.setVgrow(contentStack, Priority.ALWAYS);

        // ── 分隔线 ──
        Region separator = new Region();
        separator.getStyleClass().add("pos-separator");

        // ── 锁定信息行 ──
        lockInfoLabel = new Label("");
        lockInfoLabel.setStyle("-fx-text-fill: #fbbf24; -fx-font-size: 11px; -fx-padding: 2 0;");
        lockInfoLabel.setVisible(false);
        lockInfoLabel.setManaged(false);

        // ── 编辑操作区 ──
        VBox editSection = buildEditSection();

        // ── 组装 ──
        box.getChildren().addAll(header, searchRow, contentStack, separator, lockInfoLabel, editSection);

        refreshList();
        return box;
    }

    private HBox buildHeader() {
        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("库位管理");
        title.getStyleClass().add("panel-title");
        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        statsBox = new HBox(6);
        statsBox.setAlignment(Pos.CENTER_LEFT);

        toggleViewBtn = new Button("网格");
        toggleViewBtn.getStyleClass().add("btn-secondary");
        toggleViewBtn.setStyle("-fx-font-size: 10px; -fx-padding: 2 8;");
        toggleViewBtn.setOnAction(e -> toggleViewMode());

        header.getChildren().addAll(title, headerSpacer, statsBox, toggleViewBtn);
        return header;
    }

    private HBox buildSearchRow() {
        HBox searchRow = new HBox(6);
        searchRow.setAlignment(Pos.CENTER_LEFT);

        searchField = new TextField();
        searchField.setPromptText("搜索编码/巷道/任务号...");
        searchField.setPrefWidth(180);
        searchField.textProperty().addListener((obs, o, n) -> {
            applyFilters();
            tablePanel.resetPage();
            updateTaskPathHighlight(n);
            if (gridMode) {
                gridPanel.setSearchKeyword(n);
                gridPanel.render(sourceItems);
            }
        });
        searchField.setOnKeyPressed(ke -> {
            if (ke.getCode() == javafx.scene.input.KeyCode.ENTER && tablePanel.getTable().getItems().isEmpty() == false) {
                tablePanel.getTable().getSelectionModel().selectFirst();
                tablePanel.getTable().requestFocus();
            }
        });

        // 自动连线开关：指示灯胶囊式 toggle，开启时网格自动绘制所有活跃任务「执行中」步骤的流向（仅网络视图显示）
        autoPathDot = new Circle(4.5);
        autoPathDot.getStyleClass().add("path-dot");
        autoPathLabel = new Label("自动连线");
        autoPathLabel.getStyleClass().add("path-label");
        HBox autoPathGraphic = new HBox(6, autoPathDot, autoPathLabel);
        autoPathGraphic.setAlignment(Pos.CENTER);

        autoPathToggle = new ToggleButton();
        autoPathToggle.setGraphic(autoPathGraphic);
        autoPathToggle.getStyleClass().add("btn-path-toggle");
        autoPathToggle.setTooltip(new Tooltip("开启后自动绘制所有执行中任务的流向（潜伏=橙 / 搬运=青）"));
        autoPathToggle.setSelected(false);

        // 选中态指示灯呼吸动画（透明度脉冲，不影响布局）
        autoPathPulse = new Timeline(
            new KeyFrame(Duration.ZERO, e -> autoPathDot.setOpacity(1)),
            new KeyFrame(Duration.millis(700), e -> autoPathDot.setOpacity(0.3)),
            new KeyFrame(Duration.millis(1400), e -> autoPathDot.setOpacity(1))
        );
        autoPathPulse.setCycleCount(Timeline.INDEFINITE);

        autoPathToggle.selectedProperty().addListener((obs, o, n) -> {
            gridPanel.setAutoPathEnabled(n);
            if (n) autoPathPulse.play();
            else { autoPathPulse.stop(); autoPathDot.setOpacity(1); }
        });
        autoPathToggle.setVisible(false);
        autoPathToggle.setManaged(false);

        filterZoneLabel = new Label("区域:");
        filterZoneLabel.getStyleClass().add("form-label");
        filterZoneCombo = new ComboBox<>();
        filterZoneCombo.getItems().add("全部");
        filterZoneCombo.getItems().addAll(zoneLabelMap.keySet());
        filterZoneCombo.setValue("全部");
        filterZoneCombo.setPrefWidth(180);
        filterZoneCombo.setOnAction(e -> { applyFilters(); tablePanel.resetPage(); });

        filterStateLabel = new Label("状态:");
        filterStateLabel.getStyleClass().add("form-label");
        filterStateCombo = new ComboBox<>();
        filterStateCombo.getItems().add("全部");
        filterStateCombo.getItems().addAll("空闲 (FREE)", "有空架 (HAS_RACK)", "有货品 (HAS_RACK_GOODS)", "锁定 (LOCKED)");
        filterStateCombo.setValue("全部");
        filterStateCombo.setPrefWidth(155);
        filterStateCombo.setOnAction(e -> { applyFilters(); tablePanel.resetPage(); });

        // 网络视图说明（默认隐藏，切到网格视图时显示，占据原筛选下拉框位置）
        gridHintLabel = new Label("网络视图 · 区域/状态筛选不生效 · 可拖动平移");
        gridHintLabel.getStyleClass().add("form-label");
        gridHintLabel.setStyle("-fx-text-fill: #8b949e; -fx-font-size: 10px;");
        gridHintLabel.setVisible(false);
        gridHintLabel.setManaged(false);

        Region searchSpacer = new Region();
        HBox.setHgrow(searchSpacer, Priority.ALWAYS);
        searchRow.getChildren().addAll(searchField, autoPathToggle, searchSpacer, filterZoneLabel, filterZoneCombo, filterStateLabel, filterStateCombo, gridHintLabel);
        return searchRow;
    }

    private VBox buildEditSection() {
        VBox editSection = new VBox(6);
        editSection.getStyleClass().add("pos-edit-section");

        Label editTitle = new Label("编辑操作");
        editTitle.getStyleClass().add("pos-section-title");

        // ── 表单 ──
        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(6);

        // 编码 + 巷道 + 排号
        Label codeLbl = new Label("编码");
        codeLbl.getStyleClass().add("form-label");
        codeField = new TextField();
        codeField.setPromptText("例: STORE_A01");
        codeField.setPrefWidth(110);

        Label aisleLbl = new Label("巷道");
        aisleLbl.getStyleClass().add("form-label");
        aisleField = new TextField();
        aisleField.setPromptText("如 A");
        aisleField.setPrefWidth(45);

        Label rowNoLbl = new Label("排");
        rowNoLbl.getStyleClass().add("form-label");
        rowNoField = new TextField();
        rowNoField.setPromptText("如 1");
        rowNoField.setPrefWidth(40);

        // 区域 + 状态
        Label zoneLbl = new Label("区域");
        zoneLbl.getStyleClass().add("form-label");
        zoneCombo = new ComboBox<>();
        zoneCombo.getItems().addAll(zoneLabelMap.keySet());
        if (!zoneLabelMap.isEmpty()) {
            zoneCombo.setValue(zoneLabelMap.keySet().iterator().next());
        }
        zoneCombo.setPrefWidth(180);
        // 区域切换时联动更新状态下拉框可选项
        zoneCombo.setOnAction(e -> onZoneChanged());

        Label stateLbl = new Label("状态");
        stateLbl.getStyleClass().add("form-label");
        stateCombo = new ComboBox<>();
        stateCombo.setPrefWidth(120);
        // 初始状态下拉框：默认显示全部通用状态
        rebuildStateComboForZone(zoneCombo.getValue());
        stateCombo.setValue("空闲 (FREE)");

        Label colNoLbl = new Label("列");
        colNoLbl.getStyleClass().add("form-label");
        columnNoField = new TextField();
        columnNoField.setPromptText("如 1");
        columnNoField.setPrefWidth(40);

        Label layerNoLbl = new Label("层");
        layerNoLbl.getStyleClass().add("form-label");
        layerNoField = new TextField();
        layerNoField.setPromptText("如 1");
        layerNoField.setPrefWidth(40);

        // 托盘码
        Label palletLbl = new Label("托盘码");
        palletLbl.getStyleClass().add("form-label");
        palletField = new TextField();
        palletField.setPromptText("例: PALLET_001");
        palletField.setPrefWidth(130);

        // 表单内 Enter 键触发添加
        javafx.event.EventHandler<javafx.scene.input.KeyEvent> formEnterHandler = ke -> {
            if (ke.getCode() == javafx.scene.input.KeyCode.ENTER) addPosition();
        };
        codeField.setOnKeyPressed(formEnterHandler);
        aisleField.setOnKeyPressed(formEnterHandler);
        rowNoField.setOnKeyPressed(formEnterHandler);
        columnNoField.setOnKeyPressed(formEnterHandler);
        layerNoField.setOnKeyPressed(formEnterHandler);
        palletField.setOnKeyPressed(formEnterHandler);

        form.add(codeLbl, 0, 0);
        form.add(codeField, 1, 0);
        form.add(aisleLbl, 2, 0);
        form.add(aisleField, 3, 0);
        form.add(rowNoLbl, 4, 0);
        form.add(rowNoField, 5, 0);
        form.add(zoneLbl, 0, 1);
        form.add(zoneCombo, 1, 1);
        form.add(stateLbl, 2, 1);
        form.add(stateCombo, 3, 1);
        form.add(colNoLbl, 4, 1);
        form.add(columnNoField, 5, 1);
        form.add(layerNoLbl, 6, 1);
        form.add(layerNoField, 7, 1);

        form.add(palletLbl, 0, 2);
        form.add(palletField, 1, 2);

        // ── 按钮行 ──
        HBox btnRow = new HBox(8);
        btnRow.setAlignment(Pos.CENTER_LEFT);
        btnRow.setPadding(new Insets(4, 0, 0, 0));

        Button addBtn = new Button("+ 添加");
        addBtn.getStyleClass().add("btn-success");
        addBtn.setOnAction(e -> addPosition());

        Button saveBtn = new Button("保存修改");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setOnAction(e -> saveChanges());

        Button deleteBtn = new Button("删除");
        deleteBtn.getStyleClass().add("btn-danger");
        deleteBtn.setOnAction(e -> deletePosition());

        forceUnlockBtn = new Button("强制解锁");
        forceUnlockBtn.getStyleClass().add("btn-warning");
        forceUnlockBtn.setDisable(true);
        forceUnlockBtn.setOnAction(e -> forceUnlockPosition());

        Button refreshBtn = new Button("刷新");
        refreshBtn.getStyleClass().add("btn-secondary");
        refreshBtn.setOnAction(e -> refreshList());

        Button initBtn = new Button("初始化");
        initBtn.getStyleClass().add("btn-danger");
        initBtn.setOnAction(e -> initializeAllPositions());

        Region btnSpacer = new Region();
        HBox.setHgrow(btnSpacer, Priority.ALWAYS);
        btnRow.getChildren().addAll(addBtn, saveBtn, deleteBtn, forceUnlockBtn, btnSpacer, initBtn, refreshBtn);

        editSection.getChildren().addAll(editTitle, form, btnRow);
        return editSection;
    }

    private Label buildCopyToast() {
        Label toast = new Label();
        toast.setStyle("-fx-background-color: #22c55e; -fx-text-fill: white;"
                + "-fx-font-size: 12px; -fx-font-weight: bold;"
                + "-fx-background-radius: 4; -fx-padding: 6 14;");
        toast.setVisible(false);
        return toast;
    }

    // ==================== 视图切换 ====================

    private void toggleViewMode() {
        gridMode = !gridMode;
        if (gridMode) {
            toggleViewBtn.setText("表格");
            tableArea.setVisible(false);
            tableArea.setManaged(false);
            gridArea.setVisible(true);
            gridArea.setManaged(true);
            // 区域/状态筛选仅对表格生效，网络视图下隐藏（搜索框仍保留）
            setFilterVisible(false);
            updateTaskPathHighlight(searchField.getText());
            gridPanel.setSearchKeyword(searchField.getText());
            gridPanel.render(sourceItems);
        } else {
            toggleViewBtn.setText("网格");
            gridArea.setVisible(false);
            gridArea.setManaged(false);
            tableArea.setVisible(true);
            tableArea.setManaged(true);
            setFilterVisible(true);
        }
    }

    /** 切换区域/状态筛选下拉框（含标签）的可见性与布局占用 */
    private void setFilterVisible(boolean visible) {
        if (filterZoneLabel != null) {
            filterZoneLabel.setVisible(visible);
            filterZoneLabel.setManaged(visible);
        }
        if (filterZoneCombo != null) {
            filterZoneCombo.setVisible(visible);
            filterZoneCombo.setManaged(visible);
        }
        if (filterStateLabel != null) {
            filterStateLabel.setVisible(visible);
            filterStateLabel.setManaged(visible);
        }
        if (filterStateCombo != null) {
            filterStateCombo.setVisible(visible);
            filterStateCombo.setManaged(visible);
        }
        // 网络视图说明与筛选下拉框互斥：表格显示筛选、隐藏说明；网格反之
        if (gridHintLabel != null) {
            gridHintLabel.setVisible(!visible);
            gridHintLabel.setManaged(!visible);
        }
        // 自动连线按钮仅网络视图显示，与网格视图同步
        if (autoPathToggle != null) {
            autoPathToggle.setVisible(!visible);
            autoPathToggle.setManaged(!visible);
        }
    }

    // ==================== 搜索过滤 ====================

    private void applyFilters() {
        String keyword = searchField.getText() != null ? searchField.getText().trim().toLowerCase() : "";
        String selectedZone = filterZoneCombo.getValue();
        String selectedState = filterStateCombo.getValue();

        filteredItems.setPredicate(pos -> {
            if (pos == null) return false;
            if (selectedZone != null && !"全部".equals(selectedZone)) {
                ZoneType targetZone = legacyZoneLabelMap.get(selectedZone);
                if (targetZone != null && pos.getZoneType() != targetZone) return false;
            }
            if (selectedState != null && !"全部".equals(selectedState)) {
                PositionState targetState = labelToState(selectedState);
                if (targetState != null && pos.getState() != targetState) return false;
            }
            if (!keyword.isEmpty()) {
                String code = pos.getPositionCode().toLowerCase();
                String aisle = pos.getAisleCode() != null ? pos.getAisleCode().toLowerCase() : "";
                String pallet = pos.getPalletCode() != null ? pos.getPalletCode().toLowerCase() : "";
                String lockTask = pos.getLockedByTask() != null ? pos.getLockedByTask().toLowerCase() : "";
                return code.contains(keyword) || aisle.contains(keyword) || pallet.contains(keyword) || lockTask.contains(keyword);
            }
            return true;
        });
    }

    // ==================== 任务路径高亮 ====================

    /**
     * 搜索框内容解析为任务号时，通知网格面板绘制该任务的位置流向连线。
     * 精确匹配 taskNo 优先；否则取 taskNo 包含关键字的第一个计划。
     */
    private void updateTaskPathHighlight(String keyword) {
        if (taskPlanStore == null) {
            gridPanel.setTaskPath(null);
            return;
        }
        String kw = (keyword != null ? keyword : "").trim();
        if (kw.isEmpty()) {
            gridPanel.setTaskPath(null);
            return;
        }
        TaskPlan plan = taskPlanStore.getPlan(kw);
        if (plan != null) {
            gridPanel.setTaskPath(kw);
            return;
        }
        TaskPlan matched = taskPlanStore.getAllPlans().stream()
                .filter(p -> p.getTaskNo().toLowerCase().contains(kw.toLowerCase()))
                .findFirst().orElse(null);
        gridPanel.setTaskPath(matched != null ? matched.getTaskNo() : null);
    }

    // ==================== 选中回调 ====================

    /** 表格行选中 → 回填编辑表单 */
    private void onRowSelected(Position p) {
        if (p == null) return;
        fillFormFromPosition(p);
    }

    /** 网格单元格选中 → 回填编辑表单 */
    private void onGridCellSelected(Position p) {
        if (p == null) return;
        fillFormFromPosition(p);
    }

    private void fillFormFromPosition(Position p) {
        codeField.setText(p.getPositionCode());
        zoneCombo.setValue(zoneToLabel(p.getZoneType()));
        aisleField.setText(p.getAisleCode() != null ? p.getAisleCode() : "");
        rowNoField.setText(p.getRowNo() != null ? String.valueOf(p.getRowNo()) : "");
        columnNoField.setText(p.getColumnNo() != null ? String.valueOf(p.getColumnNo()) : "");
        layerNoField.setText(p.getLayerNo() != null ? String.valueOf(p.getLayerNo()) : "");
        // 回填状态下拉框（先按区域重建可选项，再设置值）
        rebuildStateComboForZone(zoneCombo.getValue());
        stateCombo.setValue(stateToLabel(p.getState()));
        palletField.setText(p.getPalletCode() != null ? p.getPalletCode() : "");
        updateLockInfo(p);
    }

    private void updateLockInfo(Position p) {
        if (p != null && p.getState() == PositionState.LOCKED) {
            long durationSec = (System.currentTimeMillis() - p.getLockedAt()) / 1000;
            String taskInfo = p.getLockedByTask() != null ? p.getLockedByTask() : "未知";
            lockInfoLabel.setText(String.format("LOCKED | 锁定者: %s | 已锁定: %d秒 | 锁前: %s",
                    taskInfo, durationSec,
                    p.getPreLockState() != null ? p.getPreLockState().getDesc() : "未知"));
            lockInfoLabel.setVisible(true);
            lockInfoLabel.setManaged(true);
            forceUnlockBtn.setDisable(false);
        } else {
            lockInfoLabel.setVisible(false);
            lockInfoLabel.setManaged(false);
            forceUnlockBtn.setDisable(true);
        }
    }

    // ==================== CRUD ====================

    private void addPosition() {
        String code = codeField.getText().trim();
        if (code.isEmpty()) { showAlert("请输入库位编码"); return; }
        if (positionService.getPosition(code) != null) { showAlert("库位 " + code + " 已存在"); return; }

        ZoneType zone = labelToZone(zoneCombo.getValue());
        if (zone == null) { showAlert("请选择有效区域"); return; }
        PositionState state = labelToState(stateCombo.getValue());
        if (state == null) { showAlert("请选择有效状态"); return; }
        if (!PositionState.isValidForZone(state, zone)) {
            showAlert(zone.getCode() + " 区域不允许状态 " + state.getDesc()); return;
        }

        String aisle = aisleField.getText().trim();
        if (aisle.isEmpty()) aisle = null;

        Integer rowNo = parseIntField(rowNoField, "排号");
        if (rowNo == null && !rowNoField.getText().trim().isEmpty()) return;
        Integer colNo = parseIntField(columnNoField, "列号");
        if (colNo == null && !columnNoField.getText().trim().isEmpty()) return;
        Integer layNo = parseIntField(layerNoField, "层号");
        if (layNo == null && !layerNoField.getText().trim().isEmpty()) return;

        positionService.addPosition(new Position(code, zone, state, aisle, rowNo, colNo, layNo));
        System.out.println("[GUI] 已添加库位: " + code);
        refreshList();
        if (onRefresh != null) onRefresh.run();
    }

    private Integer parseIntField(TextField field, String fieldName) {
        String text = field.getText().trim();
        if (text.isEmpty()) return null;
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            showAlert(fieldName + "必须是整数");
            return null;
        }
    }

    private void saveChanges() {
        String code = codeField.getText().trim();
        if (code.isEmpty()) { showAlert("请选择或输入库位编码"); return; }
        Position p = positionService.getPosition(code);
        if (p == null) { showAlert("库位 " + code + " 不存在"); return; }
        if (p.getState() == PositionState.LOCKED) {
            showAlert("库位 " + code + " 被锁定，请先强制解锁"); return;
        }

        ZoneType newZone = labelToZone(zoneCombo.getValue());
        if (newZone == null) { showAlert("请选择有效区域"); return; }

        PositionState newState = labelToState(stateCombo.getValue());
        if (newState == null) { showAlert("请选择有效状态"); return; }

        if (!PositionState.isValidForZone(newState, newZone)) {
            showAlert(newZone.getCode() + " 区域不允许状态 " + newState.getDesc()); return;
        }

        boolean changed = false;
        StringBuilder logMsg = new StringBuilder("[GUI] ").append(code);

        if (newZone != p.getZoneType()) {
            if (!positionService.updateZoneType(code, newZone)) {
                showAlert("区域更新失败（可能当前状态在新区域不合法）"); return;
            }
            logMsg.append(" zone: ").append(p.getZoneCode())
                   .append(" → ").append(newZone.getCode());
            changed = true;
        }

        if (newState != p.getState()) {
            positionService.updateState(code, newState);
            if (changed) logMsg.append(", ");
            logMsg.append("state: ").append(p.getState().getDesc())
                   .append(" → ").append(newState.getDesc());
            changed = true;
        }

        String newPallet = palletField.getText().trim();
        if (newPallet.isEmpty()) newPallet = null;
        String oldPallet = p.getPalletCode();
        boolean palletChanged = (oldPallet == null) ? (newPallet != null) : !oldPallet.equals(newPallet);
        if (palletChanged) {
            positionService.setPalletCode(code, newPallet);
            if (changed) logMsg.append(", ");
            logMsg.append("pallet: ").append(oldPallet)
                   .append(" → ").append(newPallet != null ? newPallet : "(清除)");
            changed = true;
        }

        if (changed) {
            System.out.println(logMsg);
            refreshList();
            if (onRefresh != null) onRefresh.run();
        }
    }

    private void deletePosition() {
        String code = codeField.getText().trim();
        if (code.isEmpty()) { showAlert("请选择或输入库位编码"); return; }
        Position p = positionService.getPosition(code);
        if (p == null) { showAlert("库位 " + code + " 不存在"); return; }
        if (p.getState() == PositionState.LOCKED) {
            showAlert("库位 " + code + " 被锁定，请先强制解锁再删除"); return;
        }

        boolean ok = DialogUtil.confirmDanger(
                pane.getScene().getWindow(),
                "确认删除",
                "确定要删除库位 \"" + code + "\" 吗？\n"
                + "区域: " + (p.getZoneType() != null ? p.getZoneType().getDesc() : p.getZoneCode())
                + "  |  状态: " + p.getState().getDesc()
                + "\n此操作不可撤销。");
        if (ok) {
            if (positionService.removePosition(code)) {
                System.out.println("[GUI] 已删除库位: " + code);
                refreshList();
                if (onRefresh != null) onRefresh.run();
            } else {
                showAlert("删除失败");
            }
        }
    }

    private void forceUnlockPosition() {
        String code = codeField.getText().trim();
        if (code.isEmpty()) { showAlert("请选择被锁定的库位"); return; }
        Position p = positionService.getPosition(code);
        if (p == null) { showAlert("库位不存在"); return; }
        if (p.getState() != PositionState.LOCKED) { showAlert("当前未锁定"); return; }

        long durationSec = (System.currentTimeMillis() - p.getLockedAt()) / 1000;
        boolean ok = DialogUtil.confirmDanger(
                pane.getScene().getWindow(),
                "确认强制解锁",
                "确定要强制解锁库位 \"" + code + "\" 吗？\n"
                + "锁定者: " + (p.getLockedByTask() != null ? p.getLockedByTask() : "未知")
                + "  |  已锁定: " + durationSec + "s"
                + "\n解锁后将恢复到空闲状态。");
        if (ok) {
            if (positionService.forceUnlock(code)) {
                System.out.println("[GUI] 强制解锁: " + code);
                refreshList();
                if (onRefresh != null) onRefresh.run();
            } else {
                showAlert("强制解锁失败");
            }
        }
    }

    private void initializeAllPositions() {
        if (sourceItems.isEmpty()) {
            showAlert("当前无库位可初始化");
            return;
        }
        boolean ok = DialogUtil.confirmDanger(
                pane.getScene().getWindow(),
                "确认初始化",
                "确定要初始化所有库位吗？\n"
                + "共 " + sourceItems.size() + " 个库位将被重置：\n"
                + "  · 出库空架缓存区 → HAS_RACK（空架）\n"
                + "  · 其余区域 → FREE（空闲）\n"
                + "托盘码和锁定信息将被清除。\n\n此操作不可撤销！");
        if (ok) {
            int count = positionService.initializeAllPositions();
            System.out.println("[GUI] 库位初始化完成: 共 " + count + " 个库位已重置");
            refreshList();
            if (onRefresh != null) onRefresh.run();
        }
    }

    private void showAlert(String msg) {
        DialogUtil.info(pane.getScene().getWindow(), "提示", msg);
    }

    // ==================== 右键菜单 ====================

    private ContextMenu buildRowContextMenu(Position p) {
        ContextMenu menu = new ContextMenu();
        menu.getStyleClass().add("quick-state-menu");

        MenuItem header = new MenuItem("快捷设置状态 · " + p.getPositionCode());
        header.setDisable(true);
        header.getStyleClass().add("quick-menu-header");

        SeparatorMenuItem sep = new SeparatorMenuItem();

        MenuItem freeItem = buildStateItem("◯  设为空闲",            "quick-state-free",  PositionState.FREE,           p);
        MenuItem rackItem = buildStateItem("◫  设为有空架",          "quick-state-rack",  PositionState.HAS_RACK,       p);
        MenuItem goodItem = buildStateItem("◉  设为有货品",          "quick-state-goods", PositionState.HAS_RACK_GOODS, p);

        menu.getItems().addAll(header, sep, freeItem, rackItem, goodItem);
        return menu;
    }

    private MenuItem buildStateItem(String label, String styleClass, PositionState target, Position p) {
        MenuItem item = new MenuItem(label);
        item.getStyleClass().add(styleClass);

        boolean isCurrent = (p.getState() == target);
        boolean locked    = (p.getState() == PositionState.LOCKED);
        boolean zoneOk    = PositionState.isValidForZone(target, p.getZoneType());

        if (isCurrent) {
            item.setText("✓  " + label.substring(3));
            item.getStyleClass().add("quick-state-current");
            item.setDisable(true);
        } else if (locked || !zoneOk) {
            item.setDisable(true);
        } else {
            item.setOnAction(e -> quickSetState(p, target));
        }
        return item;
    }

    private void quickSetState(Position pos, PositionState newState) {
        String code = pos.getPositionCode();
        Position latest = positionService.getPosition(code);
        if (latest == null) { showAlert("库位 " + code + " 不存在"); return; }
        if (latest.getState() == PositionState.LOCKED) {
            showAlert("库位 " + code + " 被锁定，请先强制解锁"); return;
        }
        if (!PositionState.isValidForZone(newState, latest.getZoneType())) {
            showAlert((latest.getZoneType() != null ? latest.getZoneType().getDesc() : latest.getZoneCode()) + " 区域不允许状态 " + newState.getDesc()); return;
        }
        positionService.updateState(code, newState);
        System.out.println("[GUI→右键] " + code + " → " + newState.getDesc());
        refreshList();
        if (onRefresh != null) onRefresh.run();
    }

    // ==================== 复制 + Toast ====================

    private void onCopy(String code) {
        ClipboardContent content = new ClipboardContent();
        content.putString(code);
        Clipboard.getSystemClipboard().setContent(content);
        showCopyToast(code);
    }

    private void showCopyToast(String code) {
        copyToast.setText("已复制: " + code);
        copyToast.setOpacity(1.0);
        copyToast.setVisible(true);

        if (toastAnim != null) toastAnim.stop();

        FadeTransition hold = new FadeTransition(Duration.seconds(1.2), copyToast);
        hold.setFromValue(1.0);
        hold.setToValue(1.0);

        FadeTransition fadeOut = new FadeTransition(Duration.millis(300), copyToast);
        fadeOut.setFromValue(1.0);
        fadeOut.setToValue(0.0);
        fadeOut.setOnFinished(e -> copyToast.setVisible(false));

        toastAnim = new SequentialTransition(hold, fadeOut);
        toastAnim.play();
    }

    // ==================== 区域配置加载 ====================

    /** 从 ZoneTypeConfigService 重新加载区域配置，刷新下拉框数据 */
    private void reloadZoneConfigs() {
        if (zoneTypeConfigService == null) return;
        List<ZoneTypeConfig> configs = zoneTypeConfigService.getAll();
        if (configs.isEmpty()) return;

        Map<String, ZoneTypeConfig> newZoneLabelMap = new LinkedHashMap<>();
        Map<String, ZoneType> newLegacyMap = new LinkedHashMap<>();
        for (ZoneTypeConfig cfg : configs) {
            String label = cfg.getZoneName() + " (" + cfg.getZoneCode() + ")";
            newZoneLabelMap.put(label, cfg);
            // 同时建立到旧 ZoneType 枚举的映射（兼容 Position.zoneType 仍为枚举的现状）
            try {
                ZoneType zt = ZoneType.valueOf(cfg.getZoneCode());
                newLegacyMap.put(label, zt);
            } catch (IllegalArgumentException ignored) {
                // 数据库中有枚举不存在的区域编码，跳过旧枚举映射
            }
        }
        this.zoneLabelMap = newZoneLabelMap;
        this.legacyZoneLabelMap = newLegacyMap;

        // 刷新 UI 下拉框
        javafx.application.Platform.runLater(() -> {
            String oldFilter = filterZoneCombo.getValue();
            String oldZone = zoneCombo.getValue();
            filterZoneCombo.getItems().setAll("全部");
            filterZoneCombo.getItems().addAll(zoneLabelMap.keySet());
            filterZoneCombo.setValue(zoneLabelMap.containsKey(oldFilter) ? oldFilter : "全部");
            zoneCombo.getItems().setAll(zoneLabelMap.keySet());
            if (zoneLabelMap.containsKey(oldZone)) {
                zoneCombo.setValue(oldZone);
            } else if (!zoneLabelMap.isEmpty()) {
                zoneCombo.setValue(zoneLabelMap.keySet().iterator().next());
            }
        });
    }

    /** 区域变更时联动更新状态下拉框 */
    private void onZoneChanged() {
        String label = zoneCombo.getValue();
        rebuildStateComboForZone(label);
    }

    /** 根据所选区域重建状态下拉框（仅显示该区域允许的状态） */
    private void rebuildStateComboForZone(String zoneLabel) {
        String currentState = stateCombo.getValue();
        ZoneTypeConfig cfg = zoneLabel != null ? zoneLabelMap.get(zoneLabel) : null;
        Set<PositionState> allowed;
        if (cfg != null && cfg.getAllowedStates() != null && !cfg.getAllowedStates().isEmpty()) {
            allowed = cfg.getAllowedStates();
        } else {
            // 未找到配置时默认显示全部非 LOCKED 状态
            allowed = EnumSet.of(PositionState.FREE, PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS);
        }
        // LOCKED 不能手动设置，排除
        allowed = new LinkedHashSet<>(allowed);
        allowed.remove(PositionState.LOCKED);

        List<String> items = new ArrayList<>();
        for (PositionState st : allowed) {
            items.add(stateToLabel(st));
        }
        stateCombo.getItems().setAll(items);
        if (currentState != null && items.contains(currentState)) {
            stateCombo.setValue(currentState);
        } else if (!items.isEmpty()) {
            stateCombo.setValue(items.get(0));
        }
    }

    // ==================== 标签 ↔ 枚举转换 ====================

    private String zoneToLabel(ZoneType zone) {
        // 优先从数据库配置中查找匹配的标签
        for (Map.Entry<String, ZoneTypeConfig> e : zoneLabelMap.entrySet()) {
            if (e.getValue().getZoneCode().equals(zone.name())) return e.getKey();
        }
        // 兜底：使用旧枚举标签名
        return zone.getDesc() + " (" + zone.name() + ")";
    }

    private ZoneType labelToZone(String label) {
        return label != null ? legacyZoneLabelMap.get(label) : null;
    }

    private String stateToLabel(PositionState state) {
        if (state == null) return null;
        switch (state) {
            case FREE:           return "空闲 (FREE)";
            case HAS_RACK:       return "有空架 (HAS_RACK)";
            case HAS_RACK_GOODS: return "有货品 (HAS_RACK_GOODS)";
            case LOCKED:         return "锁定 (LOCKED)";
            default:             return state.name();
        }
    }

    private PositionState labelToState(String label) {
        if (label == null) return null;
        if (label.startsWith("空闲")) return PositionState.FREE;
        if (label.startsWith("有空架")) return PositionState.HAS_RACK;
        if (label.startsWith("有货品")) return PositionState.HAS_RACK_GOODS;
        if (label.startsWith("锁定")) return PositionState.LOCKED;
        return null;
    }

    /** 统计胶囊徽章 */
    private static Label statBadge(String text, String bgColor, String textColor) {
        Label b = new Label(" " + text + " ");
        b.setStyle("-fx-background-color: " + bgColor + "; -fx-text-fill: " + textColor + ";"
                + "-fx-font-size: 10px; -fx-font-weight: bold;"
                + "-fx-background-radius: 3; -fx-padding: 1 6;");
        return b;
    }
}
