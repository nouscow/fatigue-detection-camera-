package com.fatigue;

import com.fatigue.service.agent.DefaultPromptBuilder;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * DefaultPromptBuilder 单元测试
 */
@DisplayName("DefaultPromptBuilder 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DefaultPromptBuilderTest {

    private DefaultPromptBuilder builder;

    @BeforeEach
    void setUp() {
        builder = new DefaultPromptBuilder();
    }

    // ========== getSystemPrompt ==========

    @Nested
    @DisplayName("getSystemPrompt 系统提示词")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class SystemPromptTests {

        @Test
        @Order(1)
        @DisplayName("返回非空字符串")
        void returnsNonEmpty() {
            String prompt = builder.getSystemPrompt();
            assertNotNull(prompt);
            assertFalse(prompt.isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("包含疲劳驾驶关键词")
        void containsKeywords() {
            String prompt = builder.getSystemPrompt();
            assertTrue(prompt.contains("疲劳驾驶"), "应包含'疲劳驾驶'");
            assertTrue(prompt.contains("EAR"), "应包含'EAR'");
            assertTrue(prompt.contains("状态"), "应包含'状态'");
        }

        @Test
        @Order(3)
        @DisplayName("多次调用返回相同内容")
        void consistentResult() {
            assertEquals(builder.getSystemPrompt(), builder.getSystemPrompt());
        }
    }

    // ========== buildContext ==========

    @Nested
    @DisplayName("buildContext 上下文构建")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class BuildContextTests {

        @Test
        @Order(1)
        @DisplayName("基本字段：EAR 和疲劳指数出现在输出中")
        void basicFields() {
            String ctx = builder.buildContext(0.250, 30.0, "NORMAL", null, -1);
            assertTrue(ctx.contains("EAR=0.250"), "应包含 EAR 值");
            assertTrue(ctx.contains("疲劳指数=30"), "应包含疲劳指数");
        }

        @Test
        @Order(2)
        @DisplayName("状态 RED 映射为'危险'")
        void stateRed() {
            String ctx = builder.buildContext(0.10, 90.0, "RED", null, -1);
            assertTrue(ctx.contains("危险"), "RED 应映射为'危险'");
        }

        @Test
        @Order(3)
        @DisplayName("状态 YELLOW 映射为'注意'")
        void stateYellow() {
            String ctx = builder.buildContext(0.20, 50.0, "YELLOW", null, -1);
            assertTrue(ctx.contains("注意"), "YELLOW 应映射为'注意'");
        }

        @Test
        @Order(4)
        @DisplayName("状态 NORMAL 映射为'正常'")
        void stateNormal() {
            String ctx = builder.buildContext(0.30, 10.0, "NORMAL", null, -1);
            assertTrue(ctx.contains("正常"), "NORMAL 应映射为'正常'");
        }

        @Test
        @Order(5)
        @DisplayName("未知状态映射为'正常'（default 分支）")
        void stateUnknown() {
            String ctx = builder.buildContext(0.30, 10.0, "UNKNOWN_STATE", null, -1);
            assertTrue(ctx.contains("正常"), "未知状态应走 default 映射为'正常'");
        }

        @Test
        @Order(6)
        @DisplayName("sessionMinutes >= 0 时显示驾驶时长")
        void sessionMinutesShown() {
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", null, 45.0);
            assertTrue(ctx.contains("已驾驶45分钟"), "应显示驾驶时长");
        }

        @Test
        @Order(7)
        @DisplayName("sessionMinutes < 0 时不显示驾驶时长")
        void sessionMinutesHidden() {
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", null, -1);
            assertFalse(ctx.contains("已驾驶"), "sessionMinutes=-1 时不应显示驾驶时长");
        }

        @Test
        @Order(8)
        @DisplayName("sessionMinutes = 0 时显示驾驶时长")
        void sessionMinutesZero() {
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", null, 0);
            assertTrue(ctx.contains("已驾驶0分钟"), "sessionMinutes=0 时应显示");
        }

        @Test
        @Order(9)
        @DisplayName("EAR 历史为 null 时不显示趋势")
        void earHistoryNull() {
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", null, -1);
            assertFalse(ctx.contains("EAR趋势"), "null 历史不应显示趋势");
        }

        @Test
        @Order(10)
        @DisplayName("EAR 历史长度为 1 时不显示趋势（需 > 1）")
        void earHistorySingleElement() {
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", new double[]{0.25}, -1);
            assertFalse(ctx.contains("EAR趋势"), "长度 1 的历史不应显示趋势");
        }

        @Test
        @Order(11)
        @DisplayName("EAR 历史长度 > 1 时显示趋势")
        void earHistoryShown() {
            double[] history = {0.30, 0.28, 0.25, 0.22};
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", history, -1);
            assertTrue(ctx.contains("EAR趋势"), "应显示 EAR 趋势");
            assertTrue(ctx.contains("→"), "趋势应用箭头分隔");
        }

        @Test
        @Order(12)
        @DisplayName("EAR 历史很长时降采样显示")
        void earHistoryDownsampled() {
            double[] history = new double[20];
            for (int i = 0; i < 20; i++) {
                history[i] = 0.30 - i * 0.01;
            }
            String ctx = builder.buildContext(0.20, 40.0, "YELLOW", history, -1);
            assertTrue(ctx.contains("EAR趋势"));
            // 降采样后箭头数应远少于原始 19 个（20个元素 step=3 → 7个箭头+尾部）
            int arrowCount = ctx.split("→", -1).length - 1;
            assertTrue(arrowCount < history.length, "箭头数应少于原始数据点数, 实际: " + arrowCount);
            assertTrue(arrowCount >= 1, "至少应有箭头连接");
        }

        @Test
        @Order(13)
        @DisplayName("输出包含时间戳格式 [HH:mm:ss]")
        void containsTimestamp() {
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", null, -1);
            // 时间戳格式: [HH:mm:ss]
            assertTrue(ctx.matches("(?s).*\\[\\d{2}:\\d{2}:\\d{2}\\].*"), "应包含 [HH:mm:ss] 格式时间戳");
        }

        @Test
        @Order(14)
        @DisplayName("EAR 值格式化到 3 位小数")
        void earFormatted() {
            String ctx = builder.buildContext(0.123456, 20.0, "NORMAL", null, -1);
            assertTrue(ctx.contains("EAR=0.123"), "EAR 应格式化到 3 位小数");
        }

        @Test
        @Order(15)
        @DisplayName("疲劳指数格式化到整数")
        void fatigueIndexFormatted() {
            String ctx = builder.buildContext(0.25, 45.7, "NORMAL", null, -1);
            assertTrue(ctx.contains("疲劳指数=46"), "疲劳指数应格式化到整数（四舍五入）");
        }
    }

    // ========== getSystemPrompt(severity) ==========

    @Nested
    @DisplayName("getSystemPrompt(severity) 分场景提示词")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class SeverityPromptTests {

        @Test
        @Order(1)
        @DisplayName("NORMAL 状态返回精简提示词")
        void normalState_shouldReturnCompact() {
            String prompt = builder.getSystemPrompt("NORMAL");
            assertNotNull(prompt);
            assertFalse(prompt.isEmpty());
            // 精简版应比完整版短
            String fullPrompt = builder.getSystemPrompt("RED");
            assertTrue(prompt.length() < fullPrompt.length(),
                    "NORMAL 提示词应比 RED 短: NORMAL=" + prompt.length() + " RED=" + fullPrompt.length());
        }

        @Test
        @Order(2)
        @DisplayName("RED 状态返回完整提示词")
        void redState_shouldReturnFull() {
            String prompt = builder.getSystemPrompt("RED");
            assertNotNull(prompt);
            assertTrue(prompt.contains("职责"), "完整版应包含'职责'");
            assertTrue(prompt.contains("示例"), "完整版应包含'示例'");
        }

        @Test
        @Order(3)
        @DisplayName("YELLOW 状态返回完整提示词")
        void yellowState_shouldReturnFull() {
            String prompt = builder.getSystemPrompt("YELLOW");
            assertTrue(prompt.contains("职责"), "YELLOW 应使用完整版");
        }
    }

    // ========== 自定义提示词 ==========

    @Nested
    @DisplayName("自定义提示词")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class CustomPromptTests {

        @Test
        @Order(1)
        @DisplayName("默认自定义提示词为空")
        void defaultCustomPrompt_shouldBeEmpty() {
            assertEquals("", builder.getCustomPrompt());
        }

        @Test
        @Order(2)
        @DisplayName("设置自定义提示词后完全替换系统提示词")
        void setCustomPrompt_shouldReplace() {
            builder.setCustomPrompt("请用关切语气回复");
            String prompt = builder.getSystemPrompt();
            assertEquals("请用关切语气回复", prompt, "自定义提示词应完全替换系统提示词");
            assertFalse(prompt.contains("疲劳驾驶预警系统"), "不应包含内置默认内容");
        }

        @Test
        @Order(3)
        @DisplayName("null 自定义提示词不追加")
        void setCustomPrompt_null_shouldNotAppend() {
            builder.setCustomPrompt(null);
            String prompt = builder.getSystemPrompt();
            assertFalse(prompt.contains("补充要求"), "null 不应追加补充要求");
        }

        @Test
        @Order(4)
        @DisplayName("空字符串自定义提示词不追加")
        void setCustomPrompt_empty_shouldNotAppend() {
            builder.setCustomPrompt("");
            String prompt = builder.getSystemPrompt();
            assertFalse(prompt.contains("补充要求"), "空字符串不应追加补充要求");
        }
    }

    // ========== 趋势分析 ==========

    @Nested
    @DisplayName("buildContext 趋势分析")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class TrendAnalysisTests {

        @Test
        @Order(1)
        @DisplayName("EAR 下降趋势：显示'恶化中'")
        void deterioratingTrend_shouldShowWorsening() {
            double[] history = {0.30, 0.28, 0.25, 0.22, 0.18, 0.15};
            String ctx = builder.buildContext(0.20, 50.0, "YELLOW", history, -1);
            assertTrue(ctx.contains("恶化中"), "EAR 下降应显示'恶化中'");
        }

        @Test
        @Order(2)
        @DisplayName("EAR 上升趋势：显示'改善中'")
        void improvingTrend_shouldShowImproving() {
            double[] history = {0.15, 0.18, 0.22, 0.25, 0.28, 0.30};
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", history, -1);
            assertTrue(ctx.contains("改善中"), "EAR 上升应显示'改善中'");
        }

        @Test
        @Order(3)
        @DisplayName("EAR 稳定：显示'稳定'")
        void stableTrend_shouldShowStable() {
            double[] history = {0.25, 0.25, 0.25, 0.25, 0.25, 0.25};
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", history, -1);
            assertTrue(ctx.contains("稳定"), "EAR 稳定应显示'稳定'");
        }

        @Test
        @Order(4)
        @DisplayName("历史数据不足：显示'数据不足'")
        void insufficientHistory_shouldShowInsufficient() {
            double[] history = {0.25, 0.26};
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", history, -1);
            assertTrue(ctx.contains("数据不足"), "数据不足时应显示'数据不足'");
        }
    }

    // ========== 时段信息 ==========

    @Nested
    @DisplayName("buildContext 时段信息")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class TimeOfDayTests {

        @Test
        @Order(1)
        @DisplayName("输出包含时段信息")
        void shouldContainTimeOfDay() {
            String ctx = builder.buildContext(0.25, 20.0, "NORMAL", null, -1);
            assertTrue(ctx.contains("时段:"), "应包含'时段:'标签");
            // 时段值应为凌晨/上午/下午/晚间之一
            boolean hasTimeOfDay = ctx.contains("凌晨") || ctx.contains("上午")
                    || ctx.contains("下午") || ctx.contains("晚间");
            assertTrue(hasTimeOfDay, "应包含时段描述（凌晨/上午/下午/晚间）");
        }
    }
}
