package com.fatigue.controller;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

/**
 * 智能体建议显示器 - 独立的 UI 组件
 *
 * <p>
 * 从 MainController 提取，职责：
 * <ul>
 * <li>在底部状态栏显示/隐藏智能体建议</li>
 * <li>管理建议显示的自动隐藏定时器</li>
 * <li>处理智能体错误信息显示</li>
 * </ul>
 *
 * <p>
 * OCP 扩展点：可扩展为支持多种通知形式 （弹窗、横幅、语音播报等）。
 * </p>
 */
public class AgentAdvisor {

    private final Label adviceLabel;
    private final HBox adviceBar;

    /** 建议自动隐藏延迟（秒） */
    private int hideDelaySeconds = 10;

    /** 当前隐藏定时器 */
    private PauseTransition hideTimer;

    public AgentAdvisor(Label adviceLabel, HBox adviceBar) {
        this.adviceLabel = adviceLabel;
        this.adviceBar = adviceBar;
    }

    /**
     * 显示智能体建议。
     *
     * @param advice
     *            建议文本
     */
    public void showAdvice(String advice) {
        if (adviceLabel == null || adviceBar == null)
            return;

        // 取消之前的隐藏定时器
        cancelHideTimer();

        Platform.runLater(() -> {
            adviceLabel.setText("\uD83D\uDCA1 " + advice);
            adviceLabel.setTextFill(javafx.scene.paint.Color.web("#4A4A6A"));
            adviceBar.setVisible(true);
            adviceBar.setManaged(true);

            // 启动自动隐藏定时器
            startHideTimer();
        });
    }

    /**
     * 显示智能体错误信息。
     *
     * @param error
     *            错误描述
     */
    public void showError(String error) {
        if (adviceLabel == null || adviceBar == null)
            return;

        cancelHideTimer();

        Platform.runLater(() -> {
            adviceLabel.setText("智能体错误: " + error);
            adviceBar.setVisible(true);
            adviceBar.setManaged(true);
            startHideTimer();
        });
    }

    /**
     * 隐藏建议栏。
     */
    public void hide() {
        cancelHideTimer();
        if (adviceBar != null) {
            adviceBar.setVisible(false);
            adviceBar.setManaged(false);
        }
    }

    /**
     * 设置建议自动隐藏延迟。
     */
    public void setHideDelaySeconds(int seconds) {
        this.hideDelaySeconds = Math.max(1, seconds);
    }

    private void startHideTimer() {
        cancelHideTimer();
        hideTimer = new PauseTransition(Duration.seconds(hideDelaySeconds));
        hideTimer.setOnFinished(e -> hide());
        hideTimer.play();
    }

    private void cancelHideTimer() {
        if (hideTimer != null) {
            hideTimer.stop();
            hideTimer = null;
        }
    }
}
