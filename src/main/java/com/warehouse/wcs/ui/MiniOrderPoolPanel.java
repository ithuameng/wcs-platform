package com.warehouse.wcs.ui;

import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.service.pool.ActiveChannelManager;
import com.warehouse.wcs.service.pool.OrderPoolService;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
 *   │     3         5                      │
 *   │    ███       ███                     │
 *   │    ███       ███     ██     █        │
 *   │    ███       ███     ██     █        │
 *   │  ───────────────────────────────    │
 *   │    A01       A02     A03    A06      │
 *   └──────────────────────────────────────┘
 */
public class MiniOrderPoolPanel {

    private final Pane pane;
    private final OrderPoolService orderPoolService;
    private final AccumulationTimer accumulationTimer;
    private final ActiveChannelManager activeChannelManager;

    // 标题区
    private HBox statusPill;
    private HBox countdownPill;
    private Circle statusDot;
    private Label statusTextLabel;
    private Label countdownLabel;

    // 指标卡
    private VBox poolCard;
    private VBox aisleCard;
    private VBox oldestCard;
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
    private HBox currentAisleChart;
    private final List<Region> aisleBars = new ArrayList<>();
    private final List<Long> aisleBarCounts = new ArrayList<>();
    private long lastAisleMaxCount;

    // 动画
    private Timeline pulseTimeline;

    // 柱状图自适应高度常量
    private static final double AISLE_CHART_MIN_H = 80.0;      // chart 最小高度
    private static final double AISLE_NAME_ROW_OVERHEAD = 26.0; // nameRow + baseline + spacing
    private static final double AISLE_LABEL_RESERVE = 18.0;    // 数字标签 + 间距预留
    private static final double AISLE_BAR_MIN = 4.0;           // 无单巷道最小可见高度
    private static final double AISLE_BAR_W = 16.0;            // 柱宽

    // 配色 — 引用统一主题常量（Color 缓存）
    private static final Color BG_PANEL      = ThemeConstants.color(ThemeConstants.BG_PANEL);
    private static final Color BG_CARD       = ThemeConstants.color(ThemeConstants.BG_CARD);
    private static final Color BG_CARD_INNER = ThemeConstants.color(ThemeConstants.BG_CARD_INNER);
    private static final Color BG_BAR        = ThemeConstants.color(ThemeConstants.BG_BAR);
    private static final Color BORDER_DIM    = ThemeConstants.color(ThemeConstants.BORDER_DIM);
    private static final Color TEXT_PRIMARY  = ThemeConstants.color(ThemeConstants.TEXT_PRIMARY);
    private static final Color TEXT_SECONDARY= ThemeConstants.color(ThemeConstants.TEXT_SECONDARY);
    private static final Color TEXT_MUTED    = ThemeConstants.color(ThemeConstants.TEXT_MUTED);
    private static final Color ACCENT_BLUE   = ThemeConstants.color(ThemeConstants.ACCENT_BLUE);
    private static final Color ACCENT_GREEN  = ThemeConstants.color(ThemeConstants.ACCENT_GREEN);
    private static final Color ACCENT_AMBER  = ThemeConstants.color(ThemeConstants.ACCENT_AMBER);
    private static final Color ACCENT_RED    = ThemeConstants.color(ThemeConstants.ACCENT_RED);


    public MiniOrderPoolPanel(OrderPoolService orderPoolService,
                              AccumulationTimer accumulationTimer,
                              ActiveChannelManager activeChannelManager) {
        this.orderPoolService = orderPoolService;
        this.accumulationTimer = accumulationTimer;
        this.activeChannelManager = activeChannelManager;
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
                "-fx-background-color: linear-gradient(to bottom, " + toHex(BG_CARD) + ", " + toHex(BG_PANEL) + ");" +
                "-fx-background-radius: 10;" +
                "-fx-border-color: " + toHex(BORDER_DIM) + ";" +
                "-fx-border-radius: 10;" +
                "-fx-border-width: 0.5;" +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 10, 0, 0, 3);"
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

        VBox poolCard = buildMetricCard("池内", poolCountValue = new Label("--"), poolCountUnit = new Label("单"), ACCENT_GREEN);
        this.poolCard = poolCard;
        VBox aisleCard = buildMetricCard("巷道", aisleCountValue = new Label("--"), aisleCountUnit = new Label("个"), ACCENT_BLUE);
        this.aisleCard = aisleCard;
        VBox oldestCard = buildMetricCard("最久等待", oldestWaitValue = new Label("--"), oldestWaitUnit = new Label(""), ACCENT_AMBER);
        this.oldestCard = oldestCard;

        for (VBox card : new VBox[]{poolCard, aisleCard, oldestCard}) {
            HBox.setHgrow(card, Priority.ALWAYS);
        }
        metricsRow.getChildren().addAll(poolCard, aisleCard, oldestCard);

        // ── 分隔线 ──
        Region separator = new Region();
        separator.setPrefHeight(1);
        separator.setMinHeight(1);
        separator.setMaxHeight(1);
        separator.setStyle("-fx-background-color: " + toHex(BORDER_DIM) + "; -fx-opacity: 0.6;");

        // ── 巷道列表区 ──
        contentBox = new VBox(6);
        VBox.setVgrow(contentBox, Priority.ALWAYS);

        listHeader = new Label("巷道分布");
        listHeader.setStyle("-fx-text-fill: " + toHex(TEXT_MUTED) + "; -fx-font-size: 11px; -fx-font-weight: bold;");

        aisleListBox = new VBox(2);
        aisleListBox.setFillWidth(true);
        VBox.setVgrow(aisleListBox, Priority.ALWAYS);

        emptyStateBox = buildEmptyState();

        // 初始为空状态（不含『巷道分布』标题，由 refresh 在有数据时动态添加）
        contentBox.getChildren().addAll(emptyStateBox);

        // 面板高度变化时自动重算柱高，让柱状图占满可用空间
        aisleListBox.heightProperty().addListener((obs, old, nv) -> updateAisleBarHeights());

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
        pill.setStyle("-fx-background-color: " + ThemeConstants.PILL_COUNTDOWN_BG + "; -fx-background-radius: 12;");

        pill.getChildren().add(textLabel);
        return pill;
    }

    private void updateMetricCardAccent(VBox card, Color accentColor) {
        String accentHex = toHex(accentColor);
        boolean muted = accentColor.equals(TEXT_MUTED);
        card.setStyle(
                "-fx-background-color: " + toHex(BG_CARD_INNER) + ";" +
                "-fx-background-radius: 6;" +
                (muted
                    ? "-fx-border-color: transparent;" +
                      "-fx-border-width: 0;"
                    : "-fx-border-color: transparent transparent transparent " + accentHex + ";" +
                      "-fx-border-width: 0 0 0 2;") +
                "-fx-border-radius: 6;" +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.15), 3, 0, 0, 1);"
        );
        card.setBackground(new Background(new BackgroundFill(
                muted ? Color.web(accentHex + "03") : Color.web(accentHex + "06"),
                new javafx.scene.layout.CornerRadii(6), Insets.EMPTY)));
    }

    private VBox buildMetricCard(String label, Label valueLabel, Label unitLabel, Color accentColor) {
        VBox card = new VBox(4);
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(10, 8, 10, 8));
        updateMetricCardAccent(card, accentColor);

        HBox valueRow = new HBox(3);
        valueRow.setAlignment(Pos.CENTER);
        valueLabel.setStyle(
                "-fx-text-fill: " + toHex(TEXT_PRIMARY) + ";" +
                "-fx-font-size: 18px;" +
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
        titleLabel.setStyle("-fx-text-fill: " + toHex(TEXT_MUTED) + "; -fx-font-size: 9px;");

        card.getChildren().addAll(valueRow, titleLabel);
        return card;
    }

    private VBox buildEmptyState() {
        VBox box = new VBox(8);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(28, 0, 24, 0));

        Label icon = new Label("📭");
        icon.setStyle(
                "-fx-text-fill: " + toHex(TEXT_MUTED) + ";" +
                "-fx-font-size: 34px;"
        );

        Label line1 = new Label("暂无蓄单");
        line1.setStyle("-fx-text-fill: " + toHex(TEXT_SECONDARY) + "; -fx-font-size: 12px; -fx-font-weight: bold;");

        Label line2 = new Label("订单将在此累积，达到阈值后自动下发");
        line2.setStyle("-fx-text-fill: " + toHex(TEXT_MUTED) + "; -fx-font-size: 10px;");

        box.getChildren().addAll(icon, line1, line2);
        return box;
    }

    private void setupPulseAnimation() {
        pulseTimeline = new Timeline(
                new KeyFrame(javafx.util.Duration.ZERO,
                        new KeyValue(statusDot.opacityProperty(), 0.50)),
                new KeyFrame(javafx.util.Duration.millis(1200),
                        new KeyValue(statusDot.opacityProperty(), 0.90)),
                new KeyFrame(javafx.util.Duration.millis(2400),
                        new KeyValue(statusDot.opacityProperty(), 0.50))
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
            Color poolColor = poolSize > 0 ? ACCENT_GREEN : TEXT_MUTED;
            updateMetricCardAccent(poolCard, poolColor);
            updateMetricValue(poolCountValue, poolCountUnit, String.valueOf(poolSize), poolColor, "单");

            Color aisleColor = aisleCount > 0 ? ACCENT_BLUE : TEXT_MUTED;
            updateMetricCardAccent(aisleCard, aisleColor);
            updateMetricValue(aisleCountValue, aisleCountUnit, String.valueOf(aisleCount), aisleColor, "个");

            // 最久等待
            String oldestStr = "0";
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
            updateMetricCardAccent(oldestCard, oldestColor);
            updateMetricValue(oldestWaitValue, oldestWaitUnit, oldestStr, oldestColor, oldestUnit);

            // 倒计时
            updateCountdown();

            // 巷道列表 - 有单时显示分布，零单时显示空状态
            if (poolSize == 0) {
                aisleListBox.setVisible(false);
                aisleListBox.setManaged(false);
                emptyStateBox.setVisible(true);
                emptyStateBox.setManaged(true);
                // 空状态不再显示『巷道分布』标题，整块统一为空提示
                contentBox.getChildren().setAll(emptyStateBox);
                // 空状态倒计时改为中性文案，消除与『空闲』矛盾
                showEmptyCountdown();
            } else {
                aisleListBox.setVisible(true);
                aisleListBox.setManaged(true);
                emptyStateBox.setVisible(false);
                emptyStateBox.setManaged(false);
                if (!contentBox.getChildren().contains(aisleListBox)) {
                    contentBox.getChildren().setAll(listHeader, aisleListBox);
                }
                buildAisleList(allOrders);
            }

        } catch (Exception e) {
            // 静默处理，避免刷新异常影响主界面
        }
    }

    private void setIdleState() {
        updateStatusPill(false);
        pulseTimeline.stop();
        statusDot.setOpacity(1.0);
        updateMetricCardAccent(poolCard, TEXT_MUTED);
        updateMetricValue(poolCountValue, poolCountUnit, "0", TEXT_MUTED, "单");
        updateMetricCardAccent(aisleCard, TEXT_MUTED);
        updateMetricValue(aisleCountValue, aisleCountUnit, "0", TEXT_MUTED, "个");
        updateMetricCardAccent(oldestCard, TEXT_MUTED);
        updateMetricValue(oldestWaitValue, oldestWaitUnit, "0", TEXT_MUTED, "");
        countdownLabel.setText("未启用");
        countdownLabel.setStyle("-fx-text-fill: " + toHex(TEXT_MUTED) + "; -fx-font-size: 10px; -fx-font-weight: bold; -fx-font-family: 'Consolas';");
        countdownPill.setStyle("-fx-background-color: " + toHex(BG_CARD_INNER) + "; -fx-background-radius: 12; -fx-border-color: rgba(100,116,139,0.10); -fx-border-radius: 12; -fx-border-width: 0.5;");
        aisleListBox.setVisible(false);
        aisleListBox.setManaged(false);
        emptyStateBox.setVisible(true);
        emptyStateBox.setManaged(true);
        contentBox.getChildren().setAll(emptyStateBox);
    }

    private void updateStatusPill(boolean active) {
        if (active) {
            statusTextLabel.setText("蓄单中");
            statusDot.setFill(ACCENT_GREEN);
            statusPill.setStyle("-fx-background-color: " + ThemeConstants.PILL_ACTIVE_BG + "; -fx-background-radius: 12; -fx-effect: dropshadow(gaussian, rgba(74,222,128,0.08), 4, 0, 0, 0);");
            statusTextLabel.setStyle("-fx-text-fill: " + toHex(ACCENT_GREEN) + "; -fx-font-size: 10px; -fx-font-weight: bold;");
        } else {
            statusTextLabel.setText("空闲");
            statusDot.setFill(TEXT_MUTED);
            statusPill.setStyle("-fx-background-color: " + toHex(BG_CARD_INNER) + "; -fx-background-radius: 12; -fx-border-color: rgba(100,116,139,0.15); -fx-border-radius: 12; -fx-border-width: 0.5;");
            statusTextLabel.setStyle("-fx-text-fill: " + toHex(TEXT_SECONDARY) + "; -fx-font-size: 10px;");
        }
    }

    private void updateMetricValue(Label valueLabel, Label unitLabel, String value, Color valueColor, String unit) {
        valueLabel.setText(value);
        valueLabel.setStyle(
                "-fx-text-fill: " + toHex(valueColor) + ";" +
                "-fx-font-size: 18px;" +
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
                countdownPill.setPadding(new Insets(3, 8, 3, 8));
                countdownPill.setStyle("-fx-background-color: " + ThemeConstants.PILL_COUNTDOWN_BG + "; -fx-background-radius: 12; -fx-border-color: rgba(245,158,11,0.15); -fx-border-radius: 12; -fx-border-width: 0.5;");
            } else {
                countdownLabel.setText("就绪");
                countdownLabel.setStyle(
                        "-fx-text-fill: " + toHex(ACCENT_GREEN) + ";" +
                        "-fx-font-size: 9px; -fx-font-weight: bold; -fx-font-family: 'Consolas';"
                );
                countdownPill.setPadding(new Insets(1, 6, 1, 6));
                countdownPill.setStyle(
                        "-fx-background-color: " + ThemeConstants.PILL_READY_BG + ";" +
                        "-fx-background-radius: 12;" +
                        "-fx-border-color: rgba(74,222,128,0.12);" +
                        "-fx-border-radius: 12;" +
                        "-fx-border-width: 0.5;"
                );
            }
        } else {
            countdownLabel.setText("");
            countdownPill.setPadding(new Insets(0));
            countdownPill.setStyle("-fx-background-color: transparent;");
        }
    }

    /** 空状态倒计时：显示中性文案，避免与『空闲』状态矛盾 */
    private void showEmptyCountdown() {
        countdownLabel.setText("等待首单");
        countdownLabel.setStyle(
                "-fx-text-fill: " + toHex(TEXT_SECONDARY) + ";" +
                "-fx-font-size: 9px; -fx-font-weight: bold; -fx-font-family: 'Consolas';"
        );
        countdownPill.setPadding(new Insets(3, 8, 3, 8));
        countdownPill.setStyle(
                "-fx-background-color: " + toHex(BG_CARD_INNER) + ";" +
                "-fx-background-radius: 12;" +
                "-fx-border-color: rgba(100,116,139,0.15);" +
                "-fx-border-radius: 12;" +
                "-fx-border-width: 0.5;"
        );
    }

    private void buildAisleList(List<PooledOrder> allOrders) {
        aisleListBox.getChildren().clear();
        aisleBars.clear();
        aisleBarCounts.clear();

        Map<String, Long> countMap = allOrders.stream()
                .collect(Collectors.groupingBy(PooledOrder::getStorageAisleCode, Collectors.counting()));

        // 使用全巷道列表，无单的巷道显示为 0
        List<String> allAisles = orderPoolService.getAllKnownAisleCodes();
        if (allAisles.isEmpty()) return;

        long maxCount = countMap.values().stream().max(Long::compareTo).orElse(0L);
        lastAisleMaxCount = maxCount;

        // ── 迷你柱状图：垂直柱，柱底对齐 x 轴，高度占满 aisleListBox 可用空间 ──
        HBox chart = new HBox(6);
        chart.setAlignment(Pos.BOTTOM_CENTER);
        currentAisleChart = chart;

        // chart 高度绑定到 aisleListBox 的剩余空间（减 nameRow + baseline + spacing）
        DoubleBinding chartHeightBinding = Bindings.createDoubleBinding(
                () -> Math.max(AISLE_CHART_MIN_H, aisleListBox.getHeight() - AISLE_NAME_ROW_OVERHEAD),
                aisleListBox.heightProperty()
        );
        chart.prefHeightProperty().bind(chartHeightBinding);
        chart.minHeightProperty().bind(chartHeightBinding);

        HBox nameRow = new HBox(6);
        nameRow.setAlignment(Pos.CENTER);
        nameRow.setPadding(new Insets(2, 0, 0, 0));

        for (int i = 0; i < allAisles.size(); i++) {
            String aisle = allAisles.get(i);
            long count = countMap.getOrDefault(aisle, 0L);
            boolean empty = count == 0;
            boolean isMax = !empty && maxCount > 0 && count >= maxCount;

            // 颜色：活跃通道橙色高亮 > 数量最多绿色 > 普通蓝色 > 无单灰色
            boolean isActive = activeChannelManager != null && activeChannelManager.isActive(aisle);
            String color;
            if (empty)           color = "#334155";
            else if (isActive)   color = toHex(ACCENT_AMBER);
            else if (isMax)      color = toHex(ACCENT_GREEN);
            else                 color = toHex(ACCENT_BLUE);

            // 外层列：水平均分、底部对齐
            VBox col = new VBox();
            col.setAlignment(Pos.BOTTOM_CENTER);
            col.setMinWidth(24);
            HBox.setHgrow(col, Priority.ALWAYS);

            // 内层柱列：固定柱宽，保证数字标签与柱子绝对居中对齐
            VBox barCol = new VBox(3);
            barCol.setAlignment(Pos.TOP_CENTER);
            barCol.setPrefWidth(AISLE_BAR_W);
            barCol.setMinWidth(AISLE_BAR_W);
            barCol.setMaxWidth(AISLE_BAR_W);

            Label countLabel = new Label(empty ? "" : String.valueOf(count));
            countLabel.setAlignment(Pos.CENTER);
            countLabel.setPrefWidth(AISLE_BAR_W);
            countLabel.setMinWidth(AISLE_BAR_W);
            countLabel.setMaxWidth(AISLE_BAR_W);
            countLabel.setStyle("-fx-text-fill: " + (empty ? toHex(TEXT_MUTED) : toHex(TEXT_PRIMARY))
                    + "; -fx-font-size: 10px; -fx-font-weight: bold; -fx-font-family: 'Consolas';");

            Region bar = new Region();
            bar.setPrefWidth(AISLE_BAR_W);
            bar.setMaxWidth(AISLE_BAR_W);
            bar.setStyle(
                    "-fx-background-color: " + (empty ? color : "linear-gradient(to top, " + color + "aa, " + color + ")") + ";" +
                    "-fx-background-radius: 3 3 0 0;" +
                    (((isActive || isMax) && !empty)
                        ? "-fx-effect: dropshadow(gaussian, " + color + "55, 6, 0, 0, 0);"
                        : (empty ? "-fx-opacity: 0.55;" : ""))
            );

            barCol.getChildren().addAll(countLabel, bar);
            col.getChildren().add(barCol);
            chart.getChildren().add(col);

            aisleBars.add(bar);
            aisleBarCounts.add(count);

            // 巷道名列（与 chart 列同结构同宽，保证严格对齐）
            VBox nameCol = new VBox();
            nameCol.setAlignment(Pos.CENTER);
            nameCol.setMinWidth(24);
            HBox.setHgrow(nameCol, Priority.ALWAYS);

            Label nameLabel = new Label(aisle);
            nameLabel.setAlignment(Pos.CENTER);
            nameLabel.setStyle("-fx-text-fill: " + (empty ? toHex(TEXT_MUTED) : toHex(TEXT_SECONDARY))
                    + "; -fx-font-size: 9px; -fx-font-family: 'Consolas';");
            nameCol.getChildren().add(nameLabel);
            nameRow.getChildren().add(nameCol);
        }

        // x 轴基线
        Region baseline = new Region();
        baseline.setPrefHeight(1);
        baseline.setMinHeight(1);
        baseline.setMaxHeight(1);
        baseline.setStyle("-fx-background-color: " + toHex(BORDER_DIM) + "; -fx-opacity: 0.6;");

        // chart 与基线紧贴，消除 VBox 默认间距导致柱底浮起
        VBox chartWrapper = new VBox(0);
        chartWrapper.setAlignment(Pos.TOP_CENTER);
        chartWrapper.getChildren().addAll(chart, baseline);

        aisleListBox.getChildren().addAll(chartWrapper, nameRow);

        // 首次构建后按当前可用空间计算柱高
        updateAisleBarHeights();
    }

    private void updateAisleBarHeights() {
        if (aisleBars.isEmpty() || lastAisleMaxCount == 0 || currentAisleChart == null) return;

        double chartH = Math.max(AISLE_CHART_MIN_H, aisleListBox.getHeight() - AISLE_NAME_ROW_OVERHEAD);
        double maxBarH = Math.max(AISLE_BAR_MIN + 1, chartH - AISLE_LABEL_RESERVE);

        for (int i = 0; i < aisleBars.size(); i++) {
            long count = aisleBarCounts.get(i);
            double ratio = lastAisleMaxCount > 0 ? (double) count / lastAisleMaxCount : 0;
            double barH = count == 0 ? AISLE_BAR_MIN : (AISLE_BAR_MIN + (maxBarH - AISLE_BAR_MIN) * ratio);
            Region bar = aisleBars.get(i);
            bar.setPrefHeight(barH);
            bar.setMinHeight(barH);
        }
    }

    // ==================== 工具 ====================

    private static String toHex(Color c) {
        return String.format("#%02X%02X%02X",
                (int) (c.getRed() * 255),
                (int) (c.getGreen() * 255),
                (int) (c.getBlue() * 255));
    }
}
