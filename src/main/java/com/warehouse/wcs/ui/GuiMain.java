package com.warehouse.wcs.ui;

import com.warehouse.wcs.config.AgvFleetConfig;
import com.warehouse.wcs.config.SpringContextHolder;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.constant.TaskType;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.service.pool.ActiveChannelManager;
import com.warehouse.wcs.service.pool.OrderPoolService;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.replenish.AutoReplenishScheduler;
import com.warehouse.wcs.service.config.SceneConfigService;
import com.warehouse.wcs.service.config.ZoneTypeConfigService;
import com.warehouse.wcs.service.config.AisleDockConfigService;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.wms.WmsTaskService;
import com.warehouse.wcs.service.orchestration.TaskOrchestrator;
import com.warehouse.wcs.service.orchestration.OrderPoolOrchestrator;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * JavaFX GUI 主入口（集成 Spring Boot）。
 * <p>
 * 从 Spring 容器获取所有业务 Bean，不再手动 new。
 * 启动画面已拆分到 {@link SplashScreen}，图标工厂拆分到 {@link AppIconFactory}，
 * 弹窗管理拆分到 {@link PopupManager}。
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
    private OrderPoolPanel orderPoolPanel;
    private MiniOrderPoolPanel miniOrderPoolPanel;

    // 弹窗
    private final Stage[] taskHistoryPopup = {null};
    private final Stage[] apiLogPopup = {null};
    private final Stage[] wmsCallbackPopup = {null};
    private final Stage[] orderPoolPopup = {null};
    private WmsCallbackPanel wmsCallbackPanel;

    // 主窗口引用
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
    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        SplashScreen.show(() -> initMainUI(primaryStage));
    }

    private void initMainUI(Stage primaryStage) {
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
        primaryStage.getIcons().add(AppIconFactory.createAppIcon());

        Platform.setImplicitExit(false);
        setupSystemTray();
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
        positionManagePanel = new PositionManagePanel(positionService, zoneTypeConfigService, aisleDockConfigService, taskPlanStore, () -> {});
        VBox leftPanel = new VBox(3);
        leftPanel.setStyle("-fx-background-color: " + ThemeConstants.BG_PANEL + ";");
        leftPanel.getChildren().add(positionManagePanel.getPane());
        VBox.setVgrow(positionManagePanel.getPane(), Priority.ALWAYS);

        // === 右侧：任务模块 ===
        VBox rightPanel = new VBox(5);
        rightPanel.setPadding(new javafx.geometry.Insets(5));
        rightPanel.setStyle("-fx-background-color: " + ThemeConstants.BG_PANEL + ";");

        wmsTaskPanel = new WmsTaskPanel(this::onBatchDispatch);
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

        if (sceneConfigService != null) {
            sceneConfigService.setOnSyncCallback(() ->
                    Platform.runLater(() -> controlPanel.refreshReplenishToggle()));
        }

        miniOrderPoolPanel = new MiniOrderPoolPanel(orderPoolService, accumulationTimer, activeChannelManager);

        VBox wmsColumn = new VBox(3);
        wmsColumn.setPrefWidth(420);
        wmsColumn.setMinWidth(420);   // 防止任务监控面板长错误文本挤压此列
        wmsColumn.getChildren().addAll(wmsTaskPanel.getPane(), miniOrderPoolPanel.getPane());
        VBox.setVgrow(miniOrderPoolPanel.getPane(), Priority.ALWAYS);

        HBox topRow = new HBox(5);
        HBox.setHgrow(taskMonitorPanel.getPane(), Priority.ALWAYS);
        topRow.getChildren().addAll(wmsColumn, taskMonitorPanel.getPane());

        rightPanel.getChildren().addAll(topRow, controlPanel.getPane());
        VBox.setVgrow(topRow, Priority.ALWAYS);

        SplitPane root = new SplitPane(leftPanel, rightPanel);
        root.setDividerPosition(0, DEFAULT_DIVIDER_POSITION);
        root.setStyle("-fx-background-color: " + ThemeConstants.BG_PANEL + "; -fx-box-border: transparent;");

        root.skinProperty().addListener((obs, oldSkin, newSkin) -> {
            if (newSkin != null) {
                javafx.application.Platform.runLater(() -> {
                    for (javafx.scene.Node divider : root.lookupAll(".split-pane-divider")) {
                        divider.setOnMouseClicked(e -> {
                            if (e.getClickCount() == 2) {
                                if (e.getButton() == MouseButton.PRIMARY) {
                                    root.setDividerPosition(0, MAX_DIVIDER_POSITION);
                                } else if (e.getButton() == MouseButton.SECONDARY) {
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

    // ==================== 标题栏链接 ====================

    private Label makeConfigLink() {
        Label lbl = new Label("接驳位配置");
        lbl.setStyle("-fx-text-fill: " + ThemeConstants.TEXT_DARK + "; -fx-font-size: 11px; -fx-cursor: hand;");
        lbl.setOnMouseEntered(e -> lbl.setStyle(
                "-fx-text-fill: " + ThemeConstants.ACCENT_BLUE + "; -fx-font-size: 11px; -fx-cursor: hand; -fx-underline: true;"));
        lbl.setOnMouseExited(e -> lbl.setStyle(
                "-fx-text-fill: " + ThemeConstants.TEXT_DARK + "; -fx-font-size: 11px; -fx-cursor: hand;"));
        lbl.setOnMouseClicked(e -> openConfigPage());
        return lbl;
    }

    private void openConfigPage() {
        try {
            java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
            if (desktop.isSupported(java.awt.Desktop.Action.BROWSE)) {
                desktop.browse(new java.net.URI("http://localhost:12000/aisle-dock-config.html"));
                return;
            }
        } catch (Exception ignored) {
        }
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) {
                Runtime.getRuntime().exec(new String[]{"cmd", "/c", "start", "", "http://localhost:12000/aisle-dock-config.html"});
            } else if (os.contains("mac")) {
                Runtime.getRuntime().exec(new String[]{"open", "http://localhost:12000/aisle-dock-config.html"});
            } else {
                Runtime.getRuntime().exec(new String[]{"xdg-open", "http://localhost:12000/aisle-dock-config.html"});
            }
        } catch (Exception ex) {
            DialogUtil.warn(null, "打开失败",
                    "无法打开配置页面，请手动访问 http://localhost:12000/aisle-dock-config.html\n" + ex.getClass().getName());
        }
    }

    private Label makeQueryLink(String text, Runnable onClick) {
        Label lbl = new Label(text);
        lbl.setStyle("-fx-text-fill: " + ThemeConstants.TEXT_DARK + "; -fx-font-size: 11px; -fx-cursor: hand;");
        lbl.setOnMouseEntered(e -> lbl.setStyle(
                "-fx-text-fill: " + ThemeConstants.ACCENT_BLUE + "; -fx-font-size: 11px; -fx-cursor: hand; -fx-underline: true;"));
        lbl.setOnMouseExited(e -> lbl.setStyle(
                "-fx-text-fill: " + ThemeConstants.TEXT_DARK + "; -fx-font-size: 11px; -fx-cursor: hand;"));
        lbl.setOnMouseClicked(e -> onClick.run());
        return lbl;
    }

    // ==================== 弹窗（使用 PopupManager） ====================

    private void showTaskHistoryPopup() {
        taskHistoryPanel.setPopupMode();
        PopupManager.showOrCreate(taskHistoryPopup, "任务历史查询", taskHistoryPanel.getPane(),
                1110, 740, AppIconFactory.createAppIcon(), "style.css", null);
    }

    private void showApiLogPopup() {
        apiLogPanel.setPopupMode();
        PopupManager.showOrCreate(apiLogPopup, "接口调用日志", apiLogPanel.getPane(),
                1110, 740, AppIconFactory.createAppIcon(), "style.css", null);
    }

    private void showWmsCallbackPopup() {
        wmsCallbackPanel.setPopupMode();
        PopupManager.showOrCreate(wmsCallbackPopup, "WMS 回调记录", wmsCallbackPanel.getPane(),
                1110, 740, AppIconFactory.createAppIcon(), "style.css", null);
    }

    private void showOrderPoolPopup() {
        if (orderPoolPanel == null) {
            orderPoolPanel = new OrderPoolPanel(orderPoolService, accumulationTimer,
                    activeChannelManager, orderPoolOrchestrator);
            orderPoolPanel.setPopupMode();
        }
        PopupManager.showOrCreate(orderPoolPopup, "蓄单池监控", orderPoolPanel.getPane(),
                1110, 780, AppIconFactory.createAppIcon(), "style.css", () -> orderPoolPanel.refresh());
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
        if (!running) return;
        taskMonitorPanel.refresh();
        controlPanel.refresh(agvTaskQueue, running);
        positionManagePanel.refreshGrid();
        if (orderPoolPanel != null && orderPoolPopup[0] != null && orderPoolPopup[0].isShowing()) {
            orderPoolPanel.refresh();
        }
        if (miniOrderPoolPanel != null) {
            miniOrderPoolPanel.refresh();
        }
    }

    // ==================== 业务操作回调 ====================

    private void onBatchDispatch(List<WmsTaskPanel.PendingTask> tasks) {
        if (tasks == null || tasks.isEmpty()) return;

        boolean orderPoolEnabled = orderPoolOrchestrator != null
                && orderPoolOrchestrator.isEnabled()
                && orderPoolService != null
                && sceneConfigService != null
                && sceneConfigService.getActiveScene() != null
                && sceneConfigService.getActiveScene().isOrderPoolEnabled();

        for (WmsTaskPanel.PendingTask pt : tasks) {
            String taskTypeStr = pt.taskType;
            TaskType taskType = TaskType.fromDisplayName(taskTypeStr);
            String taskNo = pt.taskNo;
            String fromCode = pt.fromCode;
            String toCode = pt.toCode;

            dispatchExecutor.submit(() -> {
                try {
                    validateTaskPositions(taskType, taskNo, fromCode, toCode);

                    String effectiveToCode = (taskType == TaskType.OUTBOUND) ? null : toCode;

                    boolean shouldPool = orderPoolEnabled
                            && (taskType == TaskType.INBOUND || taskType == TaskType.OUTBOUND);

                    if (shouldPool) {
                        String storageAisleCode = null;
                        if (taskType == TaskType.INBOUND) {
                            storageAisleCode = positionService.getAisleCode(effectiveToCode);
                        } else {
                            // 出库：以源存储位所属巷道为准
                            storageAisleCode = positionService.getAisleCode(fromCode);
                            effectiveToCode = taskOrchestrator.preAllocateOutboundBuffer(fromCode, taskNo);
                            if (effectiveToCode == null) {
                                if (tryVacateFromUI(taskNo)) {
                                    Platform.runLater(() -> wmsTaskPanel.showError(
                                            "任务 [" + taskNo + "] 发起失败: 出库缓存区已满，已下发腾位任务清理缓存位，请稍后重试"));
                                    return;
                                }
                                System.err.println("[GUI] 出库任务预分配目标位置失败: 无可用 OUTBOUND_BUFFER 位置 (taskNo=" + taskNo + ")");
                                Platform.runLater(() -> wmsTaskPanel.showError(
                                        "任务 [" + taskNo + "] 预分配失败: 无可用出库缓存区位置"));
                                return;
                            }
                        }

                        if (storageAisleCode == null) {
                            System.err.println("[GUI] 无法获取任务所属巷道，直接编排: " + taskNo);
                        } else {
                            PooledOrder order = new PooledOrder(
                                    taskNo, taskType.getPoolCode(), fromCode, effectiveToCode,
                                    storageAisleCode, 99, TaskSource.SYSTEM, pt.maxHeight);
                            if (orderPoolService.addOrder(order)) {
                                System.out.println("[GUI] 任务已入蓄单池: " + taskNo
                                        + " (" + taskTypeStr + ", toCode=" + effectiveToCode + ", 巷道: " + storageAisleCode + ")");
                                return;
                            } else {
                                if (taskType == TaskType.OUTBOUND && effectiveToCode != null) {
                                    positionService.rollbackPositionsByTaskNo(taskNo);
                                }
                                System.err.println("[GUI] 蓄单池入池失败（可能重复），直接编排: " + taskNo);
                            }
                        }
                    }

                    // 直接编排
                    TaskPlan plan = null;
                    switch (taskType) {
                        case INBOUND:
                            plan = taskOrchestrator.buildInboundPlan(taskNo, fromCode, effectiveToCode);
                            if (plan != null) {
                                plan.setMaxHeightOnLastStep(pt.maxHeight);  // 最大堆高写入最后一步（CARRY）
                            }
                            break;
                        case OUTBOUND:
                            plan = taskOrchestrator.buildOutboundPlan(taskNo, fromCode, null);
                            if (plan == null) {
                                if (tryVacateFromUI(taskNo)) {
                                    Platform.runLater(() -> wmsTaskPanel.showError(
                                            "任务 [" + taskNo + "] 发起失败: 出库缓存区已满，已下发腾位任务清理缓存位，请稍后重试"));
                                    return;
                                }
                            }
                            break;
                        case MOVE:
                            plan = taskOrchestrator.buildMovePlan(taskNo, fromCode, effectiveToCode);
                            break;
                        default:
                            System.err.println("[GUI] 未知任务类型: " + taskTypeStr);
                            return;
                    }

                    if (plan == null) {
                        String failSummary = taskOrchestrator.getLastFailureSummary();
                        System.err.println("[GUI] 任务编排失败: " + taskNo + " - " + failSummary);
                        Platform.runLater(() -> wmsTaskPanel.showError("任务 [" + taskNo + "] 编排失败: " + failSummary));
                        return;
                    }

                    plan.setSource(TaskSource.SYSTEM);

                    if (!taskPlanStore.savePlan(plan)) {
                        System.err.println("[GUI] 任务持久化失败: " + taskNo);
                        return;
                    }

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
                    String errorMsg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                    Platform.runLater(() -> wmsTaskPanel.showError("任务 [" + taskNo + "] 下发失败: " + errorMsg));
                }
            });
        }
    }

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
        plan.setSource(TaskSource.SYSTEM);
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

    private void validateTaskPositions(TaskType taskType, String taskNo,
                                        String fromCode, String toCode) {
        // 重复校验（所有类型共用）
        if (taskPlanStore.exists(taskNo)) {
            throw new RuntimeException("任务号重复，已存在执行中: " + taskNo);
        }

        Position fromPos = positionService.getPosition(fromCode);
        if (fromPos == null) {
            throw new RuntimeException(taskType.getDisplayName() + "源位置不存在: " + fromCode);
        }

        switch (taskType) {
            case INBOUND:
                if (fromPos.getZoneType() != ZoneType.INBOUND_BUFFER
                        && fromPos.getZoneType() != ZoneType.OUTBOUND_BUFFER
                        && fromPos.getZoneType() != ZoneType.OUTBOUND_RACK_BUFFER) {
                    throw new RuntimeException(String.format(
                            "入库源位置区域错误: %s (所属区域=%s, 期望=%s / %s / %s)",
                            fromCode, fromPos.getZoneType().getCode(),
                            ZoneType.INBOUND_BUFFER.getCode(), ZoneType.OUTBOUND_BUFFER.getCode(),
                            ZoneType.OUTBOUND_RACK_BUFFER.getCode()));
                }
                if (fromPos.getState() != PositionState.HAS_RACK_GOODS) {
                    throw new RuntimeException(String.format(
                            "入库源位置状态不满足: %s (当前=%s, 期望=%s)",
                            fromCode, fromPos.getState().getDesc(), PositionState.HAS_RACK_GOODS.getDesc()));
                }
                // 校验目标位置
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
            case OUTBOUND:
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
            case MOVE:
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
                Position toPosMove = positionService.getPosition(toCode);
                if (toPosMove == null) {
                    throw new RuntimeException("移库目标位置不存在: " + toCode);
                }
                if (toPosMove.getZoneType() != ZoneType.STORAGE) {
                    throw new RuntimeException(String.format(
                            "移库目标位置区域错误: %s (所属区域=%s, 期望=%s)",
                            toCode, toPosMove.getZoneType().getCode(), ZoneType.STORAGE.getCode()));
                }
                if (toPosMove.getState() != PositionState.FREE) {
                    throw new RuntimeException(String.format(
                            "移库目标位置状态不满足: %s (当前=%s, 期望=%s)",
                            toCode, toPosMove.getState().getDesc(), PositionState.FREE.getDesc()));
                }
                return;
        }
    }

    // ==================== 系统关闭 ====================

    private void onShutdown() {
        running = false;
        if (refreshThread != null) refreshThread.interrupt();
        shutdownDispatchExecutor();
        System.out.println("[GUI] 系统已关闭");
    }

    private void confirmShutdown() {
        boolean ok = DialogUtil.confirmDanger(
                primaryStage, "确认退出",
                "确定要退出系统吗？\n退出后 AGV 任务调度将停止，未完成任务将在下次启动时恢复。");
        if (ok) {
            shutdown();
        }
    }

    private void shutdown() {
        if (!shutdownGuard.compareAndSet(false, true)) {
            return;
        }
        System.out.println("[GUI] 正在关闭系统...");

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

        if (trayIcon != null) {
            SystemTray.getSystemTray().remove(trayIcon);
        }

        Platform.exit();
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

    // ==================== 系统托盘 ====================

    private void setupSystemTray() {
        try {
            java.awt.image.BufferedImage trayImage = AppIconFactory.createTrayIconImage();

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
}
