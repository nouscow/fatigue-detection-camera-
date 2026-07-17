package com.fatigue.controller.settings;

import com.fatigue.config.AppConfig;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.layout.GridPane;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * 「通知与窗口」设置面板。
 */
public class NotificationPanel implements SettingsPanel {

    private final GridPane root;
    private CheckBox notificationEnabled;
    private ComboBox<String> closeBehaviorCombo;

    public NotificationPanel(SettingsContext ctx) {
        root = SettingsUtils.createGrid();
        buildUI(ctx);
    }

    private void buildUI(SettingsContext ctx) {
        int row = 0;

        SettingsUtils.addSectionHeader(root, row++, "通知");
        notificationEnabled = new CheckBox("启用右下角弹窗通知");
        notificationEnabled.getStyleClass().add("settings-label");
        SettingsUtils.addRow(root, row++, "弹窗通知", notificationEnabled, "严重疲劳时在右下角显示通知");

        SettingsUtils.addSectionHeader(root, row++, "窗口");
        ObservableList<String> options = FXCollections.observableArrayList(
                "每次询问", "最小化到托盘", "直接退出");
        closeBehaviorCombo = new ComboBox<>(options);
        closeBehaviorCombo.setPrefWidth(180);
        closeBehaviorCombo.getStyleClass().add("settings-spinner");
        SettingsUtils.addRow(root, row++, "点击 × 时", closeBehaviorCombo, "关闭按钮的行为");

        root.getColumnConstraints().addAll(
                SettingsUtils.col(100), SettingsUtils.col(280), SettingsUtils.col(160));

        Button resetBtn = new Button("恢复默认");
        resetBtn.getStyleClass().add("btn-settings");
        resetBtn.setMaxWidth(Double.MAX_VALUE);
        resetBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "确定要将通知与窗口设置恢复为默认值吗？", ButtonType.YES, ButtonType.NO);
            confirm.initOwner(ctx.owner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    notificationEnabled.setSelected(true);
                    closeBehaviorCombo.setValue("每次询问");
                }
            });
        });
        GridPane.setColumnSpan(resetBtn, 3);
        root.add(resetBtn, 0, row);
    }

    @Override
    public String getCategoryName() { return "通知与窗口"; }

    @Override
    public Node getNode() { return root; }

    @Override
    public void loadFromConfig() {
        AppConfig cfg = AppConfig.getInstance();
        notificationEnabled.setSelected(cfg.isNotificationEnabled());

        String closeBehavior = switch (cfg.getCloseBehavior()) {
            case "minimize_to_tray" -> "最小化到托盘";
            case "exit" -> "直接退出";
            default -> "每次询问";
        };
        closeBehaviorCombo.setValue(closeBehavior);
    }

    @Override
    public PanelSaveResult saveToConfig() {
        AppConfig cfg = AppConfig.getInstance();
        cfg.setNotificationEnabled(notificationEnabled.isSelected());

        String selected = closeBehaviorCombo.getValue();
        String value = switch (selected) {
            case "最小化到托盘" -> "minimize_to_tray";
            case "直接退出" -> "exit";
            default -> "ask";
        };
        cfg.setCloseBehavior(value);
        return PanelSaveResult.NONE;
    }
}
