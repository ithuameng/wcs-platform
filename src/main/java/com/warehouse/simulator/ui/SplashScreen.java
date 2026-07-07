package com.warehouse.simulator.ui;

import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.util.Random;

/**
 * 启动 Splash Screen — 从 GuiMain 拆分出来的独立启动画面。
 * <p>
 * 包含粒子背景、天车横梁、立体货架、AGV 图标、进度条动画。
 * 加载完成后通过回调进入主界面。
 */
public final class SplashScreen {

    private SplashScreen() {}

    /**
     * 显示启动画面，加载完成后执行回调。
     *
     * @param onComplete 启动画面淡出完成后执行的主界面初始化逻辑
     */
    public static void show(Runnable onComplete) {
        Stage splashStage = new Stage();
        splashStage.initStyle(StageStyle.TRANSPARENT);
        splashStage.setAlwaysOnTop(true);

        /* ────────── 粒子背景面板 ────────── */
        Pane particlePane = new Pane();
        particlePane.setPrefSize(600, 300);
        particlePane.setStyle("-fx-background-color: " + ThemeConstants.BG_SPLASH + "; -fx-background-radius: 16; "
                + "-fx-border-color: " + ThemeConstants.BORDER_DIM + "; -fx-border-width: 1; -fx-border-radius: 16;");

        Random rnd = new Random(42);
        for (int i = 0; i < 30; i++) {
            Circle p = new Circle(1.2, Color.web("#1e3a5f"));
            p.setCenterX(20 + rnd.nextDouble() * 560);
            p.setCenterY(20 + rnd.nextDouble() * 260);
            p.setOpacity(0.3 + rnd.nextDouble() * 0.5);
            particlePane.getChildren().add(p);
            Timeline pt = new Timeline(new KeyFrame(Duration.seconds(2 + rnd.nextDouble() * 3),
                    new KeyValue(p.centerYProperty(), p.getCenterY() - 8 - rnd.nextDouble() * 16),
                    new KeyValue(p.opacityProperty(), 0.05)));
            pt.setAutoReverse(true);
            pt.setCycleCount(Timeline.INDEFINITE);
            pt.play();
        }

        // ===== 仓库场景元素 =====
        buildCraneBeam(particlePane);
        buildFloorLine(particlePane);
        drawRack(particlePane, 12, 24, 72, 250, 3, 5,
                new String[]{"#4ade80", "#fbbf24", "#60a5fa", "#94a3b8"}, 42);
        drawRack(particlePane, 516, 24, 72, 250, 3, 5,
                new String[]{"#fbbf24", "#60a5fa", "#4ade80", "#94a3b8"}, 77);

        /* ────────── 前景内容层 ────────── */
        VBox splashRoot = new VBox(16);
        splashRoot.setAlignment(Pos.CENTER);
        splashRoot.setPadding(new Insets(26, 75, 20, 75));
        splashRoot.setPickOnBounds(false);

        Group agvIcon = buildAgvIcon();

        StackPane iconWrapper = new StackPane(agvIcon);
        iconWrapper.setPrefHeight(72);

        // —— 标题（呼吸发光） ——
        Label titleLbl = new Label("仓储WCS调度系统");
        titleLbl.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 22));
        titleLbl.setTextFill(Color.web("#e2e8f0"));
        DropShadow titleGlow = new DropShadow();
        titleGlow.setColor(Color.web(ThemeConstants.ACCENT_BLUE));
        titleGlow.setRadius(12);
        titleLbl.setEffect(titleGlow);
        Timeline breath = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(titleGlow.radiusProperty(), 12),
                        new KeyValue(titleGlow.spreadProperty(), 0.3)),
                new KeyFrame(Duration.seconds(1.6), new KeyValue(titleGlow.radiusProperty(), 22),
                        new KeyValue(titleGlow.spreadProperty(), 0.6))
        );
        breath.setAutoReverse(true);
        breath.setCycleCount(Timeline.INDEFINITE);
        breath.play();

        // —— 版本号 + 标签 ——
        HBox tagRow = new HBox(10);
        tagRow.setAlignment(Pos.CENTER);
        Label verTag = new Label("v1.0");
        verTag.setStyle("-fx-background-color: " + ThemeConstants.TAG_VERSION_BG
                + "; -fx-text-fill: " + ThemeConstants.TAG_VERSION_TEXT
                + "; -fx-font-size: 10px; -fx-padding: 2 8; -fx-background-radius: 10; -fx-font-weight: bold;");
        Label prodTag = new Label("DEV");
        prodTag.setStyle("-fx-background-color: " + ThemeConstants.TAG_DEV_BG
                + "; -fx-text-fill: " + ThemeConstants.TAG_DEV_TEXT
                + "; -fx-font-size: 9px; -fx-padding: 2 8; -fx-background-radius: 10; -fx-font-weight: bold;");
        tagRow.getChildren().addAll(verTag, prodTag);

        // —— 流光进度条 ——
        StackPane progressTrack = new StackPane();
        progressTrack.setPrefWidth(260);
        progressTrack.setPrefHeight(6);
        progressTrack.setMaxWidth(260);
        progressTrack.setMaxHeight(6);
        progressTrack.setStyle("-fx-background-color: " + ThemeConstants.BG_CARD_INNER + "; -fx-background-radius: 3;");

        Rectangle progressFill = new Rectangle(0, 6);
        progressFill.setArcWidth(6);
        progressFill.setArcHeight(6);
        Stop[] gStops = {new Stop(0, Color.web("#06b6d4")), new Stop(1, Color.web("#3b82f6"))};
        progressFill.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE, gStops));
        StackPane.setAlignment(progressFill, Pos.CENTER_LEFT);
        progressTrack.getChildren().add(progressFill);

        Label pctLbl = new Label("0%");
        pctLbl.setStyle("-fx-text-fill: " + ThemeConstants.TEXT_SECONDARY + "; -fx-font-size: 12px; -fx-font-weight: bold;");

        // —— 状态文本区 ——
        HBox statusRow = new HBox(6);
        statusRow.setAlignment(Pos.CENTER);
        Label loadingLbl = new Label("正在初始化");
        loadingLbl.setStyle("-fx-text-fill: " + ThemeConstants.TEXT_MUTED + "; -fx-font-size: 11px;");
        Label dotsLbl = new Label("");
        dotsLbl.setStyle("-fx-text-fill: " + ThemeConstants.ACCENT_BLUE + "; -fx-font-size: 11px; -fx-font-weight: bold;");
        dotsLbl.setPrefWidth(24);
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

        StackPane overlayRoot = new StackPane(particlePane, splashRoot);
        overlayRoot.setStyle("-fx-background-radius: 16;");

        Scene splashScene = new Scene(overlayRoot, 600, 300);
        splashScene.setFill(Color.TRANSPARENT);
        splashStage.setScene(splashScene);
        splashStage.show();

        /* ────────── 进度动画线程 ────────── */
        final int PROGRESS_WIDTH = 260;
        new Thread(() -> {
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
                try {
                    Thread.sleep(60 + (int) (Math.random() * 50));
                } catch (InterruptedException ignored) {
                }
            }

            while (true) {
                try {
                    Object ctx = com.warehouse.simulator.config.SpringContextHolder.getApplicationContext();
                    if (ctx != null) break;
                } catch (Exception ignored) {
                }
                final int pct = Math.min(95, 85 + (int) (Math.random() * 8));
                Platform.runLater(() -> {
                    progressFill.setWidth(PROGRESS_WIDTH * pct / 100.0);
                    pctLbl.setText(pct + "%");
                    loadingLbl.setText("正在初始化服务组件");
                });
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ignored) {
                }
            }

            for (int i = 95; i <= 100; i++) {
                final int p = i;
                final String msg = (i < 100) ? "即将完成" : "启动完成 ✓";
                Platform.runLater(() -> {
                    progressFill.setWidth(PROGRESS_WIDTH * p / 100.0);
                    pctLbl.setText(p + "%");
                    loadingLbl.setText(msg);
                });
                try {
                    Thread.sleep(50);
                } catch (InterruptedException ignored) {
                }
            }

            Platform.runLater(() -> {
                dotsAnim.stop();
                FadeTransition fadeOut = new FadeTransition(Duration.millis(350), overlayRoot);
                fadeOut.setFromValue(1.0);
                fadeOut.setToValue(0.0);
                fadeOut.setOnFinished(ev -> {
                    splashStage.hide();
                    onComplete.run();
                });
                fadeOut.play();
            });
        }, "splash-loader").start();
    }

    // ==================== 场景元素绘制 ====================

    private static void buildCraneBeam(Pane pane) {
        Rectangle craneBeam = new Rectangle(15, 12, 570, 2.5);
        craneBeam.setFill(Color.web("#162544"));
        craneBeam.setOpacity(0.7);
        pane.getChildren().add(craneBeam);

        for (double hx = 60; hx <= 540; hx += 100) {
            Line hanger = new Line(hx, 11, hx, 17);
            hanger.setStroke(Color.web("#162544"));
            hanger.setStrokeWidth(0.6);
            pane.getChildren().add(hanger);

            Circle sensorDot = new Circle(hx, 17, 1.8);
            sensorDot.setFill(Color.web(ThemeConstants.ACCENT_BLUE));
            sensorDot.setOpacity(0.5);
            pane.getChildren().add(sensorDot);

            Timeline sBreathe = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(sensorDot.opacityProperty(), 0.5)),
                    new KeyFrame(Duration.seconds(2.0 + Math.random() * 1.2),
                            new KeyValue(sensorDot.opacityProperty(), 0.08)));
            sBreathe.setAutoReverse(true);
            sBreathe.setCycleCount(Timeline.INDEFINITE);
            sBreathe.play();
        }
    }

    private static void buildFloorLine(Pane pane) {
        Line floorLine = new Line(12, 282, 588, 282);
        floorLine.setStroke(Color.web("#162544"));
        floorLine.setStrokeWidth(1);
        floorLine.setOpacity(0.6);
        pane.getChildren().add(floorLine);

        for (double dx = 16; dx < 588; dx += 18) {
            Line dash = new Line(dx, 282, dx + 8, 282);
            dash.setStroke(Color.web("#38bdf815"));
            dash.setStrokeWidth(2.2);
            pane.getChildren().add(dash);
        }
    }

    private static Group buildAgvIcon() {
        Group agvIcon = new Group();

        // --- 底盘地面阴影 ---
        Ellipse groundShadow = new Ellipse(0, 32, 72, 8);
        Stop[] shadowStops = {new Stop(0, Color.web("#38bdf830")), new Stop(1, Color.TRANSPARENT)};
        groundShadow.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.7, true, CycleMethod.NO_CYCLE, shadowStops));

        // --- 车身底盘 ---
        Rectangle chassis = new Rectangle(-68, -8, 136, 42);
        chassis.setArcWidth(14);
        chassis.setArcHeight(14);
        Stop[] chassisStops = {
                new Stop(0, Color.web("#1e2d4a")),
                new Stop(0.35, Color.web("#2a3f66")),
                new Stop(0.7, Color.web("#1a2840")),
                new Stop(1, Color.web("#0f1928"))};
        chassis.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, chassisStops));
        chassis.setStroke(Color.web("#4a7fb5"));
        chassis.setStrokeWidth(1.8);

        Line topEdge = new Line(-60, -7, 60, -7);
        topEdge.setStroke(Color.web("#5b9bd5"));
        topEdge.setStrokeWidth(0.8);
        topEdge.setOpacity(0.6);

        // --- 控制面板 ---
        Rectangle cabin = new Rectangle(-16, -2, 32, 30);
        cabin.setArcWidth(8);
        cabin.setArcHeight(8);
        Stop[] cabinStops = {
                new Stop(0, Color.web("#0a1220")),
                new Stop(1, Color.web("#111d33"))};
        cabin.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, cabinStops));
        cabin.setStroke(Color.web("#305f8a"));
        cabin.setStrokeWidth(1);

        Rectangle windshield = new Rectangle(-12, 2, 24, 10);
        windshield.setArcWidth(5);
        windshield.setArcHeight(5);
        Stop[] glassStops = {
                new Stop(0, Color.web("#1a355080")),
                new Stop(0.4, Color.web("#3b82f640")),
                new Stop(1, Color.web("#0f1a2e99"))};
        windshield.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, glassStops));
        windshield.setStroke(Color.web(ThemeConstants.ACCENT_BLUE));
        windshield.setStrokeWidth(0.6);

        // --- 激光扫描器 ---
        Circle scannerBase = new Circle(30, -16, 7);
        scannerBase.setFill(Color.web("#0d1525"));
        scannerBase.setStroke(Color.web("#4a90d9"));
        scannerBase.setStrokeWidth(1.2);
        Circle scannerInner = new Circle(30, -16, 4.5);
        scannerInner.setFill(Color.TRANSPARENT);
        scannerInner.setStroke(Color.web("#38bdf860"));
        scannerInner.setStrokeWidth(0.8);
        Arc scannerSweep = new Arc(30, -16, 5.5, 5.5, 0, 60);
        scannerSweep.setFill(Color.web("#38bdf840"));
        scannerSweep.setStroke(Color.web(ThemeConstants.ACCENT_BLUE));
        scannerSweep.setStrokeWidth(0.8);
        scannerSweep.setType(ArcType.ROUND);

        // --- 状态指示灯 ---
        Circle ledRun = new Circle(-60, -1, 3);
        ledRun.setFill(Color.web(ThemeConstants.ACCENT_GREEN));
        DropShadow ledRunGlow = new DropShadow();
        ledRunGlow.setColor(Color.web(ThemeConstants.ACCENT_GREEN));
        ledRunGlow.setRadius(5);
        ledRun.setEffect(ledRunGlow);

        Circle ledComm = new Circle(-60, 9, 3);
        ledComm.setFill(Color.web("#3b82f6"));
        DropShadow ledCommGlow = new DropShadow();
        ledCommGlow.setColor(Color.web("#3b82f6"));
        ledCommGlow.setRadius(5);
        ledComm.setEffect(ledCommGlow);

        Circle ledStandby = new Circle(-60, 19, 2.5);
        ledStandby.setFill(Color.web("#eab308"));
        DropShadow ledStandbyGlow = new DropShadow();
        ledStandbyGlow.setColor(Color.web("#eab308"));
        ledStandbyGlow.setRadius(4);
        ledStandby.setEffect(ledStandbyGlow);

        // --- 4 个轮子 ---
        double[][] wheelPos = {{-48, 30}, {-24, 30}, {24, 30}, {48, 30}};
        Circle[] tireOuters = new Circle[4];
        Circle[] tireHubs = new Circle[4];
        Line[] spokeLines = new Line[8];

        for (int i = 0; i < 4; i++) {
            double wx = wheelPos[i][0], wy = wheelPos[i][1];
            tireOuters[i] = new Circle(wx, wy, 7);
            Stop[] tireStops = {
                    new Stop(0, Color.web("#1a1a1a")),
                    new Stop(0.5, Color.web("#2d2d2d")),
                    new Stop(1, Color.web("#111111"))};
            tireOuters[i].setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.7, true, CycleMethod.NO_CYCLE, tireStops));
            tireOuters[i].setStroke(Color.web("#3d3d3d"));
            tireOuters[i].setStrokeWidth(1);
            tireHubs[i] = new Circle(wx, wy, 3);
            tireHubs[i].setFill(Color.web("#94a3b8"));
            tireHubs[i].setStroke(Color.web("#64748b"));
            tireHubs[i].setStrokeWidth(0.6);
            spokeLines[i * 2] = new Line(wx - 5, wy, wx + 5, wy);
            spokeLines[i * 2].setStroke(Color.web("#475569"));
            spokeLines[i * 2].setStrokeWidth(0.7);
            spokeLines[i * 2 + 1] = new Line(wx, wy - 5, wx, wy + 5);
            spokeLines[i * 2 + 1].setStroke(Color.web("#475569"));
            spokeLines[i * 2 + 1].setStrokeWidth(0.7);
        }

        // --- 载货平台 ---
        Rectangle cargoPlatform = new Rectangle(-32, -22, 64, 12);
        cargoPlatform.setArcWidth(5);
        cargoPlatform.setArcHeight(5);
        Stop[] cargoStops = {
                new Stop(0, Color.web("#2a3f3a")),
                new Stop(0.5, Color.web("#3d5c50")),
                new Stop(1, Color.web("#1a2d26"))};
        cargoPlatform.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, cargoStops));
        cargoPlatform.setStroke(Color.web("#4ade80"));
        cargoPlatform.setStrokeWidth(1.2);
        Line cargoHighlight = new Line(-28, -21, 28, -21);
        cargoHighlight.setStroke(Color.web("#6ee7a0"));
        cargoHighlight.setStrokeWidth(0.7);
        cargoHighlight.setOpacity(0.5);

        agvIcon.getChildren().addAll(groundShadow, chassis, topEdge,
                cargoPlatform, cargoHighlight,
                cabin, windshield, scannerBase, scannerInner, scannerSweep,
                ledRun, ledComm, ledStandby);
        agvIcon.getChildren().addAll(tireOuters);
        agvIcon.getChildren().addAll(spokeLines);
        agvIcon.getChildren().addAll(tireHubs);

        // 动画
        Timeline iconPulse = new Timeline(new KeyFrame(Duration.seconds(1.2),
                new KeyValue(agvIcon.scaleXProperty(), 1.05),
                new KeyValue(agvIcon.scaleYProperty(), 1.05)));
        iconPulse.setAutoReverse(true);
        iconPulse.setCycleCount(Timeline.INDEFINITE);
        iconPulse.play();

        Timeline scannerAnim = new Timeline(
                new KeyFrame(Duration.seconds(1.5),
                        new KeyValue(scannerSweep.startAngleProperty(), 360),
                        new KeyValue(scannerSweep.lengthProperty(), 120)),
                new KeyFrame(Duration.seconds(1.5),
                        new KeyValue(scannerSweep.lengthProperty(), 40)));
        scannerAnim.setCycleCount(Timeline.INDEFINITE);
        scannerAnim.play();

        Timeline ledAnim = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(ledRunGlow.radiusProperty(), 5), new KeyValue(ledRun.opacityProperty(), 1.0)),
                new KeyFrame(Duration.seconds(1),
                        new KeyValue(ledRunGlow.radiusProperty(), 8), new KeyValue(ledRun.opacityProperty(), 0.4)));
        ledAnim.setAutoReverse(true);
        ledAnim.setCycleCount(Timeline.INDEFINITE);
        ledAnim.play();

        Timeline commAnim = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(ledCommGlow.radiusProperty(), 5), new KeyValue(ledComm.opacityProperty(), 1.0)),
                new KeyFrame(Duration.seconds(0.6),
                        new KeyValue(ledCommGlow.radiusProperty(), 9), new KeyValue(ledComm.opacityProperty(), 0.2)));
        commAnim.setAutoReverse(true);
        commAnim.setCycleCount(Timeline.INDEFINITE);
        commAnim.play();

        return agvIcon;
    }

    /** 绘制立体货架：框架、层板、货物块、顶部指示灯 */
    private static void drawRack(Pane pane, double x, double y, double w, double h,
                                  int cols, int rows, String[] goodsColors, long seed) {
        double frameStroke = 1.2;
        double shelfStroke = 0.7;
        double colStroke = 0.5;
        String frameColor = "#162544";
        String shelfColor = "#1a3350";
        double cellPad = 4;

        Rectangle frame = new Rectangle(x, y, w, h);
        frame.setFill(Color.TRANSPARENT);
        frame.setStroke(Color.web(frameColor));
        frame.setStrokeWidth(frameStroke);
        frame.setArcWidth(3);
        frame.setArcHeight(3);
        pane.getChildren().add(frame);

        double cellH = h / rows;
        for (int r = 0; r < rows; r++) {
            double ly = y + r * cellH;
            Line shelfLine = new Line(x, ly, x + w, ly);
            shelfLine.setStroke(Color.web(shelfColor));
            shelfLine.setStrokeWidth(shelfStroke);
            pane.getChildren().add(shelfLine);
        }

        double cellW = w / cols;
        for (int c = 1; c < cols; c++) {
            Line colLine = new Line(x + c * cellW, y, x + c * cellW, y + h);
            colLine.setStroke(Color.web(frameColor));
            colLine.setStrokeWidth(colStroke);
            pane.getChildren().add(colLine);
        }

        java.util.Random rk = new java.util.Random(seed);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (rk.nextDouble() < 0.28) continue;
                double gx = x + c * cellW + cellPad;
                double gy = y + r * cellH + cellPad;
                double gw = cellW - cellPad * 2;
                double gh = cellH - cellPad * 2;
                Rectangle goods = new Rectangle(gx, gy, gw, gh);
                goods.setArcWidth(2);
                goods.setArcHeight(2);
                String color = goodsColors[rk.nextInt(goodsColors.length)];
                goods.setFill(Color.web(color + "30"));
                goods.setStroke(Color.web(color + "88"));
                goods.setStrokeWidth(0.5);
                pane.getChildren().add(goods);
            }
        }

        Circle rackLed = new Circle(x + w / 2, y - 6, 2.5);
        rackLed.setFill(Color.web(ThemeConstants.ACCENT_BLUE));
        DropShadow rackGlow = new DropShadow();
        rackGlow.setColor(Color.web(ThemeConstants.ACCENT_BLUE));
        rackGlow.setRadius(5);
        rackLed.setEffect(rackGlow);
        pane.getChildren().add(rackLed);
        Timeline ledBlink = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(rackLed.opacityProperty(), 1.0)),
                new KeyFrame(Duration.seconds(2.0 + Math.random() * 1.5),
                        new KeyValue(rackLed.opacityProperty(), 0.15)));
        ledBlink.setAutoReverse(true);
        ledBlink.setCycleCount(Timeline.INDEFINITE);
        ledBlink.play();

        Rectangle bottomShadow = new Rectangle(x + 2, y + h, w - 4, 3);
        bottomShadow.setArcWidth(2);
        bottomShadow.setArcHeight(2);
        bottomShadow.setFill(Color.web("#00000030"));
        pane.getChildren().add(bottomShadow);
    }
}
