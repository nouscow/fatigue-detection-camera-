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
                // 检查音频时长，如果超过7.5秒则弹出截取窗口
                javafx.stage.Stage ownerStage = (dialog.getOwner() instanceof javafx.stage.Stage) ? (javafx.stage.Stage) dialog.getOwner() : null;
                checkAndTrimAudio(selected, customAlarmField, customAlarmName, soundComboBox, ownerStage);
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

        // --- 通知设置 ---
        addSectionHeader(grid, row++, "通知");

        CheckBox notificationEnabled = new CheckBox("启用右下角弹窗通知");
        notificationEnabled.setSelected(cfg.isNotificationEnabled());
        notificationEnabled.getStyleClass().add("settings-label");
        addRow(grid, row++, "弹窗通知", notificationEnabled, "严重疲劳时在右下角显示通知");

        // --- 窗口关闭行为 ---
        addSectionHeader(grid, row++, "窗口");

        javafx.collections.ObservableList<String> closeBehaviorOptions = javafx.collections.FXCollections.observableArrayList(
                "每次询问", "最小化到托盘", "直接退出"
        );
        ComboBox<String> closeBehaviorCombo = new ComboBox<>(closeBehaviorOptions);
        String currentCloseBehavior = cfg.getCloseBehavior();
        String closeBehaviorDisplay = switch (currentCloseBehavior) {
            case "minimize_to_tray" -> "最小化到托盘";
            case "exit" -> "直接退出";
            default -> "每次询问";
        };
        closeBehaviorCombo.setValue(closeBehaviorDisplay);
        closeBehaviorCombo.setPrefWidth(180);
        closeBehaviorCombo.getStyleClass().add("settings-spinner");
        addRow(grid, row++, "点击 × 时", closeBehaviorCombo, "关闭按钮的行为");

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

                // 保存截取时间（如果有）
                Object userData = customAlarmField.getUserData();
                if (userData instanceof double[]) {
                    double[] trimTimes = (double[]) userData;
                    cfg.setAlarmTrimStart(trimTimes[0]);
                    cfg.setAlarmTrimEnd(trimTimes[1]);
                } else {
                    // 没有截取信息，重置为 -1
                    cfg.setAlarmTrimStart(-1.0);
                    cfg.setAlarmTrimEnd(-1.0);
                }

                // 保存通知设置
                cfg.setNotificationEnabled(notificationEnabled.isSelected());

                // 保存关闭行为设置
                String selectedCloseBehavior = closeBehaviorCombo.getValue();
                String closeBehaviorValue = switch (selectedCloseBehavior) {
                    case "最小化到托盘" -> "minimize_to_tray";
                    case "直接退出" -> "exit";
                    default -> "ask";
                };
                cfg.setCloseBehavior(closeBehaviorValue);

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

    // ========== 音频截取功能 ==========

    /**
     * 检查音频时长，如果超过7.5秒则弹出截取对话框。
     */
    private static void checkAndTrimAudio(File audioFile, TextField pathField, Label nameLabel, 
                                          ComboBox<String> comboBox, javafx.stage.Stage owner) {
        try {
            String url = audioFile.toURI().toString();
            javafx.scene.media.Media media = new javafx.scene.media.Media(url);
            javafx.scene.media.MediaPlayer player = new javafx.scene.media.MediaPlayer(media);
            
            // 等待元数据加载完成
            player.setOnReady(() -> {
                double durationSec = media.getDuration().toSeconds();
                System.out.println("[SettingsDialog] 音频时长: " + String.format("%.2f", durationSec) + " 秒");
                
                if (durationSec > 7.5) {
                    player.stop();
                    player.dispose();
                    // 弹出截取对话框
                    showTrimDialog(audioFile, pathField, nameLabel, comboBox, owner);
                } else {
                    // 时长符合要求，直接使用
                    player.dispose();
                    pathField.setText(audioFile.getAbsolutePath());
                    nameLabel.setText(audioFile.getName());
                    comboBox.setValue("自定义...");
                }
            });
            
            // 设置超时保护，防止元数据加载卡住
            javafx.animation.PauseTransition timeout = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(3));
            timeout.setOnFinished(ev -> {
                if (player.getStatus() == javafx.scene.media.MediaPlayer.Status.UNKNOWN) {
                    System.err.println("[SettingsDialog] 音频元数据加载超时，直接使用原文件");
                    player.dispose();
                    pathField.setText(audioFile.getAbsolutePath());
                    nameLabel.setText(audioFile.getName());
                    comboBox.setValue("自定义...");
                }
            });
            timeout.play();
            
        } catch (Exception ex) {
            System.err.println("[SettingsDialog] 音频检查失败: " + ex.getMessage());
            // 出错时直接使用原文件
            pathField.setText(audioFile.getAbsolutePath());
            nameLabel.setText(audioFile.getName());
            comboBox.setValue("自定义...");
        }
    }

    /**
     * 显示音频截取对话框。
     */
    private static void showTrimDialog(File audioFile, TextField pathField, Label nameLabel, 
                                       ComboBox<String> comboBox, javafx.stage.Stage owner) {
        Dialog<ButtonType> trimDialog = new Dialog<>();
        trimDialog.setTitle("截取音频");
        trimDialog.setHeaderText("音频超过7.5秒，请截取需要的部分（最长7.5秒）");
        if (owner != null) {
            trimDialog.initOwner(owner);
        }
        
        ButtonType confirmBtn = new ButtonType("确认截取", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        trimDialog.getDialogPane().getButtonTypes().addAll(confirmBtn, cancelBtn);
        trimDialog.getDialogPane().getStylesheets().add(SettingsDialog.class.getResource("/css/style.css").toExternalForm());
        
        VBox content = new VBox(12);
        content.setPadding(new Insets(16));
        content.getStyleClass().add("settings-dialog");
        
        // 播放器
        String url = audioFile.toURI().toString();
        javafx.scene.media.Media media = new javafx.scene.media.Media(url);
        javafx.scene.media.MediaPlayer player = new javafx.scene.media.MediaPlayer(media);
        
        // 总时长
        double totalDuration = media.getDuration().toSeconds();
        Label durationLabel = new Label(String.format("总时长: %.2f 秒", totalDuration));
        durationLabel.getStyleClass().add("settings-label");
        
        // 滑块：起始时间和结束时间
        Slider startSlider = new Slider(0, totalDuration, 0);
        startSlider.setShowTickLabels(true);
        startSlider.setShowTickMarks(true);
        startSlider.setMajorTickUnit(Math.max(1, totalDuration / 10));
        startSlider.setBlockIncrement(0.1);
        startSlider.setPrefWidth(300);
        startSlider.getStyleClass().add("trim-slider");
        
        Slider endSlider = new Slider(0, totalDuration, Math.min(7.5, totalDuration));
        endSlider.setShowTickLabels(true);
        endSlider.setShowTickMarks(true);
        endSlider.setMajorTickUnit(Math.max(1, totalDuration / 10));
        endSlider.setBlockIncrement(0.1);
        endSlider.setPrefWidth(300);
        endSlider.getStyleClass().add("trim-slider");
        
        Label startLabel = new Label(String.format("开始: %.2f 秒", 0.0));
        Label endLabel = new Label(String.format("结束: %.2f 秒", Math.min(7.5, totalDuration)));
        
        // 限制截取长度不超过7.5秒
        endSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            double start = startSlider.getValue();
            double end = newVal.doubleValue();
            if (end - start > 7.5) {
                endSlider.setValue(start + 7.5);
            }
            if (end <= start) {
                endSlider.setValue(start + 0.5);
            }
            endLabel.setText(String.format("结束: %.2f 秒 (%.2f 秒)", end, end - start));
        });
        
        startSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            double end = endSlider.getValue();
            double start = newVal.doubleValue();
            if (end - start > 7.5) {
                startSlider.setValue(end - 7.5);
            }
            if (start >= end) {
                startSlider.setValue(end - 0.5);
            }
            startLabel.setText(String.format("开始: %.2f 秒", start));
        });
        
        // 播放/暂停按钮
        Button playBtn = new Button("▶ 播放选中部分");
        Button stopBtn = new Button("⏹ 停止");
        HBox playBox = new HBox(8, playBtn, stopBtn);
        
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
            
            trimPlayer.seek(javafx.util.Duration.seconds(startTime));
            trimPlayer.play();
            
            // 到达结束时间自动停止
            javafx.animation.AnimationTimer timer = new javafx.animation.AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (trimPlayer.getCurrentTime().toSeconds() >= endTime) {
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
        
        content.getChildren().addAll(
            durationLabel,
            new Label("截取范围:"),
            startSlider, startLabel,
            endSlider, endLabel,
            playBox
        );
        
        trimDialog.getDialogPane().setContent(content);
        
        // 对话框显示后，滑块已渲染到场景中，此时 lookup(".track") 才能找到节点
        trimDialog.setOnShown(event -> {
            // 初始化蓝色填充
            updateSliderStyle(startSlider, totalDuration);
            updateSliderStyle(endSlider, totalDuration);
            
            // 监听值变化，动态更新蓝色填充
            startSlider.valueProperty().addListener((obs, oldVal, newVal) -> 
                updateSliderStyle(startSlider, totalDuration));
            endSlider.valueProperty().addListener((obs, oldVal, newVal) -> 
                updateSliderStyle(endSlider, totalDuration));
        });
        
        trimDialog.setResultConverter(btn -> {
            if (btn == confirmBtn) {
                // 保存原文件路径和截取信息
                pathField.setText(audioFile.getAbsolutePath());
                nameLabel.setText(audioFile.getName() + " (已截取)");
                comboBox.setValue("自定义...");
                
                // 存储截取信息到 UserData，供保存时使用
                double startTime = startSlider.getValue();
                double endTime = endSlider.getValue();
                pathField.setUserData(new double[]{startTime, endTime});
                
                player.dispose();
                return confirmBtn;
            } else {
                player.dispose();
                return null;
            }
        });
        
        trimDialog.showAndWait();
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

    /**
     * 动态更新滑块的蓝色进度条样式。
     * 通过 lookup 查找 track 节点并设置 linear-gradient 背景。
     */
    private static void updateSliderStyle(Slider slider, double max) {
        javafx.scene.Node track = slider.lookup(".track");
        if (track != null) {
            double value = slider.getValue();
            double percent = (value / max) * 100;
            String style = String.format(
                "-fx-background-color: linear-gradient(to right, #2196F3 0%%, #2196F3 %.1f%%, rgba(33,150,243,0.2) %.1f%%, rgba(33,150,243,0.2) 100%%);",
                percent, percent
            );
            track.setStyle(style);
        }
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
