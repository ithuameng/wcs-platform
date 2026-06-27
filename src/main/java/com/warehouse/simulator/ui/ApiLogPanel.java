package com.warehouse.simulator.ui;

import com.warehouse.simulator.config.SpringContextHolder;
import com.warehouse.simulator.entity.ApiLogEntity;
import com.warehouse.simulator.service.wms.ApiLogService;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 接口调用日志面板（WMS + RCS）
 *
 * 从 DB 查询 WmsController / RcsController 的接口调用历史，支持按时间范围、是否成功、关键字筛选。
 * 默认折叠，点击标题栏展开。行双击可查看完整请求/响应 JSON。
 */
public class ApiLogPanel {

    private final VBox pane;
    private VBox filterBox;
    private final VBox contentBox;
    private TableView<ApiLogEntity> table;
    private final Label summaryLabel;
    private final Label statsLabel;
    private Button queryBtn;
    private Button resetBtn;
    private DatePicker startPicker;
    private DatePicker endPicker;
    private ComboBox<String> resultCombo;
    private ComboBox<String> apiDescCombo;
    private TextField keywordField;
    private final ProgressIndicator loadingIndicator;
    private Label toggleLabel;
    private HBox titleBar;
    private Label title;

    private boolean expanded = false;

    /** 折叠态的隐藏样式 */
    private static final String STYLE_COLLAPSED_BAR =
            "-fx-cursor: hand; -fx-background-color: #080c14; -fx-background-radius: 3;";
    private static final String STYLE_COLLAPSED_TITLE =
            "-fx-text-fill: #334155; -fx-font-size: 11px;";
    private static final String STYLE_COLLAPSED_TOGGLE =
            "-fx-text-fill: #334155; -fx-font-size: 9px; -fx-font-family: 'Consolas', monospace;";

    /** 展开态的正常样式 */
    private static final String STYLE_EXPANDED_BAR =
            "-fx-cursor: hand; -fx-background-color: #0f172a; -fx-background-radius: 4 4 0 0;";
    private static final String STYLE_EXPANDED_TITLE =
            "-fx-text-fill: #e2e8f0; -fx-font-size: 13px; -fx-font-weight: bold;";
    private static final String STYLE_EXPANDED_TOGGLE =
            "-fx-text-fill: #38bdf8; -fx-font-size: 9px; -fx-font-family: 'Consolas', monospace;";

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");

    /** API描述映射（用于下拉框选项） */
    private static final Map<String, String> DESC_MAP = new LinkedHashMap<>();
    static {
        // WMS 接口
        DESC_MAP.put("bindRack",    "空架绑定仓位");
        DESC_MAP.put("bindPallet",  "托盘绑定仓位");
        DESC_MAP.put("unbindRack",  "空架解绑仓位");
        DESC_MAP.put("unbindPallet","托盘解绑仓位");
        DESC_MAP.put("inboundTask", "接收入库任务");
        DESC_MAP.put("outboundTask","接收出库任务");
        DESC_MAP.put("moveTask",    "接收移库任务");
        DESC_MAP.put("cancelTask",  "取消任务");
        // RCS 接口
        DESC_MAP.put("rcsTaskResultBack",      "RCS指令任务回传");
        DESC_MAP.put("rcsPickPlacePermission",  "取卸货权限申请");
    }

    public ApiLogPanel() {
        // —— 主容器 ——
        pane = new VBox(0);
        pane.setPadding(new Insets(0));
        pane.getStyleClass().add("panel-card");

        // —— 标题栏（默认折叠态：极窄隐藏条） ——
        titleBar = new HBox(10);
        titleBar.setAlignment(Pos.CENTER_LEFT);
        titleBar.setPadding(new Insets(3, 10, 3, 10));
        titleBar.setStyle(STYLE_COLLAPSED_BAR);

        toggleLabel = new Label("▶");
        toggleLabel.setStyle(STYLE_COLLAPSED_TOGGLE);

        title = new Label("接口调用日志");
        title.setStyle(STYLE_COLLAPSED_TITLE);

        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);

        loadingIndicator = new ProgressIndicator();
        loadingIndicator.setPrefSize(16, 16);
        loadingIndicator.setVisible(false);

        titleBar.getChildren().addAll(toggleLabel, title, titleSpacer, loadingIndicator);

        // —— 筛选栏（默认隐藏） ——
        filterBox = buildFilterBar();
        filterBox.setVisible(false);
        filterBox.setManaged(false);

        // —— 结果区 ——
        contentBox = new VBox(4);
        contentBox.setVisible(false);
        contentBox.setManaged(false);

        table = buildTable();

        // 摘要 & 统计行
        HBox bottomBar = new HBox(12);
        bottomBar.setAlignment(Pos.CENTER_LEFT);
        bottomBar.setPadding(new Insets(4, 0, 0, 0));
        summaryLabel = new Label("");
        summaryLabel.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        statsLabel = new Label("");
        statsLabel.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        Region bottomSpacer = new Region();
        HBox.setHgrow(bottomSpacer, Priority.ALWAYS);

        bottomBar.getChildren().addAll(summaryLabel, bottomSpacer, statsLabel);

        contentBox.getChildren().addAll(table, bottomBar);
        VBox.setVgrow(table, Priority.ALWAYS);

        pane.getChildren().addAll(titleBar, filterBox, contentBox);
        VBox.setVgrow(contentBox, Priority.ALWAYS);

        // 标题栏点击折叠/展开
        titleBar.setOnMouseClicked(e -> {
            expanded = !expanded;
            filterBox.setVisible(expanded);
            filterBox.setManaged(expanded);
            contentBox.setVisible(expanded);
            contentBox.setManaged(expanded);
            if (expanded) {
                titleBar.setPadding(new Insets(9, 12, 9, 12));
                titleBar.setStyle(STYLE_EXPANDED_BAR);
                title.setStyle(STYLE_EXPANDED_TITLE);
                toggleLabel.setStyle(STYLE_EXPANDED_TOGGLE);
                toggleLabel.setText("▼");
                pane.setPadding(new Insets(5));
                pane.setSpacing(3);
                VBox.setVgrow(pane, Priority.ALWAYS);
                resetBtn.fire();
            } else {
                titleBar.setPadding(new Insets(3, 10, 3, 10));
                titleBar.setStyle(STYLE_COLLAPSED_BAR);
                title.setStyle(STYLE_COLLAPSED_TITLE);
                toggleLabel.setStyle(STYLE_COLLAPSED_TOGGLE);
                toggleLabel.setText("▶");
                pane.setPadding(new Insets(0));
                pane.setSpacing(0);
                VBox.setVgrow(pane, Priority.NEVER);
            }
        });
    }

    private VBox buildFilterBar() {
        VBox bar = new VBox(6);
        bar.setPadding(new Insets(8, 10, 2, 10));
        bar.setStyle("-fx-background-color: #111827; -fx-border-color: #1e2d45; " +
                "-fx-border-width: 1; -fx-border-radius: 4; -fx-background-radius: 4;");

        HBox row1 = new HBox(10);
        row1.setAlignment(Pos.CENTER_LEFT);

        Label l1 = filterLabel("时间:");
        startPicker = new DatePicker(LocalDate.now());
        styleDatePicker(startPicker);
        Label lSep = new Label("—");
        lSep.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        endPicker = new DatePicker(LocalDate.now());
        styleDatePicker(endPicker);

        Label l2 = filterLabel("结果:");
        resultCombo = new ComboBox<>(FXCollections.observableArrayList("全部", "成功", "失败"));
        resultCombo.getSelectionModel().selectFirst();
        styleCombo(resultCombo, 80);

        Label lApi = filterLabel("接口:");
        apiDescCombo = new ComboBox<>();
        apiDescCombo.getItems().add("全部");
        DESC_MAP.values().forEach(apiDescCombo.getItems()::add);
        apiDescCombo.getSelectionModel().selectFirst();
        styleCombo(apiDescCombo, 120);

        Label l3 = filterLabel("关键字:");
        keywordField = new TextField();
        keywordField.setPromptText("路径/描述/请求体");
        keywordField.setPrefWidth(130);
        keywordField.setStyle("-fx-background-color: #1a2030; -fx-text-fill: #e2e8f0; " +
                "-fx-border-color: #2d3a50; -fx-border-radius: 4; -fx-background-radius: 4; " +
                "-fx-font-size: 11px; -fx-padding: 4 6;");

        Region sp1 = new Region();
        HBox.setHgrow(sp1, Priority.ALWAYS);

        queryBtn = new Button("查询");
        queryBtn.getStyleClass().add("btn-primary");
        queryBtn.setStyle("-fx-font-size: 11px; -fx-padding: 5 16;");
        queryBtn.setOnAction(e -> doQuery());

        resetBtn = new Button("重置");
        resetBtn.getStyleClass().add("btn-secondary");
        resetBtn.setStyle("-fx-font-size: 11px; -fx-padding: 5 14;");
        resetBtn.setOnAction(e -> {
            startPicker.setValue(LocalDate.now());
            endPicker.setValue(LocalDate.now());
            resultCombo.getSelectionModel().selectFirst();
            apiDescCombo.getSelectionModel().selectFirst();
            keywordField.clear();
            doQuery();
        });

        row1.getChildren().addAll(l1, startPicker, lSep, endPicker, l2, resultCombo, lApi, apiDescCombo, l3, keywordField, sp1, queryBtn, resetBtn);
        bar.getChildren().add(row1);
        return bar;
    }

    private TableView<ApiLogEntity> buildTable() {
        TableView<ApiLogEntity> tv = new TableView<>();
        tv.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tv.setMinHeight(160);
        tv.setPrefHeight(400);
        tv.getStyleClass().add("history-table");
        tv.setStyle(
                "-fx-background-color: #111827; -fx-border-color: #1e2d45; " +
                "-fx-border-radius: 4; -fx-background-radius: 4; " +
                "-fx-selection-bar: #1e3a5f; -fx-selection-bar-non-focused: #1a2d4a; " +
                "-fx-control-inner-background-alt: #0f172a; " +
                "-fx-cell-size: 28; -fx-font-size: 11px; " +
                "-fx-table-cell-border-color: transparent;");
        tv.setRowFactory(t -> {
            TableRow<ApiLogEntity> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    showDetail(row.getItem());
                }
            });
            row.setOnMouseEntered(e -> {
                if (!row.isEmpty() && !row.isSelected()) {
                    row.setStyle("-fx-background-color: #1a2d4a;");
                }
            });
            row.setOnMouseExited(e -> {
                if (!row.isSelected()) {
                    row.setStyle("");
                }
            });
            row.selectedProperty().addListener((obs, was, isNow) -> {
                if (isNow) {
                    row.setStyle("-fx-background-color: #1e3a5f; -fx-text-background-color: #e2e8f0;");
                } else {
                    row.setStyle("");
                }
            });
            return row;
        });

        // 序号
        TableColumn<ApiLogEntity, Integer> idxCol = new TableColumn<>("#");
        idxCol.setCellFactory(col -> new TableCell<ApiLogEntity, Integer>() {
            @Override protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setText(null); return; }
                setText(String.valueOf(getIndex() + 1));
                setStyle("-fx-alignment: CENTER;");
            }
        });
        idxCol.setPrefWidth(32);
        idxCol.setMinWidth(32);
        idxCol.setMaxWidth(38);
        idxCol.setSortable(false);

        // 调用时间
        TableColumn<ApiLogEntity, String> timeCol = new TableColumn<>("调用时间");
        timeCol.setCellValueFactory(data -> {
            LocalDateTime t = data.getValue().getCreateTime();
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> t != null ? t.format(DT_FMT) : "-");
        });
        timeCol.setPrefWidth(115);
        timeCol.setStyle("-fx-alignment: CENTER;");

        // API路径
        TableColumn<ApiLogEntity, String> pathCol = new TableColumn<>("API路径");
        pathCol.setCellValueFactory(new PropertyValueFactory<>("apiPath"));
        pathCol.setPrefWidth(180);
        pathCol.setStyle("-fx-alignment: CENTER-LEFT; -fx-padding: 0 0 0 8;");

        // 描述
        TableColumn<ApiLogEntity, String> descCol = new TableColumn<>("描述");
        descCol.setCellValueFactory(new PropertyValueFactory<>("apiDesc"));
        descCol.setPrefWidth(100);
        descCol.setStyle("-fx-alignment: CENTER;");

        // 结果
        TableColumn<ApiLogEntity, Integer> resultCol = new TableColumn<>("结果");
        resultCol.setCellValueFactory(new PropertyValueFactory<>("success"));
        resultCol.setPrefWidth(55);
        resultCol.setCellFactory(c -> new TableCell<ApiLogEntity, Integer>() {
            @Override protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                if (item == 1) {
                    setText("✓ 成功");
                    setStyle("-fx-text-fill: #22c55e; -fx-font-weight: bold; -fx-alignment: CENTER;");
                } else {
                    setText("✗ 失败");
                    setStyle("-fx-text-fill: #ef4444; -fx-font-weight: bold; -fx-alignment: CENTER;");
                }
            }
        });

        // 耗时
        TableColumn<ApiLogEntity, Integer> durCol = new TableColumn<>("耗时");
        durCol.setCellValueFactory(new PropertyValueFactory<>("durationMs"));
        durCol.setPrefWidth(60);
        durCol.setCellFactory(c -> new TableCell<ApiLogEntity, Integer>() {
            @Override protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(item + "ms");
                String color = item < 100 ? "#22c55e" : item < 500 ? "#f59e0b" : "#ef4444";
                setStyle("-fx-text-fill: " + color + "; -fx-alignment: CENTER;");
            }
        });

        // 请求体（截断显示）
        TableColumn<ApiLogEntity, String> reqCol = new TableColumn<>("请求体");
        reqCol.setCellValueFactory(data -> {
            String body = data.getValue().getRequestBody();
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> body != null ? truncateStr(body, 60) : "-");
        });
        reqCol.setPrefWidth(160);
        reqCol.setStyle("-fx-alignment: CENTER-LEFT; -fx-padding: 0 0 0 6;");

        // 错误信息
        TableColumn<ApiLogEntity, String> errCol = new TableColumn<>("错误信息");
        errCol.setCellValueFactory(new PropertyValueFactory<>("errorMessage"));
        errCol.setPrefWidth(150);
        errCol.setCellFactory(c -> new TableCell<ApiLogEntity, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(truncateStr(item, 40));
                setStyle("-fx-text-fill: #f87171; -fx-alignment: CENTER-LEFT; -fx-padding: 0 0 0 6;");
            }
        });

        // 详情按钮列
        TableColumn<ApiLogEntity, Void> actCol = new TableColumn<>("");
        actCol.setCellFactory(c -> new TableCell<ApiLogEntity, Void>() {
            private final Button detailBtn = new Button("详情");
            {
                detailBtn.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #60a5fa; " +
                        "-fx-font-size: 10px; -fx-padding: 1 8; -fx-background-radius: 3; -fx-cursor: hand;");
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                ApiLogEntity log = getTableView().getItems().get(getIndex());
                detailBtn.setOnAction(e -> showDetail(log));
                setGraphic(detailBtn);
                setStyle("-fx-alignment: CENTER;");
            }
        });
        actCol.setPrefWidth(50);
        actCol.setMinWidth(50);
        actCol.setMaxWidth(50);
        actCol.setSortable(false);

        tv.getColumns().addAll(idxCol, timeCol, pathCol, descCol, resultCol, durCol, reqCol, errCol, actCol);
        return tv;
    }

    private void doQuery() {
        loadingIndicator.setVisible(true);
        queryBtn.setDisable(true);

        new Thread(() -> {
            try {
                ApiLogService service = SpringContextHolder.getBean(ApiLogService.class);
                LocalDateTime s = startPicker.getValue() != null ?
                        startPicker.getValue().atStartOfDay() : null;
                LocalDateTime e = endPicker.getValue() != null ?
                        endPicker.getValue().atTime(LocalTime.MAX) : null;

                Integer success = null;
                String rs = resultCombo.getValue();
                if ("成功".equals(rs)) success = 1;
                else if ("失败".equals(rs)) success = 0;

                String apiDesc = apiDescCombo.getValue();
                if ("全部".equals(apiDesc)) apiDesc = null;

                String kw = keywordField.getText();
                if (kw != null && kw.trim().isEmpty()) kw = null;

                List<ApiLogEntity> list = service.query(s, e, success, kw, apiDesc, 500);

                long countSuccess = list.stream().filter(l -> l.getSuccess() == 1).count();
                long countFail = list.size() - countSuccess;
                double avgDur = list.stream()
                        .filter(l -> l.getDurationMs() != null)
                        .mapToInt(ApiLogEntity::getDurationMs)
                        .average().orElse(0);

                Platform.runLater(() -> {
                    table.setItems(FXCollections.observableArrayList(list));
                    summaryLabel.setText("共 " + list.size() + " 条");
                    statsLabel.setText(String.format(
                            "✓ 成功: %d  |  ✗ 失败: %d  |  平均耗时: %.0fms",
                            countSuccess, countFail, avgDur));
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    summaryLabel.setText("查询失败: " + ex.getMessage());
                    summaryLabel.setStyle("-fx-text-fill: #ef4444; -fx-font-size: 11px;");
                });
            } finally {
                Platform.runLater(() -> {
                    loadingIndicator.setVisible(false);
                    queryBtn.setDisable(false);
                });
            }
        }, "api-log-query").start();
    }


    /** 查看接口调用详情 */
    private void showDetail(ApiLogEntity log) {
        Stage detailStage = new Stage();
        detailStage.initModality(Modality.NONE);
        detailStage.setTitle("接口调用详情");

        VBox root = new VBox(0);
        root.setStyle("-fx-background-color: #0b1120;");

        // ===== 顶部标题栏 =====
        VBox topBar = new VBox(10);
        topBar.setPadding(new Insets(16, 20, 14, 20));
        topBar.setStyle("-fx-background-color: #0f172a; -fx-border-color: #1e293b; -fx-border-width: 0 0 1 0;");

        String resultText = log.getSuccess() == 1 ? "成功" : "失败";
        String resultColor = log.getSuccess() == 1 ? "#22c55e" : "#ef4444";
        Label pathLabel = new Label(log.getApiPath());
        pathLabel.setStyle("-fx-text-fill: #f1f5f9; -fx-font-size: 16px; -fx-font-weight: bold;");
        Label resultBadge = UiKit.badge(resultText, resultColor);
        HBox titleRow = new HBox(10, pathLabel, resultBadge);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        HBox cardsRow = new HBox(12);
        cardsRow.getChildren().addAll(
                infoCard("描述", log.getApiDesc() != null ? log.getApiDesc() : "-", "#94a3b8"),
                infoCard("调用时间", log.getCreateTime() != null ? log.getCreateTime().format(DT_FMT) : "-", "#94a3b8"),
                infoCard("耗时", log.getDurationMs() != null ? log.getDurationMs() + " ms" : "-",
                        log.getDurationMs() != null && log.getDurationMs() < 100 ? "#22c55e" :
                        log.getDurationMs() != null && log.getDurationMs() < 500 ? "#f59e0b" : "#ef4444")
        );
        topBar.getChildren().addAll(titleRow, cardsRow);

        // ===== 自定义分段按钮切换器 =====
        boolean hasReq = log.getRequestBody() != null && !log.getRequestBody().isEmpty();
        boolean hasResp = log.getResponseBody() != null && !log.getResponseBody().isEmpty();
        boolean hasErr = log.getErrorMessage() != null && !log.getErrorMessage().isEmpty();

        HBox segmentBar = new HBox(0);
        segmentBar.setPadding(new Insets(10, 20, 0, 20));
        segmentBar.setStyle("-fx-background-color: #0b1120;");

        ToggleGroup group = new ToggleGroup();
        StackPane contentStack = new StackPane();
        contentStack.setStyle("-fx-background-color: #0b1120;");

        if (hasReq) {
            ToggleButton btn = segmentBtn("请求体", "#fbbf24", group);
            VBox panel = buildDetailContent("#fbbf24", log.getRequestBody());
            panel.setVisible(false);
            contentStack.getChildren().add(panel);
            if (segmentBar.getChildren().isEmpty()) {
                btn.setSelected(true);
                panel.setVisible(true);
            }
            btn.selectedProperty().addListener((obs, ov, nv) -> panel.setVisible(nv));
            segmentBar.getChildren().add(btn);
        }
        if (hasResp) {
            ToggleButton btn = segmentBtn("响应体", "#67e8f9", group);
            VBox panel = buildDetailContent("#67e8f9", log.getResponseBody());
            panel.setVisible(false);
            contentStack.getChildren().add(panel);
            if (segmentBar.getChildren().isEmpty()) {
                btn.setSelected(true);
                panel.setVisible(true);
            }
            btn.selectedProperty().addListener((obs, ov, nv) -> panel.setVisible(nv));
            segmentBar.getChildren().add(btn);
        }
        if (hasErr) {
            ToggleButton btn = segmentBtn("错误信息", "#ef4444", group);
            VBox panel = buildDetailContent("#ef4444", log.getErrorMessage());
            panel.setVisible(false);
            contentStack.getChildren().add(panel);
            if (segmentBar.getChildren().isEmpty()) {
                btn.setSelected(true);
                panel.setVisible(true);
            }
            btn.selectedProperty().addListener((obs, ov, nv) -> panel.setVisible(nv));
            segmentBar.getChildren().add(btn);
        }

        // ===== 底部按钮栏 =====
        HBox btnBox = new HBox(10);
        btnBox.setAlignment(Pos.CENTER_RIGHT);
        btnBox.setPadding(new Insets(10, 20, 14, 20));
        btnBox.setStyle("-fx-background-color: #0f172a; -fx-border-color: #1e293b; -fx-border-width: 1 0 0 0;");

        Button copyBtn = new Button("复制内容");
        copyBtn.setFocusTraversable(false);
        styleActionBtn(copyBtn, "#1e293b", "#94a3b8");
        copyBtn.setOnAction(e -> {
            StringBuilder sb = new StringBuilder();
            if (hasReq) sb.append("=== 请求体 ===\n").append(log.getRequestBody()).append("\n\n");
            if (hasResp) sb.append("=== 响应体 ===\n").append(log.getResponseBody()).append("\n\n");
            if (hasErr) sb.append("=== 错误信息 ===\n").append(log.getErrorMessage());
            javafx.scene.input.Clipboard.getSystemClipboard()
                    .setContent(new javafx.scene.input.ClipboardContent() {{ putString(sb.toString()); }});
            copyBtn.setText("已复制 ✓");
            copyBtn.setStyle("-fx-background-color: #14532d; -fx-text-fill: #22c55e; "
                    + "-fx-font-size: 12px; -fx-padding: 7 20; -fx-background-radius: 6; "
                    + "-fx-cursor: hand; -fx-font-weight: bold;");
        });

        Button closeBtn = new Button("关闭");
        closeBtn.setFocusTraversable(false);
        styleActionBtn(closeBtn, "#1e293b", "#cbd5e1");
        closeBtn.setOnAction(e -> detailStage.close());
        btnBox.getChildren().addAll(copyBtn, closeBtn);

        root.getChildren().addAll(topBar, segmentBar, contentStack, btnBox);
        VBox.setVgrow(contentStack, Priority.ALWAYS);

        Scene scene = new Scene(root, 640, 520);
        detailStage.setScene(scene);
        detailStage.setResizable(true);
        detailStage.setMinWidth(500);
        detailStage.setMinHeight(380);
        detailStage.show();
    }

    /** 分段按钮（替代 Tab） */
    private ToggleButton segmentBtn(String text, String accentColor, ToggleGroup group) {
        ToggleButton btn = new ToggleButton(text);
        btn.setToggleGroup(group);
        btn.setFocusTraversable(false);
        String base = "-fx-background-color: #111827; -fx-text-fill: #64748b; " +
                "-fx-font-size: 12px; -fx-font-weight: bold; -fx-padding: 8 18; " +
                "-fx-background-radius: 6 6 0 0; -fx-border-color: #1e293b; " +
                "-fx-border-width: 1 1 1 1; -fx-cursor: hand;";
        String selected = "-fx-background-color: #0f172a; -fx-text-fill: " + accentColor + "; " +
                "-fx-font-size: 12px; -fx-font-weight: bold; -fx-padding: 8 18; " +
                "-fx-background-radius: 6 6 0 0; -fx-border-color: " + accentColor + " #1e293b #0f172a #1e293b; " +
                "-fx-border-width: 2 1 1 1; -fx-cursor: hand;";
        btn.setStyle(base);
        btn.selectedProperty().addListener((obs, ov, nv) ->
                btn.setStyle(nv ? selected : base));
        btn.setOnMouseEntered(e -> {
            if (!btn.isSelected())
                btn.setStyle("-fx-background-color: #1a2332; -fx-text-fill: #94a3b8; " +
                        "-fx-font-size: 12px; -fx-font-weight: bold; -fx-padding: 8 18; " +
                        "-fx-background-radius: 6 6 0 0; -fx-border-color: #334155; " +
                        "-fx-border-width: 1 1 1 1; -fx-cursor: hand;");
        });
        btn.setOnMouseExited(e -> {
            if (!btn.isSelected()) btn.setStyle(base);
        });
        return btn;
    }

    /** 构建详情内容面板 */
    private VBox buildDetailContent(String accentColor, String content) {
        VBox panel = new VBox();
        panel.setPadding(new Insets(0, 20, 0, 20));
        panel.setStyle("-fx-background-color: #0f172a; -fx-border-color: #1e293b; " +
                "-fx-border-width: 1 0 1 0;");

        // 格式化 JSON
        String displayText = UiKit.formatJson(content);

        Label bodyLabel = new Label(displayText);
        bodyLabel.setWrapText(true);
        bodyLabel.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px; " +
                "-fx-font-family: 'Consolas', 'Courier New', monospace; " +
                "-fx-background-color: #0b1120; -fx-padding: 14 16; " +
                "-fx-background-radius: 4; -fx-border-color: " + accentColor + "33; " +
                "-fx-border-width: 0 0 0 3;");

        ScrollPane codeScroll = new ScrollPane(bodyLabel);
        codeScroll.setFitToWidth(true);
        codeScroll.setStyle("-fx-background: #0b1120; -fx-background-color: #0b1120; " +
                "-fx-border-color: transparent; -fx-padding: 12 0 12 0;");
        VBox.setVgrow(codeScroll, Priority.ALWAYS);
        panel.getChildren().add(codeScroll);
        VBox.setVgrow(panel, Priority.ALWAYS);
        return panel;
    }

    /** 信息卡片 */
    private VBox infoCard(String label, String value, String valueColor) {
        VBox card = new VBox(4);
        card.setPadding(new Insets(8, 14, 8, 14));
        card.setStyle("-fx-background-color: #111827; -fx-background-radius: 6; " +
                "-fx-border-color: #1e293b; -fx-border-width: 1; -fx-border-radius: 6;");
        card.setMinWidth(120);
        HBox.setHgrow(card, Priority.ALWAYS);

        Label titleLbl = new Label(label);
        titleLbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10px;");
        Label valueLbl = new Label(value);
        valueLbl.setStyle("-fx-text-fill: " + valueColor + "; -fx-font-size: 12px; -fx-font-weight: bold;");

        card.getChildren().addAll(titleLbl, valueLbl);
        return card;
    }

    /** 操作按钮样式 */
    private void styleActionBtn(Button btn, String bg, String fg) {
        btn.setStyle("-fx-background-color: " + bg + "; -fx-text-fill: " + fg + "; "
                + "-fx-font-size: 12px; -fx-padding: 7 20; -fx-background-radius: 6; "
                + "-fx-cursor: hand; -fx-font-weight: bold;");
        btn.setOnMouseEntered(e -> btn.setStyle("-fx-background-color: #334155; "
                + "-fx-text-fill: #f1f5f9; -fx-font-size: 12px; -fx-padding: 7 20; "
                + "-fx-background-radius: 6; -fx-cursor: hand; -fx-font-weight: bold;"));
        btn.setOnMouseExited(e -> btn.setStyle("-fx-background-color: " + bg + "; "
                + "-fx-text-fill: " + fg + "; -fx-font-size: 12px; -fx-padding: 7 20; "
                + "-fx-background-radius: 6; -fx-cursor: hand; -fx-font-weight: bold;"));
    }

    // ==================== 工具方法 (delegate to UiKit) ====================

    private Label filterLabel(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        return l;
    }

    private void styleDatePicker(DatePicker dp) {
        dp.setStyle("-fx-background-color: #1a2030; -fx-text-fill: #e2e8f0; " +
                "-fx-border-color: #2d3a50; -fx-border-radius: 4; -fx-background-radius: 4;");
        dp.setPrefWidth(130);
        dp.getEditor().setStyle("-fx-background-color: #1a2030; -fx-text-fill: #e2e8f0;");
    }

    private void styleCombo(ComboBox<?> cb, int width) {
        cb.setPrefWidth(width);
        cb.setStyle("-fx-background-color: #1a2030; -fx-text-fill: #e2e8f0; " +
                "-fx-border-color: #2d3a50; -fx-border-radius: 4; -fx-background-radius: 4;");
    }

    private static String truncateStr(String s, int maxLen) { return UiKit.truncateStr(s, maxLen); }

    /** 强制展开面板（供弹窗调用） */
    public void expand() {
        if (expanded) return;
        expanded = true;
        filterBox.setVisible(true);
        filterBox.setManaged(true);
        contentBox.setVisible(true);
        contentBox.setManaged(true);
        titleBar.setPadding(new Insets(9, 12, 9, 12));
        titleBar.setStyle(STYLE_EXPANDED_BAR);
        title.setStyle(STYLE_EXPANDED_TITLE);
        toggleLabel.setStyle(STYLE_EXPANDED_TOGGLE);
        toggleLabel.setText("▼");
        pane.setPadding(new Insets(5));
        pane.setSpacing(3);
        VBox.setVgrow(pane, Priority.ALWAYS);
        resetBtn.fire();
    }

    /** 设置为弹窗模式：去掉折叠交互，标题栏变为纯静态头部 */
    public void setPopupMode() {
        titleBar.setOnMouseClicked(null);
        titleBar.setStyle("-fx-cursor: default; -fx-background-color: #0f172a; -fx-background-radius: 4 4 0 0;");
        toggleLabel.setVisible(false);
        expand();
    }

    public Pane getPane() {
        return pane;
    }
}
