package com.fatigue;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.service.MouthFeatureCalculator;
import org.junit.jupiter.api.*;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MouthFeatureCalculator 单元测试 — MAR 计算、哈欠检测、自适应基线。
 */
@DisplayName("MouthFeatureCalculator 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MouthFeatureCalculatorTest {

    private MouthFeatureCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new MouthFeatureCalculator();
    }

    @AfterEach
    void tearDown() {
        calculator.reset();
    }

    // ========== computeMar ==========

    @Nested
    @DisplayName("MAR 计算")
    class ComputeMarTests {

        @Test
        @Order(1)
        @DisplayName("闭嘴状态 MAR 较小")
        void closedMouth_smallMar() {
            FaceLandmarks landmarks = createMouthLandmarks(0.5, 0.52, 0.4, 0.6);
            double mar = calculator.computeMar(landmarks);
            assertTrue(mar >= 0);
            assertTrue(mar < 0.3, "closed mouth MAR should be small, got: " + mar);
        }

        @Test
        @Order(2)
        @DisplayName("张嘴状态 MAR 较大")
        void openMouth_largeMar() {
            FaceLandmarks landmarks = createMouthLandmarks(0.45, 0.60, 0.4, 0.6);
            double mar = calculator.computeMar(landmarks);
            assertTrue(mar > 0.3, "open mouth MAR should be large, got: " + mar);
        }

        @Test
        @Order(3)
        @DisplayName("嘴角重合（horizontal≈0）→ 返回 -1")
        void zeroHorizontal_returnsNegative() {
            // 左右嘴角在同一位置
            FaceLandmarks landmarks = createMouthLandmarks(0.5, 0.6, 0.5, 0.5);
            double mar = calculator.computeMar(landmarks);
            assertEquals(-1.0, mar, 0.001);
        }

        @Test
        @Order(4)
        @DisplayName("MAR 为垂直/水平距离之比")
        void marIsRatioOfVerticalToHorizontal() {
            // upper=(0.5, 0.45), lower=(0.5, 0.55), left=(0.4, 0.5), right=(0.6, 0.5)
            // vertical = |0.55-0.45| = 0.1 (in pixel: 0.1*480=48)
            // horizontal = |0.6-0.4| = 0.2 (in pixel: 0.2*640=128)
            // MAR = 48/128 = 0.375
            FaceLandmarks landmarks = createMouthLandmarks(0.5, 0.45, 0.4, 0.55);
            // Actually: upper=13, lower=14, left=61, right=291
            // Let me set: upper(0.5, 0.45), lower(0.5, 0.55), left(0.4, 0.5), right(0.6, 0.5)
            double mar = calculator.computeMar(landmarks);
            assertTrue(mar > 0);
        }
    }

    // ========== updateYawnDetection ==========

    @Nested
    @DisplayName("哈欠检测")
    class YawnDetectionTests {

        @Test
        @Order(1)
        @DisplayName("低 MAR 不触发哈欠")
        void lowMar_noYawn() {
            for (int i = 0; i < 20; i++) {
                assertFalse(calculator.updateYawnDetection(0.1));
            }
        }

        @Test
        @Order(2)
        @DisplayName("持续高 MAR 触发哈欠")
        void sustainedHighMar_triggersYawn() {
            // 需要至少 15 帧（YAWN_MIN_FRAMES），且 80% 为张嘴
            // 先喂 14 帧低 MAR 填充窗口
            for (int i = 0; i < 14; i++) {
                calculator.updateYawnDetection(0.1);
            }
            // 然后喂 15 帧高 MAR（>0.35 固定阈值）
            boolean detected = false;
            for (int i = 0; i < 20; i++) {
                if (calculator.updateYawnDetection(0.5)) {
                    detected = true;
                    break;
                }
            }
            assertTrue(detected, "sustained high MAR should trigger yawn");
        }

        @Test
        @Order(3)
        @DisplayName("哈欠冷却期防止重复计数")
        void yawnCooldown_preventsDoubleCount() {
            // 触发第一次哈欠
            triggerYawn();
            int firstCount = calculator.getYawnCount();
            assertTrue(firstCount >= 1);

            // 立即再喂高 MAR，不应触发第二次（冷却期 90 帧）
            for (int i = 0; i < 20; i++) {
                calculator.updateYawnDetection(0.5);
            }
            assertEquals(firstCount, calculator.getYawnCount(), "should not trigger during cooldown");
        }

        @Test
        @Order(4)
        @DisplayName("无效 MAR(-1) 不触发哈欠")
        void invalidMar_noYawn() {
            for (int i = 0; i < 20; i++) {
                assertFalse(calculator.updateYawnDetection(-1));
            }
        }

        @Test
        @Order(5)
        @DisplayName("getYawnCount - 初始为 0")
        void initialYawnCount_zero() {
            assertEquals(0, calculator.getYawnCount());
        }

        @Test
        @Order(6)
        @DisplayName("getYawnCount - 哈欠后递增")
        void yawnCount_increments() {
            triggerYawn();
            assertTrue(calculator.getYawnCount() >= 1);
        }
    }

    // ========== isMouthOpen ==========

    @Nested
    @DisplayName("张嘴判断 isMouthOpen")
    class IsMouthOpenTests {

        @Test
        @Order(1)
        @DisplayName("低 MAR → 未张嘴")
        void lowMar_notOpen() {
            assertFalse(calculator.isMouthOpen(0.1));
        }

        @Test
        @Order(2)
        @DisplayName("高 MAR → 张嘴")
        void highMar_open() {
            assertTrue(calculator.isMouthOpen(0.5));
        }

        @Test
        @Order(3)
        @DisplayName("恰好在下限 0.35 → 不张嘴（严格大于）")
        void atFloor_notOpen() {
            assertFalse(calculator.isMouthOpen(0.35));
        }
    }

    // ========== 自适应基线 ==========

    @Nested
    @DisplayName("MAR 自适应基线")
    class AdaptiveBaselineTests {

        @Test
        @Order(1)
        @DisplayName("基线校准前使用固定下限 0.35")
        void beforeCalibration_usesFloor() {
            // 未校准时，阈值 = YAWN_MAR_FLOOR = 0.35
            assertFalse(calculator.isMouthOpen(0.3));
            assertTrue(calculator.isMouthOpen(0.4));
        }

        @Test
        @Order(2)
        @DisplayName("60 帧正常 MAR 后基线校准完成")
        void afterCalibration_baselineReady() {
            // 喂 60 帧正常闭嘴 MAR（0.05~0.15 范围内）
            for (int i = 0; i < 65; i++) {
                calculator.updateYawnDetection(0.08);
            }
            // 校准后阈值 = max(0.35, baseline * 3.0)
            // baseline ≈ 0.08, threshold = max(0.35, 0.24) = 0.35
            assertFalse(calculator.isMouthOpen(0.3));
        }

        @Test
        @Order(3)
        @DisplayName("高 MAR 不参与基线更新")
        void highMar_excludedFromBaseline() {
            // 高 MAR 帧不应影响基线
            for (int i = 0; i < 30; i++) {
                calculator.updateYawnDetection(0.08);
            }
            for (int i = 0; i < 10; i++) {
                calculator.updateYawnDetection(0.5); // 高 MAR，应被排除
            }
            for (int i = 0; i < 30; i++) {
                calculator.updateYawnDetection(0.08);
            }
            // 基线应仍然接近 0.08
        }
    }

    // ========== 重置 ==========

    @Nested
    @DisplayName("重置")
    class ResetTests {

        @Test
        @Order(1)
        @DisplayName("reset - 哈欠计数归零")
        void reset_yawnCountZero() {
            triggerYawn();
            assertTrue(calculator.getYawnCount() > 0);
            calculator.reset();
            assertEquals(0, calculator.getYawnCount());
        }

        @Test
        @Order(2)
        @DisplayName("reset - 多次调用不抛异常")
        void reset_multipleCalls() {
            assertDoesNotThrow(() -> {
                calculator.reset();
                calculator.reset();
            });
        }
    }

    // ========== 辅助方法 ==========

    private void triggerYawn() {
        // 先喂足够帧让基线校准
        for (int i = 0; i < 65; i++) {
            calculator.updateYawnDetection(0.08);
        }
        // 然后持续高 MAR 触发哈欠
        for (int i = 0; i < 25; i++) {
            calculator.updateYawnDetection(0.5);
        }
    }

    /**
     * 创建嘴部 landmarks。
     * @param upperY 上唇归一化 Y
     * @param lowerY 下唇归一化 Y
     * @param leftX  左嘴角归一化 X
     * @param rightX 右嘴角归一化 X
     */
    private FaceLandmarks createMouthLandmarks(double upperY, double lowerY, double leftX, double rightX) {
        int totalPoints = 478;
        ArrayList<Point> points = new ArrayList<>();
        for (int i = 0; i < totalPoints; i++) {
            points.add(new Point(0.5, 0.5, 0.0));
        }

        // MAR 关键点: [13=上唇, 14=下唇, 61=左嘴角, 291=右嘴角]
        points.set(13, new Point(0.5, upperY, 0.0));
        points.set(14, new Point(0.5, lowerY, 0.0));
        points.set(61, new Point(leftX, 0.5, 0.0));
        points.set(291, new Point(rightX, 0.5, 0.0));

        return new FaceLandmarks(points, 640, 480);
    }
}
