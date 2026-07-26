package com.fatigue.controller.settings;

import com.fatigue.config.AppConfig;
import com.fatigue.service.OpenAiCompatibleProvider;
import com.fatigue.service.agent.DefaultPromptBuilder;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

/**
 * 「云端智能体」设置面板。
 */
public class AgentPanel implements SettingsPanel {

    private final SettingsContext ctx;
    private final GridPane root;
    private CheckBox agentEnabled;
    private TextField agentEndpoint;
    private PasswordField agentApiKey;
    private TextField agentModel;
    private TextArea agentCustomPrompt;
    private Button testConnBtn;
    private Label testConnResult;

    public AgentPanel(SettingsContext ctx) {
        this.ctx = ctx;
        root = SettingsUtils.createGrid();
        buildUI();
    }

    private void buildUI() {
        int row = 0;

        SettingsUtils.addSectionHeader(root, row++, "云端智能体");

        agentEnabled = new CheckBox("启用云端智能体");
        agentEnabled.getStyleClass().add("settings-label");
        SettingsUtils.addRow(root, row++, "启用", agentEnabled, "疲劳预警时调用云端 API 获取建议");

        agentEndpoint = new TextField();
        agentEndpoint.setPrefWidth(280);
        agentEndpoint.setPromptText("https://api.openai.com/v1/chat/completions");
        agentEndpoint.getStyleClass().add("settings-hint");
        SettingsUtils.addRow(root, row++, "API 端点", agentEndpoint, "OpenAI 兼容的 API 地址");

        agentApiKey = new PasswordField();
        agentApiKey.setPrefWidth(280);
        agentApiKey.setPromptText("sk-...");
        agentApiKey.getStyleClass().add("settings-hint");
        SettingsUtils.addRow(root, row++, "API Key", agentApiKey, "存储在 secrets.properties，不会提交到 Git");

        agentModel = new TextField();
        agentModel.setPrefWidth(180);
        agentModel.setPromptText("gpt-3.5-turbo");
        agentModel.getStyleClass().add("settings-hint");
        SettingsUtils.addRow(root, row++, "模型名称", agentModel, "如 gpt-3.5-turbo / qwen-turbo");

        agentCustomPrompt = new TextArea();
        agentCustomPrompt.setPrefWidth(280);
        agentCustomPrompt.setPrefRowCount(8);
        agentCustomPrompt.setWrapText(true);
        agentCustomPrompt.setPromptText("输入完整的系统提示词...");
        agentCustomPrompt.getStyleClass().add("settings-hint");
        SettingsUtils.addRow(root, row++, "系统提示词", agentCustomPrompt, "完全自定义系统提示词，留空则使用内置默认");

        testConnBtn = new Button("测试连接");
        testConnBtn.getStyleClass().add("btn-settings");
        testConnResult = new Label();
        testConnResult.getStyleClass().add("settings-hint");
        HBox testConnBox = new HBox(8, testConnBtn, testConnResult);
        testConnBox.setAlignment(Pos.CENTER_LEFT);
        SettingsUtils.addRow(root, row++, "连接测试", testConnBox, "验证 API 是否可用");

        testConnBtn.setOnAction(e -> testConnection());

        root.getColumnConstraints().addAll(SettingsUtils.col(100), SettingsUtils.col(280), SettingsUtils.col(160));

        Button resetBtn = new Button("恢复默认");
        resetBtn.getStyleClass().add("btn-settings");
        resetBtn.setMaxWidth(Double.MAX_VALUE);
        resetBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "确定要将云端智能体设置恢复为默认值吗？", ButtonType.YES,
                    ButtonType.NO);
            confirm.initOwner(ctx.owner());
            confirm.showAndWait().ifPresent(result -> {
                if (result == ButtonType.YES) {
                    agentEnabled.setSelected(false);
                    agentEndpoint.setText("https://api.openai.com/v1/chat/completions");
                    agentApiKey.clear();
                    agentModel.setText("gpt-3.5-turbo");
                    agentCustomPrompt.setText(DefaultPromptBuilder.FULL_SYSTEM_PROMPT);
                    testConnResult.setText("");
                }
            });
        });
        GridPane.setColumnSpan(resetBtn, 3);
        root.add(resetBtn, 0, row);
    }

    private void testConnection() {
        String ep = agentEndpoint.getText().trim();
        String ak = agentApiKey.getText().trim();
        String md = agentModel.getText().trim();
        if (ep.isEmpty() || ak.isEmpty()) {
            testConnResult.setText("请填写端点和 API Key");
            testConnResult.setTextFill(Color.web("#FF8B94"));
            return;
        }
        testConnBtn.setDisable(true);
        testConnResult.setText("测试中...");
        testConnResult.setTextFill(Color.web("#5A5A7A"));
        new Thread(() -> {
            try {
                OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(ep, ak, md);
                boolean ok = provider.testConnection();
                javafx.application.Platform.runLater(() -> {
                    testConnBtn.setDisable(false);
                    if (ok) {
                        testConnResult.setText("连接成功");
                        testConnResult.setTextFill(Color.web("#4CAF50"));
                    } else {
                        testConnResult.setText("连接失败，请检查配置");
                        testConnResult.setTextFill(Color.web("#FF8B94"));
                    }
                });
            } catch (Exception ex) {
                javafx.application.Platform.runLater(() -> {
                    testConnBtn.setDisable(false);
                    testConnResult.setText("错误: " + ex.getMessage());
                    testConnResult.setTextFill(Color.web("#FF8B94"));
                });
            }
        }).start();
    }

    @Override
    public String getCategoryName() {
        return "云端智能体";
    }

    @Override
    public Node getNode() {
        return root;
    }

    @Override
    public void loadFromConfig() {
        AppConfig cfg = AppConfig.getInstance();
        agentEnabled.setSelected(cfg.isAgentEnabled());
        agentEndpoint.setText(cfg.getAgentEndpoint());
        agentModel.setText(cfg.getAgentModel());
        String existingKey = cfg.getAgentApiKey();
        if (existingKey != null && !existingKey.isEmpty()) {
            agentApiKey.setText(existingKey);
        } else {
            agentApiKey.clear();
        }
        String customPrompt = cfg.getAgentCustomPrompt();
        if (customPrompt != null && !customPrompt.isEmpty()) {
            agentCustomPrompt.setText(customPrompt);
        } else {
            agentCustomPrompt.setText(DefaultPromptBuilder.FULL_SYSTEM_PROMPT);
        }
        testConnResult.setText("");
    }

    @Override
    public PanelSaveResult saveToConfig() {
        AppConfig cfg = AppConfig.getInstance();
        String newEndpoint = agentEndpoint.getText().trim();
        String newApiKey = agentApiKey.getText().trim();
        String newModel = agentModel.getText().trim();
        String newCustomPrompt = agentCustomPrompt.getText() != null ? agentCustomPrompt.getText().trim() : "";
        // 内容与内置默认相同时存储空字符串（等价于使用默认，减少 config.json 体积）
        if (newCustomPrompt.equals(DefaultPromptBuilder.FULL_SYSTEM_PROMPT.trim())) {
            newCustomPrompt = "";
        }

        boolean changed = cfg.isAgentEnabled() != agentEnabled.isSelected()
                || !cfg.getAgentEndpoint().equals(newEndpoint)
                || !cfg.getAgentApiKey().equals(newApiKey)
                || !cfg.getAgentModel().equals(newModel)
                || !cfg.getAgentCustomPrompt().equals(newCustomPrompt);

        cfg.setAgentEnabled(agentEnabled.isSelected());
        cfg.setAgentEndpoint(newEndpoint);
        cfg.setAgentApiKey(newApiKey);
        cfg.setAgentModel(newModel);
        cfg.setAgentCustomPrompt(newCustomPrompt);

        // 同步持久化到数据库，确保 AgentClient.initialize() 三优先级读取时能获取最新值
        if (changed && ctx.appConfigRepo() != null) {
            try {
                ctx.appConfigRepo().saveAgentConfig(newEndpoint, newApiKey, newModel);
            } catch (Exception e) {
                // 数据库不可用时不阻塞保存流程，config.json/secrets.properties 已写入
                org.slf4j.LoggerFactory.getLogger(AgentPanel.class)
                        .warn("智能体配置写入数据库失败，降级使用文件配置", e);
            }
        }

        return new PanelSaveResult(false, changed);
    }
}
