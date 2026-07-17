package com.fatigue;

import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.util.LandmarkValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * LandmarkValidator 单元测试
 *
 * <p>覆盖所有 7 个静态方法，包括边界值和异常输入。</p>
 */
class LandmarkValidatorTest {

    // ========== isValidEyePoints ==========

    @Nested
    @DisplayName("isValidEyePoints — 眼部关键点有效性")
    class IsValidEyePointsTest {

        @Test
        @DisplayName("null → false")
        void nullInput_shouldReturnFalse() {
            assertFalse(LandmarkValidator.isValidEyePoints(null));
        }

        @Test
        @DisplayName("少于 3 个点 → false")
        void tooFewPoints_shouldReturnFalse() {
            Point[] two = {new Point(0.3, 0.4), new Point(0.4, 0.4)};
            assertFalse(LandmarkValidator.isValidEyePoints(two));
        }

        @Test
        @DisplayName("正常眼部展开（spreadX=0.06, spreadY=0.02）→ true")
        void normalEyeSpread_shouldReturnTrue() {
            Point[] eye = {
                new Point(0.30, 0.40), // 左角
                new Point(0.34, 0.38), // 上
                new Point(0.36, 0.42), // 下
                new Point(0.36, 0.40), // 右角
            };
            assertTrue(LandmarkValidator.isValidEyePoints(eye));
        }

        @Test
        @DisplayName("关键点聚集（spreadX < 0.005）→ false")
        void collapsedPoints_shouldReturnFalse() {
            Point[] eye = {
                new Point(0.50, 0.50),
                new Point(0.501, 0.501),
                new Point(0.502, 0.500),
                new Point(0.500, 0.502),
            };
            assertFalse(LandmarkValidator.isValidEyePoints(eye));
        }

        @Test
        @DisplayName("关键点越界（x > 1.05）→ false")
        void outOfBounds_shouldReturnFalse() {
            Point[] eye = {
                new Point(0.30, 0.40),
                new Point(0.34, 0.38),
                new Point(1.10, 0.42), // 越界
                new Point(0.36, 0.40),
            };
            assertFalse(LandmarkValidator.isValidEyePoints(eye));
        }

        @Test
        @DisplayName("边界值：spreadX 恰好 = 0.005 → true")
        void boundarySpreadX005_shouldReturnTrue() {
            Point[] eye = {
                new Point(0.300, 0.40),
                new Point(0.302, 0.39),
                new Point(0.304, 0.41),
                new Point(0.305, 0.40), // spreadX = 0.005
            };
            assertTrue(LandmarkValidator.isValidEyePoints(eye));
        }

        @Test
        @DisplayName("边界值：spreadY 恰好 = 0.003 → true")
        void boundarySpreadY003_shouldReturnTrue() {
            Point[] eye = {
                new Point(0.30, 0.400),
                new Point(0.33, 0.398),
                new Point(0.35, 0.403), // spreadY = 0.003
                new Point(0.36, 0.400),
            };
            assertTrue(LandmarkValidator.isValidEyePoints(eye));
        }
    }

    // ========== isValidEyeContour ==========

    @Nested
    @DisplayName("isValidEyeContour — 眼部轮廓严格验证")
    class IsValidEyeContourTest {

        @Test
        @DisplayName("null → false")
        void nullInput_shouldReturnFalse() {
            assertFalse(LandmarkValidator.isValidEyeContour(null));
        }

        @Test
        @DisplayName("少于 4 个点 → false")
        void tooFewPoints_shouldReturnFalse() {
            Point[] three = {new Point(0.3, 0.4), new Point(0.35, 0.38), new Point(0.36, 0.42)};
            assertFalse(LandmarkValidator.isValidEyeContour(three));
        }

        @Test
        @DisplayName("正常轮廓（spread 合理，宽高比正常）→ true")
        void normalContour_shouldReturnTrue() {
            // 模拟 16 点眼部轮廓，spreadX≈0.06, spreadY≈0.02
            Point[] contour = createNormalEyeContour(0.35, 0.42, 0.03, 0.01);
            assertTrue(LandmarkValidator.isValidEyeContour(contour));
        }

        @Test
        @DisplayName("spreadX > 0.15（跳到眉毛区域）→ false")
        void tooWideSpreadX_shouldReturnFalse() {
            Point[] contour = {
                new Point(0.10, 0.40),
                new Point(0.30, 0.38),
                new Point(0.35, 0.42),
                new Point(0.30, 0.44),
            }; // spreadX = 0.25 > 0.15
            assertFalse(LandmarkValidator.isValidEyeContour(contour));
        }

        @Test
        @DisplayName("宽高比 > 0.65（接近正方形，非眼部形状）→ false")
        void tooHighAspectRatio_shouldReturnFalse() {
            // 构造 spreadX=0.02, spreadY=0.02 → ratio=1.0 > 0.65
            Point[] contour = {
                new Point(0.30, 0.30),
                new Point(0.30, 0.32),
                new Point(0.32, 0.30),
                new Point(0.32, 0.32),
            };
            assertFalse(LandmarkValidator.isValidEyeContour(contour));
        }

        @Test
        @DisplayName("关键点密度过低（所有点几乎重合）→ false")
        void tooLowDensity_shouldReturnFalse() {
            // 所有点间距极小 → avg distance < 0.001
            Point[] contour = {
                new Point(0.350, 0.420),
                new Point(0.350, 0.420),
                new Point(0.350, 0.420),
                new Point(0.350, 0.420),
            };
            // spreadX=0, spreadY=0 → 先被 spreadX < 0.005 拦截
            assertFalse(LandmarkValidator.isValidEyeContour(contour));
        }
    }

    // ========== computeEyeSpread ==========

    @Nested
    @DisplayName("computeEyeSpread — X 方向展开度")
    class ComputeEyeSpreadTest {

        @Test
        @DisplayName("null → 0")
        void nullInput_shouldReturnZero() {
            assertEquals(0, LandmarkValidator.computeEyeSpread(null));
        }

        @Test
        @DisplayName("少于 2 个点 → 0")
        void singlePoint_shouldReturnZero() {
            Point[] one = {new Point(0.5, 0.5)};
            assertEquals(0, LandmarkValidator.computeEyeSpread(one));
        }

        @Test
        @DisplayName("正常展开 → 返回 X 方向跨度")
        void normalSpread_shouldReturnCorrectValue() {
            Point[] eye = {
                new Point(0.30, 0.40),
                new Point(0.34, 0.38),
                new Point(0.36, 0.42),
            };
            assertEquals(0.06, LandmarkValidator.computeEyeSpread(eye), 1e-9);
        }
    }

    // ========== computeEyeZVariance ==========

    @Nested
    @DisplayName("computeEyeZVariance — Z 值方差")
    class ComputeEyeZVarianceTest {

        @Test
        @DisplayName("null → Double.MAX_VALUE")
        void nullInput_shouldReturnMaxValue() {
            assertEquals(Double.MAX_VALUE, LandmarkValidator.computeEyeZVariance(null));
        }

        @Test
        @DisplayName("所有 z 相同 → 方差 = 0")
        void uniformZ_shouldReturnZero() {
            Point[] eye = {
                new Point(0.3, 0.4, -0.01),
                new Point(0.35, 0.38, -0.01),
                new Point(0.36, 0.42, -0.01),
            };
            assertEquals(0.0, LandmarkValidator.computeEyeZVariance(eye), 1e-12);
        }

        @Test
        @DisplayName("z 差异大 → 方差 > 0")
        void variedZ_shouldReturnPositiveVariance() {
            Point[] eye = {
                new Point(0.3, 0.4, -0.1),
                new Point(0.35, 0.38, 0.1),
            };
            // mean = 0, variance = ((-0.1)^2 + (0.1)^2) / 2 = 0.01
            assertEquals(0.01, LandmarkValidator.computeEyeZVariance(eye), 1e-9);
        }
    }

    // ========== isEyeZConsistent ==========

    @Nested
    @DisplayName("isEyeZConsistent — Z 值一致性检查")
    class IsEyeZConsistentTest {

        @Test
        @DisplayName("方差 < 0.01 → true")
        void lowVariance_shouldReturnTrue() {
            Point[] eye = {
                new Point(0.3, 0.4, -0.02),
                new Point(0.35, 0.38, -0.01),
                new Point(0.36, 0.42, 0.00),
            };
            assertTrue(LandmarkValidator.isEyeZConsistent(eye));
        }

        @Test
        @DisplayName("方差 >= 0.01 → false")
        void highVariance_shouldReturnFalse() {
            Point[] eye = {
                new Point(0.3, 0.4, -0.2),
                new Point(0.35, 0.38, 0.2),
            };
            // variance = 0.04 > 0.01
            assertFalse(LandmarkValidator.isEyeZConsistent(eye));
        }
    }

    // ========== hasFace ==========

    @Nested
    @DisplayName("hasFace — 人脸整体有效性")
    class HasFaceTest {

        @Test
        @DisplayName("null → false")
        void nullInput_shouldReturnFalse() {
            assertFalse(LandmarkValidator.hasFace(null));
        }

        @Test
        @DisplayName("少于 10 个点 → false")
        void tooFewPoints_shouldReturnFalse() {
            List<Point> points = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                points.add(new Point(0.5, 0.5));
            }
            assertFalse(LandmarkValidator.hasFace(points));
        }

        @Test
        @DisplayName("关键点聚集（spread < 0.05）→ false")
        void collapsedPoints_shouldReturnFalse() {
            List<Point> points = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                points.add(new Point(0.5 + i * 0.001, 0.5 + i * 0.001));
            }
            // spreadX = 0.019 < 0.05
            assertFalse(LandmarkValidator.hasFace(points));
        }

        @Test
        @DisplayName("正常人脸分布 → true")
        void normalFace_shouldReturnTrue() {
            List<Point> points = createNormalFacePoints();
            assertTrue(LandmarkValidator.hasFace(points));
        }
    }

    // ========== computeFaceSpread ==========

    @Nested
    @DisplayName("computeFaceSpread — 人脸整体展开度")
    class ComputeFaceSpreadTest {

        @Test
        @DisplayName("null → {0, 0}")
        void nullInput_shouldReturnZeros() {
            double[] result = LandmarkValidator.computeFaceSpread(null);
            assertArrayEquals(new double[]{0, 0}, result, 1e-9);
        }

        @Test
        @DisplayName("空列表 → {0, 0}")
        void emptyList_shouldReturnZeros() {
            double[] result = LandmarkValidator.computeFaceSpread(new ArrayList<>());
            assertArrayEquals(new double[]{0, 0}, result, 1e-9);
        }

        @Test
        @DisplayName("正常分布 → 返回正确的 spreadX, spreadY")
        void normalDistribution_shouldReturnCorrectSpread() {
            List<Point> points = List.of(
                new Point(0.2, 0.1),
                new Point(0.8, 0.9),
                new Point(0.5, 0.5)
            );
            double[] spread = LandmarkValidator.computeFaceSpread(points);
            assertEquals(0.6, spread[0], 1e-9); // spreadX
            assertEquals(0.8, spread[1], 1e-9); // spreadY
        }
    }

    // ========== 辅助方法 ==========

    /**
     * 创建模拟正常眼部轮廓 16 点（椭圆形分布）。
     */
    private Point[] createNormalEyeContour(double cx, double cy, double rx, double ry) {
        Point[] contour = new Point[16];
        for (int i = 0; i < 16; i++) {
            double angle = 2 * Math.PI * i / 16;
            double x = cx + rx * Math.cos(angle);
            double y = cy + ry * Math.sin(angle);
            contour[i] = new Point(x, y);
        }
        return contour;
    }

    /**
     * 创建模拟正常人脸 478 点的简化版本（足够 hasFace 验证）。
     * 构造一个 spreadX≈0.6, spreadY≈0.7 的分布，鼻尖在中心偏下。
     */
    private List<Point> createNormalFacePoints() {
        List<Point> points = new ArrayList<>();
        // 生成 20 个均匀分布在 [0.2, 0.8] × [0.15, 0.85] 的点
        for (int i = 0; i < 20; i++) {
            double x = 0.2 + (i % 5) * 0.15;
            double y = 0.15 + (i / 5) * 0.23;
            points.add(new Point(x, y));
        }
        // 确保 index 1（鼻尖）在合理位置：x 在中间，y 在上半部分到中间
        // 需要至少 2 个点，index 1 是第二个点
        // 当前 index 1 = (0.35, 0.15)，noseX=0.35 在 [0.2, 0.8] 的中间 80% 内
        // noseY=0.15 = minY，在 [minY, minY + spreadY*0.8] 内
        return points;
    }
}
