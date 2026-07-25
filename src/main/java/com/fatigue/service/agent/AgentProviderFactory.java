package com.fatigue.service.agent;

import com.fatigue.service.AgentProvider;

/**
 * 智能体提供者工厂接口 — 根据配置创建 AgentProvider 实例。
 *
 * <p>
 * OCP 保证：新增 AI 提供者（如本地 LLM）只需创建新工厂实现类并注册， AgentClient 无需任何修改。
 * </p>
 */
public interface AgentProviderFactory {

    /**
     * 是否能处理给定的 endpoint/配置。
     *
     * @param endpoint
     *            API 端点 URL
     * @param model
     *            模型名称
     * @return true 表示此工厂能创建匹配的 Provider
     */
    boolean supports(String endpoint, String model);

    /**
     * 创建 AgentProvider 实例（带系统提示词）。
     *
     * @param endpoint
     *            API 端点 URL
     * @param apiKey
     *            API 密钥
     * @param model
     *            模型名称
     * @param systemPrompt
     *            系统提示词（由 PromptBuilder 统一提供）
     * @return 新的 AgentProvider 实例
     */
    AgentProvider create(String endpoint, String apiKey, String model, String systemPrompt);

    /**
     * 创建 AgentProvider 实例（向后兼容，使用默认系统提示词）。
     *
     * @param endpoint
     *            API 端点 URL
     * @param apiKey
     *            API 密钥
     * @param model
     *            模型名称
     * @return 新的 AgentProvider 实例
     */
    default AgentProvider create(String endpoint, String apiKey, String model) {
        return create(endpoint, apiKey, model, null);
    }

    /**
     * 工厂名称（用于日志）。
     */
    String getName();
}
