package com.fatigue.controller.settings;

import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;

/**
 * 音频截取对话框 — 当音频超过 7.5 秒时弹出，让用户选择截取范围。
 */
public class AudioTrimDialog {

    private final File audioFile;
    private final double totalDuration;
    private final Stage owner;

    /** 截取结果：起始秒、结束秒。 */
    public record TrimResult(double startSeconds, double endSeconds) {
    }

    private TrimResult result;

    public AudioTrimDialog(File audioFile, double totalDuration, Stage owner) {
        this.audioFile = audioFile;
        this.totalDuration = totalDuration;
        this.owner = owner;
    }

    /**
     * 显示截取对话框，返回用户确认的截取结果（取消则返回 null）。
     */
    public TrimResult showAndWait() {
        Dialog<ButtonType> trimDialog = new Dialog<>();
        trimDialog.setTitle("截取音频");
        trimDialog.setHeaderText("音频超过7.5秒，请截取需要的部分（最长7.5秒）");
        if (owner != null) {
            trimDialog.initOwner(owner);
        }

        ButtonType confirmBtn = new ButtonType("确认截取", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        trimDialog.getDialogPane().getButtonTypes().addAll(confirmBtn, cancelBtn);
        trimDialog.getDialogPane().getStylesheets()
                .add(AudioTrimDialog.class.getResource("/css/style.css").toExternalForm());
        String themeUrl = com.fatigue.config.ThemeManager.getInstance().getCurrentTheme().getStylesheetUrl();
        if (themeUrl != null) {
            trimDialog.getDialogPane().getStylesheets().add(themeUrl);
        }

        VBox content = new VBox(12);
        content.setPadding(new Insets(16));
        content.getStyleClass().add("settings-dialog");

        String url = audioFile.toURI().toString();

        Label durationLabel = new Label(String.format("总时长: %.2f 秒", totalDuration));
        durationLabel.getStyleClass().add("settings-label");

        Slider startSlider = new Slider(0, totalDuration, 0);
        startSlider.setShowTickLabels(false);
        startSlider.setShowTickMarks(false);
        startSlider.setBlockIncrement(0.1);
        startSlider.setPrefWidth(300);
        startSlider.getStyleClass().add("trim-slider");

        Slider endSlider = new Slider(0, totalDuration, Math.min(7.5, totalDuration));
        endSlider.setShowTickLabels(false);
        endSlider.setShowTickMarks(false);
        endSlider.setBlockIncrement(0.1);
        endSlider.setPrefWidth(300);
        endSlider.getStyleClass().add("trim-slider");

        Label startLabel = new Label(String.format("开始: %.2f 秒", 0.0));
        Label endLabel = new Label(
                String.format("结束: %.2f 秒 (%.2f 秒)", Math.min(7.5, totalDuration), Math.min(7.5, totalDuration)));

        endSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            double end = newVal.doubleValue();
            double start = startSlider.getValue();
            endLabel.setText(String.format("结束: %.2f 秒 (%.2f 秒)", end, Math.max(0, end - start)));
        });

        startSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            double start = newVal.doubleValue();
            double end = endSlider.getValue();
            startLabel.setText(String.format("开始: %.2f 秒", start));
            endLabel.setText(String.format("结束: %.2f 秒 (%.2f 秒)", end, Math.max(0, end - start)));
        });

        Button playBtn = new Button("▶ 播放选中部分");
        Button stopBtn = new Button("⏹ 停止");
        javafx.scene.layout.HBox playBox = new javafx.scene.layout.HBox(8, playBtn, stopBtn);

        javafx.scene.media.MediaPlayer[] trimPlayerHolder = new javafx.scene.media.MediaPlayer[1];

        playBtn.setOnAction(ev -> {
            if (trimPlayerHolder[0] != null) {
                trimPlayerHolder[0].stop();
                trimPlayerHolder[0].dispose();
            }
            double startTime = startSlider.getValue();
            double endTime = endSlider.getValue();

            javafx.scene.media.Media trimMedia = new javafx.scene.media.Media(url);
            javafx.scene.media.MediaPlayer trimPlayer = new javafx.scene.media.MediaPlayer(trimMedia);
            trimPlayerHolder[0] = trimPlayer;

            trimPlayer.seek(Duration.seconds(startTime));
            trimPlayer.play();

            AnimationTimer timer = new AnimationTimer() {

                @Override
                public void handle(long now) {
                    if (trimPlayer != null && trimPlayer.getCurrentTime() != null
                            && trimPlayer.getCurrentTime().toSeconds() >= endTime) {
                        trimPlayer.stop();
                        this.stop();
                    }
                }
            };
            timer.start();

            trimPlayer.setOnEndOfMedia(() -> {
                timer.stop();
                trimPlayer.dispose();
                trimPlayerHolder[0] = null;
            });
        });

        stopBtn.setOnAction(ev -> {
            if (trimPlayerHolder[0] != null) {
                trimPlayerHolder[0].stop();
                trimPlayerHolder[0].dispose();
                trimPlayerHolder[0] = null;
            }
        });

        content.getChildren().addAll(durationLabel, new Label("截取范围:"), startSlider, startLabel, endSlider, endLabel,
                playBox);

        trimDialog.getDialogPane().setContent(content);

        trimDialog.setOnShown(event -> {
            SettingsUtils.updateSliderStyle(startSlider, totalDuration);
            SettingsUtils.updateSliderStyle(endSlider, totalDuration);

            startSlider.valueProperty()
                    .addListener((obs, oldVal, newVal) -> SettingsUtils.updateSliderStyle(startSlider, totalDuration));
            endSlider.valueProperty()
                    .addListener((obs, oldVal, newVal) -> SettingsUtils.updateSliderStyle(endSlider, totalDuration));
        });

        trimDialog.setResultConverter(btn -> {
            if (btn == confirmBtn) {
                double startTime = startSlider.getValue();
                double endTime = endSlider.getValue();

                if (endTime <= startTime) {
                    endTime = startTime + 0.5;
                }
                if (endTime - startTime > 7.5) {
                    endTime = startTime + 7.5;
                    Alert warn = new Alert(Alert.AlertType.WARNING);
                    warn.setHeaderText(null);
                    warn.setContentText("截取范围超过 7.5 秒，已自动调整为 7.5 秒");
                    warn.initOwner(trimDialog.getOwner());
                    warn.showAndWait();
                }

                result = new TrimResult(startTime, endTime);
                return confirmBtn;
            }
            return null;
        });

        trimDialog.showAndWait();
        return result;
    }
}
