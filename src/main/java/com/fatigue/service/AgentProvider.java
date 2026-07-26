package com.fatigue.service;

/**
 * 云端智能体提供者接口 — 抽象层
 *
 * <p>
 * 定义与云端智能体交互的标准接口，支持不同厂商（OpenAI / 通义 / 文心等）。
 * </p>
 * <p>
 * 实现类需处理 HTTP 请求、认证、超时、重试等逻辑。
 * </p>
 */
public interface AgentProvider {

    /**
     * 发送文本请求并获取建议。
     *
     * @param context
     *            上下文信息（如 EAR/状态摘要）
     * @return 智能体回复内容
     * @throws AgentException
     *             请求失败时抛出
     */
    String getAdvice(String context) throws AgentException;

    /**
     * 测试连接是否正常（轻量级，不消耗 API token）。
     *
     * <p>
     * 仅验证网络可达性和 API Key 是否已配置，不发送实际的聊天请求。
     * </p>
     *
     * @return true 表示连接正常
     */
    boolean testConnection();

    /**
     * 获取提供者名称（用于日志/显示）。
     */
    String getName();

    /**
     * 获取累计 token 用量统计。
     *
     * @return long[3]: [0]=promptTokens, [1]=completionTokens, [2]=totalTokens。
     *         默认返回全零数组，表示不支持用量追踪。
     */
    default long[] getTokenUsage() {
        return new long[]{0, 0, 0};
    }
}
