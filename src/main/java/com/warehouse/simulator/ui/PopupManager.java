package com.warehouse.simulator.ui;

import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;

/**
 * 弹窗管理器 — 从 GuiMain 抽出的通用弹窗创建/显示模板方法。
 * <p>
 * 消除 4 个弹窗方法中完全相同的创建逻辑重复。
 */
public final class PopupManager {

    private PopupManager() {}

    /**
     * 懒加载创建并显示弹窗，或直接弹出现有弹窗。
     *
     * @param holder   弹窗引用持有者（传入数组 [0] 为当前引用）
     * @param title    窗口标题
     * @param panel    面板内容
     * @param width    窗口宽度
     * @param height   窗口高度
     * @param icon     窗口图标（可选，null 则不加）
     * @param cssPath  CSS 样式表路径（如 "style.css"）
     * @param onShow   每次显示前的回调（可选，null 则不执行）
     */
    public static void showOrCreate(Stage[] holder, String title, Pane panel,
                                     double width, double height, Image icon,
                                     String cssPath, Runnable onShow) {
        if (holder[0] == null) {
            Stage popup = new Stage();
            popup.setTitle(title);
            if (icon != null) {
                popup.getIcons().add(icon);
            }
            Scene scene = new Scene(panel, width, height);
            if (cssPath != null) {
                scene.getStylesheets().add(PopupManager.class.getResource(cssPath).toExternalForm());
            }
            popup.setScene(scene);
            popup.setOnCloseRequest(e -> { /* just hide, don't dispose */ });
            holder[0] = popup;
        }
        if (onShow != null) {
            onShow.run();
        }
        holder[0].show();
        holder[0].toFront();
    }
}
