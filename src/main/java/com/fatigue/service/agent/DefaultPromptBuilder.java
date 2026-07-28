package com.fatigue.service.agent;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 默认提示词构建器 — 基于模板的上下文格式化。
 *
 * <p>
 * 职责：构建系统提示词和用户上下文消息。支持完全自定义系统提示词（替换模式）、
 * 分场景提示词、丰富上下文（趋势/持续时长/时段）。
 * </p>
 *
 * <p>
 * 提示词模式：用户设置的 customPrompt 非空时，直接作为完整系统提示词使用（替换模式）；
 * 为空时使用内置默认提示词。
 * </p>
 */
public class DefaultPromptBuilder implements PromptBuilder {

    /** 完整系统提示词（内置默认，用于 WARNING/RED 状态） */
    public static final String FULL_SYSTEM_PROMPT =
            "你是「疲劳驾驶预警系统」的车载 AI 安全助手。\n"
                    + "\n"
                    + "## 职责\n"
                    + "根据驾驶员实时 EAR（眼睑开合度）数据和疲劳指数，给出简短、可操作的安全建议。\n"
                    + "\n"
                    + "## 输出要求（严格遵守）\n"
                    + "1. 仅输出以下三行格式，不要额外解释：\n"
                    + "   状态：[正常/注意/警告/危险]\n"
                    + "   风险：[一句话风险描述]\n"
                    + "   建议：[一句话行动建议]\n"
                    + "2. 总字数不超过 60 字\n"
                    + "3. 语气：专业、冷静、关切\n"
                    + "4. 禁止输出：标点符号以外的格式标记、Markdown、emoji\n"
                    + "\n"
                    + "## 状态判定参考\n"
                    + "EAR 基于个人基线（睁眼时的 EAR 值）：\n"
                    + "- EAR 高于基线 85% 且疲劳指数 < 30 → 正常\n"
                    + "- EAR 基线 70%~85% 或疲劳指数 30~60 → 注意\n"
                    + "- EAR 基线 60%~70% 或疲劳指数 60~80 → 警告\n"
                    + "- EAR 低于基线 60% 或疲劳指数 > 80 → 危险\n"
                    + "\n"
                    + "## 示例\n"
                    + "输入：EAR=0.180 疲劳指数=65/100 已驾驶45分钟 当前状态: 警告 EAR趋势: 恶化中\n"
                    + "输出：\n"
                    + "状态：警告\n"
                    + "风险：EAR 持续下降，疲劳指数偏高，已驾驶 45 分钟\n"
                    + "建议：请准备在前方服务区休息，避免长时间驾驶";

    /** 精简系统提示词（用于 NORMAL 状态，节省 Token） */
    private static final String COMPACT_SYSTEM_PROMPT =
            "你是车载 AI 安全助手。根据 EAR 和疲劳指数给出三行建议（状态/风险/建议），不超过 60 字，禁止 Markdown 和 emoji。";

    /** 用户自定义系统提示词（非空时完全替换内置默认） */
    private volatile String customPrompt = "";

    /** 上一次的状态（用于计算持续时长） */
    private String lastState;

    /** 当前状态开始时间 */
    private LocalDateTime stateStartTime;

    @Override
    public String getSystemPrompt() {
        return buildFullPrompt(FULL_SYSTEM_PROMPT);
    }

    /**
     * 根据疲劳严重程度获取不同版本的系统提示词。
     *
     * <p>
     * 用户自定义提示词非空时，所有状态统一使用用户版本（完全替换模式）。
     * 使用内置默认时，NORMAL 使用精简版（省 Token），WARNING/RED 使用完整版。
     * </p>
     *
     * @param severity
     *            疲劳状态名称（NORMAL/YELLOW/RED 等）
     * @return 系统提示词
     */
    public String getSystemPrompt(String severity) {
        if (customPrompt != null && !customPrompt.isEmpty()) {
            return customPrompt;
        }
        return "NORMAL".equals(severity) ? COMPACT_SYSTEM_PROMPT : FULL_SYSTEM_PROMPT;
    }

    /**
     * 设置自定义系统提示词（非空时完全替换内置默认提示词）。
     */
    public void setCustomPrompt(String customPrompt) {
        this.customPrompt = customPrompt != null ? customPrompt : "";
    }

    /**
     * 获取当前自定义提示词。
     */
    public String getCustomPrompt() {
        return customPrompt;
    }

    @Override
    public String buildContext(double avgEar, double fatigueIndex, String state, double[] recentEarHistory,
            double sessionMinutes) {
        StringBuilder sb = new StringBuilder();

        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        sb.append("[").append(time).append("] 驾驶员疲劳数据：\n");

        sb.append(String.format("EAR=%.3f 疲劳指数=%.0f/100", avgEar, fatigueIndex));

        if (sessionMinutes >= 0) {
            sb.append(String.format(" 已驾驶%.0f分钟", sessionMinutes));
        }
        sb.append("\n");

        // 状态映射
        String stateZh = mapStateToChinese(state);
        sb.append("当前状态: ").append(stateZh);

        // 状态持续时长
        int stateDurationMinutes = updateStateDuration(state);
        if (stateDurationMinutes > 0) {
            sb.append("（已持续").append(stateDurationMinutes).append("分钟）");
        }
        sb.append("\n");

        // EAR 趋势 + 疲劳变化方向
        if (recentEarHistory != null && recentEarHistory.length > 1) {
            sb.append("EAR趋势: ");
            appendEarTrend(sb, recentEarHistory);
            sb.append("（").append(analyzeFatigueTrend(recentEarHistory)).append("）\n");
        }

        // 时段信息
        sb.append("时段: ").append(getTimeOfDay()).append("\n");

        return sb.toString();
    }

    // ========== 内部方法 ==========

    /**
     * 构建最终系统提示词。
     * 自定义提示词非空时直接返回（替换模式），否则返回内置基础提示词。
     */
    private String buildFullPrompt(String basePrompt) {
        if (customPrompt != null && !customPrompt.isEmpty()) {
            return customPrompt;
        }
        return basePrompt;
    }

    /**
     * 将状态枚举名映射为中文。
     */
    private String mapStateToChinese(String state) {
        switch (state) {
            case "RED" :
                return "危险";
            case "YELLOW" :
                return "注意";
            default :
                return "正常";
        }
    }

    /**
     * 更新状态持续时长追踪，返回当前状态已持续的分钟数。
     */
    private int updateStateDuration(String currentState) {
        LocalDateTime now = LocalDateTime.now();
        if (currentState.equals(lastState) && stateStartTime != null) {
            return (int) java.time.Duration.between(stateStartTime, now).toMinutes();
        }
        lastState = currentState;
        stateStartTime = now;
        return 0;
    }

    /**
     * 分析 EAR 趋势方向（恶化/稳定/改善）。
     *
     * <p>
     * 比较前半段和后半段的平均值来判断趋势。
     * </p>
     */
    private String analyzeFatigueTrend(double[] history) {
        if (history == null || history.length < 4) {
            return "数据不足";
        }
        int mid = history.length / 2;
        double olderAvg = 0, newerAvg = 0;
        for (int i = 0; i < mid; i++) {
            olderAvg += history[i];
        }
        olderAvg /= mid;
        for (int i = mid; i < history.length; i++) {
            newerAvg += history[i];
        }
        newerAvg /= (history.length - mid);

        double change = newerAvg - olderAvg;
        double threshold = olderAvg * 0.05;
        if (change < -threshold) {
            return "恶化中";
        } else if (change > threshold) {
            return "改善中";
        }
        return "稳定";
    }

    /**
     * 获取当前时段描述。
     */
    private String getTimeOfDay() {
        int hour = LocalDateTime.now().getHour();
        if (hour >= 0 && hour < 6)
            return "凌晨";
        if (hour < 12)
            return "上午";
        if (hour < 18)
            return "下午";
        return "晚间";
    }

    /**
     * 格式化 EAR 趋势箭头序列（最多显示 6 个采样点）。
     */
    private void appendEarTrend(StringBuilder sb, double[] history) {
        int showCount = Math.min(6, history.length);
        int step = Math.max(1, history.length / showCount);
        for (int i = 0; i < history.length; i += step) {
            sb.append(String.format("%.3f", history[i]));
            if (i + step < history.length) {
                sb.append("→");
            }
        }
        if ((history.length - 1) % step != 0) {
            sb.append("→").append(String.format("%.3f", history[history.length - 1]));
        }
    }
}
