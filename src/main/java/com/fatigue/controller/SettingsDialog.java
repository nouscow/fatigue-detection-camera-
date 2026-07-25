package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.controller.settings.AgentPanel;
import com.fatigue.controller.settings.AlarmPanel;
import com.fatigue.controller.settings.DetectionPanel;
import com.fatigue.controller.settings.DemoPanel;
import com.fatigue.controller.settings.NotificationPanel;
import com.fatigue.controller.settings.PanelSaveResult;
import com.fatigue.controller.settings.ProfilePanel;
import com.fatigue.controller.settings.SettingsContext;
import com.fatigue.controller.settings.SettingsPanel;
import com.fatigue.db.DatabaseManager;
import com.fatigue.service.AgentClient;
import com.fatigue.service.FaceDetectorService;
import com.fatigue.service.PersonRegistry;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 齿轮设置对话框 — 运行时修改配置参数
 *
 * <p>
 * 左侧分类栏 + 右侧内容区的分栏布局。 各分类面板由独立的 {@link SettingsPanel} 实现类提供， SettingsDialog
 * 仅负责编排与保存。
 * </p>
 */
public class SettingsDialog {

    private static final Logger logger = LoggerFactory.getLogger(SettingsDialog.class);

    /**
     * 显示设置对话框（兼容旧调用，无人脸识别）。
     */
    public static boolean show(javafx.stage.Stage owner, FaceDetectorService faceDetectorService) {
        return show(owner, faceDetectorService, null, null, null, null);
    }

    /**
     * 显示设置对话框（含人脸库管理）。
     *
     * @param owner
     *            父窗口
     * @param faceDetectorService
     *            人脸检测服务（用于模型重载）
     * @param personRegistry
     *            人脸注册管理器（可为 null，启用时显示人脸库管理功能）
     */
    public static boolean show(javafx.stage.Stage owner, FaceDetectorService faceDetectorService,
            PersonRegistry personRegistry) {
        return show(owner, faceDetectorService, personRegistry, null, null, null);
    }

    /**
     * 显示设置对话框（含人脸库管理和智能体客户端）。
     *
     * @param owner
     *            父窗口
     * @param faceDetectorService
     *            人脸检测服务（用于模型重载）
     * @param personRegistry
     *            人脸注册管理器（可为 null，启用时显示人脸库管理功能）
     * @param agentClient
     *            云端智能体客户端（可为 null，配置变更时用于重载）
     */
    public static boolean show(javafx.stage.Stage owner, FaceDetectorService faceDetectorService,
            PersonRegistry personRegistry, AgentClient agentClient) {
        return show(owner, faceDetectorService, personRegistry, agentClient, null, null);
    }

    /**
     * 显示设置对话框（完整参数）。
     *
     * @param owner
     *            父窗口
     * @param faceDetectorService
     *            人脸检测服务（用于模型重载）
     * @param personRegistry
     *            人脸注册管理器（可为 null，启用时显示人脸库管理功能）
     * @param agentClient
     *            云端智能体客户端（可为 null，配置变更时用于重载）
     * @param dbManager
     *            数据库管理器（可为 null，个人档案面板使用）
     * @param appConfigRepo
     *            配置仓储（可为 null，智能体面板用于持久化 agent 配置到数据库）
     */
    public static boolean show(javafx.stage.Stage owner, FaceDetectorService faceDetectorService,
            PersonRegistry personRegistry, AgentClient agentClient, DatabaseManager dbManager,
            com.fatigue.db.AppConfigRepository appConfigRepo) {

        // 如果外部未传入但 dbManager 可用，自动创建 AppConfigRepository
        if (appConfigRepo == null && dbManager != null && dbManager.isInitialized()) {
            appConfigRepo = new com.fatigue.db.AppConfigRepository(dbManager);
        }

        SettingsContext ctx = new SettingsContext(owner, faceDetectorService, personRegistry, dbManager, appConfigRepo);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("设置");
        dialog.setHeaderText(null);
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.getDialogPane().getStyleClass().add("settings-dialog");
        dialog.getDialogPane().getStylesheets()
                .add(SettingsDialog.class.getResource("/css/style.css").toExternalForm());
        String themeUrl = com.fatigue.config.ThemeManager.getInstance().getCurrentTheme().getStylesheetUrl();
        if (themeUrl != null) {
            dialog.getDialogPane().getStylesheets().add(themeUrl);
        }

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
        List<SettingsPanel> panelList = List.of(new DetectionPanel(ctx), new AlarmPanel(ctx),
                new NotificationPanel(ctx), new AgentPanel(ctx), new DemoPanel(ctx), new ProfilePanel(ctx));

        // 加载配置到各面板
        for (SettingsPanel panel : panelList) {
            panel.loadFromConfig();
        }

        // 用 LinkedHashMap 保持插入顺序
        Map<String, javafx.scene.Node> panels = new LinkedHashMap<>();
        Map<String, Label> categoryLabels = new LinkedHashMap<>();

        for (SettingsPanel panel : panelList) {
            panels.put(panel.getCategoryName(), panel.getNode());
        }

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

        dialog.getDialogPane().setMinWidth(620);
        dialog.getDialogPane().setContent(mainLayout);

        // ===== 保存逻辑 =====
        dialog.setResultConverter(btn -> {
            if (btn == saveBtn) {
                PanelSaveResult aggregated = PanelSaveResult.NONE;
                for (SettingsPanel panel : panelList) {
                    aggregated = aggregated.merge(panel.saveToConfig());
                }

                AppConfig.getInstance().save();

                if (aggregated.agentConfigChanged() && agentClient != null) {
                    agentClient.reload();
                }
                if (aggregated.modelPathChanged() && faceDetectorService != null) {
                    boolean ok = faceDetectorService.reloadModel();
                    if (!ok) {
                        logger.error("模型切换失败，请检查文件是否正确");
                    }
                }

                logger.info("配置已保存并生效");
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
    private static void selectCategory(String category, Map<String, javafx.scene.Node> panels, StackPane contentArea,
            Map<String, Label> categoryLabels) {
        for (javafx.scene.Node panel : panels.values()) {
            if (panel != null) {
                panel.setVisible(false);
                panel.setManaged(false);
            }
        }
        javafx.scene.Node target = panels.get(category);
        if (target != null) {
            if (!contentArea.getChildren().contains(target)) {
                contentArea.getChildren().add(target);
            }
            target.setVisible(true);
            target.setManaged(true);
        }

        for (Map.Entry<String, Label> entry : categoryLabels.entrySet()) {
            Label lbl = entry.getValue();
            lbl.getStyleClass().remove("settings-nav-item-active");
            lbl.getStyleClass().remove("settings-nav-item-hover");
            if (entry.getKey().equals(category)) {
                lbl.getStyleClass().add("settings-nav-item-active");
            }
        }
    }
}
