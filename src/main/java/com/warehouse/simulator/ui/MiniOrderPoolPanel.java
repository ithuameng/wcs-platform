package com.warehouse.simulator.ui;

import com.warehouse.simulator.model.PooledOrder;
import com.warehouse.simulator.service.pool.AccumulationTimer;
import com.warehouse.simulator.service.pool.OrderPoolService;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 蓄单池 Mini 仪表盘 — 嵌入 WMS 任务下发面板下方，只读展示。
 *
 * 新布局（现代 dashboard card 风格）：
 *   ┌──────────────────────────────────────┐
 *   │  蓄单池                    蓄单中 242s │
 *   ├──────────────────────────────────────┤
 *   │  ┌────┐  ┌────┐  ┌────┐             │
 *   │  │ 4  │  │ 4  │  │58s │   池内/巷道/最久│
 *   │  └────┘  └────┘  └────┘             │
 *   ├──────────────────────────────────────┤
 *   │  巷道分布                             │
 *   │  ● A01  ████████████████        1    │
 *   │  ● A02  ██████████              1    │
 *   │  ● A03  ██████                  1    │
 *   │  ● A06  ██████                  1    │
 *   └──────────────────────────────────────┘
 */
public class MiniOrderPoolPanel {

    private final Pane pane;
    private final OrderPoolService orderPoolService;
    private final AccumulationTimer accumulationTimer;

    // 标题区
    private HBox statusPill;
    private HBox countdownPill;
    private Circle statusDot;
    private Label statusTextLabel;
    private Label countdownLabel;

    // 指标卡
    private Label poolCountValue;
    private Label poolCountUnit;
    private Label aisleCountValue;
    private Label aisleCountUnit;
    private Label oldestWaitValue;
    private Label oldestWaitUnit;

    // 巷道列表
    private VBox contentBox;
    private VBox aisleListBox;
    private VBox emptyStateBox;
    private Label listHeader;

    // 动画
    private Timeline pulseTimeline;

    // 配色
    private static final Color BG_CARD       = Color.web("#0f172a");
    private static final Color BG_CARD_INNER = Color.web("#1e293b");
    private static final Color BG_BAR        = Color.web("#334155");
    private static final Color BORDER_DIM    = Color.web("#1e293b");
    private static final Color TEXT_PRIMARY  = Color.web("#f1f5f9");
    private static final Color TEXT_SECONDARY= Color.web("#94a3b8");
    private static final Color TEXT_MUTED    = Color.web("#64748b");
    private static final Color ACCENT_BLUE   = Color.web("#38bdf8");
    private static final Color ACCENT_GREEN  = Color.web("#22c55e");
    private static final Color ACCENT_AMBER  = Color.web("#f59e0b");
    private static final Color ACCENT_RED    = Color.web("#ef4444");

    /** 巷道颜色：柔和、低饱和冷色调为主 */
    private static final String[] AISLE_COLORS = {
            "#60a5fa", "#2dd4bf", "#818cf8", "#fbbf24",
            "#f472b6", "#38bdf8", "#a78bfa", "#94a3b8"
    };

    public MiniOrderPoolPanel(OrderPoolService orderPoolService, AccumulationTimer accumulationTimer) {
        this.orderPoolService = orderPoolService;
        this.accumulationTimer = accumulationTimer;
        this.pane = buildUI();
        setupPulseAnimation();
    }

    public Pane getPane() {
        return pane;
    }

    // ==================== UI 构建 ====================

    private Pane buildUI() {
        VBox root = new VBox(10);
        root.setPadding(new Insets(12));
        root.setStyle(
                "-fx-background-color: " + toHex(BG_CARD) + ";" +
                "-fx-background-radius: 8;" +
                "-fx-border-color: " + toHex(BORDER_DIM) + ";" +
                "-fx-border-radius: 8;" +
                "-fx-border-width: 1;" +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 10, 0, 0, 3);"
        );

        // ── 标题行 ──
        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Label title = new Label("蓄单池");
        title.setStyle("-fx-text-fill: " + toHex(TEXT_PRIMARY) + "; -fx-font-size: 14px; -fx-font-weight: bold;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        statusPill = buildStatusPill("空闲");
        countdownLabel = new Label("--");
        countdownLabel.setStyle(
                "-fx-text-fill: " + toHex(ACCENT_AMBER) + ";" +
                "-fx-font-size: 10px;" +
                "-fx-font-weight: bold;" +
                "-fx-font-family: 'Consolas';"
        );
        countdownPill = buildCountdownPill(countdownLabel);

        titleRow.getChildren().addAll(title, spacer, statusPill, countdownPill);

        // ── 指标卡 ──
        HBox metricsRow = new HBox(8);
        metricsRow.setAlignment(Pos.CENTER);

        VBox poolCard = buildMetricCard("池内", poolCountValue = new Label("--"), poolCountUnit = new Label("单"));
        VBox aisleCard = buildMetricCard("巷道", aisleCountValue = new Label("--"), aisleCountUnit = new Label("个"));
        VBox oldestCard = buildMetricCard("最久等待", oldestWaitValue = new Label("--"), oldestWaitUnit = new Label(""));

        for (VBox card : new VBox[]{poolCard, aisleCard, oldestCard}) {
            HBox.setHgrow(card, Priority.ALWAYS);
        }
        metricsRow.getChildren().addAll(poolCard, aisleCard, oldestCard);

        // ── 分隔线 ──
        Region separator = new Region();
        separator.setPrefHeight(1);
        separator.setStyle("-fx-background-color: " + toHex(BORDER_DIM) + ";");

        // ── 巷道列表区 ──
        contentBox = new VBox(6);
        VBox.setVgrow(contentBox, Priority.ALWAYS);

        listHeader = new Label("巷道分布");
        listHeader.setStyle("-fx-text-fill: " + toHex(TEXT_MUTED) + "; -fx-font-size: 11px; -fx-font-weight: bold;");

        aisleListBox = new VBox(2);
        aisleListBox.setFillWidth(true);
        VBox.setVgrow(aisleListBox, Priority.ALWAYS);

        emptyStateBox = buildEmptyState();

        contentBox.getChildren().addAll(listHeader, emptyStateBox);

        root.getChildren().addAll(titleRow, metricsRow, separator, contentBox);
        return root;
    }

    private HBox buildStatusPill(String text) {
        HBox pill = new HBox(5);
        pill.setAlignment(Pos.CENTER);
        pill.setPadding(new Insets(3, 8, 3, 6));
        pill.setStyle("-fx-background-color: " + toHex(BG_CARD_INNER) + "; -fx-background-radius: 12;");

        statusDot = new Circle(4);
        statusDot.setFill(TEXT_MUTED);

        statusTextLabel = new Label(text);
        statusTextLabel.setStyle("-fx-text-fill: " + toHex(TEXT_SECONDARY) + "; -fx-font-size: 10px;");

        pill.getChildren().addAll(statusDot, statusTextLabel);
        return pill;
    }

    private HBox buildCountdownPill(Label textLabel) {
        HBox pill = new HBox(4);
        pill.setAlignment(Pos.CENTER);
        pill.setPadding(new Insets(3, 8, 3, 8));
        pill.setStyle("-fx-background-color: " + toHex(Color.web("#451a03")) + "; -fx-background-radius: 12;");

        pill.getChildren().add(textLabel);
        return pill;
    }

    private VBox buildMetricCard(String label, Label valueLabel, Label unitLabel) {
        VBox card = new VBox(2);
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(10, 0, 10, 0));
        card.setStyle(
                "-fx-background-color: " + toHex(BG_CARD_INNER) + ";" +
                "-fx-background-radius: 6;" +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.22), 4, 0, 0, 1);"
        );

        HBox valueRow = new HBox(3);
        valueRow.setAlignment(Pos.CENTER);
        valueLabel.setStyle(
                "-fx-text-fill: " + toHex(ACCENT_BLUE) + ";" +
                "-fx-font-size: 20px;" +
                "-fx-font-weight: bold;" +
                "-fx-font-family: 'Consolas';"
        );
        unitLabel.setStyle(
                "-fx-text-fill: " + toHex(TEXT_MUTED) + ";" +
                "-fx-font-size: 10px;" +
                "-fx-padding: 4 0 0 0;"
        );
        valueRow.getChildren().addAll(valueLabel, unitLabel);

        Label titleLabel = new Label(label);
        titleLabel.setStyle("-fx-text-fill: " + toHex(TEXT_SECONDARY) + "; -fx-font-size: 10px;");

        card.getChildren().addAll(valueRow, titleLabel);
        return card;
    }

    private VBox buildEmptyState() {
        VBox box = new VBox(6);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(24, 0, 24, 0));

        Label icon = new Label("○");
        icon.setStyle("-fx-text-fill: " + toHex(BG_BAR) + "; -fx-font-size: 28px;");

        Label line1 = new Label("暂无蓄单");
        line1.setStyle("-fx-text-fill: " + toHex(TEXT_MUTED) + "; -fx-font-size: 12px; -fx-font-weight: bold;");

        Label line2 = new Label("任务入池后将在此展示");
        line2.setStyle("-fx-text-fill: " + toHex(Color.web("#475569")) + "; -fx-font-size: 10px;");

        box.getChildren().addAll(icon, line1, line2);
        return box;
    }

    private void setupPulseAnimation() {
        pulseTimeline = new Timeline(
                new KeyFrame(javafx.util.Duration.ZERO,
                        new KeyValue(statusDot.opacityProperty(), 0.35)),
                new KeyFrame(javafx.util.Duration.millis(800),
                        new KeyValue(statusDot.opacityProperty(), 1.0)),
                new KeyFrame(javafx.util.Duration.millis(1600),
                        new KeyValue(statusDot.opacityProperty(), 0.35))
        );
        pulseTimeline.setCycleCount(Timeline.INDEFINITE);
    }

    // ==================== 刷新 ====================

    public void refresh() {
        if (orderPoolService == null) {
            setIdleState();
            return;
        }

        try {
            int poolSize = orderPoolService.getCurrentSize();
            int aisleCount = orderPoolService.getAisleCount();
            List<PooledOrder> allOrders = orderPoolService.getAllOrders();

            // 状态 pill
            boolean active = poolSize > 0;
            updateStatusPill(active);
            if (active) {
                if (pulseTimeline.getStatus() != Timeline.Status.RUNNING) {
                    pulseTimeline.play();
                }
            } else {
                pulseTimeline.stop();
                statusDot.setOpacity(1.0);
            }

            // 指标卡
            updateMetricValue(poolCountValue, poolCountUnit, String.valueOf(poolSize),
                    poolSize > 0 ? ACCENT_GREEN : TEXT_MUTED, "单");
            updateMetricValue(aisleCountValue, aisleCountUnit, String.valueOf(aisleCount),
                    aisleCount > 0 ? ACCENT_BLUE : TEXT_MUTED, "个");

            // 最久等待
            String oldestStr = "--";
            Color oldestColor = TEXT_MUTED;
            String oldestUnit = "";
            if (!allOrders.isEmpty()) {
                PooledOrder oldest = allOrders.stream()
                        .min(Comparator.comparing(PooledOrder::getCreateTime))
                        .orElse(null);
                if (oldest != null) {
                    long waitSec = Duration.between(oldest.getCreateTime(), LocalDateTime.now()).getSeconds();
                    oldestStr = String.valueOf(waitSec);
                    oldestUnit = "s";
                    oldestColor = waitSec > 60 ? ACCENT_AMBER : ACCENT_BLUE;
                }
            }
            updateMetricValue(oldestWaitValue, oldestWaitUnit, oldestStr, oldestColor, oldestUnit);

            // 倒计时
            updateCountdown();

            // 巷道列表 - 始终显示全部巷道
            aisleListBox.setVisible(true);
            aisleListBox.setManaged(true);
            emptyStateBox.setVisible(false);
            emptyStateBox.setManaged(false);
            if (!contentBox.getChildren().contains(aisleListBox)) {
                contentBox.getChildren().setAll(listHeader, aisleListBox);
            }
            buildAisleList(allOrders);

        } catch (Exception e) {
            // 静默处理，避免刷新异常影响主界面
        }
    }

    private void setIdleState() {
        updateStatusPill(false);
        pulseTimeline.stop();
        statusDot.setOpacity(1.0);
        updateMetricValue(poolCountValue, poolCountUnit, "--", TEXT_MUTED, "单");
        updateMetricValue(aisleCountValue, aisleCountUnit, "--", TEXT_MUTED, "个");
        updateMetricValue(oldestWaitValue, oldestWaitUnit, "--", TEXT_MUTED, "");
        countdownLabel.setText("未启用");
        countdownLabel.setStyle("-fx-text-fill: " + toHex(TEXT_MUTED) + "; -fx-font-size: 10px; -fx-font-weight: bold; -fx-font-family: 'Consolas';");
        countdownPill.setStyle("-fx-background-color: " + toHex(BG_CARD_INNER) + "; -fx-background-radius: 12;");
        aisleListBox.setVisible(false);
        aisleListBox.setManaged(false);
        emptyStateBox.setVisible(true);
        emptyStateBox.setManaged(true);
        contentBox.getChildren().setAll(listHeader, emptyStateBox);
    }

    private void updateStatusPill(boolean active) {
        if (active) {
            statusTextLabel.setText("蓄单中");
            statusDot.setFill(ACCENT_GREEN);
            statusPill.setStyle("-fx-background-color: #064e3b; -fx-background-radius: 12; -fx-effect: dropshadow(gaussian, rgba(34,197,94,0.30), 6, 0, 0, 0);");
            statusTextLabel.setStyle("-fx-text-fill: " + toHex(ACCENT_GREEN) + "; -fx-font-size: 10px; -fx-font-weight: bold;");
        } else {
            statusTextLabel.setText("空闲");
            statusDot.setFill(TEXT_MUTED);
            statusPill.setStyle("-fx-background-color: " + toHex(BG_CARD_INNER) + "; -fx-background-radius: 12;");
            statusTextLabel.setStyle("-fx-text-fill: " + toHex(TEXT_SECONDARY) + "; -fx-font-size: 10px;");
        }
    }

    private void updateMetricValue(Label valueLabel, Label unitLabel, String value, Color valueColor, String unit) {
        valueLabel.setText(value);
        valueLabel.setStyle(
                "-fx-text-fill: " + toHex(valueColor) + ";" +
                "-fx-font-size: 20px;" +
                "-fx-font-weight: bold;" +
                "-fx-font-family: 'Consolas';"
        );
        unitLabel.setText(unit);
    }

    private void updateCountdown() {
        if (accumulationTimer != null && accumulationTimer.isEnabled()) {
            int remaining = accumulationTimer.getRemainingSeconds();
            if (accumulationTimer.isCounting()) {
                countdownLabel.setText(remaining + "s");
                countdownLabel.setStyle(
                        "-fx-text-fill: " + toHex(ACCENT_AMBER) + ";" +
                        "-fx-font-size: 10px; -fx-font-weight: bold; -fx-font-family: 'Consolas';"
                );
                countdownPill.setStyle("-fx-background-color: " + toHex(Color.web("#451a03")) + "; -fx-background-radius: 12;");
            } else {
                countdownLabel.setText("就绪");
                countdownLabel.setStyle(
                        "-fx-text-fill: " + toHex(ACCENT_GREEN) + ";" +
                        "-fx-font-size: 10px; -fx-font-weight: bold; -fx-font-family: 'Consolas';"
                );
                countdownPill.setStyle("-fx-background-color: " + toHex(Color.web("#064e3b")) + "; -fx-background-radius: 12;");
            }
        } else {
            countdownLabel.setText("");
            countdownPill.setStyle("-fx-background-color: transparent;");
        }
    }

    private void buildAisleList(List<PooledOrder> allOrders) {
        aisleListBox.getChildren().clear();

        Map<String, Long> countMap = allOrders.stream()
                .collect(Collectors.groupingBy(PooledOrder::getStorageAisleCode, Collectors.counting()));

        // 使用全巷道列表，无单的巷道显示为 0
        List<String> allAisles = orderPoolService.getAllKnownAisleCodes();
        if (allAisles.isEmpty()) return;

        long maxCount = countMap.values().stream().max(Long::compareTo).orElse(0L);

        for (int i = 0; i < allAisles.size(); i++) {
            String aisle = allAisles.get(i);
            long count = countMap.getOrDefault(aisle, 0L);
            aisleListBox.getChildren().add(buildAisleRow(aisle, count, maxCount, i));
        }
    }

    private HBox buildAisleRow(String name, long count, long maxCount, int colorIndex) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(4, 2, 4, 2));

        boolean empty = count == 0;
        String color = empty ? "#475569" : AISLE_COLORS[colorIndex % AISLE_COLORS.length];

        // 左侧小色点
        Circle dot = new Circle(3);
        dot.setFill(Color.web(color));
        dot.setOpacity(empty ? 0.4 : 1.0);

        // 巷道名
        Label nameLabel = new Label(name);
        nameLabel.setPrefWidth(42);
        nameLabel.setStyle("-fx-text-fill: " + (empty ? toHex(TEXT_MUTED) : toHex(TEXT_PRIMARY))
                + "; -fx-font-size: 11px; -fx-font-family: 'Consolas';");

        // 进度条背景
        StackPane barStack = new StackPane();
        barStack.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(barStack, Priority.ALWAYS);

        Region barBg = new Region();
        barBg.setPrefHeight(8);
        barBg.setMaxHeight(8);
        barBg.setStyle("-fx-background-color: " + toHex(BG_BAR) + "; -fx-background-radius: 4;");
        barBg.prefWidthProperty().bind(barStack.widthProperty());

        // 进度条前景
        Region bar = new Region();
        bar.setPrefHeight(8);
        bar.setMaxHeight(8);
        double ratio = maxCount > 0 ? (double) count / maxCount : 0;
        bar.setPrefWidth(Math.max(empty ? 0 : 4, ratio * 120));
        String barStyle = empty ?
                "-fx-background-color: " + color + "; -fx-background-radius: 4; -fx-opacity: 0.0;" :
                "-fx-background-color: linear-gradient(to right, " + color + ", " + color + "d9); -fx-background-radius: 4;" +
                        "-fx-effect: dropshadow(gaussian, " + color + "66, 6, 0, 0, 0);";
        bar.setStyle(barStyle);

        barStack.getChildren().addAll(barBg, bar);

        // 数量
        Label countLabel = new Label(empty ? "0" : String.valueOf(count));
        countLabel.setPrefWidth(28);
        countLabel.setAlignment(Pos.CENTER_RIGHT);
        countLabel.setStyle("-fx-text-fill: " + (empty ? toHex(TEXT_MUTED) : toHex(TEXT_SECONDARY))
                + "; -fx-font-size: 11px; -fx-font-family: 'Consolas';");

        row.getChildren().addAll(dot, nameLabel, barStack, countLabel);

        // 悬停时给整行一个柔和背景
        row.setOnMouseEntered(e -> {
            if (!empty) {
                row.setStyle("-fx-background-color: " + toHex(Color.web("#1e293b")) + "; -fx-background-radius: 4;");
            }
        });
        row.setOnMouseExited(e -> row.setStyle("-fx-background-color: transparent;"));

        return row;
    }

    // ==================== 工具 ====================

    private static String toHex(Color c) {
        return String.format("#%02X%02X%02X",
                (int) (c.getRed() * 255),
                (int) (c.getGreen() * 255),
                (int) (c.getBlue() * 255));
    }
}
