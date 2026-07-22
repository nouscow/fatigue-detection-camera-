package com.fatigue.service.alarm;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FatigueState;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 声音告警处理器 — 基于 JavaFX MediaPlayer 播放报警音。
 *
 * <p>
 * 仅在状态从非 RED 变为 RED 时触发播放，避免重复触发。
 * </p>
 *
 * <p>
 * OCP 保证：新增告警方式（如 TTS、振动）无需修改此类， 只需新建对应的 AlarmHandler 实现。
 * </p>
 */
public class SoundAlarmHandler implements AlarmHandler {

    private static final Logger logger = LoggerFactory.getLogger(SoundAlarmHandler.class);

    private Media alarmMedia;
    private MediaPlayer alarmPlayer;

    /** 是否已启用 */
    private boolean enabled = true;

    public SoundAlarmHandler() {
    }

    @Override
    public String getName() {
        return "SoundAlarmHandler";
    }

    @Override
    public boolean onStateChange(FatigueState previous, FatigueState current) {
        if (!enabled)
            return false;

        if (current == FatigueState.RED && previous != FatigueState.RED) {
            playAlarm();
            return true;
        }
        return false;
    }

    @Override
    public void reload() {
        if (alarmPlayer != null) {
            alarmPlayer.stop();
            alarmPlayer.dispose();
            alarmPlayer = null;
        }
        loadSound();
    }

    @Override
    public void shutdown() {
        if (alarmPlayer != null) {
            alarmPlayer.stop();
            alarmPlayer.dispose();
            alarmPlayer = null;
        }
    }

    // ========== 内部方法 ==========

    /**
     * 加载告警音效（从配置路径加载，支持 MP3/MP4/WAV）。
     */
    public void loadSound() {
        try {
            String alarmPath = AppConfig.getInstance().getAlarmSoundPath();
            java.io.File alarmFile = new java.io.File(alarmPath);
            String soundUrl;
            if (alarmFile.exists()) {
                soundUrl = alarmFile.toURI().toString();
            } else {
                java.net.URL resource = getClass().getResource("/" + alarmPath);
                if (resource != null) {
                    soundUrl = resource.toExternalForm();
                } else {
                    logger.error("报警音效文件未找到: {}", alarmPath);
                    alarmMedia = null;
                    return;
                }
            }
            alarmMedia = new Media(soundUrl);
            logger.info("报警音效已加载: {}", alarmPath);
        } catch (Exception e) {
            logger.error("报警音效加载失败", e);
            alarmMedia = null;
        }
    }

    /**
     * 播放告警音效（含截取逻辑）。
     */
    private void playAlarm() {
        if (alarmMedia == null)
            return;

        if (alarmPlayer != null) {
            alarmPlayer.stop();
            alarmPlayer.dispose();
        }

        alarmPlayer = new MediaPlayer(alarmMedia);

        double trimStart = AppConfig.getInstance().getAlarmTrimStart();
        double trimEnd = AppConfig.getInstance().getAlarmTrimEnd();
        if (trimStart >= 0 && trimEnd > trimStart) {
            alarmPlayer.seek(javafx.util.Duration.seconds(trimStart));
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

    // ========== Getters / Setters ==========

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
