package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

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
     * @return true 如果用户点击了"保存"，false 如果"取消"
     */
    public static boolean show() {
        AppConfig cfg = AppConfig.getInstance();

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("监测参数设置");
        dialog.setHeaderText("调整疲劳检测参数");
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
                cfg.setCameraIndex(cameraIndex.getValue());
                cfg.setEarThreshold(earThreshold.getValue());
                cfg.setEarClosedFrames(earClosedFrames.getValue());
                cfg.setWindowSize(windowSize.getValue());
                cfg.setFatigueYellow(fatigueYellow.getValue());
                cfg.setFatigueRed(fatigueRed.getValue());
                cfg.setFaceLostTimeout(faceLostTimeout.getValue());
                // 持久化到 config.json
                cfg.save();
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
