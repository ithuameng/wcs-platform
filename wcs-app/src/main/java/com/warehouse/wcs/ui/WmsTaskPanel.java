package com.warehouse.wcs.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * WMS 任务下发面板
 *
 * 支持先批量预添加任务到待下发列表，再一键下发所有任务。
 */
public class WmsTaskPanel {

    private final Pane pane;

    // 批量下发回调: 一次性传入所有待下发任务
    private final BatchDispatchCallback callback;

    private ComboBox<String> taskTypeCombo;
    private TextField fromField;
    private TextField toField;
    private TextField maxHeightField;
    private TextField taskNoField;
    private ListView<String> pendingList;
    private Button addBtn;
    private Button dispatchAllBtn;
    private Button clearBtn;
    private Label pendingCountLabel;
    private Label feedbackLabel;        // 悬浮 Toast 标签（不影响布局）
    private Timeline feedbackFade;      // Toast 淡出 + 滑回动画
    private Timeline dispatchGlow;

    /** 标题栏，供外部添加右侧链接 */
    private HBox titleBar;

    /** 待下发任务数据 */
    private final ObservableList<String> pendingItems = FXCollections.observableArrayList();

    /** 待下发任务结构 */
    public static class PendingTask {
        public final String taskType;
        public final String taskNo;
        public final String fromCode;
        public final String toCode;
        /** 入库最大堆高（仅入库任务有值，单位按 WMS 约定） */
        public final Integer maxHeight;

        public PendingTask(String taskType, String taskNo, String fromCode, String toCode, Integer maxHeight) {
            this.taskType = taskType;
            this.taskNo = taskNo;
            this.fromCode = fromCode;
            this.toCode = toCode;
            this.maxHeight = maxHeight;
        }
    }

    private final List<PendingTask> pendingTasks = new ArrayList<>();

    @FunctionalInterface
    public interface BatchDispatchCallback {
        void onBatchDispatch(List<PendingTask> tasks);
    }

    public WmsTaskPanel(BatchDispatchCallback callback) {
        this.callback = callback;
        this.pane = buildUI();
    }

    public Pane getPane() {
        return pane;
    }

    /** 标题栏，供外部添加右侧节点 */
    public HBox getTitleBar() {
        return titleBar;
    }

    private Pane buildUI() {
        VBox box = new VBox(4);
        box.setPadding(new Insets(6));
        box.getStyleClass().add("panel-card");

        // ═══ 标题栏 ═══
        titleBar = new HBox(8);
        titleBar.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("📋 WMS 任务下发");
        title.getStyleClass().add("panel-title");
        title.setStyle(title.getStyle() + "-fx-border-width: 0;");
        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);
        titleBar.getChildren().addAll(title, titleSpacer);
        box.getChildren().add(titleBar);

        // ═══ 分隔线 ═══
        Region div1 = new Region();
        div1.getStyleClass().add("divider");
        box.getChildren().add(div1);

        // ═══ 表单区域（紧凑两列） ═══
        GridPane formGrid = new GridPane();
        formGrid.setHgap(8);
        formGrid.setVgap(5);
        formGrid.setPadding(new Insets(6, 2, 4, 2));

        // 任务类型
        Label typeLabel = new Label("任务类型");
        typeLabel.getStyleClass().add("form-label");
        taskTypeCombo = new ComboBox<>();
        taskTypeCombo.getItems().addAll("入库", "出库", "移库");
        taskTypeCombo.setValue("入库");
        taskTypeCombo.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(taskTypeCombo, Priority.ALWAYS);
        // 出库时目标位置由系统自动分配，禁止手动填写
        taskTypeCombo.setOnAction(e -> {
            boolean isOutbound = "出库".equals(taskTypeCombo.getValue());
            boolean isInbound = "入库".equals(taskTypeCombo.getValue());
            toField.setDisable(isOutbound);
            if (isOutbound) {
                toField.clear();
                toField.setPromptText("出库目标由系统自动分配");
            } else {
                toField.setPromptText("请填写目标位置");
            }
            // 最大堆高：入库必填，移库可选
            maxHeightField.setDisable(isOutbound);
            if (isOutbound) {
                maxHeightField.clear();
                maxHeightField.setPromptText("最大堆高(仅出入库/移库)");
            } else if (isInbound) {
                maxHeightField.setPromptText("入库最大堆高(必填,整数)");
            } else {
                maxHeightField.setPromptText("移库最大堆高(可选,整数)");
            }
        });

        // 任务号
        Label noLabel = new Label("任务单号");
        noLabel.getStyleClass().add("form-label");
        taskNoField = new TextField("Z" + System.currentTimeMillis());
        taskNoField.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(taskNoField, Priority.ALWAYS);

        // 源位
        Label fromLabel = new Label("源位编码");
        fromLabel.getStyleClass().add("form-label");
        fromField = new TextField();
        fromField.setPromptText("请填写源发位置");
        fromField.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(fromField, Priority.ALWAYS);

        // 目标位
        Label toLabel = new Label("目标编码");
        toLabel.getStyleClass().add("form-label");
        toField = new TextField();
        toField.setPromptText("请填写目标位置");
        toField.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(toField, Priority.ALWAYS);

        // 最大堆高（仅入库任务填写，单位按 WMS 约定）
        Label maxHeightLabel = new Label("最大堆高");
        maxHeightLabel.getStyleClass().add("form-label");
        maxHeightField = new TextField();
        maxHeightField.setPromptText("入库最大堆高(整数)");
        maxHeightField.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(maxHeightField, Priority.ALWAYS);
        // 默认任务类型为「入库」，故初始启用
        maxHeightField.setDisable(false);

        // 两列布局
        formGrid.add(typeLabel, 0, 0);
        formGrid.add(taskTypeCombo, 1, 0);
        formGrid.add(noLabel, 0, 1);
        formGrid.add(taskNoField, 1, 1);
        formGrid.add(fromLabel, 0, 2);
        formGrid.add(fromField, 1, 2);
        formGrid.add(toLabel, 0, 3);
        formGrid.add(toField, 1, 3);
        formGrid.add(maxHeightLabel, 0, 4);
        formGrid.add(maxHeightField, 1, 4);
        formGrid.getColumnConstraints().addAll(
                new ColumnConstraints(56),
                new ColumnConstraints());
        box.getChildren().add(formGrid);

        // ═══ 快捷提示 ═══
        Label hint = new Label("入库: 入库缓存→存储  |  出库: 存储→出库缓存(系统分配)  |  移库: 存储→存储");
        hint.getStyleClass().add("hint-text");
        hint.setWrapText(true);
        hint.setPadding(new Insets(0, 2, 2, 2));
        box.getChildren().add(hint);

        // ═══ 按钮行 ═══
        HBox btnRow = new HBox(5);
        btnRow.setAlignment(Pos.CENTER_LEFT);
        btnRow.setPadding(new Insets(2, 0, 4, 0));

        addBtn = new Button("➕ 添加到队列");
        addBtn.getStyleClass().add("btn-success");
        addBtn.setStyle("-fx-font-size: 11px;");
        addBtn.setTooltip(new Tooltip("将当前表单内容添加到待下发队列\n[Enter] 添加 | [Ctrl+Enter] 下发全部 | [Esc] 清空表单 | [Ctrl+D] 清空队列"));
        addBtn.setOnAction(e -> addToPending());

        // Enter 键快捷添加：在任意表单字段按 Enter → 添加到队列
        javafx.event.EventHandler<javafx.scene.input.KeyEvent> enterHandler = event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.ENTER) {
                if (event.isControlDown()) {
                    // Ctrl+Enter: 一键下发全部
                    dispatchAll();
                } else {
                    addToPending();
                }
                event.consume();
            } else if (event.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                // Escape: 清空表单
                clearForm();
                event.consume();
            } else if (event.isControlDown() && event.getCode() == javafx.scene.input.KeyCode.D) {
                // Ctrl+D: 清空队列
                pendingItems.clear();
                pendingTasks.clear();
                updatePendingCount();
                event.consume();
            }
        };
        taskTypeCombo.setOnKeyPressed(enterHandler);
        taskNoField.setOnKeyPressed(enterHandler);
        fromField.setOnKeyPressed(enterHandler);
        toField.setOnKeyPressed(enterHandler);
        maxHeightField.setOnKeyPressed(enterHandler);

        // 整个面板也监听快捷键
        box.setOnKeyPressed(enterHandler);

        // 快捷场景（紧凑型，带业务语义）
        Label quickLabel = new Label("快捷场景");
        quickLabel.getStyleClass().add("label-muted");
        quickLabel.setStyle("-fx-font-size: 10px;");

        Button quickScene2 = new Button("入库");
        quickScene2.getStyleClass().add("btn-quick");
        quickScene2.setOnAction(e -> {
            taskTypeCombo.setValue("入库");
        });

        Button quickScene3 = new Button("出库");
        quickScene3.getStyleClass().add("btn-quick");
        quickScene3.setOnAction(e -> {
            taskTypeCombo.setValue("出库");
        });

        Button quickScene4 = new Button("移库");
        quickScene4.getStyleClass().add("btn-quick");
        quickScene4.setOnAction(e -> {
            taskTypeCombo.setValue("移库");
        });

        btnRow.getChildren().addAll(addBtn, quickLabel, quickScene2, quickScene3, quickScene4);
        box.getChildren().add(btnRow);

        // ═══ 待下发队列标题 ═══
        HBox pendingHeader = new HBox(8);
        pendingHeader.setAlignment(Pos.CENTER_LEFT);
        pendingHeader.setPadding(new Insets(0, 0, 2, 0));

        Label pendingTitle = new Label("待下发队列");
        pendingTitle.getStyleClass().add("panel-subtitle");

        pendingCountLabel = new Label("空");
        pendingCountLabel.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10px; -fx-padding: 2 6; "
                + "-fx-background-color: #1e293b; -fx-background-radius: 3;");

        clearBtn = new Button("清空");
        clearBtn.getStyleClass().add("btn-secondary");
        clearBtn.setStyle("-fx-font-size: 10px; -fx-padding: 1px 8px;");
        clearBtn.setTooltip(new Tooltip("清空待下发队列"));
        clearBtn.setOnAction(e -> {
            pendingItems.clear();
            pendingTasks.clear();
            updatePendingCount();
        });

        Region pendingSpacer = new Region();
        HBox.setHgrow(pendingSpacer, Priority.ALWAYS);
        pendingHeader.getChildren().addAll(pendingTitle, pendingCountLabel, pendingSpacer, clearBtn);
        box.getChildren().add(pendingHeader);

        // ═══ 待下发列表 ═══
        pendingList = new ListView<>(pendingItems);
        pendingList.setPrefHeight(100);
        pendingList.getStyleClass().add("pending-list");

        // Delete 键移除选中项 + Ctrl+D 清空队列
        pendingList.setOnKeyPressed(event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.DELETE) {
                int idx = pendingList.getSelectionModel().getSelectedIndex();
                if (idx >= 0 && idx < pendingItems.size()) {
                    pendingItems.remove(idx);
                    pendingTasks.remove(idx);
                    updatePendingCount();
                    if (idx < pendingItems.size()) {
                        pendingList.getSelectionModel().select(idx);
                    } else if (!pendingItems.isEmpty()) {
                        pendingList.getSelectionModel().select(pendingItems.size() - 1);
                    }
                }
                event.consume();
            } else if (event.isControlDown() && event.getCode() == javafx.scene.input.KeyCode.D) {
                pendingItems.clear();
                pendingTasks.clear();
                updatePendingCount();
                event.consume();
            }
        });

        pendingList.setCellFactory(lv -> new ListCell<String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    setStyle("");
                } else {
                    setText(null);
                    String badgeText, badgeBg, badgeFg;
                    if (item.contains("[入库]")) {
                        badgeText = "入库"; badgeBg = "#14532d"; badgeFg = "#4ade80";
                    } else if (item.contains("[出库]")) {
                        badgeText = "出库"; badgeBg = "#172554"; badgeFg = "#60a5fa";
                    } else if (item.contains("[移库]")) {
                        badgeText = "移库"; badgeBg = "#422006"; badgeFg = "#fbbf24";
                    } else {
                        badgeText = null; badgeBg = null; badgeFg = null;
                    }
                    HBox row = new HBox(6);
                    row.setAlignment(Pos.CENTER_LEFT);
                    // 行号
                    Label rowNum = new Label(String.format("%2d", getIndex() + 1));
                    rowNum.setStyle("-fx-text-fill: #475569; -fx-font-size: 10px; -fx-font-family: 'Consolas', monospace; -fx-min-width: 20;");
                    row.getChildren().add(rowNum);
                    // 类型徽章
                    if (badgeText != null) {
                        Label badge = new Label(badgeText);
                        badge.setStyle("-fx-background-color: " + badgeBg + "; -fx-text-fill: " + badgeFg + ";"
                            + "-fx-font-size: 9px; -fx-font-weight: bold;"
                            + "-fx-background-radius: 3; -fx-padding: 1 5;");
                        row.getChildren().add(badge);
                    }
                    // 内容文本（去掉原 [类型] 前缀使其更干净）
                    String displayText = item.replaceFirst("\\[.*?\\]\\s*", "");
                    Label textLabel = new Label(displayText);
                    textLabel.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 11px;");
                    row.getChildren().add(textLabel);
                    setGraphic(row);
                }
            }
        });
        box.getChildren().add(pendingList);

        // ═══ 一键下发 ═══
        dispatchAllBtn = new Button("⬇ 一键下发全部任务");
        dispatchAllBtn.getStyleClass().add("btn-emphasis");
        dispatchAllBtn.setMaxWidth(Double.MAX_VALUE);
        dispatchAllBtn.setDisable(true);
        dispatchAllBtn.setOnAction(e -> dispatchAll());

        box.getChildren().add(dispatchAllBtn);

        // ═══ 浮层 Toast（unmanaged，手动定位，不影响内层 VBox 布局） ═══
        feedbackLabel = new Label();
        feedbackLabel.setWrapText(true);
        feedbackLabel.setAlignment(Pos.CENTER);
        feedbackLabel.setPadding(new Insets(6, 14, 6, 14));
        feedbackLabel.setStyle(
                "-fx-font-size: 11px; -fx-font-weight: bold; -fx-background-radius: 6;"
                + "-fx-border-radius: 6; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.4), 8, 0.2, 0, 2);");
        feedbackLabel.setVisible(false);
        feedbackLabel.setManaged(false); // 永远不参与布局计算
        box.getChildren().add(feedbackLabel);

        return box;
    }

    /** 清空表单输入 */
    private void clearForm() {
        fromField.clear();
        toField.clear();
        maxHeightField.clear();
        taskNoField.setText("Z" + System.currentTimeMillis());
        taskTypeCombo.setValue("入库");
    }

    /** 添加任务到待下发列表 */
    private void addToPending() {
        String taskType = taskTypeCombo.getValue();
        String taskNo = taskNoField.getText().trim();
        String from = fromField.getText().trim();
        String to = toField.getText().trim();

        if (taskNo.isEmpty()) {
            taskNo = "Z" + System.currentTimeMillis();
            taskNoField.setText(taskNo);
        }
        if (from.isEmpty()) {
            System.err.println("[GUI] 请填写源位编码");
            return;
        }
        // 出库任务的目标位置由系统自动分配，无需填写；移库需填写目标位
        if (!"出库".equals(taskType) && to.isEmpty()) {
            System.err.println("[GUI] 请填写目标位编码");
            return;
        }

        // 入库任务必须填写最大堆高；移库可选
        Integer maxHeight = null;
        if ("入库".equals(taskType)) {
            String mhRaw = maxHeightField.getText().trim();
            if (mhRaw.isEmpty()) {
                System.err.println("[GUI] 入库任务请填写最大堆高");
                return;
            }
            try {
                maxHeight = Integer.parseInt(mhRaw);
            } catch (NumberFormatException ex) {
                System.err.println("[GUI] 最大堆高必须为整数: " + mhRaw);
                return;
            }
        } else if ("移库".equals(taskType)) {
            String mhRaw = maxHeightField.getText().trim();
            if (!mhRaw.isEmpty()) {
                try {
                    maxHeight = Integer.parseInt(mhRaw);
                } catch (NumberFormatException ex) {
                    System.err.println("[GUI] 最大堆高必须为整数: " + mhRaw);
                    return;
                }
            }
        }

        // 检查是否重复
        for (PendingTask pt : pendingTasks) {
            if (pt.taskNo.equals(taskNo)) {
                System.err.println("[GUI] 任务号 " + taskNo + " 已在待下发列表中");
                return;
            }
        }

        pendingTasks.add(new PendingTask(taskType, taskNo, from, to, maxHeight));

        String displayTo = to.isEmpty() ? "自动" : to;
        String displayMh = (maxHeight != null) ? (" 堆高=" + maxHeight) : "";
        pendingItems.add(String.format("[%s] %-8s %s → %s%s", taskType, taskNo, from, displayTo, displayMh));
        updatePendingCount();

        System.out.println("[GUI] 已添加任务到待下发列表: " + taskNo + " (" + taskType + " " + from + "→" + displayTo + ")");

        // 自动生成下一个任务号
        taskNoField.setText("Z" + System.currentTimeMillis());
    }

    /** 一键下发所有待下发任务 */
    private void dispatchAll() {
        if (pendingTasks.isEmpty()) {
            System.err.println("[GUI] 待下发列表为空");
            showFeedback("⚠ 待下发列表为空，请先添加任务", "#f59e0b", "#422006", false);
            return;
        }

        int count = pendingTasks.size();

        // 统计任务类型
        long inCount = pendingTasks.stream().filter(t -> "入库".equals(t.taskType)).count();
        long outCount = pendingTasks.stream().filter(t -> "出库".equals(t.taskType)).count();
        long moveCount = pendingTasks.stream().filter(t -> "移库".equals(t.taskType)).count();

        StringBuilder summary = new StringBuilder();
        if (inCount > 0) summary.append("入库: ").append(inCount).append("  ");
        if (outCount > 0) summary.append("出库: ").append(outCount).append("  ");
        if (moveCount > 0) summary.append("移库: ").append(moveCount);

        // 确认对话框
        String confirmMsg = "任务汇总: " + summary.toString() + "\n此操作将立即执行，请确认信息无误。";
        boolean ok = DialogUtil.confirm(
                pane.getScene().getWindow(),
                "确认下发",
                "确定要一键下发全部 " + count + " 个任务吗？\n" + confirmMsg);
        if (ok) {
            // 复制一份后清空（避免并发修改）
            List<PendingTask> tasksToDispatch = new ArrayList<>(pendingTasks);
            pendingItems.clear();
            pendingTasks.clear();
            updatePendingCount();

            System.out.println("[GUI] ========== 一键下发 " + count + " 个任务 ==========");

            // 一次性传入所有任务，由回调方并发处理
            callback.onBatchDispatch(tasksToDispatch);

            // 成功反馈
            StringBuilder detail = new StringBuilder();
            if (inCount > 0) detail.append(inCount).append("入 ");
            if (outCount > 0) detail.append(outCount).append("出 ");
            if (moveCount > 0) detail.append(moveCount).append("移");
            showFeedback("✓ 已成功下发 " + count + " 个任务（" + detail.toString().trim() + "）",
                    "#4ade80", "#14532d", false);
        } else {
            showFeedback("已取消下发", "#94a3b8", "#1e293b", false);
        }
    }

    /**
     * 显示错误反馈（供外部调用，如 GuiMain 下发任务异常时）
     * 必须在 JavaFX 线程中调用。
     */
    public void showError(String msg) {
        showFeedback(msg, "#fca5a5", "#450a0a", true);
    }

    /** 显示操作反馈 Toast：从面板底部弹出，不影响面板布局。
     * @param longDuration  true 时（错误消息）停留 5 秒，否则 3 秒 */
    private void showFeedback(String msg, String textColor, String bgColor, boolean longDuration) {
        if (feedbackFade != null) {
            feedbackFade.stop();
        }
        feedbackLabel.setText(msg);
        feedbackLabel.setStyle("-fx-text-fill: " + textColor + "; -fx-background-color: " + bgColor + ";"
                + "-fx-font-size: 11px; -fx-font-weight: bold; -fx-background-radius: 6; -fx-border-radius: 6;"
                + "-fx-padding: 6 14;"
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.4), 8, 0.2, 0, 2);");

        // 手动定位：面板底部居中，不依赖 StackPane 对齐；宽度/高度随消息内容自适应
        double pw = pane.getWidth();
        double ph = pane.getHeight();
        if (pw > 10 && ph > 10) {
            double toastW = Math.min(pw - 24, 420);
            double toastH = Math.max(36, feedbackLabel.prefHeight(toastW) + 12);
            feedbackLabel.setMaxWidth(toastW);
            feedbackLabel.resizeRelocate(
                    (pw - toastW) / 2,
                    ph - toastH - 16,  // 距底部 16px（按钮上方）
                    toastW,
                    toastH);
        } else {
            feedbackLabel.setPrefWidth(280);
        }

        feedbackLabel.setVisible(true);

        // 动画：0~0.2s 滑入（translateY 从 -20 到 0）→ 停留 → 0.4s 滑出 + 淡出
        feedbackLabel.setOpacity(0.0);
        feedbackLabel.setTranslateY(-20);

        double holdSeconds = longDuration ? 5.0 : 3.0;
        feedbackFade = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new javafx.animation.KeyValue(feedbackLabel.opacityProperty(), 0.0),
                        new javafx.animation.KeyValue(feedbackLabel.translateYProperty(), -20)),
                new KeyFrame(Duration.millis(200),
                        new javafx.animation.KeyValue(feedbackLabel.opacityProperty(), 1.0),
                        new javafx.animation.KeyValue(feedbackLabel.translateYProperty(), 0)),
                new KeyFrame(Duration.seconds(holdSeconds),
                        new javafx.animation.KeyValue(feedbackLabel.opacityProperty(), 1.0),
                        new javafx.animation.KeyValue(feedbackLabel.translateYProperty(), 0)),
                new KeyFrame(Duration.seconds(holdSeconds + 0.4),
                        new javafx.animation.KeyValue(feedbackLabel.opacityProperty(), 0.0),
                        new javafx.animation.KeyValue(feedbackLabel.translateYProperty(), -20))
        );
        feedbackFade.setOnFinished(e -> {
            feedbackLabel.setVisible(false);
            feedbackLabel.setTranslateY(0); // 复位
        });
        feedbackFade.play();
    }

    private void updatePendingCount() {
        int count = pendingTasks.size();
        if (count == 0) {
            pendingCountLabel.setText("空");
            pendingCountLabel.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10px; -fx-padding: 2 6; "
                    + "-fx-background-color: #1e293b; -fx-background-radius: 3;");
            stopDispatchGlow();
        } else {
            pendingCountLabel.setText(count + " 个任务");
            pendingCountLabel.setStyle("-fx-text-fill: #4ade80; -fx-font-size: 10px; -fx-padding: 2 6; "
                    + "-fx-background-color: #14532d; -fx-background-radius: 3;");
            startDispatchGlow();
        }
        dispatchAllBtn.setDisable(count == 0);
    }

    /** 下发按钮发光动画 */
    private void startDispatchGlow() {
        if (dispatchGlow != null && dispatchGlow.getStatus() == Timeline.Status.RUNNING) return;
        DropShadow glow = new DropShadow();
        glow.setColor(Color.web("#a78bfa"));
        glow.setRadius(6);
        glow.setSpread(0.3);
        dispatchAllBtn.setEffect(glow);
        dispatchGlow = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new javafx.animation.KeyValue(glow.radiusProperty(), 6),
                        new javafx.animation.KeyValue(glow.spreadProperty(), 0.3)),
                new KeyFrame(Duration.millis(900),
                        new javafx.animation.KeyValue(glow.radiusProperty(), 16),
                        new javafx.animation.KeyValue(glow.spreadProperty(), 0.6))
        );
        dispatchGlow.setAutoReverse(true);
        dispatchGlow.setCycleCount(Timeline.INDEFINITE);
        dispatchGlow.play();
    }

    private void stopDispatchGlow() {
        if (dispatchGlow != null) {
            dispatchGlow.stop();
            dispatchGlow = null;
        }
        dispatchAllBtn.setEffect(null);
    }
}
