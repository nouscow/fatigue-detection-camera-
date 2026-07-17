package com.fatigue;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.model.FatigueState;
import com.fatigue.service.EarCalculator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * EarCalculator 单元测试
 *
 * <p>覆盖 EAR 计算（8 点/6 点模式）、平滑、自适应基线校准、自适应阈值。</p>
 */
class EarCalculatorTest {

    private final EarCalculator calculator = new EarCalculator();

    // ========== calculateEar — 基本计算 ==========

    @Nested
    @DisplayName("calculateEar — 单眼 EAR 计算")
    class CalculateEarTest {

        @Test
        @DisplayName("6 点模式：睁眼 EAR > 0.2")
        void sixPointMode_openEye() {
            Point[] eyePoints = {
                new Point(10, 50),  // P1 左眼角
                new Point(30, 35),  // P2 上眼睑1
                new Point(50, 35),  // P3 上眼睑2
                new Point(70, 50),  // P4 右眼角
                new Point(50, 65),  // P5 下眼睑1
                new Point(30, 65),  // P6 下眼睑2
            };
            double ear = calculator.calculateEar(eyePoints);
            assertTrue(ear > 0.2, "睁眼时 EAR 应 > 0.2，实际: " + ear);
        }

        @Test
        @DisplayName("6 点模式：闭眼 EAR < 0.1")
        void sixPointMode_closedEye() {
            Point[] eyePoints = {
                new Point(10, 50),
                new Point(30, 49),
                new Point(50, 49),
                new Point(70, 50),
                new Point(50, 51),
                new Point(30, 51),
            };
            double ear = calculator.calculateEar(eyePoints);
            assertTrue(ear < 0.1, "闭眼时 EAR 应 < 0.1，实际: " + ear);
        }

        @Test
        @DisplayName("8 点模式：正常睁眼 EAR 在合理范围")
        void eightPointMode_openEye() {
            Point[] eyePoints = {
                new Point(10, 50),   // P1 左角
                new Point(25, 35),   // P2 上1
                new Point(40, 30),   // P3 上2
                new Point(55, 35),   // P4 上3
                new Point(70, 50),   // P5 右角
                new Point(55, 65),   // P6 下3
                new Point(40, 70),   // P7 下2
                new Point(25, 65),   // P8 下1
            };
            double ear = calculator.calculateEar(eyePoints);
            assertTrue(ear > 0.15, "8 点睁眼 EAR 应 > 0.15，实际: " + ear);
            assertTrue(ear < 0.6, "8 点睁眼 EAR 应 < 0.6，实际: " + ear);
        }

        @Test
        @DisplayName("8 点模式：所有点聚集 → 水平距离为 0 → 返回 -1")
        void eightPointMode_horizontalCollapse_returnsNegative() {
            // 所有点在同一位置 → distance(p1,p5) = 0 → h < 1e-6 → 返回 -1
            Point[] eyePoints = {
                new Point(50, 50),
                new Point(50, 50),
                new Point(50, 50),
                new Point(50, 50),
                new Point(50, 50),
                new Point(50, 50),
                new Point(50, 50),
                new Point(50, 50),
            };
            assertEquals(-1, calculator.calculateEar(eyePoints), 1e-9);
        }

        @Test
        @DisplayName("非法点数（7 点）→ 抛出 IllegalArgumentException")
        void invalidPointCount_shouldThrow() {
            Point[] eyePoints = new Point[7];
            for (int i = 0; i < 7; i++) eyePoints[i] = new Point(i * 10, 50);
            assertThrows(IllegalArgumentException.class, () -> calculator.calculateEar(eyePoints));
        }
    }

    // ========== smoothEar ==========

    @Nested
    @DisplayName("smoothEar — 滑动平均平滑")
    class SmoothEarTest {

        @Test
        @DisplayName("null → 0.0")
        void nullInput_shouldReturnZero() {
            assertEquals(0.0, calculator.smoothEar(null));
        }

        @Test
        @DisplayName("空数组 → 0.0")
        void emptyArray_shouldReturnZero() {
            assertEquals(0.0, calculator.smoothEar(new double[]{}));
        }

        @Test
        @DisplayName("5 帧平均应接近 0.3")
        void normalAverage() {
            double[] values = {0.3, 0.28, 0.32, 0.29, 0.31};
            double smoothed = calculator.smoothEar(values);
            assertEquals(0.3, smoothed, 0.01);
        }

        @Test
        @DisplayName("单帧 → 返回该帧值")
        void singleFrame_shouldReturnValue() {
            assertEquals(0.25, calculator.smoothEar(new double[]{0.25}), 1e-9);
        }
    }

    // ========== FatigueState.fromIndex ==========

    @Nested
    @DisplayName("FatigueState.fromIndex — 阈值判定")
    class FatigueStateFromIndexTest {

        @Test
        @DisplayName("低于 yellow → NORMAL")
        void belowYellow_shouldBeNormal() {
            assertEquals(FatigueState.NORMAL, FatigueState.fromIndex(10, 30, 60));
        }

        @Test
        @DisplayName("达到 yellow → YELLOW")
        void atYellow_shouldBeYellow() {
            assertEquals(FatigueState.YELLOW, FatigueState.fromIndex(30, 30, 60));
        }

        @Test
        @DisplayName("yellow 和 red 之间 → YELLOW")
        void betweenYellowAndRed_shouldBeYellow() {
            assertEquals(FatigueState.YELLOW, FatigueState.fromIndex(45, 30, 60));
        }

        @Test
        @DisplayName("达到 red → RED")
        void atRed_shouldBeRed() {
            assertEquals(FatigueState.RED, FatigueState.fromIndex(60, 30, 60));
        }

        @Test
        @DisplayName("超过 red → RED")
        void aboveRed_shouldBeRed() {
            assertEquals(FatigueState.RED, FatigueState.fromIndex(75, 30, 60));
        }
    }

    // ========== 自适应基线校准 ==========

    @Nested
    @DisplayName("自适应 EAR 基线校准")
    class BaselineCalibrationTest {

        private EarCalculator calc;

        @BeforeEach
        void setUp() {
            calc = new EarCalculator();
        }

        @Test
        @DisplayName("校准阶段：30 帧后基线就绪")
        void calibrationCompletesAfter30Samples() {
            assertFalse(calc.isBaselineReady());
            for (int i = 0; i < 30; i++) {
                calc.updateBaseline(0.30);
            }
            assertTrue(calc.isBaselineReady());
            assertEquals(0.30, calc.getBaselineEar(), 0.001);
        }

        @Test
        @DisplayName("校准阶段：低于 0.05 的 EAR 被跳过")
        void lowEarSkippedDuringCalibration() {
            for (int i = 0; i < 15; i++) {
                calc.updateBaseline(0.01); // < 0.05, 被跳过
            }
            assertFalse(calc.isBaselineReady());
            assertEquals(0.0, calc.getBaselineEar(), 1e-9);
        }

        @Test
        @DisplayName("校准后：高于基线的值向上微调基线")
        void aboveBaseline_shiftUp() {
            for (int i = 0; i < 30; i++) {
                calc.updateBaseline(0.30);
            }
            double baselineBefore = calc.getBaselineEar();

            calc.updateBaseline(0.40);
            assertTrue(calc.getBaselineEar() > baselineBefore,
                "高于基线的值应使基线上调");
        }

        @Test
        @DisplayName("校准后：低于基线的值向下微调（速率减半）")
        void belowBaseline_shiftDown() {
            for (int i = 0; i < 30; i++) {
                calc.updateBaseline(0.30);
            }
            double baselineBefore = calc.getBaselineEar();

            calc.updateBaseline(0.20);
            assertTrue(calc.getBaselineEar() < baselineBefore,
                "低于基线的值应使基线下调");
            double shift = baselineBefore - calc.getBaselineEar();
            assertTrue(shift < 0.01, "下调幅度应较小");
        }

        @Test
        @DisplayName("resetBaseline：重置所有基线状态")
        void resetBaseline_clearsAll() {
            for (int i = 0; i < 30; i++) {
                calc.updateBaseline(0.30);
            }
            assertTrue(calc.isBaselineReady());

            calc.resetBaseline();
            assertFalse(calc.isBaselineReady());
            assertEquals(0.0, calc.getBaselineEar(), 1e-9);
        }
    }

    // ========== 自适应阈值 ==========

    @Nested
    @DisplayName("自适应 EAR 阈值")
    class AdaptiveThresholdTest {

        private EarCalculator calc;

        @BeforeEach
        void setUp() {
            calc = new EarCalculator();
        }

        @Test
        @DisplayName("采样不足（<20 帧）且基线未就绪 → 回退到 fallback")
        void insufficientSamples_fallbackToDefault() {
            for (int i = 0; i < 10; i++) {
                calc.updateEarRange(0.30);
            }
            double threshold = calc.getAdaptiveThreshold(0.20);
            assertEquals(0.20, threshold, 1e-9);
        }

        @Test
        @DisplayName("采样充足（≥20 帧）→ 基于 EAR 范围中点计算")
        void sufficientSamples_usesRangeMidpoint() {
            for (int i = 0; i < 25; i++) {
                calc.updateEarRange(0.30);
            }
            for (int i = 0; i < 5; i++) {
                calc.updateEarRange(0.10);
            }
            double threshold = calc.getAdaptiveThreshold(0.20);
            assertEquals(0.20, threshold, 0.01);
        }

        @Test
        @DisplayName("EAR 范围太小（<0.01）→ 回退到基线校准")
        void tooSmallRange_fallbackToCalibrated() {
            for (int i = 0; i < 25; i++) {
                calc.updateEarRange(0.300);
            }
            double threshold = calc.getAdaptiveThreshold(0.20);
            assertEquals(0.20, threshold, 1e-9);
        }

        @Test
        @DisplayName("自适应阈值安全边界：不低于 0.03")
        void adaptiveThreshold_lowerBound() {
            for (int i = 0; i < 25; i++) {
                calc.updateEarRange(0.005);
            }
            double threshold = calc.getAdaptiveThreshold(0.20);
            assertTrue(threshold >= 0.03, "阈值不应低于 0.03，实际: " + threshold);
        }

        @Test
        @DisplayName("自适应阈值安全边界：不超过 0.35")
        void adaptiveThreshold_upperBound() {
            for (int i = 0; i < 25; i++) {
                calc.updateEarRange(0.50);
            }
            double threshold = calc.getAdaptiveThreshold(0.20);
            assertTrue(threshold <= 0.35, "阈值不应超过 0.35，实际: " + threshold);
        }

        @Test
        @DisplayName("getCalibratedThreshold：基线就绪后返回 baseline × 0.75 与 fallback × 0.8 的较大值")
        void calibratedThreshold_afterBaselineReady() {
            for (int i = 0; i < 30; i++) {
                calc.updateBaseline(0.30);
            }
            double threshold = calc.getCalibratedThreshold(0.20);
            assertEquals(0.225, threshold, 0.001);
        }

        @Test
        @DisplayName("getCalibratedThreshold：基线未就绪且采样不足 → 返回 fallback")
        void calibratedThreshold_noBaselineNoRange_returnsFallback() {
            double threshold = calc.getCalibratedThreshold(0.20);
            assertEquals(0.20, threshold, 1e-9);
        }

        @Test
        @DisplayName("updateEarRange：负值 EAR 不进入队列")
        void updateEarRange_negativeValueIgnored() {
            calc.updateEarRange(-1.0);
            assertEquals(0.20, calc.getAdaptiveThreshold(0.20), 1e-9);
        }
    }
}
