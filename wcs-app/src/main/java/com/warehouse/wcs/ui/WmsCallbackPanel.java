package com.warehouse.wcs.ui;

import com.warehouse.wcs.config.SpringContextHolder;
import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import com.warehouse.wcs.service.wms.WmsCallbackService;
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

import java.util.List;
import java.util.Map;
import java.time.format.DateTimeFormatter;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.time.LocalDate;

/**
 * WMS 回调记录面板
 *
 * 展示所有 WMS 回调发送记录（含成功/失败重试/已放弃），支持按任务号、
 * 重试状态筛选。对已放弃（ABANDONED）或待重试（PENDING）的记录提供
 * "重新回调"功能——重置计数为 0 并立即进入重试队列。
 *
 * UI 风格与 TaskHistoryPanel / ApiLogPanel 保持一致（深色主题）。
 */
public class WmsCallbackPanel {

    private final VBox pane;
    private VBox filterBox;
    private final VBox contentBox;
    private TableView<WmsCallbackRetryEntity> table;
    private final Label summaryLabel;
    private final Label statsLabel;
    private Button queryBtn;
    private Button resetBtn;
    private DatePicker startPicker;
    private DatePicker endPicker;
    private TextField taskNoField;
    private ComboBox<String> statusCombo;
    private final ProgressIndicator loadingIndicator;
    private Label toggleLabel;
    private HBox titleBar;
    private Label title;

    private boolean expanded = false;

    private static final String STYLE_COLLAPSED_BAR =
            "-fx-cursor: hand; -fx-background-color: #080c14; -fx-background-radius: 3;";
    private static final String STYLE_COLLAPSED_TITLE =
            "-fx-text-fill: #334155; -fx-font-size: 11px;";
    private static final String STYLE_COLLAPSED_TOGGLE =
            "-fx-text-fill: #334155; -fx-font-size: 9px; -fx-font-family: 'Consolas', monospace;";

    private static final String STYLE_EXPANDED_BAR =
            "-fx-cursor: hand; -fx-background-color: #0f172a; -fx-background-radius: 4 4 0 0;";
    private static final String STYLE_EXPANDED_TITLE =
            "-fx-text-fill: #e2e8f0; -fx-font-size: 13px; -fx-font-weight: bold;";
    private static final String STYLE_EXPANDED_TOGGLE =
            "-fx-text-fill: #38bdf8; -fx-font-size: 9px; -fx-font-family: 'Consolas', monospace;";

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");

    public WmsCallbackPanel() {
        pane = new VBox(0);
        pane.setPadding(new Insets(0));
        pane.getStyleClass().add("panel-card");

        // 标题栏（默认折叠态）
        titleBar = new HBox(10);
        titleBar.setAlignment(Pos.CENTER_LEFT);
        titleBar.setPadding(new Insets(3, 10, 3, 10));
        titleBar.setStyle(STYLE_COLLAPSED_BAR);

        toggleLabel = new Label("▶");
        toggleLabel.setStyle(STYLE_COLLAPSED_TOGGLE);

        title = new Label("WMS 回调记录");
        title.setStyle(STYLE_COLLAPSED_TITLE);

        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);

        loadingIndicator = new ProgressIndicator();
        loadingIndicator.setPrefSize(16, 16);
        loadingIndicator.setVisible(false);

        titleBar.getChildren().addAll(toggleLabel, title, titleSpacer, loadingIndicator);

        // 筛选栏
        filterBox = buildFilterBar();
        filterBox.setVisible(false);
        filterBox.setManaged(false);

        // 结果区
        contentBox = new VBox(4);
        contentBox.setVisible(false);
        contentBox.setManaged(false);

        table = buildTable();

        // 底部摘要 & 统计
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

    // ==================== 筛选栏 ====================

    private VBox buildFilterBar() {
        VBox bar = new VBox(6);
        bar.setPadding(new Insets(8, 10, 2, 10));
        bar.setStyle("-fx-background-color: #111827; -fx-border-color: #1e2d45; " +
                "-fx-border-width: 1; -fx-border-radius: 4; -fx-background-radius: 4;");

        // 单行：时间范围 + 任务号 + 状态 + 按钮
        HBox row1 = new HBox(10);
        row1.setAlignment(Pos.CENTER_LEFT);

        Label l1 = filterLabel("时间:");
        startPicker = new DatePicker(LocalDate.now());
        styleDatePicker(startPicker);
        Label lSep = new Label("—");
        lSep.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        endPicker = new DatePicker(LocalDate.now());
        styleDatePicker(endPicker);

        Label l2 = filterLabel("任务号:");
        taskNoField = new TextField();
        taskNoField.setPromptText("输入任务号模糊搜索");
        taskNoField.setPrefWidth(120);
        taskNoField.setStyle("-fx-background-color: #1a2030; -fx-text-fill: #e2e8f0; " +
                "-fx-border-color: #2d3a50; -fx-border-radius: 4; -fx-background-radius: 4; " +
                "-fx-font-size: 11px; -fx-padding: 4 6;");

        Label l3 = filterLabel("状态:");
        statusCombo = new ComboBox<>(FXCollections.observableArrayList(
                "全部", "PENDING (待重试)", "SUCCESS (成功)", "ABANDONED (已放弃)"));
        statusCombo.getSelectionModel().selectFirst();
        styleCombo(statusCombo, 170);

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
            statusCombo.getSelectionModel().selectFirst();
            doQuery();
        });

        row1.getChildren().addAll(l1, startPicker, lSep, endPicker, l2, taskNoField, l3, statusCombo, sp1, queryBtn, resetBtn);
        bar.getChildren().add(row1);
        return bar;
    }

    // ==================== 表格 ====================

    private TableView<WmsCallbackRetryEntity> buildTable() {
        TableView<WmsCallbackRetryEntity> tv = new TableView<>();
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
            TableRow<WmsCallbackRetryEntity> row = new TableRow<>();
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
                if (!row.isSelected()) row.setStyle("");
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
        TableColumn<WmsCallbackRetryEntity, Integer> idxCol = new TableColumn<>("#");
        idxCol.setCellFactory(col -> new TableCell<WmsCallbackRetryEntity, Integer>() {
            @Override protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setText(null); return; }
                setText(String.valueOf(getIndex() + 1));
                setStyle("-fx-alignment: CENTER;");
            }
        });
        idxCol.setPrefWidth(35); idxCol.setMinWidth(35); idxCol.setMaxWidth(40);
        idxCol.setSortable(false);

        // 任务号
        TableColumn<WmsCallbackRetryEntity, String> noCol = new TableColumn<>("任务号");
        noCol.setCellValueFactory(new PropertyValueFactory<>("taskNo"));
        noCol.setPrefWidth(150);
        noCol.setStyle("-fx-alignment: CENTER;");

        // 任务状态
        TableColumn<WmsCallbackRetryEntity, String> taskStatusCol = new TableColumn<>("任务状态");
        taskStatusCol.setCellValueFactory(new PropertyValueFactory<>("taskStatus"));
        taskStatusCol.setPrefWidth(90);
        taskStatusCol.setCellFactory(c -> new TableCell<WmsCallbackRetryEntity, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(item);
                String color;
                switch (item) {
                    case "CREATED":   color = "#f59e0b"; break;
                    case "EXECUTING": color = "#3b82f6"; break;
                    case "DONE":      color = "#22c55e"; break;
                    case "FAILED":    color = "#ef4444"; break;
                    case "CANCELLED": color = "#a855f7"; break;
                    default:          color = "#64748b";
                }
                setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold; -fx-alignment: CENTER;");
            }
        });

        // 重试状态
        TableColumn<WmsCallbackRetryEntity, String> retryCol = new TableColumn<>("重试状态");
        retryCol.setCellValueFactory(new PropertyValueFactory<>("retryStatus"));
        retryCol.setPrefWidth(90);
        retryCol.setCellFactory(c -> new TableCell<WmsCallbackRetryEntity, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                String text, color;
                switch (item) {
                    case "SUCCESS":   text = "✓ 成功"; color = "#22c55e"; break;
                    case "PENDING":   text = "⏳ 待重试"; color = "#f59e0b"; break;
                    case "ABANDONED": text = "✗ 已放弃"; color = "#ef4444"; break;
                    default:          text = item; color = "#64748b";
                }
                setText(text);
                setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold; -fx-alignment: CENTER;");
            }
        });

        // 重试次数/最大值
        TableColumn<WmsCallbackRetryEntity, String> countCol = new TableColumn<>("重试进度");
        countCol.setCellValueFactory(data -> {
            WmsCallbackRetryEntity e = data.getValue();
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> e.getRetryCount() + "/" + e.getMaxRetries());
        });
        countCol.setPrefWidth(70);
        countCol.setStyle("-fx-alignment: CENTER;");

        // 错误信息
        TableColumn<WmsCallbackRetryEntity, String> errCol = new TableColumn<>("错误信息");
        errCol.setCellValueFactory(data -> {
            String err = data.getValue().getLastError();
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> err != null ? UiKit.truncateStr(err, 50) : "-");
        });
        errCol.setPrefWidth(140);
        errCol.setCellFactory(c -> new TableCell<WmsCallbackRetryEntity, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || "-".equals(item)) {
                    setText("-"); setStyle("-fx-text-fill: #475569; -fx-alignment: CENTER;");
                    return;
                }
                setText(item);
                setStyle("-fx-text-fill: #f87171; -fx-font-size: 10px; -fx-alignment: CENTER-LEFT; -fx-padding: 0 0 0 6;");
            }
        });

        // 下次重试时间
        TableColumn<WmsCallbackRetryEntity, String> nextCol = new TableColumn<>("下次重试");
        nextCol.setCellValueFactory(data -> {
            LocalDateTime t = data.getValue().getNextRetryTime();
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> t != null ? t.format(DT_FMT) : "-");
        });
        nextCol.setPrefWidth(115);
        nextCol.setStyle("-fx-alignment: CENTER;");

        // 创建时间
        TableColumn<WmsCallbackRetryEntity, String> timeCol = new TableColumn<>("创建时间");
        timeCol.setCellValueFactory(data -> {
            LocalDateTime t = data.getValue().getCreateTime();
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> t != null ? t.format(DT_FMT) : "-");
        });
        timeCol.setPrefWidth(115);
        timeCol.setStyle("-fx-alignment: CENTER;");

        // 操作列：详情 + 重新回调
        TableColumn<WmsCallbackRetryEntity, Void> actCol = new TableColumn<>("操作");
        actCol.setCellFactory(c -> new TableCell<WmsCallbackRetryEntity, Void>() {
            private final Button detailBtn = new Button("详情");
            private final Button retryBtn = new Button("重试");
            private final HBox box = new HBox(4, detailBtn, retryBtn);
            {
                detailBtn.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #60a5fa; " +
                        "-fx-font-size: 10px; -fx-padding: 1 8; -fx-background-radius: 3; -fx-cursor: hand;");
                retryBtn.setStyle("-fx-background-color: #451a03; -fx-text-fill: #f59e0b; " +
                        "-fx-font-size: 10px; -fx-padding: 1 8; -fx-background-radius: 3; -fx-cursor: hand;");
                box.setAlignment(Pos.CENTER);
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                WmsCallbackRetryEntity e = getTableView().getItems().get(getIndex());
                detailBtn.setOnAction(ev -> showDetail(e));

                // 只有 PENDING 和 ABANDONED 状态才显示"重试"按钮
                boolean canRetry = WmsCallbackRetryEntity.STATUS_PENDING.equals(e.getRetryStatus())
                        || WmsCallbackRetryEntity.STATUS_ABANDONED.equals(e.getRetryStatus());
                retryBtn.setVisible(canRetry);
                retryBtn.setManaged(canRetry);
                retryBtn.setOnAction(ev -> doResetRetry(e));

                setGraphic(box);
                setStyle("-fx-alignment: CENTER;");
            }
        });
        actCol.setPrefWidth(110); actCol.setMinWidth(110); actCol.setMaxWidth(110);
        actCol.setSortable(false);

        tv.getColumns().addAll(idxCol, noCol, taskStatusCol, retryCol, countCol,
                errCol, nextCol, timeCol, actCol);
        return tv;
    }

    // ==================== 数据查询 ====================

    private void doQuery() {
        loadingIndicator.setVisible(true);
        queryBtn.setDisable(true);

        new Thread(() -> {
            try {
                WmsCallbackService service = SpringContextHolder.getBean(WmsCallbackService.class);

                String taskNo = taskNoField.getText();
                if (taskNo != null && taskNo.trim().isEmpty()) taskNo = null;

                String statusVal = statusCombo.getValue();
                String status = null;
                if (statusVal != null && !"全部".equals(statusVal)) {
                    if (statusVal.startsWith("PENDING")) status = "PENDING";
                    else if (statusVal.startsWith("SUCCESS")) status = "SUCCESS";
                    else if (statusVal.startsWith("ABANDONED")) status = "ABANDONED";
                }

                LocalDateTime s = startPicker.getValue() != null ?
                        startPicker.getValue().atStartOfDay() : null;
                LocalDateTime e = endPicker.getValue() != null ?
                        endPicker.getValue().atTime(LocalTime.MAX) : null;

                List<WmsCallbackRetryEntity> list = service.queryCallbacks(taskNo, status, s, e, 500);
                Map<String, Long> counts = service.countByStatus(taskNo, s, e);

                Platform.runLater(() -> {
                    table.setItems(FXCollections.observableArrayList(list));
                    summaryLabel.setText("共 " + list.size() + " 条");
                    statsLabel.setText(String.format(
                            "⏳ 待重试: %d  |  ✓ 成功: %d  |  ✗ 已放弃: %d",
                            counts.getOrDefault("pending", 0L),
                            counts.getOrDefault("success", 0L),
                            counts.getOrDefault("abandoned", 0L)));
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
        }, "wms-callback-query").start();
    }

    // ==================== 操作 ====================

    /** 重置重试并立即重新触发 */
    private void doResetRetry(WmsCallbackRetryEntity entity) {
        String message = String.format(
                "确定要重新回调该任务吗？\n" +
                "任务号：%s\n" +
                "当前状态：%s\n" +
                "重试进度：%d / %d\n\n" +
                "此操作将立即执行，请确认信息无误。",
                nvl(entity.getTaskNo()),
                statusLabel(entity.getRetryStatus()),
                entity.getRetryCount(),
                entity.getMaxRetries());

        boolean confirmed = DialogUtil.confirm(
                pane.getScene() != null ? pane.getScene().getWindow() : null,
                "确认重新回调", message);
        if (!confirmed) {
            return;
        }


        new Thread(() -> {
            try {
                WmsCallbackService service = SpringContextHolder.getBean(WmsCallbackService.class);
                service.resetRetry(entity.getId());
                Platform.runLater(() -> {
                    doQuery();
                    // 短暂提示
                    summaryLabel.setText("已重置重试: " + entity.getTaskNo() + "，下次定时扫描时将自动重发");
                    summaryLabel.setStyle("-fx-text-fill: #22c55e; -fx-font-size: 11px;");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    summaryLabel.setText("重置失败: " + ex.getMessage());
                    summaryLabel.setStyle("-fx-text-fill: #ef4444; -fx-font-size: 11px;");
                });
            }
        }, "wms-callback-reset").start();
    }

    private String statusLabel(String status) {
        if (status == null) return "-";
        switch (status) {
            case WmsCallbackRetryEntity.STATUS_SUCCESS:   return "成功";
            case WmsCallbackRetryEntity.STATUS_PENDING:   return "待重试";
            case WmsCallbackRetryEntity.STATUS_ABANDONED: return "已放弃";
            default: return status;
        }
    }


    /** 查看回调记录详情 */
    private void showDetail(WmsCallbackRetryEntity entity) {
        Stage detailStage = new Stage();
        detailStage.initModality(Modality.NONE);
        detailStage.setTitle("回调详情 - " + entity.getTaskNo());

        VBox root = new VBox(0);
        root.setStyle("-fx-background-color: #0b1120;");

        // 顶部标题栏
        VBox topBar = new VBox(10);
        topBar.setPadding(new Insets(16, 20, 14, 20));
        topBar.setStyle("-fx-background-color: #0f172a; -fx-border-color: #1e293b; -fx-border-width: 0 0 1 0;");

        String retryColor;
        String retryText;
        switch (entity.getRetryStatus()) {
            case "SUCCESS":   retryText = "成功"; retryColor = "#22c55e"; break;
            case "PENDING":   retryText = "待重试"; retryColor = "#f59e0b"; break;
            case "ABANDONED": retryText = "已放弃"; retryColor = "#ef4444"; break;
            default:          retryText = entity.getRetryStatus(); retryColor = "#64748b";
        }

        Label taskNoLabel = new Label(entity.getTaskNo());
        taskNoLabel.setStyle("-fx-text-fill: #f1f5f9; -fx-font-size: 16px; -fx-font-weight: bold;");
        Label retryBadge = UiKit.badge(retryText, retryColor);
        HBox titleRow = new HBox(10, taskNoLabel, retryBadge);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        HBox cardsRow = new HBox(12);
        cardsRow.getChildren().addAll(
                infoCard("任务状态", nvl(entity.getTaskStatus()), "#94a3b8"),
                infoCard("重试进度", entity.getRetryCount() + " / " + entity.getMaxRetries(),
                        entity.getRetryCount() >= entity.getMaxRetries() ? "#ef4444" : "#f59e0b"),
                infoCard("创建时间", entity.getCreateTime() != null
                        ? entity.getCreateTime().format(DT_FMT) : "-", "#94a3b8"),
                infoCard("下次重试", entity.getNextRetryTime() != null
                        ? entity.getNextRetryTime().format(DT_FMT) : "-",
                        entity.getNextRetryTime() != null
                                && entity.getNextRetryTime().isBefore(LocalDateTime.now())
                                ? "#22c55e" : "#94a3b8")
        );
        topBar.getChildren().addAll(titleRow, cardsRow);

        // 错误信息（如果有）
        VBox detailBody = new VBox(10);
        detailBody.setPadding(new Insets(14, 20, 14, 20));

        if (entity.getLastError() != null && !entity.getLastError().isEmpty()) {
            Label errHeader = new Label("━ 错误信息 ━");
            errHeader.setStyle("-fx-text-fill: #f87171; -fx-font-size: 11px; -fx-font-weight: bold;");
            Label errLabel = new Label(entity.getLastError());
            errLabel.setWrapText(true);
            errLabel.setStyle("-fx-text-fill: #fca5a5; -fx-font-size: 11px; " +
                    "-fx-font-family: 'Consolas', monospace; -fx-background-color: #450a0a; " +
                    "-fx-padding: 8 10; -fx-background-radius: 4;");
            detailBody.getChildren().addAll(errHeader, errLabel);
        }

        // Payload JSON
        if (entity.getPayloadJson() != null && !entity.getPayloadJson().isEmpty()) {
            Label payloadHeader = new Label("━ 回调 Payload ━");
            payloadHeader.setStyle("-fx-text-fill: #fbbf24; -fx-font-size: 11px; -fx-font-weight: bold;");
            Label payloadLabel = new Label(UiKit.formatJson(entity.getPayloadJson()));
            payloadLabel.setWrapText(true);
            payloadLabel.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px; " +
                    "-fx-font-family: 'Consolas', 'Courier New', monospace; " +
                    "-fx-background-color: #0f172a; -fx-padding: 12 14; -fx-background-radius: 4; " +
                    "-fx-border-color: #fbbf2433; -fx-border-width: 0 0 0 3;");
            detailBody.getChildren().addAll(payloadHeader, payloadLabel);
        }

        ScrollPane bodyScroll = new ScrollPane(detailBody);
        bodyScroll.setFitToWidth(true);
        bodyScroll.setStyle("-fx-background: #0b1120; -fx-background-color: #0b1120;");
        VBox.setVgrow(bodyScroll, Priority.ALWAYS);

        // 底部按钮栏
        HBox btnBox = new HBox(10);
        btnBox.setAlignment(Pos.CENTER_RIGHT);
        btnBox.setPadding(new Insets(10, 20, 14, 20));
        btnBox.setStyle("-fx-background-color: #0f172a; -fx-border-color: #1e293b; -fx-border-width: 1 0 0 0;");

        // 重新回调按钮
        boolean canRetry = WmsCallbackRetryEntity.STATUS_PENDING.equals(entity.getRetryStatus())
                || WmsCallbackRetryEntity.STATUS_ABANDONED.equals(entity.getRetryStatus());
        if (canRetry) {
            Button retryBtn = new Button("🔄 重新回调");
            retryBtn.setFocusTraversable(false);
            retryBtn.setStyle("-fx-background-color: #451a03; -fx-text-fill: #f59e0b; " +
                    "-fx-font-size: 12px; -fx-padding: 7 20; -fx-background-radius: 6; " +
                    "-fx-cursor: hand; -fx-font-weight: bold;");
            retryBtn.setOnMouseEntered(e -> retryBtn.setStyle("-fx-background-color: #78350f; " +
                    "-fx-text-fill: #fbbf24; -fx-font-size: 12px; -fx-padding: 7 20; " +
                    "-fx-background-radius: 6; -fx-cursor: hand; -fx-font-weight: bold;"));
            retryBtn.setOnMouseExited(e -> retryBtn.setStyle("-fx-background-color: #451a03; " +
                    "-fx-text-fill: #f59e0b; -fx-font-size: 12px; -fx-padding: 7 20; " +
                    "-fx-background-radius: 6; -fx-cursor: hand; -fx-font-weight: bold;"));
            retryBtn.setOnAction(e -> {
                doResetRetry(entity);
                detailStage.close();
            });
            btnBox.getChildren().add(retryBtn);
        }

        Button closeBtn = new Button("关闭");
        closeBtn.setFocusTraversable(false);
        closeBtn.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #cbd5e1; " +
                "-fx-font-size: 12px; -fx-padding: 7 24; -fx-background-radius: 6; " +
                "-fx-cursor: hand; -fx-font-weight: bold;");
        closeBtn.setOnMouseEntered(e -> closeBtn.setStyle("-fx-background-color: #334155; " +
                "-fx-text-fill: #f1f5f9; -fx-font-size: 12px; -fx-padding: 7 24; " +
                "-fx-background-radius: 6; -fx-cursor: hand; -fx-font-weight: bold;"));
        closeBtn.setOnMouseExited(e -> closeBtn.setStyle("-fx-background-color: #1e293b; " +
                "-fx-text-fill: #cbd5e1; -fx-font-size: 12px; -fx-padding: 7 24; " +
                "-fx-background-radius: 6; -fx-cursor: hand; -fx-font-weight: bold;"));
        closeBtn.setOnAction(e -> detailStage.close());
        btnBox.getChildren().add(closeBtn);

        root.getChildren().addAll(topBar, bodyScroll, btnBox);

        Scene scene = new Scene(root, 600, 480);
        scene.getStylesheets().add(getClass().getResource("style.css").toExternalForm());
        detailStage.setScene(scene);
        detailStage.setResizable(true);
        detailStage.setMinWidth(500);
        detailStage.setMinHeight(350);
        detailStage.show();
    }

    // ==================== 工具方法 ====================

    private VBox infoCard(String label, String value, String valueColor) {
        VBox card = new VBox(4);
        card.setPadding(new Insets(8, 14, 8, 14));
        card.setStyle("-fx-background-color: #111827; -fx-background-radius: 6; " +
                "-fx-border-color: #1e293b; -fx-border-width: 1; -fx-border-radius: 6;");
        card.setMinWidth(100);
        HBox.setHgrow(card, Priority.ALWAYS);
        Label titleLbl = new Label(label);
        titleLbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10px;");
        Label valueLbl = new Label(value);
        valueLbl.setStyle("-fx-text-fill: " + valueColor + "; -fx-font-size: 12px; -fx-font-weight: bold;");
        card.getChildren().addAll(titleLbl, valueLbl);
        return card;
    }

    private Label filterLabel(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        return l;
    }

    private void styleCombo(ComboBox<?> cb, int width) {
        cb.setPrefWidth(width);
        cb.setStyle("-fx-background-color: #1a2030; -fx-text-fill: #e2e8f0; " +
                "-fx-border-color: #2d3a50; -fx-border-radius: 4; -fx-background-radius: 4;");
    }

    private void styleDatePicker(DatePicker dp) {
        dp.setStyle("-fx-background-color: #1a2030; -fx-text-fill: #e2e8f0; " +
                "-fx-border-color: #2d3a50; -fx-border-radius: 4; -fx-background-radius: 4;");
        dp.setPrefWidth(130);
        dp.getEditor().setStyle("-fx-background-color: #1a2030; -fx-text-fill: #e2e8f0;");
    }

    private static String nvl(String s) {
        return s != null ? s : "-";
    }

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
