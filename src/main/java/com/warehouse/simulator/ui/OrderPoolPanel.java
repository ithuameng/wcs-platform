package com.warehouse.simulator.ui;

import com.warehouse.simulator.model.PooledOrder;
import com.warehouse.simulator.service.pool.AccumulationTimer;
import com.warehouse.simulator.service.pool.ActiveChannelManager;
import com.warehouse.simulator.service.pool.OrderPoolService;
import com.warehouse.simulator.service.orchestration.OrderPoolOrchestrator;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.Glow;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Popup;
import javafx.util.Duration;

import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 蓄单池仪表盘面板（弹窗专用） — Cyberpunk 暗黑炫酷版
 *
 * 布局结构：
 *   ┌───────────────────────────────────────────────┐
 *   │  ╔══════════════════════════════════════════╗  │
 *   │  ║  ◉ WCS 蓄单调度中心       ● RUNNING   ║  │  发光边框标题栏
 *   │  ╚══════════════════════════════════════════╝  │
 *   │                                                 │
 *   │  ┌────────┐ ┌────────┐ ┌──────────────────┐   │
 *   │  │📦 POOL │ │🔗 CHAN │ │    ◔  45s         │   │  渐变发光卡片
 *   │  │  12    │ │ 2 / 3  │ │   蓄单中…         │   │
 *   │  └────────┘ └────────┘ └──────────────────┘   │
 *   │                                                 │
 *   │  ═══ 📊 通道分布 ═══════════════════════════   │
 *   │  ┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐          │
 *   │  │● A01 │ │○ A02 │ │○ A03 │ │○ A04 │          │  霓虹边框卡片
 *   │  │▓▓▓ 8 │ │▓▓  3 │ │▓   1 │ │    0 │          │
 *   │  └──────┘ └──────┘ └──────┘ └──────┘          │
 *   │                                                 │
 *   │  ═══ 📋 订单明细  ─ 12 条 ═══════════════════  │
 *   │  ┌───────────────────────────────────────────┐ │
 *   │  │ 状态 │ 任务号          │ 类型 │ 巷道 │…   │ │
 *   │  │ ⏳蓄单│ TASK-001       │ 入库 │ A01  │…   │ │
 *   │  └───────────────────────────────────────────┘ │
 *   │                                                 │
 *   │  📈 最近编排: 成功8 失败1  │ [⚡立即编排][🗑清空] │
 *   └───────────────────────────────────────────────┘
 */
public class OrderPoolPanel {

    private final Pane pane;
    private final OrderPoolService orderPoolService;
    private final AccumulationTimer accumulationTimer;
    private final ActiveChannelManager activeChannelManager;
    private final OrderPoolOrchestrator orderPoolOrchestrator;

    // ==================== UI 组件 ====================

    // 头部
    private Label statusDot;
    private Label statusText;
    private Label totalLabel;
    private Label activeChanLabel;
    private Label silentChanLabel;

    // 倒计时环
    private Arc countdownArc;
    private Label countdownLabel;
    private Label countdownHint;
    private Timeline countdownAnim;
    private StackPane countdownRingPane;

    // 通道卡片容器
    private FlowPane aisleContainer;

    // 订单表格
    private TableView<PooledOrder> orderTable;
    private Label orderCountBadge;
    private HBox tableTitleRow;       // 表格标题行（用于插入筛选 chip）
    private Label filterChip;         // 筛选指示 chip

    // 编排统计
    private Label statsLabel;

    // 按钮
    private Button forceBtn;
    private Button clearBtn;

    // 上次编排统计
    private volatile OrderPoolOrchestrator.OrchestrateStats lastOrchStats;

    // 动画
    private Timeline headerGlowAnim;
    private Timeline borderPulseAnim;

    // 筛选状态
    private String currentFilterAisle = null;

    // 配色常量
    private static final Color BG_DEEP     = Color.web("#060b14");
    private static final Color BG_CARD     = Color.web("#0c1422");
    private static final Color ACCENT_BLUE = Color.web("#38bdf8");
    private static final Color ACCENT_GREEN = Color.web("#22c55e");
    private static final Color ACCENT_AMBER = Color.web("#f59e0b");
    private static final Color ACCENT_RED   = Color.web("#ef4444");
    private static final Color ACCENT_PURPLE = Color.web("#8b5cf6");
    private static final Color BORDER_DIM   = Color.web("#1a2a40");
    private static final Color TEXT_PRIMARY = Color.web("#e2e8f0");
    private static final Color TEXT_SECONDARY = Color.web("#94a3b8");
    private static final Color TEXT_MUTED   = Color.web("#64748b");

    // ==================== 构造 ====================

    public OrderPoolPanel(OrderPoolService orderPoolService,
                          AccumulationTimer accumulationTimer,
                          ActiveChannelManager activeChannelManager,
                          OrderPoolOrchestrator orderPoolOrchestrator) {
        this.orderPoolService = orderPoolService;
        this.accumulationTimer = accumulationTimer;
        this.activeChannelManager = activeChannelManager;
        this.orderPoolOrchestrator = orderPoolOrchestrator;
        this.pane = buildUI();
        startAnimations();
    }

    public Pane getPane() { return pane; }

    public void setPopupMode() {
        orderTable.setPrefHeight(260);
    }

    // ═══════════════════════════════════════════════════════════
    //  构建 UI
    // ═══════════════════════════════════════════════════════════

    private Pane buildUI() {
        // 底层 Canvas 科技网格背景
        javafx.scene.canvas.Canvas gridCanvas = new javafx.scene.canvas.Canvas(1110, 740);
        javafx.scene.canvas.GraphicsContext gc = gridCanvas.getGraphicsContext2D();
        drawTechGrid(gc, 1110, 740);
        // 网格缓慢漂移动画
        Timeline gridAnim = new Timeline(new KeyFrame(Duration.millis(80), e -> {
            drawTechGrid(gc, gridCanvas.getWidth(), gridCanvas.getHeight());
        }));
        gridAnim.setCycleCount(Timeline.INDEFINITE);
        gridAnim.play();

        VBox root = new VBox(8);
        root.setPadding(new Insets(12, 14, 12, 14));

        // 半透明渐变背景叠加在网格上
        Stop[] bgStops = {
            new Stop(0, Color.web("#060b14e8")),
            new Stop(0.5, Color.web("#0a1020e4")),
            new Stop(1, Color.web("#060b14e8"))
        };
        root.setBackground(new Background(new BackgroundFill(
            new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, bgStops),
            CornerRadii.EMPTY, Insets.EMPTY)));

        // 叠加层
        StackPane layeredPane = new StackPane();
        layeredPane.getChildren().addAll(gridCanvas, root);
        StackPane.setAlignment(gridCanvas, Pos.TOP_LEFT);
        // Canvas 自适应容器大小
        gridCanvas.widthProperty().bind(layeredPane.widthProperty());
        gridCanvas.heightProperty().bind(layeredPane.heightProperty());

        // ── 1. 标题栏 ──
        root.getChildren().add(buildHeader());

        // ── 2. 概览卡片行 ──
        root.getChildren().add(buildOverviewCards());

        // ── 3. 通道分布区域 ──
        root.getChildren().add(buildChannelSection());

        // ── 4. 订单明细表格 ──
        root.getChildren().add(buildOrderTable());

        // ── 5. 底部操作栏 ──
        root.getChildren().add(buildBottomBar());

        return layeredPane;
    }

    /** 绘制科技网格背景 */
    private long gridSeed = System.nanoTime();
    private void drawTechGrid(javafx.scene.canvas.GraphicsContext gc, double w, double h) {
        gc.clearRect(0, 0, w, h);
        gridSeed++;
        double offset = (gridSeed % 60) * 0.5;
        gc.setStroke(Color.web("#1a2a4012"));
        gc.setLineWidth(0.5);
        double spacing = 40;
        for (double x = offset % spacing; x < w; x += spacing) {
            gc.strokeLine(x, 0, x, h);
        }
        for (double y = offset % spacing; y < h; y += spacing) {
            gc.strokeLine(0, y, w, y);
        }
        gc.setFill(Color.web("#38bdf808"));
        for (double x = offset % spacing; x < w; x += spacing) {
            for (double y = offset % spacing; y < h; y += spacing) {
                gc.fillOval(x - 1.5, y - 1.5, 3, 3);
            }
        }
    }

    // ── 标题栏：发光边框盒子 + 流动扫描线 ──
    private VBox buildHeader() {
        // 外层容器 — 发光边框
        StackPane headerBox = new StackPane();
        headerBox.setPadding(new Insets(1));

        // 渐变边框底色
        Stop[] borderStops = {
            new Stop(0, Color.web("#38bdf860")),
            new Stop(0.5, Color.web("#8b5cf680")),
            new Stop(1, Color.web("#38bdf860"))
        };
        headerBox.setBackground(new Background(new BackgroundFill(
            new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE, borderStops),
            new CornerRadii(8), Insets.EMPTY)));

        // 内层深色底
        HBox bar = new HBox(12);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 14, 8, 14));
        bar.setBackground(new Background(new BackgroundFill(
            Color.web("#080e1a"), new CornerRadii(7), Insets.EMPTY)));

        // 发光图标圆点 + 呼吸动画
        Circle iconDot = new Circle(5.5);
        iconDot.setFill(Color.web("#38bdf8"));
        DropShadow iconShadow = new DropShadow();
        iconShadow.setColor(Color.web("#38bdf8")); iconShadow.setRadius(12);
        iconShadow.setSpread(0.3);
        iconDot.setEffect(iconShadow);
        Timeline iconBreath = new Timeline(
            new KeyFrame(Duration.ZERO,
                new KeyValue(iconDot.opacityProperty(), 1.0),
                new KeyValue(iconShadow.radiusProperty(), 12)),
            new KeyFrame(Duration.seconds(1.5),
                new KeyValue(iconDot.opacityProperty(), 0.5),
                new KeyValue(iconShadow.radiusProperty(), 6)),
            new KeyFrame(Duration.seconds(3),
                new KeyValue(iconDot.opacityProperty(), 1.0),
                new KeyValue(iconShadow.radiusProperty(), 12))
        );
        iconBreath.setCycleCount(Timeline.INDEFINITE);
        iconBreath.play();

        // 标题文字 + 微光
        Label title = new Label("WCS 蓄单调度中心");
        title.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 16));
        title.setTextFill(Color.web("#e0e7ff"));
        DropShadow titleGlow = new DropShadow();
        titleGlow.setColor(Color.web("#38bdf830")); titleGlow.setRadius(4);
        title.setEffect(titleGlow);

        // 流动扫描线
        StackPane scanLineBox = new StackPane();
        scanLineBox.setPrefWidth(80); scanLineBox.setPrefHeight(14);
        Rectangle scanLine = new Rectangle(80, 2);
        Stop[] scanStops = {
            new Stop(0, Color.TRANSPARENT),
            new Stop(0.3, Color.web("#38bdf8c0")),
            new Stop(0.7, Color.web("#8b5cf6c0")),
            new Stop(1, Color.TRANSPARENT)
        };
        scanLine.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE, scanStops));
        scanLine.setOpacity(0.8);
        StackPane.setAlignment(scanLine, Pos.CENTER_LEFT);
        Timeline scanAnim = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(scanLine.translateXProperty(), -10)),
            new KeyFrame(Duration.seconds(1.5), new KeyValue(scanLine.translateXProperty(), 20)),
            new KeyFrame(Duration.seconds(3), new KeyValue(scanLine.translateXProperty(), -10))
        );
        scanAnim.setCycleCount(Timeline.INDEFINITE);
        scanAnim.play();
        scanLineBox.getChildren().add(scanLine);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // 状态胶囊
        HBox statusBox = new HBox(8);
        statusBox.setAlignment(Pos.CENTER);
        statusBox.setPadding(new Insets(4, 14, 4, 14));
        statusBox.setStyle("-fx-background-color: #0f1a2e; -fx-background-radius: 20; "
                + "-fx-border-color: #1e3050; -fx-border-radius: 20;");

        statusDot = new Label("●");
        statusDot.setStyle("-fx-font-size: 12px;");
        statusText = new Label("就绪");
        statusText.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 11));
        statusText.setTextFill(TEXT_MUTED);

        statusBox.getChildren().addAll(statusDot, statusText);
        bar.getChildren().addAll(iconDot, title, scanLineBox, spacer, statusBox);

        headerBox.getChildren().add(bar);

        VBox wrapper = new VBox(0);
        wrapper.getChildren().add(headerBox);

        // 标题栏呼吸边框动画（更柔和）
        borderPulseAnim = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(headerBox.opacityProperty(), 1.0)),
            new KeyFrame(Duration.seconds(4), new KeyValue(headerBox.opacityProperty(), 0.75)),
            new KeyFrame(Duration.seconds(8), new KeyValue(headerBox.opacityProperty(), 1.0))
        );
        borderPulseAnim.setCycleCount(Timeline.INDEFINITE);
        borderPulseAnim.play();

        return wrapper;
    }

    // ── 分隔线（渐变） ──
    private Region divider() {
        Region div = new Region();
        div.setPrefHeight(1);
        Stop[] dStops = {
            new Stop(0, Color.TRANSPARENT),
            new Stop(0.15, Color.web("#1e305020")),
            new Stop(0.5, Color.web("#38bdf820")),
            new Stop(0.85, Color.web("#1e305020")),
            new Stop(1, Color.TRANSPARENT)
        };
        div.setBackground(new Background(new BackgroundFill(
            new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE, dStops),
            CornerRadii.EMPTY, Insets.EMPTY)));
        return div;
    }

    // ── 概览卡片行 ──
    private HBox buildOverviewCards() {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(2, 0, 2, 0));

        // 卡片1：总订单数（蓝紫渐变）
        VBox totalCard = makeGlowCard("蓄单池订单", "TOTAL ORDERS",
                new String[]{"#3b82f6", "#8b5cf6"}, "📦");
        totalLabel = (Label) totalCard.lookup(".glow-card-value");
        totalLabel.setText("0");

        // 卡片2：活跃/静默通道（青绿渐变）
        VBox chanCard = makeGlowCard("活跃通道", "ACTIVE / SILENT",
                new String[]{"#22c55e", "#06b6d4"}, "🔗");
        HBox chanRow = new HBox(6);
        chanRow.setAlignment(Pos.CENTER_LEFT);
        activeChanLabel = makeGlowBadge("#22c55e");
        Label slash = new Label("/");
        slash.setStyle("-fx-text-fill: #475569; -fx-font-size: 14px; -fx-font-weight: bold;");
        silentChanLabel = makeGlowBadge("#64748b");
        chanRow.getChildren().addAll(activeChanLabel, slash, silentChanLabel);

        VBox chanCardInner = (VBox) chanCard.getChildren().get(1);
        chanCardInner.getChildren().clear();
        chanCardInner.getChildren().add(chanRow);

        // 卡片3：倒计时环
        VBox timerCard = buildCountdownCard();

        row.getChildren().addAll(totalCard, chanCard, timerCard);
        HBox.setHgrow(totalCard, Priority.ALWAYS);
        HBox.setHgrow(chanCard, Priority.ALWAYS);
        HBox.setHgrow(timerCard, Priority.ALWAYS);

        return row;
    }

    /**
     * 渐变发光统计卡片
     */
    private VBox makeGlowCard(String title, String subtitle, String[] gradientColors, String icon) {
        VBox card = new VBox(6);
        card.setPadding(new Insets(14, 16, 14, 16));
        card.setAlignment(Pos.TOP_LEFT);

        String c1 = gradientColors[0];

        // 简洁背景：单层深色底 + 顶部微光色条 + 左侧彩色竖线
        card.setStyle(
            "-fx-background-color: linear-gradient(from 0% 0% to 0% 100%, #0f1828, #090e1a); " +
            "-fx-background-radius: 10; " +
            "-fx-border-color: " + c1 + "50, #1a2d45; " +
            "-fx-border-width: 1 0 0 0, 0 0 0 3; " +
            "-fx-border-radius: 10; " +
            "-fx-background-insets: 0, 0;"
        );

        // 柔和外发光
        DropShadow cardGlow = new DropShadow();
        cardGlow.setColor(Color.web(c1 + "18")); cardGlow.setRadius(18); cardGlow.setSpread(0.05);
        card.setEffect(cardGlow);

        // 标题行
        HBox titleRow = new HBox(6);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Label iconLbl = new Label(icon);
        iconLbl.setFont(Font.font(12));
        Label titleLbl = new Label(title);
        titleLbl.setFont(Font.font("Microsoft YaHei", FontWeight.NORMAL, 10));
        titleLbl.setTextFill(TEXT_MUTED);
        titleRow.getChildren().addAll(iconLbl, titleLbl);

        // 数值区域
        VBox valueBox = new VBox(2);
        valueBox.setAlignment(Pos.CENTER_LEFT);

        Label valueLbl = new Label("--");
        valueLbl.getStyleClass().add("glow-card-value");
        valueLbl.setFont(Font.font("Consolas", FontWeight.BOLD, 30));
        valueLbl.setTextFill(Color.web(c1));
        DropShadow numGlow = new DropShadow();
        numGlow.setColor(Color.web(c1 + "30")); numGlow.setRadius(10);
        valueLbl.setEffect(numGlow);

        Label subLbl = new Label(subtitle);
        subLbl.setFont(Font.font("Microsoft YaHei", FontWeight.NORMAL, 9));
        subLbl.setTextFill(Color.web("#4d5a6e"));

        valueBox.getChildren().addAll(valueLbl, subLbl);
        card.getChildren().addAll(titleRow, valueBox);
        return card;
    }

    private Label makeGlowBadge(String color) {
        Label badge = new Label("0");
        badge.setFont(Font.font("Consolas", FontWeight.BOLD, 20));
        badge.setTextFill(Color.web(color));
        DropShadow d = new DropShadow();
        d.setColor(Color.web(color + "40")); d.setRadius(6);
        badge.setEffect(d);
        return badge;
    }

    // ── 倒计时卡片（双层圆环 + 呼吸外环） ──
    private VBox buildCountdownCard() {
        VBox card = new VBox(6);
        card.setPadding(new Insets(14, 16, 14, 16));
        card.setAlignment(Pos.TOP_CENTER);

        card.setStyle(
            "-fx-background-color: linear-gradient(from 0% 0% to 0% 100%, #0f1828, #090e1a); " +
            "-fx-background-radius: 10; " +
            "-fx-border-color: #f59e0b50, #1a2d45; " +
            "-fx-border-width: 1 0 0 0, 0 0 0 3; " +
            "-fx-border-radius: 10; " +
            "-fx-background-insets: 0, 0;"
        );

        DropShadow cardGlow = new DropShadow();
        cardGlow.setColor(Color.web("#f59e0b12")); cardGlow.setRadius(18); cardGlow.setSpread(0.05);
        card.setEffect(cardGlow);

        Label titleLbl = new Label("⏱ 蓄单倒计时");
        titleLbl.setFont(Font.font("Microsoft YaHei", FontWeight.NORMAL, 10));
        titleLbl.setTextFill(TEXT_MUTED);

        // 圆环容器
        countdownRingPane = new StackPane();
        countdownRingPane.setPrefSize(80, 80);
        countdownRingPane.setMinSize(80, 80);

        // 外呼吸光环
        Circle outerGlow = new Circle(34);
        outerGlow.setFill(Color.TRANSPARENT);
        outerGlow.setStroke(Color.web("#f59e0b18"));
        outerGlow.setStrokeWidth(3);
        Timeline outerBreath = new Timeline(
            new KeyFrame(Duration.ZERO,
                new KeyValue(outerGlow.radiusProperty(), 34),
                new KeyValue(outerGlow.opacityProperty(), 0.6)),
            new KeyFrame(Duration.seconds(2),
                new KeyValue(outerGlow.radiusProperty(), 38),
                new KeyValue(outerGlow.opacityProperty(), 0.1)),
            new KeyFrame(Duration.seconds(4),
                new KeyValue(outerGlow.radiusProperty(), 34),
                new KeyValue(outerGlow.opacityProperty(), 0.6))
        );
        outerBreath.setCycleCount(Timeline.INDEFINITE);
        outerBreath.play();

        // 背景圆环
        Circle bgRing = new Circle(30);
        bgRing.setFill(Color.TRANSPARENT);
        bgRing.setStroke(Color.web("#1a2538"));
        bgRing.setStrokeWidth(5);

        // 进度弧
        countdownArc = new Arc(0, 0, 30, 30, 90, 0);
        countdownArc.setType(ArcType.OPEN);
        countdownArc.setStroke(Color.web("#f59e0b"));
        countdownArc.setStrokeWidth(5);
        countdownArc.setStrokeLineCap(StrokeLineCap.ROUND);
        countdownArc.setFill(Color.TRANSPARENT);

        DropShadow arcGlow = new DropShadow();
        arcGlow.setColor(Color.web("#f59e0b60")); arcGlow.setRadius(8);
        countdownArc.setEffect(arcGlow);

        // 内部高亮弧
        Arc innerArc = new Arc(0, 0, 24, 24, 90, 0);
        innerArc.setType(ArcType.OPEN);
        innerArc.setStroke(Color.web("#fbbf2415"));
        innerArc.setStrokeWidth(1);
        innerArc.setFill(Color.TRANSPARENT);

        // 中心数字
        countdownLabel = new Label("--");
        countdownLabel.setFont(Font.font("Consolas", FontWeight.EXTRA_BOLD, 18));
        countdownLabel.setTextFill(Color.web("#fbbf24"));
        DropShadow numGlow = new DropShadow();
        numGlow.setColor(Color.web("#fbbf2440")); numGlow.setRadius(6);
        countdownLabel.setEffect(numGlow);

        countdownRingPane.getChildren().addAll(outerGlow, bgRing, countdownArc, innerArc, countdownLabel);

        countdownHint = new Label("等待中");
        countdownHint.setFont(Font.font("Microsoft YaHei", FontWeight.NORMAL, 9));
        countdownHint.setTextFill(Color.web("#4d5a6e"));

        card.getChildren().addAll(titleLbl, countdownRingPane, countdownHint);
        return card;
    }

    // ── 通道分布区域 ──
    private VBox buildChannelSection() {
        VBox section = new VBox(6);
        section.setPadding(new Insets(4, 0, 4, 0));

        // 标题 + 装饰线
        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Region accentBar = new Region();
        accentBar.setPrefWidth(3); accentBar.setPrefHeight(14);
        accentBar.setBackground(new Background(new BackgroundFill(
            new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#38bdf8")), new Stop(1, Color.web("#8b5cf6"))),
            CornerRadii.EMPTY, Insets.EMPTY)));
        Label titleLbl = new Label("通道分布");
        titleLbl.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 12));
        titleLbl.setTextFill(TEXT_SECONDARY);
        titleRow.getChildren().addAll(accentBar, titleLbl);

        aisleContainer = new FlowPane(10, 10);
        aisleContainer.setAlignment(Pos.TOP_LEFT);
        aisleContainer.setPadding(new Insets(6, 0, 6, 0));

        ScrollPane scroll = new ScrollPane(aisleContainer);
        scroll.setPrefViewportHeight(175);
        scroll.setMinViewportHeight(120);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("monitor-scroll");
        scroll.setStyle("-fx-background: transparent; -fx-padding: 0;");
        // 绑定换行宽度：卡片超出 viewport 宽度时自动换行
        aisleContainer.prefWrapLengthProperty().bind(scroll.widthProperty().subtract(4));

        section.getChildren().addAll(titleRow, divider(), scroll);
        VBox.setVgrow(scroll, Priority.NEVER);
        return section;
    }

    // ── 订单明细表格 ──
    private VBox buildOrderTable() {
        VBox section = new VBox(6);
        section.setPadding(new Insets(4, 0, 4, 0));

        // 标题行
        tableTitleRow = new HBox(8);
        tableTitleRow.setAlignment(Pos.CENTER_LEFT);
        Region accentBar = new Region();
        accentBar.setPrefWidth(3); accentBar.setPrefHeight(14);
        accentBar.setBackground(new Background(new BackgroundFill(
            new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#22c55e")), new Stop(1, Color.web("#06b6d4"))),
            CornerRadii.EMPTY, Insets.EMPTY)));
        Label titleLbl = new Label("订单明细");
        titleLbl.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 12));
        titleLbl.setTextFill(TEXT_SECONDARY);

        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);

        // 筛选 chip（点击清除筛选）
        filterChip = new Label();
        filterChip.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 10));
        filterChip.setTextFill(Color.web("#4ade80"));
        filterChip.setPadding(new Insets(3, 10, 3, 10));
        filterChip.setStyle(
            "-fx-background-color: #052e16; " +
            "-fx-background-radius: 12; " +
            "-fx-border-color: #22c55e40; " +
            "-fx-border-radius: 12; " +
            "-fx-border-width: 1; " +
            "-fx-cursor: hand;"
        );
        filterChip.setOnMouseClicked(e -> {
            currentFilterAisle = null;
            refresh();
        });
        filterChip.setVisible(false);
        filterChip.setManaged(false);

        orderCountBadge = new Label("0 条");
        orderCountBadge.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 10));
        orderCountBadge.setTextFill(Color.web("#38bdf8"));
        orderCountBadge.setPadding(new Insets(2, 10, 2, 10));
        orderCountBadge.setStyle(
            "-fx-background-color: #0f1e30; " +
            "-fx-background-radius: 10; " +
            "-fx-border-color: #38bdf830; " +
            "-fx-border-radius: 10; -fx-border-width: 1;");

        tableTitleRow.getChildren().addAll(accentBar, titleLbl, titleSpacer, filterChip, orderCountBadge);

        orderTable = new TableView<>();
        orderTable.getStyleClass().add("order-pool-table");
        orderTable.setPrefHeight(200);
        orderTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        orderTable.setStyle(
            "-fx-background-color: #080e18; " +
            "-fx-border-color: #1a2a40; " +
            "-fx-border-width: 1; " +
            "-fx-border-radius: 8; " +
            "-fx-background-radius: 8; " +
            "-fx-table-cell-border-color: transparent; " +
            "-fx-selection-bar: #1a3050; " +
            "-fx-selection-bar-non-focused: #142238;"
        );

        // -------- 列定义 --------
        buildTableColumns();

        // 右键菜单 + 左侧状态色条
        orderTable.setRowFactory(tv -> {
            TableRow<PooledOrder> row = new TableRow<>();

            // 左侧状态色条
            Rectangle leftBar = new Rectangle(3, 0);
            StackPane rowPane = new StackPane();
            rowPane.getChildren().add(leftBar);
            StackPane.setAlignment(leftBar, Pos.CENTER_LEFT);

            // 隔行底色
            row.indexProperty().addListener((obs, oldIdx, newIdx) -> {
                if (newIdx != null && newIdx.intValue() >= 0) {
                    boolean even = newIdx.intValue() % 2 == 0;
                    row.setStyle("-fx-background-color: " + (even ? "#080e18" : "#0c1424") + ";");
                }
            });

            row.itemProperty().addListener((obs, old, item) -> {
                if (item == null) {
                    leftBar.setVisible(false);
                } else {
                    leftBar.setVisible(true);
                    switch (item.getStatus()) {
                        case POOLING:
                            leftBar.setFill(item.isInbound()
                                ? Color.web("#22c55e") : Color.web("#f59e0b"));
                            break;
                        case ORCHESTRATING:
                            leftBar.setFill(Color.web("#3b82f6"));
                            break;
                        case ORCHESTRATED:
                            leftBar.setFill(Color.web("#8b5cf6"));
                            break;
                        case FAILED:
                            leftBar.setFill(Color.web("#ef4444"));
                            break;
                        default:
                            leftBar.setFill(Color.web("#475569"));
                    }
                }
            });
            row.heightProperty().addListener((obs, old, h) -> {
                leftBar.setHeight(h.doubleValue());
            });

            row.setGraphic(rowPane);

            // 行悬停发光
            row.setOnMouseEntered(e -> {
                row.setStyle("-fx-background-color: #0f1d35; -fx-border-color: #38bdf820; -fx-border-width: 0 0 1 0;");
                leftBar.setWidth(5);
            });
            row.setOnMouseExited(e -> {
                Integer idx = row.getIndex();
                boolean even = idx >= 0 && idx % 2 == 0;
                row.setStyle("-fx-background-color: " + (even ? "#080e18" : "#0c1424") + ";");
                leftBar.setWidth(3);
            });
            ContextMenu menu = new ContextMenu();
            MenuItem cancelItem = new MenuItem("✕ 取消订单");
            cancelItem.setStyle("-fx-text-fill: #f87171;");
            cancelItem.setOnAction(e -> {
                PooledOrder order = row.getItem();
                if (order != null) {
                    boolean ok = DialogUtil.confirm(
                            pane.getScene() != null ? pane.getScene().getWindow() : null,
                            "确认取消", "确定要取消订单 " + order.getTaskNo() + " 吗？");
                    if (ok) {
                        orderPoolService.cancelOrder(order.getTaskNo());
                        refresh();
                    }
                }
            });
            menu.getItems().add(cancelItem);
            menu.setStyle("-fx-background-color: #111827; -fx-border-color: #1e2d45;");
            row.setContextMenu(menu);
            return row;
        });

        section.getChildren().addAll(tableTitleRow, divider(), orderTable);
        VBox.setVgrow(orderTable, Priority.ALWAYS);
        return section;
    }

    @SuppressWarnings("unchecked")
    private void buildTableColumns() {
        // 状态列
        TableColumn<PooledOrder, String> statusCol = new TableColumn<>("状态");
        statusCol.setPrefWidth(55);
        statusCol.setCellValueFactory(cell -> {
            PooledOrder o = cell.getValue();
            String s;
            switch (o.getStatus()) {
                case POOLING: s = "⏳ 蓄单"; break;
                case ORCHESTRATING: s = "⚙ 编排"; break;
                case ORCHESTRATED: s = "✓ 完成"; break;
                case FAILED: s = "✗ 失败"; break;
                case CANCELLED: s = "⊘ 取消"; break;
                default: s = "?";
            }
            return javafx.beans.binding.Bindings.createStringBinding(() -> s);
        });
        statusCol.setCellFactory(col -> makeStyledCell((item, empty) -> {
            if (empty || item == null) return "";
            if (item.contains("蓄单")) return "-fx-text-fill: #fbbf24; -fx-font-size: 11px;";
            if (item.contains("编排")) return "-fx-text-fill: #60a5fa; -fx-font-size: 11px;";
            if (item.contains("完成")) return "-fx-text-fill: #4ade80; -fx-font-size: 11px;";
            if (item.contains("失败")) return "-fx-text-fill: #f87171; -fx-font-size: 11px;";
            return "-fx-text-fill: #64748b; -fx-font-size: 11px;";
        }));

        // 任务号列（FAILED 状态变红 + 鼠标悬停 Popup 显示失败原因）
        TableColumn<PooledOrder, String> taskCol = new TableColumn<>("任务号");
        taskCol.setPrefWidth(170); taskCol.setMinWidth(120);
        taskCol.setCellValueFactory(cell ->
            javafx.beans.binding.Bindings.createStringBinding(() -> cell.getValue().getTaskNo()));
        taskCol.setCellFactory(col -> new TableCell<PooledOrder, String>() {
            private final Popup failPopup = new Popup();
            private final Label failPopupLabel = new Label();
            {
                failPopupLabel.setFont(Font.font("Microsoft YaHei", 11));
                failPopupLabel.setTextFill(Color.web("#fecaca"));
                failPopupLabel.setStyle("-fx-background-color: #1e293b; -fx-border-color: #f87171;" +
                    " -fx-border-width: 1; -fx-border-radius: 4; -fx-background-radius: 4; -fx-padding: 6 10;");
                failPopup.getContent().add(failPopupLabel);
                failPopup.setAutoHide(true);
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                // 清除旧的鼠标事件
                setOnMouseEntered(null);
                setOnMouseExited(null);
                if (empty || item == null) {
                    setText(null);
                    setTextFill(Color.web("#cbd5e1"));
                    setFont(Font.font("Consolas", 11));
                    return;
                }
                setText(item);
                PooledOrder order = getTableRow() != null ? (PooledOrder) getTableRow().getItem() : null;
                if (order != null && order.getStatus() == PooledOrder.OrderStatus.FAILED) {
                    setTextFill(Color.web("#f87171"));
                    setFont(Font.font("Consolas", FontWeight.BOLD, 11));
                    String reason = order.getFailReason();
                    if (reason != null && !reason.isEmpty()) {
                        failPopupLabel.setText("❌ 编排失败\n" + reason);
                        setOnMouseEntered(e -> {
                            failPopup.show(this, 
                                e.getScreenX() + 10, e.getScreenY() + 10);
                        });
                        setOnMouseExited(e -> failPopup.hide());
                    }
                } else {
                    setTextFill(Color.web("#cbd5e1"));
                    setFont(Font.font("Consolas", 11));
                }
            }
        });

        // 类型列
        TableColumn<PooledOrder, String> typeCol = new TableColumn<>("类型");
        typeCol.setPrefWidth(55);
        typeCol.setCellValueFactory(cell -> {
            PooledOrder o = cell.getValue();
            return javafx.beans.binding.Bindings.createStringBinding(() -> o.isInbound() ? "入库" : "出库");
        });
        typeCol.setCellFactory(col -> makeStyledCell((item, empty) -> {
            if ("入库".equals(item)) return "-fx-text-fill: #4ade80; -fx-font-size: 11px; -fx-font-weight: bold;";
            if ("出库".equals(item)) return "-fx-text-fill: #fbbf24; -fx-font-size: 11px; -fx-font-weight: bold;";
            return "-fx-text-fill: #64748b; -fx-font-size: 11px;";
        }));

        // 巷道列
        TableColumn<PooledOrder, String> aisleCol = new TableColumn<>("巷道");
        aisleCol.setPrefWidth(55);
        aisleCol.setCellValueFactory(cell ->
            javafx.beans.binding.Bindings.createStringBinding(() -> cell.getValue().getStorageAisleCode()));
        aisleCol.setCellFactory(col -> makeStyledCell((item, empty) ->
            "-fx-text-fill: #94a3b8; -fx-font-size: 11px;"));

        // 路径列
        TableColumn<PooledOrder, String> pathCol = new TableColumn<>("路径");
        pathCol.setPrefWidth(120);
        pathCol.setCellValueFactory(cell -> {
            PooledOrder o = cell.getValue();
            return javafx.beans.binding.Bindings.createStringBinding(() -> o.getFromCode() + " → " + o.getToCode());
        });
        pathCol.setCellFactory(col -> makeStyledCell((item, empty) ->
            "-fx-text-fill: #7c8ba0; -fx-font-size: 10px; -fx-font-family: 'Consolas', monospace;"));

        // 优先级列
        TableColumn<PooledOrder, Number> priCol = new TableColumn<>("优先级");
        priCol.setPrefWidth(55);
        priCol.setCellValueFactory(cell ->
            new javafx.beans.property.SimpleIntegerProperty(cell.getValue().getPriority()));
        priCol.setCellFactory(col -> new TableCell<PooledOrder, Number>() {
            @Override protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(String.valueOf(item.intValue()));
                int p = item.intValue();
                if (p <= 1) setStyle("-fx-text-fill: #f87171; -fx-font-size: 11px; -fx-font-weight: bold;");
                else if (p <= 5) setStyle("-fx-text-fill: #fbbf24; -fx-font-size: 11px;");
                else setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
            }
        });

        // 入池时间列
        TableColumn<PooledOrder, String> timeCol = new TableColumn<>("入池时间");
        timeCol.setPrefWidth(140);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");
        timeCol.setCellValueFactory(cell -> {
            PooledOrder o = cell.getValue();
            return javafx.beans.binding.Bindings.createStringBinding(
                    () -> o.getCreateTime() != null ? o.getCreateTime().format(fmt) : "--");
        });
        timeCol.setCellFactory(col -> makeStyledCell((item, empty) ->
            "-fx-text-fill: #64748b; -fx-font-size: 10px; -fx-font-family: 'Consolas', monospace;"));

        orderTable.getColumns().addAll(statusCol, taskCol, typeCol, aisleCol, pathCol, priCol, timeCol);
    }

    @FunctionalInterface
    private interface StyleProvider {
        String getStyle(String item, boolean empty);
    }

    private TableCell<PooledOrder, String> makeStyledCell(StyleProvider provider) {
        return new TableCell<PooledOrder, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(item);
                setStyle(provider.getStyle(item, empty));
            }
        };
    }

    // ── 底部操作栏 ──
    private HBox buildBottomBar() {
        HBox bar = new HBox(12);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(6, 2, 2, 2));

        // 编排统计
        statsLabel = new Label("📈 暂无编排记录");
        statsLabel.setFont(Font.font("Microsoft YaHei", FontWeight.NORMAL, 11));
        statsLabel.setTextFill(TEXT_MUTED);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // 立即编排按钮 — 紫粉渐变 + 脉冲光效
        forceBtn = new Button("⚡ 立即编排");
        forceBtn.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 11));
        forceBtn.setPadding(new Insets(7, 18, 7, 18));
        forceBtn.setDisable(true);
        forceBtn.setTooltip(new Tooltip("忽略倒计时，立即编排蓄单池中所有订单"));
        forceBtn.setStyle(
            "-fx-background-color: linear-gradient(to right, #6d28d9, #7c3aed); " +
            "-fx-text-fill: #e0e7ff; " +
            "-fx-background-radius: 8; " +
            "-fx-cursor: hand;"
        );
        forceBtn.disableProperty().addListener((obs, was, isDisabled) -> {
            if (isDisabled) {
                forceBtn.setStyle(
                    "-fx-background-color: #1a2030; " +
                    "-fx-text-fill: #4b5563; " +
                    "-fx-background-radius: 8; " +
                    "-fx-border-color: #1e3050; " +
                    "-fx-border-radius: 8;"
                );
                forceBtn.setOnMouseEntered(null);
                forceBtn.setOnMouseExited(null);
            } else {
                forceBtn.setStyle(
                    "-fx-background-color: linear-gradient(to right, #6d28d9, #7c3aed); " +
                    "-fx-text-fill: #e0e7ff; " +
                    "-fx-background-radius: 8; " +
                    "-fx-cursor: hand;"
                );
                forceBtn.setOnMouseEntered(e -> forceBtn.setStyle(
                    "-fx-background-color: linear-gradient(to right, #7c3aed, #8b5cf6); " +
                    "-fx-text-fill: #fff; " +
                    "-fx-background-radius: 8; " +
                    "-fx-cursor: hand;"
                ));
                forceBtn.setOnMouseExited(e -> forceBtn.setStyle(
                    "-fx-background-color: linear-gradient(to right, #6d28d9, #7c3aed); " +
                    "-fx-text-fill: #e0e7ff; " +
                    "-fx-background-radius: 8; " +
                    "-fx-cursor: hand;"
                ));
            }
        });

        DropShadow forceGlow = new DropShadow();
        forceGlow.setColor(Color.web("#8b5cf660")); forceGlow.setRadius(8);
        Timeline forcePulse = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(forceGlow.radiusProperty(), 8)),
            new KeyFrame(Duration.seconds(1.2), new KeyValue(forceGlow.radiusProperty(), 16)),
            new KeyFrame(Duration.seconds(2.4), new KeyValue(forceGlow.radiusProperty(), 8))
        );
        forcePulse.setCycleCount(Timeline.INDEFINITE);
        forcePulse.play();
        forceBtn.setEffect(forceGlow);

        forceBtn.setOnAction(e -> {
            if (orderPoolOrchestrator != null) {
                orderPoolOrchestrator.forceOrchestrate();
                System.out.println("[GUI] 手动触发蓄单池编排");
            }
        });

        // 清空按钮 — 悬停变红
        clearBtn = new Button("🗑 清空");
        clearBtn.getStyleClass().add("btn-secondary");
        clearBtn.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 11));
        clearBtn.setPadding(new Insets(7, 16, 7, 16));
        clearBtn.setTooltip(new Tooltip("清空蓄单池中所有订单"));
        clearBtn.setStyle(
            "-fx-background-color: #1a2030; " +
            "-fx-text-fill: #94a3b8; " +
            "-fx-background-radius: 8; " +
            "-fx-border-color: #1e3050; " +
            "-fx-border-radius: 8; " +
            "-fx-cursor: hand;"
        );
        clearBtn.setOnMouseEntered(e -> clearBtn.setStyle(
            "-fx-background-color: #2d1515; " +
            "-fx-text-fill: #fca5a5; " +
            "-fx-background-radius: 8; " +
            "-fx-border-color: #ef444460; " +
            "-fx-border-radius: 8; " +
            "-fx-cursor: hand;"
        ));
        clearBtn.setOnMouseExited(e -> clearBtn.setStyle(
            "-fx-background-color: #1a2030; " +
            "-fx-text-fill: #94a3b8; " +
            "-fx-background-radius: 8; " +
            "-fx-border-color: #1e3050; " +
            "-fx-border-radius: 8; " +
            "-fx-cursor: hand;"
        ));
        clearBtn.setOnAction(e -> {
            boolean ok = DialogUtil.confirm(
                    pane.getScene() != null ? pane.getScene().getWindow() : null,
                    "确认清空", "确定要清空蓄单池中所有 " + orderPoolService.getCurrentSize() + " 个订单吗？");
            if (ok) {
                orderPoolService.clearAll();
                if (accumulationTimer != null) accumulationTimer.clear();
                activeChannelManager.reset();
                currentFilterAisle = null; // 清空时重置筛选
                refresh();
                System.out.println("[GUI] 清空蓄单池（含活跃通道）");
            }
        });

        bar.getChildren().addAll(statsLabel, spacer, forceBtn, clearBtn);
        return bar;
    }

    // ═══════════════════════════════════════════════════════════
    //  通道卡片
    // ═══════════════════════════════════════════════════════════

    private void refreshAisleDistribution() {
        if (aisleContainer == null) return;
        aisleContainer.getChildren().clear();

        List<String> allAisles = orderPoolService.getAllKnownAisleCodes();

        Map<String, Integer> countMap = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : orderPoolService.getAisleOrderCounts()) {
            countMap.put(e.getKey(), e.getValue());
        }

        List<String> activeAisles = activeChannelManager.getActiveChannels();
        Set<String> activeSet = new HashSet<>(activeAisles);

        if (allAisles.isEmpty()) {
            List<Map.Entry<String, Integer>> counts = orderPoolService.getAisleOrderCounts();
            counts.sort(Comparator.comparing(Map.Entry::getKey));
            int maxCount = counts.stream().mapToInt(Map.Entry::getValue).max().orElse(1);
            for (Map.Entry<String, Integer> e : counts) {
                aisleContainer.getChildren().add(
                        buildAisleCard(e.getKey(), e.getValue(), activeSet.contains(e.getKey()), maxCount,
                                e.getKey().equals(currentFilterAisle)));
            }
            if (counts.isEmpty()) {
                Label emptyLbl = new Label("蓄单池为空，暂无通道数据");
                emptyLbl.setFont(Font.font("Microsoft YaHei", FontWeight.NORMAL, 11));
                emptyLbl.setTextFill(TEXT_MUTED);
                emptyLbl.setPadding(new Insets(20));
                aisleContainer.getChildren().add(emptyLbl);
            }
            return;
        }

        int maxCount = countMap.values().stream().mapToInt(Integer::intValue).max().orElse(1);

        for (String aisle : allAisles) {
            int count = countMap.getOrDefault(aisle, 0);
            boolean isActive = activeSet.contains(aisle);
            boolean isSelected = aisle.equals(currentFilterAisle);
            VBox card = buildAisleCard(aisle, count, isActive, maxCount, isSelected);
            aisleContainer.getChildren().add(card);
        }
    }

    private VBox buildAisleCard(String aisle, int count, boolean isActive, int maxCount, boolean isSelected) {
        VBox card = new VBox(8);
        card.setPrefWidth(170);
        card.setMaxWidth(170);
        card.setPadding(new Insets(12, 14, 12, 14));

        // 霓虹边框：活跃绿色，静默灰色；选中时边框加粗加亮
        String neonColor = isActive ? "#22c55e" : "#334155";
        String bgGradTop, bgGradBot;
        String borderColor, borderWidth;
        if (isSelected) {
            borderColor = isActive ? "#4ade80" : "#64748b";
            borderWidth = "2";
            bgGradTop = isActive ? "#0d2a1a" : "#0d1220";
            bgGradBot = isActive ? "#081a0e" : "#090d18";
        } else {
            borderColor = neonColor + "60";
            borderWidth = "1";
            bgGradTop = isActive ? "#0a1f14" : "#0a0e16";
            bgGradBot = isActive ? "#06120a" : "#080b12";
        }

        card.setStyle(
            "-fx-background-color: linear-gradient(to bottom, " + bgGradTop + ", " + bgGradBot + "); " +
            "-fx-background-radius: 10; " +
            "-fx-border-color: " + borderColor + "; " +
            "-fx-border-width: " + borderWidth + "; " +
            "-fx-border-radius: 10; " +
            "-fx-cursor: hand;"
        );

        // 悬停发光 — 用 DropShadow 而非替换整个样式
        DropShadow hoverGlow = new DropShadow();
        hoverGlow.setColor(Color.web(neonColor + "40")); hoverGlow.setRadius(14); hoverGlow.setSpread(0.2);
        card.setOnMouseEntered(e -> {
            card.setEffect(hoverGlow);
            card.setStyle(
                "-fx-background-color: linear-gradient(to bottom, " + bgGradTop + ", " + bgGradBot + "); " +
                "-fx-background-radius: 10; " +
                "-fx-border-color: " + neonColor + "; " +
                "-fx-border-width: " + borderWidth + "; " +
                "-fx-border-radius: 10; " +
                "-fx-cursor: hand;"
            );
        });
        card.setOnMouseExited(e -> {
            // 恢复默认或选中样式
            DropShadow defaultShadow = new DropShadow();
            defaultShadow.setColor(Color.web("#00000020")); defaultShadow.setRadius(6); defaultShadow.setSpread(0.05);
            card.setEffect(defaultShadow);
            card.setStyle(
                "-fx-background-color: linear-gradient(to bottom, " + bgGradTop + ", " + bgGradBot + "); " +
                "-fx-background-radius: 10; " +
                "-fx-border-color: " + borderColor + "; " +
                "-fx-border-width: " + borderWidth + "; " +
                "-fx-border-radius: 10; " +
                "-fx-cursor: hand;"
            );
        });

        // 点击筛选：再次点击取消筛选
        card.setOnMouseClicked(e -> {
            if (currentFilterAisle != null && currentFilterAisle.equals(aisle)) {
                currentFilterAisle = null; // 取消筛选
            } else {
                currentFilterAisle = aisle; // 筛选该通道
            }
            refresh();
        });

        // 头部：状态点 + 巷道名 + 订单数
        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);

        // 状态点（发光）
        Circle dot = new Circle(4);
        dot.setFill(Color.web(isActive ? "#22c55e" : "#475569"));
        if (isActive) {
            DropShadow dg = new DropShadow();
            dg.setColor(Color.web("#22c55e80")); dg.setRadius(8); dg.setSpread(0.5);
            dot.setEffect(dg);
        }

        Label nameLbl = new Label(aisle);
        nameLbl.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 13));
        nameLbl.setTextFill(Color.web(isActive ? "#4ade80" : "#94a3b8"));

        Region hSpacer = new Region();
        HBox.setHgrow(hSpacer, Priority.ALWAYS);

        Label countBadge = new Label(String.valueOf(count));
        countBadge.setFont(Font.font("Consolas", FontWeight.BOLD, 16));
        countBadge.setTextFill(Color.web(isActive ? "#e2e8f0" : "#64748b"));

        header.getChildren().addAll(dot, nameLbl, hSpacer, countBadge);

        // 状态标签
        Label statusBadge = new Label(isActive ? "● 活跃" : "○ 静默");
        statusBadge.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 9));
        statusBadge.setTextFill(Color.web(isActive ? "#4ade80" : "#64748b"));
        statusBadge.setPadding(new Insets(2, 10, 2, 10));
        statusBadge.setStyle(
            "-fx-background-color: " + (isActive ? "#14532d" : "#111827") + "; " +
            "-fx-background-radius: 10; " +
            "-fx-border-color: " + (isActive ? "#22c55e30" : "#1f2937") + "; " +
            "-fx-border-width: 1; " +
            "-fx-border-radius: 10;"
        );

        // 进度条（带渐变光泽）
        StackPane progressTrack = new StackPane();
        progressTrack.setPrefHeight(6); progressTrack.setMaxHeight(6);
        progressTrack.setStyle("-fx-background-color: #0f172a; -fx-background-radius: 4;");

        double barRatio = maxCount > 0 ? (double) count / maxCount : 0;
        Rectangle bar = new Rectangle(0, 6);
        bar.setArcWidth(8); bar.setArcHeight(8);

        String barBright, barDim;
        if (isActive) { barBright = "#22c55e"; barDim = "#166534"; }
        else { barBright = "#475569"; barDim = "#1f2937"; }

        Stop[] barStops = {
            new Stop(0, Color.web(barDim)),
            new Stop(0.3, Color.web(barBright)),
            new Stop(0.7, Color.web(barBright)),
            new Stop(1, Color.web(barDim))
        };
        bar.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE, barStops));
        bar.widthProperty().bind(progressTrack.widthProperty().multiply(Math.min(barRatio, 1.0)));

        // 进度条光泽层
        Rectangle shine = new Rectangle(0, 6);
        shine.setArcWidth(8); shine.setArcHeight(8);
        shine.setFill(Color.web("#ffffff08"));
        shine.widthProperty().bind(bar.widthProperty());

        StackPane.setAlignment(bar, Pos.CENTER_LEFT);
        StackPane.setAlignment(shine, Pos.CENTER_LEFT);
        progressTrack.getChildren().addAll(bar, shine);

        // 订单预览（固定3行高度，无任务时显示占位行，保证所有卡片大小一致）
        VBox orderPreview = new VBox(3);
        orderPreview.setPadding(new Insets(4, 0, 0, 0));
        orderPreview.setMinHeight(54);
        orderPreview.setPrefHeight(54);

        List<PooledOrder> orders = orderPoolService.getOrdersByAisle(aisle);
        int total = orders.size();
        for (int i = 0; i < 3; i++) {
            HBox line = new HBox(6);
            line.setAlignment(Pos.CENTER_LEFT);
            if (i < total) {
                PooledOrder o = orders.get(i);
                String typeStr = o.isInbound() ? "入库" : "出库";
                String typeColor = o.isInbound() ? "#4ade80" : "#fbbf24";
                Circle bullet = new Circle(2, Color.web(typeColor));
                Label lineLbl = new Label(typeStr + " " + o.getTaskNo());
                lineLbl.setFont(Font.font("Consolas", FontWeight.NORMAL, 9));
                lineLbl.setTextFill(Color.web(typeColor));
                line.getChildren().addAll(bullet, lineLbl);
            } else {
                // 占位行，保持高度一致
                Circle bullet = new Circle(2, Color.web("#1e293b"));
                Label placeholder = new Label("—");
                placeholder.setFont(Font.font("Consolas", FontWeight.NORMAL, 9));
                placeholder.setTextFill(Color.web("#1e293b"));
                line.getChildren().addAll(bullet, placeholder);
            }
            orderPreview.getChildren().add(line);
        }
        if (total > 3) {
            Label moreLbl = new Label("   ...共 " + total + " 单");
            moreLbl.setFont(Font.font("Microsoft YaHei", FontWeight.NORMAL, 9));
            moreLbl.setTextFill(Color.web("#556270"));
            orderPreview.getChildren().add(moreLbl);
        }

        card.getChildren().addAll(header, statusBadge, progressTrack, orderPreview);
        return card;
    }

    // ═══════════════════════════════════════════════════════════
    //  动画
    // ═══════════════════════════════════════════════════════════

    private void startAnimations() {
        // 倒计时每秒刷新
        countdownAnim = new Timeline(new KeyFrame(Duration.seconds(1), e -> updateCountdownRing()));
        countdownAnim.setCycleCount(Timeline.INDEFINITE);
        countdownAnim.play();

        // 状态点脉冲动画
        Timeline statusAnim = new Timeline(
            new KeyFrame(Duration.ZERO,
                new KeyValue(statusDot.opacityProperty(), 1.0),
                new KeyValue(statusDot.scaleXProperty(), 1.0),
                new KeyValue(statusDot.scaleYProperty(), 1.0)),
            new KeyFrame(Duration.seconds(0.8),
                new KeyValue(statusDot.opacityProperty(), 0.3),
                new KeyValue(statusDot.scaleXProperty(), 0.7),
                new KeyValue(statusDot.scaleYProperty(), 0.7)),
            new KeyFrame(Duration.seconds(1.6),
                new KeyValue(statusDot.opacityProperty(), 1.0),
                new KeyValue(statusDot.scaleXProperty(), 1.0),
                new KeyValue(statusDot.scaleYProperty(), 1.0))
        );
        statusAnim.setCycleCount(Timeline.INDEFINITE);
        statusAnim.play();
    }

    private void updateCountdownRing() {
        if (accumulationTimer == null) return;

        final int remaining = accumulationTimer.getRemainingSeconds();
        final int total = Math.max(1, accumulationTimer.getAccumulationSeconds());

        Platform.runLater(() -> {
            // 更新圆环角度
            double progress = Math.max(0, Math.min(1.0, (double) remaining / total));
            double angle = -progress * 360;  // 从 12 点方向顺时针减少
            countdownArc.setLength(angle);

            // 颜色渐变
            if (remaining <= 0) {
                // 就绪态：保留极淡的完整环，不空掉
                countdownArc.setLength(-360);
                countdownArc.setStroke(Color.web("#4ade8030"));
                countdownArc.setStrokeWidth(3);
                countdownLabel.setText("就绪");
                countdownLabel.setFont(Font.font("Consolas", FontWeight.EXTRA_BOLD, 14));
                countdownLabel.setTextFill(Color.web("#4ade80"));
                countdownHint.setText("等待触发");
                countdownHint.setTextFill(Color.web("#4ade80"));
                DropShadow arcGlow = new DropShadow();
                arcGlow.setColor(Color.web("#4ade8020")); arcGlow.setRadius(6);
                countdownArc.setEffect(arcGlow);
            } else {
                countdownLabel.setText(remaining + "s");
                countdownLabel.setFont(Font.font("Consolas", FontWeight.EXTRA_BOLD, 18));

                if (remaining <= 10) {
                    // 危急：红色呼吸
                    countdownArc.setStroke(Color.web("#ef4444"));
                    countdownArc.setStrokeWidth(5);
                    countdownLabel.setTextFill(Color.web("#f87171"));
                    countdownHint.setText("⚡ 即将触发！");
                    countdownHint.setTextFill(Color.web("#f87171"));

                    DropShadow arcGlow = new DropShadow();
                    arcGlow.setColor(Color.web("#ef444480")); arcGlow.setRadius(12);
                    countdownArc.setEffect(arcGlow);
                } else if (remaining <= 30) {
                    // 警告：琥珀色
                    countdownArc.setStroke(Color.web("#f59e0b"));
                    countdownArc.setStrokeWidth(5);
                    countdownLabel.setTextFill(Color.web("#fbbf24"));
                    countdownHint.setText("蓄单中…");
                    countdownHint.setTextFill(Color.web("#fbbf24"));

                    DropShadow arcGlow = new DropShadow();
                    arcGlow.setColor(Color.web("#f59e0b60")); arcGlow.setRadius(8);
                    countdownArc.setEffect(arcGlow);
                } else {
                    // 正常：蓝紫渐变
                    countdownArc.setStroke(Color.web("#38bdf8"));
                    countdownArc.setStrokeWidth(5);
                    countdownLabel.setTextFill(Color.web("#e0e7ff"));
                    countdownHint.setText("蓄单中");
                    countdownHint.setTextFill(Color.web("#64748b"));

                    DropShadow arcGlow = new DropShadow();
                    arcGlow.setColor(Color.web("#38bdf840")); arcGlow.setRadius(8);
                    countdownArc.setEffect(arcGlow);
                }
            }
        });
    }

    // ═══════════════════════════════════════════════════════════
    //  刷新
    // ═══════════════════════════════════════════════════════════

    public void refresh() {
        if (orderPoolService == null) return;

        Platform.runLater(() -> {
            int size = orderPoolService.getCurrentSize();

            // 状态
            updateStatus();

            // 总订单数
            if (totalLabel != null) totalLabel.setText(String.valueOf(size));

            // 通道统计
            updateChannelCounts();

            // 倒计时
            updateCountdownRing();

            // 通道分布卡片
            refreshAisleDistribution();

            // 订单表格
            refreshOrderTable();

            // 编排统计
            updateOrchestrationStats();

            // 筛选 chip
            updateFilterChip();

            // 按钮
            if (forceBtn != null) forceBtn.setDisable(size == 0);
        });
    }

    private void updateStatus() {
        if (statusDot == null) return;
        boolean enabled = orderPoolOrchestrator != null && orderPoolOrchestrator.isEnabled();
        int size = orderPoolService.getCurrentSize();

        String dotColor, textContent, textColor;
        if (!enabled) {
            dotColor = "#f87171"; textContent = "已禁用"; textColor = "#f87171";
        } else if (size == 0) {
            dotColor = "#64748b"; textContent = "池空待命"; textColor = "#64748b";
        } else if (accumulationTimer != null && accumulationTimer.isCounting()) {
            dotColor = "#22c55e"; textContent = "蓄单中"; textColor = "#4ade80";
        } else {
            dotColor = "#f59e0b"; textContent = "已就绪"; textColor = "#fbbf24";
        }

        statusDot.setStyle("-fx-text-fill: " + dotColor + "; -fx-font-size: 12px;");
        statusText.setText(textContent);
        statusText.setTextFill(Color.web(textColor));
    }

    private void updateChannelCounts() {
        int activeCount = activeChannelManager.getActiveCount();
        if (activeChanLabel != null) {
            activeChanLabel.setText(String.valueOf(activeCount));
        }
        if (silentChanLabel != null) {
            int totalAisles = orderPoolService.getAllKnownAisleCodes().size();
            int silentCount = Math.max(0, totalAisles - activeCount);
            silentChanLabel.setText(String.valueOf(silentCount));
        }
    }

    private void refreshOrderTable() {
        if (orderTable == null) return;
        List<PooledOrder> orders = orderPoolService.getAllOrders();

        // 如果有通道筛选，仅显示该通道订单
        if (currentFilterAisle != null) {
            orders = orders.stream()
                    .filter(o -> currentFilterAisle.equals(o.getStorageAisleCode()))
                    .collect(java.util.stream.Collectors.toList());
        }

        orders.sort(Comparator.comparing(PooledOrder::getCreateTime).reversed());
        orderTable.getItems().setAll(orders);
        if (orderCountBadge != null) {
            orderCountBadge.setText(orders.size() + " 条");
        }
    }

    private void updateFilterChip() {
        if (filterChip == null) return;
        if (currentFilterAisle != null) {
            filterChip.setText("🔍 通道 " + currentFilterAisle + "  ✕ 清除");
            filterChip.setVisible(true);
            filterChip.setManaged(true);
        } else {
            filterChip.setVisible(false);
            filterChip.setManaged(false);
        }
    }

    private void updateOrchestrationStats() {
        if (statsLabel == null) return;
        if (orderPoolOrchestrator != null) {
            lastOrchStats = orderPoolOrchestrator.getLastStats();
        }
        if (lastOrchStats == null || lastOrchStats.totalCount == 0) {
            statsLabel.setText("📈 暂无编排记录");
            statsLabel.setTextFill(Color.web("#64748b"));
            statsLabel.setTooltip(null);
        } else {
            String text = String.format("📈 最近编排: 总数%d 成功%d 失败%d 剩余%d  耗时%dms",
                    lastOrchStats.totalCount, lastOrchStats.successCount,
                    lastOrchStats.failCount, lastOrchStats.remainingCount,
                    lastOrchStats.durationMs);
            statsLabel.setText(text);
            if (lastOrchStats.failCount > 0) {
                statsLabel.setTextFill(Color.web("#f87171"));
            } else {
                statsLabel.setTextFill(Color.web("#4ade80"));
            }
        }
    }

}
