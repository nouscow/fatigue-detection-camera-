package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.service.FaceDetector;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;

/**
 * 齿轮设置对话框 — 运行时修改配置参数
 *
 * <p>弹出模态对话框，展示所有可调参数，保存后写入 config.json 并热加载生效。</p>
 *
 * <p>【李】此类是你负责的。所有参数控件都在这里。</p>
 */
public class SettingsDialog {

    /**
     * 显示设置对话框。
     *
     * @param owner        父窗口（用于 FileChooser 正确弹出）
     * @param faceDetector 人脸检测器（用于运行时切换模型）
     * @return true 如果用户点击了"保存"，false 如果"取消"
     */
    public static boolean show(javafx.stage.Stage owner, FaceDetector faceDetector) {
        AppConfig cfg = AppConfig.getInstance();

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("监测参数设置");
        dialog.setHeaderText("调整疲劳检测参数");
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.getDialogPane().getStyleClass().add("settings-dialog");
        dialog.getDialogPane().getStylesheets().add(
                SettingsDialog.class.getResource("/css/style.css").toExternalForm());

        // 按钮：保存 + 取消
        ButtonType saveBtn = new ButtonType("保存", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(saveBtn, cancelBtn);

        // ===== 构建表单 =====
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(14);
        grid.setPadding(new Insets(16, 24, 16, 8));
        grid.getStyleClass().add("settings-grid");

        int row = 0;

        // --- 模型 ---
        addSectionHeader(grid, row++, "模型");

        String currentModelPath = cfg.getModelPath();
        TextField modelPathField = new TextField(currentModelPath);
        modelPathField.setPrefWidth(220);
        modelPathField.setEditable(false);
        modelPathField.getStyleClass().add("settings-hint");

        Label modelFileName = new Label(new File(currentModelPath).getName());
        modelFileName.getStyleClass().add("settings-label");

        Button browseBtn = new Button("浏览…");
        browseBtn.getStyleClass().add("btn-settings");
        browseBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("选择人脸关键点模型");
            fc.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("ONNX 模型", "*.onnx"),
                    new FileChooser.ExtensionFilter("所有文件", "*.*")
            );
            // 尝试定位到当前模型所在目录
            File currentFile = new File(currentModelPath);
            if (currentFile.getParentFile() != null && currentFile.getParentFile().exists()) {
                fc.setInitialDirectory(currentFile.getParentFile());
            }
            File selected = fc.showOpenDialog(dialog.getOwner());
            if (selected != null) {
                modelPathField.setText(selected.getAbsolutePath());
                modelFileName.setText(selected.getName());
            }
        });

        HBox modelBox = new HBox(8, modelPathField, browseBtn);
        modelBox.setAlignment(Pos.CENTER_LEFT);
        addRow(grid, row++, "模型文件", modelBox, "选择 .onnx 人脸关键点模型");

        // --- 摄像头 ---
        Spinner<Integer> cameraIndex = new Spinner<>(0, 10, cfg.getCameraIndex());
        cameraIndex.setEditable(true);
        cameraIndex.getStyleClass().add("settings-spinner");
        addSectionHeader(grid, row++, "摄像头");
        addRow(grid, row++, "摄像头编号", cameraIndex, "系统默认摄像头通常为 0");

        // --- EAR 参数 ---
        addSectionHeader(grid, row++, "眼部检测 (EAR)");

        Slider earThreshold = createSlider(0.05, 0.50, cfg.getEarThreshold(), 0.01);
        Label earThresholdVal = new Label(String.format("%.2f", cfg.getEarThreshold()));
        earThresholdVal.getStyleClass().add("slider-value");
        earThreshold.valueProperty().addListener((obs, old, val) ->
                earThresholdVal.setText(String.format("%.2f", val.doubleValue())));
        HBox earThresholdBox = sliderWithLabel(earThreshold, earThresholdVal);
        addRow(grid, row++, "闭眼阈值", earThresholdBox, "低于此值视为闭眼");

        Spinner<Integer> earClosedFrames = new Spinner<>(1, 30, cfg.getEarClosedFrames());
        earClosedFrames.setEditable(true);
        earClosedFrames.getStyleClass().add("settings-spinner");
        addRow(grid, row++, "闭眼帧数", earClosedFrames, "连续多少帧判定为一次闭眼");

        // --- 疲劳判定 ---
        addSectionHeader(grid, row++, "疲劳判定");

        Spinner<Integer> windowSize = new Spinner<>(30, 300, cfg.getWindowSize());
        windowSize.setEditable(true);
        windowSize.getStyleClass().add("settings-spinner");
        addRow(grid, row++, "滑窗大小", windowSize, "疲劳指数计算的帧数窗口");

        Slider fatigueYellow = createSlider(10, 60, cfg.getFatigueYellow(), 1);
        Label yellowVal = new Label(String.format("%.0f", cfg.getFatigueYellow()));
        yellowVal.getStyleClass().add("slider-value");
        fatigueYellow.valueProperty().addListener((obs, old, val) ->
                yellowVal.setText(String.format("%.0f", val.doubleValue())));
        HBox yellowBox = sliderWithLabel(fatigueYellow, yellowVal);
        addRow(grid, row++, "轻度疲劳阈值", yellowBox, "疲劳指数 >= 此值 → 黄色预警");

        Slider fatigueRed = createSlider(30, 100, cfg.getFatigueRed(), 1);
        Label redVal = new Label(String.format("%.0f", cfg.getFatigueRed()));
        redVal.getStyleClass().add("slider-value");
        fatigueRed.valueProperty().addListener((obs, old, val) ->
                redVal.setText(String.format("%.0f", val.doubleValue())));
        HBox redBox = sliderWithLabel(fatigueRed, redVal);
        addRow(grid, row++, "重度疲劳阈值", redBox, "疲劳指数 >= 此值 → 红色报警");

        // --- 其他 ---
        addSectionHeader(grid, row++, "其他");

        Spinner<Integer> faceLostTimeout = new Spinner<>(30, 600, cfg.getFaceLostTimeout());
        faceLostTimeout.setEditable(true);
        faceLostTimeout.getStyleClass().add("settings-spinner");
        addRow(grid, row++, "人脸丢失超时", faceLostTimeout, "超过此帧数未检测到人脸则重置状态");

        // --- 报警音效 ---
        addSectionHeader(grid, row++, "报警音效");

        String currentAlarmPath = cfg.getAlarmSoundPath();
        java.util.Map<String, String> builtInSounds = AppConfig.getBuiltInAlarmSounds();

        // 判断当前路径是否为内置音效
        String currentDisplayName = "自定义...";
        boolean isCustom = true;
        for (java.util.Map.Entry<String, String> entry : builtInSounds.entrySet()) {
            if (currentAlarmPath.equals(entry.getValue()) || currentAlarmPath.endsWith(entry.getValue())) {
                currentDisplayName = entry.getKey();
                isCustom = false;
                break;
            }
        }

        // 内置音效下拉列表
        javafx.collections.ObservableList<String> soundOptions = javafx.collections.FXCollections.observableArrayList();
        soundOptions.addAll(builtInSounds.keySet());
        soundOptions.add("自定义...");

        ComboBox<String> soundComboBox = new ComboBox<>(soundOptions);
        soundComboBox.setValue(currentDisplayName);
        soundComboBox.setPrefWidth(220);
        soundComboBox.getStyleClass().add("settings-spinner");

        // 自定义文件路径区域（始终显示，方便用户随时更换）
        TextField customAlarmField = new TextField(isCustom ? currentAlarmPath : "");
        customAlarmField.setPrefWidth(180);
        customAlarmField.setEditable(false);
        customAlarmField.getStyleClass().add("settings-hint");

        Label customAlarmName = new Label(isCustom && !currentAlarmPath.isEmpty() ? new File(currentAlarmPath).getName() : "未选择");
        customAlarmName.getStyleClass().add("settings-label");

        Button customBrowseBtn = new Button("浏览…");
        customBrowseBtn.getStyleClass().add("btn-settings");
        customBrowseBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("选择报警音效文件");
            fc.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("音频文件", "*.mp3", "*.mp4", "*.wav", "*.m4a", "*.aac"),
                    new FileChooser.ExtensionFilter("MP3 音频", "*.mp3"),
                    new FileChooser.ExtensionFilter("MP4 音频", "*.mp4"),
                    new FileChooser.ExtensionFilter("WAV 音频", "*.wav"),
                    new FileChooser.ExtensionFilter("所有文件", "*.*")
            );
            String currentText = customAlarmField.getText().trim();
            if (!currentText.isEmpty()) {
                File currentFile = new File(currentText);
                if (currentFile.getParentFile() != null && currentFile.getParentFile().exists()) {
                    fc.setInitialDirectory(currentFile.getParentFile());
                }
            }
            File selected = fc.showOpenDialog(dialog.getOwner());
            if (selected != null) {
                customAlarmField.setText(selected.getAbsolutePath());
                customAlarmName.setText(selected.getName());
                // 自动切换到"自定义..."
                soundComboBox.setValue("自定义...");
            }
        });

        HBox customAlarmBox = new HBox(8, customAlarmField, customBrowseBtn);
        customAlarmBox.setAlignment(Pos.CENTER_LEFT);

        // ComboBox 切换事件：选择内置音效时清空自定义路径
        soundComboBox.setOnAction(e -> {
            String selected = soundComboBox.getValue();
            if (!"自定义...".equals(selected)) {
                // 选择了内置音效，清空自定义路径显示
                customAlarmField.setText("");
                customAlarmName.setText("使用内置: " + selected);
            } else {
                // 切回自定义，恢复之前的路径或保持空
                if (customAlarmField.getText().isEmpty()) {
                    customAlarmName.setText("未选择");
                }
            }
        });

        // 预览按钮（播放当前选中的音效）
        Button previewBtn = new Button("▶ 试听");
        previewBtn.getStyleClass().add("btn-settings");
        javafx.scene.media.MediaPlayer[] previewPlayerHolder = new javafx.scene.media.MediaPlayer[1];

        previewBtn.setOnAction(e -> {
            String selected = soundComboBox.getValue();
            String soundPath;
            if ("自定义...".equals(selected)) {
                soundPath = customAlarmField.getText().trim();
            } else {
                soundPath = builtInSounds.getOrDefault(selected, "audio/beep.wav");
            }

            if (soundPath.isEmpty()) return;

            // 停止之前的预览
            if (previewPlayerHolder[0] != null) {
                previewPlayerHolder[0].stop();
                previewPlayerHolder[0].dispose();
                previewPlayerHolder[0] = null;
            }

            try {
                java.io.File soundFile = new java.io.File(soundPath);
                String soundUrl;
                if (soundFile.exists()) {
                    soundUrl = soundFile.toURI().toString();
                } else {
                    java.net.URL resource = SettingsDialog.class.getResource("/" + soundPath);
                    if (resource != null) {
                        soundUrl = resource.toExternalForm();
                    } else {
                        System.err.println("[SettingsDialog] 音效文件未找到: " + soundPath);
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
                System.err.println("[SettingsDialog] 音效播放失败: " + ex.getMessage());
            }
        });

        HBox soundSelectorBox = new HBox(8, soundComboBox, previewBtn);
        soundSelectorBox.setAlignment(Pos.CENTER_LEFT);

        VBox alarmVBox = new VBox(6, soundSelectorBox, customAlarmBox);
        alarmVBox.setAlignment(Pos.CENTER_LEFT);
        addRow(grid, row++, "音效选择", alarmVBox, "选择内置音效或自定义音频文件");

        // 设置列宽
        grid.getColumnConstraints().addAll(
                col(100),   // 标签列
                col(280),   // 控件列
                col(180)    // 说明列
        );

        dialog.getDialogPane().setContent(grid);

        // 显示对话框并处理保存
        dialog.setResultConverter(btn -> {
            if (btn == saveBtn) {
                // 写入 AppConfig 内存
                String newPath = modelPathField.getText().trim();
                boolean modelChanged = !newPath.equals(currentModelPath) && !newPath.isEmpty();

                cfg.setModelPath(newPath);
                cfg.setCameraIndex(cameraIndex.getValue());
                cfg.setEarThreshold(earThreshold.getValue());
                cfg.setEarClosedFrames(earClosedFrames.getValue());
                cfg.setWindowSize(windowSize.getValue());
                cfg.setFatigueYellow(fatigueYellow.getValue());
                cfg.setFatigueRed(fatigueRed.getValue());
                cfg.setFaceLostTimeout(faceLostTimeout.getValue());

                // 解析音效路径：内置音效或自定义文件
                String selectedSound = soundComboBox.getValue();
                String alarmPath;
                if ("自定义...".equals(selectedSound)) {
                    alarmPath = customAlarmField.getText().trim();
                } else {
                    alarmPath = builtInSounds.getOrDefault(selectedSound, "audio/beep.wav");
                }
                cfg.setAlarmSoundPath(alarmPath);

                // 持久化到 config.json
                cfg.save();

                // 如果模型路径变了，重新加载模型
                if (modelChanged && faceDetector != null) {
                    boolean ok = faceDetector.reloadModel();
                    if (!ok) {
                        System.err.println("[SettingsDialog] 模型切换失败，请检查文件是否正确");
                    }
                }

                System.out.println("[SettingsDialog] 配置已保存并生效");
                return btn;
            }
            return null;
        });

        dialog.showAndWait();
        return dialog.getResult() == saveBtn;
    }

    // ========== UI 辅助方法 ==========

    private static Slider createSlider(double min, double max, double value, double step) {
        Slider slider = new Slider(min, max, value);
        slider.setBlockIncrement(step * 5);
        slider.setMajorTickUnit(step * 10);
        slider.setMinorTickCount((int) ((max - min) / step));
        slider.setShowTickLabels(false);
        slider.setShowTickMarks(false);
        slider.getStyleClass().add("settings-slider");
        HBox.setHgrow(slider, Priority.ALWAYS);
        return slider;
    }

    private static HBox sliderWithLabel(Slider slider, Label valueLabel) {
        HBox box = new HBox(8, slider, valueLabel);
        box.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(slider, Priority.ALWAYS);
        return box;
    }

    private static void addSectionHeader(GridPane grid, int row, String text) {
        Label label = new Label(text);
        label.getStyleClass().add("settings-section");
        GridPane.setColumnSpan(label, 3);
        grid.add(label, 0, row);
    }

    private static void addRow(GridPane grid, int row, String labelText, javafx.scene.Node control, String hint) {
        Label label = new Label(labelText);
        label.getStyleClass().add("settings-label");

        Label hintLabel = new Label(hint);
        hintLabel.getStyleClass().add("settings-hint");
        hintLabel.setWrapText(true);

        grid.add(label, 0, row);
        grid.add(control, 1, row);
        grid.add(hintLabel, 2, row);
    }

    private static ColumnConstraints col(double width) {
        ColumnConstraints cc = new ColumnConstraints();
        cc.setMinWidth(width);
        cc.setPrefWidth(width);
        return cc;
    }
}
