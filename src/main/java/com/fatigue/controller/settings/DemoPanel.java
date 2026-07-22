package com.fatigue.controller.settings;

import com.fatigue.config.AppConfig;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.stage.FileChooser;

import java.io.File;

/**
 * 「演示模式」设置面板。
 */
public class DemoPanel implements SettingsPanel {

    private final SettingsContext ctx;
    private final GridPane root;
    private ComboBox<String> sourceCombo;
    private TextField videoPathField;
    private Label videoFileName;
    private CheckBox videoLoop;

    public DemoPanel(SettingsContext ctx) {
        this.ctx = ctx;
        root = SettingsUtils.createGrid();
        buildUI();
    }

    private void buildUI() {
        int row = 0;

        SettingsUtils.addSectionHeader(root, row++, "数据源");

        ObservableList<String> sourceOptions = FXCollections.observableArrayList("摄像头（实时）", "视频文件");
        sourceCombo = new ComboBox<>(sourceOptions);
        sourceCombo.setPrefWidth(200);
        sourceCombo.getStyleClass().add("settings-spinner");
        SettingsUtils.addRow(root, row++, "数据源", sourceCombo, "切换实时摄像头或离线视频文件");

        SettingsUtils.addSectionHeader(root, row++, "视频文件");

        videoPathField = new TextField();
        videoPathField.setPrefWidth(220);
        videoPathField.setEditable(false);
        videoPathField.getStyleClass().add("settings-hint");
        videoFileName = new Label("未选择");
        videoFileName.getStyleClass().add("settings-label");
        Button videoBrowseBtn = new Button("浏览…");
        videoBrowseBtn.getStyleClass().add("btn-settings");
        videoBrowseBtn.setOnAction(e -> browseVideo());
        HBox videoBox = new HBox(8, videoPathField, videoBrowseBtn);
        videoBox.setAlignment(Pos.CENTER_LEFT);
        SettingsUtils.addRow(root, row++, "视频路径", videoBox, "选择用于离线演示的视频文件");

        videoLoop = new CheckBox("循环播放");
        videoLoop.getStyleClass().add("settings-label");
        SettingsUtils.addRow(root, row++, "播放设置", videoLoop, "视频播放完毕后自动重新开始");

        root.getColumnConstraints().addAll(SettingsUtils.col(100), SettingsUtils.col(280), SettingsUtils.col(160));

        Button resetBtn = new Button("恢复默认");
        resetBtn.getStyleClass().add("btn-settings");
        resetBtn.setMaxWidth(Double.MAX_VALUE);
        resetBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "确定要将演示模式设置恢复为默认值吗？", ButtonType.YES,
                    ButtonType.NO);
            confirm.initOwner(ctx.owner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    sourceCombo.setValue("摄像头（实时）");
                    videoPathField.setText("");
                    videoFileName.setText("未选择");
                    videoLoop.setSelected(true);
                }
            });
        });
        GridPane.setColumnSpan(resetBtn, 3);
        root.add(resetBtn, 0, row);
    }

    private void browseVideo() {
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
        File selected = fc.showOpenDialog(ctx.owner());
        if (selected != null) {
            videoPathField.setText(selected.getAbsolutePath());
            videoFileName.setText(selected.getName());
            sourceCombo.setValue("视频文件");
        }
    }

    @Override
    public String getCategoryName() {
        return "演示";
    }

    @Override
    public Node getNode() {
        return root;
    }

    @Override
    public void loadFromConfig() {
        AppConfig cfg = AppConfig.getInstance();
        sourceCombo.setValue("video".equals(cfg.getCameraSource()) ? "视频文件" : "摄像头（实时）");
        videoPathField.setText(cfg.getVideoPath());
        String vp = cfg.getVideoPath();
        if (vp != null && !vp.isEmpty()) {
            videoFileName.setText(new File(vp).getName());
        } else {
            videoFileName.setText("未选择");
        }
        videoLoop.setSelected(cfg.isVideoLoop());
    }

    @Override
    public PanelSaveResult saveToConfig() {
        AppConfig cfg = AppConfig.getInstance();
        String selectedSource = "视频文件".equals(sourceCombo.getValue()) ? "video" : "camera";
        cfg.setCameraSource(selectedSource);
        cfg.setVideoPath(videoPathField.getText().trim());
        cfg.setVideoLoop(videoLoop.isSelected());
        return PanelSaveResult.NONE;
    }
}
