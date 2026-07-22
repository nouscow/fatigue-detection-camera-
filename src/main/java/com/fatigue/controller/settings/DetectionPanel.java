package com.fatigue.controller.settings;

import com.fatigue.config.AppConfig;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.FileChooser;

import java.io.File;

/**
 * 「检测参数」设置面板。
 */
public class DetectionPanel implements SettingsPanel {

    private final SettingsContext ctx;
    private final GridPane root;

    // 控件引用 — 供 saveToConfig / loadFromConfig 使用
    private TextField modelPathField;
    private Label modelFileName;
    private Spinner<Integer> cameraIndex;
    private Slider brightnessSlider;
    private Label brightnessVal;
    private HBox brightnessBox;
    private CheckBox autoExposure;
    private Slider earThreshold;
    private Label earThresholdVal;
    private Spinner<Integer> earClosedFrames;
    private Spinner<Integer> windowSize;
    private Slider fatigueYellow;
    private Label yellowVal;
    private Slider fatigueRed;
    private Label redVal;
    private Spinner<Integer> faceLostTimeout;

    /** 记录初始模型路径，用于判断是否变更。 */
    private String initialModelPath;

    public DetectionPanel(SettingsContext ctx) {
        this.ctx = ctx;
        root = SettingsUtils.createGrid();
        buildUI();
    }

    private void buildUI() {
        int row = 0;

        // ---- 模型 ----
        SettingsUtils.addSectionHeader(root, row++, "模型");
        modelPathField = new TextField();
        modelPathField.setPrefWidth(220);
        modelPathField.setEditable(false);
        modelPathField.getStyleClass().add("settings-hint");
        modelFileName = new Label();
        modelFileName.getStyleClass().add("settings-label");
        Button browseBtn = new Button("浏览…");
        browseBtn.getStyleClass().add("btn-settings");
        browseBtn.setOnAction(e -> browseModel());
        HBox modelBox = new HBox(8, modelPathField, browseBtn);
        modelBox.setAlignment(Pos.CENTER_LEFT);
        SettingsUtils.addRow(root, row++, "模型文件", modelBox, "选择 .onnx 人脸关键点模型");

        // ---- 摄像头 ----
        SettingsUtils.addSectionHeader(root, row++, "摄像头");
        cameraIndex = new Spinner<>(0, 10, 0);
        cameraIndex.setEditable(true);
        cameraIndex.getStyleClass().add("settings-spinner");
        SettingsUtils.addRow(root, row++, "摄像头编号", cameraIndex, "系统默认摄像头通常为 0");

        brightnessSlider = SettingsUtils.createSlider(-100, 100, 0, 1);
        brightnessVal = new Label("0");
        brightnessVal.getStyleClass().add("slider-value");
        brightnessSlider.valueProperty()
                .addListener((obs, old, val) -> brightnessVal.setText(String.format("%d", val.intValue())));
        brightnessBox = SettingsUtils.sliderWithLabel(brightnessSlider, brightnessVal);
        SettingsUtils.addRow(root, row++, "画面亮度", brightnessBox, "降低亮度可改善强光下眼睛识别");

        autoExposure = new CheckBox("自动调节曝光");
        autoExposure.getStyleClass().add("settings-label");
        autoExposure.setOnAction(e -> {
            brightnessSlider.setDisable(autoExposure.isSelected());
            brightnessBox.setOpacity(autoExposure.isSelected() ? 0.5 : 1.0);
        });
        SettingsUtils.addRow(root, row++, "自动曝光", autoExposure, "根据环境亮度自动调节画面亮度");

        // ---- EAR ----
        SettingsUtils.addSectionHeader(root, row++, "眼部检测 (EAR)");
        earThreshold = SettingsUtils.createSlider(0.05, 0.50, 0.20, 0.01);
        earThresholdVal = new Label(String.format("%.2f", earThreshold.getValue()));
        earThresholdVal.getStyleClass().add("slider-value");
        earThreshold.valueProperty()
                .addListener((obs, old, val) -> earThresholdVal.setText(String.format("%.2f", val.doubleValue())));
        HBox earThresholdBox = SettingsUtils.sliderWithLabel(earThreshold, earThresholdVal);
        SettingsUtils.addRow(root, row++, "闭眼阈值", earThresholdBox, "低于此值视为闭眼");

        earClosedFrames = new Spinner<>(1, 30, 3);
        earClosedFrames.setEditable(true);
        earClosedFrames.getStyleClass().add("settings-spinner");
        SettingsUtils.addRow(root, row++, "闭眼帧数", earClosedFrames, "连续多少帧判定为一次闭眼");

        // ---- 疲劳判定 ----
        SettingsUtils.addSectionHeader(root, row++, "疲劳判定");
        windowSize = new Spinner<>(30, 300, 60);
        windowSize.setEditable(true);
        windowSize.getStyleClass().add("settings-spinner");
        SettingsUtils.addRow(root, row++, "滑窗大小", windowSize, "疲劳指数计算的帧数窗口");

        fatigueYellow = SettingsUtils.createSlider(10, 60, 25, 1);
        yellowVal = new Label(String.format("%.0f", fatigueYellow.getValue()));
        yellowVal.getStyleClass().add("slider-value");
        fatigueYellow.valueProperty()
                .addListener((obs, old, val) -> yellowVal.setText(String.format("%.0f", val.doubleValue())));
        HBox yellowBox = SettingsUtils.sliderWithLabel(fatigueYellow, yellowVal);
        SettingsUtils.addRow(root, row++, "轻度疲劳阈值", yellowBox, "疲劳指数 >= 此值 → 黄色预警");

        fatigueRed = SettingsUtils.createSlider(30, 100, 50, 1);
        redVal = new Label(String.format("%.0f", fatigueRed.getValue()));
        redVal.getStyleClass().add("slider-value");
        fatigueRed.valueProperty()
                .addListener((obs, old, val) -> redVal.setText(String.format("%.0f", val.doubleValue())));
        HBox redBox = SettingsUtils.sliderWithLabel(fatigueRed, redVal);
        SettingsUtils.addRow(root, row++, "重度疲劳阈值", redBox, "疲劳指数 >= 此值 → 红色报警");

        // ---- 其他 ----
        SettingsUtils.addSectionHeader(root, row++, "其他");
        faceLostTimeout = new Spinner<>(30, 600, 120);
        faceLostTimeout.setEditable(true);
        faceLostTimeout.getStyleClass().add("settings-spinner");
        SettingsUtils.addRow(root, row++, "人脸丢失超时", faceLostTimeout, "超过此帧数未检测到人脸则重置状态");

        root.getColumnConstraints().addAll(SettingsUtils.col(100), SettingsUtils.col(280), SettingsUtils.col(160));

        // 恢复默认按钮
        Button resetBtn = new Button("恢复默认");
        resetBtn.getStyleClass().add("btn-settings");
        resetBtn.setMaxWidth(Double.MAX_VALUE);
        resetBtn.setOnAction(e -> resetToDefaults());
        GridPane.setColumnSpan(resetBtn, 3);
        root.add(resetBtn, 0, row);
    }

    private void browseModel() {
        FileChooser fc = new FileChooser();
        fc.setTitle("选择人脸关键点模型");
        fc.getExtensionFilters().addAll(new FileChooser.ExtensionFilter("ONNX 模型", "*.onnx"),
                new FileChooser.ExtensionFilter("所有文件", "*.*"));
        String currentText = modelPathField.getText().trim();
        if (!currentText.isEmpty()) {
            File currentFile = new File(currentText);
            if (currentFile.getParentFile() != null && currentFile.getParentFile().exists()) {
                fc.setInitialDirectory(currentFile.getParentFile());
            }
        }
        File selected = fc.showOpenDialog(ctx.owner());
        if (selected != null) {
            modelPathField.setText(selected.getAbsolutePath());
            modelFileName.setText(selected.getName());
        }
    }

    private void resetToDefaults() {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "确定要将检测参数恢复为默认值吗？", ButtonType.YES, ButtonType.NO);
        confirm.initOwner(ctx.owner());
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
                earThresholdVal.setText(String.format("%.2f", AppConfig.DEFAULT_EAR_THRESHOLD));
                earClosedFrames.getValueFactory().setValue(AppConfig.DEFAULT_EAR_CLOSED_FRAMES);
                windowSize.getValueFactory().setValue(AppConfig.DEFAULT_WINDOW_SIZE);
                fatigueYellow.setValue(AppConfig.DEFAULT_FATIGUE_YELLOW);
                yellowVal.setText(String.format("%.0f", AppConfig.DEFAULT_FATIGUE_YELLOW));
                fatigueRed.setValue(AppConfig.DEFAULT_FATIGUE_RED);
                redVal.setText(String.format("%.0f", AppConfig.DEFAULT_FATIGUE_RED));
                faceLostTimeout.getValueFactory().setValue(AppConfig.DEFAULT_FACE_LOST_TIMEOUT);
            }
        });
    }

    @Override
    public String getCategoryName() {
        return "检测参数";
    }

    @Override
    public Node getNode() {
        return root;
    }

    @Override
    public void loadFromConfig() {
        AppConfig cfg = AppConfig.getInstance();
        initialModelPath = cfg.getModelPath();
        modelPathField.setText(initialModelPath);
        modelFileName.setText(new File(initialModelPath).getName());
        cameraIndex.getValueFactory().setValue(cfg.getCameraIndex());
        brightnessSlider.setValue(cfg.getManualBrightness());
        brightnessVal.setText(String.format("%d", cfg.getManualBrightness()));
        autoExposure.setSelected(cfg.isAutoExposureEnabled());
        brightnessSlider.setDisable(cfg.isAutoExposureEnabled());
        brightnessBox.setOpacity(cfg.isAutoExposureEnabled() ? 0.5 : 1.0);
        earThreshold.setValue(cfg.getEarThreshold());
        earThresholdVal.setText(String.format("%.2f", cfg.getEarThreshold()));
        earClosedFrames.getValueFactory().setValue(cfg.getEarClosedFrames());
        windowSize.getValueFactory().setValue(cfg.getWindowSize());
        fatigueYellow.setValue(cfg.getFatigueYellow());
        yellowVal.setText(String.format("%.0f", cfg.getFatigueYellow()));
        fatigueRed.setValue(cfg.getFatigueRed());
        redVal.setText(String.format("%.0f", cfg.getFatigueRed()));
        faceLostTimeout.getValueFactory().setValue(cfg.getFaceLostTimeout());
    }

    @Override
    public PanelSaveResult saveToConfig() {
        AppConfig cfg = AppConfig.getInstance();
        String newPath = modelPathField.getText().trim();
        boolean modelChanged = !newPath.equals(initialModelPath) && !newPath.isEmpty();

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

        return new PanelSaveResult(modelChanged, false);
    }
}
