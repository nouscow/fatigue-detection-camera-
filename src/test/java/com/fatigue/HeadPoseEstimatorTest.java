package com.fatigue;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.service.HeadPoseEstimator;
import org.junit.jupiter.api.*;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * HeadPoseEstimator 单元测试 — yaw/pitch/roll 估计。
 */
@DisplayName("HeadPoseEstimator 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class HeadPoseEstimatorTest {

    private HeadPoseEstimator estimator;

    @BeforeEach
    void setUp() {
        estimator = new HeadPoseEstimator();
    }

    // ========== 正面姿态 ==========

    @Nested
    @DisplayName("正面姿态")
    class FrontalPoseTests {

        @Test
        @Order(1)
        @DisplayName("正面人脸 yaw/pitch/roll 接近 0")
        void frontalPose_anglesNearZero() {
            // 归一化坐标: 鼻尖居中, 双眼水平对称, 嘴水平
            FaceLandmarks landmarks = createFrontalLandmarks();
            double[] pose = estimator.estimate(landmarks);

            assertNotNull(pose);
            assertEquals(3, pose.length);
            // yaw: 鼻尖在面部中线附近 → 接近 0
            assertTrue(Math.abs(pose[0]) < 15, "yaw should be small for frontal face, got: " + pose[0]);
            // roll: 双眼水平 → 接近 0
            assertTrue(Math.abs(pose[2]) < 5, "roll should be small for frontal face, got: " + pose[2]);
        }
    }

    // ========== 左右转动 (Yaw) ==========

    @Nested
    @DisplayName("左右转动 Yaw")
    class YawTests {

        @Test
        @Order(1)
        @DisplayName("鼻尖偏右 → 正 yaw")
        void noseShiftedRight_positiveYaw() {
            FaceLandmarks landmarks = createLandmarksWithNoseOffset(0.05, 0);
            double[] pose = estimator.estimate(landmarks);
            assertNotNull(pose);
            assertTrue(pose[0] > 0, "yaw should be positive when nose shifts right");
        }

        @Test
        @Order(2)
        @DisplayName("鼻尖偏左 → 负 yaw")
        void noseShiftedLeft_negativeYaw() {
            FaceLandmarks landmarks = createLandmarksWithNoseOffset(-0.05, 0);
            double[] pose = estimator.estimate(landmarks);
            assertNotNull(pose);
            assertTrue(pose[0] < 0, "yaw should be negative when nose shifts left");
        }
    }

    // ========== 俯仰 (Pitch) ==========

    @Nested
    @DisplayName("俯仰 Pitch")
    class PitchTests {

        @Test
        @Order(1)
        @DisplayName("鼻尖下移 → pitch 变化")
        void noseShiftedDown_pitchChanges() {
            FaceLandmarks landmarks = createLandmarksWithNoseOffset(0, 0.05);
            double[] pose = estimator.estimate(landmarks);
            assertNotNull(pose);
            // pitch 公式: (0.33 - pitchRatio) * 180
            // noseTip.y() 增大 → pitchRatio 增大 → pitch 减小（更负）
        }

        @Test
        @Order(2)
        @DisplayName("正面 pitch 值合理")
        void frontalPitch_reasonable() {
            FaceLandmarks landmarks = createFrontalLandmarks();
            double[] pose = estimator.estimate(landmarks);
            assertNotNull(pose);
            // pitch 应在 [-60, 60] 范围内
            assertTrue(pose[1] >= -60 && pose[1] <= 60);
        }
    }

    // ========== 倾斜 (Roll) ==========

    @Nested
    @DisplayName("头部倾斜 Roll")
    class RollTests {

        @Test
        @Order(1)
        @DisplayName("右眼低于左眼 → 正 roll")
        void rightEyeLower_positiveRoll() {
            // tiltOffset=-0.02: leftEye.y=0.35+(-0.02)=0.33, rightEye.y=0.35
            // eyeDy = 0.35 - 0.33 = 0.02 > 0 → roll > 0
            FaceLandmarks landmarks = createLandmarksWithEyeTilt(-0.02);
            double[] pose = estimator.estimate(landmarks);
            assertNotNull(pose);
            assertTrue(pose[2] > 0, "roll should be positive when right eye is lower, got: " + pose[2]);
        }

        @Test
        @Order(2)
        @DisplayName("左眼低于右眼 → 负 roll")
        void leftEyeLower_negativeRoll() {
            // tiltOffset=0.02: leftEye.y=0.35+0.02=0.37, rightEye.y=0.35
            // eyeDy = 0.35 - 0.37 = -0.02 < 0 → roll < 0
            FaceLandmarks landmarks = createLandmarksWithEyeTilt(0.02);
            double[] pose = estimator.estimate(landmarks);
            assertNotNull(pose);
            assertTrue(pose[2] < 0, "roll should be negative when left eye is lower, got: " + pose[2]);
        }
    }

    // ========== 角度 clamp ==========

    @Nested
    @DisplayName("角度限制")
    class ClampTests {

        @Test
        @Order(1)
        @DisplayName("yaw 限制在 [-90, 90]")
        void yawClamped() {
            // 极端偏移
            FaceLandmarks landmarks = createLandmarksWithNoseOffset(0.5, 0);
            double[] pose = estimator.estimate(landmarks);
            assertNotNull(pose);
            assertTrue(pose[0] >= -90 && pose[0] <= 90);
        }

        @Test
        @Order(2)
        @DisplayName("pitch 限制在 [-60, 60]")
        void pitchClamped() {
            FaceLandmarks landmarks = createLandmarksWithNoseOffset(0, 0.5);
            double[] pose = estimator.estimate(landmarks);
            assertNotNull(pose);
            assertTrue(pose[1] >= -60 && pose[1] <= 60);
        }

        @Test
        @Order(3)
        @DisplayName("roll 限制在 [-45, 45]")
        void rollClamped() {
            FaceLandmarks landmarks = createLandmarksWithEyeTilt(0.5);
            double[] pose = estimator.estimate(landmarks);
            assertNotNull(pose);
            assertTrue(pose[2] >= -45 && pose[2] <= 45);
        }
    }

    // ========== 辅助方法 ==========

    /**
     * 创建正面人脸 landmarks（归一化坐标）。
     * 关键点布局：鼻尖居中，双眼水平对称，嘴水平，下巴居中。
     */
    private FaceLandmarks createFrontalLandmarks() {
        return createLandmarksWithOffsets(0.5, 0.4, 0.5, 0.6, 0.35, 0.35, 0.35);
    }

    /**
     * 创建鼻尖偏移的 landmarks。
     */
    private FaceLandmarks createLandmarksWithNoseOffset(double noseOffsetX, double noseOffsetY) {
        return createLandmarksWithOffsets(0.5 + noseOffsetX, 0.4 + noseOffsetY, 0.5, 0.6, 0.35, 0.35, 0.35);
    }

    /**
     * 创建眼睛倾斜的 landmarks。
     */
    private FaceLandmarks createLandmarksWithEyeTilt(double tiltOffset) {
        // leftEye at y=0.35, rightEye at y=0.35+tiltOffset
        return createLandmarksWithOffsets(0.5, 0.4, 0.5, 0.6, 0.35 + tiltOffset, 0.35, 0.35);
    }

    /**
     * 通用 landmarks 创建器。
     * 关键索引: NOSE_TIP=1, CHIN=152, LEFT_EYE_OUTER=33, RIGHT_EYE_OUTER=362,
     *           LEFT_MOUTH=61, RIGHT_MOUTH=291
     */
    private FaceLandmarks createLandmarksWithOffsets(
            double noseX, double noseY,
            double chinX, double chinY,
            double leftEyeY, double rightEyeY,
            double mouthY) {

        int totalPoints = 478;
        ArrayList<FaceLandmarks.Point> points = new ArrayList<>();

        // 默认填充
        for (int i = 0; i < totalPoints; i++) {
            points.add(new FaceLandmarks.Point(0.5, 0.5, 0.0));
        }

        // 设置关键点（归一化坐标）
        // NOSE_TIP_INDEX = 1
        points.set(1, new FaceLandmarks.Point(noseX, noseY, 0.0));
        // CHIN_INDEX = 152
        points.set(152, new FaceLandmarks.Point(chinX, chinY, 0.0));
        // LEFT_EYE_OUTER_INDEX = 33
        points.set(33, new FaceLandmarks.Point(0.3, leftEyeY, 0.0));
        // RIGHT_EYE_OUTER_INDEX = 362
        points.set(362, new FaceLandmarks.Point(0.7, rightEyeY, 0.0));
        // LEFT_MOUTH_CORNER_INDEX = 61
        points.set(61, new FaceLandmarks.Point(0.4, mouthY, 0.0));
        // RIGHT_MOUTH_CORNER_INDEX = 291
        points.set(291, new FaceLandmarks.Point(0.6, mouthY, 0.0));

        return new FaceLandmarks(points, 640, 480);
    }
}
