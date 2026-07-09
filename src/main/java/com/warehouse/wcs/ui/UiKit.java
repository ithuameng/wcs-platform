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
        if (status == null) return "N/A";
        switch (status) {
            case 0: return "0:INIT(初始化)";
            case 1: return "1:已分解";
            case 2: return "2:已派发";
            case 3: return "3:任务中";
            case 4: return "4:已完成";
            case 5: return "5:已取消";
            case 6: return "6:异常";
            default: return status.toString();
        }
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
