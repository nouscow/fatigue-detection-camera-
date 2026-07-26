package com.fatigue;

import com.fatigue.model.FatigueReport;
import com.fatigue.model.FatigueState;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FatigueReport 测试类
 */
@DisplayName("疲劳分析报告测试")
@TestMethodOrder(OrderAnnotation.class)
public class FatigueReportTest {

    private FatigueReport createDefaultReport() {
        return new FatigueReport(75.5, 42.3, 120, 3600L,
                FatigueState.YELLOW, 600L, 1800L, 1200L, 900L, 100L);
    }

    @Nested
    @DisplayName("构造器和Getter测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ConstructorAndGettersTest {

        @Test
        @Order(1)
        @DisplayName("构造器 - 验证所有字段正确赋值")
        void testConstructorAssignsAllFields() {
            FatigueReport report = createDefaultReport();

            assertEquals(75.5, report.getMaxFatigueIndex(), 0.001);
            assertEquals(42.3, report.getAvgFatigueIndex(), 0.001);
            assertEquals(120, report.getTotalBlinkCount());
            assertEquals(3600L, report.getSessionDurationSeconds());
            assertEquals(FatigueState.YELLOW, report.getFinalState());
            assertEquals(600L, report.getRedStateDurationSeconds());
            assertEquals(1800L, report.getYellowStateDurationSeconds());
            assertEquals(1200L, report.getNormalStateDurationSeconds());
            assertEquals(900L, report.getTotalFaceDetections());
            assertEquals(100L, report.getNoFaceFrameCount());
        }

        @Test
        @Order(2)
        @DisplayName("构造器 - reportTimestamp应自动设置")
        void testReportTimestampIsSet() {
            long before = System.currentTimeMillis();
            FatigueReport report = createDefaultReport();
            long after = System.currentTimeMillis();

            assertTrue(report.getReportTimestamp() >= before);
            assertTrue(report.getReportTimestamp() <= after);
        }

        @Test
        @Order(3)
        @DisplayName("构造器 - finalState为null时应默认为NORMAL")
        void testNullFinalStateDefaultsToNormal() {
            FatigueReport report = new FatigueReport(50.0, 25.0, 50, 1800L,
                    null, 300L, 600L, 900L, 500L, 50L);
            assertEquals(FatigueState.NORMAL, report.getFinalState());
        }

        @Test
        @Order(4)
        @DisplayName("构造器 - finalState为RED时正确保留")
        void testRedFinalState() {
            FatigueReport report = new FatigueReport(85.0, 70.0, 200, 7200L,
                    FatigueState.RED, 3600L, 1800L, 1800L, 1000L, 50L);
            assertEquals(FatigueState.RED, report.getFinalState());
        }

        @Test
        @Order(5)
        @DisplayName("构造器 - 零值参数")
        void testZeroValues() {
            FatigueReport report = new FatigueReport(0.0, 0.0, 0, 0L,
                    FatigueState.NORMAL, 0L, 0L, 0L, 0L, 0L);
            assertEquals(0.0, report.getMaxFatigueIndex(), 0.001);
            assertEquals(0.0, report.getAvgFatigueIndex(), 0.001);
            assertEquals(0, report.getTotalBlinkCount());
            assertEquals(0L, report.getSessionDurationSeconds());
        }
    }

    @Nested
    @DisplayName("百分比计算测试")
    @TestMethodOrder(OrderAnnotation.class)
    class PercentageTest {

        @Test
        @Order(1)
        @DisplayName("getRedStatePercentage - 正常计算")
        void testRedStatePercentage() {
            FatigueReport report = createDefaultReport();
            // 600 / 3600 * 100 = 16.666...
            assertEquals(600.0 / 3600.0 * 100.0, report.getRedStatePercentage(), 0.01);
        }

        @Test
        @Order(2)
        @DisplayName("getYellowStatePercentage - 正常计算")
        void testYellowStatePercentage() {
            FatigueReport report = createDefaultReport();
            // 1800 / 3600 * 100 = 50.0
            assertEquals(50.0, report.getYellowStatePercentage(), 0.01);
        }

        @Test
        @Order(3)
        @DisplayName("getNormalStatePercentage - 正常计算")
        void testNormalStatePercentage() {
            FatigueReport report = createDefaultReport();
            // 1200 / 3600 * 100 = 33.333...
            assertEquals(1200.0 / 3600.0 * 100.0, report.getNormalStatePercentage(), 0.01);
        }

        @Test
        @Order(4)
        @DisplayName("百分比 - 会话时长为0时返回0")
        void testPercentagesWhenDurationIsZero() {
            FatigueReport report = new FatigueReport(50.0, 25.0, 50, 0L,
                    FatigueState.NORMAL, 100L, 200L, 300L, 500L, 50L);
            assertEquals(0.0, report.getRedStatePercentage(), 0.001);
            assertEquals(0.0, report.getYellowStatePercentage(), 0.001);
            assertEquals(0.0, report.getNormalStatePercentage(), 0.001);
        }

        @Test
        @Order(5)
        @DisplayName("百分比 - 会话时长为负数时返回0")
        void testPercentagesWhenDurationIsNegative() {
            FatigueReport report = new FatigueReport(50.0, 25.0, 50, -100L,
                    FatigueState.NORMAL, 100L, 200L, 300L, 500L, 50L);
            assertEquals(0.0, report.getRedStatePercentage(), 0.001);
            assertEquals(0.0, report.getYellowStatePercentage(), 0.001);
            assertEquals(0.0, report.getNormalStatePercentage(), 0.001);
        }

        @Test
        @Order(6)
        @DisplayName("百分比 - 全部时长为RED状态")
        void testAllRedPercentage() {
            FatigueReport report = new FatigueReport(80.0, 80.0, 100, 1000L,
                    FatigueState.RED, 1000L, 0L, 0L, 500L, 0L);
            assertEquals(100.0, report.getRedStatePercentage(), 0.01);
            assertEquals(0.0, report.getYellowStatePercentage(), 0.01);
            assertEquals(0.0, report.getNormalStatePercentage(), 0.01);
        }

        @Test
        @Order(7)
        @DisplayName("百分比 - 三种状态各占三分之一")
        void testEqualPercentages() {
            long total = 900L;
            FatigueReport report = new FatigueReport(50.0, 50.0, 50, total,
                    FatigueState.NORMAL, 300L, 300L, 300L, 500L, 0L);
            assertEquals(100.0 / 3.0, report.getRedStatePercentage(), 0.01);
            assertEquals(100.0 / 3.0, report.getYellowStatePercentage(), 0.01);
            assertEquals(100.0 / 3.0, report.getNormalStatePercentage(), 0.01);
        }
    }

    @Nested
    @DisplayName("格式化持续时间测试")
    @TestMethodOrder(OrderAnnotation.class)
    class FormattedDurationTest {

        @Test
        @Order(1)
        @DisplayName("格式化 - 0秒")
        void testZeroSeconds() {
            FatigueReport report = new FatigueReport(0, 0, 0, 0L,
                    FatigueState.NORMAL, 0L, 0L, 0L, 0L, 0L);
            assertEquals("00:00:00", report.getFormattedDuration());
        }

        @Test
        @Order(2)
        @DisplayName("格式化 - 仅秒数")
        void testOnlySeconds() {
            FatigueReport report = new FatigueReport(0, 0, 0, 45L,
                    FatigueState.NORMAL, 0L, 0L, 0L, 0L, 0L);
            assertEquals("00:00:45", report.getFormattedDuration());
        }

        @Test
        @Order(3)
        @DisplayName("格式化 - 分钟和秒")
        void testMinutesAndSeconds() {
            FatigueReport report = new FatigueReport(0, 0, 0, 125L,
                    FatigueState.NORMAL, 0L, 0L, 0L, 0L, 0L);
            assertEquals("00:02:05", report.getFormattedDuration());
        }

        @Test
        @Order(4)
        @DisplayName("格式化 - 1小时")
        void testOneHour() {
            FatigueReport report = new FatigueReport(0, 0, 0, 3600L,
                    FatigueState.NORMAL, 0L, 0L, 0L, 0L, 0L);
            assertEquals("01:00:00", report.getFormattedDuration());
        }

        @Test
        @Order(5)
        @DisplayName("格式化 - 1小时30分钟45秒")
        void testComplexDuration() {
            // 1*3600 + 30*60 + 45 = 5445
            FatigueReport report = new FatigueReport(0, 0, 0, 5445L,
                    FatigueState.NORMAL, 0L, 0L, 0L, 0L, 0L);
            assertEquals("01:30:45", report.getFormattedDuration());
        }

        @Test
        @Order(6)
        @DisplayName("格式化 - 长时间（10小时以上）")
        void testLongDuration() {
            // 10*3600 + 5*60 + 30 = 36330
            FatigueReport report = new FatigueReport(0, 0, 0, 36330L,
                    FatigueState.NORMAL, 0L, 0L, 0L, 0L, 0L);
            assertEquals("10:05:30", report.getFormattedDuration());
        }

        @Test
        @Order(7)
        @DisplayName("格式化 - 59秒")
        void test59Seconds() {
            FatigueReport report = new FatigueReport(0, 0, 0, 59L,
                    FatigueState.NORMAL, 0L, 0L, 0L, 0L, 0L);
            assertEquals("00:00:59", report.getFormattedDuration());
        }

        @Test
        @Order(8)
        @DisplayName("格式化 - 恰好59分59秒")
        void test59Minutes59Seconds() {
            FatigueReport report = new FatigueReport(0, 0, 0, 3599L,
                    FatigueState.NORMAL, 0L, 0L, 0L, 0L, 0L);
            assertEquals("00:59:59", report.getFormattedDuration());
        }
    }

    @Nested
    @DisplayName("报告摘要生成测试")
    @TestMethodOrder(OrderAnnotation.class)
    class SummaryTest {

        @Test
        @Order(1)
        @DisplayName("generateSummary - 包含所有关键信息")
        void testSummaryContainsKeyInfo() {
            FatigueReport report = createDefaultReport();
            String summary = report.generateSummary();

            assertTrue(summary.contains("=== 疲劳监测报告 ==="));
            assertTrue(summary.contains("监测时长:"));
            assertTrue(summary.contains("最大疲劳指数:"));
            assertTrue(summary.contains("平均疲劳指数:"));
            assertTrue(summary.contains("总眨眼次数:"));
            assertTrue(summary.contains("最终状态:"));
            assertTrue(summary.contains("RED状态占比:"));
            assertTrue(summary.contains("YELLOW状态占比:"));
            assertTrue(summary.contains("NORMAL状态占比:"));
            assertTrue(summary.contains("人脸检测成功率:"));
        }

        @Test
        @Order(2)
        @DisplayName("generateSummary - 包含正确的最终状态标签")
        void testSummaryFinalStateLabel() {
            FatigueReport report = createDefaultReport();
            String summary = report.generateSummary();
            assertTrue(summary.contains("最终状态: 轻度疲劳"));
        }

        @Test
        @Order(3)
        @DisplayName("generateSummary - 人脸检测成功率计算正确")
        void testSummaryFaceDetectionRate() {
            // 900 faces, 100 no-face => 900/(900+100)*100 = 90.0%
            FatigueReport report = createDefaultReport();
            String summary = report.generateSummary();
            assertTrue(summary.contains("人脸检测成功率: 90.0%"));
        }

        @Test
        @Order(4)
        @DisplayName("generateSummary - 无人脸检测时成功率为0")
        void testSummaryNoFaceDetection() {
            FatigueReport report = new FatigueReport(50.0, 25.0, 50, 1800L,
                    FatigueState.NORMAL, 0L, 0L, 1800L, 0L, 500L);
            String summary = report.generateSummary();
            assertTrue(summary.contains("人脸检测成功率: 0.0%"));
        }

        @Test
        @Order(5)
        @DisplayName("generateSummary - RED状态的报告")
        void testSummaryRedState() {
            FatigueReport report = new FatigueReport(90.0, 80.0, 300, 7200L,
                    FatigueState.RED, 3600L, 1800L, 1800L, 1000L, 50L);
            String summary = report.generateSummary();
            assertTrue(summary.contains("最终状态: 重度疲劳"));
        }
    }

    @Nested
    @DisplayName("toString测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ToStringTest {

        @Test
        @Order(1)
        @DisplayName("toString - 包含关键字段")
        void testToStringContainsFields() {
            FatigueReport report = createDefaultReport();
            String str = report.toString();

            assertTrue(str.contains("FatigueReport{"));
            assertTrue(str.contains("max=75.5"));
            assertTrue(str.contains("avg=42.3"));
            assertTrue(str.contains("blinks=120"));
            assertTrue(str.contains("duration=01:00:00"));
            assertTrue(str.contains("final=轻度疲劳"));
        }

        @Test
        @Order(2)
        @DisplayName("toString - NORMAL状态")
        void testToStringNormalState() {
            FatigueReport report = new FatigueReport(10.0, 5.0, 10, 60L,
                    FatigueState.NORMAL, 0L, 0L, 60L, 100L, 0L);
            String str = report.toString();
            assertTrue(str.contains("final=正常"));
        }
    }
}
