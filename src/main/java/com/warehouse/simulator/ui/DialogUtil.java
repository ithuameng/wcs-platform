package com.warehouse.simulator.ui;

import javafx.animation.FadeTransition;
import javafx.animation.ScaleTransition;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.concurrent.CompletableFuture;

/**
 * 统一现代化弹窗工具（深色科技风）
 * <p>
 * 替代 JavaFX 原生 Alert，统一样式与应用深色主题一致。
 */
public class DialogUtil {

    // 引用的主题常量（统一入口 ThemeConstants）
    private static final String BG            = ThemeConstants.DIALOG_BG;
    private static final String BORDER        = ThemeConstants.DIALOG_BORDER;
    private static final String TITLE_COLOR   = "#e2e8f0";
    private static final String BODY_COLOR    = ThemeConstants.TEXT_SECONDARY;
    private static final String OVERLAY_BG    = ThemeConstants.DIALOG_OVERLAY;

    // 按钮色
    private static final String BTN_PRIMARY_BG = ThemeConstants.BTN_PRIMARY_BG;
    private static final String BTN_PRIMARY_TEXT = ThemeConstants.BTN_PRIMARY_TEXT;
    private static final String BTN_CANCEL_BG  = ThemeConstants.BTN_CANCEL_BG;
    private static final String BTN_CANCEL_TEXT = ThemeConstants.BTN_CANCEL_TEXT;
    private static final String BTN_DANGER_BG  = ThemeConstants.BTN_DANGER_BG;
    private static final String BTN_DANGER_TEXT = ThemeConstants.BTN_DANGER_TEXT;
    private static final String BTN_SUCCESS_BG = ThemeConstants.BTN_SUCCESS_BG;
    private static final String BTN_SUCCESS_TEXT = ThemeConstants.BTN_SUCCESS_TEXT;

    // 图标色
    private static final String ICON_INFO  = ThemeConstants.BTN_PRIMARY_TEXT;
    private static final String ICON_WARN  = ThemeConstants.ACCENT_AMBER;
    private static final String ICON_ERROR = ThemeConstants.ACCENT_RED;

    /** 确认弹窗（通用），返回 true=确认 */
    public static boolean confirm(Window owner, String title, String message) {
        return confirm(owner, title, message, "确认", "取消", false);
    }

    /** 确认弹窗（危险操作），返回 true=确认 */
    public static boolean confirmDanger(Window owner, String title, String message) {
        return confirm(owner, title, message, "确认", "取消", true);
    }

    /** 确认弹窗，返回 true=确认 */
    public static boolean confirm(Window owner, String title, String message,
                                   String confirmText, String cancelText, boolean danger) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.initOwner(owner);
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.setTitle(title);

        VBox root = new VBox(0);
        root.setStyle("-fx-background-color: " + BG + "; "
                + "-fx-border-color: " + BORDER + "; -fx-border-width: 1; "
                + "-fx-border-radius: 10; -fx-background-radius: 10; "
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.6), 20, 0, 0, 8);");

        // ── 标题栏 ──
        HBox titleBar = new HBox();
        titleBar.setPadding(new javafx.geometry.Insets(18, 20, 0, 20));
        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-text-fill: " + TITLE_COLOR + "; -fx-font-size: 15px; -fx-font-weight: bold;");
        titleBar.getChildren().add(titleLabel);

        // ── 内容 ──
        VBox body = new VBox();
        body.setPadding(new javafx.geometry.Insets(12, 20, 18, 20));
        body.setMaxWidth(440);
        body.setMinWidth(360);

        // 多行消息支持
        String[] lines = message.split("\n");
        for (String line : lines) {
            if (line.isEmpty()) {
                Region spacer = new Region();
                spacer.setPrefHeight(6);
                body.getChildren().add(spacer);
            } else {
                Label lbl = new Label(line);
                lbl.setWrapText(true);
                lbl.setStyle("-fx-text-fill: " + BODY_COLOR + "; -fx-font-size: 13px; -fx-line-spacing: 4;");
                body.getChildren().add(lbl);
            }
        }

        // ── 按钮栏 ──
        HBox btnBar = new HBox(10);
        btnBar.setPadding(new javafx.geometry.Insets(10, 20, 16, 20));
        btnBar.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);

        Button cancelBtn = styledButton(cancelText, BTN_CANCEL_BG, BTN_CANCEL_TEXT, false);
        String confirmBg = danger ? BTN_DANGER_BG : BTN_PRIMARY_BG;
        String confirmTextColor = danger ? BTN_DANGER_TEXT : BTN_PRIMARY_TEXT;
        Button confirmBtn = styledButton(confirmText, confirmBg, confirmTextColor, true);

        cancelBtn.setOnAction(e -> { future.complete(false); stage.close(); });
        confirmBtn.setOnAction(e -> { future.complete(true); stage.close(); });
        stage.setOnCloseRequest(e -> future.complete(false));

        btnBar.getChildren().addAll(cancelBtn, confirmBtn);

        root.getChildren().addAll(titleBar, body, btnBar);
        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets().add(DialogUtil.class.getResource("style.css").toExternalForm());
        // 快捷键：Enter=确认，Esc=取消
        scene.setOnKeyPressed(e -> {
            switch (e.getCode()) {
                case ENTER:  confirmBtn.fire(); break;
                case ESCAPE: cancelBtn.fire(); break;
            }
        });
        stage.setScene(scene);
        stage.setResizable(false);

        animateIn(root, stage);
        confirmBtn.requestFocus();
        stage.showAndWait();
        return future.getNow(false);
    }

    /** 信息提示弹窗 */
    public static void info(Window owner, String title, String message) {
        showAlert(owner, title, message, ICON_INFO, BTN_PRIMARY_BG, BTN_PRIMARY_TEXT, "我知道了");
    }

    /** 警告提示弹窗 */
    public static void warn(Window owner, String title, String message) {
        showAlert(owner, title, message, ICON_WARN, BTN_DANGER_BG, BTN_DANGER_TEXT, "知道了");
    }

    /** 错误提示弹窗 */
    public static void error(Window owner, String title, String message) {
        showAlert(owner, title, message, ICON_ERROR, BTN_DANGER_BG, BTN_DANGER_TEXT, "关闭");
    }

    private static void showAlert(Window owner, String title, String message,
                                   String iconColor, String btnBg, String btnTextColor, String btnText) {
        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.initOwner(owner);
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.setTitle(title);

        VBox root = new VBox(0);
        root.setStyle("-fx-background-color: " + BG + "; "
                + "-fx-border-color: " + BORDER + "; -fx-border-width: 1; "
                + "-fx-border-radius: 10; -fx-background-radius: 10; "
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.6), 20, 0, 0, 8);");

        // ── 标题 + 图标 ──
        HBox titleBar = new HBox(10);
        titleBar.setPadding(new javafx.geometry.Insets(18, 20, 0, 20));
        titleBar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        Circle dot = new Circle(4);
        dot.setFill(Color.web(iconColor));
        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-text-fill: " + TITLE_COLOR + "; -fx-font-size: 15px; -fx-font-weight: bold;");
        titleBar.getChildren().addAll(dot, titleLabel);

        // ── 内容 ──
        VBox body = new VBox();
        body.setPadding(new javafx.geometry.Insets(12, 20, 18, 20));
        body.setMaxWidth(420);
        body.setMinWidth(320);

        String[] lines = message.split("\n");
        for (String line : lines) {
            if (line.isEmpty()) {
                Region spacer = new Region();
                spacer.setPrefHeight(6);
                body.getChildren().add(spacer);
            } else {
                Label lbl = new Label(line);
                lbl.setWrapText(true);
                lbl.setStyle("-fx-text-fill: " + BODY_COLOR + "; -fx-font-size: 13px; -fx-line-spacing: 4;");
                body.getChildren().add(lbl);
            }
        }

        // ── 按钮 ──
        HBox btnBar = new HBox();
        btnBar.setPadding(new javafx.geometry.Insets(10, 20, 16, 20));
        btnBar.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);

        Button okBtn = styledButton(btnText, btnBg, btnTextColor, true);
        okBtn.setOnAction(e -> stage.close());
        stage.setOnCloseRequest(e -> {});
        btnBar.getChildren().add(okBtn);

        root.getChildren().addAll(titleBar, body, btnBar);
        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets().add(DialogUtil.class.getResource("style.css").toExternalForm());
        // 快捷键：Enter/Esc 均可关闭
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER
                || e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                stage.close();
            }
        });
        stage.setScene(scene);
        stage.setResizable(false);

        animateIn(root, stage);
        okBtn.requestFocus();
        stage.showAndWait();
    }

    // 默认管理密码
    private static final String ADMIN_PASSWORD = "admin";

    /**
     * 密码验证弹窗，验证通过返回 true。
     *
     * @param owner  父窗口
     * @param title  弹窗标题
     * @param prompt 提示文字（如"请输入管理密码以继续"）
     * @return true=密码正确
     */
    public static boolean promptPassword(Window owner, String title, String prompt) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.initOwner(owner);
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.setTitle(title);

        VBox root = new VBox(0);
        root.setStyle("-fx-background-color: " + BG + "; "
                + "-fx-border-color: " + BORDER + "; -fx-border-width: 1; "
                + "-fx-border-radius: 10; -fx-background-radius: 10; "
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.6), 20, 0, 0, 8);");

        // ── 标题栏 ──
        HBox titleBar = new HBox(10);
        titleBar.setPadding(new javafx.geometry.Insets(18, 20, 0, 20));
        titleBar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Circle dot = new Circle(4);
        dot.setFill(Color.web(ICON_WARN));
        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-text-fill: " + TITLE_COLOR + "; -fx-font-size: 15px; -fx-font-weight: bold;");
        titleBar.getChildren().addAll(dot, titleLabel);

        // ── 内容 ──
        VBox body = new VBox(8);
        body.setPadding(new javafx.geometry.Insets(14, 20, 16, 20));
        body.setMaxWidth(380);
        body.setMinWidth(340);

        Label promptLabel = new Label(prompt);
        promptLabel.setWrapText(true);
        promptLabel.setStyle("-fx-text-fill: " + BODY_COLOR + "; -fx-font-size: 13px;");

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("请输入密码");
        passwordField.setStyle("-fx-background-color: #0f172a; -fx-text-fill: #e2e8f0; "
                + "-fx-font-size: 14px; -fx-padding: 10 12; "
                + "-fx-background-radius: 6; -fx-border-color: " + BORDER + "; -fx-border-width: 1; -fx-border-radius: 6; "
                + "-fx-prompt-text-fill: #475569;");

        Label errorLabel = new Label("");
        errorLabel.setStyle("-fx-text-fill: " + ICON_ERROR + "; -fx-font-size: 12px;");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);

        body.getChildren().addAll(promptLabel, passwordField, errorLabel);

        // ── 按钮栏 ──
        HBox btnBar = new HBox(10);
        btnBar.setPadding(new javafx.geometry.Insets(10, 20, 16, 20));
        btnBar.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);

        Button cancelBtn = styledButton("取消", BTN_CANCEL_BG, BTN_CANCEL_TEXT, false);
        Button confirmBtn = styledButton("确认", BTN_DANGER_BG, BTN_DANGER_TEXT, true);

        cancelBtn.setOnAction(e -> { future.complete(false); stage.close(); });
        confirmBtn.setOnAction(e -> {
            String input = passwordField.getText();
            if (ADMIN_PASSWORD.equals(input)) {
                future.complete(true);
                stage.close();
            } else {
                errorLabel.setText("密码错误，请重试");
                errorLabel.setVisible(true);
                errorLabel.setManaged(true);
                passwordField.clear();
                passwordField.requestFocus();
            }
        });
        // Enter 键触发确认
        passwordField.setOnAction(e -> confirmBtn.fire());

        stage.setOnCloseRequest(e -> future.complete(false));
        btnBar.getChildren().addAll(cancelBtn, confirmBtn);

        root.getChildren().addAll(titleBar, body, btnBar);
        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets().add(DialogUtil.class.getResource("style.css").toExternalForm());
        // 快捷键：Enter=确认，Esc=取消
        scene.setOnKeyPressed(e -> {
            switch (e.getCode()) {
                case ENTER:  confirmBtn.fire(); break;
                case ESCAPE: cancelBtn.fire(); break;
            }
        });
        stage.setScene(scene);
        stage.setResizable(false);

        animateIn(root, stage);
        // 聚焦密码框（优先输入密码）
        passwordField.requestFocus();
        stage.showAndWait();

        return future.getNow(false);
    }

    /** 入场动画：0.85→1.0 缩放 + 淡入 */
    private static void animateIn(VBox root, Stage stage) {
        root.setOpacity(0);
        root.setScaleX(0.85);
        root.setScaleY(0.85);
        stage.setOnShown(e -> {
            FadeTransition ft = new FadeTransition(Duration.millis(180), root);
            ft.setFromValue(0);
            ft.setToValue(1);
            ScaleTransition st = new ScaleTransition(Duration.millis(200), root);
            st.setFromX(0.85);
            st.setFromY(0.85);
            st.setToX(1);
            st.setToY(1);
            ft.play();
            st.play();
        });
    }

    private static Button styledButton(String text, String bg, String textColor, boolean focus) {
        Button btn = new Button(text);
        btn.setMinWidth(80);
        btn.setFocusTraversable(false);
        btn.setStyle(String.format(
                "-fx-background-color: %s; -fx-text-fill: %s; "
                + "-fx-font-size: 13px; -fx-font-weight: bold; "
                + "-fx-padding: 8 18; -fx-background-radius: 6; "
                + "-fx-cursor: hand; -fx-border-color: transparent;",
                bg, textColor));
        btn.setOnMouseEntered(e -> btn.setStyle(String.format(
                "-fx-background-color: %s; -fx-text-fill: %s; "
                + "-fx-font-size: 13px; -fx-font-weight: bold; "
                + "-fx-padding: 8 18; -fx-background-radius: 6; "
                + "-fx-cursor: hand; -fx-opacity: 0.85;",
                bg, textColor)));
        btn.setOnMouseExited(e -> btn.setStyle(String.format(
                "-fx-background-color: %s; -fx-text-fill: %s; "
                + "-fx-font-size: 13px; -fx-font-weight: bold; "
                + "-fx-padding: 8 18; -fx-background-radius: 6; "
                + "-fx-cursor: hand;",
                bg, textColor)));
        return btn;
    }
}
