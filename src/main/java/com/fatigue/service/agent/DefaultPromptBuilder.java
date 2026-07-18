package com.fatigue.service.agent;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 默认提示词构建器 — 基于模板的上下文格式化。
 *
 * <p>从 AgentClient 提取，职责单一：构建提示词和上下文。</p>
 */
public class DefaultPromptBuilder implements PromptBuilder {

    private static final String SYSTEM_PROMPT =
            "你是「疲劳驾驶预警系统」的车载 AI 安全助手。\n" +
            "\n" +
            "## 职责\n" +
            "根据驾驶员实时 EAR（眼睑开合度）数据和疲劳指数，给出简短、可操作的安全建议。\n" +
            "\n" +
            "## 输出要求（严格遵守）\n" +
            "1. 仅输出以下三行格式，不要额外解释：\n" +
            "   状态：[正常/注意/警告/危险]\n" +
            "   风险：[一句话风险描述]\n" +
            "   建议：[一句话行动建议]\n" +
            "2. 总字数不超过 60 字\n" +
            "3. 语气：专业、冷静、关切\n" +
            "4. 禁止输出：标点符号以外的格式标记、Markdown、emoji\n" +
            "\n" +
            "## 状态判定参考\n" +
            "- EAR > 0.25 且疲劳指数 < 30 → 正常\n" +
            "- EAR 0.20~0.25 或疲劳指数 30~60 → 注意\n" +
            "- EAR 0.15~0.20 或疲劳指数 60~80 → 警告\n" +
            "- EAR < 0.15 或疲劳指数 > 80 → 危险";

    @Override
    public String getSystemPrompt() {
        return SYSTEM_PROMPT;
    }

    @Override
    public String buildContext(double avgEar, double fatigueIndex, String state,
                               double[] recentEarHistory, double sessionMinutes) {
        StringBuilder sb = new StringBuilder();

        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        sb.append("[").append(time).append("] 驾驶员疲劳数据：\n");

        sb.append(String.format("EAR=%.3f 疲劳指数=%.0f/100", avgEar, fatigueIndex));

        if (sessionMinutes >= 0) {
            sb.append(String.format(" 已驾驶%.0f分钟", sessionMinutes));
        }
        sb.append("\n");

        // 状态映射
        String stateZh;
        switch (state) {
            case "RED":     stateZh = "危险"; break;
            case "YELLOW":  stateZh = "注意"; break;
            default:        stateZh = "正常"; break;
        }
        sb.append("当前状态: ").append(stateZh).append("\n");

        if (recentEarHistory != null && recentEarHistory.length > 1) {
            sb.append("EAR趋势: ");
            int showCount = Math.min(6, recentEarHistory.length);
            int step = Math.max(1, recentEarHistory.length / showCount);
            for (int i = 0; i < recentEarHistory.length; i += step) {
                sb.append(String.format("%.3f", recentEarHistory[i]));
                if (i + step < recentEarHistory.length) {
                    sb.append("→");
                }
            }
            if ((recentEarHistory.length - 1) % step != 0) {
                sb.append("→").append(String.format("%.3f", recentEarHistory[recentEarHistory.length - 1]));
            }
            sb.append("\n");
        }

        return sb.toString();
    }
}
