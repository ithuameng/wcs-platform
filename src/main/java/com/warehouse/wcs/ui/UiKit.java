package com.warehouse.wcs.ui;

import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

/**
 * UI 工具集 —— 消除各面板间重复的辅助方法。
 * <p>
 * 提供统一的 badge、kvLabel、formatJson、颜色/文本工具等。
 */
public final class UiKit {

    private UiKit() {}

    // ==================== 徽章 ====================

    /** 单色徽章：背景=color+22（半透明），文字=color */
    public static Label badge(String text, String color) {
        Label b = new Label(" " + text + " ");
        b.setStyle("-fx-background-color: " + color + "22; -fx-text-fill: " + color
                + "; -fx-font-size: 10px; -fx-font-weight: bold; "
                + "-fx-background-radius: 4; -fx-padding: 1 6;");
        return b;
    }

    /** 双色徽章：bgColor=背景，textColor=文字 */
    public static Label badge(String text, String bgColor, String textColor) {
        Label b = new Label(" " + text + " ");
        b.setStyle("-fx-background-color: " + bgColor + "; -fx-text-fill: " + textColor
                + "; -fx-font-size: 10px; -fx-font-weight: bold; "
                + "-fx-background-radius: 4; -fx-padding: 1 6;");
        return b;
    }

    // ==================== 键值对标签 ====================

    public static Label kvLabel(String key, String value, String color) {
        Label l = new Label(key + ": " + value);
        l.setStyle("-fx-text-fill: " + color + "; -fx-font-size: 11px;");
        return l;
    }

    // ==================== JSON 格式化 ====================

    public static String formatJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "";
        try {
            return cn.hutool.json.JSONUtil.toJsonPrettyStr(
                    cn.hutool.json.JSONUtil.parse(raw));
        } catch (Exception e) {
            return raw;
        }
    }

    // ==================== 颜色工具 ====================

    public static String toHex(Color color) {
        int r = (int) (color.getRed() * 255);
        int g = (int) (color.getGreen() * 255);
        int b = (int) (color.getBlue() * 255);
        return String.format("#%02x%02x%02x", r, g, b);
    }

    /** 任务类型 → 颜色 */
    public static Color getTypeColor(String type) {
        if (type == null) return Color.web("#64748b");
        if (type.contains("入库")) return Color.web("#4ade80");
        if (type.contains("出库")) return Color.web("#60a5fa");
        if (type.contains("补空架")) return Color.web("#f472b6");
        if (type.contains("移库")) return Color.web("#fbbf24");
        return Color.web("#64748b");
    }

    // ==================== 文本工具 ====================

    public static String agvStatusText(Integer status) {
        if (status == null) return "未下发";
        switch (status) {
            case 0: return "init";
            case 1: return "已分解";
            case 2: return "已派发";
            case 3: return "任务中";
            case 4: return "已完成";
            case 5: return "已取消";
            case 6: return "异常";
            default: return status.toString();
        }
    }

    /** RCS/AGV 执行状态 → 颜色（与 agvStatusText 一一对应） */
    public static String agvStatusColor(Integer status) {
        if (status == null) return "#94a3b8"; // 未下发 slate-400
        switch (status) {
            case 0: return "#94a3b8"; // init 石板灰
            case 1: return "#38bdf8"; // 已分解 天蓝 sky-400
            case 2: return "#818cf8"; // 已派发 靛蓝 indigo-400
            case 3: return "#fbbf24"; // 任务中 琥珀金 amber-400
            case 4: return "#34d399"; // 已完成 翠绿 emerald-400
            case 5: return "#a78bfa"; // 已取消 紫 violet-400
            case 6: return "#f87171"; // 异常 红 red-400
            default: return "#94a3b8";
        }
    }

    /**
     * RCS/AGV 执行状态纯文字标签（仅状态色文字，无背景/边框）。
     * 用于步骤行直接展示 0~6 状态。
     */
    public static Label agvStatusBadge(Integer status) {
        String color = agvStatusColor(status);
        Label label = new Label(agvStatusText(status));
        label.setStyle(String.format(
                "-fx-text-fill: %s; -fx-font-size: 11px; -fx-font-weight: bold; "
                        + "-fx-font-family: 'Consolas', 'Microsoft YaHei', monospace;", color));
        return label;
    }

    public static String formatDuration(long totalSeconds) {
        if (totalSeconds < 0) return "-";
        long h = totalSeconds / 3600;
        long m = (totalSeconds % 3600) / 60;
        long s = totalSeconds % 60;
        if (h > 0) return String.format("%d:%02d:%02d", h, m, s);
        if (m > 0) return String.format("%d分%02d秒", m, s);
        return s + "秒";
    }

    public static String nvl(String s) {
        return s != null ? s : "-";
    }

    public static String truncateStr(String s, int maxLen) {
        if (s == null) return "-";
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }

    /** 创建带样式的 Region */
    public static Region region(String style) {
        Region r = new Region();
        r.setStyle(style);
        return r;
    }
}
