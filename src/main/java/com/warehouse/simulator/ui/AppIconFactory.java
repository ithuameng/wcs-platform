package com.warehouse.simulator.ui;

import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import java.awt.image.BufferedImage;

/**
 * 应用图标工厂 — 从 GuiMain 拆分出来的独立图标生成器。
 * <p>
 * 提供 32x32 的 AGV 仓库小车图标（用于窗口标题栏）和 16x16 托盘图标。
 */
public final class AppIconFactory {

    private AppIconFactory() {}

    /**
     * 绘制应用图标：俯视视角的 AGV 仓库小车（32x32）
     * 用 WritableImage + PixelWriter 逐像素绘制
     */
    public static Image createAppIcon() {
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

        // ---- 逐像素绘制 ----
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {

                // 1. 圆角裁剪：四角透明
                int r = 5;
                int cornerDist = 0;
                if (x < r && y < r)           cornerDist = dist(x, y, r, r);
                else if (x >= s - r && y < r) cornerDist = dist(x, y, s - 1 - r, r);
                else if (x < r && y >= s - r) cornerDist = dist(x, y, r, s - 1 - r);
                else if (x >= s - r && y >= s - r) cornerDist = dist(x, y, s - 1 - r, s - 1 - r);

                if (cornerDist > r) {
                    pw.setArgb(x, y, 0x00000000);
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
                    if (d <= 2) {
                        onWheel = true;
                        if (d <= 1) {
                            pw.setArgb(x, y, WHEEL_IN);
                        } else {
                            pw.setArgb(x, y, WHEEL_OUT);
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
     * 生成 16x16 的托盘图标（深蓝底 + 青色 AGV 轮廓）
     */
    public static BufferedImage createTrayIconImage() {
        int s = 16;
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                java.awt.RenderingHints.VALUE_ANTIALIAS_ON);

        g.setColor(new java.awt.Color(0x1a, 0x1a, 0x2e));
        g.fillRoundRect(0, 0, s, s, 4, 4);

        g.setColor(new java.awt.Color(0x00, 0xd4, 0xff));
        g.fillRoundRect(2, 8, 12, 6, 2, 2);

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
}
