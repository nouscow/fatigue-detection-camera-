package com.fatigue.controller.settings;

/**
 * 面板保存结果 — 告知 SettingsDialog 是否需要执行跨面板的副作用。
 *
 * @param modelPathChanged
 *            模型路径是否变更（需重载 ONNX 模型）
 * @param agentConfigChanged
 *            智能体配置是否变更（需重载 AgentClient）
 */
public record PanelSaveResult(boolean modelPathChanged, boolean agentConfigChanged) {

    /** 无副作用的默认结果。 */
    public static final PanelSaveResult NONE = new PanelSaveResult(false, false);

    /** 合并两个结果（任一为 true 则 true）。 */
    public PanelSaveResult merge(PanelSaveResult other) {
        if (other == null)
            return this;
        return new PanelSaveResult(this.modelPathChanged || other.modelPathChanged,
                this.agentConfigChanged || other.agentConfigChanged);
    }
}
