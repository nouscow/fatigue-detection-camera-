package com.fatigue.controller;

import com.fatigue.util.NetworkUtils;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.control.Label;
import javafx.util.Duration;

/**
 * 网络状态监测器 - 独立的网络连通性检测组件
 *
 * <p>
 * 从 MainController 提取，职责：
 * <ul>
 * <li>定时检测网络连通性（默认每 10 秒）</li>
 * <li>更新 UI 指示器（网络状态灯 + 标签）</li>
 * </ul>
 *
 * <p>
 * OCP 扩展点：可替换 {@link NetworkChecker} 实现以支持不同的检测策略 （如 HTTP 探测、DNS 查询、ping 等）。
 * </p>
 */
public class NetworkMonitor {

    /**
     * 网络检测策略接口 - 支持替换检测逻辑。
     */
    @FunctionalInterface
    public interface NetworkChecker {

        boolean isNetworkAvailable();
    }

    private final Label networkLabel;
    private final Circle networkDot;
    private final NetworkChecker checker;

    private Timeline timeline;
    private boolean lastKnownStatus = true;

    /** 检测间隔（秒） */
    private int intervalSeconds = 10;

    public NetworkMonitor(Label networkLabel, Circle networkDot) {
        this(networkLabel, networkDot, NetworkUtils::isNetworkAvailable);
    }

    public NetworkMonitor(Label networkLabel, Circle networkDot, NetworkChecker checker) {
        this.networkLabel = networkLabel;
        this.networkDot = networkDot;
        this.checker = checker;
    }

    /**
     * 启动网络监测（含立即首次检测）。
     */
    public void start() {
        if (timeline != null) {
            timeline.stop();
        }

        timeline = new Timeline(new KeyFrame(Duration.seconds(intervalSeconds), e -> {
            new Thread(() -> {
                boolean online = checker.isNetworkAvailable();
                Platform.runLater(() -> updateUI(online));
            }, "network-monitor").start();
        }));
        timeline.setCycleCount(Animation.INDEFINITE);
        timeline.play();

        // 立即检测一次
        new Thread(() -> {
            boolean online = checker.isNetworkAvailable();
            Platform.runLater(() -> updateUI(online));
        }, "network-monitor-init").start();
    }

    /**
     * 停止网络监测。
     */
    public void stop() {
        if (timeline != null) {
            timeline.stop();
            timeline = null;
        }
    }

    /**
     * 获取上次已知的网络状态。
     */
    public boolean isLastKnownOnline() {
        return lastKnownStatus;
    }

    /**
     * 设置检测间隔。
     */
    public void setIntervalSeconds(int seconds) {
        this.intervalSeconds = Math.max(1, seconds);
    }

    private void updateUI(boolean online) {
        lastKnownStatus = online;
        if (networkLabel == null || networkDot == null)
            return;

        if (online) {
            networkLabel.setText("网络: 已连接");
            networkDot.setFill(Color.web("#A8E6CF"));
        } else {
            networkLabel.setText("网络: 断开");
            networkDot.setFill(Color.web("#FF8B94"));
        }
    }
}
