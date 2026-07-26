package com.warehouse.wcs.ui;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.wms.WmsTaskService;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;

import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.*;

/**
 * 任务执行监控面板（美化版）
 *
 * 实时显示每个任务计划的步骤执行状态，带类型色标和步骤可视化。
 */
public class TaskMonitorPanel {

    private final TaskPlanStore taskPlanStore;
    private final StepExecutor stepExecutor;
    private final PositionService positionService;
    private final AgvTaskQueue agvTaskQueue;
    private final WmsTaskService wmsTaskService;
    private final VBox pane;
    private final VBox plansContainer;
    private final ScrollPane scrollPane;
    private String lastFingerprint = ""; // 脏检查：上次渲染的指纹

    // 标题栏动态元素
    private final Label countBadge;

    public TaskMonitorPanel(TaskPlanStore taskPlanStore, StepExecutor stepExecutor,
                            PositionService positionService, AgvTaskQueue agvTaskQueue,
                            WmsTaskService wmsTaskService) {
        this.taskPlanStore = taskPlanStore;
        this.stepExecutor = stepExecutor;
        this.positionService = positionService;
        this.agvTaskQueue = agvTaskQueue;
        this.wmsTaskService = wmsTaskService;

        plansContainer = new VBox(5);
        plansContainer.setPadding(new Insets(4));

        scrollPane = new ScrollPane(plansContainer);
        scrollPane.setFitToWidth(true);
        scrollPane.setPrefViewportHeight(Region.USE_COMPUTED_SIZE);
        scrollPane.getStyleClass().add("monitor-scroll");

        pane = new VBox(3);
        pane.setPadding(new Insets(5));
        pane.getStyleClass().add("panel-card");

        // 标题栏：标题 + 活跃任务数
        HBox titleBar = new HBox(10);
        titleBar.setAlignment(Pos.CENTER_LEFT);

        Label title = new Label("\uD83D\uDCCA 任务执行监控");
        title.getStyleClass().add("panel-title");

        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);

        countBadge = new Label();
        countBadge.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #94a3b8; "
                + "-fx-font-size: 10px; -fx-padding: 2 8; -fx-background-radius: 10;");

        titleBar.getChildren().addAll(title, titleSpacer, countBadge);

        pane.getChildren().addAll(titleBar, scrollPane);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);
    }

    public Pane getPane() {
        return pane;
    }

    /**
     * 刷新任务监控视图
     */
    public void refresh() {
        if (taskPlanStore == null) return;

        Collection<TaskPlan> allPlans = taskPlanStore.getAllPlans();

        // 过滤掉已完成的任务，只显示未完成的任务（包括 FAILED 的任务继续显示）
        //  - 所有步骤 DONE → 任务完成，隐藏
        List<TaskPlan> activePlans = new ArrayList<>();
        for (TaskPlan plan : allPlans) {
            boolean allDone = plan.getAllSteps().stream()
                    .allMatch(s -> s.getStatus() == StepStatus.DONE);
            if (!allDone) {
                activePlans.add(plan);
            }
        }

        // 脏检查：计算指纹，数据未变则跳过 UI 重建
        String fingerprint;
        if (activePlans.isEmpty()) {
            fingerprint = "__EMPTY__";
        } else {
            StringBuilder fp = new StringBuilder();
            // 执行中的任务置顶，再按任务号排序
            activePlans.sort(Comparator
                    .comparingInt((TaskPlan p) ->
                            p.getAllSteps().stream().anyMatch(s -> s.getStatus() == StepStatus.EXECUTING) ? 0 : 1)
                    .thenComparing(TaskPlan::getTaskNo));
            for (TaskPlan plan : activePlans) {
                fp.append(plan.getTaskNo()).append(':');
                for (TaskStep s : plan.getAllSteps()) {
                    fp.append(s.getStatus().name().charAt(0));
                    // RCS/AGV 执行状态(0~6)变化也要刷新，否则状态徽章不更新
                    fp.append('G').append(s.getAgvStatus() == null ? "X" : s.getAgvStatus());
                    // 取货完成状态变化也影响按钮显示，纳入指纹
                    if (stepExecutor != null && stepExecutor.isPickupCompleted(s.getStepId())) {
                        fp.append('P');
                    }
                    // AGV 指派变化影响展示，纳入指纹
                    if (s.getAssignedAgvId() != null) {
                        fp.append('A').append(s.getAssignedAgvId().hashCode());
                    }
                }
                fp.append(';');
            }
            fingerprint = fp.toString();
        }
        if (fingerprint.equals(lastFingerprint) && !plansContainer.getChildren().isEmpty()) {
            return; // 数据未变，跳过重建
        }
        lastFingerprint = fingerprint;

        if (activePlans.isEmpty()) {
            countBadge.setVisible(false);
            plansContainer.getChildren().clear();
            // 空状态卡片（虚线边框设计，宽度跟随 ScrollPane）
            VBox emptyBox = new VBox(10);
            emptyBox.setAlignment(Pos.CENTER);
            emptyBox.setPadding(new Insets(30, 20, 30, 20));
            emptyBox.setStyle("-fx-background-color: #0f172a; "
                    + "-fx-border-color: #1e293b; -fx-border-width: 2; "
                    + "-fx-border-style: segments(6, 4); "
                    + "-fx-border-radius: 8; -fx-background-radius: 8;");
            emptyBox.prefWidthProperty().bind(scrollPane.widthProperty().subtract(16));
            emptyBox.prefHeightProperty().bind(scrollPane.heightProperty().subtract(15));

            Label emptyIcon = new Label("\uD83D\uDCED");
            emptyIcon.setStyle("-fx-font-size: 28px; -fx-opacity: 0.5;");
            emptyIcon.setAlignment(Pos.CENTER);
            emptyIcon.setMaxWidth(Double.MAX_VALUE);

            Label emptyText = new Label("暂无活跃任务");
            emptyText.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 13px; -fx-font-weight: bold;");
            emptyText.setAlignment(Pos.CENTER);
            emptyText.setMaxWidth(Double.MAX_VALUE);

            Label emptyHint = new Label("任务编排成功后此处实时显示");
            emptyHint.setStyle("-fx-text-fill: #334155; -fx-font-size: 10px;");
            emptyHint.setAlignment(Pos.CENTER);
            emptyHint.setMaxWidth(Double.MAX_VALUE);
            emptyHint.setWrapText(true);

            emptyBox.getChildren().addAll(emptyIcon, emptyText, emptyHint);
            plansContainer.getChildren().add(emptyBox);
            return;
        }

        plansContainer.getChildren().clear();
        countBadge.setVisible(true);
        countBadge.setText(activePlans.size() + " 个活跃");

        for (TaskPlan plan : activePlans) {
            VBox card = buildPlanCard(plan);
            card.setOpacity(0);
            plansContainer.getChildren().add(card);
            // 淡入动画
            FadeTransition ft = new FadeTransition(Duration.millis(250), card);
            ft.setFromValue(0);
            ft.setToValue(1);
            ft.play();
        }
    }

    /** 任务类型→颜色映射 */
    private static Color getTaskTypeColor(String taskType) {
        return UiKit.getTypeColor(taskType);
    }

    private VBox buildPlanCard(TaskPlan plan) {
        VBox card = new VBox(4);
        card.setPadding(new Insets(8, 10, 8, 10));

        Color taskColor = getTaskTypeColor(plan.getTaskType());
        // 左侧彩色强调条
        String accentColor;
        String rawType = plan.getTaskType();
        if (rawType == null) accentColor = "#64748b";
        else if (rawType.contains("入库")) accentColor = "#3b82f6";
        else if (rawType.contains("出库")) accentColor = "#f59e0b";
        else if (rawType.contains("补空架")) accentColor = "#4ade80";
        else accentColor = "#64748b";
        card.setStyle(
                "-fx-background-color: #0f172a;" +
                "-fx-border-color: " + accentColor + " #1e293b #1e293b #1e293b;" +
                "-fx-border-width: 0 1 1 3;" +
                "-fx-border-radius: 0 6 6 0;" +
                "-fx-background-radius: 6;" +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.12), 4, 0, 0, 1);"
        );

        // 任务完成状态
        boolean allDone = plan.getAllSteps().stream().allMatch(s -> s.getStatus() == StepStatus.DONE);
        boolean hasFailed = plan.getAllSteps().stream().anyMatch(s -> s.getStatus() == StepStatus.FAILED);
        boolean isRunning = plan.getAllSteps().stream()
                .anyMatch(s -> s.getStatus() == StepStatus.EXECUTING);

        // 任务头部
        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);

        // 任务类型彩色标签
        Label taskTypeBadge = new Label(plan.getTaskType());
        taskTypeBadge.setStyle(String.format(
                "-fx-background-color: %s22; -fx-text-fill: %s; -fx-font-size: 10px; "
                + "-fx-padding: 1 5; -fx-background-radius: 3; -fx-font-weight: bold;",
                toHex(taskColor), toHex(taskColor)));

        Label taskNoLabel = new Label(plan.getTaskNo());
        taskNoLabel.setStyle("-fx-text-fill: #f1f5f9; -fx-font-weight: bold; -fx-font-size: 12px; -fx-cursor: hand;");
        installCopyOnClick(taskNoLabel, plan.getTaskNo());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // 步骤状态 badge
        String stepStatusText = plan.getCurrentStepIndex() + "/" + plan.getTotalSteps();
        String stepStatusColor;
        if (hasFailed) stepStatusColor = "#ef4444";
        else if (allDone) stepStatusColor = "#22c55e";
        else if (isRunning) stepStatusColor = "#f59e0b";
        else stepStatusColor = "#64748b";
        Label stepBadge = new Label(stepStatusText);
        stepBadge.setStyle("-fx-text-fill: " + stepStatusColor + "; -fx-font-size: 11px; -fx-font-weight: bold;"
                + " -fx-font-family: 'Consolas';");

        // 详情按钮（缩小为文字链接风格）
        Button detailBtn = smallButton("详情", "#1e293b", "#94a3b8");
        detailBtn.setOnAction(e -> showTaskDetail(plan));

        // 取消按钮：放在最右侧，小且淡色
        Button cancelBtn = smallButton("取消", "#1e293b", "#64748b");
        String cancelRejectReason = wmsTaskService.getCancelRejectReason(plan);
        if (cancelRejectReason != null) {
            cancelBtn.setDisable(true);
            cancelBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #475569; "
                    + "-fx-font-size: 10px; -fx-padding: 1 6; -fx-background-radius: 3;");
        } else if (allDone || hasFailed) {
            cancelBtn.setVisible(false);
        } else {
            cancelBtn.setOnAction(e -> cancelTask(plan.getTaskNo()));
            cancelBtn.setOnMouseEntered(e -> cancelBtn.setStyle("-fx-background-color: #7c2d12; -fx-text-fill: #f97316; "
                    + "-fx-font-size: 10px; -fx-padding: 1 6; -fx-background-radius: 3;"));
            cancelBtn.setOnMouseExited(e -> cancelBtn.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #64748b; "
                    + "-fx-font-size: 10px; -fx-padding: 1 6; -fx-background-radius: 3;"));
        }

        header.getChildren().addAll(taskTypeBadge, taskNoLabel, spacer, stepBadge, detailBtn, cancelBtn);

        // 源位置 → 目标位置
        HBox originRow = null;
        if (plan.getFromCode() != null || plan.getToCode() != null) {
            originRow = new HBox(6);
            originRow.setPadding(new Insets(0, 2, 0, 8));
            originRow.setAlignment(Pos.CENTER_LEFT);
            String fromStr = plan.getFromCode() != null ? plan.getFromCode() : "-";
            String toStr = plan.getToCode() != null ? plan.getToCode() : "-";
            Label originValue = new Label(fromStr + "  →  " + toStr);
            originValue.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10px; -fx-font-family: 'Consolas';");
            originRow.getChildren().add(originValue);
        }

        // 步骤可视化进度条（圆角条 + 空隙）
        HBox progressBar = new HBox(3);
        progressBar.setPadding(new Insets(4, 2, 0, 8));
        List<TaskStep> allSteps = plan.getAllSteps();
        for (int i = 0; i < allSteps.size(); i++) {
            TaskStep step = allSteps.get(i);
            Rectangle dot = new Rectangle(24, 5);
            dot.setArcWidth(3);
            dot.setArcHeight(3);
            switch (step.getStatus()) {
                case DONE:      dot.setFill(Color.web("#22c55e")); break;
                case EXECUTING: dot.setFill(Color.web("#f59e0b")); break;
                case FAILED:    dot.setFill(Color.web("#ef4444")); break;
                default:        dot.setFill(Color.web("#334155")); break;
            }
            progressBar.getChildren().add(dot);
        }

        // 步骤列表
        VBox stepsBox = new VBox(4);
        stepsBox.setPadding(new Insets(2, 0, 0, 8));

        for (TaskStep step : plan.getAllSteps()) {
            stepsBox.getChildren().add(buildStepRow(step));
        }

        if (originRow != null) {
            card.getChildren().addAll(header, originRow, progressBar, stepsBox);
        } else {
            card.getChildren().addAll(header, progressBar, stepsBox);
        }
        return card;
    }

    private HBox buildStepRow(TaskStep step) {
        HBox row = new HBox(6);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(1, 0, 1, 0));

        // 步骤状态图标
        String icon;
        String iconColor;
        switch (step.getStatus()) {
            case DONE:      icon = "\u2713"; iconColor = "#22c55e"; break;
            case EXECUTING: icon = "\u25B6"; iconColor = "#f59e0b"; break;
            case FAILED:    icon = "\u2717"; iconColor = "#ef4444"; break;
            default:        icon = "\u25CB"; iconColor = "#475569";
        }

        Label iconLabel = new Label(icon);
        iconLabel.setStyle("-fx-text-fill: " + iconColor + "; -fx-font-weight: bold; -fx-font-size: 10px;");
        iconLabel.setPrefWidth(14);

        // 步骤类型映射为中文
        String stepTypeName;
        switch (step.getStepType()) {
            case LATENT: stepTypeName = "潜伏"; break;
            case CARRY:  stepTypeName = "搬运"; break;
            default:     stepTypeName = step.getStepType().name();
        }

        // 步骤信息
        String stepText = String.format("#%d %s  %s \u2192 %s",
                step.getStepNo(),
                stepTypeName,
                step.getFromPosition() != null ? step.getFromPosition() : "?",
                step.getToPosition() != null ? step.getToPosition() : "?");
        Label stepLabel = new Label(stepText);
        stepLabel.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 10px; -fx-font-family: 'Consolas';");
        stepLabel.setMinWidth(Region.USE_PREF_SIZE); // 永远显示完整步骤信息

        // 左侧固定信息区：图标 + 步骤描述 + 托盘码（不被失败原因挤压）
        HBox leftInfo = new HBox(6);
        leftInfo.setAlignment(Pos.CENTER_LEFT);
        leftInfo.getChildren().addAll(iconLabel, stepLabel);
        leftInfo.setMinWidth(Region.USE_PREF_SIZE);
        leftInfo.setMaxWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(leftInfo, Priority.NEVER);

        // 搬运AGV执行中且有托盘码时展示
        if (step.getStatus() == StepStatus.EXECUTING && step.getPalletCode() != null
                && !step.getPalletCode().isEmpty()) {
            Label palletBadge = new Label("📦 " + step.getPalletCode());
            palletBadge.setStyle("-fx-background-color: #1a3a2a; -fx-text-fill: #4ade80; "
                    + "-fx-font-size: 10px; -fx-padding: 1 6; -fx-background-radius: 3; "
                    + "-fx-font-weight: bold;");
            leftInfo.getChildren().add(palletBadge);
        }

        // RCS/AGV 执行状态徽章（0~6）：init/已分解/已派发/任务中/已完成/已取消/异常
        leftInfo.getChildren().add(UiKit.agvStatusBadge(step.getAgvStatus()));

        // 中间 spacer：把失败原因和操作按钮推到右侧
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // 右侧动态区：失败原因 + 操作按钮
        HBox rightBox = new HBox(6);
        rightBox.setAlignment(Pos.CENTER_RIGHT);

        // 失败原因
        if (step.getStatus() == StepStatus.FAILED && step.getFailReason() != null) {
            Label failLabel = new Label("(" + step.getFailReason() + ")");
            failLabel.getStyleClass().add("step-failed");
            failLabel.setStyle("-fx-font-size: 10px;");
            failLabel.setMinWidth(0);                  // 空间不足时允许缩小
            failLabel.setMaxWidth(260);                // 空间充足时也不要占满整行
            failLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
            failLabel.setWrapText(false);
            Tooltip tip = new Tooltip(step.getFailReason());
            tip.setWrapText(true);
            tip.setMaxWidth(400);
            failLabel.setTooltip(tip);
            rightBox.getChildren().add(failLabel);
        }

        // 操作按钮区
        if (step.getStatus() == StepStatus.FAILED && stepExecutor != null) {
            // FAILED：重试按钮
            Button retryBtn = smallButton("重试", "#7c2d12", "#f97316");
            retryBtn.setOnAction(e -> {
                System.out.println("[GUI] 重试步骤: stepId=" + step.getStepId());
                stepExecutor.retryFailedStep(step);
            });
            rightBox.getChildren().add(retryBtn);

        } else if (step.getStatus() == StepStatus.EXECUTING && stepExecutor != null) {
            // EXECUTING：取货完成后才能手动完成
            boolean pickupDone = stepExecutor.isPickupCompleted(step.getStepId());

            if (!pickupDone) {
                Button pickupBtn = smallButton("取货完成", "#1e3a5f", "#60a5fa");
                pickupBtn.setOnAction(e -> {
                    System.out.println("[GUI] 取货完成: stepId=" + step.getStepId() + " (" + stepText + ")");
                    stepExecutor.handleRcsCallback(step.getStepId(), 3, 3);
                });
                rightBox.getChildren().add(pickupBtn);
            } else {
                Button completeBtn = smallButton("手动完成", "#166534", "#4ade80");
                completeBtn.setOnAction(e -> {
                    System.out.println("[GUI] 手动触发完成: stepId=" + step.getStepId() + " (" + stepText + ")");
                    stepExecutor.handleRcsCallback(step.getStepId(), 4, 3);
                });
                rightBox.getChildren().add(completeBtn);
            }
        }

        row.getChildren().addAll(leftInfo, spacer, rightBox);
        return row;
    }

    /** 统一样式的小按钮 */
    private Button smallButton(String text, String bgColor, String textColor) {
        Button btn = new Button(text);
        btn.setMinWidth(Region.USE_PREF_SIZE);
        btn.setFocusTraversable(false);
        btn.setStyle(String.format(
                "-fx-background-color: %s; -fx-text-fill: %s; " +
                "-fx-font-size: 10px; -fx-padding: 1 6; " +
                "-fx-background-radius: 3; -fx-cursor: hand;", bgColor, textColor));
        return btn;
    }

    /** 弹出任务详情窗口（展示该任务所有步骤的完整信息） */
    private void showTaskDetail(TaskPlan plan) {
        Stage detailStage = new Stage();
        detailStage.initModality(Modality.NONE);
        detailStage.setTitle("任务详情 - " + plan.getTaskNo());

        VBox root = new VBox(0);
        root.setStyle("-fx-background-color: #0b1120;");

        // ========== 顶部标题栏 ==========
        String planStatus = getPlanStatusText(plan);
        String typeLabel, typeColor;
        String rawType = plan.getTaskType();
        if (rawType == null) {
            typeLabel = "未知"; typeColor = "#64748b";
        } else if (rawType.contains("入库")) {
            typeLabel = rawType; typeColor = "#3b82f6";
        } else if (rawType.contains("出库")) {
            typeLabel = rawType; typeColor = "#f59e0b";
        } else if (rawType.contains("补空架")) {
            typeLabel = rawType; typeColor = "#10b981";
        } else {
            typeLabel = rawType; typeColor = "#64748b";
        }
        String statusColor;
        switch (planStatus) {
            case "已完成": statusColor = "#22c55e"; break;
            case "执行失败": statusColor = "#ef4444"; break;
            case "已取消": statusColor = "#a855f7"; break;
            case "执行中": statusColor = "#3b82f6"; break;
            default: statusColor = "#64748b";
        }

        // 顶部区域
        VBox topBar = new VBox(10);
        topBar.setPadding(new Insets(16, 20, 12, 20));
        topBar.setStyle("-fx-background-color: #0f172a; -fx-border-color: #1e293b; "
                + "-fx-border-width: 0 0 1 0;");

        // 标题行：类型徽章 + 任务号 + 状态徽章
        Label taskNoLabel = new Label(plan.getTaskNo());
        taskNoLabel.setStyle("-fx-text-fill: #f1f5f9; -fx-font-size: 16px; -fx-font-weight: bold;");

        Label typeBadge = UiKit.badge(typeLabel, typeColor, "#0b1120");
        Label statusBadge = UiKit.badge(planStatus, statusColor, "#0b1120");

        HBox titleRow = new HBox(10, taskNoLabel, typeBadge, statusBadge);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        // 进度条
        int doneCount = (int) plan.getAllSteps().stream()
                .filter(s -> s.getStatus() == StepStatus.DONE).count();
        int total = plan.getTotalSteps();
        double progress = total > 0 ? (double) doneCount / total : 0;

        HBox progressRow = new HBox(8);
        progressRow.setAlignment(Pos.CENTER_LEFT);
        // 进度条容器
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

        // 源位置/目标位置信息行
        HBox originRow = null;
        if (plan.getFromCode() != null || plan.getToCode() != null) {
            originRow = new HBox(8);
            originRow.setPadding(new Insets(4, 0, 0, 0));
            originRow.setAlignment(Pos.CENTER_LEFT);
            String fromStr = plan.getFromCode() != null ? plan.getFromCode() : "-";
            String toStr = plan.getToCode() != null ? plan.getToCode() : "-";
            Label originText = new Label(fromStr + "  →  " + toStr);
            originText.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px; -fx-font-family: 'Consolas';");
            originRow.getChildren().add(originText);
        }

        topBar.getChildren().addAll(titleRow, progressRow);
        if (originRow != null) {
            topBar.getChildren().add(originRow);
        }

        // ========== 步骤列表（时间线风格） ==========
        VBox stepsContainer = new VBox(0);
        stepsContainer.setPadding(new Insets(8, 20, 8, 20));

        List<TaskStep> allSteps = plan.getAllSteps();
        for (int i = 0; i < allSteps.size(); i++) {
            boolean isLast = (i == allSteps.size() - 1);
            stepsContainer.getChildren().add(buildStepRow(allSteps.get(i), allSteps.get(i).getStepNo(), isLast));
        }

        ScrollPane stepScroll = new ScrollPane(stepsContainer);
        stepScroll.setFitToWidth(true);
        stepScroll.setPrefViewportHeight(420);
        stepScroll.setStyle("-fx-background: #0b1120; -fx-background-color: #0b1120;");

        // ========== 底部按钮栏 ==========
        HBox btnBox = new HBox(10);
        btnBox.setAlignment(Pos.CENTER_RIGHT);
        btnBox.setPadding(new Insets(10, 20, 14, 20));
        btnBox.setStyle("-fx-background-color: #0f172a; -fx-border-color: #1e293b; "
                + "-fx-border-width: 1 0 0 0;");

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

    private static final int STEP_ROW_MIN_HEIGHT = 78;

    /** 时间线风格的步骤行 */
    private HBox buildStepRow(TaskStep step, int stepNo, boolean isLast) {
        HBox row = new HBox(0);
        row.setMinHeight(STEP_ROW_MIN_HEIGHT);
        // 不设 maxHeight，让内容自然撑开，ScrollPane 负责滚动

        // 左侧时间线区（圆点 + 连线）
        String dotColor, dotBg;
        switch (step.getStatus()) {
            case DONE:      dotColor = "#22c55e"; dotBg = "#052e16"; break;
            case EXECUTING: dotColor = "#f59e0b"; dotBg = "#451a03"; break;
            case FAILED:    dotColor = "#ef4444"; dotBg = "#450a0a"; break;
            case CANCELLED: dotColor = "#a855f7"; dotBg = "#2e1065"; break;
            default:        dotColor = "#475569"; dotBg = "#0f172a";
        }

        // 左侧时间线列
        VBox timeline = new VBox(0);
        timeline.setPrefWidth(36);
        timeline.setMinWidth(36);
        timeline.setMaxWidth(36);
        timeline.setAlignment(Pos.TOP_CENTER);
        timeline.setPadding(new Insets(10, 0, 0, 0));

        // 圆点（固定大小）
        StackPane dot = new StackPane();
        dot.setPrefSize(12, 12);
        dot.setMinSize(12, 12);
        dot.setMaxSize(12, 12);
        String dotStyle = "-fx-background-color: " + dotBg + "; -fx-border-color: " + dotColor
                + "; -fx-border-width: 2; -fx-background-radius: 6; -fx-border-radius: 6;";
        if (step.getStatus() == StepStatus.DONE || step.getStatus() == StepStatus.EXECUTING) {
            String dotInnerStyle = "-fx-background-color: " + dotColor
                    + "; -fx-background-radius: 2.5; -fx-min-width: 5; -fx-min-height: 5; -fx-max-width: 5; -fx-max-height: 5;";
            Region dotInner = new Region();
            dotInner.setStyle(dotInnerStyle);
            dot.setStyle(dotStyle);
            dot.getChildren().add(dotInner);
        } else {
            dot.setStyle(dotStyle);
        }

        // 连线 — Vgrow 让竖线自动填满圆点到行底的剩余空间，连接下一行圆点
        Region line = new Region();
        line.setPrefWidth(2);
        line.setMinWidth(2);
        line.setMaxWidth(2);
        if (!isLast) {
            VBox.setVgrow(line, Priority.ALWAYS);
            line.setMinHeight(4);
            String lineColor = (step.getStatus() == StepStatus.DONE) ? "#22c55e" : "#1e293b";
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

        // 步骤头部行：序号 + 类型 + 状态徽章 + 路径
        String stepTypeLabel;
        switch (step.getStepType()) {
            case LATENT: stepTypeLabel = "潜伏AGV"; break;
            case CARRY:  stepTypeLabel = "搬运AGV"; break;
            default:     stepTypeLabel = step.getStepType().name();
        }

        Label stepTitle = new Label("#" + stepNo + "  " + stepTypeLabel);
        stepTitle.setStyle("-fx-text-fill: " + dotColor + "; -fx-font-size: 13px; -fx-font-weight: bold;");

        Label statusPill = UiKit.badge(step.getStatus().getDesc(), dotBg, dotColor);

        // 路径：FROM → TO
        String from = step.getFromPosition() != null ? step.getFromPosition() : "?";
        String to = step.getToPosition() != null ? step.getToPosition() : "?";
        Region arrowPath = new Region();
        arrowPath.setPrefHeight(1);

        HBox headerRow = new HBox(8, stepTitle, statusPill, UiKit.agvStatusBadge(step.getAgvStatus()));
        headerRow.setAlignment(Pos.CENTER_LEFT);

        // 路径行
        HBox pathRow = new HBox(6);
        pathRow.setAlignment(Pos.CENTER_LEFT);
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

        String agvStateText = UiKit.agvStatusText(step.getAgvStatus());
        String cmdId = step.getAgvCommandId() != null ? step.getAgvCommandId() : "-";
        String agvId = step.getAssignedAgvId() != null ? step.getAssignedAgvId() : "-";

        HBox agvRow = new HBox(8);
        agvRow.setAlignment(Pos.CENTER_LEFT);
        Label agvLabel = new Label("AGV");
        agvLabel.setStyle("-fx-text-fill: #475569; -fx-font-size: 10px;");
        Label agvValue = new Label(agvId + " · " + agvStateText);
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
            String palletBg = "#064e3b"; String palletFg = "#34d399";
            Label palletBadge = UiKit.badge("托盘: " + step.getPalletCode(), palletBg, palletFg);
            card.getChildren().add(palletBadge);
        }

        // 仓位期望状态
        VBox posBox = new VBox(1);
        String expectFrom = step.getExpectFromState() != null ? step.getExpectFromState().name() : "-";
        String afterFrom = step.getAfterFromState() != null ? step.getAfterFromState().name() : "-";
        String expectTo = step.getExpectToState() != null ? step.getExpectToState().name() : "-";
        String afterTo = step.getAfterToState() != null ? step.getAfterToState().name() : "-";
        if (!"-".equals(expectFrom) || !"-".equals(afterFrom)
                || !"-".equals(expectTo) || !"-".equals(afterTo)) {
            Label fromState = new Label("源: " + expectFrom + " → " + afterFrom);
            fromState.setStyle("-fx-text-fill: #475569; -fx-font-size: 10px; -fx-font-family: 'Consolas';");
            Label toState = new Label("目标: " + expectTo + " → " + afterTo);
            toState.setStyle("-fx-text-fill: #475569; -fx-font-size: 10px; -fx-font-family: 'Consolas';");
            posBox.getChildren().addAll(fromState, toState);
            card.getChildren().add(posBox);
        }

        // 失败原因（红色高亮）
        if (step.getFailReason() != null && !step.getFailReason().isEmpty()) {
            Label failLabel = new Label("✕ 失败原因: " + step.getFailReason());
            failLabel.setStyle("-fx-text-fill: #f87171; -fx-font-size: 11px; "
                    + "-fx-background-color: #450a0a; -fx-padding: 4 8; "
                    + "-fx-background-radius: 4;");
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

    /** 构建 JSON 折叠区域（默认展开，使用 UiKit 格式化） */
    private VBox buildJsonSection(TaskStep step) {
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

    /** 弹出步骤详情窗口（保留，供后续按需调用） */
    private void showStepDetail(TaskStep step, String stepText) {
        Stage detailStage = new Stage();
        detailStage.initModality(Modality.NONE);
        detailStage.setTitle("步骤详情 - " + step.getStepId());

        VBox root = new VBox(8);
        root.setPadding(new Insets(12));
        root.setStyle("-fx-background-color: #0f172a;");

        // 标题
        Label title = new Label("步骤 #" + step.getStepNo() + "  " + stepText);
        title.setStyle("-fx-text-fill: #f1f5f9; -fx-font-size: 13px; -fx-font-weight: bold;");

        // 基本信息
        String basicInfo = String.format(
                "【基本信息】\n" +
                "  Step ID        : %s\n" +
                "  任务单号        : %s\n" +
                "  步骤序号        : %d\n" +
                "  步骤类型        : %s\n" +
                "  状态            : %s\n",
                step.getStepId(), step.getTaskNo(), step.getStepNo(),
                step.getStepType().name(), step.getStatus().getDesc());

        // 仓位信息
        String posInfo = String.format(
                "【仓位信息】\n" +
                "  FROM 位        : %s  (期望: %s  → 完成后: %s)\n" +
                "  TO   位        : %s  (期望: %s  → 完成后: %s)\n",
                step.getFromPosition(), step.getExpectFromState(),
                step.getAfterFromState(),
                step.getToPosition(), step.getExpectToState(),
                step.getAfterToState());

        // AGV / RCS 信息
        String agvStatusDesc = UiKit.agvStatusText(step.getAgvStatus());
        String assignedAgv = step.getAssignedAgvId() != null ? step.getAssignedAgvId() : "(未指派)";
        String palletInfo = (step.getPalletCode() != null && !step.getPalletCode().isEmpty())
                ? "  托盘码          : " + step.getPalletCode() + "\n"
                : "";
        String rcsInfo = String.format(
                "【RCS / AGV 信息】\n" +
                "  指派 AGV        : %s\n" +
                "  AGV 指令 ID    : %s\n" +
                "  AGV 状态       : %s\n" +
                "%s" +
                "  失败原因        : %s\n",
                assignedAgv,
                step.getAgvCommandId() != null ? step.getAgvCommandId() : "(未下发)",
                agvStatusDesc,
                palletInfo,
                step.getFailReason() != null ? step.getFailReason() : "(无)");

        String headerText = basicInfo + "\n" + posInfo + "\n" + rcsInfo;

        TextArea headerArea = new TextArea(headerText);
        headerArea.setEditable(false);
        headerArea.setStyle("-fx-control-inner-background: #1e293b; -fx-text-fill: #cbd5e1; " +
                "-fx-font-size: 11px; -fx-font-family: 'monospace';");
        headerArea.setPrefRowCount(14);
        headerArea.setPrefWidth(580);

        // 请求参数
        Label reqLabel = new Label("请求参数 (requestData):");
        reqLabel.setStyle("-fx-text-fill: #fbbf24; -fx-font-size: 11px; -fx-font-weight: bold;");
        TextArea reqArea = buildJsonArea(step.getRequestData());
        reqArea.setPrefRowCount(6);

        // 返回参数
        Label respLabel = new Label("返回参数 (responseData):");
        respLabel.setStyle("-fx-text-fill: #4ade80; -fx-font-size: 11px; -fx-font-weight: bold;");
        TextArea respArea = buildJsonArea(step.getResponseData());
        respArea.setPrefRowCount(6);

        // 关闭按钮
        Button closeBtn = new Button("关闭");
        closeBtn.setFocusTraversable(false);
        closeBtn.setStyle("-fx-background-color: #334155; -fx-text-fill: #e2e8f0; " +
                "-fx-font-size: 11px; -fx-padding: 4 16; -fx-background-radius: 4; -fx-cursor: hand;");
        closeBtn.setOnAction(e -> detailStage.close());
        HBox btnBox = new HBox(closeBtn);
        btnBox.setAlignment(Pos.CENTER_RIGHT);

        root.getChildren().addAll(title, headerArea, reqLabel, reqArea, respLabel, respArea, btnBox);

        Scene scene = new Scene(root, 620, 550);
        scene.getStylesheets().add(getClass().getResource("style.css").toExternalForm());
        detailStage.setScene(scene);
        detailStage.setResizable(true);
        detailStage.show();
    }

    /** 格式化 JSON 文本区域 */
    private TextArea buildJsonArea(String json) {
        TextArea area = new TextArea();
        area.setEditable(false);
        area.setWrapText(false);
        if (json == null || json.isEmpty()) {
            area.setText("(空)");
            area.setStyle("-fx-control-inner-background: #1e293b; -fx-text-fill: #64748b; " +
                    "-fx-font-size: 11px; -fx-font-family: 'monospace';");
        } else {
            area.setText(UiKit.formatJson(json));
            area.setStyle("-fx-control-inner-background: #1e293b; -fx-text-fill: #a5f3fc; " +
                    "-fx-font-size: 11px; -fx-font-family: 'monospace';");
        }
        return area;
    }



    // ==================== 点击复制 ====================

    private void installCopyOnClick(Label label, String text) {
        label.setOnMouseClicked(e -> copyAndFlash(label, text));
    }

    private void copyAndFlash(Label label, String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
        // 短暂闪烁反馈
        label.setStyle(label.getStyle() + "-fx-text-fill: #34d399;");
        PauseTransition pt = new PauseTransition(Duration.millis(300));
        pt.setOnFinished(ev -> label.setStyle(label.getStyle().replace("-fx-text-fill: #34d399;", "")));
        pt.play();
    }

    // ==================== 任务取消 ====================

    /**
     * 取消任务（从 GUI 手动触发）
     * 规则：步骤1已取货且已有步骤下发 → 拒绝取消
     */
    private void cancelTask(String taskNo) {
        TaskPlan plan = taskPlanStore.getPlan(taskNo);
        if (plan == null) {
            showAlert("任务不存在: " + taskNo, Alert.AlertType.WARNING);
            return;
        }

        // 前置校验：步骤1已取货且已有步骤下发 → 拒绝
        String cancelRejectReason = wmsTaskService.getCancelRejectReason(plan);
        if (cancelRejectReason != null) {
            showAlert("不允许取消: " + cancelRejectReason, Alert.AlertType.WARNING);
            return;
        }

        // 确认对话框
        boolean ok = DialogUtil.confirmDanger(
                scrollPane.getScene().getWindow(),
                "确认取消",
                "确定要取消任务 " + taskNo + " 吗？\n"
                + "任务类型: " + plan.getTaskType()
                + "  |  当前进度: " + plan.getCurrentStepIndex() + "/" + plan.getTotalSteps());
        if (!ok) {
            return;
        }

        // 1. 取消 RCS 执行中步骤
        String rcsResult = stepExecutor.cancelExecutingStep(taskNo);
        System.out.println("[GUI-取消] RCS取消结果: " + rcsResult);

        if ("rejected".equals(rcsResult)) {
            showAlert("RCS拒绝取消任务: " + taskNo, Alert.AlertType.ERROR);
            return;
        }

        // 2. 移除 AGV 队列中待执行步骤
        int removedSteps = agvTaskQueue.removeByTaskNo(taskNo);
        System.out.println("[GUI-取消] 从AGV队列移除 " + removedSteps + " 个待执行步骤");

        // 3. 回滚已锁定仓位
        int rolledBack = positionService.rollbackPositionsByTaskNo(taskNo);
        System.out.println("[GUI-取消] 回滚 " + rolledBack + " 个已锁定仓位");

        // 4. 标记任务为已取消
        taskPlanStore.cancelPlan(taskNo);

        System.out.println("[GUI-取消] 任务已取消: " + taskNo);
        showAlert("任务已取消: " + taskNo
                + "\nRCS取消: " + rcsResult
                + " | 清理步骤: " + removedSteps
                + " | 回滚仓位: " + rolledBack, Alert.AlertType.INFORMATION);
    }

    /** 从步骤状态推导任务整体状态文本 */
    private String getPlanStatusText(TaskPlan plan) {
        boolean allDone = plan.getAllSteps().stream().allMatch(s -> s.getStatus() == StepStatus.DONE);
        boolean hasFailed = plan.getAllSteps().stream().anyMatch(s -> s.getStatus() == StepStatus.FAILED);
        boolean hasCancelled = plan.getAllSteps().stream().anyMatch(s -> s.getStatus() == StepStatus.CANCELLED);
        boolean isRunning = plan.getAllSteps().stream().anyMatch(s -> s.getStatus() == StepStatus.EXECUTING);
        if (hasCancelled) return "已取消";
        if (allDone) return "已完成";
        if (hasFailed) return "执行失败";
        if (isRunning) return "执行中";
        return "待执行";
    }

    private void showAlert(String message, Alert.AlertType type) {
        Window owner = scrollPane.getScene().getWindow();
        String title = type == Alert.AlertType.ERROR ? "错误" : "提示";
        if (type == Alert.AlertType.ERROR) {
            DialogUtil.error(owner, title, message);
        } else if (type == Alert.AlertType.WARNING) {
            DialogUtil.warn(owner, title, message);
        } else {
            DialogUtil.info(owner, title, message);
        }
    }

    private static String toHex(Color color) {
        return UiKit.toHex(color);
    }
}
