package com.fatigue.controller;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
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
 * <li>处理智能体错误信息显示（持久显示，需手动关闭）</li>
 * <li>显示"正在思考"加载状态</li>
 * </ul>
 *
 * <p>
 * OCP 扩展点：可扩展为支持多种通知形式 （弹窗、横幅、语音播报等）。
 * </p>
 */
public class AgentAdvisor {

    private final Label adviceLabel;
    private final HBox adviceBar;

    /** 思考状态指示器（FXML 注入，可为 null） */
    private ProgressIndicator thinkingIndicator;

    /** 关闭按钮（FXML 注入，可为 null） */
    private Button closeButton;

    /** 建议自动隐藏延迟（秒） */
    private int hideDelaySeconds = 15;

    /** 当前隐藏定时器 */
    private PauseTransition hideTimer;

    /** 当前是否处于错误状态（错误不自动隐藏） */
    private boolean isErrorState = false;

    public AgentAdvisor(Label adviceLabel, HBox adviceBar) {
        this.adviceLabel = adviceLabel;
        this.adviceBar = adviceBar;
    }

    /**
     * 设置思考状态指示器和关闭按钮（由 MainController 在初始化时调用）。
     */
    public void setExtraControls(ProgressIndicator indicator, Button closeBtn) {
        this.thinkingIndicator = indicator;
        this.closeButton = closeBtn;
        if (closeBtn != null) {
            closeBtn.setOnAction(e -> hide());
        }
    }

    /**
     * 显示"正在思考"加载状态。
     */
    public void showThinking() {
        if (adviceLabel == null || adviceBar == null)
            return;

        cancelHideTimer();
        isErrorState = false;

        Platform.runLater(() -> {
            adviceLabel.setText("智能体正在思考...");
            adviceLabel.setTextFill(javafx.scene.paint.Color.web("#7A7A9A"));
            if (thinkingIndicator != null) {
                thinkingIndicator.setVisible(true);
                thinkingIndicator.setManaged(true);
            }
            if (closeButton != null) {
                closeButton.setVisible(false);
                closeButton.setManaged(false);
            }
            showWithFade();
        });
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

        cancelHideTimer();
        isErrorState = false;

        Platform.runLater(() -> {
            if (thinkingIndicator != null) {
                thinkingIndicator.setVisible(false);
                thinkingIndicator.setManaged(false);
            }
            adviceLabel.setText("\uD83D\uDCA1 " + advice);
            adviceLabel.setTextFill(javafx.scene.paint.Color.web("#4A4A6A"));
            if (closeButton != null) {
                closeButton.setVisible(true);
                closeButton.setManaged(true);
            }
            showWithFade();

            // 建议自动隐藏
            startHideTimer();
        });
    }

    /**
     * 显示智能体错误信息（持久显示，需手动关闭）。
     *
     * @param error
     *            错误描述
     */
    public void showError(String error) {
        if (adviceLabel == null || adviceBar == null)
            return;

        cancelHideTimer();
        isErrorState = true;

        Platform.runLater(() -> {
            if (thinkingIndicator != null) {
                thinkingIndicator.setVisible(false);
                thinkingIndicator.setManaged(false);
            }
            adviceLabel.setText("\u26A0 智能体错误: " + error);
            adviceLabel.setTextFill(javafx.scene.paint.Color.web("#D4351C"));
            if (closeButton != null) {
                closeButton.setVisible(true);
                closeButton.setManaged(true);
            }
            showWithFade();
            // 错误不自动隐藏，用户需点击关闭按钮
        });
    }

    /**
     * 隐藏建议栏。
     */
    public void hide() {
        cancelHideTimer();
        isErrorState = false;
        if (adviceBar != null) {
            adviceBar.setVisible(false);
            adviceBar.setManaged(false);
        }
        if (thinkingIndicator != null) {
            thinkingIndicator.setVisible(false);
            thinkingIndicator.setManaged(false);
        }
    }

    /**
     * 设置建议自动隐藏延迟。
     */
    public void setHideDelaySeconds(int seconds) {
        this.hideDelaySeconds = Math.max(1, seconds);
    }

    /**
     * 带淡入动画显示建议栏。
     */
    private void showWithFade() {
        adviceBar.setOpacity(0);
        adviceBar.setVisible(true);
        adviceBar.setManaged(true);

        FadeTransition fade = new FadeTransition(Duration.millis(300), adviceBar);
        fade.setFromValue(0);
        fade.setToValue(1);
        fade.play();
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
