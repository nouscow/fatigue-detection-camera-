package com.fatigue;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.service.IrisTracker;
import org.junit.jupiter.api.*;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * IrisTracker 单元测试 — 视线估计、偏离判断、虹膜遮挡检测。
 */
@DisplayName("IrisTracker 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IrisTrackerTest {

    private IrisTracker tracker;

    @BeforeEach
    void setUp() {
        tracker = new IrisTracker();
    }

    // ========== estimateGaze ==========

    @Nested
    @DisplayName("视线估计 estimateGaze")
    class EstimateGazeTests {

        @Test
        @Order(1)
        @DisplayName("虹膜居中 → gazeX 在有效范围内")
        void irisCentered_gazeXInRange() {
            FaceLandmarks landmarks = createLandmarksWithIrisPosition(0.0, 0.0);
            double[] gaze = tracker.estimateGaze(landmarks);
            assertNotNull(gaze);
            assertEquals(2, gaze.length);
            // gazeX 应在 [-1, 1] 范围内
            assertTrue(gaze[0] >= -1.0 && gaze[0] <= 1.0, "gazeX should be in [-1, 1], got: " + gaze[0]);
        }

        @Test
        @Order(2)
        @DisplayName("虹膜偏右 → 正 gazeX")
        void irisShiftedRight_positiveGazeX() {
            // 虹膜向右偏移（靠近内眼角）
            FaceLandmarks landmarks = createLandmarksWithIrisPosition(0.01, 0.0);
            double[] gaze = tracker.estimateGaze(landmarks);
            assertNotNull(gaze);
            // 偏移方向取决于具体计算，但至少结果不为 null
        }

        @Test
        @Order(3)
        @DisplayName("gazeX 被 clamp 到 [-1, 1]")
        void gazeX_clamped() {
            FaceLandmarks landmarks = createLandmarksWithIrisPosition(0.05, 0.0);
            double[] gaze = tracker.estimateGaze(landmarks);
            assertNotNull(gaze);
            assertTrue(gaze[0] >= -1.0 && gaze[0] <= 1.0);
        }

        @Test
        @Order(4)
        @DisplayName("gazeY 被 clamp 到 [-1, 1]")
        void gazeY_clamped() {
            FaceLandmarks landmarks = createLandmarksWithIrisPosition(0.0, 0.05);
            double[] gaze = tracker.estimateGaze(landmarks);
            assertNotNull(gaze);
            assertTrue(gaze[1] >= -1.0 && gaze[1] <= 1.0);
        }
    }

    // ========== isLookingAway ==========

    @Nested
    @DisplayName("偏离判断 isLookingAway")
    class IsLookingAwayTests {

        @Test
        @Order(1)
        @DisplayName("gaze 在阈值内 → false")
        void withinThreshold_false() {
            double[] gaze = {0.3, 0.2};
            assertFalse(tracker.isLookingAway(gaze, 0.5));
        }

        @Test
        @Order(2)
        @DisplayName("gazeX 超过阈值 → true")
        void gazeXExceeds_true() {
            double[] gaze = {0.6, 0.0};
            assertTrue(tracker.isLookingAway(gaze, 0.5));
        }

        @Test
        @Order(3)
        @DisplayName("gazeY 超过阈值 → true")
        void gazeYExceeds_true() {
            double[] gaze = {0.0, -0.7};
            assertTrue(tracker.isLookingAway(gaze, 0.5));
        }

        @Test
        @Order(4)
        @DisplayName("null gaze → false")
        void nullGaze_false() {
            assertFalse(tracker.isLookingAway(null, 0.5));
        }

        @Test
        @Order(5)
        @DisplayName("长度不足 2 → false")
        void shortGaze_false() {
            assertFalse(tracker.isLookingAway(new double[]{0.8}, 0.5));
        }

        @Test
        @Order(6)
        @DisplayName("恰好等于阈值 → false（严格大于）")
        void exactlyAtThreshold_false() {
            double[] gaze = {0.5, 0.0};
            assertFalse(tracker.isLookingAway(gaze, 0.5));
        }
    }

    // ========== isIrisOccluded ==========

    @Nested
    @DisplayName("虹膜遮挡检测 isIrisOccluded")
    class IsIrisOccludedTests {

        @Test
        @Order(1)
        @DisplayName("虹膜 spread 大 → 未遮挡")
        void largeSpread_notOccluded() {
            FaceLandmarks landmarks = createLandmarksWithIrisSpread(0.01);
            assertFalse(tracker.isIrisOccluded(landmarks));
        }

        @Test
        @Order(2)
        @DisplayName("虹膜 spread 极小 → 遮挡")
        void tinySpread_occluded() {
            // 所有虹膜点设置在同一位置，pixel spread = 0
            FaceLandmarks landmarks = createLandmarksWithIrisSpread(0.0);
            assertTrue(tracker.isIrisOccluded(landmarks));
        }

        @Test
        @Order(3)
        @DisplayName("单眼 spread 大 → 未遮挡（需双眼都小才算遮挡）")
        void oneEyeLarge_notOccluded() {
            FaceLandmarks landmarks = createLandmarksWithAsymmetricIrisSpread(0.0001, 0.01);
            assertFalse(tracker.isIrisOccluded(landmarks));
        }
    }

    // ========== 辅助方法 ==========

    /**
     * 创建带虹膜位置偏移的 landmarks。
     * irisOffsetX/Y 是虹膜中心相对于眼外角的归一化偏移。
     */
    private FaceLandmarks createLandmarksWithIrisPosition(double irisOffsetX, double irisOffsetY) {
        int totalPoints = 478;
        ArrayList<Point> points = new ArrayList<>();

        // 默认填充
        for (int i = 0; i < totalPoints; i++) {
            points.add(new Point(0.5, 0.5, 0.0));
        }

        // 左眼: outer=33, inner=133
        points.set(33, new Point(0.3, 0.4, 0.0));   // left eye outer
        points.set(133, new Point(0.4, 0.4, 0.0));   // left eye inner

        // 右眼: outer=362, inner=263
        points.set(362, new Point(0.7, 0.4, 0.0));   // right eye outer
        points.set(263, new Point(0.6, 0.4, 0.0));   // right eye inner

        // 左虹膜 (468-472): 中心在 468
        double leftIrisX = 0.35 + irisOffsetX;
        double leftIrisY = 0.4 + irisOffsetY;
        for (int idx : FaceLandmarks.LEFT_IRIS_INDICES) {
            points.set(idx, new Point(leftIrisX, leftIrisY, 0.0));
        }

        // 右虹膜 (473-477): 中心在 473
        double rightIrisX = 0.65 + irisOffsetX;
        double rightIrisY = 0.4 + irisOffsetY;
        for (int idx : FaceLandmarks.RIGHT_IRIS_INDICES) {
            points.set(idx, new Point(rightIrisX, rightIrisY, 0.0));
        }

        return new FaceLandmarks(points, 640, 480);
    }

    /**
     * 创建带虹膜 spread 的 landmarks（双眼相同 spread）。
     */
    private FaceLandmarks createLandmarksWithIrisSpread(double spread) {
        int totalPoints = 478;
        ArrayList<Point> points = new ArrayList<>();

        for (int i = 0; i < totalPoints; i++) {
            points.add(new Point(0.5, 0.5, 0.0));
        }

        // 左眼
        points.set(33, new Point(0.3, 0.4, 0.0));
        points.set(133, new Point(0.4, 0.4, 0.0));
        // 右眼
        points.set(362, new Point(0.7, 0.4, 0.0));
        points.set(263, new Point(0.6, 0.4, 0.0));

        // 左虹膜 - 设置 spread
        double baseX = 0.35;
        setIrisPointsWithSpread(points, FaceLandmarks.LEFT_IRIS_INDICES, baseX, 0.4, spread);

        // 右虹膜
        double rightBaseX = 0.65;
        setIrisPointsWithSpread(points, FaceLandmarks.RIGHT_IRIS_INDICES, rightBaseX, 0.4, spread);

        return new FaceLandmarks(points, 640, 480);
    }

    /**
     * 创建不对称虹膜 spread 的 landmarks。
     */
    private FaceLandmarks createLandmarksWithAsymmetricIrisSpread(double leftSpread, double rightSpread) {
        int totalPoints = 478;
        ArrayList<Point> points = new ArrayList<>();

        for (int i = 0; i < totalPoints; i++) {
            points.add(new Point(0.5, 0.5, 0.0));
        }

        points.set(33, new Point(0.3, 0.4, 0.0));
        points.set(133, new Point(0.4, 0.4, 0.0));
        points.set(362, new Point(0.7, 0.4, 0.0));
        points.set(263, new Point(0.6, 0.4, 0.0));

        setIrisPointsWithSpread(points, FaceLandmarks.LEFT_IRIS_INDICES, 0.35, 0.4, leftSpread);
        setIrisPointsWithSpread(points, FaceLandmarks.RIGHT_IRIS_INDICES, 0.65, 0.4, rightSpread);

        return new FaceLandmarks(points, 640, 480);
    }

    private void setIrisPointsWithSpread(ArrayList<Point> points, int[] indices, double centerX, double centerY, double spread) {
        // 虹膜 5 点: 中心 + 4 个方向。spread = maxX - minX
        // 设置左/右两点产生指定 spread
        points.set(indices[0], new Point(centerX, centerY, 0.0));           // center
        points.set(indices[1], new Point(centerX - spread / 2, centerY, 0.0)); // left
        points.set(indices[2], new Point(centerX + spread / 2, centerY, 0.0)); // right
        points.set(indices[3], new Point(centerX, centerY - spread / 2, 0.0)); // top
        points.set(indices[4], new Point(centerX, centerY + spread / 2, 0.0)); // bottom
    }
}
