package com.warehouse.simulator.ui;

import com.warehouse.simulator.config.AgvFleetConfig;
import com.warehouse.simulator.config.AgvFleetConfig.AgvInfo;
import com.warehouse.simulator.model.StepType;
import com.warehouse.simulator.queue.AgvTaskQueue;
import com.warehouse.simulator.service.replenish.AutoReplenishScheduler;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 控制面板（美化版）—— 多 AGV 支持
 *
 * 系统启停控制 + AGV 状态 + 状态灯 + 自动补空架开关。
 * AGV 状态行根据 AgvFleetConfig 动态生成，单台/多台均可。
 */
public class ControlPanel {

    private final Pane pane;

    // ── AGV 状态（动态生成） ──
    private final VBox agvBox;
    /** key=agvId, value={dot, label} */
    private final Map<String, AgvRow> agvRows = new HashMap<>();
    /** 繁忙脉冲动画 */
    private final Map<String, Timeline> agvPulses = new HashMap<>();

    // ── 系统状态 ──
    private Label statusLabel;
    private Circle statusBreathDot;
    private Timeline breathTimeline;

    private Button shutdownBtn;
    private Button replenishToggleBtn;
    private Label replenishStatusLabel;

    private final AutoReplenishScheduler replenishScheduler;

    public ControlPanel(Runnable onShutdown, AutoReplenishScheduler replenishScheduler,
                        AgvFleetConfig fleetConfig) {
        this.replenishScheduler = replenishScheduler;
        this.agvBox = new VBox(5);
        this.agvBox.setPadding(new Insets(10, 8, 2, 2));
        this.pane = buildUI(onShutdown, fleetConfig);
        // 初始化时立即刷新补空架开关状态（场景配置可能在 Spring 启动时已同步）
        updateReplenishToggle();
    }

    public Pane getPane() {
        return pane;
    }

    /** 单台 AGV 状态行 */
    private static class AgvRow {
        final Circle dot;
        final Label label;
        final StackPane dotWrap;
        AgvRow(Circle dot, Label label, StackPane dotWrap) {
            this.dot = dot; this.label = label; this.dotWrap = dotWrap;
        }
    }

    private Pane buildUI(Runnable onShutdown, AgvFleetConfig fleetConfig) {
        HBox box = new HBox(12);
        box.setPadding(new Insets(8, 10, 8, 10));
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("panel-card");

        // ── AGV 状态区（动态生成） ──
        buildAgvRows(fleetConfig);

        // ── 分隔线 ──
        Region sep1 = new Region();
        sep1.setPrefWidth(1);
        sep1.setMinWidth(1);
        sep1.setStyle("-fx-background-color: #1e2d45;");

        // ── 系统状态灯（含呼吸动画圆点）──
        VBox statusBox = new VBox(4);
        statusBox.setAlignment(Pos.CENTER);
        statusBox.setPadding(new Insets(2, 6, 2, 6));

        Label statusHint = new Label("系统");
        statusHint.setStyle("-fx-text-fill: #64748b; -fx-font-size: 9px;");

        HBox statusRow = new HBox(5);
        statusRow.setAlignment(Pos.CENTER);
        statusBreathDot = new Circle(5);
        statusBreathDot.setFill(Color.web("#4ade80"));
        statusLabel = new Label("运行中");
        statusLabel.setStyle("-fx-text-fill: #4ade80; -fx-font-weight: bold; -fx-font-size: 13px;");
        statusRow.getChildren().addAll(statusBreathDot, statusLabel);

        breathTimeline = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(statusBreathDot.opacityProperty(), 0.35)),
                new KeyFrame(Duration.millis(800),
                        new KeyValue(statusBreathDot.opacityProperty(), 1.0)),
                new KeyFrame(Duration.millis(1600),
                        new KeyValue(statusBreathDot.opacityProperty(), 0.35))
        );
        breathTimeline.setCycleCount(Timeline.INDEFINITE);
        breathTimeline.play();

        statusBox.getChildren().addAll(statusHint, statusRow);

        // ── 弹簧 ──
        Region spacer1 = new Region();
        HBox.setHgrow(spacer1, Priority.ALWAYS);

        // ── 自动补空架开关区 ──
        VBox replenishBox = new VBox(3);
        replenishBox.setAlignment(Pos.CENTER);
        replenishBox.setPadding(new Insets(3, 6, 2, 6));

        Label replenishHint = new Label("自动补空架");
        replenishHint.setStyle("-fx-text-fill: #64748b; -fx-font-size: 9px;");

        replenishToggleBtn = new Button("关闭");
        replenishToggleBtn.setStyle(
                "-fx-background-color: #334155; -fx-text-fill: #94a3b8; " +
                "-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 3 10; " +
                "-fx-background-radius: 3; -fx-cursor: hand;");
        replenishToggleBtn.setOnAction(e -> {
            boolean nowOn = !replenishScheduler.isEnabled();
            replenishScheduler.setEnabled(nowOn);
            updateReplenishToggle();
        });

        replenishStatusLabel = new Label("");
        replenishStatusLabel.setStyle("-fx-text-fill: #64748b; -fx-font-size: 9px;");

        replenishBox.getChildren().addAll(replenishHint, replenishToggleBtn, replenishStatusLabel);

        // ── 按钮区 ──
        shutdownBtn = new Button("■ 退出");
        shutdownBtn.getStyleClass().add("btn-danger");
        shutdownBtn.setStyle(shutdownBtn.getStyle() + "-fx-font-size: 11px; -fx-translate-y: 17px;");
        shutdownBtn.setOnAction(e -> onShutdown.run());

        HBox btnBox = new HBox(6);
        btnBox.getChildren().addAll(shutdownBtn);

        box.getChildren().addAll(agvBox, sep1, statusBox, spacer1, replenishBox, btnBox);
        return box;
    }

    /** 根据车队配置动态生成 AGV 状态行 */
    private void buildAgvRows(AgvFleetConfig fleetConfig) {
        agvBox.getChildren().clear();
        agvRows.clear();
        agvPulses.clear();

        List<AgvInfo> allAgvs = fleetConfig.getAll();
        if (allAgvs.isEmpty()) return;

        // 按类型分组显示：潜伏在上，搬运在下
        for (StepType type : StepType.values()) {
            List<AgvInfo> agvs = fleetConfig.getByType(type);
            // 单台时不显示 ID，多台时显示缩略 ID
            boolean showId = agvs.size() > 1;
            String prefix = type.getDesc();

            for (AgvInfo info : agvs) {
                HBox row = new HBox(7);
                row.setAlignment(Pos.CENTER_LEFT);

                Circle dot = new Circle(5);
                dot.setFill(Color.web("#64748b"));
                StackPane dotWrap = new StackPane(dot);
                dotWrap.setPrefSize(18, 18);
                dotWrap.setMinSize(18, 18);
                dotWrap.setMaxSize(18, 18);

                String labelText = showId
                        ? prefix + " " + shortId(info.getId()) + ": 空闲"
                        : prefix + ": 空闲";
                Label label = new Label(labelText);
                label.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 11px;");

                row.getChildren().addAll(dotWrap, label);
                agvBox.getChildren().add(row);

                agvRows.put(info.getId(), new AgvRow(dot, label, dotWrap));
            }
        }
    }

    /** 提取 ID 短标识，如 LATENT-01 → L01 */
    private static String shortId(String id) {
        if (id == null) return "?";
        // 尝试匹配 LATENT-01 / CARRY-02 格式
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(".*?(\\d+)$").matcher(id);
        if (m.find()) {
            String prefix = id.startsWith("LATENT") ? "L" : id.startsWith("CARRY") ? "C" : "";
            return prefix + m.group(1);
        }
        return id.length() > 6 ? id.substring(0, 6) : id;
    }

    /**
     * 刷新控制面板状态（多 AGV）。
     */
    public void refresh(AgvTaskQueue agvTaskQueue, boolean running) {
        if (agvTaskQueue != null) {
            List<AgvTaskQueue.AgvStatus> fleetStatus = agvTaskQueue.getFleetStatus();
            for (AgvTaskQueue.AgvStatus s : fleetStatus) {
                AgvRow row = agvRows.get(s.agvId);
                if (row == null) continue;

                boolean busy = s.busy;
                row.dot.setFill(busy ? Color.web("#f59e0b") : Color.web("#22c55e"));

                // 构建标签文本
                String typeLabel = s.getTypeLabel();
                String idPart = agvRows.size() > 2 ? " " + shortId(s.agvId) : "";
                row.label.setText(typeLabel + idPart + ": " + (busy ? "执行中" : "空闲"));

                // 繁忙脉冲动画
                ensureAgvPulse(s.agvId, busy, row.dot);
            }
        }

        updateReplenishToggle();
    }

    /** AGV 繁忙时圆点呼吸脉冲 */
    private void ensureAgvPulse(String agvId, boolean busy, Circle dot) {
        Timeline pulse = agvPulses.get(agvId);
        if (busy) {
            if (pulse == null || pulse.getStatus() != Timeline.Status.RUNNING) {
                pulse = new Timeline(
                        new KeyFrame(Duration.ZERO,
                                new KeyValue(dot.opacityProperty(), 0.35)),
                        new KeyFrame(Duration.millis(800),
                                new KeyValue(dot.opacityProperty(), 1.0)),
                        new KeyFrame(Duration.millis(1600),
                                new KeyValue(dot.opacityProperty(), 0.35))
                );
                pulse.setCycleCount(Timeline.INDEFINITE);
                pulse.play();
                agvPulses.put(agvId, pulse);
            }
        } else {
            if (pulse != null) {
                pulse.stop();
                agvPulses.remove(agvId);
            }
            dot.setOpacity(1.0);
        }
    }

    /**
     * 刷新自动补空架开关按钮的显示状态（供外部调用，如场景切换后）
     */
    public void refreshReplenishToggle() {
        updateReplenishToggle();
    }

    /**
     * 更新自动补空架开关按钮的显示状态
     */
    private void updateReplenishToggle() {
        if (replenishScheduler == null) return;
        boolean on = replenishScheduler.isEnabled();
        if (on) {
            replenishToggleBtn.setText("已开启");
            replenishToggleBtn.setStyle(
                    "-fx-background-color: #14532d; -fx-text-fill: #4ade80; " +
                    "-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 3 10; " +
                    "-fx-background-radius: 3; -fx-cursor: hand;");
            replenishStatusLabel.setText("阈值: " + replenishScheduler.getThreshold()
                    + " | " + replenishScheduler.getIntervalSec() + "s");
        } else {
            replenishToggleBtn.setText("关闭");
            replenishToggleBtn.setStyle(
                    "-fx-background-color: #334155; -fx-text-fill: #94a3b8; " +
                    "-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 3 10; " +
                    "-fx-background-radius: 3; -fx-cursor: hand;");
            replenishStatusLabel.setText("阈值: " + replenishScheduler.getThreshold());
        }
    }
}
