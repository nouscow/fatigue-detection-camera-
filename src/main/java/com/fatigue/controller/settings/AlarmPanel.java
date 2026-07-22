package com.fatigue.controller.settings;

import com.fatigue.config.AppConfig;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.io.File;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 「报警音效」设置面板。
 */
public class AlarmPanel implements SettingsPanel {

    private static final Logger logger = LoggerFactory.getLogger(AlarmPanel.class);

    private final SettingsContext ctx;
    private final GridPane root;
    private ComboBox<String> soundComboBox;
    private TextField customAlarmField;
    private Label customAlarmName;
    private Map<String, String> builtInSounds;
    private javafx.scene.media.MediaPlayer[] previewPlayerHolder = new javafx.scene.media.MediaPlayer[1];

    public AlarmPanel(SettingsContext ctx) {
        this.ctx = ctx;
        this.builtInSounds = AppConfig.getBuiltInAlarmSounds();
        root = SettingsUtils.createGrid();
        buildUI();
    }

    private void buildUI() {
        int row = 0;
        SettingsUtils.addSectionHeader(root, row++, "报警音效");

        // 判断当前音效是内置还是自定义
        String currentAlarmPath = AppConfig.getInstance().getAlarmSoundPath();
        String currentDisplayName = "自定义...";
        boolean isCustom = true;
        for (Map.Entry<String, String> entry : builtInSounds.entrySet()) {
            if (currentAlarmPath.equals(entry.getValue()) || currentAlarmPath.endsWith(entry.getValue())) {
                currentDisplayName = entry.getKey();
                isCustom = false;
                break;
            }
        }

        ObservableList<String> soundOptions = FXCollections.observableArrayList();
        soundOptions.addAll(builtInSounds.keySet());
        soundOptions.add("自定义...");
        soundComboBox = new ComboBox<>(soundOptions);
        soundComboBox.setPrefWidth(220);
        soundComboBox.getStyleClass().add("settings-spinner");

        customAlarmField = new TextField(isCustom ? currentAlarmPath : "");
        customAlarmField.setPrefWidth(180);
        customAlarmField.setEditable(false);
        customAlarmField.getStyleClass().add("settings-hint");
        customAlarmName = new Label(
                isCustom && !currentAlarmPath.isEmpty() ? new File(currentAlarmPath).getName() : "未选择");
        customAlarmName.getStyleClass().add("settings-label");

        Button customBrowseBtn = new Button("浏览…");
        customBrowseBtn.getStyleClass().add("btn-settings");
        customBrowseBtn.setOnAction(e -> browseCustomAudio());
        HBox customAlarmBox = new HBox(8, customAlarmField, customBrowseBtn);
        customAlarmBox.setAlignment(Pos.CENTER_LEFT);

        soundComboBox.setOnAction(e -> {
            String selected = soundComboBox.getValue();
            if (!"自定义...".equals(selected)) {
                customAlarmField.setText("");
                customAlarmName.setText("使用内置: " + selected);
            } else {
                if (customAlarmField.getText().isEmpty()) {
                    customAlarmName.setText("未选择");
                }
            }
        });

        Button previewBtn = new Button("▶ 试听");
        previewBtn.getStyleClass().add("btn-settings");
        previewBtn.setOnAction(e -> previewSound());

        HBox soundSelectorBox = new HBox(8, soundComboBox, previewBtn);
        soundSelectorBox.setAlignment(Pos.CENTER_LEFT);
        VBox alarmVBox = new VBox(6, soundSelectorBox, customAlarmBox);
        alarmVBox.setAlignment(Pos.CENTER_LEFT);
        SettingsUtils.addRow(root, row++, "音效选择", alarmVBox, "选择内置音效或自定义音频文件");

        root.getColumnConstraints().addAll(SettingsUtils.col(100), SettingsUtils.col(280), SettingsUtils.col(160));

        Button resetBtn = new Button("恢复默认");
        resetBtn.getStyleClass().add("btn-settings");
        resetBtn.setMaxWidth(Double.MAX_VALUE);
        resetBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "确定要将报警音效恢复为默认值吗？", ButtonType.YES, ButtonType.NO);
            confirm.initOwner(ctx.owner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    soundComboBox.setValue("短促蜂鸣（默认）");
                    customAlarmField.setText("");
                    customAlarmName.setText("使用内置: 短促蜂鸣（默认）");
                    customAlarmField.setUserData(null);
                }
            });
        });
        GridPane.setColumnSpan(resetBtn, 3);
        root.add(resetBtn, 0, row);
    }

    private void browseCustomAudio() {
        FileChooser fc = new FileChooser();
        fc.setTitle("选择报警音效文件");
        fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("音频文件", "*.mp3", "*.mp4", "*.wav", "*.m4a", "*.aac"),
                new FileChooser.ExtensionFilter("所有文件", "*.*"));
        String currentText = customAlarmField.getText().trim();
        if (!currentText.isEmpty()) {
            File currentFile = new File(currentText);
            if (currentFile.getParentFile() != null && currentFile.getParentFile().exists()) {
                fc.setInitialDirectory(currentFile.getParentFile());
            }
        }
        File selected = fc.showOpenDialog(ctx.owner());
        if (selected != null) {
            Stage ownerStage = (ctx.owner() instanceof Stage) ? (Stage) ctx.owner() : null;
            checkAndTrimAudio(selected, ownerStage);
        }
    }

    private void checkAndTrimAudio(File audioFile, Stage owner) {
        try {
            String url = audioFile.toURI().toString();
            javafx.scene.media.Media media = new javafx.scene.media.Media(url);
            javafx.scene.media.MediaPlayer player = new javafx.scene.media.MediaPlayer(media);

            player.setOnReady(() -> {
                double durationSec = media.getDuration().toSeconds();
                if (durationSec > 7.5) {
                    player.stop();
                    player.dispose();
                    AudioTrimDialog trimDialog = new AudioTrimDialog(audioFile, durationSec, owner);
                    AudioTrimDialog.TrimResult trimResult = trimDialog.showAndWait();
                    if (trimResult != null) {
                        customAlarmField.setText(audioFile.getAbsolutePath());
                        customAlarmName.setText(audioFile.getName() + " (已截取)");
                        soundComboBox.setValue("自定义...");
                        customAlarmField.setUserData(new double[]{trimResult.startSeconds(), trimResult.endSeconds()});
                    }
                } else {
                    player.dispose();
                    customAlarmField.setText(audioFile.getAbsolutePath());
                    customAlarmName.setText(audioFile.getName());
                    soundComboBox.setValue("自定义...");
                }
            });

            PauseTransition timeout = new PauseTransition(Duration.seconds(3));
            timeout.setOnFinished(ev -> {
                if (player.getStatus() == javafx.scene.media.MediaPlayer.Status.UNKNOWN) {
                    player.dispose();
                    customAlarmField.setText(audioFile.getAbsolutePath());
                    customAlarmName.setText(audioFile.getName());
                    soundComboBox.setValue("自定义...");
                }
            });
            timeout.play();

        } catch (Exception ex) {
            customAlarmField.setText(audioFile.getAbsolutePath());
            customAlarmName.setText(audioFile.getName());
            soundComboBox.setValue("自定义...");
        }
    }

    private void previewSound() {
        String selected = soundComboBox.getValue();
        String soundPath;
        if ("自定义...".equals(selected)) {
            soundPath = customAlarmField.getText().trim();
        } else {
            soundPath = builtInSounds.getOrDefault(selected, "audio/beep.wav");
        }
        if (soundPath.isEmpty())
            return;
        if (previewPlayerHolder[0] != null) {
            previewPlayerHolder[0].stop();
            previewPlayerHolder[0].dispose();
            previewPlayerHolder[0] = null;
        }
        try {
            File soundFile = new File(soundPath);
            String soundUrl;
            if (soundFile.exists()) {
                soundUrl = soundFile.toURI().toString();
            } else {
                java.net.URL resource = AlarmPanel.class.getResource("/" + soundPath);
                if (resource != null) {
                    soundUrl = resource.toExternalForm();
                } else {
                    logger.warn("音效文件未找到: {}", soundPath);
                    return;
                }
            }
            javafx.scene.media.Media media = new javafx.scene.media.Media(soundUrl);
            javafx.scene.media.MediaPlayer player = new javafx.scene.media.MediaPlayer(media);
            previewPlayerHolder[0] = player;
            player.setOnEndOfMedia(() -> {
                player.dispose();
                previewPlayerHolder[0] = null;
            });
            player.play();
        } catch (Exception ex) {
            logger.error("音效播放失败", ex);
        }
    }

    @Override
    public String getCategoryName() {
        return "报警音效";
    }

    @Override
    public Node getNode() {
        return root;
    }

    @Override
    public void loadFromConfig() {
        AppConfig cfg = AppConfig.getInstance();
        String currentAlarmPath = cfg.getAlarmSoundPath();
        String currentDisplayName = "自定义...";
        boolean isCustom = true;
        for (Map.Entry<String, String> entry : builtInSounds.entrySet()) {
            if (currentAlarmPath.equals(entry.getValue()) || currentAlarmPath.endsWith(entry.getValue())) {
                currentDisplayName = entry.getKey();
                isCustom = false;
                break;
            }
        }
        soundComboBox.setValue(currentDisplayName);
        customAlarmField.setText(isCustom ? currentAlarmPath : "");
        customAlarmName.setText(isCustom && !currentAlarmPath.isEmpty()
                ? new File(currentAlarmPath).getName()
                : "使用内置: " + currentDisplayName);
    }

    @Override
    public PanelSaveResult saveToConfig() {
        AppConfig cfg = AppConfig.getInstance();
        String selectedSound = soundComboBox.getValue();
        String alarmPath;
        if ("自定义...".equals(selectedSound)) {
            alarmPath = customAlarmField.getText().trim();
        } else {
            alarmPath = builtInSounds.getOrDefault(selectedSound, "audio/beep.wav");
        }
        cfg.setAlarmSoundPath(alarmPath);

        Object userData = customAlarmField.getUserData();
        if (userData instanceof double[]) {
            double[] trimTimes = (double[]) userData;
            cfg.setAlarmTrimStart(trimTimes[0]);
            cfg.setAlarmTrimEnd(trimTimes[1]);
        } else {
            cfg.setAlarmTrimStart(-1.0);
            cfg.setAlarmTrimEnd(-1.0);
        }
        return PanelSaveResult.NONE;
    }
}
