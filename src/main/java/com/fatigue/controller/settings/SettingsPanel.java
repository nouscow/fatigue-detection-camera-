package com.fatigue.controller.settings;

import javafx.scene.Node;

/**
 * 设置面板接口 — 每个分类页实现此接口，由 SettingsDialog 统一编排。
 *
 * <p>
 * 生命周期：构造 → loadFromConfig() → 用户编辑 → saveToConfig()。
 * </p>
 */
public interface SettingsPanel {

    /** 面板对应的侧边栏分类名称（如"检测参数"、"报警音效"）。 */
    String getCategoryName();

    /** 返回面板的根节点，用于嵌入 SettingsDialog 的内容区。 */
    Node getNode();

    /** 从 AppConfig 加载当前配置到面板控件。 */
    void loadFromConfig();

    /**
     * 将面板控件的值写回 AppConfig（但不调用 save()）。
     *
     * @return 保存结果，告知调用方是否需要执行额外操作（如重载模型）
     */
    PanelSaveResult saveToConfig();
}
