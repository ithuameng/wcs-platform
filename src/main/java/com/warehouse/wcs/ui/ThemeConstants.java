package com.warehouse.wcs.ui;

import javafx.scene.paint.Color;

/**
 * 全局主题色常量 — 暗黑 Cyberpunk 风格统一配色。
 * <p>
 * 所有 UI 组件都应从此处引用颜色，而非各自定义或硬编码 hex 字符串。
 * 使用时：{@code setStyle("-fx-text-fill: " + ThemeConstants.ACCENT_BLUE + ";")}
 * 或：{@code Color.web(ThemeConstants.ACCENT_BLUE)}
 */
public final class ThemeConstants {

    private ThemeConstants() {}

    // ==================== 背景色 ====================

    /** 最深底色 — 页面/面板根背景 */
    public static final String BG_DEEPEST   = "#060b14";
    /** 主面板底色 */
    public static final String BG_PANEL     = "#0b0e17";
    /** 卡片/组件底色 */
    public static final String BG_CARD      = "#0f172a";
    /** 卡片内部区域 / 输入框底色 */
    public static final String BG_CARD_INNER = "#1e293b";
    /** 进度条轨道底色 */
    public static final String BG_BAR       = "#334155";
    /** Splash 背景 */
    public static final String BG_SPLASH    = "#0b1120";

    // ==================== 边框色 ====================

    public static final String BORDER_DIM   = "#1e293b";
    public static final String BORDER_BRIGHT = "#1a2a40";

    // ==================== 文字色 ====================

    public static final String TEXT_PRIMARY   = "#f1f5f9";
    public static final String TEXT_SECONDARY = "#94a3b8";
    public static final String TEXT_MUTED     = "#64748b";
    public static final String TEXT_DARK      = "#475569";

    // ==================== 功能强调色 ====================

    /** 主蓝色 — 链接、高亮、信息 */
    public static final String ACCENT_BLUE   = "#38bdf8";
    /** 绿色 — 成功、运行中、可用（柔化版 mint-green，暗色背景下更舒适） */
    public static final String ACCENT_GREEN  = "#4ade80";
    /** 琥珀色 — 等待、警告、倒计时 */
    public static final String ACCENT_AMBER  = "#f59e0b";
    /** 红色 — 错误、失败、危险 */
    public static final String ACCENT_RED    = "#ef4444";
    /** 紫色 — 特殊标记 */
    public static final String ACCENT_PURPLE = "#8b5cf6";

    // ==================== 巷道分布色板（8色） ====================

    public static final String[] AISLE_COLORS = {
            "#60a5fa", "#2dd4bf", "#818cf8", "#fbbf24",
            "#f472b6", "#38bdf8", "#a78bfa", "#94a3b8"
    };

    // ==================== 弹窗/对话框 ====================

    public static final String DIALOG_BG           = "#141b2b";
    public static final String DIALOG_BORDER       = "#1e2d45";
    public static final String DIALOG_OVERLAY      = "rgba(0,0,0,0.55)";
    public static final String BTN_PRIMARY_BG      = "#1e3a5f";
    public static final String BTN_PRIMARY_TEXT    = "#60a5fa";
    public static final String BTN_CANCEL_BG       = "#1e293b";
    public static final String BTN_CANCEL_TEXT     = "#94a3b8";
    public static final String BTN_DANGER_BG       = "#7c2d12";
    public static final String BTN_DANGER_TEXT     = "#f97316";
    public static final String BTN_SUCCESS_BG      = "#166534";
    public static final String BTN_SUCCESS_TEXT    = "#4ade80";

    // ==================== 状态胶囊专用色 ====================

    public static final String PILL_ACTIVE_BG      = "#0a3622";
    public static final String PILL_COUNTDOWN_BG   = "#451a03";
    /** 就绪态 pill 背景 — 比 active 更透亮，降低突兀感 */
    public static final String PILL_READY_BG       = "#0a2e1f";

    // ==================== 版本标签 ====================

    public static final String TAG_VERSION_BG      = "#1e3a5f";
    public static final String TAG_VERSION_TEXT    = "#60a5fa";
    public static final String TAG_DEV_BG          = "#052e16";
    public static final String TAG_DEV_TEXT        = "#4ade80";

    // ==================== 任务路径连线 ====================

    /** 路径主色（cyan，高亮流动段） */
    public static final String PATH_CYAN        = "#06b6d4";
    /** 路径浅 cyan（渐变终点 / 箭头 / 节点） */
    public static final String PATH_CYAN_LIGHT  = "#67e8f9";
    /** 路径深 cyan（光晕 / 底层） */
    public static final String PATH_CYAN_DARK   = "#0891b2";
    /** 路径柔 cyan（已完成段 / 待执行段描边） */
    public static final String PATH_CYAN_SOFT   = "#22d3ee";
    /** 路径极浅 cyan（箭头描边） */
    public static final String PATH_CYAN_PALE   = "#cffafe";
    /** 路径潜伏AGV配色（橙系，与底部 AGV 忙色一致） */
    public static final String PATH_LATENT      = "#f59e0b";
    public static final String PATH_LATENT_LIGHT = "#fbbf24";
    public static final String PATH_LATENT_DARK = "#b45309";
    public static final String PATH_LATENT_SOFT = "#fcd34d";
    public static final String PATH_LATENT_PALE = "#fef3c7";
    /** 路径成功 / 终点色（绿） */
    public static final String PATH_GREEN       = "#4ade80";
    public static final String PATH_GREEN_LIGHT = "#bbf7d0";
    /** 路径失败色（红） */
    public static final String PATH_RED         = "#ef4444";
    public static final String PATH_RED_LIGHT   = "#fca5a5";
    public static final String PATH_RED_PALE    = "#fecaca";

    // ==================== 转换工具 ====================

    /** 将 hex 字符串转为 JavaFX Color（供需要 Color 对象的场景使用） */
    public static Color color(String hex) {
        return Color.web(hex);
    }

    /** 将 hex 字符串转为带透明度的 JavaFX Color */
    public static Color color(String hex, double opacity) {
        return Color.web(hex, opacity);
    }
}
