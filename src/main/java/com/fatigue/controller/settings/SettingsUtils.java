package com.fatigue.controller.settings;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/**
 * 设置面板的通用 UI 工具方法。
 *
 * <p>
 * 从 SettingsDialog 中提取的静态辅助方法，供各面板类复用。
 * </p>
 */
public final class SettingsUtils {

    private SettingsUtils() {
    }

    /** 创建标准设置 GridPane（3 列布局：标签 | 控件 | 提示）。 */
    public static GridPane createGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(14);
        grid.setPadding(new Insets(16, 20, 16, 16));
        grid.getStyleClass().add("settings-grid");
        return grid;
    }

    /** 添加分区标题（横跨 3 列）。 */
    public static void addSectionHeader(GridPane grid, int row, String text) {
        Label label = new Label(text);
        label.getStyleClass().add("settings-section");
        GridPane.setColumnSpan(label, 3);
        grid.add(label, 0, row);
    }

    /**
     * 添加一行设置项：标签 + 控件 + 提示文字。
     */
    public static void addRow(GridPane grid, int row, String labelText, Node control, String hint) {
        Label label = new Label(labelText);
        label.getStyleClass().add("settings-label");

        Label hintLabel = new Label(hint);
        hintLabel.getStyleClass().add("settings-hint");
        hintLabel.setWrapText(true);

        grid.add(label, 0, row);
        grid.add(control, 1, row);
        grid.add(hintLabel, 2, row);
    }

    /** 创建标准设置滑块（无刻度线，平滑拖动）。 */
    public static Slider createSlider(double min, double max, double value, double step) {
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

    /** 创建滑块 + 数值标签的 HBox。 */
    public static HBox sliderWithLabel(Slider slider, Label valueLabel) {
        HBox box = new HBox(8, slider, valueLabel);
        box.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(slider, Priority.ALWAYS);
        return box;
    }

    /**
     * 动态更新滑块的蓝色进度条样式。 通过 lookup 查找 track 节点并设置 linear-gradient 背景。
     */
    public static void updateSliderStyle(Slider slider, double max) {
        Node track = slider.lookup(".track");
        if (track != null) {
            double value = slider.getValue();
            double percent = (value / max) * 100;
            String style = String.format(
                    "-fx-background-color: linear-gradient(to right, #2196F3 0%%, #2196F3 %.1f%%, rgba(33,150,243,0.2) %.1f%%, rgba(33,150,243,0.2) 100%%);",
                    percent, percent);
            track.setStyle(style);
        }
    }

    /** 创建固定宽度的列约束。 */
    public static ColumnConstraints col(double width) {
        ColumnConstraints cc = new ColumnConstraints();
        cc.setMinWidth(width);
        cc.setPrefWidth(width);
        return cc;
    }
}
