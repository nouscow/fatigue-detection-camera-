package com.fatigue.controller;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import com.fatigue.model.FatigueState;

/**
 * 右下角通知弹窗 — 严重疲劳时显示提醒
 *
 * <p>
 * 显示在屏幕右下角，自动淡入淡出，可手动关闭。
 * </p>
 */
public class NotificationPopup {

    private static Stage currentStage;

    /**
     * 显示通知弹窗。
     *
     * @param message
     *            通知内容
     */
    public static void show(String message) {
        show(null, message, 5000); // 默认显示5秒
    }

    /**
     * 显示通知弹窗（带自定义标题和疲劳状态）。
     *
     * @param title
     *            弹窗标题
     * @param message
     *            通知内容
     * @param state
     *            疲劳状态（用于决定样式颜色）
     */
    public static void show(String title, String message, FatigueState state) {
        show(title, message, 5000);
    }

    /**
     * 显示通知弹窗（带自定义标题、内容和显示时长）。
     *
     * @param title
     *            弹窗标题
     * @param message
     *            通知内容
     * @param durationMs
     *            显示时长（毫秒）
     */
    public static void show(String title, String message, int durationMs) {
        // 关闭之前的弹窗
        if (currentStage != null && currentStage.isShowing()) {
            currentStage.hide();
        }

        // 创建 Stage
        Stage stage = new Stage();
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.setAlwaysOnTop(true);
        stage.setResizable(false);

        // 构建内容
        Label titleLabel = new Label(title != null ? title : "⚠ 严重疲劳提醒");
        titleLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #d32f2f;");

        Label messageLabel = new Label(message);
        messageLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: #333;");
        messageLabel.setWrapText(true);
        messageLabel.setMaxWidth(280);

        VBox content = new VBox(8, titleLabel, messageLabel);
        content.setAlignment(Pos.CENTER_LEFT);
        content.setPadding(new Insets(16));
        content.setStyle(
                "-fx-background-color: #fff3e0; -fx-border-color: #ff9800; -fx-border-radius: 8; -fx-background-radius: 8;");

        // 关闭按钮
        Button closeBtn = new Button("×");
        closeBtn.setStyle(
                "-fx-font-size: 18px; -fx-background-color: transparent; -fx-cursor: hand; -fx-text-fill: #666;");
        closeBtn.setOnAction(e -> stage.hide());

        StackPane root = new StackPane(content, closeBtn);
        StackPane.setAlignment(closeBtn, Pos.TOP_RIGHT);
        StackPane.setMargin(closeBtn, new Insets(4, 4, 0, 0));

        // 设置场景
        Scene scene = new Scene(root, 320, 120);
        scene.setFill(Color.TRANSPARENT);
        stage.setScene(scene);

        // 计算位置：屏幕右下角
        Screen screen = Screen.getPrimary();
        double screenW = screen.getBounds().getWidth();
        double screenH = screen.getBounds().getHeight();
        double popupW = 320;
        double popupH = 120;
        double x = screenW - popupW - 20;
        double y = screenH - popupH - 60; // 留出任务栏空间

        stage.setX(x);
        stage.setY(y);

        // 淡入动画
        root.setOpacity(0);
        FadeTransition fadeIn = new FadeTransition(Duration.millis(300), root);
        fadeIn.setFromValue(0);
        fadeIn.setToValue(1);

        // 自动隐藏（淡出）
        PauseTransition pause = new PauseTransition(Duration.millis(durationMs));
        FadeTransition fadeOut = new FadeTransition(Duration.millis(500), root);
        fadeOut.setFromValue(1);
        fadeOut.setToValue(0);
        fadeOut.setOnFinished(e -> stage.hide());

        pause.setOnFinished(e -> fadeOut.play());

        // 显示窗口
        stage.show();

        // 播放动画
        fadeIn.play();
        pause.play();

        currentStage = stage;
    }
}
