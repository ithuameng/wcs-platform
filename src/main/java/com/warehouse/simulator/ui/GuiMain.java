package com.warehouse.simulator.ui;

import com.warehouse.simulator.config.AgvFleetConfig;
import com.warehouse.simulator.config.SpringContextHolder;
import com.warehouse.simulator.model.*;
import com.warehouse.simulator.queue.AgvTaskQueue;
import com.warehouse.simulator.service.pool.AccumulationTimer;
import com.warehouse.simulator.service.pool.ActiveChannelManager;
import com.warehouse.simulator.service.pool.OrderPoolService;
import com.warehouse.simulator.service.position.PositionService;
import com.warehouse.simulator.service.replenish.AutoReplenishScheduler;
import com.warehouse.simulator.service.config.SceneConfigService;
import com.warehouse.simulator.service.config.ZoneTypeConfigService;
import com.warehouse.simulator.service.config.AisleDockConfigService;
import com.warehouse.simulator.service.task.StepExecutor;
import com.warehouse.simulator.service.task.TaskPlanStore;
import com.warehouse.simulator.service.wms.WmsTaskService;
import com.warehouse.simulator.service.orchestration.TaskOrchestrator;
import com.warehouse.simulator.service.orchestration.OrderPoolOrchestrator;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.input.MouseButton;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;
import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * JavaFX GUI 主入口（集成 Spring Boot）
 *
 * 从 Spring 容器获取所有业务 Bean，不再手动 new。
 * Spring Boot 启动后通过 setSpringContext() 注入上下文。
 */
public class GuiMain extends Application {

    // ==================== 业务组件（从 Spring 注入） ====================
    private PositionService positionService;
    private TaskPlanStore taskPlanStore;
    private AgvTaskQueue agvTaskQueue;
    private StepExecutor stepExecutor;
    private TaskOrchestrator taskOrchestrator;
    private AutoReplenishScheduler autoReplenishScheduler;
    private AgvFleetConfig agvFleetConfig;

    // 蓄单池相关服务（可选，未启用时为 null）
    private OrderPoolService orderPoolService;
    private AccumulationTimer accumulationTimer;
    private ActiveChannelManager activeChannelManager;
    private OrderPoolOrchestrator orderPoolOrchestrator;
    private WmsTaskService wmsTaskService;
    private SceneConfigService sceneConfigService;

    /** 腾位任务号自增计数器（UI 路径专用） */
    private static final AtomicLong VACATE_SEQ = new AtomicLong(System.currentTimeMillis());

    // ==================== UI 组件 ====================
    private PositionManagePanel positionManagePanel;
    private WmsTaskPanel wmsTaskPanel;
    private TaskMonitorPanel taskMonitorPanel;
    private TaskHistoryPanel taskHistoryPanel;
    private ApiLogPanel apiLogPanel;

    private ControlPanel controlPanel;
    private OrderPoolPanel orderPoolPanel;       // 蓄单池面板（弹窗，可选）
    private MiniOrderPoolPanel miniOrderPoolPanel; // 蓄单池 Mini 面板（嵌入 WMS 下发区）

    // 弹窗
    private Stage taskHistoryPopup;
    private Stage apiLogPopup;
    private Stage wmsCallbackPopup;  // WMS回调记录弹窗
    private Stage orderPoolPopup;    // 蓄单池弹窗
    private WmsCallbackPanel wmsCallbackPanel;


    // 主窗口引用（用于托盘恢复）
    private Stage primaryStage;
    private SplitPane mainSplitPane;
    private static final double DEFAULT_DIVIDER_POSITION = 0.4;
    private static final double MAX_DIVIDER_POSITION = 0.85;
    private TrayIcon trayIcon;

    // 线程
    private Thread refreshThread;
    private volatile boolean running = true;
    private ExecutorService dispatchExecutor;
    private final AtomicBoolean shutdownGuard = new AtomicBoolean(false);

    // ==================== 启动入口 ====================

    @Override
    public void start(Stage primaryStage) throws UnsupportedEncodingException {
        // ===== Phase 1: Splash Screen =====
        Stage splashStage = new Stage();
        splashStage.initStyle(StageStyle.TRANSPARENT);
        splashStage.setAlwaysOnTop(true);

        /* ────────── 粒子背景面板 ────────── */
        Pane particlePane = new Pane();
        particlePane.setPrefSize(600, 300);
        particlePane.setStyle("-fx-background-color: #0b1120; -fx-background-radius: 16; "
                + "-fx-border-color: #1e293b; -fx-border-width: 1; -fx-border-radius: 16;");
        // 生成若干随机粒子
        Random rnd = new Random(42);
        for (int i = 0; i < 30; i++) {
            Circle p = new Circle(1.2, Color.web("#1e3a5f"));
            p.setCenterX(20 + rnd.nextDouble() * 560);
            p.setCenterY(20 + rnd.nextDouble() * 260);
            p.setOpacity(0.3 + rnd.nextDouble() * 0.5);
            particlePane.getChildren().add(p);
            // 粒子漂浮动画
            Timeline pt = new Timeline(new KeyFrame(Duration.seconds(2 + rnd.nextDouble() * 3),
                    new KeyValue(p.centerYProperty(), p.getCenterY() - 8 - rnd.nextDouble() * 16),
                    new KeyValue(p.opacityProperty(), 0.05)));
            pt.setAutoReverse(true); pt.setCycleCount(Timeline.INDEFINITE);
            pt.play();
        }

        // ===== 仓库场景元素 =====

        // ── 顶部天车横梁 + 传感器吊点 ──
        {
            Rectangle craneBeam = new Rectangle(15, 12, 570, 2.5);
            craneBeam.setFill(Color.web("#162544")); craneBeam.setOpacity(0.7);
            particlePane.getChildren().add(craneBeam);
            for (double hx = 60; hx <= 540; hx += 100) {
                Line hanger = new Line(hx, 11, hx, 17);
                hanger.setStroke(Color.web("#162544")); hanger.setStrokeWidth(0.6);
                particlePane.getChildren().add(hanger);
                Circle sensorDot = new Circle(hx, 17, 1.8);
                sensorDot.setFill(Color.web("#38bdf8")); sensorDot.setOpacity(0.5);
                particlePane.getChildren().add(sensorDot);
                Timeline sBreathe = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(sensorDot.opacityProperty(), 0.5)),
                    new KeyFrame(Duration.seconds(2.0 + Math.random() * 1.2),
                        new KeyValue(sensorDot.opacityProperty(), 0.08)));
                sBreathe.setAutoReverse(true); sBreathe.setCycleCount(Timeline.INDEFINITE);
                sBreathe.play();
            }
        }

        // ── 地面引导线 ──
        {
            Line floorLine = new Line(12, 282, 588, 282);
            floorLine.setStroke(Color.web("#162544")); floorLine.setStrokeWidth(1); floorLine.setOpacity(0.6);
            particlePane.getChildren().add(floorLine);
            for (double dx = 16; dx < 588; dx += 18) {
                Line dash = new Line(dx, 282, dx + 8, 282);
                dash.setStroke(Color.web("#38bdf815")); dash.setStrokeWidth(2.2);
                particlePane.getChildren().add(dash);
            }
        }

        // ── 左侧立体货架（3列 × 5层） ──
        drawRack(particlePane, 12, 24, 72, 250, 3, 5,
            new String[]{"#4ade80", "#fbbf24", "#60a5fa", "#94a3b8"}, 42);
        // ── 右侧立体货架（3列 × 5层） ──
        drawRack(particlePane, 516, 24, 72, 250, 3, 5,
            new String[]{"#fbbf24", "#60a5fa", "#4ade80", "#94a3b8"}, 77);

        /* ────────── 前景内容层 ────────── */
        VBox splashRoot = new VBox(16);
        splashRoot.setAlignment(Pos.CENTER);
        splashRoot.setPadding(new Insets(26, 75, 20, 75));
        splashRoot.setPickOnBounds(false);

        // —— AGV 图标（写实工业风几何图形组成的小车） ——
        Group agvIcon = new Group();

        // --- 底盘地面阴影 ---
        Ellipse groundShadow = new Ellipse(0, 32, 72, 8);
        Stop[] shadowStops = {new Stop(0, Color.web("#38bdf830")), new Stop(1, Color.TRANSPARENT)};
        groundShadow.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.7, true, CycleMethod.NO_CYCLE, shadowStops));

        // --- 车身底盘：金属渐变 ---
        Rectangle chassis = new Rectangle(-68, -8, 136, 42);
        chassis.setArcWidth(14); chassis.setArcHeight(14);
        Stop[] chassisStops = {
                new Stop(0, Color.web("#1e2d4a")),
                new Stop(0.35, Color.web("#2a3f66")),
                new Stop(0.7, Color.web("#1a2840")),
                new Stop(1, Color.web("#0f1928"))};
        chassis.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, chassisStops));
        chassis.setStroke(Color.web("#4a7fb5")); chassis.setStrokeWidth(1.8);

        // --- 底盘顶部高光线 ---
        Line topEdge = new Line(-60, -7, 60, -7);
        topEdge.setStroke(Color.web("#5b9bd5")); topEdge.setStrokeWidth(0.8);
        topEdge.setOpacity(0.6);

        // --- 控制面板/Cabin 凹陷区域 ---
        Rectangle cabin = new Rectangle(-16, -2, 32, 30);
        cabin.setArcWidth(8); cabin.setArcHeight(8);
        Stop[] cabinStops = {
                new Stop(0, Color.web("#0a1220")),
                new Stop(1, Color.web("#111d33"))};
        cabin.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, cabinStops));
        cabin.setStroke(Color.web("#305f8a")); cabin.setStrokeWidth(1);

        // --- 驾驶室窗口（暗色反光玻璃） ---
        Rectangle windshield = new Rectangle(-12, 2, 24, 10);
        windshield.setArcWidth(5); windshield.setArcHeight(5);
        Stop[] glassStops = {
                new Stop(0, Color.web("#1a355080")),
                new Stop(0.4, Color.web("#3b82f640")),
                new Stop(1, Color.web("#0f1a2e99"))};
        windshield.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, glassStops));
        windshield.setStroke(Color.web("#38bdf8")); windshield.setStrokeWidth(0.6);

        // --- 激光扫描器：外环 + 扫描弧 ---
        Circle scannerBase = new Circle(30, -16, 7);
        scannerBase.setFill(Color.web("#0d1525"));
        scannerBase.setStroke(Color.web("#4a90d9")); scannerBase.setStrokeWidth(1.2);
        Circle scannerInner = new Circle(30, -16, 4.5);
        scannerInner.setFill(Color.TRANSPARENT);
        scannerInner.setStroke(Color.web("#38bdf860")); scannerInner.setStrokeWidth(0.8);
        Arc scannerSweep = new Arc(30, -16, 5.5, 5.5, 0, 60);
        scannerSweep.setFill(Color.web("#38bdf840"));
        scannerSweep.setStroke(Color.web("#38bdf8")); scannerSweep.setStrokeWidth(0.8);
        scannerSweep.setType(ArcType.ROUND);

        // --- 状态指示灯 ---
        // 绿色 LED（运行）
        Circle ledRun = new Circle(-60, -1, 3);
        ledRun.setFill(Color.web("#22c55e"));
        DropShadow ledRunGlow = new DropShadow();
        ledRunGlow.setColor(Color.web("#22c55e")); ledRunGlow.setRadius(5);
        ledRun.setEffect(ledRunGlow);
        // 蓝色 LED（通信）
        Circle ledComm = new Circle(-60, 9, 3);
        ledComm.setFill(Color.web("#3b82f6"));
        DropShadow ledCommGlow = new DropShadow();
        ledCommGlow.setColor(Color.web("#3b82f6")); ledCommGlow.setRadius(5);
        ledComm.setEffect(ledCommGlow);
        // 黄色 LED（待命）
        Circle ledStandby = new Circle(-60, 19, 2.5);
        ledStandby.setFill(Color.web("#eab308"));
        DropShadow ledStandbyGlow = new DropShadow();
        ledStandbyGlow.setColor(Color.web("#eab308")); ledStandbyGlow.setRadius(4);
        ledStandby.setEffect(ledStandbyGlow);

        // --- 4 个轮子（每组：外胎 + 轮毂 + 辐条） ---
        double[][] wheelPos = {{-48, 30}, {-24, 30}, {24, 30}, {48, 30}};
        Circle[] tireOuters = new Circle[4];
        Circle[] tireHubs = new Circle[4];
        Group[] wheelSpokes = new Group[4];
        Line[] spokeLines = new Line[8]; // 2 per wheel

        for (int i = 0; i < 4; i++) {
            double wx = wheelPos[i][0], wy = wheelPos[i][1];
            // 外胎
            tireOuters[i] = new Circle(wx, wy, 7);
            Stop[] tireStops = {
                    new Stop(0, Color.web("#1a1a1a")),
                    new Stop(0.5, Color.web("#2d2d2d")),
                    new Stop(1, Color.web("#111111"))};
            tireOuters[i].setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.7, true, CycleMethod.NO_CYCLE, tireStops));
            tireOuters[i].setStroke(Color.web("#3d3d3d")); tireOuters[i].setStrokeWidth(1);
            // 轮毂
            tireHubs[i] = new Circle(wx, wy, 3);
            tireHubs[i].setFill(Color.web("#94a3b8"));
            tireHubs[i].setStroke(Color.web("#64748b")); tireHubs[i].setStrokeWidth(0.6);
            // 辐条（十字）
            spokeLines[i * 2] = new Line(wx - 5, wy, wx + 5, wy);
            spokeLines[i * 2].setStroke(Color.web("#475569")); spokeLines[i * 2].setStrokeWidth(0.7);
            spokeLines[i * 2 + 1] = new Line(wx, wy - 5, wx, wy + 5);
            spokeLines[i * 2 + 1].setStroke(Color.web("#475569")); spokeLines[i * 2 + 1].setStrokeWidth(0.7);
        }

        // --- 载货平台（立体金属箱体，带渐变） ---
        Rectangle cargoPlatform = new Rectangle(-32, -22, 64, 12);
        cargoPlatform.setArcWidth(5); cargoPlatform.setArcHeight(5);
        Stop[] cargoStops = {
                new Stop(0, Color.web("#2a3f3a")),
                new Stop(0.5, Color.web("#3d5c50")),
                new Stop(1, Color.web("#1a2d26"))};
        cargoPlatform.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, cargoStops));
        cargoPlatform.setStroke(Color.web("#4ade80")); cargoPlatform.setStrokeWidth(1.2);
        // 箱体顶部高光
        Line cargoHighlight = new Line(-28, -21, 28, -21);
        cargoHighlight.setStroke(Color.web("#6ee7a0")); cargoHighlight.setStrokeWidth(0.7);
        cargoHighlight.setOpacity(0.5);

        // --- 装配到 Group ---
        agvIcon.getChildren().addAll(groundShadow, chassis, topEdge,
                cargoPlatform, cargoHighlight,
                cabin, windshield, scannerBase, scannerInner, scannerSweep,
                ledRun, ledComm, ledStandby);
        agvIcon.getChildren().addAll(tireOuters);
        agvIcon.getChildren().addAll(spokeLines);
        agvIcon.getChildren().addAll(tireHubs);

        // --- 动画 ---
        // 1. 整车脉冲
        Timeline iconPulse = new Timeline(new KeyFrame(Duration.seconds(1.2),
                new KeyValue(agvIcon.scaleXProperty(), 1.05),
                new KeyValue(agvIcon.scaleYProperty(), 1.05)));
        iconPulse.setAutoReverse(true); iconPulse.setCycleCount(Timeline.INDEFINITE);
        iconPulse.play();

        // 2. 扫描器旋转动画
        Timeline scannerAnim = new Timeline(
                new KeyFrame(Duration.seconds(1.5),
                        new KeyValue(scannerSweep.startAngleProperty(), 360),
                        new KeyValue(scannerSweep.lengthProperty(), 120)),
                new KeyFrame(Duration.seconds(1.5),
                        new KeyValue(scannerSweep.lengthProperty(), 40)));
        scannerAnim.setCycleCount(Timeline.INDEFINITE);
        scannerAnim.play();

        // 3. LED 呼吸动画
        Timeline ledAnim = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(ledRunGlow.radiusProperty(), 5), new KeyValue(ledRun.opacityProperty(), 1.0)),
                new KeyFrame(Duration.seconds(1),
                        new KeyValue(ledRunGlow.radiusProperty(), 8), new KeyValue(ledRun.opacityProperty(), 0.4)));
        ledAnim.setAutoReverse(true); ledAnim.setCycleCount(Timeline.INDEFINITE);
        ledAnim.play();

        // 4. 通信灯独立闪烁
        Timeline commAnim = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(ledCommGlow.radiusProperty(), 5), new KeyValue(ledComm.opacityProperty(), 1.0)),
                new KeyFrame(Duration.seconds(0.6),
                        new KeyValue(ledCommGlow.radiusProperty(), 9), new KeyValue(ledComm.opacityProperty(), 0.2)));
        commAnim.setAutoReverse(true); commAnim.setCycleCount(Timeline.INDEFINITE);
        commAnim.play();


        StackPane iconWrapper = new StackPane(agvIcon);
        iconWrapper.setPrefHeight(72);

        // —— 标题（呼吸发光） ——
        Label titleLbl = new Label("仓储WCS调度系统");
        titleLbl.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 22));
        titleLbl.setTextFill(Color.web("#e2e8f0"));
        DropShadow titleGlow = new DropShadow();
        titleGlow.setColor(Color.web("#38bdf8")); titleGlow.setRadius(12);
        titleLbl.setEffect(titleGlow);
        // 呼吸效果
        Timeline breath = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(titleGlow.radiusProperty(), 12),
                        new KeyValue(titleGlow.spreadProperty(), 0.3)),
                new KeyFrame(Duration.seconds(1.6), new KeyValue(titleGlow.radiusProperty(), 22),
                        new KeyValue(titleGlow.spreadProperty(), 0.6))
        );
        breath.setAutoReverse(true); breath.setCycleCount(Timeline.INDEFINITE);
        breath.play();

        // —— 版本号 + 标签 ——
        HBox tagRow = new HBox(10);
        tagRow.setAlignment(Pos.CENTER);
        Label verTag = new Label("v1.0");
        verTag.setStyle("-fx-background-color: #1e3a5f; -fx-text-fill: #60a5fa; "
                + "-fx-font-size: 10px; -fx-padding: 2 8; -fx-background-radius: 10; -fx-font-weight: bold;");
        Label prodTag = new Label("DEV");
        prodTag.setStyle("-fx-background-color: #052e16; -fx-text-fill: #4ade80; "
                + "-fx-font-size: 9px; -fx-padding: 2 8; -fx-background-radius: 10; -fx-font-weight: bold;");
        tagRow.getChildren().addAll(verTag, prodTag);

        // —— 流光进度条 ——
        StackPane progressTrack = new StackPane();
        progressTrack.setPrefWidth(260); progressTrack.setPrefHeight(6);
        progressTrack.setMaxWidth(260); progressTrack.setMaxHeight(6);
        progressTrack.setStyle("-fx-background-color: #1e293b; -fx-background-radius: 3;");

        Rectangle progressFill = new Rectangle(0, 6);
        progressFill.setArcWidth(6); progressFill.setArcHeight(6);
        Stop[] gStops = {new Stop(0, Color.web("#06b6d4")), new Stop(1, Color.web("#3b82f6"))};
        progressFill.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE, gStops));
        StackPane.setAlignment(progressFill, Pos.CENTER_LEFT);
        progressTrack.getChildren().add(progressFill);

        // 进度文字
        Label pctLbl = new Label("0%");
        pctLbl.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px; -fx-font-weight: bold;");

        // —— 状态文本区 ——
        HBox statusRow = new HBox(6);
        statusRow.setAlignment(Pos.CENTER);
        Label loadingLbl = new Label("正在初始化");
        loadingLbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        Label dotsLbl = new Label("");
        dotsLbl.setStyle("-fx-text-fill: #38bdf8; -fx-font-size: 11px; -fx-font-weight: bold;");
        dotsLbl.setPrefWidth(24);
        // 省略号动画
        final String[] dotFrames = {"", ".", "..", "..."};
        final int[] dotIdx = {0};
        Timeline dotsAnim = new Timeline(new KeyFrame(Duration.millis(400), e -> {
            dotIdx[0] = (dotIdx[0] + 1) % 4;
            dotsLbl.setText(dotFrames[dotIdx[0]]);
        }));
        dotsAnim.setCycleCount(Timeline.INDEFINITE);
        dotsAnim.play();
        statusRow.getChildren().addAll(loadingLbl, dotsLbl);

        splashRoot.getChildren().addAll(iconWrapper, titleLbl, tagRow, progressTrack, pctLbl, statusRow);

        // 覆盖层：前景内容放在粒子背景上
        StackPane overlayRoot = new StackPane(particlePane, splashRoot);
        overlayRoot.setStyle("-fx-background-radius: 16;");

        Scene splashScene = new Scene(overlayRoot, 600, 300);
        splashScene.setFill(Color.TRANSPARENT);
        splashStage.setScene(splashScene);
        splashStage.show();

        /* ────────── 进度动画线程 ────────── */
        final int PROGRESS_WIDTH = 260;
        new Thread(() -> {
            // 阶段1: 平滑加载 0→85%
            for (int i = 0; i <= 85; i += 2) {
                final int p = i;
                final String msg;
                if (p < 20) msg = "正在加载配置";
                else if (p < 45) msg = "正在连接数据源";
                else if (p < 70) msg = "正在初始化 Spring 容器";
                else msg = "正在装配业务组件";
                Platform.runLater(() -> {
                    progressFill.setWidth(PROGRESS_WIDTH * p / 100.0);
                    pctLbl.setText(p + "%");
                    loadingLbl.setText(msg);
                });
                try { Thread.sleep(60 + (int)(Math.random() * 50)); }
                catch (InterruptedException ignored) { }
            }

            // 阶段2: 等待 Spring 就绪（85→95% 抖动）
            while (SpringContextHolder.getApplicationContext() == null) {
                final int pct = Math.min(95, 85 + (int)(Math.random() * 8));
                Platform.runLater(() -> {
                    progressFill.setWidth(PROGRESS_WIDTH * pct / 100.0);
                    pctLbl.setText(pct + "%");
                    loadingLbl.setText("正在初始化服务组件");
                });
                try { Thread.sleep(300); } catch (InterruptedException ignored) { }
            }

            // 阶段3: 收尾 95→100%
            for (int i = 95; i <= 100; i++) {
                final int p = i;
                final String msg = (i < 100) ? "即将完成" : "启动完成 ✓";
                Platform.runLater(() -> {
                    progressFill.setWidth(PROGRESS_WIDTH * p / 100.0);
                    pctLbl.setText(p + "%");
                    loadingLbl.setText(msg);
                });
                try { Thread.sleep(50); } catch (InterruptedException ignored) { }
            }

            Platform.runLater(() -> {
                dotsAnim.stop();

                // 淡出 Splash
                FadeTransition fadeOut = new FadeTransition(Duration.millis(350), overlayRoot);
                fadeOut.setFromValue(1.0);
                fadeOut.setToValue(0.0);
                fadeOut.setOnFinished(ev -> {
                    splashStage.hide();

                    // ===== Phase 2: 主界面 =====
                    primaryStage.setTitle("仓储WCS调度系统");
                    primaryStage.setMinWidth(1100);
                    primaryStage.setMinHeight(700);
                    initServicesFromSpring();
                    SplitPane root = null;
                    try {
                        root = buildUI();
                    } catch (UnsupportedEncodingException e) {
                        e.printStackTrace();
                    }

                    taskMonitorPanel.refresh();
                    startRefreshThread();

                    dispatchExecutor = Executors.newFixedThreadPool(
                            Math.max(4, Runtime.getRuntime().availableProcessors() * 2),
                            r -> { Thread t = new Thread(r, "task-dispatch"); t.setDaemon(true); return t; });

                    Scene scene = new Scene(root, 1500, 920);
                    scene.getStylesheets().add(getClass().getResource("style.css").toExternalForm());
                    primaryStage.setScene(scene);
                    primaryStage.setOnCloseRequest(e -> {
                        e.consume();
                        primaryStage.setIconified(true);
                    });
                    primaryStage.show();
                    primaryStage.getIcons().add(createAppIcon());

                    this.primaryStage = primaryStage;
                    Platform.setImplicitExit(false);
                    setupSystemTray();
                });
                fadeOut.play();
            });
        }, "splash-loader").start();
    }

    // ==================== 从 Spring 获取 Bean ====================

    private void initServicesFromSpring() {
        positionService = SpringContextHolder.getBean(PositionService.class);
        taskPlanStore = SpringContextHolder.getBean(TaskPlanStore.class);
        agvTaskQueue = SpringContextHolder.getBean(AgvTaskQueue.class);
        stepExecutor = SpringContextHolder.getBean(StepExecutor.class);
        taskOrchestrator = SpringContextHolder.getBean(TaskOrchestrator.class);
        autoReplenishScheduler = SpringContextHolder.getBean(AutoReplenishScheduler.class);
        agvFleetConfig = SpringContextHolder.getBean(AgvFleetConfig.class);

        // 蓄单池服务（安全获取，未启用时保持 null）
        try { orderPoolService = SpringContextHolder.getBean(OrderPoolService.class); } catch (Exception ignored) {}
        try { accumulationTimer = SpringContextHolder.getBean(AccumulationTimer.class); } catch (Exception ignored) {}
        try { activeChannelManager = SpringContextHolder.getBean(ActiveChannelManager.class); } catch (Exception ignored) {}
        try { orderPoolOrchestrator = SpringContextHolder.getBean(OrderPoolOrchestrator.class); } catch (Exception ignored) {}
        wmsTaskService = SpringContextHolder.getBean(WmsTaskService.class);
        try { sceneConfigService = SpringContextHolder.getBean(SceneConfigService.class); } catch (Exception ignored) {}
    }

    // ==================== 构建 UI ====================

    private SplitPane buildUI() throws UnsupportedEncodingException {
        // === 左侧：库位管理 ===
        ZoneTypeConfigService zoneTypeConfigService = null;
        try { zoneTypeConfigService = SpringContextHolder.getBean(ZoneTypeConfigService.class); } catch (Exception ignored) {}
        AisleDockConfigService aisleDockConfigService = null;
        try { aisleDockConfigService = SpringContextHolder.getBean(AisleDockConfigService.class); } catch (Exception ignored) {}
        positionManagePanel = new PositionManagePanel(positionService, zoneTypeConfigService, aisleDockConfigService, () -> {});
        VBox leftPanel = new VBox(3);
        leftPanel.setStyle("-fx-background-color: #0b0e17;");
        leftPanel.getChildren().add(positionManagePanel.getPane());
        VBox.setVgrow(positionManagePanel.getPane(), Priority.ALWAYS);

        // === 右侧：任务模块 ===
        VBox rightPanel = new VBox(5);
        rightPanel.setPadding(new javafx.geometry.Insets(5));
        rightPanel.setStyle("-fx-background-color: #0b0e17;");

        wmsTaskPanel = new WmsTaskPanel(this::onBatchDispatch);
        // 在 WMS 任务下发标题栏右侧插入查询链接
        HBox wmsTitleBar = wmsTaskPanel.getTitleBar();
        wmsTitleBar.getChildren().addAll(
                makeConfigLink(),
                makeQueryLink("任务历史", this::showTaskHistoryPopup),
                makeQueryLink("接口日志", this::showApiLogPopup),
                makeQueryLink("WMS反馈", this::showWmsCallbackPopup),
                makeQueryLink("蓄单池", this::showOrderPoolPopup)
        );
        taskMonitorPanel = new TaskMonitorPanel(taskPlanStore, stepExecutor,
                positionService, agvTaskQueue, wmsTaskService);
        taskHistoryPanel = new TaskHistoryPanel();
        apiLogPanel = new ApiLogPanel();
        wmsCallbackPanel = new WmsCallbackPanel();
        controlPanel = new ControlPanel(this::confirmShutdown, autoReplenishScheduler, agvFleetConfig);

        // 注册场景同步回调：Web 端切换场景后，JavaFX 面板自动刷新补空架等状态
        if (sceneConfigService != null) {
            sceneConfigService.setOnSyncCallback(() ->
                    Platform.runLater(() -> controlPanel.refreshReplenishToggle()));
        }

        // 蓄单池面板（作为弹窗使用，不在主界面嵌入）
        // 初始化放在 showOrderPoolPopup() 中懒加载

        // 蓄单池 Mini 面板（嵌入 WMS 任务下发面板下方，只读展示）
        miniOrderPoolPanel = new MiniOrderPoolPanel(orderPoolService, accumulationTimer);

        // WmsTaskPanel 与 MiniOrderPoolPanel 上下堆叠，与 TaskMonitorPanel 左右并排
        VBox wmsColumn = new VBox(3);
        wmsColumn.setPrefWidth(420);
        wmsColumn.getChildren().addAll(wmsTaskPanel.getPane(), miniOrderPoolPanel.getPane());
        VBox.setVgrow(miniOrderPoolPanel.getPane(), Priority.ALWAYS);

        HBox topRow = new HBox(5);
        HBox.setHgrow(taskMonitorPanel.getPane(), Priority.ALWAYS);
        topRow.getChildren().addAll(wmsColumn, taskMonitorPanel.getPane());

        rightPanel.getChildren().addAll(topRow, controlPanel.getPane());
        VBox.setVgrow(topRow, Priority.ALWAYS);

        SplitPane root = new SplitPane(leftPanel, rightPanel);
        root.setDividerPosition(0, DEFAULT_DIVIDER_POSITION);
        root.setStyle("-fx-background-color: #0b0e17; -fx-box-border: transparent;");

        // 双击分割线：左键还原默认比例，右键最大化库位网络
        root.skinProperty().addListener((obs, oldSkin, newSkin) -> {
            if (newSkin != null) {
                javafx.application.Platform.runLater(() -> {
                    for (javafx.scene.Node divider : root.lookupAll(".split-pane-divider")) {
                        divider.setOnMouseClicked(e -> {
                            if (e.getClickCount() == 2) {
                                if (e.getButton() == MouseButton.PRIMARY) {
                                    // 左键双击 → 最大化库位网络（左侧面板）
                                    root.setDividerPosition(0, MAX_DIVIDER_POSITION);
                                } else if (e.getButton() == MouseButton.SECONDARY) {
                                    // 右键双击 → 还原默认比例
                                    root.setDividerPosition(0, DEFAULT_DIVIDER_POSITION);
                                }
                            }
                        });
                    }
                });
            }
        });

        mainSplitPane = root;
        return root;
    }

    // ==================== 查询弹窗 ====================

    /** 配置页面链接 */
    private Label makeConfigLink() {
        Label lbl = new Label("系统配置");
        lbl.setStyle("-fx-text-fill: #475569; -fx-font-size: 11px; -fx-cursor: hand;");
        lbl.setOnMouseEntered(e -> lbl.setStyle(
                "-fx-text-fill: #38bdf8; -fx-font-size: 11px; -fx-cursor: hand; -fx-underline: true;"));
        lbl.setOnMouseExited(e -> lbl.setStyle(
                "-fx-text-fill: #475569; -fx-font-size: 11px; -fx-cursor: hand;"));
        lbl.setOnMouseClicked(e -> openConfigPage());
        return lbl;
    }

    /** 打开配置页面 http://localhost:12000 */
    private void openConfigPage() {
        try {
            java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
            if (desktop.isSupported(java.awt.Desktop.Action.BROWSE)) {
                desktop.browse(new java.net.URI("http://localhost:12000"));
                return;
            }
        } catch (Exception ignored) {
            // 不支持 Desktop API 时降级到命令行
        }
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) {
                Runtime.getRuntime().exec(new String[]{"cmd", "/c", "start", "", "http://localhost:12000"});
            } else if (os.contains("mac")) {
                Runtime.getRuntime().exec(new String[]{"open", "http://localhost:12000"});
            } else {
                Runtime.getRuntime().exec(new String[]{"xdg-open", "http://localhost:12000"});
            }
        } catch (Exception ex) {
            DialogUtil.warn(null, "打开失败",
                    "无法打开配置页面，请手动访问 http://localhost:12000\n" + ex.getClass().getName());
        }
    }

    /** 创建一个暗色小链接 Label */
    private Label makeQueryLink(String text, Runnable onClick) {
        Label lbl = new Label(text);
        lbl.setStyle("-fx-text-fill: #475569; -fx-font-size: 11px; -fx-cursor: hand;");
        lbl.setOnMouseEntered(e -> lbl.setStyle(
                "-fx-text-fill: #38bdf8; -fx-font-size: 11px; -fx-cursor: hand; -fx-underline: true;"));
        lbl.setOnMouseExited(e -> lbl.setStyle(
                "-fx-text-fill: #475569; -fx-font-size: 11px; -fx-cursor: hand;"));
        lbl.setOnMouseClicked(e -> onClick.run());
        return lbl;
    }

    private void showTaskHistoryPopup() {
        if (taskHistoryPopup == null) {
            taskHistoryPopup = new Stage();
            taskHistoryPopup.setTitle("任务历史查询");
            taskHistoryPopup.getIcons().add(createAppIcon());
            taskHistoryPanel.setPopupMode();
            Scene scene = new Scene(taskHistoryPanel.getPane(), 1110, 740);
            scene.getStylesheets().add(getClass().getResource("style.css").toExternalForm());
            taskHistoryPopup.setScene(scene);
            taskHistoryPopup.setOnCloseRequest(e -> { /* just hide, don't dispose */ });
        }
        taskHistoryPopup.show();
        taskHistoryPopup.toFront();
    }

    private void showApiLogPopup() {
        if (apiLogPopup == null) {
            apiLogPopup = new Stage();
            apiLogPopup.setTitle("接口调用日志");
            apiLogPopup.getIcons().add(createAppIcon());
            apiLogPanel.setPopupMode();
            Scene scene = new Scene(apiLogPanel.getPane(), 1110, 740);
            scene.getStylesheets().add(getClass().getResource("style.css").toExternalForm());
            apiLogPopup.setScene(scene);
            apiLogPopup.setOnCloseRequest(e -> { /* just hide, don't dispose */ });
        }
        apiLogPopup.show();
        apiLogPopup.toFront();
    }

    private void showWmsCallbackPopup() {
        if (wmsCallbackPopup == null) {
            wmsCallbackPopup = new Stage();
            wmsCallbackPopup.setTitle("WMS 回调记录");
            wmsCallbackPopup.getIcons().add(createAppIcon());
            wmsCallbackPanel.setPopupMode();
            Scene scene = new Scene(wmsCallbackPanel.getPane(), 1110, 740);
            scene.getStylesheets().add(getClass().getResource("style.css").toExternalForm());
            wmsCallbackPopup.setScene(scene);
            wmsCallbackPopup.setOnCloseRequest(e -> { /* just hide, don't dispose */ });
        }
        wmsCallbackPopup.show();
        wmsCallbackPopup.toFront();
    }

    // ==================== 蓄单池弹窗 ====================

    private void showOrderPoolPopup() {
        if (orderPoolPopup == null) {
            orderPoolPanel = new OrderPoolPanel(orderPoolService, accumulationTimer,
                    activeChannelManager, orderPoolOrchestrator);
            orderPoolPanel.setPopupMode();

            orderPoolPopup = new Stage();
            orderPoolPopup.setTitle("蓄单池监控");
            orderPoolPopup.getIcons().add(createAppIcon());
            Scene scene = new Scene(orderPoolPanel.getPane(), 1110, 780);
            scene.getStylesheets().add(getClass().getResource("style.css").toExternalForm());
            orderPoolPopup.setScene(scene);
            orderPoolPopup.setOnCloseRequest(e -> { /* just hide, don't dispose */ });
        }
        orderPoolPopup.show();
        orderPoolPopup.toFront();
        orderPoolPanel.refresh();  // 打开时立即刷新一次
    }

    // ==================== 定时刷新 ====================

    private void startRefreshThread() {
        refreshThread = new Thread(() -> {
            while (running) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    break;
                }
                if (running) {
                    Platform.runLater(this::refreshAll);
                }
            }
        }, "ui-refresh");
        refreshThread.setDaemon(true);
        refreshThread.start();
    }

    private void refreshAll() {
        if (!running) return; // 关闭中，拒绝刷新
        taskMonitorPanel.refresh();
        controlPanel.refresh(agvTaskQueue, running);
        // 蓄单池面板刷新（仅弹窗显示时）
        if (orderPoolPanel != null && orderPoolPopup != null && orderPoolPopup.isShowing()) {
            orderPoolPanel.refresh();
        }
        // 蓄单池 Mini 面板始终刷新
        if (miniOrderPoolPanel != null) {
            miniOrderPoolPanel.refresh();
        }
    }

    // ==================== 业务操作回调 ====================

    /**
     * 批量下发 WMS 任务
     */
    private void onBatchDispatch(List<WmsTaskPanel.PendingTask> tasks) {
        if (tasks == null || tasks.isEmpty()) return;

        // 蓄单池是否启用（同时满足 Bean 存在 + 编排器开关 + 场景配置开关）
        boolean orderPoolEnabled = orderPoolOrchestrator != null
                && orderPoolOrchestrator.isEnabled()
                && orderPoolService != null
                && sceneConfigService != null
                && sceneConfigService.getActiveScene() != null
                && sceneConfigService.getActiveScene().isOrderPoolEnabled();

        // 每个任务在独立线程中处理
        for (WmsTaskPanel.PendingTask pt : tasks) {
            String taskType = pt.taskType;
            String taskNo = pt.taskNo;
            String fromCode = pt.fromCode;
            String toCode = pt.toCode;

            dispatchExecutor.submit(() -> {
                try {
                    // ===== 位置状态校验 =====
                    validateTaskPositions(taskType, taskNo, fromCode, toCode);

                    // ===== 出库任务目标由系统分配 =====
                    String effectiveToCode = "出库".equals(taskType) ? null : toCode;

                    // ===== 蓄单池模式：仅入库/出库入池，移库直接编排 =====
                    boolean shouldPool = orderPoolEnabled
                            && ("入库".equals(taskType) || "出库".equals(taskType));

                    if (shouldPool) {
                        String storageAisleCode = null;
                        if ("入库".equals(taskType)) {
                            storageAisleCode = positionService.getAisleCode(effectiveToCode);
                        } else if ("移库".equals(taskType)) {
                            storageAisleCode = positionService.getAisleCode(fromCode);
                        } else {
                            // 出库：以源存储位（fromCode）所属巷道为准
                            storageAisleCode = positionService.getAisleCode(fromCode);
                            // ★ 预分配出库缓存区目标位置（与 WMS 接口保持一致）
                            effectiveToCode = taskOrchestrator.preAllocateOutboundBuffer(fromCode, taskNo);
                            if (effectiveToCode == null) {
                                // 腾位兜底：出库缓存区无 FREE，生成腾位 MOVE 任务
                                if (tryVacateFromUI(taskNo)) {
                                    Platform.runLater(() -> wmsTaskPanel.showError("任务 [" + taskNo + "] 发起失败: 出库缓存区已满，已下发腾位任务清理缓存位，请稍后重试"));
                                    return;
                                }
                                System.err.println("[GUI] 出库任务预分配目标位置失败: 无可用 OUTBOUND_BUFFER 位置 (taskNo=" + taskNo + ")");
                                Platform.runLater(() -> wmsTaskPanel.showError("任务 [" + taskNo + "] 预分配失败: 无可用出库缓存区位置"));
                                return;
                            }
                        }

                        if (storageAisleCode == null) {
                            System.err.println("[GUI] 无法获取任务所属巷道，直接编排: " + taskNo);
                        } else {
                            String pooledType;
                            if ("入库".equals(taskType)) pooledType = "INBOUND";
                            else if ("出库".equals(taskType)) pooledType = "OUTBOUND";
                            else pooledType = "MOVE";
                            PooledOrder order = new PooledOrder(
                                    taskNo, pooledType, fromCode, effectiveToCode,
                                    storageAisleCode, 99); // 默认优先级 99
                            if (orderPoolService.addOrder(order)) {
                                System.out.println("[GUI] 任务已入蓄单池: " + taskNo
                                        + " (" + taskType + ", toCode=" + effectiveToCode + ", 巷道: " + storageAisleCode + ")");
                                return; // 入池成功，等待蓄单池倒计时结束后编排
                            } else {
                                // 入池失败，释放已预分配的目标位置
                                if ("出库".equals(taskType) && effectiveToCode != null) {
                                    positionService.rollbackPositionsByTaskNo(taskNo);
                                }
                                System.err.println("[GUI] 蓄单池入池失败（可能重复），直接编排: " + taskNo);
                            }
                        }
                    }

                    // ===== 非蓄单池模式或入池失败：直接编排 =====
                    TaskPlan plan = null;
                    switch (taskType) {
                        case "入库":
                            plan = taskOrchestrator.buildInboundPlan(taskNo, fromCode, effectiveToCode);
                            break;
                        case "出库":
                            plan = taskOrchestrator.buildOutboundPlan(taskNo, fromCode, null);
                            if (plan == null) {
                                // 腾位兜底：出库缓存区无 FREE，生成腾位 MOVE 任务
                                if (tryVacateFromUI(taskNo)) {
                                    Platform.runLater(() -> wmsTaskPanel.showError("任务 [" + taskNo + "] 发起失败: 出库缓存区已满，已下发腾位任务清理缓存位，请稍后重试"));
                                    return;
                                }
                            }
                            break;
                        case "移库":
                            plan = taskOrchestrator.buildMovePlan(taskNo, fromCode, effectiveToCode);
                            break;
                    }

                    if (plan == null) {
                        String failSummary = taskOrchestrator.getLastFailureSummary();
                        System.err.println("[GUI] 任务编排失败: " + taskNo + " - " + failSummary);
                        Platform.runLater(() -> wmsTaskPanel.showError("任务 [" + taskNo + "] 编排失败: " + failSummary));
                        return;
                    }

                    if (!taskPlanStore.savePlan(plan)) {
                        System.err.println("[GUI] 任务持久化失败: " + taskNo);
                        return;
                    }

                    // 提交第一步到 AGV 队列
                    try {
                        TaskStep firstStep = plan.getAllSteps().get(0);
                        agvTaskQueue.submit(firstStep.getStepType(), firstStep);
                    } catch (Exception e) {
                        System.err.println("[GUI] 提交AGV队列失败，回滚任务: " + taskNo);
                        taskPlanStore.cancelPlan(taskNo);
                        positionService.rollbackPositionsByTaskNo(taskNo);
                        return;
                    }

                    System.out.println("[GUI] 任务已下发: " + taskNo + " (" + plan.getTaskType() + ", "
                            + plan.getTotalSteps() + "步)");

                } catch (Exception e) {
                    System.err.println("[GUI] 下发任务异常: " + e.getMessage());
                    e.printStackTrace();
                    // 场景不匹配等业务异常，反馈到 GUI 面板
                    String errorMsg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                    Platform.runLater(() -> wmsTaskPanel.showError("任务 [" + taskNo + "] 下发失败: " + errorMsg));
                }
            });
        }
    }

    /**
     * 出库缓存区无 FREE 时的腾位兜底（UI 路径），与 WmsTaskService 保持一致：
     * 生成独立的 MOVE 腾位任务，将 OUTBOUND_BUFFER 的 HAS_RACK 搬去 DOCK FREE。
     *
     * @param originalTaskNo 原出库任务号
     * @return true 表示腾位已下发（本次出库跳过），false 表示走原有错误路径
     */
    private boolean tryVacateFromUI(String originalTaskNo) {
        String vacateTaskNo = "VAC-UI-" + VACATE_SEQ.incrementAndGet();

        if (taskPlanStore.exists(vacateTaskNo)) {
            System.err.println("[GUI][腾位] 任务号冲突，跳过: " + vacateTaskNo);
            return false;
        }

        TaskPlan plan = taskOrchestrator.tryVacateOutboundBuffer(vacateTaskNo);
        if (plan == null) {
            System.err.println("[GUI][腾位] 腾位任务生成失败，原出库任务=" + originalTaskNo);
            return false;
        }

        if (!taskPlanStore.savePlan(plan)) {
            System.err.println("[GUI][腾位] 腾位任务持久化失败: " + vacateTaskNo);
            return false;
        }

        try {
            TaskStep firstStep = plan.getAllSteps().get(0);
            agvTaskQueue.submit(firstStep.getStepType(), firstStep);
        } catch (Exception e) {
            System.err.println("[GUI][腾位] 提交AGV队列失败，回滚: " + vacateTaskNo);
            taskPlanStore.cancelPlan(vacateTaskNo);
            positionService.rollbackPositionsByTaskNo(vacateTaskNo);
            return false;
        }

        System.out.println("[GUI][腾位] 出库缓存区已满，已下发腾位任务: " + vacateTaskNo
                + "，原出库任务=" + originalTaskNo);
        return true;
    }

    /**
     * 校验任务位置状态（与 WMS 接口保持一致的校验规则）
     */
    private void validateTaskPositions(String taskType, String taskNo,
                                       String fromCode, String toCode) {
        switch (taskType) {
            case "入库": {
                // 重复校验
                if (taskPlanStore.exists(taskNo)) {
                    throw new RuntimeException("任务号重复，已存在执行中: " + taskNo);
                }
                // 源位置：入库缓存区 + 有货
                Position fromPos = positionService.getPosition(fromCode);
                if (fromPos == null) {
                    throw new RuntimeException("入库源位置不存在: " + fromCode);
                }
                if (fromPos.getZoneType() != ZoneType.INBOUND_BUFFER
                        && fromPos.getZoneType() != ZoneType.OUTBOUND_BUFFER
                        && fromPos.getZoneType() != ZoneType.OUTBOUND_RACK_BUFFER) {
                    throw new RuntimeException(String.format(
                            "入库源位置区域错误: %s (所属区域=%s, 期望=%s / %s / %s)",
                            fromCode, fromPos.getZoneType().getCode(),
                            ZoneType.INBOUND_BUFFER.getCode(), ZoneType.OUTBOUND_BUFFER.getCode(), ZoneType.OUTBOUND_RACK_BUFFER.getCode()));
                }
                if (fromPos.getState() != PositionState.HAS_RACK_GOODS) {
                    throw new RuntimeException(String.format(
                            "入库源位置状态不满足: %s (当前=%s, 期望=%s)",
                            fromCode, fromPos.getState().getDesc(), PositionState.HAS_RACK_GOODS.getDesc()));
                }
                // 目标位置：存储区 + 空闲
                Position toPos = positionService.getPosition(toCode);
                if (toPos == null) {
                    throw new RuntimeException("入库目标位置不存在: " + toCode);
                }
                if (toPos.getZoneType() != ZoneType.STORAGE) {
                    throw new RuntimeException(String.format(
                            "入库目标位置区域错误: %s (所属区域=%s, 期望=%s)",
                            toCode, toPos.getZoneType().getCode(), ZoneType.STORAGE.getCode()));
                }
                if (toPos.getState() != PositionState.FREE) {
                    throw new RuntimeException(String.format(
                            "入库目标位置状态不满足: %s (当前=%s, 期望=%s)",
                            toCode, toPos.getState().getDesc(), PositionState.FREE.getDesc()));
                }
                return;
            }
            case "出库": {
                // 重复校验
                if (taskPlanStore.exists(taskNo)) {
                    throw new RuntimeException("任务号重复，已存在执行中: " + taskNo);
                }
                // 源位置：存储区 + 有货
                Position fromPos = positionService.getPosition(fromCode);
                if (fromPos == null) {
                    throw new RuntimeException("出库源位置不存在: " + fromCode);
                }
                if (fromPos.getZoneType() != ZoneType.STORAGE) {
                    throw new RuntimeException(String.format(
                            "出库源位置区域错误: %s (所属区域=%s, 期望=%s)",
                            fromCode, fromPos.getZoneType().getCode(), ZoneType.STORAGE.getCode()));
                }
                if (fromPos.getState() != PositionState.HAS_RACK_GOODS) {
                    throw new RuntimeException(String.format(
                            "出库源位置状态不满足: %s (当前=%s, 期望=%s)",
                            fromCode, fromPos.getState().getDesc(), PositionState.HAS_RACK_GOODS.getDesc()));
                }
                return;
            }
            case "移库": {
                // 重复校验
                if (taskPlanStore.exists(taskNo)) {
                    throw new RuntimeException("任务号重复，已存在执行中: " + taskNo);
                }
                // 源位置：存储区 + 有货
                Position fromPos = positionService.getPosition(fromCode);
                if (fromPos == null) {
                    throw new RuntimeException("移库源位置不存在: " + fromCode);
                }
                if (fromPos.getZoneType() != ZoneType.STORAGE) {
                    throw new RuntimeException(String.format(
                            "移库源位置区域错误: %s (所属区域=%s, 期望=%s)",
                            fromCode, fromPos.getZoneType().getCode(), ZoneType.STORAGE.getCode()));
                }
                if (fromPos.getState() != PositionState.HAS_RACK_GOODS) {
                    throw new RuntimeException(String.format(
                            "移库源位置状态不满足: %s (当前=%s, 期望=%s)",
                            fromCode, fromPos.getState().getDesc(), PositionState.HAS_RACK_GOODS.getDesc()));
                }
                // 目标位置：存储区 + 空闲
                Position toPos = positionService.getPosition(toCode);
                if (toPos == null) {
                    throw new RuntimeException("移库目标位置不存在: " + toCode);
                }
                if (toPos.getZoneType() != ZoneType.STORAGE) {
                    throw new RuntimeException(String.format(
                            "移库目标位置区域错误: %s (所属区域=%s, 期望=%s)",
                            toCode, toPos.getZoneType().getCode(), ZoneType.STORAGE.getCode()));
                }
                if (toPos.getState() != PositionState.FREE) {
                    throw new RuntimeException(String.format(
                            "移库目标位置状态不满足: %s (当前=%s, 期望=%s)",
                            toCode, toPos.getState().getDesc(), PositionState.FREE.getDesc()));
                }
                return;
            }
            default:
                break;
        }
    }

    private void onShutdown() {
        running = false;
        if (refreshThread != null) refreshThread.interrupt();
        shutdownDispatchExecutor();
        System.out.println("[GUI] 系统已关闭");
    }

    /**
     * 退出确认弹窗，确认后才真正关闭。
     */
    private void confirmShutdown() {
        boolean ok = DialogUtil.confirmDanger(
                primaryStage,
                "确认退出",
                "确定要退出系统吗？\n退出后 AGV 任务调度将停止，未完成任务将在下次启动时恢复。");
        if (ok) {
            shutdown();
        }
    }

    private void shutdown() {
        // 防重入：多次点击"退出"只执行一次
        if (!shutdownGuard.compareAndSet(false, true)) {
            return;
        }
        System.out.println("[GUI] 正在关闭系统...");

        // 1. 先停止后台刷新线程，防止产生新的 Platform.runLater 提交
        running = false;
        if (refreshThread != null) {
            refreshThread.interrupt();
            try {
                refreshThread.join(2000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        shutdownDispatchExecutor();

        // 2. 移除系统托盘图标
        if (trayIcon != null) {
            SystemTray.getSystemTray().remove(trayIcon);
        }

        // 3. 最后退出 JavaFX（此时所有后台线程已停止，不会有新的 runLater 提交）
        Platform.exit();

        // 4. 关闭 Spring 容器
        SpringContextHolder.close();
    }

    private void shutdownDispatchExecutor() {
        if (dispatchExecutor == null || dispatchExecutor.isShutdown()) return;
        dispatchExecutor.shutdown();
        try {
            if (!dispatchExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                dispatchExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            dispatchExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 绘制应用图标：俯视视角的 AGV 仓库小车（32x32）
     * 用 WritableImage + PixelWriter 逐像素绘制
     */
    private Image createAppIcon() {
        int s = 32;
        WritableImage img = new WritableImage(s, s);
        PixelWriter pw = img.getPixelWriter();

        // ---- 颜色定义 ----
        int BG        = 0xFF1a1a2e;  // 深蓝灰底
        int BORDER    = 0xFF00d4ff;  // 边框 / AGV 主色（青）
        int SHELF     = 0xFF3d3d5c;  // 货架暗色
        int SHELF_BAR = 0xFF4a4a6a;  // 横梁亮色
        int AGV_TOP   = 0xFF66e8ff;  // AGV 顶部高光
        int WHEEL_OUT = 0xFF0d0d1a;  // 轮子外圈
        int WHEEL_IN  = 0xFF2a2a4a;  // 轮子内圈

        // ---- 辅助：画实心圆角矩形（像素级） ----
        // 通过填充矩形 + 修剪四角来实现

        // ---- 逐像素绘制 ----
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {

                // 1. 圆角裁剪：四角透明
                int r = 5; // 圆角半径
                int cornerDist = 0;
                if (x < r && y < r)           cornerDist = dist(x, y, r, r);
                else if (x >= s - r && y < r) cornerDist = dist(x, y, s - 1 - r, r);
                else if (x < r && y >= s - r) cornerDist = dist(x, y, r, s - 1 - r);
                else if (x >= s - r && y >= s - r) cornerDist = dist(x, y, s - 1 - r, s - 1 - r);

                if (cornerDist > r) {
                    pw.setArgb(x, y, 0x00000000); // 透明
                    continue;
                }

                // 2. 边框（2px 粗）
                int border = 2;
                if (x < border || x >= s - border || y < border || y >= s - border) {
                    pw.setArgb(x, y, BORDER);
                    continue;
                }

                // 3. 货架竖条（3列，中间区域）
                boolean onShelf = false;
                int[] shelfX = {6, 14, 22};
                for (int sx : shelfX) {
                    if (x >= sx && x <= sx + 3 && y >= 5 && y <= 20) {
                        onShelf = true;
                        break;
                    }
                }
                if (onShelf) {
                    pw.setArgb(x, y, SHELF);
                    continue;
                }

                // 4. 货架横梁
                if (y == 8 || y == 13 || y == 18) {
                    if (x >= 5 && x <= 28) {
                        pw.setArgb(x, y, SHELF_BAR);
                        continue;
                    }
                }

                // 5. AGV 车身（底部，圆角矩形）
                if (x >= 4 && x <= 27 && y >= 22 && y <= 29) {
                    int agvCorner = 0;
                    int ar = 3;
                    if (x < 4 + ar && y < 22 + ar)           agvCorner = dist(x, y, 4 + ar, 22 + ar);
                    else if (x > 27 - ar && y < 22 + ar)     agvCorner = dist(x, y, 27 - ar, 22 + ar);
                    else if (x < 4 + ar && y > 29 - ar)      agvCorner = dist(x, y, 4 + ar, 29 - ar);
                    else if (x > 27 - ar && y > 29 - ar)     agvCorner = dist(x, y, 27 - ar, 29 - ar);

                    if (agvCorner <= ar) {
                        // AGV 顶部高光条
                        if (y >= 23 && y <= 25 && x >= 6 && x <= 25) {
                            pw.setArgb(x, y, AGV_TOP);
                        } else {
                            pw.setArgb(x, y, BORDER);
                        }
                        continue;
                    }
                }

                // 6. 车轮
                boolean onWheel = false;
                int[][] wheelCenters = {{7, 21}, {25, 21}, {7, 30}, {25, 30}};
                for (int[] wc : wheelCenters) {
                    int d = dist(x, y, wc[0], wc[1]);
                    if (d <= 2) { // 外圈半径2
                        onWheel = true;
                        if (d <= 1) {
                            pw.setArgb(x, y, WHEEL_IN); // 内圈
                        } else {
                            pw.setArgb(x, y, WHEEL_OUT); // 外圈
                        }
                        break;
                    }
                }
                if (onWheel) continue;

                // 7. 默认背景
                pw.setArgb(x, y, BG);
            }
        }

        return img;
    }

    /**
     * 设置系统托盘图标：单击恢复窗口，右键菜单退出。
     */
    private void setupSystemTray() {
        try {
            BufferedImage trayImage = createTrayIconImage();

            PopupMenu popup = new PopupMenu();
            MenuItem showItem = new MenuItem("显示窗口");
            showItem.addActionListener(e -> Platform.runLater(() -> {
                if (primaryStage != null) {
                    primaryStage.setIconified(false);
                    primaryStage.show();
                    primaryStage.toFront();
                }
            }));
            MenuItem exitItem = new MenuItem("退出系统");
            exitItem.addActionListener(e -> Platform.runLater(this::confirmShutdown));

            popup.add(showItem);
            popup.addSeparator();
            popup.add(exitItem);

            trayIcon = new TrayIcon(trayImage, "仓储WCS调度系统", popup);
            trayIcon.setImageAutoSize(true);
            // 左键单击托盘图标 → 恢复窗口
            trayIcon.addActionListener(e -> Platform.runLater(() -> {
                if (primaryStage != null) {
                    primaryStage.setIconified(false);
                    primaryStage.show();
                    primaryStage.toFront();
                }
            }));

            SystemTray.getSystemTray().add(trayIcon);
            System.out.println("[GUI] 系统托盘已就绪");
        } catch (Exception e) {
            System.out.println("[GUI] 系统托盘不可用（不影响使用，点X最小化后从任务栏恢复）");
        }
    }

    /**
     * 生成 16x16 的托盘图标（深蓝底 + 青色 AGV 轮廓）
     */
    private BufferedImage createTrayIconImage() {
        int s = 16;
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                java.awt.RenderingHints.VALUE_ANTIALIAS_ON);

        // 深蓝底圆角矩形
        g.setColor(new java.awt.Color(0x1a, 0x1a, 0x2e));
        g.fillRoundRect(0, 0, s, s, 4, 4);

        // AGV 主体（青色）
        g.setColor(new java.awt.Color(0x00, 0xd4, 0xff));
        g.fillRoundRect(2, 8, 12, 6, 2, 2);

        // 货架（灰色竖条）
        g.setColor(new java.awt.Color(0x3d, 0x3d, 0x5c));
        g.fillRect(4, 2, 2, 6);
        g.fillRect(10, 2, 2, 6);

        g.dispose();
        return img;
    }

    /** 两点距离（平方，用于圆形判断） */
    private static int dist(int x1, int y1, int x2, int y2) {
        int dx = x1 - x2, dy = y1 - y2;
        return dx * dx + dy * dy;
    }

    /** 绘制立体货架：框架、层板、货物块、顶部指示灯 */
    private void drawRack(Pane pane, double x, double y, double w, double h,
                          int cols, int rows, String[] goodsColors, long seed) {
        double frameStroke = 1.2;
        double shelfStroke = 0.7;
        double colStroke = 0.5;
        String frameColor = "#162544";
        String shelfColor = "#1a3350";
        double cellPad = 4; // 货物块与格子的边距

        // 外框
        Rectangle frame = new Rectangle(x, y, w, h);
        frame.setFill(Color.TRANSPARENT);
        frame.setStroke(Color.web(frameColor)); frame.setStrokeWidth(frameStroke);
        frame.setArcWidth(3); frame.setArcHeight(3);
        pane.getChildren().add(frame);

        // 层板横线
        double cellH = h / rows;
        for (int r = 0; r < rows; r++) {
            double ly = y + r * cellH;
            Line shelfLine = new Line(x, ly, x + w, ly);
            shelfLine.setStroke(Color.web(shelfColor)); shelfLine.setStrokeWidth(shelfStroke);
            pane.getChildren().add(shelfLine);
        }

        // 列竖线
        double cellW = w / cols;
        for (int c = 1; c < cols; c++) {
            Line colLine = new Line(x + c * cellW, y, x + c * cellW, y + h);
            colLine.setStroke(Color.web(frameColor)); colLine.setStrokeWidth(colStroke);
            pane.getChildren().add(colLine);
        }

        // 货物块（随机分布）
        java.util.Random rk = new java.util.Random(seed);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (rk.nextDouble() < 0.28) continue; // 28% 空格
                double gx = x + c * cellW + cellPad;
                double gy = y + r * cellH + cellPad;
                double gw = cellW - cellPad * 2;
                double gh = cellH - cellPad * 2;
                Rectangle goods = new Rectangle(gx, gy, gw, gh);
                goods.setArcWidth(2); goods.setArcHeight(2);
                String color = goodsColors[rk.nextInt(goodsColors.length)];
                goods.setFill(Color.web(color + "30"));
                goods.setStroke(Color.web(color + "88")); goods.setStrokeWidth(0.5);
                pane.getChildren().add(goods);
            }
        }

        // 顶部货架编号灯
        Circle rackLed = new Circle(x + w / 2, y - 6, 2.5);
        rackLed.setFill(Color.web("#38bdf8"));
        DropShadow rackGlow = new DropShadow();
        rackGlow.setColor(Color.web("#38bdf8")); rackGlow.setRadius(5);
        rackLed.setEffect(rackGlow);
        pane.getChildren().add(rackLed);
        Timeline ledBlink = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(rackLed.opacityProperty(), 1.0)),
            new KeyFrame(Duration.seconds(2.0 + Math.random() * 1.5),
                new KeyValue(rackLed.opacityProperty(), 0.15)));
        ledBlink.setAutoReverse(true); ledBlink.setCycleCount(Timeline.INDEFINITE);
        ledBlink.play();

        // 货架底部阴影
        Rectangle bottomShadow = new Rectangle(x + 2, y + h, w - 4, 3);
        bottomShadow.setArcWidth(2); bottomShadow.setArcHeight(2);
        bottomShadow.setFill(Color.web("#00000030"));
        pane.getChildren().add(bottomShadow);
    }
}
