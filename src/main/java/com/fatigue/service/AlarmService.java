package com.fatigue.service;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FatigueState;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

/**
 * 告警服务 — 管理疲劳告警音效的加载与播放。
 *
 * <p>职责：
 * <ul>
 *   <li>加载告警音效（支持文件路径和 classpath）</li>
 *   <li>根据疲劳状态播放告警（仅在 RED 状态进入时触发）</li>
 *   <li>音效截取（trimStart / trimEnd）</li>
 *   <li>资源释放</li>
 * </ul>
 *
 * <p>从 MainController 提取（阶段二 2b），原报警逻辑分散在 Controller 中约 80 行。</p>
 */
public class AlarmService {

    /** 告警音效 */
    private Media alarmMedia;

    /** 当前播放器 */
    private MediaPlayer alarmPlayer;

    /** 上一次告警状态（用于检测状态变化） */
    private FatigueState lastAlertState = FatigueState.NORMAL;

    /** 告警是否启用 */
    private boolean enabled = true;

    /**
     * 构造告警服务。
     */
    public AlarmService() {
    }

    /**
     * 加载告警音效（从配置路径加载，支持 MP3/MP4/WAV）。
     *
     * <p>优先从文件系统路径加载，失败后尝试 classpath。</p>
     */
    public void loadSound() {
        try {
            String alarmPath = AppConfig.getInstance().getAlarmSoundPath();
            java.io.File alarmFile = new java.io.File(alarmPath);
            String soundUrl;
            if (alarmFile.exists()) {
                soundUrl = alarmFile.toURI().toString();
            } else {
                // 尝试从 classpath 加载
                java.net.URL resource = getClass().getResource("/" + alarmPath);
                if (resource != null) {
                    soundUrl = resource.toExternalForm();
                } else {
                    System.err.println("[AlarmService] 报警音效文件未找到: " + alarmPath);
                    alarmMedia = null;
                    return;
                }
            }
            alarmMedia = new Media(soundUrl);
            System.out.println("[AlarmService] 报警音效已加载: " + alarmPath);
        } catch (Exception e) {
            System.err.println("[AlarmService] 报警音效加载失败: " + e.getMessage());
            alarmMedia = null;
        }
    }

    /**
     * 根据疲劳状态更新告警播放。
     *
     * <p>仅在状态从非 RED 变为 RED 时触发播放，避免重复触发。</p>
     *
     * @param currentState 当前疲劳状态
     * @param onRedTrigger 进入 RED 状态时的回调（用于显示通知弹窗、调用智能体等）
     */
    public void update(FatigueState currentState, Runnable onRedTrigger) {
        if (!enabled) {
            lastAlertState = currentState;
            return;
        }

        if (currentState == FatigueState.RED && lastAlertState != FatigueState.RED) {
            playAlarm();
            if (onRedTrigger != null) {
                onRedTrigger.run();
            }
        }
        lastAlertState = currentState;
    }

    /**
     * 播放告警音效（含截取逻辑）。
     */
    private void playAlarm() {
        if (alarmMedia == null) return;

        // 停止并释放旧播放器
        if (alarmPlayer != null) {
            alarmPlayer.stop();
            alarmPlayer.dispose();
        }

        alarmPlayer = new MediaPlayer(alarmMedia);

        // 应用截取时间
        double trimStart = AppConfig.getInstance().getAlarmTrimStart();
        double trimEnd = AppConfig.getInstance().getAlarmTrimEnd();
        if (trimStart >= 0 && trimEnd > trimStart) {
            alarmPlayer.seek(javafx.util.Duration.seconds(trimStart));
            // 使用 AnimationTimer 在到达结束时间时停止
            final javafx.animation.AnimationTimer trimTimer = new javafx.animation.AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (alarmPlayer != null && alarmPlayer.getCurrentTime() != null
                            && alarmPlayer.getCurrentTime().toSeconds() >= trimEnd) {
                        alarmPlayer.stop();
                        this.stop();
                    }
                }
            };
            trimTimer.start();
        }

        alarmPlayer.play();
    }

    /**
     * 重新加载音效（设置变更后调用）。
     */
    public void reloadSound() {
        if (alarmPlayer != null) {
            alarmPlayer.stop();
            alarmPlayer.dispose();
            alarmPlayer = null;
        }
        loadSound();
    }

    /**
     * 释放资源（应用关闭时调用）。
     */
    public void shutdown() {
        if (alarmPlayer != null) {
            alarmPlayer.stop();
            alarmPlayer.dispose();
            alarmPlayer = null;
        }
    }

    // ========== Getters / Setters ==========

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public FatigueState getLastAlertState() {
        return lastAlertState;
    }

    public void resetLastAlertState() {
        this.lastAlertState = FatigueState.NORMAL;
    }
}
