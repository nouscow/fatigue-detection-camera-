package com.fatigue.service.agent;

/**
 * 提示词构建器接口 — 可定制 AI 智能体的系统提示词和上下文格式。
 *
 * <p>
 * OCP 保证：更换提示词策略只需新建实现类，AgentClient 无需修改。
 * </p>
 */
public interface PromptBuilder {

    /**
     * 获取系统提示词。
     */
    String getSystemPrompt();

    /**
     * 构建用户上下文消息。
     *
     * @param avgEar
     *            当前平均 EAR 值
     * @param fatigueIndex
     *            疲劳指数 (0-100)
     * @param state
     *            疲劳状态名称
     * @param recentEarHistory
     *            最近 N 帧 EAR 历史
     * @param sessionMinutes
     *            已驾驶时长（分钟），-1 表示未知
     * @return 格式化的上下文文本
     */
    String buildContext(double avgEar, double fatigueIndex, String state, double[] recentEarHistory,
            double sessionMinutes);
}
