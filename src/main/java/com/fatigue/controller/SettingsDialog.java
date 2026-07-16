package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.service.FaceDetectorService;
import com.fatigue.service.PersonRegistry;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 齿轮设置对话框 — 运行时修改配置参数
 *
 * <p>左侧分类栏 + 右侧内容区的分栏布局。</p>
 */
public class SettingsDialog {

    /**
     * 显示设置对话框（兼容旧调用，无人脸识别）。
     */
    public static boolean show(javafx.stage.Stage owner, FaceDetectorService faceDetectorService) {
        return show(owner, faceDetectorService, null);
    }

    /**
     * 显示设置对话框（含人脸库管理）。
     *
     * @param owner 父窗口
     * @param faceDetectorService 人脸检测服务（用于模型重载）
     * @param personRegistry 人脸注册管理器（可为 null，启用时显示人脸库管理功能）
     */
    public static boolean show(javafx.stage.Stage owner, FaceDetectorService faceDetectorService,
                                PersonRegistry personRegistry) {
        AppConfig cfg = AppConfig.getInstance();

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("设置");
        dialog.setHeaderText(null);
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.getDialogPane().getStyleClass().add("settings-dialog");
        dialog.getDialogPane().getStylesheets().add(
                SettingsDialog.class.getResource("/css/style.css").toExternalForm());

        ButtonType saveBtn = new ButtonType("保存", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(saveBtn, cancelBtn);

        // ===== 主布局：左侧分类栏 + 右侧内容区 =====
        HBox mainLayout = new HBox(0);

        // --- 左侧分类栏 ---
        VBox sidebar = new VBox(0);
        sidebar.setPrefWidth(140);
        sidebar.setMinWidth(140);
        sidebar.getStyleClass().add("settings-sidebar");

        // --- 右侧内容区 ---
        StackPane contentArea = new StackPane();
        contentArea.getStyleClass().add("settings-content");
        HBox.setHgrow(contentArea, Priority.ALWAYS);

        // ===== 构建各分类面板 =====
        // 用 LinkedHashMap 保持插入顺序
        Map<String, javafx.scene.Node> panels = new LinkedHashMap<>();
        Map<String, Label> categoryLabels = new LinkedHashMap<>();
        String[] selectedCategory = {null};

        // ---------- 1. 检测参数 ----------
        GridPane detectGrid = createGrid();
        int row = 0;

        // 模型
        addSectionHeader(detectGrid, row++, "模型");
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
                    new FileChooser.ExtensionFilter("所有文件", "*.*"));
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
        addRow(detectGrid, row++, "模型文件", modelBox, "选择 .onnx 人脸关键点模型");

        // 摄像头
        addSectionHeader(detectGrid, row++, "摄像头");
        Spinner<Integer> cameraIndex = new Spinner<>(0, 10, cfg.getCameraIndex());
        cameraIndex.setEditable(true);
        cameraIndex.getStyleClass().add("settings-spinner");
        addRow(detectGrid, row++, "摄像头编号", cameraIndex, "系统默认摄像头通常为 0");

        // 亮度调节
        Slider brightnessSlider = createSlider(-100, 100, cfg.getCameraBrightness(), 1);
        Label brightnessVal = new Label(String.format("%d", cfg.getCameraBrightness()));
        brightnessVal.getStyleClass().add("slider-value");
        brightnessSlider.valueProperty().addListener((obs, old, val) ->
                brightnessVal.setText(String.format("%d", val.intValue())));
        HBox brightnessBox = sliderWithLabel(brightnessSlider, brightnessVal);
        addRow(detectGrid, row++, "画面亮度", brightnessBox, "降低亮度可改善强光下眼睛识别");

        // 自动曝光
        CheckBox autoExposure = new CheckBox("自动调节曝光");
        autoExposure.setSelected(cfg.isAutoExposureEnabled());
        autoExposure.getStyleClass().add("settings-label");
        // 启用自动曝光时禁用手动亮度滑块
        autoExposure.setOnAction(e -> {
            brightnessSlider.setDisable(autoExposure.isSelected());
            brightnessBox.setOpacity(autoExposure.isSelected() ? 0.5 : 1.0);
        });
        brightnessSlider.setDisable(autoExposure.isSelected());
        brightnessBox.setOpacity(autoExposure.isSelected() ? 0.5 : 1.0);
        addRow(detectGrid, row++, "自动曝光", autoExposure, "根据环境亮度自动调节画面亮度");

        // EAR
        addSectionHeader(detectGrid, row++, "眼部检测 (EAR)");
        Slider earThreshold = createSlider(0.05, 0.50, cfg.getEarThreshold(), 0.01);
        Label earThresholdVal = new Label(String.format("%.2f", cfg.getEarThreshold()));
        earThresholdVal.getStyleClass().add("slider-value");
        earThreshold.valueProperty().addListener((obs, old, val) ->
                earThresholdVal.setText(String.format("%.2f", val.doubleValue())));
        HBox earThresholdBox = sliderWithLabel(earThreshold, earThresholdVal);
        addRow(detectGrid, row++, "闭眼阈值", earThresholdBox, "低于此值视为闭眼");
        Spinner<Integer> earClosedFrames = new Spinner<>(1, 30, cfg.getEarClosedFrames());
        earClosedFrames.setEditable(true);
        earClosedFrames.getStyleClass().add("settings-spinner");
        addRow(detectGrid, row++, "闭眼帧数", earClosedFrames, "连续多少帧判定为一次闭眼");

        // 疲劳判定
        addSectionHeader(detectGrid, row++, "疲劳判定");
        Spinner<Integer> windowSize = new Spinner<>(30, 300, cfg.getWindowSize());
        windowSize.setEditable(true);
        windowSize.getStyleClass().add("settings-spinner");
        addRow(detectGrid, row++, "滑窗大小", windowSize, "疲劳指数计算的帧数窗口");
        Slider fatigueYellow = createSlider(10, 60, cfg.getFatigueYellow(), 1);
        Label yellowVal = new Label(String.format("%.0f", cfg.getFatigueYellow()));
        yellowVal.getStyleClass().add("slider-value");
        fatigueYellow.valueProperty().addListener((obs, old, val) ->
                yellowVal.setText(String.format("%.0f", val.doubleValue())));
        HBox yellowBox = sliderWithLabel(fatigueYellow, yellowVal);
        addRow(detectGrid, row++, "轻度疲劳阈值", yellowBox, "疲劳指数 >= 此值 → 黄色预警");
        Slider fatigueRed = createSlider(30, 100, cfg.getFatigueRed(), 1);
        Label redVal = new Label(String.format("%.0f", cfg.getFatigueRed()));
        redVal.getStyleClass().add("slider-value");
        fatigueRed.valueProperty().addListener((obs, old, val) ->
                redVal.setText(String.format("%.0f", val.doubleValue())));
        HBox redBox = sliderWithLabel(fatigueRed, redVal);
        addRow(detectGrid, row++, "重度疲劳阈值", redBox, "疲劳指数 >= 此值 → 红色报警");

        // 其他
        addSectionHeader(detectGrid, row++, "其他");
        Spinner<Integer> faceLostTimeout = new Spinner<>(30, 600, cfg.getFaceLostTimeout());
        faceLostTimeout.setEditable(true);
        faceLostTimeout.getStyleClass().add("settings-spinner");
        addRow(detectGrid, row++, "人脸丢失超时", faceLostTimeout, "超过此帧数未检测到人脸则重置状态");

        detectGrid.getColumnConstraints().addAll(col(100), col(280), col(160));
        // 恢复默认按钮
        Button resetDetectBtn = new Button("恢复默认");
        resetDetectBtn.getStyleClass().add("btn-settings");
        resetDetectBtn.setMaxWidth(Double.MAX_VALUE);
        resetDetectBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定要将检测参数恢复为默认值吗？", ButtonType.YES, ButtonType.NO);
            confirm.initOwner(dialog.getOwner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    modelPathField.setText(AppConfig.DEFAULT_MODEL_PATH);
                    modelFileName.setText("face_mesh.onnx");
                    cameraIndex.getValueFactory().setValue(AppConfig.DEFAULT_CAMERA_INDEX);
                    brightnessSlider.setValue(0);
                    autoExposure.setSelected(false);
                    brightnessSlider.setDisable(false);
                    brightnessBox.setOpacity(1.0);
                    earThreshold.setValue(AppConfig.DEFAULT_EAR_THRESHOLD);
                    earClosedFrames.getValueFactory().setValue(AppConfig.DEFAULT_EAR_CLOSED_FRAMES);
                    windowSize.getValueFactory().setValue(AppConfig.DEFAULT_WINDOW_SIZE);
                    fatigueYellow.setValue(AppConfig.DEFAULT_FATIGUE_YELLOW);
                    fatigueRed.setValue(AppConfig.DEFAULT_FATIGUE_RED);
                    faceLostTimeout.getValueFactory().setValue(AppConfig.DEFAULT_FACE_LOST_TIMEOUT);
                }
            });
        });
        GridPane.setColumnSpan(resetDetectBtn, 3);
        detectGrid.add(resetDetectBtn, 0, row);
        panels.put("检测参数", detectGrid);

        // ---------- 2. 报警音效 ----------
        GridPane soundGrid = createGrid();
        row = 0;
        addSectionHeader(soundGrid, row++, "报警音效");

        String currentAlarmPath = cfg.getAlarmSoundPath();
        java.util.Map<String, String> builtInSounds = AppConfig.getBuiltInAlarmSounds();
        String currentDisplayName = "自定义...";
        boolean isCustom = true;
        for (java.util.Map.Entry<String, String> entry : builtInSounds.entrySet()) {
            if (currentAlarmPath.equals(entry.getValue()) || currentAlarmPath.endsWith(entry.getValue())) {
                currentDisplayName = entry.getKey();
                isCustom = false;
                break;
            }
        }
        javafx.collections.ObservableList<String> soundOptions = javafx.collections.FXCollections.observableArrayList();
        soundOptions.addAll(builtInSounds.keySet());
        soundOptions.add("自定义...");
        ComboBox<String> soundComboBox = new ComboBox<>(soundOptions);
        soundComboBox.setValue(currentDisplayName);
        soundComboBox.setPrefWidth(220);
        soundComboBox.getStyleClass().add("settings-spinner");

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
                    new FileChooser.ExtensionFilter("所有文件", "*.*"));
            String currentText = customAlarmField.getText().trim();
            if (!currentText.isEmpty()) {
                File currentFile = new File(currentText);
                if (currentFile.getParentFile() != null && currentFile.getParentFile().exists()) {
                    fc.setInitialDirectory(currentFile.getParentFile());
                }
            }
            File selected = fc.showOpenDialog(dialog.getOwner());
            if (selected != null) {
                javafx.stage.Stage ownerStage = (dialog.getOwner() instanceof javafx.stage.Stage) ? (javafx.stage.Stage) dialog.getOwner() : null;
                checkAndTrimAudio(selected, customAlarmField, customAlarmName, soundComboBox, ownerStage);
            }
        });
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
        addRow(soundGrid, row++, "音效选择", alarmVBox, "选择内置音效或自定义音频文件");

        soundGrid.getColumnConstraints().addAll(col(100), col(280), col(160));
        // 恢复默认按钮
        Button resetSoundBtn = new Button("恢复默认");
        resetSoundBtn.getStyleClass().add("btn-settings");
        resetSoundBtn.setMaxWidth(Double.MAX_VALUE);
        resetSoundBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定要将报警音效恢复为默认值吗？", ButtonType.YES, ButtonType.NO);
            confirm.initOwner(dialog.getOwner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    soundComboBox.setValue("短促蜂鸣（默认）");
                    customAlarmField.setText("");
                    customAlarmName.setText("使用内置: 短促蜂鸣（默认）");
                    customAlarmField.setUserData(null);
                }
            });
        });
        GridPane.setColumnSpan(resetSoundBtn, 3);
        soundGrid.add(resetSoundBtn, 0, row);
        panels.put("报警音效", soundGrid);

        // ---------- 3. 通知与窗口 ----------
        GridPane uiGrid = createGrid();
        row = 0;

        addSectionHeader(uiGrid, row++, "通知");
        CheckBox notificationEnabled = new CheckBox("启用右下角弹窗通知");
        notificationEnabled.setSelected(cfg.isNotificationEnabled());
        notificationEnabled.getStyleClass().add("settings-label");
        addRow(uiGrid, row++, "弹窗通知", notificationEnabled, "严重疲劳时在右下角显示通知");

        addSectionHeader(uiGrid, row++, "窗口");
        javafx.collections.ObservableList<String> closeBehaviorOptions = javafx.collections.FXCollections.observableArrayList(
                "每次询问", "最小化到托盘", "直接退出");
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
        addRow(uiGrid, row++, "点击 × 时", closeBehaviorCombo, "关闭按钮的行为");

        uiGrid.getColumnConstraints().addAll(col(100), col(280), col(160));
        // 恢复默认按钮
        Button resetUiBtn = new Button("恢复默认");
        resetUiBtn.getStyleClass().add("btn-settings");
        resetUiBtn.setMaxWidth(Double.MAX_VALUE);
        resetUiBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定要将通知与窗口设置恢复为默认值吗？", ButtonType.YES, ButtonType.NO);
            confirm.initOwner(dialog.getOwner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    notificationEnabled.setSelected(true);
                    closeBehaviorCombo.setValue("每次询问");
                }
            });
        });
        GridPane.setColumnSpan(resetUiBtn, 3);
        uiGrid.add(resetUiBtn, 0, row);
        panels.put("通知与窗口", uiGrid);

        // ---------- 4. 云端智能体 ----------
        GridPane agentGrid = createGrid();
        row = 0;

        addSectionHeader(agentGrid, row++, "云端智能体");

        CheckBox agentEnabled = new CheckBox("启用云端智能体");
        agentEnabled.setSelected(cfg.isAgentEnabled());
        agentEnabled.getStyleClass().add("settings-label");
        addRow(agentGrid, row++, "启用", agentEnabled, "疲劳预警时调用云端 API 获取建议");

        TextField agentEndpoint = new TextField(cfg.getAgentEndpoint());
        agentEndpoint.setPrefWidth(280);
        agentEndpoint.setPromptText("https://api.openai.com/v1/chat/completions");
        agentEndpoint.getStyleClass().add("settings-hint");
        addRow(agentGrid, row++, "API 端点", agentEndpoint, "OpenAI 兼容的 API 地址");

        PasswordField agentApiKey = new PasswordField();
        agentApiKey.setPrefWidth(280);
        agentApiKey.setPromptText("sk-...");
        agentApiKey.getStyleClass().add("settings-hint");
        String existingKey = cfg.getAgentApiKey();
        if (existingKey != null && !existingKey.isEmpty()) {
            agentApiKey.setText(existingKey);
        }
        addRow(agentGrid, row++, "API Key", agentApiKey, "存储在 secrets.properties，不会提交到 Git");

        TextField agentModel = new TextField(cfg.getAgentModel());
        agentModel.setPrefWidth(180);
        agentModel.setPromptText("gpt-3.5-turbo");
        agentModel.getStyleClass().add("settings-hint");
        addRow(agentGrid, row++, "模型名称", agentModel, "如 gpt-3.5-turbo / qwen-turbo");

        Button testConnBtn = new Button("测试连接");
        testConnBtn.getStyleClass().add("btn-settings");
        Label testConnResult = new Label();
        testConnResult.getStyleClass().add("settings-hint");
        HBox testConnBox = new HBox(8, testConnBtn, testConnResult);
        testConnBox.setAlignment(Pos.CENTER_LEFT);
        addRow(agentGrid, row++, "连接测试", testConnBox, "验证 API 是否可用");

        testConnBtn.setOnAction(e -> {
            String ep = agentEndpoint.getText().trim();
            String ak = agentApiKey.getText().trim();
            String md = agentModel.getText().trim();
            if (ep.isEmpty() || ak.isEmpty()) {
                testConnResult.setText("请填写端点和 API Key");
                testConnResult.setTextFill(javafx.scene.paint.Color.web("#FF8B94"));
                return;
            }
            testConnBtn.setDisable(true);
            testConnResult.setText("测试中...");
            testConnResult.setTextFill(javafx.scene.paint.Color.web("#5A5A7A"));
            new Thread(() -> {
                try {
                    com.fatigue.service.OpenAiCompatibleProvider provider =
                        new com.fatigue.service.OpenAiCompatibleProvider(ep, ak, md);
                    boolean ok = provider.testConnection();
                    javafx.application.Platform.runLater(() -> {
                        testConnBtn.setDisable(false);
                        if (ok) {
                            testConnResult.setText("连接成功");
                            testConnResult.setTextFill(javafx.scene.paint.Color.web("#4CAF50"));
                        } else {
                            testConnResult.setText("连接失败，请检查配置");
                            testConnResult.setTextFill(javafx.scene.paint.Color.web("#FF8B94"));
                        }
                    });
                } catch (Exception ex) {
                    javafx.application.Platform.runLater(() -> {
                        testConnBtn.setDisable(false);
                        testConnResult.setText("错误: " + ex.getMessage());
                        testConnResult.setTextFill(javafx.scene.paint.Color.web("#FF8B94"));
                    });
                }
            }).start();
        });

        agentGrid.getColumnConstraints().addAll(col(100), col(280), col(160));
        // 恢复默认按钮
        Button resetAgentBtn = new Button("恢复默认");
        resetAgentBtn.getStyleClass().add("btn-settings");
        resetAgentBtn.setMaxWidth(Double.MAX_VALUE);
        resetAgentBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定要将云端智能体设置恢复为默认值吗？", ButtonType.YES, ButtonType.NO);
            confirm.initOwner(dialog.getOwner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    agentEnabled.setSelected(false);
                    agentEndpoint.setText("https://api.openai.com/v1/chat/completions");
                    agentApiKey.clear();
                    agentModel.setText("gpt-3.5-turbo");
                    testConnResult.setText("");
                }
            });
        });
        GridPane.setColumnSpan(resetAgentBtn, 3);
        agentGrid.add(resetAgentBtn, 0, row);
        panels.put("云端智能体", agentGrid);

        // ---------- 5. 演示模式 ----------
        GridPane demoGrid = createGrid();
        row = 0;

        addSectionHeader(demoGrid, row++, "数据源");

        javafx.collections.ObservableList<String> sourceOptions = javafx.collections.FXCollections.observableArrayList(
                "摄像头（实时）", "视频文件");
        ComboBox<String> sourceCombo = new ComboBox<>(sourceOptions);
        String currentSource = cfg.getCameraSource();
        sourceCombo.setValue("video".equals(currentSource) ? "视频文件" : "摄像头（实时）");
        sourceCombo.setPrefWidth(200);
        sourceCombo.getStyleClass().add("settings-spinner");
        addRow(demoGrid, row++, "数据源", sourceCombo, "切换实时摄像头或离线视频文件");

        addSectionHeader(demoGrid, row++, "视频文件");

        TextField videoPathField = new TextField(cfg.getVideoPath());
        videoPathField.setPrefWidth(220);
        videoPathField.setEditable(false);
        videoPathField.getStyleClass().add("settings-hint");
        Label videoFileName = new Label();
        String vp = cfg.getVideoPath();
        if (vp != null && !vp.isEmpty()) {
            videoFileName.setText(new File(vp).getName());
        } else {
            videoFileName.setText("未选择");
        }
        videoFileName.getStyleClass().add("settings-label");
        Button videoBrowseBtn = new Button("浏览…");
        videoBrowseBtn.getStyleClass().add("btn-settings");
        videoBrowseBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("选择演示视频文件");
            fc.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("视频文件", "*.mp4", "*.avi", "*.mkv", "*.mov", "*.flv", "*.wmv"),
                    new FileChooser.ExtensionFilter("所有文件", "*.*"));
            String currentText = videoPathField.getText().trim();
            if (!currentText.isEmpty()) {
                File currentFile = new File(currentText);
                if (currentFile.getParentFile() != null && currentFile.getParentFile().exists()) {
                    fc.setInitialDirectory(currentFile.getParentFile());
                }
            }
            File selected = fc.showOpenDialog(dialog.getOwner());
            if (selected != null) {
                videoPathField.setText(selected.getAbsolutePath());
                videoFileName.setText(selected.getName());
                sourceCombo.setValue("视频文件");
            }
        });
        HBox videoBox = new HBox(8, videoPathField, videoBrowseBtn);
        videoBox.setAlignment(Pos.CENTER_LEFT);
        addRow(demoGrid, row++, "视频路径", videoBox, "选择用于离线演示的视频文件");

        CheckBox videoLoop = new CheckBox("循环播放");
        videoLoop.setSelected(cfg.isVideoLoop());
        videoLoop.getStyleClass().add("settings-label");
        addRow(demoGrid, row++, "播放设置", videoLoop, "视频播放完毕后自动重新开始");

        demoGrid.getColumnConstraints().addAll(col(100), col(280), col(160));
        // 恢复默认按钮
        Button resetDemoBtn = new Button("恢复默认");
        resetDemoBtn.getStyleClass().add("btn-settings");
        resetDemoBtn.setMaxWidth(Double.MAX_VALUE);
        resetDemoBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定要将演示模式设置恢复为默认值吗？", ButtonType.YES, ButtonType.NO);
            confirm.initOwner(dialog.getOwner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    sourceCombo.setValue("摄像头（实时）");
                    videoPathField.setText("");
                    videoFileName.setText("未选择");
                    videoLoop.setSelected(true);
                }
            });
        });
        GridPane.setColumnSpan(resetDemoBtn, 3);
        demoGrid.add(resetDemoBtn, 0, row);
        panels.put("演示", demoGrid);

        // ---------- 6. 个人档案 ----------
        VBox profilePanel = new VBox(0);
        profilePanel.setPadding(new Insets(0));

        // 顶部标题栏
        Label profileTitle = new Label("个人档案与历史记录");
        profileTitle.getStyleClass().add("settings-section");
        profileTitle.setPadding(new Insets(12, 16, 8, 16));

        // 工具栏：搜索框、新增人员、导出CSV
        TextField searchField = new TextField();
        searchField.setPromptText("搜索姓名/工号...");
        searchField.setPrefWidth(160);
        searchField.getStyleClass().addAll("settings-hint", "profile-search-field");
        Button addPersonBtn = new Button("+ 新增人员");
        addPersonBtn.getStyleClass().add("btn-settings");
        Button exportCsvBtn = new Button("导出CSV");
        exportCsvBtn.getStyleClass().add("btn-settings");
        HBox toolBar = new HBox(8, addPersonBtn, searchField, new Pane(), exportCsvBtn);
        HBox.setHgrow(toolBar.getChildren().get(2), Priority.ALWAYS);
        toolBar.setAlignment(Pos.CENTER_LEFT);
        toolBar.setPadding(new Insets(0, 16, 8, 16));

        // TabPane：人员管理 + 历史会话
        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabPane.setPrefHeight(380);
        tabPane.getStyleClass().add("profile-tab-pane");

        // ===== Tab 1: 人员管理 =====
        VBox personsTabContent = new VBox(6);
        personsTabContent.setPadding(new Insets(8));

        ListView<com.fatigue.db.entity.Person> personListView = new ListView<>();
        personListView.setPrefHeight(300);
        personListView.getStyleClass().add("profile-list-view");
        personListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(com.fatigue.db.entity.Person item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String name = item.getName() != null ? item.getName() : "";
                    String dept = item.getDepartment() != null ? item.getDepartment() : "";
                    String eid = item.getEmployeeId() != null ? item.getEmployeeId() : "";
                    boolean hasFace = item.getEmbedding() != null && item.getEmbedding().length > 0;
                    String faceIcon = hasFace ? "\u2705" : "\u274C";
                    Label nameLabel = new Label(faceIcon + " " + name);
                    nameLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #4A4A6A;");
                    Label detailLabel = new Label(eid + (dept.isEmpty() ? "" : " · " + dept));
                    detailLabel.setStyle("-fx-text-fill: #8A8AA0; -fx-font-size: 11px;");
                    VBox cell = new VBox(2, nameLabel, detailLabel);
                    setGraphic(cell);
                    setText(null);
                }
            }
        });

        HBox personBtnBox = new HBox(6);
        personBtnBox.setPadding(new Insets(6, 0, 0, 0));
        Button editPersonBtn = new Button("编辑");
        editPersonBtn.getStyleClass().add("btn-settings");
        Button deletePersonBtn = new Button("删除");
        deletePersonBtn.getStyleClass().add("btn-settings");
        Button registerFaceBtn = new Button("注册人脸");
        registerFaceBtn.getStyleClass().add("btn-settings");
        registerFaceBtn.setDisable(personRegistry == null);
        if (personRegistry == null) {
            registerFaceBtn.setTooltip(new Tooltip("人脸识别服务未启用"));
        }
        Button deleteFaceBtn = new Button("删除人脸");
        deleteFaceBtn.getStyleClass().add("btn-settings");
        deleteFaceBtn.setDisable(personRegistry == null);
        personBtnBox.getChildren().addAll(editPersonBtn, deletePersonBtn,
                new Pane(), registerFaceBtn, deleteFaceBtn);
        HBox.setHgrow(personBtnBox.getChildren().get(2), Priority.ALWAYS);

        personsTabContent.getChildren().addAll(personListView, personBtnBox);
        Tab personsTab = new Tab("人员管理", personsTabContent);

        // ===== Tab 2: 历史会话 =====
        VBox sessionsTabContent = new VBox(6);
        sessionsTabContent.setPadding(new Insets(8));

        Label sessionHintLabel = new Label("请先在「人员管理」中选择人员");
        sessionHintLabel.getStyleClass().add("profile-hint-label");
        sessionHintLabel.setPadding(new Insets(8));

        ListView<com.fatigue.db.entity.Session> sessionListView = new ListView<>();
        sessionListView.setPrefHeight(300);
        sessionListView.getStyleClass().add("profile-list-view");
        sessionListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(com.fatigue.db.entity.Session item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String time = item.getStartTime() != null ? item.getStartTime().toString().replace("T", " ").substring(0, 16) : "--";
                    long dur = item.getDurationSeconds() != null ? item.getDurationSeconds() : 0;
                    String state = item.getFinalState() != null ? item.getFinalState() : "NORMAL";
                    String stateText = switch (state) {
                        case "RED" -> "重度疲劳";
                        case "YELLOW" -> "轻度疲劳";
                        default -> "正常";
                    };
                    String stateColor = switch (state) {
                        case "RED" -> "#FF8B94";
                        case "YELLOW" -> "#FFD3B6";
                        default -> "#A8E6CF";
                    };
                    Label timeLabel = new Label(time);
                    timeLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #4A4A6A;");
                    Label infoLabel = new Label(String.format("时长: %d分%d秒  状态: %s", dur / 60, dur % 60, stateText));
                    infoLabel.setStyle("-fx-text-fill: #8A8AA0; -fx-font-size: 11px;");
                    Label stateIndicator = new Label("●");
                    stateIndicator.setStyle("-fx-text-fill: " + stateColor + "; -fx-font-size: 14;");
                    HBox topRow = new HBox(6, stateIndicator, timeLabel);
                    topRow.setAlignment(Pos.CENTER_LEFT);
                    VBox cell = new VBox(2, topRow, infoLabel);
                    setGraphic(cell);
                    setText(null);
                }
            }
        });

        HBox sessionBtnBox = new HBox(6);
        sessionBtnBox.setPadding(new Insets(6, 0, 0, 0));
        Button viewDetailBtn = new Button("查看详情");
        viewDetailBtn.getStyleClass().add("btn-settings");
        Button deleteSessionBtn = new Button("删除");
        deleteSessionBtn.getStyleClass().add("btn-settings");
        sessionBtnBox.getChildren().addAll(viewDetailBtn, deleteSessionBtn);

        sessionsTabContent.getChildren().addAll(sessionListView, sessionBtnBox);
        Tab sessionsTab = new Tab("历史会话", sessionsTabContent);

        tabPane.getTabs().addAll(personsTab, sessionsTab);

        // 底部统计信息
        Label profileStats = new Label("共 0 人 | 0 次会话 | 总监测 0 小时");
        profileStats.getStyleClass().add("profile-stats-label");

        profilePanel.getChildren().addAll(profileTitle, toolBar, tabPane, profileStats);

        // 确保数据库已初始化
        com.fatigue.db.DatabaseManager.getInstance().init();

        // 加载数据
        com.fatigue.db.FaceDataRepository profileRepo = new com.fatigue.db.FaceDataRepository();
        java.util.concurrent.atomic.AtomicReference<com.fatigue.db.entity.Person> selectedPerson = new java.util.concurrent.atomic.AtomicReference<>();

        Runnable refreshPersons = () -> {
            try {
                java.util.List<com.fatigue.db.entity.Person> persons = profileRepo.getAllPersons();
                personListView.getItems().setAll(persons);
                selectedPerson.set(null);
                sessionListView.getItems().clear();
                profileStats.setText(String.format("共 %d 人 | 0 次会话 | 总监测 0 小时", persons.size()));
            } catch (Exception ex) {
                System.err.println("[SettingsDialog] 加载人员列表失败: " + ex.getMessage());
                profileStats.setText("数据库连接失败: " + ex.getMessage());
            }
        };
        refreshPersons.run();

        personListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            selectedPerson.set(newVal);
            if (newVal != null) {
                try {
                    java.util.List<com.fatigue.db.entity.Session> sessions = profileRepo.getSessionsByPerson(newVal.getId());
                    sessionListView.getItems().setAll(sessions);
                    long totalSeconds = sessions.stream().mapToLong(s -> s.getDurationSeconds() != null ? s.getDurationSeconds() : 0).sum();
                    profileStats.setText(String.format("共 %d 人 | %d 次会话 | 总监测 %.1f 小时",
                            personListView.getItems().size(), sessions.size(), totalSeconds / 3600.0));
                    sessionHintLabel.setVisible(false);
                    sessionHintLabel.setManaged(false);
                    // 自动切换到历史会话标签
                    tabPane.getSelectionModel().select(sessionsTab);
                } catch (Exception ex) {
                    sessionListView.getItems().clear();
                    profileStats.setText("加载会话失败: " + ex.getMessage());
                }
            } else {
                sessionListView.getItems().clear();
                sessionHintLabel.setVisible(true);
                sessionHintLabel.setManaged(true);
            }
        });

        // 搜索过滤
        searchField.textProperty().addListener((obs, oldVal, newVal) -> {
            String query = newVal == null ? "" : newVal.trim().toLowerCase();
            try {
                if (query.isEmpty()) {
                    personListView.getItems().setAll(profileRepo.getAllPersons());
                } else {
                    personListView.getItems().setAll(
                        profileRepo.getAllPersons().stream()
                            .filter(p -> (p.getName() != null && p.getName().toLowerCase().contains(query))
                                    || (p.getEmployeeId() != null && p.getEmployeeId().toLowerCase().contains(query)))
                            .toList()
                    );
                }
            } catch (Exception ex) {
                System.err.println("[SettingsDialog] 搜索失败: " + ex.getMessage());
            }
        });

        // 新增人员
        addPersonBtn.setOnAction(e -> {
            Dialog<com.fatigue.db.entity.Person> personDialog = new Dialog<>();
            personDialog.setTitle("新增人员");
            personDialog.setHeaderText(null);
            if (dialog.getOwner() != null) personDialog.initOwner(dialog.getOwner());
            personDialog.getDialogPane().getStylesheets().add(
                    SettingsDialog.class.getResource("/css/style.css").toExternalForm());
            ButtonType okBtn = new ButtonType("确定", ButtonBar.ButtonData.OK_DONE);
            ButtonType cancelBtn2 = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
            personDialog.getDialogPane().getButtonTypes().addAll(okBtn, cancelBtn2);

            GridPane g = createGrid();
            TextField nameF = new TextField(); nameF.setPromptText("必填"); nameF.setPrefWidth(180);
            TextField eidF = new TextField(); eidF.setPromptText("如 EMP001"); eidF.setPrefWidth(180);
            TextField deptF = new TextField(); deptF.setPromptText("如 技术部"); deptF.setPrefWidth(180);
            TextArea notesF = new TextArea(); notesF.setPrefRowCount(2); notesF.setPrefWidth(180);
            addRow(g, 0, "姓名", nameF, "必填");
            addRow(g, 1, "工号", eidF, "可选");
            addRow(g, 2, "部门", deptF, "可选");
            addRow(g, 3, "备注", notesF, "可选");
            g.getColumnConstraints().addAll(col(80), col(200), col(160));
            personDialog.getDialogPane().setContent(g);

            personDialog.setResultConverter(btn -> {
                if (btn == okBtn) {
                    String name = nameF.getText().trim();
                    if (name.isEmpty()) return null;
                    com.fatigue.db.entity.Person p = new com.fatigue.db.entity.Person(name, eidF.getText().trim(), deptF.getText().trim());
                    p.setNotes(notesF.getText().trim());
                    return p;
                }
                return null;
            });
            personDialog.showAndWait().ifPresent(p -> {
                try {
                    long id = profileRepo.insertPerson(p);
                    if (id > 0) {
                        refreshPersons.run();
                    } else {
                        new Alert(Alert.AlertType.ERROR, "新增人员失败，请重试。").showAndWait();
                    }
                } catch (Exception ex) {
                    new Alert(Alert.AlertType.ERROR, "数据库错误: " + ex.getMessage()).showAndWait();
                }
            });
        });

        // 编辑人员
        editPersonBtn.setOnAction(e -> {
            com.fatigue.db.entity.Person p = personListView.getSelectionModel().getSelectedItem();
            if (p == null) { return; }
            Dialog<com.fatigue.db.entity.Person> personDialog = new Dialog<>();
            personDialog.setTitle("编辑人员");
            personDialog.setHeaderText(null);
            if (dialog.getOwner() != null) personDialog.initOwner(dialog.getOwner());
            personDialog.getDialogPane().getStylesheets().add(
                    SettingsDialog.class.getResource("/css/style.css").toExternalForm());
            ButtonType okBtn = new ButtonType("确定", ButtonBar.ButtonData.OK_DONE);
            ButtonType cancelBtn2 = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
            personDialog.getDialogPane().getButtonTypes().addAll(okBtn, cancelBtn2);

            GridPane g = createGrid();
            TextField nameF = new TextField(p.getName() != null ? p.getName() : ""); nameF.setPrefWidth(180);
            TextField eidF = new TextField(p.getEmployeeId() != null ? p.getEmployeeId() : ""); eidF.setPrefWidth(180);
            TextField deptF = new TextField(p.getDepartment() != null ? p.getDepartment() : ""); deptF.setPrefWidth(180);
            TextArea notesF = new TextArea(); notesF.setPrefRowCount(2); notesF.setPrefWidth(180);
            notesF.setText(p.getNotes() != null ? p.getNotes() : "");
            addRow(g, 0, "姓名", nameF, "必填");
            addRow(g, 1, "工号", eidF, "可选");
            addRow(g, 2, "部门", deptF, "可选");
            addRow(g, 3, "备注", notesF, "可选");
            g.getColumnConstraints().addAll(col(80), col(200), col(160));
            personDialog.getDialogPane().setContent(g);

            personDialog.setResultConverter(btn -> {
                if (btn == okBtn) {
                    String name = nameF.getText().trim();
                    if (name.isEmpty()) return null;
                    p.setName(name);
                    p.setEmployeeId(eidF.getText().trim());
                    p.setDepartment(deptF.getText().trim());
                    p.setNotes(notesF.getText().trim());
                    return p;
                }
                return null;
            });
            personDialog.showAndWait().ifPresent(pp -> {
                try {
                    profileRepo.updatePerson(pp);
                    refreshPersons.run();
                } catch (Exception ex) {
                    new Alert(Alert.AlertType.ERROR, "更新失败: " + ex.getMessage()).showAndWait();
                }
            });
        });

        // 删除人员
        deletePersonBtn.setOnAction(e -> {
            com.fatigue.db.entity.Person p = personListView.getSelectionModel().getSelectedItem();
            if (p == null) return;
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定要删除人员「" + p.getName() + "」及其所有会话记录吗？\n此操作不可撤销。",
                    ButtonType.YES, ButtonType.NO);
            confirm.initOwner(dialog.getOwner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    try {
                        profileRepo.deletePerson(p.getId());
                        refreshPersons.run();
                    } catch (Exception ex) {
                        new Alert(Alert.AlertType.ERROR, "删除失败: " + ex.getMessage()).showAndWait();
                    }
                }
            });
        });

        // 注册人脸 — 从照片文件提取 embedding 并注册
        registerFaceBtn.setOnAction(e -> {
            com.fatigue.db.entity.Person p = personListView.getSelectionModel().getSelectedItem();
            if (p == null) {
                new Alert(Alert.AlertType.WARNING, "请先选择一名人员").showAndWait();
                return;
            }
            FileChooser fc = new FileChooser();
            fc.setTitle("选择人脸照片");
            fc.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("图片文件", "*.jpg", "*.jpeg", "*.png", "*.bmp"),
                    new FileChooser.ExtensionFilter("所有文件", "*.*"));
            File imgFile = fc.showOpenDialog(dialog.getOwner());
            if (imgFile == null) return;

            try {
                // 用 OpenCV 加载图片并提取 embedding
                org.bytedeco.opencv.opencv_core.Mat bgr =
                        org.bytedeco.opencv.global.opencv_imgcodecs.imread(imgFile.getAbsolutePath());
                if (bgr == null || bgr.empty()) {
                    new Alert(Alert.AlertType.ERROR, "无法读取图片文件").showAndWait();
                    return;
                }
                // 裁剪为正方形（取中心区域）
                int w = bgr.cols(), h = bgr.rows();
                int side = Math.min(w, h);
                int x = (w - side) / 2, y = (h - side) / 2;
                org.bytedeco.opencv.opencv_core.Mat cropped = new org.bytedeco.opencv.opencv_core.Mat(
                        bgr, new org.bytedeco.opencv.opencv_core.Rect(x, y, side, side));

                float[] embedding = personRegistry.getRecognitionService().extractEmbedding(cropped);
                bgr.release();
                cropped.release();

                if (embedding == null) {
                    new Alert(Alert.AlertType.ERROR, "特征提取失败，请检查照片是否包含清晰人脸").showAndWait();
                    return;
                }

                boolean ok = personRegistry.registerFace(p.getId(), embedding);
                if (ok) {
                    new Alert(Alert.AlertType.INFORMATION,
                            "人脸注册成功！\n人员: " + p.getName()).showAndWait();
                    refreshPersons.run();
                } else {
                    new Alert(Alert.AlertType.ERROR, "人脸注册失败").showAndWait();
                }
            } catch (Exception ex) {
                new Alert(Alert.AlertType.ERROR, "注册失败: " + ex.getMessage()).showAndWait();
            }
        });

        // 删除人脸 — 删除人员的人脸 embedding
        deleteFaceBtn.setOnAction(e -> {
            com.fatigue.db.entity.Person p = personListView.getSelectionModel().getSelectedItem();
            if (p == null) return;
            if (p.getEmbedding() == null || p.getEmbedding().length == 0) {
                new Alert(Alert.AlertType.INFORMATION, "该人员尚未注册人脸").showAndWait();
                return;
            }
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定要删除「" + p.getName() + "」的人脸数据吗？\n删除后将无法自动识别此人。",
                    ButtonType.YES, ButtonType.NO);
            confirm.initOwner(dialog.getOwner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    try {
                        personRegistry.getRecognitionService().removeFace(p.getId());
                        refreshPersons.run();
                    } catch (Exception ex) {
                        new Alert(Alert.AlertType.ERROR, "删除失败: " + ex.getMessage()).showAndWait();
                    }
                }
            });
        });

        // 查看会话详情
        viewDetailBtn.setOnAction(e -> {
            com.fatigue.db.entity.Session s = sessionListView.getSelectionModel().getSelectedItem();
            if (s == null) return;
            com.fatigue.db.entity.Person p = selectedPerson.get();
            javafx.stage.Stage detailOwner = (dialog.getOwner() instanceof javafx.stage.Stage) ? (javafx.stage.Stage) dialog.getOwner() : null;
            SessionDetailDialog.show(detailOwner, s, p, profileRepo);
        });

        // 删除会话
        deleteSessionBtn.setOnAction(e -> {
            com.fatigue.db.entity.Session s = sessionListView.getSelectionModel().getSelectedItem();
            if (s == null) return;
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定要删除此会话记录吗？\n此操作不可撤销。",
                    ButtonType.YES, ButtonType.NO);
            confirm.initOwner(dialog.getOwner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    try {
                        profileRepo.deleteSession(s.getId());
                        if (selectedPerson.get() != null) {
                            sessionListView.getItems().setAll(profileRepo.getSessionsByPerson(selectedPerson.get().getId()));
                        }
                    } catch (Exception ex) {
                        new Alert(Alert.AlertType.ERROR, "删除失败: " + ex.getMessage()).showAndWait();
                    }
                }
            });
        });

        // 导出CSV（脱敏）
        exportCsvBtn.setOnAction(e -> {
            com.fatigue.db.entity.Person p = selectedPerson.get();
            if (p == null) { return; }
            java.util.List<com.fatigue.db.entity.Session> sessions = profileRepo.getSessionsByPerson(p.getId());
            if (sessions.isEmpty()) {
                new Alert(Alert.AlertType.INFORMATION, "该人员暂无会话记录可导出。").showAndWait();
                return;
            }
            javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
            fc.setTitle("导出CSV（脱敏）");
            fc.setInitialFileName("fatigue_export_" + System.currentTimeMillis() + ".csv");
            fc.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("CSV文件", "*.csv"));
            File file = fc.showSaveDialog(dialog.getOwner());
            if (file != null) {
                com.fatigue.service.DataExportService.exportSessionsCsv(file, sessions);
                new Alert(Alert.AlertType.INFORMATION, "已导出 " + sessions.size() + " 条记录到:\n" + file.getAbsolutePath()).showAndWait();
            }
        });

        panels.put("个人档案", profilePanel);

        // ===== 组装侧边栏 + 内容切换 =====
        for (String category : panels.keySet()) {
            Label catLabel = new Label(category);
            catLabel.getStyleClass().add("settings-nav-item");
            catLabel.setPadding(new Insets(10, 16, 10, 16));
            catLabel.setMaxWidth(Double.MAX_VALUE);
            catLabel.setOnMouseEntered(e -> {
                if (!catLabel.getStyleClass().contains("settings-nav-item-hover")
                    && !catLabel.getStyleClass().contains("settings-nav-item-active")) {
                    catLabel.getStyleClass().add("settings-nav-item-hover");
                }
            });
            catLabel.setOnMouseExited(e -> {
                catLabel.getStyleClass().remove("settings-nav-item-hover");
            });
            catLabel.setOnMouseClicked(e -> selectCategory(category, panels, contentArea, categoryLabels));
            sidebar.getChildren().add(catLabel);
            categoryLabels.put(category, catLabel);
        }

        // 默认选中第一项
        String firstCategory = panels.keySet().iterator().next();
        selectCategory(firstCategory, panels, contentArea, categoryLabels);

        mainLayout.getChildren().addAll(sidebar, contentArea);

        // 设置对话框最小宽度
        dialog.getDialogPane().setMinWidth(620);
        dialog.getDialogPane().setContent(mainLayout);

        // ===== 保存逻辑 =====
        dialog.setResultConverter(btn -> {
            if (btn == saveBtn) {
                String newPath = modelPathField.getText().trim();
                boolean modelChanged = !newPath.equals(currentModelPath) && !newPath.isEmpty();

                cfg.setModelPath(newPath);
                cfg.setCameraIndex(cameraIndex.getValue());
                cfg.setCameraBrightness((int) brightnessSlider.getValue());
                cfg.setAutoExposureEnabled(autoExposure.isSelected());
                cfg.setEarThreshold(earThreshold.getValue());
                cfg.setEarClosedFrames(earClosedFrames.getValue());
                cfg.setWindowSize(windowSize.getValue());
                cfg.setFatigueYellow(fatigueYellow.getValue());
                cfg.setFatigueRed(fatigueRed.getValue());
                cfg.setFaceLostTimeout(faceLostTimeout.getValue());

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

                cfg.setNotificationEnabled(notificationEnabled.isSelected());

                String selectedCloseBehavior = closeBehaviorCombo.getValue();
                String closeBehaviorValue = switch (selectedCloseBehavior) {
                    case "最小化到托盘" -> "minimize_to_tray";
                    case "直接退出" -> "exit";
                    default -> "ask";
                };
                cfg.setCloseBehavior(closeBehaviorValue);

                cfg.setAgentEnabled(agentEnabled.isSelected());
                cfg.setAgentEndpoint(agentEndpoint.getText().trim());
                cfg.setAgentApiKey(agentApiKey.getText().trim());
                cfg.setAgentModel(agentModel.getText().trim());

                // 演示模式设置
                String selectedSource = "视频文件".equals(sourceCombo.getValue()) ? "video" : "camera";
                cfg.setCameraSource(selectedSource);
                cfg.setVideoPath(videoPathField.getText().trim());
                cfg.setVideoLoop(videoLoop.isSelected());

                cfg.save();
                com.fatigue.service.AgentClient.getInstance().reload();

                if (modelChanged && faceDetectorService != null) {
                    boolean ok = faceDetectorService.reloadModel();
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

    /**
     * 切换分类面板：隐藏所有面板，显示选中面板，更新侧边栏高亮。
     */
    private static void selectCategory(String category, Map<String, javafx.scene.Node> panels,
                                       StackPane contentArea, Map<String, Label> categoryLabels) {
        // 隐藏所有面板
        for (javafx.scene.Node panel : panels.values()) {
            if (panel != null) {
                panel.setVisible(false);
                panel.setManaged(false);
            }
        }
        // 显示选中面板
        javafx.scene.Node target = panels.get(category);
        if (target != null) {
            if (!contentArea.getChildren().contains(target)) {
                contentArea.getChildren().add(target);
            }
            target.setVisible(true);
            target.setManaged(true);
        }

        // 更新侧边栏高亮
        for (Map.Entry<String, Label> entry : categoryLabels.entrySet()) {
            Label lbl = entry.getValue();
            lbl.getStyleClass().remove("settings-nav-item-active");
            lbl.getStyleClass().remove("settings-nav-item-hover");
            if (entry.getKey().equals(category)) {
                lbl.getStyleClass().add("settings-nav-item-active");
            }
        }
    }

    private static GridPane createGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(14);
        grid.setPadding(new Insets(16, 20, 16, 16));
        grid.getStyleClass().add("settings-grid");
        return grid;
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
                    // 弹出截取对话框，传入已知的时长
                    showTrimDialog(audioFile, pathField, nameLabel, comboBox, owner, durationSec);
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
                                       ComboBox<String> comboBox, javafx.stage.Stage owner,
                                       double totalDuration) {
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
        
        String url = audioFile.toURI().toString();
        
        // 使用调用方传入的可靠时长，而非 media.getDuration()（可能返回 UNKNOWN/NaN）
        Label durationLabel = new Label(String.format("总时长: %.2f 秒", totalDuration));
        durationLabel.getStyleClass().add("settings-label");
        
        // 滑块：起始时间和结束时间（无刻度线，保证拖动平滑）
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
        Label endLabel = new Label(String.format("结束: %.2f 秒 (%.2f 秒)", Math.min(7.5, totalDuration), Math.min(7.5, totalDuration)));
        
        // 两个滑块完全独立移动，互不影响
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
                double startTime = startSlider.getValue();
                double endTime = endSlider.getValue();
                
                // 校验截取范围
                if (endTime <= startTime) {
                    endTime = startTime + 0.5;
                }
                if (endTime - startTime > 7.5) {
                    endTime = startTime + 7.5;
                    javafx.scene.control.Alert warn = new javafx.scene.control.Alert(
                            javafx.scene.control.Alert.AlertType.WARNING);
                    warn.setHeaderText(null);
                    warn.setContentText("截取范围超过 7.5 秒，已自动调整为 7.5 秒");
                    warn.initOwner(trimDialog.getOwner());
                    warn.showAndWait();
                }
                
                // 保存原文件路径和截取信息
                pathField.setText(audioFile.getAbsolutePath());
                nameLabel.setText(audioFile.getName() + " (已截取)");
                comboBox.setValue("自定义...");
                
                // 存储截取信息到 UserData，供保存时使用
                pathField.setUserData(new double[]{startTime, endTime});
                
                return confirmBtn;
            } else {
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
