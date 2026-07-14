package com.warehouse.wcs.ui;

import com.warehouse.wcs.config.SpringContextHolder;
import com.warehouse.wcs.entity.TaskPlanEntity;
import com.warehouse.wcs.entity.TaskStepEntity;
import com.warehouse.wcs.service.task.TaskHistoryService;
import com.warehouse.wcs.service.task.TaskHistoryService.HistorySummary;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.util.Duration;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 任务历史查询面板
 *
 * 从 DB 查询已完成/已取消/失败的历史任务，支持按时间范围、任务类型、状态筛选。
 * 展示任务耗时统计，行点击可展开步骤详情。
 */
public class TaskHistoryPanel {

    private final VBox pane;
    private VBox filterBox;
    private final VBox contentBox;
    private TableView<HistorySummary> table;
    private final Label summaryLabel;
    private final Label statsLabel;
    private Button queryBtn;
    private Button resetBtn;
    private TextField taskNoField;
    private DatePicker startPicker;
    private DatePicker endPicker;
    private ComboBox<String> typeCombo;
    private ComboBox<String> statusCombo;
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
    private static final DateTimeFormatter DUR_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public TaskHistoryPanel() {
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

        title = new Label("任务历史查询");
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

        // TableView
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

        // 单行：时间 + 类型 + 状态 + 任务号 + 按钮
        HBox row1 = new HBox(10);
        row1.setAlignment(Pos.CENTER_LEFT);

        Label l1 = filterLabel("时间:");
        startPicker = new DatePicker(LocalDate.now());
        styleDatePicker(startPicker);
        Label lSep = new Label("—");
        lSep.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        endPicker = new DatePicker(LocalDate.now());
        styleDatePicker(endPicker);

        Label l2 = filterLabel("类型:");
        typeCombo = new ComboBox<>(FXCollections.observableArrayList("全部", "入库", "出库", "补空架", "移库"));
        typeCombo.getSelectionModel().selectFirst();
        styleCombo(typeCombo, 80);

        Label l3 = filterLabel("状态:");
        statusCombo = new ComboBox<>(FXCollections.observableArrayList("全部", "DONE", "FAILED", "CANCELLED"));
        statusCombo.getSelectionModel().selectFirst();
        // 状态中文映射
        statusCombo.setConverter(new StringConverter<String>() {
            @Override public String toString(String s) {
                if (s == null || "全部".equals(s)) return "全部";
                switch (s) { case "DONE": return "DONE (已完成)"; case "FAILED": return "FAILED (失败)"; case "CANCELLED": return "CANCELLED (已取消)"; }
                return s;
            }
            @Override public String fromString(String s) { return s; }
        });
        styleCombo(statusCombo, 120);

        Label l4 = filterLabel("任务号:");
        taskNoField = new TextField();
        taskNoField.setPromptText("输入任务号模糊搜索");
        taskNoField.setPrefWidth(120);
        taskNoField.setStyle("-fx-background-color: #1a2030; -fx-text-fill: #e2e8f0; " +
                "-fx-border-color: #2d3a50; -fx-border-radius: 4; -fx-background-radius: 4; " +
                "-fx-font-size: 11px; -fx-padding: 4 6;");

        Region sp1 = new Region();
        HBox.setHgrow(sp1, Priority.ALWAYS);

        queryBtn = new Button("🔍 查询");
        queryBtn.getStyleClass().add("btn-primary");
        queryBtn.setStyle("-fx-font-size: 11px; -fx-padding: 5 16;");
        queryBtn.setOnAction(e -> doQuery());

        resetBtn = new Button("重置");
        resetBtn.getStyleClass().add("btn-secondary");
        resetBtn.setStyle("-fx-font-size: 11px; -fx-padding: 5 14;");
        resetBtn.setOnAction(e -> {
            startPicker.setValue(LocalDate.now());
            endPicker.setValue(LocalDate.now());
            taskNoField.clear();
            typeCombo.getSelectionModel().selectFirst();
            statusCombo.getSelectionModel().selectFirst();
            doQuery();
        });

        row1.getChildren().addAll(l1, startPicker, lSep, endPicker, l2, typeCombo, l3, statusCombo, l4, taskNoField, sp1, queryBtn, resetBtn);
        bar.getChildren().add(row1);
        return bar;
    }

    private TableView<HistorySummary> buildTable() {
        TableView<HistorySummary> tv = new TableView<>();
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
            TableRow<HistorySummary> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    showHistoryDetail(row.getItem());
                }
            });
            // 修复选中行变黑：覆盖默认选中样式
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

        // 序号列
        TableColumn<HistorySummary, Integer> idxCol = new TableColumn<>("#");
        idxCol.setCellFactory(col -> new TableCell<HistorySummary, Integer>() {
            @Override protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setText(null); return; }
                setText(String.valueOf(getIndex() + 1));
                setStyle("-fx-alignment: CENTER;");
            }
        });
        idxCol.setPrefWidth(35);
        idxCol.setMinWidth(35);
        idxCol.setMaxWidth(40);
        idxCol.setSortable(false);

        // 任务号
        TableColumn<HistorySummary, String> noCol = colCenter("任务号", "taskNo", 140);
        // 任务类型
        TableColumn<HistorySummary, String> typeCol = colCenter("类型", "taskType", 80);
        typeCol.setCellFactory(c -> new TableCell<HistorySummary, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(item);
                Color color = UiKit.getTypeColor(item);
                setStyle("-fx-text-fill: " + UiKit.toHex(color) + "; -fx-font-weight: bold; -fx-alignment: CENTER;");
            }
        });
        // 状态
        TableColumn<HistorySummary, String> stCol = colCenter("状态", "status", 80);
        stCol.setCellFactory(c -> new TableCell<HistorySummary, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                String text = item;
                String color;
                switch (item) {
                    case "DONE":      text = "✓ 已完成"; color = "#22c55e"; break;
                    case "FAILED":    text = "✗ 失败";   color = "#ef4444"; break;
                    case "CANCELLED": text = "⊘ 已取消"; color = "#a855f7"; break;
                    default:          color = "#64748b";
                }
                setText(text);
                setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold; -fx-alignment: CENTER;");
            }
        });
        // 进度
        TableColumn<HistorySummary, String> progCol = new TableColumn<>("进度");
        progCol.setCellValueFactory(data -> {
            HistorySummary s = data.getValue();
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> s.doneSteps + "/" + s.getTotalSteps());
        });
        progCol.setPrefWidth(55);
        progCol.setMinWidth(50);
        progCol.setStyle("-fx-alignment: CENTER;");

        // 开始时间
        TableColumn<HistorySummary, String> timeCol = new TableColumn<>("开始时间");
        timeCol.setCellValueFactory(data -> {
            LocalDateTime t = data.getValue().getCreateTime();
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> t != null ? t.format(DT_FMT) : "-");
        });
        timeCol.setPrefWidth(125);
        timeCol.setStyle("-fx-alignment: CENTER;");

        // 耗时
        TableColumn<HistorySummary, String> durCol = new TableColumn<>("耗时");
        durCol.setCellValueFactory(data -> {
            Long d = data.getValue().durationSeconds;
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> d != null ? formatDuration(d) : "-");
        });
        durCol.setPrefWidth(70);
        durCol.setStyle("-fx-alignment: CENTER;");

        // 源位置
        TableColumn<HistorySummary, String> fromCol = new TableColumn<>("源位置");
        fromCol.setCellValueFactory(new PropertyValueFactory<>("fromCode"));
        fromCol.setPrefWidth(90);
        fromCol.setStyle("-fx-alignment: CENTER;");
        fromCol.setCellFactory(c -> new TableCell<HistorySummary, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText("-"); setStyle("-fx-alignment: CENTER; -fx-text-fill: #475569;"); return; }
                setText(item);
                setStyle("-fx-text-fill: #f59e0b; -fx-font-size: 10px; -fx-alignment: CENTER;");
            }
        });

        // 目标位置
        TableColumn<HistorySummary, String> toCol = new TableColumn<>("目标位置");
        toCol.setCellValueFactory(new PropertyValueFactory<>("toCode"));
        toCol.setPrefWidth(90);
        toCol.setStyle("-fx-alignment: CENTER;");
        toCol.setCellFactory(c -> new TableCell<HistorySummary, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText("-"); setStyle("-fx-alignment: CENTER; -fx-text-fill: #475569;"); return; }
                setText(item);
                setStyle("-fx-text-fill: #22c55e; -fx-font-size: 10px; -fx-alignment: CENTER;");
            }
        });

        // 任务来源（最后一列，操作列之前）
        TableColumn<HistorySummary, String> srcCol = new TableColumn<>("来源");
        srcCol.setPrefWidth(80);
        srcCol.setMinWidth(70);
        srcCol.setCellValueFactory(data -> {
            TaskPlanEntity p = data.getValue().plan;
            String s = (p != null) ? p.getSource() : null;
            return javafx.beans.binding.Bindings.createStringBinding(() -> s);
        });
        srcCol.setCellFactory(c -> new TableCell<HistorySummary, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText("-"); setStyle("-fx-alignment: CENTER; -fx-text-fill: #475569;"); return; }
                setText(item);
                String color;
                switch (item) {
                    case "WMS":    color = "#3b82f6"; break;
                    case "MANUAL": color = "#f59e0b"; break;
                    default:       color = "#64748b"; // SYSTEM
                }
                setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold; -fx-alignment: CENTER;");
            }
        });

        // 详情按钮列
        TableColumn<HistorySummary, Void> actCol = new TableColumn<>("");
        actCol.setCellFactory(c -> new TableCell<HistorySummary, Void>() {
            private final Button detailBtn = new Button("详情");
            {
                detailBtn.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #60a5fa; " +
                        "-fx-font-size: 10px; -fx-padding: 1 8; -fx-background-radius: 3; -fx-cursor: hand;");
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                HistorySummary s = getTableView().getItems().get(getIndex());
                detailBtn.setOnAction(e -> showHistoryDetail(s));
                setGraphic(detailBtn);
                setStyle("-fx-alignment: CENTER;");
            }
        });
        actCol.setPrefWidth(50);
        actCol.setMinWidth(50);
        actCol.setMaxWidth(50);
        actCol.setSortable(false);

        tv.getColumns().addAll(idxCol, noCol, typeCol, stCol, progCol, timeCol, durCol, fromCol, toCol, srcCol, actCol);
        return tv;
    }

    private void doQuery() {
        loadingIndicator.setVisible(true);
        queryBtn.setDisable(true);

        new Thread(() -> {
            try {
                TaskHistoryService service = SpringContextHolder.getBean(TaskHistoryService.class);
                LocalDateTime s = startPicker.getValue() != null ?
                        startPicker.getValue().atStartOfDay() : null;
                LocalDateTime e = endPicker.getValue() != null ?
                        endPicker.getValue().atTime(LocalTime.MAX) : null;
                String type = typeCombo.getValue();
                if ("全部".equals(type)) type = null;
                String st = statusCombo.getValue();
                if ("全部".equals(st)) st = null;
                String taskNo = taskNoField.getText();
                if (taskNo != null && taskNo.trim().isEmpty()) taskNo = null;

                List<HistorySummary> list = service.queryHistory(s, e, type, st, taskNo, 500);

                // 统计
                long countDone = list.stream().filter(h -> "DONE".equals(h.getStatus())).count();
                long countFail = list.stream().filter(h -> "FAILED".equals(h.getStatus())).count();
                long countCancel = list.stream().filter(h -> "CANCELLED".equals(h.getStatus())).count();
                double avgDuration = list.stream()
                        .filter(h -> h.durationSeconds != null)
                        .mapToLong(h -> h.durationSeconds)
                        .average().orElse(0);

                Platform.runLater(() -> {
                    table.getItems().clear();
                    table.setItems(FXCollections.observableArrayList(list));
                    summaryLabel.setText("共 " + list.size() + " 条");
                    statsLabel.setText(String.format(
                            "✓ 完成: %d  |  ✗ 失败: %d  |  ⊘ 取消: %d  |  平均耗时: %s",
                            countDone, countFail, countCancel,
                            formatDuration((long) avgDuration)));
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
        }, "history-query").start();
    }


    /** 弹出历史任务详情窗口（与任务监控面板一致的完整时间线风格） */
    private void showHistoryDetail(HistorySummary s) {
        Stage detailStage = new Stage();
        detailStage.initModality(Modality.NONE);
        detailStage.setTitle("历史任务详情 - " + s.getTaskNo());

        VBox root = new VBox(0);
        root.setStyle("-fx-background-color: #0b1120;");

        // —— 状态文本 ——
        String planStatus;
        String statusColor;
        switch (s.getStatus()) {
            case "DONE":      planStatus = "已完成"; statusColor = "#22c55e"; break;
            case "FAILED":    planStatus = "执行失败"; statusColor = "#ef4444"; break;
            case "CANCELLED": planStatus = "已取消"; statusColor = "#a855f7"; break;
            default:          planStatus = s.getStatus(); statusColor = "#64748b";
        }
        String typeLabel = s.getTaskType() != null ? s.getTaskType() : "未知";
        Color taskColor = UiKit.getTypeColor(typeLabel);
        String typeColor = UiKit.toHex(taskColor);

        // ===== 顶部标题栏 =====
        VBox topBar = new VBox(10);
        topBar.setPadding(new Insets(16, 20, 12, 20));
        topBar.setStyle("-fx-background-color: #0f172a; -fx-border-color: #1e293b; -fx-border-width: 0 0 1 0;");

        Label taskNoLabel = new Label(s.getTaskNo());
        taskNoLabel.setStyle("-fx-text-fill: #f1f5f9; -fx-font-size: 16px; -fx-font-weight: bold; -fx-cursor: hand;");
        installCopyOnClick(taskNoLabel, s.getTaskNo());

        Label typeBadge = UiKit.badge(typeLabel, typeColor, "#0b1120");
        Label statusBadge = UiKit.badge(planStatus, statusColor, "#0b1120");

        HBox titleRow = new HBox(10, taskNoLabel, typeBadge, statusBadge);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        // 进度条
        int doneCount = s.doneSteps;
        int total = s.getTotalSteps();
        double progress = total > 0 ? (double) doneCount / total : 0;

        HBox progressRow = new HBox(8);
        progressRow.setAlignment(Pos.CENTER_LEFT);
        StackPane progressTrack = new StackPane();
        progressTrack.setPrefWidth(300); progressTrack.setPrefHeight(6);
        progressTrack.setStyle("-fx-background-color: #1e293b; -fx-background-radius: 3;");
        StackPane progressBar = new StackPane();
        progressBar.setPrefWidth(300 * progress); progressBar.setPrefHeight(6);
        progressBar.setStyle("-fx-background-color: " + statusColor + "; -fx-background-radius: 3;");
        progressBar.setMaxWidth(300 * progress);
        StackPane.setAlignment(progressBar, Pos.CENTER_LEFT);
        progressTrack.getChildren().add(progressBar);
        Label progressText = new Label(doneCount + "/" + total + " 步完成");
        progressText.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        progressRow.getChildren().addAll(progressTrack, progressText);

        // 源位置/目标位置信息行 + 耗时
        HBox originRow = null;
        if (s.getFromCode() != null || s.getToCode() != null) {
            originRow = new HBox(8);
            originRow.setPadding(new Insets(4, 0, 0, 0));
            originRow.setAlignment(Pos.CENTER_LEFT);
            String fromStr = s.getFromCode() != null ? s.getFromCode() : "-";
            String toStr = s.getToCode() != null ? s.getToCode() : "-";
            String durText = s.durationSeconds != null ? UiKit.formatDuration(s.durationSeconds) : "-";
            Label originText = new Label(fromStr + "  →  " + toStr + "   耗时: " + durText);
            originText.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px; -fx-font-family: 'Consolas';");

            originRow.getChildren().add(originText);
        }

        topBar.getChildren().addAll(titleRow, progressRow);
        if (originRow != null) {
            topBar.getChildren().add(originRow);
        }

        // ===== 步骤列表（时间线风格） =====
        VBox stepsContainer = new VBox(0);
        stepsContainer.setPadding(new Insets(8, 20, 8, 20));

        for (int i = 0; i < s.steps.size(); i++) {
            boolean isLast = (i == s.steps.size() - 1);
            stepsContainer.getChildren().add(buildHistoryStepRow(s.steps.get(i), s.steps.get(i).getStepNo(), isLast));
        }

        ScrollPane stepScroll = new ScrollPane(stepsContainer);
        stepScroll.setFitToWidth(true);
        stepScroll.setPrefViewportHeight(420);
        stepScroll.setStyle("-fx-background: #0b1120; -fx-background-color: #0b1120;");

        // ===== 底部按钮栏 =====
        HBox btnBox = new HBox(10);
        btnBox.setAlignment(Pos.CENTER_RIGHT);
        btnBox.setPadding(new Insets(10, 20, 14, 20));
        btnBox.setStyle("-fx-background-color: #0f172a; -fx-border-color: #1e293b; -fx-border-width: 1 0 0 0;");

        Button closeBtn = new Button("关闭");
        closeBtn.setFocusTraversable(false);
        closeBtn.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #cbd5e1; "
                + "-fx-font-size: 12px; -fx-padding: 6 24; -fx-background-radius: 6; "
                + "-fx-cursor: hand; -fx-font-weight: bold;");
        closeBtn.setOnMouseEntered(e -> closeBtn.setStyle("-fx-background-color: #334155; "
                + "-fx-text-fill: #f1f5f9; -fx-font-size: 12px; -fx-padding: 6 24; "
                + "-fx-background-radius: 6; -fx-cursor: hand; -fx-font-weight: bold;"));
        closeBtn.setOnMouseExited(e -> closeBtn.setStyle("-fx-background-color: #1e293b; "
                + "-fx-text-fill: #cbd5e1; -fx-font-size: 12px; -fx-padding: 6 24; "
                + "-fx-background-radius: 6; -fx-cursor: hand; -fx-font-weight: bold;"));
        closeBtn.setOnAction(e -> detailStage.close());
        btnBox.getChildren().add(closeBtn);

        root.getChildren().addAll(topBar, stepScroll, btnBox);

        Scene scene = new Scene(root, 700, 600);
        scene.getStylesheets().add(getClass().getResource("style.css").toExternalForm());
        detailStage.setScene(scene);
        detailStage.setResizable(true);
        detailStage.setMinWidth(600);
        detailStage.setMinHeight(400);
        detailStage.show();
    }

    /** 时间线风格的历史步骤行 */
    private HBox buildHistoryStepRow(TaskStepEntity step, int stepNo, boolean isLast) {
        HBox row = new HBox(0);
        row.setMinHeight(78);

        String dotColor, dotBg;
        switch (step.getStatus()) {
            case "DONE":      dotColor = "#22c55e"; dotBg = "#052e16"; break;
            case "FAILED":    dotColor = "#ef4444"; dotBg = "#450a0a"; break;
            case "CANCELLED": dotColor = "#a855f7"; dotBg = "#2e1065"; break;
            case "EXECUTING": dotColor = "#f59e0b"; dotBg = "#451a03"; break;
            default:          dotColor = "#475569"; dotBg = "#0f172a";
        }

        // 左侧时间线
        VBox timeline = new VBox(0);
        timeline.setPrefWidth(36); timeline.setMinWidth(36); timeline.setMaxWidth(36);
        timeline.setAlignment(Pos.TOP_CENTER);
        timeline.setPadding(new Insets(10, 0, 0, 0));

        StackPane dot = new StackPane();
        dot.setPrefSize(12, 12); dot.setMinSize(12, 12); dot.setMaxSize(12, 12);
        String dotStyle = "-fx-background-color: " + dotBg + "; -fx-border-color: " + dotColor
                + "; -fx-border-width: 2; -fx-background-radius: 6; -fx-border-radius: 6;";
        if ("DONE".equals(step.getStatus()) || "EXECUTING".equals(step.getStatus())) {
            String dotInnerStyle = "-fx-background-color: " + dotColor
                    + "; -fx-background-radius: 2.5; -fx-min-width: 5; -fx-min-height: 5; -fx-max-width: 5; -fx-max-height: 5;";
            dot.setStyle(dotStyle);
            dot.getChildren().add(UiKit.region(dotInnerStyle));
        } else {
            dot.setStyle(dotStyle);
        }

        Region line = new Region();
        line.setPrefWidth(2); line.setMinWidth(2); line.setMaxWidth(2);
        if (!isLast) {
            VBox.setVgrow(line, Priority.ALWAYS);
            line.setMinHeight(4);
            String lineColor = "DONE".equals(step.getStatus()) ? "#22c55e" : "#1e293b";
            line.setStyle("-fx-background-color: " + lineColor + ";");
        }
        timeline.getChildren().addAll(dot, line);

        // 右侧步骤卡片
        VBox card = new VBox(5);
        card.setPadding(new Insets(10, 14, 10, 14));
        card.setStyle(
                "-fx-background-color: #0f172a; " +
                "-fx-border-color: #1e293b; " +
                "-fx-border-width: 1; " +
                "-fx-border-radius: 8; " +
                "-fx-background-radius: 8;" +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.10), 3, 0, 0, 1);"
        );
        HBox.setHgrow(card, Priority.ALWAYS);
        HBox.setMargin(card, new Insets(6, 0, 0, 0));

        // 步骤标题行
        String stepTypeLabel = step.getStepType();
        if ("LATENT".equals(stepTypeLabel)) stepTypeLabel = "潜伏AGV";
        else if ("CARRY".equals(stepTypeLabel)) stepTypeLabel = "搬运AGV";

        Label stepTitle = new Label("#" + stepNo + "  " + stepTypeLabel);
        stepTitle.setStyle("-fx-text-fill: " + dotColor + "; -fx-font-size: 13px; -fx-font-weight: bold;");

        String statusText;
        switch (step.getStatus()) {
            case "DONE": statusText = "已完成"; break;
            case "FAILED": statusText = "失败"; break;
            case "EXECUTING": statusText = "执行中"; break;
            case "CANCELLED": statusText = "已取消"; break;
            default: statusText = step.getStatus();
        }
        Label statusPill = UiKit.badge(statusText, dotBg, dotColor);

        HBox headerRow = new HBox(8, stepTitle, statusPill);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        // 路径行
        HBox pathRow = new HBox(6);
        pathRow.setAlignment(Pos.CENTER_LEFT);
        String from = step.getFromPosition() != null ? step.getFromPosition() : "?";
        String to = step.getToPosition() != null ? step.getToPosition() : "?";
        Label fromLbl = new Label(from);
        fromLbl.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-family: 'Consolas', monospace;");
        Label arrowLbl = new Label("→");
        arrowLbl.setStyle("-fx-text-fill: #475569; -fx-font-size: 12px;");
        Label toLbl = new Label(to);
        toLbl.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-family: 'Consolas', monospace;");
        pathRow.getChildren().addAll(fromLbl, arrowLbl, toLbl);

        card.getChildren().addAll(headerRow, pathRow);

        // 信息属性行（AGV + 指令）
        VBox infoBox = new VBox(3);
        infoBox.setPadding(new Insets(2, 0, 0, 0));

        String agvText = UiKit.agvStatusText(step.getAgvStatus());
        String cmdId = step.getAgvCommandId() != null ? step.getAgvCommandId() : "-";
        String agvId = step.getAssignedAgvId() != null ? step.getAssignedAgvId() : "-";

        HBox agvRow = new HBox(8);
        agvRow.setAlignment(Pos.CENTER_LEFT);
        Label agvLabel = new Label("AGV");
        agvLabel.setStyle("-fx-text-fill: #475569; -fx-font-size: 10px;");
        Label agvValue = new Label(agvId + " · " + agvText);
        agvValue.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 10px; -fx-font-family: 'Consolas';");
        agvRow.getChildren().addAll(agvLabel, agvValue);

        HBox cmdRow = new HBox(8);
        cmdRow.setAlignment(Pos.CENTER_LEFT);
        Label cmdLabel = new Label("指令");
        cmdLabel.setStyle("-fx-text-fill: #475569; -fx-font-size: 10px;");
        Label cmdValue = new Label(cmdId);
        cmdValue.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10px; -fx-font-family: 'Consolas';");
        cmdRow.getChildren().addAll(cmdLabel, cmdValue);

        infoBox.getChildren().addAll(agvRow, cmdRow);
        card.getChildren().add(infoBox);

        // 托盘码
        if (step.getPalletCode() != null && !step.getPalletCode().isEmpty()) {
            Label palletBadge = UiKit.badge("托盘: " + step.getPalletCode(), "#064e3b", "#34d399");
            card.getChildren().add(palletBadge);
        }

        // 仓位期望状态
        VBox posBox = new VBox(1);
        String expFrom = step.getExpectFromState() != null ? step.getExpectFromState() : "-";
        String aftFrom = step.getAfterFromState() != null ? step.getAfterFromState() : "-";
        Label fromState = new Label("源: " + expFrom + " → " + aftFrom);
        fromState.setStyle("-fx-text-fill: #475569; -fx-font-size: 10px; -fx-font-family: 'Consolas';");
        String expTo = step.getExpectToState() != null ? step.getExpectToState() : "-";
        String aftTo = step.getAfterToState() != null ? step.getAfterToState() : "-";
        Label toState = new Label("目标: " + expTo + " → " + aftTo);
        toState.setStyle("-fx-text-fill: #475569; -fx-font-size: 10px; -fx-font-family: 'Consolas';");
        posBox.getChildren().addAll(fromState, toState);
        card.getChildren().add(posBox);

        // 失败原因
        if (step.getFailReason() != null && !step.getFailReason().isEmpty()) {
            Label failLabel = new Label("✕ 失败原因: " + step.getFailReason());
            failLabel.setStyle("-fx-text-fill: #f87171; -fx-font-size: 11px; "
                    + "-fx-background-color: #450a0a; -fx-padding: 4 8; -fx-background-radius: 4;");
            failLabel.setWrapText(true);
            card.getChildren().add(failLabel);
        }

        // JSON 数据区（可折叠）
        boolean hasReq = step.getRequestData() != null && !step.getRequestData().isEmpty();
        boolean hasResp = step.getResponseData() != null && !step.getResponseData().isEmpty();
        if (hasReq || hasResp) {
            card.getChildren().add(buildJsonSection(step));
        }

        row.getChildren().addAll(timeline, card);
        return row;
    }

    /** 构建 JSON 折叠区域 */
    private VBox buildJsonSection(TaskStepEntity step) {
        VBox section = new VBox(2);

        boolean hasReq = step.getRequestData() != null && !step.getRequestData().isEmpty();
        boolean hasResp = step.getResponseData() != null && !step.getResponseData().isEmpty();

        boolean[] expanded = { true };
        Button toggleBtn = new Button("▼ 隐藏请求/返回数据");
        toggleBtn.setFocusTraversable(false);
        toggleBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #64748b; "
                + "-fx-font-size: 10px; -fx-cursor: hand; -fx-padding: 2 0;");
        toggleBtn.setOnMouseEntered(e -> toggleBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #94a3b8; "
                + "-fx-font-size: 10px; -fx-cursor: hand; -fx-padding: 2 0;"));
        toggleBtn.setOnMouseExited(e -> toggleBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #64748b; "
                + "-fx-font-size: 10px; -fx-cursor: hand; -fx-padding: 2 0;"));

        VBox jsonContent = new VBox(4);
        jsonContent.setVisible(true);
        jsonContent.setManaged(true);
        jsonContent.setPadding(new Insets(4, 0, 0, 0));

        if (hasReq) {
            Label reqHeader = new Label("━ 请求 JSON ━");
            reqHeader.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10px; -fx-font-weight: bold;");
            Label reqBody = new Label(UiKit.formatJson(step.getRequestData()));
            reqBody.setWrapText(true);
            reqBody.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 10px; -fx-font-family: 'Consolas', monospace; "
                    + "-fx-background-color: #0f172a; -fx-padding: 6 8; -fx-background-radius: 4;");
            jsonContent.getChildren().addAll(reqHeader, reqBody);
        }

        if (hasResp) {
            Label respHeader = new Label("━ 返回 JSON ━");
            respHeader.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10px; -fx-font-weight: bold;");
            Label respBody = new Label(UiKit.formatJson(step.getResponseData()));
            respBody.setWrapText(true);
            respBody.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 10px; -fx-font-family: 'Consolas', monospace; "
                    + "-fx-background-color: #0f172a; -fx-padding: 6 8; -fx-background-radius: 4;");
            jsonContent.getChildren().addAll(respHeader, respBody);
        }

        toggleBtn.setOnAction(e -> {
            expanded[0] = !expanded[0];
            jsonContent.setVisible(expanded[0]);
            jsonContent.setManaged(expanded[0]);
            if (expanded[0]) {
                toggleBtn.setText("▼ 隐藏请求/返回数据");
                toggleBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #94a3b8; "
                        + "-fx-font-size: 10px; -fx-cursor: hand; -fx-padding: 2 0;");
            } else {
                toggleBtn.setText("▶ 查看请求/返回数据");
                toggleBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #64748b; "
                        + "-fx-font-size: 10px; -fx-cursor: hand; -fx-padding: 2 0;");
            }
        });

        section.getChildren().addAll(toggleBtn, jsonContent);
        return section;
    }

    /** null → "-" (delegates to UiKit) */
    private static String nvl(String s) { return UiKit.nvl(s); }

    // ==================== 工具方法 ====================

    private TableColumn<HistorySummary, String> col(String title, String prop, int width) {
        TableColumn<HistorySummary, String> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(width);
        c.setStyle("-fx-alignment: CENTER;");
        return c;
    }

    private TableColumn<HistorySummary, String> colCenter(String title, String prop, int width) {
        TableColumn<HistorySummary, String> c = new TableColumn<>(title);
        c.setCellValueFactory(new PropertyValueFactory<>(prop));
        c.setPrefWidth(width);
        c.setStyle("-fx-alignment: CENTER;");
        return c;
    }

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

    private Button smallButton(String text, String bg, String fg) {
        Button btn = new Button(text);
        btn.setStyle("-fx-background-color: " + bg + "; -fx-text-fill: " + fg +
                "; -fx-font-size: 10px; -fx-padding: 1 8; -fx-background-radius: 3; -fx-cursor: hand;");
        btn.setFocusTraversable(false);
        return btn;
    }

    static String formatDuration(long totalSeconds) { return UiKit.formatDuration(totalSeconds); }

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

    // ==================== 点击复制 ====================

    private void installCopyOnClick(Label label, String text) {
        label.setOnMouseClicked(e -> copyAndFlash(label, text));
    }

    private void copyAndFlash(Label label, String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
        label.setStyle(label.getStyle() + "-fx-text-fill: #34d399;");
        PauseTransition pt = new PauseTransition(Duration.millis(300));
        pt.setOnFinished(ev -> label.setStyle(label.getStyle().replace("-fx-text-fill: #34d399;", "")));
        pt.play();
    }

    public Pane getPane() {
        return pane;
    }
}
