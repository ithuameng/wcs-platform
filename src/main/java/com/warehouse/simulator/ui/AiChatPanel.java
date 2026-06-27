package com.warehouse.simulator.ui;

import com.warehouse.simulator.config.SpringContextHolder;
import com.warehouse.simulator.service.intelligent.AiService;

import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javafx.concurrent.Worker;
import javafx.util.Duration;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AI 助手聊天面板（v5.0 精装版）
 * <p>
 * 设计升级：
 * - 精调暗色科技风配色（更深邃、更通透）
 * - 渐变头像 + 微阴影气泡
 * - 可折叠能力欢迎卡片
 * - 完整 Markdown 渲染：标题/表格/代码块/图片/列表/引用/粗斜体
 * - 新消息淡入 + 上滑动画
 * - 全局 CSS 类驱动样式
 */
public class AiChatPanel {

    // ════════════════════════════════════════════════════════════
    // 调色板（深空暗蓝科技风 v5.0）
    // ════════════════════════════════════════════════════════════
    private static final Color BG_ROOT        = Color.web("#090e1a");
    private static final Color BG_HEADER      = Color.web("#0d1326");
    private static final Color BG_CHAT        = Color.web("#090e1a");
    private static final Color BG_INPUT       = Color.web("#080d1a");
    private static final Color BORDER_SUBTLE  = Color.web("#182240");
    private static final Color TEXT_PRIMARY   = Color.web("#e8edf8");
    private static final Color TEXT_SECONDARY = Color.web("#8899bb");
    private static final Color TEXT_MUTED     = Color.web("#4a6080");
    private static final Color ACCENT         = Color.web("#6399ff");
    private static final Color ACCENT_GLOW    = Color.web("#6399ff30");
    private static final Color GREEN          = Color.web("#34d399");
    private static final Color GREEN_SOFT     = Color.web("#34d39925");
    private static final Color RED            = Color.web("#f87171");
    private static final Color AMBER          = Color.web("#fbbf24");
    private static final Color USER_BUBBLE_TOP = Color.web("#4f8af7");
    private static final Color USER_BUBBLE_BOT = Color.web("#2563eb");
    private static final Color AI_BUBBLE_BG   = Color.web("#0f1422");
    private static final Color AI_BUBBLE_BD   = Color.web("#182240");
    private static final Color CODE_BG        = Color.web("#060b15");
    private static final Color CODE_BD        = Color.web("#182238");
    private static final Color TABLE_HEAD_BG  = Color.web("#121d36");
    private static final Color TABLE_BD       = Color.web("#182240");

    private final BorderPane root;
    private final ScrollPane scrollPane;
    private final VBox chatContainer;
    private TextArea inputArea;
    private Button sendBtn;
    private final HBox loadingIndicator;

    private AiService aiService;
    private final List<Map<String, Object>> history = new ArrayList<>();
    private volatile boolean loading = false;
    private final AtomicInteger msgIdGen = new AtomicInteger(0);

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    // 快捷问题
    private static final String[] QUICK_QUESTIONS = {
            "系统当前总体状态如何？",
            "最近有失败的任务吗？",
            "AGV 车队现在什么状态？",
            "库位使用情况怎么样？",
            "查看最近的 API 调用日志"
    };

    // ── 命令历史（↑↓ 导航）─
    private final List<String> cmdHistory = new ArrayList<>();
    private int historyIdx = -1;
    private String draftBeforeRecall = "";

    public AiChatPanel() {
        root = new BorderPane();
        root.getStyleClass().add("chat-root");

        // ── 顶部标题栏 ──
        root.setTop(buildHeader());

        // ── 聊天区 ──
        chatContainer = new VBox(16);
        chatContainer.setPadding(new Insets(16, 14, 16, 14));
        chatContainer.getStyleClass().add("chat-container");

        scrollPane = new ScrollPane(chatContainer);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("chat-scroll");
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        root.setCenter(scrollPane);

        // ── 加载指示器（初始隐藏）──
        loadingIndicator = buildLoadingIndicator();
        loadingIndicator.setVisible(false);
        loadingIndicator.setManaged(false);
        chatContainer.getChildren().add(loadingIndicator);

        // ── 欢迎卡片 ──
        showWelcome();

        // 延迟加载服务
        try {
            aiService = SpringContextHolder.getBean(AiService.class);
        } catch (Exception ignored) {
        }

        // ── 底部输入栏 ──
        HBox bottomBox = buildBottomBar();
        root.setBottom(bottomBox);
    }

    // ════════════════════════════════════════════════════════════
    // 头部
    // ════════════════════════════════════════════════════════════

    private HBox buildHeader() {
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(14, 18, 14, 18));
        header.getStyleClass().add("chat-header");

        // ── AI 图标（带渐变光圈）──
        StackPane iconWrap = new StackPane();
        iconWrap.setPrefSize(38, 38);
        // 外圈渐变光环
        Circle glow = new Circle(14, ACCENT_GLOW);
        glow.setOpacity(0.5);
        // 内圈实心
        Circle bgCircle = new Circle(11.5, Color.web("#142250"));
        // 图标
        Label iconLbl = new Label("AI");
        iconLbl.setFont(Font.font("System", 16));
        iconWrap.getChildren().addAll(glow, bgCircle, iconLbl);
        // 光环脉冲动画
        Timeline glowPulse = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(glow.opacityProperty(), 0.3)),
                new KeyFrame(Duration.millis(1800), new KeyValue(glow.opacityProperty(), 0.7)));
        glowPulse.setCycleCount(Timeline.INDEFINITE);
        glowPulse.setAutoReverse(true);
        glowPulse.play();
        header.getChildren().add(iconWrap);

        // ── 标题 ──
        VBox titleBox = new VBox(1);
        Label title = new Label("AI 调度助手");
        title.getStyleClass().add("chat-header-title");
        Label subtitle = new Label("WCS 智能运维 · 在线");
        subtitle.getStyleClass().add("chat-header-sub");
        titleBox.getChildren().addAll(title, subtitle);
        header.getChildren().add(titleBox);

        // ── 右侧操作 ──
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().add(spacer);

        // 在线状态指示灯
        HBox statusBadge = new HBox(6);
        statusBadge.setAlignment(Pos.CENTER_LEFT);
        statusBadge.setPadding(new Insets(4, 12, 4, 12));
        statusBadge.setStyle(
                "-fx-background-color: #34d39915; -fx-background-radius: 20;" +
                "-fx-border-color: #34d39925; -fx-border-radius: 20; -fx-border-width: 1;");
        Circle liveDot = new Circle(3.5, GREEN);
        Timeline liveBreath = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(liveDot.opacityProperty(), 0.4)),
                new KeyFrame(Duration.millis(1400), new KeyValue(liveDot.opacityProperty(), 1.0)));
        liveBreath.setCycleCount(Timeline.INDEFINITE);
        liveBreath.setAutoReverse(true);
        liveBreath.play();
        Label liveLbl = new Label("在线");
        liveLbl.setFont(Font.font("System", 10));
        liveLbl.setTextFill(GREEN);
        statusBadge.getChildren().addAll(liveDot, liveLbl);
        header.getChildren().add(statusBadge);

        // 清空按钮
        Button clearBtn = new Button("清空对话");
        clearBtn.getStyleClass().add("chat-header-clear");
        clearBtn.setOnAction(e -> {
            history.clear();
            chatContainer.getChildren().clear();
            chatContainer.getChildren().add(loadingIndicator);
            showWelcome();
        });
        header.getChildren().add(clearBtn);

        return header;
    }

    // ════════════════════════════════════════════════════════════
    // 底部区域：输入栏
    // ════════════════════════════════════════════════════════════

    private HBox buildBottomBar() {
        HBox bar = new HBox(8);
        bar.setAlignment(Pos.CENTER);
        bar.setPadding(new Insets(10, 14, 10, 14));
        bar.getStyleClass().add("chat-bottom-bar");

        TextArea input = new TextArea();
        input.setPromptText("输入问题，Enter 发送…");
        input.setPrefRowCount(1);
        input.setPrefHeight(40);
        input.setWrapText(true);
        input.getStyleClass().add("chat-input");
        HBox.setHgrow(input, Priority.ALWAYS);

        // ── 键盘事件：Enter 发送 / ↑↓ 历史导航 ──
        input.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER && !e.isShiftDown()) {
                e.consume();
                sendMessage();
            } else if (e.getCode() == javafx.scene.input.KeyCode.UP) {
                e.consume();
                recallHistory(-1);
            } else if (e.getCode() == javafx.scene.input.KeyCode.DOWN) {
                e.consume();
                recallHistory(+1);
            }
        });
        inputArea = input;

        Button send = new Button("发送");
        send.setPrefWidth(62);
        send.setPrefHeight(40);
        send.getStyleClass().add("chat-send-btn");
        send.setOnAction(e -> sendMessage());
        send.setDefaultButton(true);
        sendBtn = send;

        bar.getChildren().addAll(input, send);
        return bar;
    }

    // ════════════════════════════════════════════════════════════
    // 加载动画（思考中气泡）
    // ════════════════════════════════════════════════════════════

    private HBox buildLoadingIndicator() {
        HBox box = new HBox(10);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(10, 18, 10, 18));
        box.getStyleClass().add("loading-bubble");

        StackPane avatar = new StackPane();
        avatar.setPrefSize(32, 32);
        avatar.getStyleClass().add("loading-avatar");
        Label avatarLabel = new Label("AI");
        avatarLabel.setFont(Font.font(10));
        avatarLabel.setTextFill(ACCENT);
        avatar.getChildren().add(avatarLabel);
        box.getChildren().add(avatar);

        Label thinkingLbl = new Label("AI 思考中");
        thinkingLbl.setStyle("-fx-text-fill: #556688; -fx-font-size: 12px;");
        box.getChildren().add(thinkingLbl);

        // 三个跳动圆点
        for (int i = 0; i < 3; i++) {
            Circle dot = new Circle(3, ACCENT);
            dot.getStyleClass().add("loading-dot");
            dot.setOpacity(0.2);
            // 错开跳动节奏，营造弹性感
            Timeline t = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(dot.opacityProperty(), 0.2),
                            new KeyValue(dot.translateYProperty(), 0),
                            new KeyValue(dot.scaleXProperty(), 0.7),
                            new KeyValue(dot.scaleYProperty(), 0.7)),
                    new KeyFrame(Duration.millis(350 + i * 140),
                            new KeyValue(dot.opacityProperty(), 1.0),
                            new KeyValue(dot.translateYProperty(), -4),
                            new KeyValue(dot.scaleXProperty(), 1.2),
                            new KeyValue(dot.scaleYProperty(), 1.2)),
                    new KeyFrame(Duration.millis(650 + i * 140),
                            new KeyValue(dot.opacityProperty(), 0.2),
                            new KeyValue(dot.translateYProperty(), 0),
                            new KeyValue(dot.scaleXProperty(), 0.7),
                            new KeyValue(dot.scaleYProperty(), 0.7)));
            t.setCycleCount(Timeline.INDEFINITE);
            t.play();
            box.getChildren().add(dot);
        }

        return box;
    }

    // ════════════════════════════════════════════════════════════
    // 欢迎卡片
    // ════════════════════════════════════════════════════════════

    private void showWelcome() {
        VBox card = new VBox(14);
        card.setPadding(new Insets(20, 22, 20, 22));
        card.getStyleClass().add("welcome-card");
        card.setMaxWidth(840);

        // ── 图标 + 标题 ──
        HBox titleRow = new HBox(12);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        StackPane iconWrap = new StackPane();
        iconWrap.setPrefSize(42, 42);
        iconWrap.getStyleClass().add("welcome-icon-wrap");
        Label iconLbl = new Label("AI");
        iconLbl.setFont(Font.font(20));
        iconWrap.getChildren().add(iconLbl);
        titleRow.getChildren().add(iconWrap);

        VBox tbox = new VBox(2);
        Label wt = new Label("你好，我是 AGV 调度 AI 助手");
        wt.getStyleClass().add("welcome-title");
        Label ws = new Label("随时查询任务 · 诊断异常 · 分析库位 · 监控车队");
        ws.getStyleClass().add("welcome-subtitle");
        tbox.getChildren().addAll(wt, ws);
        titleRow.getChildren().add(tbox);
        card.getChildren().add(titleRow);

        // ── 分割线 + 快速提问 ──
        card.getChildren().add(divider());

        Label qt = new Label("[+] 快速提问");
        qt.getStyleClass().add("welcome-section-title");
        card.getChildren().add(qt);

        FlowPane grid = new FlowPane(8, 8);
        for (String q : QUICK_QUESTIONS) {
            Button qb = quickPill(q);
            qb.setOnAction(e -> {
                inputArea.setText(q.trim());
                sendMessage();
            });
            grid.getChildren().add(qb);
        }
        card.getChildren().add(grid);

        // ── 分割线 + 能力说明 ──
        card.getChildren().add(divider());

        Label capTitle = new Label("[?] 我能帮你做什么");
        capTitle.getStyleClass().add("welcome-section-title");
        card.getChildren().add(capTitle);

        // 精简为 4 类，每类最多 3 条示例
        card.getChildren().add(buildCapabilitySection(
                "状态查询", "#6399ff", "告诉我你想了解什么，我帮你调数据",
                new String[]{"当前有哪些任务在执行？", "AGV 车队现在什么状态？", "查询入库缓存区的库位情况"}));

        card.getChildren().add(buildCapabilitySection(
                "诊断分析", "#f87171", "出了异常我来帮你定位根因",
                new String[]{"最近有没有失败的任务？", "帮我做一次系统健康体检", "WMS API 最近调用正常吗？"}));

        card.getChildren().add(buildCapabilitySection(
                "📊 深入分析", "#fbbf24", "挖数据找规律，发现瓶颈",
                new String[]{"蓄单池哪个巷道积压最严重？", "当前系统吞吐量统计", "活跃通道分布情况怎样？"}));

        card.getChildren().add(buildCapabilitySection(
                "操控管理", "#a78bfa", "库位 / 任务 / AGV 批处理",
                new String[]{"批量创建 5 条入库任务", "一键改 10 个存储位状态模拟满载", "完全重置系统恢复到初始状态"}));

        chatContainer.getChildren().add(0, card);
    }

    // ── 辅助组件 ──

    private Region divider() {
        Region div = new Region();
        div.setPrefHeight(1);
        div.setMaxWidth(680);
        div.getStyleClass().add("chat-divider");
        return div;
    }

    private Button quickPill(String text) {
        Button btn = new Button(text);
        btn.getStyleClass().add("quick-pill");
        return btn;
    }

    private VBox buildCapabilitySection(String title, String color, String desc, String[] examples) {
        VBox section = new VBox(6);
        section.setPadding(new Insets(10, 14, 10, 14));
        section.getStyleClass().add("capability-card");

        // 标题行
        HBox headRow = new HBox(8);
        headRow.setAlignment(Pos.CENTER_LEFT);
        Region dot = new Region();
        dot.setPrefSize(7, 7);
        dot.setMinSize(7, 7);
        dot.setMaxSize(7, 7);
        dot.setStyle("-fx-background-color: " + color + "; -fx-background-radius: 4;");
        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("capability-title");
        titleLbl.setTextFill(Color.web(color));
        headRow.getChildren().addAll(dot, titleLbl);
        section.getChildren().add(headRow);

        // 描述
        Label descLbl = new Label(desc);
        descLbl.getStyleClass().add("capability-desc");
        descLbl.setWrapText(true);
        section.getChildren().add(descLbl);

        // 示例问题
        FlowPane pills = new FlowPane(6, 6);
        for (String ex : examples) {
            Button pill = new Button(ex);
            pill.getStyleClass().add("capability-example-pill");
            pill.setStyle(pill.getStyle() +
                    "-fx-text-fill: " + color + ";" +
                    "-fx-border-color: " + color + "25;");
            pill.setOnMouseEntered(ev -> pill.setStyle(
                    "-fx-background-color: " + color + "12; -fx-text-fill: " + color + ";" +
                    "-fx-font-size: 10px; -fx-background-radius: 6;" +
                    "-fx-border-color: " + color + "50; -fx-border-radius: 6; -fx-border-width: 1;" +
                    "-fx-cursor: hand; -fx-padding: 4 10;"));
            pill.setOnMouseExited(ev -> {
                pill.getStyleClass().add("capability-example-pill");
                pill.setStyle(pill.getStyle() +
                        "-fx-text-fill: " + color + ";" +
                        "-fx-border-color: " + color + "25;");
            });
            pill.setOnAction(e -> {
                inputArea.setText(ex);
                sendMessage();
            });
            pills.getChildren().add(pill);
        }
        section.getChildren().add(pills);

        return section;
    }

    // ════════════════════════════════════════════════════════════
    // 发送消息
    // ════════════════════════════════════════════════════════════

    private void sendMessage() {
        if (loading) return;
        String text = inputArea.getText().trim();
        if (text.isEmpty()) return;

        if (aiService == null) {
            try { aiService = SpringContextHolder.getBean(AiService.class); } catch (Exception e) {
                appendAiMessage("[!] AI 服务未初始化，请检查配置。");
                return;
            }
        }

        // ── 命令历史记录 ──
        cmdHistory.add(text);
        historyIdx = cmdHistory.size();
        draftBeforeRecall = "";

        appendUserMessage(text);
        inputArea.clear();

        loading = true;
        loadingIndicator.setVisible(true);
        loadingIndicator.setManaged(true);
        scrollToBottom();

        Map<String, Object> userMsg = new LinkedHashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", text);
        history.add(userMsg);

        CompletableFuture.supplyAsync(() -> {
            try {
                return aiService.chat(text, new ArrayList<>(history));
            } catch (Exception e) {
                return "[!] AI 调用失败: " + e.getMessage();
            }
        }).thenAcceptAsync(reply -> Platform.runLater(() -> {
            loadingIndicator.setVisible(false);
            loadingIndicator.setManaged(false);
            loading = false;

            // 隐藏欢迎卡片（ScrollPane 包裹）
            chatContainer.getChildren().removeIf(n ->
                    (n instanceof ScrollPane && n != scrollPane) ||
                    (n instanceof VBox && n != chatContainer && n != loadingIndicator
                    && ((VBox) n).getStyle().contains("#0f1422")));

            appendAiMessage(reply);

            Map<String, Object> aiMsg = new LinkedHashMap<>();
            aiMsg.put("role", "assistant");
            aiMsg.put("content", reply);
            history.add(aiMsg);
        }), Platform::runLater);
    }

    // ════════════════════════════════════════════════════════════
    // 用户消息气泡
    // ════════════════════════════════════════════════════════════

    private void appendUserMessage(String text) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_RIGHT);
        row.setPadding(new Insets(5, 6, 5, 64));

        // 时间
        Label timeLbl = new Label(TIME_FMT.format(LocalTime.now()));
        timeLbl.getStyleClass().add("user-time");
        timeLbl.setPadding(new Insets(8, 0, 0, 0));

        // 气泡
        VBox bubble = new VBox(4);
        bubble.setPadding(new Insets(10, 16, 10, 16));
        bubble.getStyleClass().add("user-bubble");
        bubble.setMaxWidth(520);

        Label msg = new Label(text);
        msg.getStyleClass().add("user-bubble-text");
        msg.setWrapText(true);
        msg.setMaxWidth(448);
        bubble.getChildren().add(msg);

        // 用户头像
        StackPane avatar = new StackPane();
        avatar.setPrefSize(32, 32);
        avatar.setMinSize(32, 32);
        avatar.setMaxSize(32, 32);
        avatar.getStyleClass().add("user-avatar");
        Label avLbl = new Label("U");
        avLbl.setFont(Font.font(12));
        avLbl.setTextFill(Color.WHITE);
        avatar.getChildren().add(avLbl);

        row.getChildren().addAll(timeLbl, bubble, avatar);
        addWithFade(row);
    }

    // ════════════════════════════════════════════════════════════
    // AI 消息气泡
    // ════════════════════════════════════════════════════════════

    private void appendAiMessage(String text) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(5, 64, 5, 6));

        // AI 头像
        StackPane avatar = new StackPane();
        avatar.setPrefSize(32, 32);
        avatar.setMinSize(32, 32);
        avatar.setMaxSize(32, 32);
        avatar.getStyleClass().add("ai-avatar");
        Label avLbl = new Label("AI");
        avLbl.setFont(Font.font(10));
        avLbl.setTextFill(ACCENT);
        avatar.getChildren().add(avLbl);

        // 气泡容器（左侧带 accent 装饰条）
        HBox bubbleWrapper = new HBox(0);
        // 左侧 accent 竖条
        Region accentBar = new Region();
        accentBar.setPrefWidth(3);
        accentBar.setMinWidth(3);
        accentBar.setMaxWidth(3);
        accentBar.setStyle("-fx-background-color: linear-gradient(to bottom, #6399ff, #4a80e0);" +
                " -fx-background-radius: 3 0 0 3;");

        VBox bubble = new VBox(5);
        bubble.setPadding(new Insets(12, 18, 12, 18));
        bubble.getStyleClass().add("ai-bubble");
        bubble.setMaxWidth(780);

        // 角色标签 + 时间 + 复制按钮
        HBox metaRow = new HBox(8);
        metaRow.setAlignment(Pos.CENTER_LEFT);
        Label roleLbl = new Label("AI 助手");
        roleLbl.getStyleClass().add("ai-bubble-meta");
        Label timeLbl = new Label(TIME_FMT.format(LocalTime.now()));
        timeLbl.getStyleClass().add("ai-bubble-time");

        Region metaSpacer = new Region();
        HBox.setHgrow(metaSpacer, Priority.ALWAYS);

        Button copyBtn = new Button("Copy");
        copyBtn.getStyleClass().add("chat-copy-btn");
        copyBtn.setOnAction(e -> {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(text);
            Clipboard.getSystemClipboard().setContent(cc);
            copyBtn.setText("OK");
            new Timeline(new KeyFrame(Duration.seconds(1.2),
                    ev -> copyBtn.setText("Copy"))).play();
        });
        metaRow.getChildren().addAll(roleLbl, timeLbl, metaSpacer, copyBtn);
        bubble.getChildren().add(metaRow);

        // 富文本内容 —— WebView HTML 渲染
        String html = MarkdownToHtmlConverter.toHtml(text);
        WebView webView = new WebView();
        webView.setMaxWidth(880);
        webView.setMinWidth(300);
        webView.setFocusTraversable(false);
        webView.setContextMenuEnabled(false);
        webView.setStyle("-fx-background-color: transparent;");

        WebEngine engine = webView.getEngine();
        engine.loadContent(html);

        engine.getLoadWorker().stateProperty().addListener((obs, old, newState) -> {
            if (newState == Worker.State.SUCCEEDED) {
                Platform.runLater(() -> {
                    try {
                        Object h = engine.executeScript(
                            "document.body.offsetHeight || document.body.scrollHeight");
                        if (h instanceof Number) {
                            double height = ((Number) h).doubleValue() + 2;
                            webView.setPrefHeight(height + 8);
                        }
                    } catch (Exception ignored) { }
                });
            }
        });

        // 禁止页面内导航跳转
        engine.setCreatePopupHandler(popup -> null);
        engine.locationProperty().addListener((obs, oldLoc, newLoc) -> {
            if (newLoc != null && !newLoc.startsWith("data:") && !newLoc.equals("about:blank")) {
                Platform.runLater(() -> engine.loadContent(html));
            }
        });

        bubble.getChildren().add(webView);

        bubbleWrapper.getChildren().addAll(accentBar, bubble);

        row.getChildren().addAll(avatar, bubbleWrapper);
        addWithFade(row);
    }

    // ════════════════════════════════════════════════════════════
    // 富文本渲染（块级 Markdown 解析）
    // ════════════════════════════════════════════════════════════

    private Node renderRichContent(String text) {
        VBox container = new VBox(6);
        container.setMaxWidth(680);

        if (text == null || text.isEmpty()) {
            return container;
        }

        // 规范换行
        String normalized = text.replace("\r\n", "\n").replace("\r", "\n");

        // 按空行拆块
        List<String> blocks = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inFence = false;
        String fenceLang = "";
        for (String line : normalized.split("\n", -1)) {
            if (line.trim().startsWith("```")) {
                if (!inFence) {
                    // 进入代码块
                    flushBlock(sb, blocks);
                    fenceLang = line.trim().substring(3).trim();
                    sb.append(line).append("\n");
                    inFence = true;
                } else {
                    // 退出代码块
                    sb.append(line);
                    flushBlock(sb, blocks);
                    inFence = false;
                }
            } else if (inFence) {
                sb.append(line).append("\n");
            } else if (line.trim().isEmpty() && sb.length() > 0 && !inFence) {
                flushBlock(sb, blocks);
            } else {
                sb.append(line).append("\n");
            }
        }
        flushBlock(sb, blocks);

        for (String block : blocks) {
            Node rendered = renderBlock(block);
            if (rendered != null) {
                container.getChildren().add(rendered);
            }
        }

        return container;
    }

    private void flushBlock(StringBuilder sb, List<String> blocks) {
        String trimmed = sb.toString().trim();
        if (!trimmed.isEmpty()) {
            blocks.add(trimmed);
        }
        sb.setLength(0);
    }

    private Node renderBlock(String block) {
        // 代码块
        if (block.startsWith("```")) {
            return renderCodeBlock(block);
        }
        // 表格
        if (block.contains("|") && block.contains("\n") && block.split("\n").length >= 2) {
            String[] lines = block.split("\n");
            boolean looksLikeTable = true;
            int colCount = -1;
            for (String line : lines) {
                String trimmed = line.trim();
                if (!trimmed.startsWith("|") || !trimmed.endsWith("|")) {
                    // 宽松匹配：只要有 | 就行
                    if (!trimmed.contains("|")) {
                        looksLikeTable = false;
                        break;
                    }
                }
                int cols = trimmed.split("\\|").length - 1;
                if (colCount < 0) colCount = cols;
                else if (cols != colCount && !trimmed.matches("^\\|[\\s\\-:]+\\|$")) {
                    looksLikeTable = false;
                    break;
                }
            }
            if (looksLikeTable && lines.length >= 3
                    && lines[1].trim().matches("^\\|[\\s\\-:|]+\\|$")) {
                return renderTable(block);
            }
        }
        // 图片
        if (block.matches("!\\[([^\\]]*)\\]\\(([^)]+)\\)")) {
            return renderImage(block);
        }
        // 标题
        if (block.startsWith("### ") || block.startsWith("## ") || block.startsWith("# ")) {
            return renderHeading(block);
        }
        // 引用块（整块都是引用）
        if (block.startsWith("> ")) {
            return renderBlockquote(block);
        }
        // 水平线
        if (block.equals("---") || block.equals("***") || block.equals("___")) {
            Region hr = new Region();
            hr.setPrefHeight(2);
            hr.setMaxWidth(680);
            hr.getStyleClass().add("chat-hr-full");
            return hr;
        }
        // 列表（无序/有序）
        if (block.startsWith("- ") || block.startsWith("* ") || block.matches("^\\d+\\.\\s.*")) {
            return renderList(block);
        }

        // 默认：内联文本
        return renderInlineParagraph(block);
    }

    // ── 代码块 ──

    private Node renderCodeBlock(String block) {
        String[] parts = block.split("\n", 2);
        String lang = parts[0].substring(3).trim();
        String code = parts.length > 1 ? parts[1] : "";
        if (code.endsWith("```")) {
            code = code.substring(0, code.length() - 3);
        }
        code = code.replaceFirst("\\s+$", "");

        VBox wrapper = new VBox(0);
        wrapper.setMaxWidth(820);
        wrapper.getStyleClass().add("chat-code-block");

        // ── 头部栏：语言标签 + 复制按钮 ──
        HBox headerBar = new HBox();
        headerBar.setAlignment(Pos.CENTER_LEFT);
        headerBar.setPadding(new Insets(6, 12, 6, 14));
        headerBar.getStyleClass().add("chat-code-header");

        if (!lang.isEmpty()) {
            Label langLbl = new Label("● " + lang);
            langLbl.getStyleClass().add("chat-code-lang");
            headerBar.getChildren().add(langLbl);
        } else {
            Label langLbl = new Label("● code");
            langLbl.getStyleClass().add("chat-code-lang");
            headerBar.getChildren().add(langLbl);
        }

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        headerBar.getChildren().add(spacer);

        Button copyBtn = new Button("Copy");
        copyBtn.getStyleClass().add("chat-code-copy-btn");
        String finalCode = code;
        copyBtn.setOnAction(e -> {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(finalCode);
            Clipboard.getSystemClipboard().setContent(cc);
            copyBtn.setText("OK");
            new Timeline(new KeyFrame(Duration.seconds(1.5),
                    ev -> copyBtn.setText("Copy"))).play();
        });
        headerBar.getChildren().add(copyBtn);
        wrapper.getChildren().add(headerBar);

        // ── 代码内容 ──
        Text codeText = new Text(code);
        codeText.getStyleClass().add("chat-code-text");
        TextFlow codeFlow = new TextFlow(codeText);
        codeFlow.setPadding(new Insets(10, 14, 12, 14));
        codeFlow.setMaxWidth(620);
        wrapper.getChildren().add(codeFlow);

        return wrapper;
    }

    // ── 表格 ──

    private Node renderTable(String block) {
        String[] lines = block.split("\n");
        if (lines.length < 3) return renderInlineParagraph(block);

        String[] headers = parseTableRow(lines[0]);
        int cols = headers.length;

        VBox tableWrapper = new VBox(0);
        tableWrapper.setMaxWidth(640);
        tableWrapper.getStyleClass().add("chat-table");

        // ── 表头行 ──
        HBox headerRow = new HBox(0);
        headerRow.getStyleClass().add("chat-table-header-row");
        for (int c = 0; c < cols; c++) {
            StackPane cell = tableCell(headers[c], true);
            HBox.setHgrow(cell, Priority.ALWAYS);
            headerRow.getChildren().add(cell);
        }
        tableWrapper.getChildren().add(headerRow);

        // ── 数据行 ──
        for (int r = 2; r < lines.length; r++) {
            String[] cells = parseTableRow(lines[r]);
            HBox dataRow = new HBox(0);
            String rowClass = (r % 2 == 0) ? "chat-table-row-even" : "chat-table-row-odd";
            dataRow.getStyleClass().add(rowClass);
            for (int c = 0; c < cols && c < cells.length; c++) {
                StackPane cell = tableCell(cells[c], false);
                HBox.setHgrow(cell, Priority.ALWAYS);
                dataRow.getChildren().add(cell);
            }
            tableWrapper.getChildren().add(dataRow);
        }

        ScrollPane tableScroll = new ScrollPane(tableWrapper);
        tableScroll.setFitToHeight(true);
        tableScroll.setStyle("-fx-background: transparent; -fx-padding: 0;");
        tableScroll.setMaxWidth(720);
        tableScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);

        return tableScroll;
    }

    private StackPane tableCell(String content, boolean isHeader) {
        String trimmed = content.trim();

        StackPane cell = new StackPane();
        cell.setPadding(new Insets(isHeader ? 8 : 7, 12, isHeader ? 8 : 7, 12));
        cell.setMinWidth(70);

        Label lbl = new Label(trimmed);
        lbl.setWrapText(true);
        lbl.setMaxWidth(260);

        // 判断内容是否为成功/失败标记
        boolean isSuccess = trimmed.contains("成功") || trimmed.equals("1")
                || trimmed.equalsIgnoreCase("SUCCESS");
        boolean isFail = trimmed.contains("失败") || trimmed.equals("0")
                || trimmed.equalsIgnoreCase("FAILED");

        if (isHeader) {
            lbl.getStyleClass().add("chat-table-cell-header");
        } else {
            lbl.getStyleClass().add("chat-table-cell");
            if (isSuccess) {
                lbl.getStyleClass().add("chat-table-cell-success");
            } else if (isFail) {
                lbl.getStyleClass().add("chat-table-cell-fail");
            }
        }

        cell.getChildren().add(lbl);
        return cell;
    }

    /** Color → #RRGGBB 字符串 */
    private String toHex(Color c) {
        return String.format("#%02x%02x%02x",
                (int)(c.getRed()*255), (int)(c.getGreen()*255), (int)(c.getBlue()*255));
    }

    private String[] parseTableRow(String line) {
        String trimmed = line.trim();
        if (trimmed.startsWith("|")) trimmed = trimmed.substring(1);
        if (trimmed.endsWith("|")) trimmed = trimmed.substring(0, trimmed.length() - 1);
        return trimmed.split("\\|");
    }

    // ── 图片 ──

    private Node renderImage(String markdown) {
        // ![alt](url)
        String alt = markdown.replaceAll("!\\[([^\\]]*)\\]\\(([^)]+)\\)", "$1");
        String url = markdown.replaceAll("!\\[([^\\]]*)\\]\\(([^)]+)\\)", "$2");

        VBox wrapper = new VBox(4);
        wrapper.setMaxWidth(400);
        wrapper.setStyle("-fx-background-color: transparent;");

        ImageView imageView = new ImageView();
        imageView.setPreserveRatio(true);
        imageView.setFitWidth(380);

        try {
            Image img;
            if (url.startsWith("http://") || url.startsWith("https://")) {
                img = new Image(url, true); // 异步加载
            } else if (url.startsWith("data:image")) {
                img = new Image(url);
            } else {
                // 本地文件
                img = new Image("file:" + url);
            }
            imageView.setImage(img);
        } catch (Exception e) {
            Label err = new Label("[图片] 图片加载失败: " + alt);
            err.setFont(Font.font("System", 12));
            err.setTextFill(TEXT_MUTED);
            wrapper.getChildren().add(err);
            return wrapper;
        }

        wrapper.getChildren().add(imageView);

        if (!alt.isEmpty() && !alt.equals("image")) {
            Label caption = new Label(alt);
            caption.setFont(Font.font("System", 11));
            caption.setTextFill(TEXT_MUTED);
            caption.setWrapText(true);
            wrapper.getChildren().add(caption);
        }

        return wrapper;
    }

    // ── 标题 ──

    private Node renderHeading(String line) {
        int level = 0;
        if (line.startsWith("### ")) level = 3;
        else if (line.startsWith("## ")) level = 2;
        else if (line.startsWith("# ")) level = 1;

        String text = line.substring(level + 1).trim();
        String styleClass = level == 1 ? "chat-h1" : level == 2 ? "chat-h2" : "chat-h3";

        double padBottom = level <= 2 ? (level == 1 ? 6 : 3) : 0;

        VBox wrap = new VBox(4);
        wrap.setPadding(new Insets(2, 0, padBottom, 0));

        // H1/H2 增加左侧彩色装饰条
        if (level <= 2) {
            HBox titleRow = new HBox(8);
            titleRow.setAlignment(Pos.CENTER_LEFT);

            Region accentBar = new Region();
            accentBar.setPrefWidth(3);
            accentBar.setMinWidth(3);
            accentBar.setMaxWidth(3);
            accentBar.setStyle(level == 1
                    ? "-fx-background-color: linear-gradient(to bottom, #6399ff, #2563eb); -fx-background-radius: 2;"
                    : "-fx-background-color: linear-gradient(to bottom, #6399ff80, #2563eb60); -fx-background-radius: 2;");

            Label lbl = new Label(text);
            lbl.getStyleClass().add(styleClass);
            lbl.setWrapText(true);

            titleRow.getChildren().addAll(accentBar, lbl);
            wrap.getChildren().add(titleRow);
        } else {
            Label lbl = new Label("▸ " + text);
            lbl.getStyleClass().add(styleClass);
            lbl.setWrapText(true);
            wrap.getChildren().add(lbl);
        }

        if (level <= 2) {
            Region underline = new Region();
            underline.setPrefHeight(1.5);
            underline.setMaxWidth(300);
            underline.getStyleClass().add("chat-hr");
            wrap.getChildren().add(underline);
        }

        return wrap;
    }

    // ── 引用块 ──

    private Node renderBlockquote(String block) {
        String[] lines = block.split("\n");
        StringBuilder content = new StringBuilder();
        for (String line : lines) {
            if (line.startsWith("> ")) content.append(line.substring(2)).append("\n");
            else if (line.startsWith(">")) content.append(line.substring(1)).append("\n");
            else content.append(line).append("\n");
        }

        HBox box = new HBox(10);
        box.setPadding(new Insets(10, 14, 10, 14));
        box.getStyleClass().add("chat-quote");
        box.setMaxWidth(640);

        // 左侧渐变色条
        Region bar = new Region();
        bar.setPrefWidth(4);
        bar.setMinWidth(4);
        bar.setMaxWidth(4);
        bar.getStyleClass().add("chat-quote-bar");
        box.getChildren().add(bar);

        VBox contentBox = new VBox(2);
        // 顶部引号装饰
        Label quoteMark = new Label("❝");
        quoteMark.setStyle("-fx-text-fill: #6399ff40; -fx-font-size: 18px; -fx-padding: 0 0 2 0;");
        contentBox.getChildren().add(quoteMark);

        TextFlow tf = renderInlineParagraph(content.toString().trim());
        tf.setPadding(new Insets(0, 0, 4, 0));
        contentBox.getChildren().add(tf);
        box.getChildren().add(contentBox);

        return box;
    }

    // ── 列表 ──

    private Node renderList(String block) {
        VBox listBox = new VBox(4);
        listBox.setPadding(new Insets(3, 0, 5, 2));

        String[] lines = block.split("\n");
        boolean ordered = lines[0].matches("^\\d+\\.");

        for (int idx = 0; idx < lines.length; idx++) {
            String line = lines[idx];
            String bullet;
            String content;
            if (ordered) {
                bullet = line.replaceAll("^(\\d+)\\..*", "$1") + ".";
                content = line.replaceAll("^\\d+\\.\\s*", "");
            } else {
                bullet = "●";
                content = line.replaceAll("^[-*]\\s+", "");
            }

            HBox item = new HBox(8);
            item.setAlignment(Pos.TOP_LEFT);
            item.setPadding(new Insets(2, 0, 2, 4));

            Label bulletLbl = new Label(bullet);
            bulletLbl.getStyleClass().add(ordered ? "chat-list-number" : "chat-list-bullet");
            bulletLbl.setMinWidth(22);
            bulletLbl.setAlignment(Pos.CENTER);

            TextFlow itemFlow = renderInlineParagraph(content);
            itemFlow.setPadding(new Insets(2, 0, 0, 0));
            item.getChildren().addAll(bulletLbl, itemFlow);
            listBox.getChildren().add(item);
        }

        return listBox;
    }

    // ── 内联段落（默认） ──

    private TextFlow renderInlineParagraph(String text) {
        TextFlow flow = new TextFlow();
        flow.setMaxWidth(500);
        flow.setLineSpacing(3);

        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            renderInlineLine(flow, lines[i]);
            if (i < lines.length - 1) {
                flow.getChildren().add(new Text("\n"));
            }
        }
        return flow;
    }

    private void renderInlineLine(TextFlow flow, String line) {
        if (line.matches("!\\[([^\\]]*)\\]\\(([^)]+)\\)")) {
            flow.getChildren().add(renderImage(line));
            return;
        }

        StringBuilder buf = new StringBuilder();
        boolean inBold = false;
        boolean inItalic = false;
        boolean inStrike = false;
        boolean inCode = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            char next = i + 1 < line.length() ? line.charAt(i + 1) : 0;

            // 内联代码 `code`
            if (!inBold && !inItalic && !inStrike && !inCode && c == '`') {
                flushText(flow, buf);
                inCode = true;
            } else if (inCode && c == '`') {
                flow.getChildren().add(codeSpan(buf.toString()));
                buf.setLength(0);
                inCode = false;
            }
            // 删除线 ~~text~~
            else if (!inCode && !inBold && !inItalic && !inStrike && c == '~' && next == '~') {
                flushText(flow, buf);
                inStrike = true;
                i++;
            } else if (inStrike && c == '~' && next == '~') {
                flow.getChildren().add(strikeSpan(buf.toString()));
                buf.setLength(0);
                inStrike = false;
                i++;
            }
            // 粗体 **text**
            else if (!inCode && !inStrike && !inItalic && !inBold && c == '*' && next == '*') {
                flushText(flow, buf);
                inBold = true;
                i++;
            } else if (inBold && c == '*' && next == '*') {
                flow.getChildren().add(boldSpan(buf.toString()));
                buf.setLength(0);
                inBold = false;
                i++;
            }
            // 斜体 *text*（单星号，不匹配双星号）
            else if (!inCode && !inStrike && !inBold && !inItalic && c == '*' && next != '*') {
                flushText(flow, buf);
                inItalic = true;
            } else if (inItalic && c == '*' && next != '*') {
                flow.getChildren().add(italicSpan(buf.toString()));
                buf.setLength(0);
                inItalic = false;
            }
            // 链接 [text](url)
            else if (!inCode && !inBold && !inItalic && !inStrike && c == '[') {
                int closeBracket = line.indexOf(']', i);
                int openParen = closeBracket >= 0 && closeBracket + 1 < line.length()
                        && line.charAt(closeBracket + 1) == '(' ? closeBracket + 1 : -1;
                int closeParen = openParen >= 0 ? line.indexOf(')', openParen) : -1;
                if (closeBracket > i && openParen > 0 && closeParen > openParen) {
                    flushText(flow, buf);
                    String linkText = line.substring(i + 1, closeBracket);
                    String linkUrl = line.substring(openParen + 1, closeParen);
                    flow.getChildren().add(linkSpan(linkText, linkUrl));
                    i = closeParen;
                    continue;
                }
                buf.append(c);
            } else {
                buf.append(c);
            }
        }

        if (inCode) {
            flow.getChildren().add(codeSpan("`" + buf));
        } else if (inBold) {
            flow.getChildren().add(boldSpan("**" + buf));
        } else if (inItalic) {
            flow.getChildren().add(italicSpan("*" + buf));
        } else if (inStrike) {
            flow.getChildren().add(strikeSpan("~~" + buf));
        } else {
            flushText(flow, buf);
        }
    }

    private void flushText(TextFlow flow, StringBuilder buf) {
        if (buf.length() > 0) {
            Text t = new Text(buf.toString());
            t.getStyleClass().add("chat-text");
            flow.getChildren().add(t);
            buf.setLength(0);
        }
    }

    private Text boldSpan(String s) {
        Text t = new Text(s);
        t.getStyleClass().add("chat-bold");
        return t;
    }

    private Text italicSpan(String s) {
        Text t = new Text(s);
        t.getStyleClass().add("chat-italic");
        return t;
    }

    private Text strikeSpan(String s) {
        Text t = new Text(s);
        t.getStyleClass().add("chat-strikethrough");
        return t;
    }

    private Text codeSpan(String s) {
        Text t = new Text(s);
        t.getStyleClass().add("chat-inline-code");
        return t;
    }

    private Text linkSpan(String text, String url) {
        Text t = new Text(text);
        t.getStyleClass().add("chat-link");
        t.setOnMouseClicked(e -> {
            try {
                java.awt.Desktop.getDesktop().browse(new java.net.URI(url));
            } catch (Exception ignored) {}
        });
        return t;
    }

    // ════════════════════════════════════════════════════════════
    // 动画 & 工具
    // ════════════════════════════════════════════════════════════

    private void addWithFade(Node node) {
        node.setOpacity(0);
        // 插入到 loadingIndicator 前面
        int insertIdx = chatContainer.getChildren().size() - 1; // before loading
        if (insertIdx < 0) insertIdx = 0;
        chatContainer.getChildren().add(insertIdx, node);

        FadeTransition ft = new FadeTransition(Duration.millis(300), node);
        ft.setFromValue(0);
        ft.setToValue(1);
        ft.setOnFinished(e -> scrollToBottom());
        ft.play();
    }

    private void scrollToBottom() {
        Platform.runLater(() -> scrollPane.setVvalue(1.0));
    }

    public Parent getPane() {
        return root;
    }

    public void setPopupMode() {
        root.getStyleClass().add("chat-root");
    }

    // ════════════════════════════════════════════════════════════
    // 命令历史导航（↑↓ 键）
    // ════════════════════════════════════════════════════════════

    private void recallHistory(int direction) {
        if (cmdHistory.isEmpty()) return;

        if (historyIdx == cmdHistory.size() && direction < 0) {
            // 从末尾开始，保存当前草稿
            draftBeforeRecall = inputArea.getText();
        }
        if (historyIdx == -1 && direction > 0) {
            // 已在最早位置，不能再往前
            return;
        }

        historyIdx += direction;
        if (historyIdx < 0) historyIdx = 0;
        if (historyIdx > cmdHistory.size()) historyIdx = cmdHistory.size();

        if (historyIdx < cmdHistory.size()) {
            inputArea.setText(cmdHistory.get(historyIdx));
        } else {
            // 回到当前草稿
            inputArea.setText(draftBeforeRecall);
        }
        inputArea.positionCaret(inputArea.getText().length());
    }

}
