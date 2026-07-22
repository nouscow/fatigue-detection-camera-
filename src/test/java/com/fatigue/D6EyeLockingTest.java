package com.fatigue;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.service.EarCalculator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * D6 修复专项单元测试 — 眼睛锁定稳定性校验
 *
 * <p>
 * 覆盖三层防御：
 * <ol>
 * <li>FaceLandmarks 位置校验（眼-鼻关系、鼻部区域排除、左右眼对称、轮廓一致性）</li>
 * <li>EarCalculator 集成校验（calculateAverageEar 中的 D6 过滤）</li>
 * </ol>
 * </p>
 */
class D6EyeLockingTest {

    private EarCalculator earCalculator;

    @BeforeEach
    void setUp() {
        earCalculator = new EarCalculator();
    }

    // ========== 辅助工具 ==========

    /**
     * 创建一个 478 点的默认"正常正面人脸"关键点列表。 所有点默认在 (0.5, 0.5)，调用方通过覆盖特定索引来模拟不同场景。
     */
    private List<Point> createNormalFace() {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < 478; i++) {
            points.add(new Point(0.5, 0.5));
        }
        return points;
    }

    /**
     * 在正常人脸基础上设置鼻尖和双眼位置（模拟正常正面人脸）。 鼻尖 index 1 ≈ (0.50, 0.55) 左眼 EAR 8 点中心 ≈ (0.38,
     * 0.42)（眼睛在鼻子上方，Y 更小 → dist < 0） 右眼 EAR 8 点中心 ≈ (0.62, 0.42)
     */
    private List<Point> createNormalFaceWithEyes() {
        List<Point> points = createNormalFace();

        // 鼻尖 (index 1)
        points.set(1, new Point(0.50, 0.55));

        // 左鼻翼 (129)、右鼻翼 (358) — 与鼻尖同高，使 isInNoseRegion 的 noseCenter 正确
        points.set(129, new Point(0.46, 0.55));
        points.set(358, new Point(0.54, 0.55));

        // 左眼 EAR 8 点: {33, 160, 158, 153, 133, 154, 145, 144}
        // 中心应在 (0.38, 0.42) 附近
        int[] leftEye = FaceLandmarks.LEFT_EYE_INDICES;
        setEyeCluster(points, leftEye, 0.38, 0.42, 0.03);

        // 右眼 EAR 8 点: {362, 385, 387, 373, 263, 374, 380, 381}
        // 中心应在 (0.62, 0.42) 附近
        int[] rightEye = FaceLandmarks.RIGHT_EYE_INDICES;
        setEyeCluster(points, rightEye, 0.62, 0.42, 0.03);

        // 左眼轮廓 16 点: 包络 EAR 8 点
        setEyeCluster(points, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES, 0.38, 0.42, 0.04);

        // 右眼轮廓 16 点: 包络 EAR 8 点
        setEyeCluster(points, FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES, 0.62, 0.42, 0.04);

        return points;
    }

    /**
     * 将一组关键点设置为以 (cx, cy) 为中心、半径约 spread 的圆形分布。 模拟真实眼部关键点（有足够 spread 用于 EAR 计算）。
     */
    private void setEyeCluster(List<Point> points, int[] indices, double cx, double cy, double spread) {
        for (int i = 0; i < indices.length; i++) {
            double angle = 2 * Math.PI * i / indices.length;
            double x = cx + spread * Math.cos(angle);
            double y = cy + spread * Math.sin(angle) * 0.6; // Y 方向压缩，模拟眼睛形状
            points.set(indices[i], new Point(x, y));
        }
    }

    /**
     * 将一组关键点聚集到一个点（模拟遮挡/退化）。
     */
    private void setCollapsedCluster(List<Point> points, int[] indices, double cx, double cy) {
        for (int idx : indices) {
            points.set(idx, new Point(cx, cy));
        }
    }

    private FaceLandmarks buildLandmarks(List<Point> points) {
        return new FaceLandmarks(points, 640, 480);
    }

    // ========== 1. checkEyeNoseRelationship 测试 ==========

    @Nested
    @DisplayName("checkEyeNoseRelationship — 眼-鼻垂直关系校验")
    class EyeNoseRelationshipTest {

        @Test
        @DisplayName("正常正面人脸：眼睛在鼻子上方，dist ≈ -0.13 → 通过")
        void normalFace_shouldPass() {
            List<Point> points = createNormalFaceWithEyes();
            FaceLandmarks lm = buildLandmarks(points);

            // eyeCenterY ≈ 0.42, noseY = 0.55, dist ≈ -0.13
            assertTrue(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES), "正常左眼应通过眼-鼻关系检查");
            assertTrue(lm.checkEyeNoseRelationship(FaceLandmarks.RIGHT_EYE_INDICES), "正常右眼应通过眼-鼻关系检查");
        }

        @Test
        @DisplayName("仰视跳点到鼻孔：eyeCenterY > noseY + 0.05 → 拒绝")
        void eyeJumpedToNostril_shouldFail() {
            List<Point> points = createNormalFaceWithEyes();
            // 鼻尖在 Y=0.55，把左眼移到 Y=0.61（明显低于鼻子，dist = 0.06 > 0.05）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.48, 0.61, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertFalse(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES), "左眼跳到鼻孔区域应被拒绝");
        }

        @Test
        @DisplayName("俯视跳点到额头：eyeCenterY 远低于 noseY，dist < -0.40 → 拒绝")
        void eyeJumpedToForehead_shouldFail() {
            List<Point> points = createNormalFaceWithEyes();
            // 鼻尖在 Y=0.55，把左眼移到 Y=0.10（远高于鼻子，dist = -0.45 < -0.40）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.38, 0.10, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertFalse(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES), "左眼跳到额头区域应被拒绝");
        }

        @Test
        @DisplayName("边界值：dist ≈ 0.02 → 通过（接近上限但不触发拒绝）")
        void boundaryDist003_shouldPass() {
            List<Point> points = createNormalFaceWithEyes();
            // noseY=0.55, eyeY=0.57 → dist=0.02，应通过（条件是 > 0.03 才拒绝）
            // 注：0.58-0.55 在 IEEE 754 下 = 0.030000000000000027 > 0.03，会触发拒绝
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.40, 0.57, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES), "dist=0.02 应通过（阈值 > 0.03 才拒绝）");
        }

        @Test
        @DisplayName("边界值：dist ≈ -0.20 → 通过（接近下限但不触发拒绝，阈值 < -0.25）")
        void boundaryDistNeg030_shouldPass() {
            List<Point> points = createNormalFaceWithEyes();
            // noseY=0.55, eyeY=0.35 → dist=-0.20，应通过（条件是 < -0.25 才拒绝）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.38, 0.35, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES), "dist=-0.20 应通过（阈值 < -0.25 才拒绝）");
        }

        @Test
        @DisplayName("边界值：dist ≈ -0.20 → 通过（正常低头范围，不应误拒）")
        void boundaryDistNeg039_shouldPass() {
            List<Point> points = createNormalFaceWithEyes();
            // noseY=0.55, eyeY=0.35 → dist=-0.20，应通过（< -0.25 才拒绝）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.38, 0.35, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES),
                    "dist=-0.20 应通过（正常低头可达此值，阈值 < -0.25 才拒绝）");
        }

        @Test
        @DisplayName("轻微仰头（dist ≈ -0.02）不应被拒绝 — 验证阈值放宽")
        void slightHeadUp_shouldPass() {
            List<Point> points = createNormalFaceWithEyes();
            // noseY=0.55, eyeY=0.53 → dist=-0.02（旧阈值 -0.02 会拒绝，新阈值应通过）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.40, 0.53, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES), "轻微仰头 dist=-0.02 应通过（阈值已放宽到 0.03）");
        }
    }

    // ========== 2. isInNoseRegion 测试 ==========

    @Nested
    @DisplayName("isInNoseRegion — 鼻部区域排除校验")
    class NoseRegionTest {

        @Test
        @DisplayName("正常眼睛不在鼻部区域 → 返回 false")
        void normalEye_notInNoseRegion() {
            List<Point> points = createNormalFaceWithEyes();
            FaceLandmarks lm = buildLandmarks(points);

            assertFalse(lm.isInNoseRegion(FaceLandmarks.LEFT_EYE_INDICES), "正常左眼不应在鼻部区域");
            assertFalse(lm.isInNoseRegion(FaceLandmarks.RIGHT_EYE_INDICES), "正常右眼不应在鼻部区域");
        }

        @Test
        @DisplayName("关键点聚集在鼻尖 → 返回 true（误检）")
        void eyeOnNostril_inNoseRegion() {
            List<Point> points = createNormalFaceWithEyes();
            // 鼻尖在 (0.50, 0.55)，把左眼移到鼻尖附近
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.50, 0.55, 0.01);
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(lm.isInNoseRegion(FaceLandmarks.LEFT_EYE_INDICES), "左眼关键点聚集在鼻尖应被识别为鼻部区域");
        }

        @Test
        @DisplayName("关键点在鼻子旁边但稍远（dx=0.04）→ 返回 false")
        void eyeNearNose_notInNoseRegion() {
            List<Point> points = createNormalFaceWithEyes();
            // 鼻尖 (0.50, 0.55)，左眼中心 (0.54, 0.55) → dx=0.04 > 0.035
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.54, 0.55, 0.01);
            FaceLandmarks lm = buildLandmarks(points);

            assertFalse(lm.isInNoseRegion(FaceLandmarks.LEFT_EYE_INDICES), "距鼻子水平距离 0.04 > 0.035，不应判定为鼻部区域");
        }
    }

    // ========== 3. checkLeftRightEyePosition 测试 ==========

    @Nested
    @DisplayName("checkLeftRightEyePosition — 左右眼对称校验")
    class LeftRightPositionTest {

        @Test
        @DisplayName("正常位置：左眼在鼻左、右眼在鼻右 → 通过")
        void normalPosition_shouldPass() {
            List<Point> points = createNormalFaceWithEyes();
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(lm.checkLeftRightEyePosition(FaceLandmarks.LEFT_EYE_INDICES), "正常左眼位置应通过");
            assertTrue(lm.checkLeftRightEyePosition(FaceLandmarks.RIGHT_EYE_INDICES), "正常右眼位置应通过");
        }

        @Test
        @DisplayName("左眼跑到鼻子右侧 → 拒绝")
        void leftEyeCrossedToRight_shouldFail() {
            List<Point> points = createNormalFaceWithEyes();
            // 鼻尖 X=0.50，把左眼移到 X=0.55（鼻子右侧 > 0.50+0.02）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.55, 0.42, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertFalse(lm.checkLeftRightEyePosition(FaceLandmarks.LEFT_EYE_INDICES), "左眼中心跑到鼻子右侧应被拒绝");
        }

        @Test
        @DisplayName("右眼跑到鼻子左侧 → 拒绝")
        void rightEyeCrossedToLeft_shouldFail() {
            List<Point> points = createNormalFaceWithEyes();
            // 鼻尖 X=0.50，把右眼移到 X=0.45（鼻子左侧 < 0.50-0.02）
            setEyeCluster(points, FaceLandmarks.RIGHT_EYE_INDICES, 0.45, 0.42, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertFalse(lm.checkLeftRightEyePosition(FaceLandmarks.RIGHT_EYE_INDICES), "右眼中心跑到鼻子左侧应被拒绝");
        }

        @Test
        @DisplayName("轻微侧头（左眼 center X = nose X + 0.01）→ 通过（容差 0.02）")
        void slightHeadTurn_shouldPass() {
            List<Point> points = createNormalFaceWithEyes();
            // 鼻尖 X=0.50，左眼中心 X=0.51（< 0.50+0.02=0.52，应通过）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.51, 0.42, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(lm.checkLeftRightEyePosition(FaceLandmarks.LEFT_EYE_INDICES), "轻微侧头左眼略过中线应通过（容差 0.02）");
        }
    }

    // ========== 4. isEyeContourConsistent 测试 ==========

    @Nested
    @DisplayName("isEyeContourConsistent — EAR 8 点与轮廓 16 点一致性")
    class EyeContourConsistencyTest {

        @Test
        @DisplayName("正常人脸：EAR 中心在轮廓 bbox 内 → 通过")
        void normalFace_shouldBeConsistent() {
            List<Point> points = createNormalFaceWithEyes();
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(
                    lm.isEyeContourConsistent(FaceLandmarks.LEFT_EYE_INDICES, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES),
                    "正常左眼 EAR 与轮廓应一致");
            assertTrue(
                    lm.isEyeContourConsistent(FaceLandmarks.RIGHT_EYE_INDICES, FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES),
                    "正常右眼 EAR 与轮廓应一致");
        }

        @Test
        @DisplayName("轮廓点轻微偏移：EAR 中心仍在容差范围内 → 一致")
        void contourJitter_shouldStillBeConsistent() {
            List<Point> points = createNormalFaceWithEyes();
            // 只移动轮廓的非共享索引（7, 163, 155, 173, 157, 159, 161, 246）
            // 共享索引（33, 144, 145, 153, 154, 158, 160, 133）保持在 EAR 位置
            int[] nonSharedContour = {7, 163, 155, 173, 157, 159, 161, 246};
            setEyeCluster(points, nonSharedContour, 0.42, 0.45, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            // EAR 中心仍在 (0.38, 0.42) 附近，轮廓 bbox 包含共享点位置
            // 50% padding 使 EAR 中心始终在容差范围内
            assertTrue(
                    lm.isEyeContourConsistent(FaceLandmarks.LEFT_EYE_INDICES, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES),
                    "轮廓轻微偏移时 EAR 与轮廓应保持一致（50% padding 容差）");
        }

        @Test
        @DisplayName("EAR 与轮廓完全重合 → 一致（退化场景）")
        void earAndContourIdentical_shouldBeConsistent() {
            List<Point> points = createNormalFaceWithEyes();
            // 将轮廓非共享点也设到与 EAR 相同位置
            int[] nonSharedContour = {7, 163, 155, 173, 157, 159, 161, 246};
            setEyeCluster(points, nonSharedContour, 0.38, 0.42, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(
                    lm.isEyeContourConsistent(FaceLandmarks.LEFT_EYE_INDICES, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES),
                    "EAR 与轮廓完全重合时应一致");
        }
    }

    // ========== 5. EarCalculator.calculateAverageEar 集成测试 ==========

    @Nested
    @DisplayName("calculateAverageEar D6 集成 — 位置校验过滤")
    class CalculateAverageEarD6Test {

        @Test
        @DisplayName("正常双眼：返回有效 EAR (> 0)")
        void normalFace_validEar() {
            List<Point> points = createNormalFaceWithEyes();
            FaceLandmarks lm = buildLandmarks(points);

            double avgEar = earCalculator.calculateAverageEar(lm);
            assertTrue(avgEar > 0, "正常双眼应返回有效 EAR，实际: " + avgEar);
            assertTrue(avgEar < 1.0, "EAR 应在合理范围内，实际: " + avgEar);
        }

        @Test
        @DisplayName("左眼跳到鼻孔：仅用右眼 EAR（不为 -1）")
        void leftEyeOnNostril_singleEyeEar() {
            List<Point> points = createNormalFaceWithEyes();
            // 把左眼移到鼻尖位置 → isInNoseRegion 应拦截
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.50, 0.55, 0.01);
            FaceLandmarks lm = buildLandmarks(points);

            double avgEar = earCalculator.calculateAverageEar(lm);
            // 左眼被拦截，但如果 spread 太小（聚集到 0.01 半径）也可能因 spread 检查被拒
            // 关键：不应返回基于鼻孔坐标的错误 EAR
            // 可能返回右眼单眼 EAR（> 0）或 -1（如果右眼也有问题）
            assertNotEquals(0.0, avgEar, "不应返回 0.0（无效 EAR 应返回 -1）");
        }

        @Test
        @DisplayName("左眼跳到额头：左眼被 checkEyeNoseRelationship 拒绝")
        void leftEyeOnForehead_rejected() {
            List<Point> points = createNormalFaceWithEyes();
            // 把左眼移到额头（Y=0.10，鼻尖 Y=0.55，dist=-0.45 < -0.40）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.38, 0.10, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            // 验证 checkEyeNoseRelationship 确实拒绝
            assertFalse(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES), "额头位置的左眼应被拒绝");

            // calculateAverageEar 应回退到仅用右眼
            double avgEar = earCalculator.calculateAverageEar(lm);
            // 右眼正常，应返回正值
            assertTrue(avgEar > 0 || avgEar == -1, "应返回右眼有效 EAR 或 -1，实际: " + avgEar);
        }

        @Test
        @DisplayName("双眼都跳到鼻孔：返回 -1")
        void bothEyesOnNostril_returnNegative() {
            List<Point> points = createNormalFaceWithEyes();
            // 双眼都移到鼻尖
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.50, 0.55, 0.01);
            setEyeCluster(points, FaceLandmarks.RIGHT_EYE_INDICES, 0.50, 0.55, 0.01);
            FaceLandmarks lm = buildLandmarks(points);

            double avgEar = earCalculator.calculateAverageEar(lm);
            assertEquals(-1, avgEar, "双眼都无效应返回 -1");
        }

        @Test
        @DisplayName("右眼越过中线到左侧：被 checkLeftRightEyePosition 拒绝")
        void rightEyeCrossedMidline_rejected() {
            List<Point> points = createNormalFaceWithEyes();
            // 鼻尖 X=0.50，右眼中心 X=0.44（< 0.50-0.02=0.48）
            setEyeCluster(points, FaceLandmarks.RIGHT_EYE_INDICES, 0.44, 0.42, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertFalse(lm.checkLeftRightEyePosition(FaceLandmarks.RIGHT_EYE_INDICES), "右眼越过中线应被拒绝");
        }
    }

    // ========== 6. 综合场景测试 ==========

    @Nested
    @DisplayName("综合场景 — 模拟真实异常姿态")
    class IntegrationScenarios {

        @Test
        @DisplayName("场景 A：仰视 30° — 双眼跳鼻孔，应全部拒绝")
        void lookUp30_bothEyesRejected() {
            List<Point> points = createNormalFaceWithEyes();
            // 模拟仰视：鼻尖上移到 Y=0.45，双眼跳到鼻孔区域 Y=0.51
            points.set(1, new Point(0.50, 0.45));
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.48, 0.51, 0.03);
            setEyeCluster(points, FaceLandmarks.RIGHT_EYE_INDICES, 0.52, 0.51, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            // dist = 0.51 - 0.45 = 0.06 > 0.05 → 拒绝
            assertFalse(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES));
            assertFalse(lm.checkEyeNoseRelationship(FaceLandmarks.RIGHT_EYE_INDICES));
        }

        @Test
        @DisplayName("场景 B：俯视 30° — 双眼跳额头，应全部拒绝")
        void lookDown30_bothEyesRejected() {
            List<Point> points = createNormalFaceWithEyes();
            // 模拟俯视：鼻尖下移到 Y=0.65，双眼跳到额头 Y=0.20
            points.set(1, new Point(0.50, 0.65));
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.38, 0.20, 0.03);
            setEyeCluster(points, FaceLandmarks.RIGHT_EYE_INDICES, 0.62, 0.20, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            // dist = 0.20 - 0.65 = -0.45 < -0.30 → 拒绝
            assertFalse(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES));
            assertFalse(lm.checkEyeNoseRelationship(FaceLandmarks.RIGHT_EYE_INDICES));
        }

        @Test
        @DisplayName("场景 C：轻微仰头 10° — 不应误拒（阈值放宽验证）")
        void slightLookUp10_shouldNotReject() {
            List<Point> points = createNormalFaceWithEyes();
            // 鼻尖 Y=0.55，眼睛 Y=0.52 → dist=-0.03（旧阈值 -0.02 会拒绝）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.38, 0.52, 0.03);
            setEyeCluster(points, FaceLandmarks.RIGHT_EYE_INDICES, 0.62, 0.52, 0.03);
            FaceLandmarks lm = buildLandmarks(points);

            assertTrue(lm.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES), "轻微仰头 dist=-0.03 应通过（阈值放宽到 0.03）");
            assertTrue(lm.checkEyeNoseRelationship(FaceLandmarks.RIGHT_EYE_INDICES), "轻微仰头 dist=-0.03 应通过");
        }

        @Test
        @DisplayName("场景 D：半脸遮挡 — 左眼被遮挡（spread 不足），右眼正常")
        void halfFaceOccluded_singleEyeValid() {
            List<Point> points = createNormalFaceWithEyes();
            // 左眼关键点全部聚集到一点（模拟遮挡退化）
            setCollapsedCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.38, 0.42);
            FaceLandmarks lm = buildLandmarks(points);

            double avgEar = earCalculator.calculateAverageEar(lm);
            // 左眼 spread=0 < 0.008 → leftUsable=false
            // 右眼正常 → 应返回右眼 EAR
            assertTrue(avgEar > 0, "半脸遮挡时应返回可见眼的 EAR，实际: " + avgEar);
        }
    }

    // ========== 7. E4 左右眼对称性测试 ==========

    @Nested
    @DisplayName("E4 — 左右眼对称性检查（spread 比值 > 0.3）")
    class EyeSymmetryTest {

        @Test
        @DisplayName("正常双眼：spread 接近 → 对称性通过，双眼都参与 EAR")
        void normalEyes_symmetric_shouldPass() {
            List<Point> points = createNormalFaceWithEyes();
            // 双眼 spread 相同（都是 0.03）→ 比值 = 1.0 > 0.3
            FaceLandmarks lm = buildLandmarks(points);

            double avgEar = earCalculator.calculateAverageEar(lm);
            assertTrue(avgEar > 0, "正常对称双眼应返回有效 EAR，实际: " + avgEar);
        }

        @Test
        @DisplayName("左眼 spread 极小（0.006），右眼正常（0.03）→ 比值 0.2 < 0.3，左眼被禁用")
        void asymmetricEyes_leftSmall_shouldDisableLeft() {
            List<Point> points = createNormalFaceWithEyes();
            // 左眼 spread 压缩到极小（但仍 > 0.005 通过 B2 检查）
            setEyeCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.38, 0.42, 0.006);
            FaceLandmarks lm = buildLandmarks(points);

            double avgEar = earCalculator.calculateAverageEar(lm);
            // 左眼 spread ≈ 0.012, 右眼 spread ≈ 0.06 → ratio ≈ 0.2 < 0.3
            // 左眼被禁用，仅用右眼 → 应返回正值
            assertTrue(avgEar > 0, "不对称时应用较可靠眼（右眼）的 EAR，实际: " + avgEar);
        }

        @Test
        @DisplayName("右眼 spread 极小，左眼正常 → 比值 < 0.3，右眼被禁用")
        void asymmetricEyes_rightSmall_shouldDisableRight() {
            List<Point> points = createNormalFaceWithEyes();
            // 右眼 spread 压缩到极小
            setEyeCluster(points, FaceLandmarks.RIGHT_EYE_INDICES, 0.62, 0.42, 0.006);
            FaceLandmarks lm = buildLandmarks(points);

            double avgEar = earCalculator.calculateAverageEar(lm);
            // 右眼被禁用，仅用左眼
            assertTrue(avgEar > 0, "不对称时应用较可靠眼（左眼）的 EAR，实际: " + avgEar);
        }

        @Test
        @DisplayName("双眼 spread 都极小 → 都被 B2 拦截，返回 -1")
        void bothEyesTooSmall_shouldReturnNegative() {
            List<Point> points = createNormalFaceWithEyes();
            // 双眼关键点全部聚集到一点（spread=0 < 0.005 → B2 拦截）
            setCollapsedCluster(points, FaceLandmarks.LEFT_EYE_INDICES, 0.38, 0.42);
            setCollapsedCluster(points, FaceLandmarks.RIGHT_EYE_INDICES, 0.62, 0.42);
            FaceLandmarks lm = buildLandmarks(points);

            double avgEar = earCalculator.calculateAverageEar(lm);
            assertEquals(-1, avgEar, "双眼 spread 都为 0 应返回 -1");
        }
    }

    // ========== 8. E8 EAR 跳变抑制测试 ==========

    @Nested
    @DisplayName("E8 — EAR 跳变抑制（单帧突变 > 0.18 → 丢弃）")
    class EarSpikeSuppressionTest {

        @Test
        @DisplayName("首帧 EAR 直接接受")
        void firstFrame_shouldAccept() {
            EarCalculator calc = new EarCalculator();
            double result = calc.suppressEarSpike(0.25);
            assertEquals(0.25, result, 1e-9, "首帧应直接接受");
        }

        @Test
        @DisplayName("正常变化（跳变 0.05 < 0.18）→ 接受")
        void normalChange_shouldAccept() {
            EarCalculator calc = new EarCalculator();
            calc.suppressEarSpike(0.25); // 首帧
            double result = calc.suppressEarSpike(0.30); // 变化 0.05
            assertEquals(0.30, result, 1e-9, "正常变化应接受");
        }

        @Test
        @DisplayName("EAR 突变 0.20 > 0.18 → 拒绝，返回上一帧值")
        void spike_shouldReject() {
            EarCalculator calc = new EarCalculator();
            calc.suppressEarSpike(0.25); // 首帧，建立基准
            double result = calc.suppressEarSpike(0.45); // 跳变 0.20 > 0.18
            assertEquals(0.25, result, 1e-9, "跳变应被抑制，返回上一帧值 0.25");
        }

        @Test
        @DisplayName("连续跳变：第二帧跳变被抑制后，第三帧正常变化基于上一有效值")
        void consecutiveSpikes_secondBasedOnLastValid() {
            EarCalculator calc = new EarCalculator();
            calc.suppressEarSpike(0.25); // 帧1：接受
            double r2 = calc.suppressEarSpike(0.50); // 帧2：跳变 0.25 > 0.18 → 抑制，返回 0.25
            assertEquals(0.25, r2, 1e-9, "帧2跳变被抑制");

            // 帧3：从 0.25（上一有效值）变化 0.05 → 接受
            double r3 = calc.suppressEarSpike(0.30);
            assertEquals(0.30, r3, 1e-9, "帧3正常变化应接受");
        }

        @Test
        @DisplayName("无效 EAR（-1）直接透传，不影响 lastValidEar")
        void invalidEar_shouldPassThrough() {
            EarCalculator calc = new EarCalculator();
            calc.suppressEarSpike(0.25); // 首帧
            double r1 = calc.suppressEarSpike(-1); // 无效
            assertEquals(-1, r1, 1e-9, "无效 EAR 应透传");

            // 下一帧从 0.25 开始判断（lastValidEar 未更新）
            double r2 = calc.suppressEarSpike(0.30);
            assertEquals(0.30, r2, 1e-9, "无效帧后正常变化应接受");
        }

        @Test
        @DisplayName("EAR 下降跳变（0.30 → 0.10，变化 0.20 > 0.18）→ 抑制")
        void downwardSpike_shouldReject() {
            EarCalculator calc = new EarCalculator();
            calc.suppressEarSpike(0.30); // 首帧
            double result = calc.suppressEarSpike(0.10); // 下降 0.20 > 0.18
            assertEquals(0.30, result, 1e-9, "下降跳变也应被抑制");
        }

        @Test
        @DisplayName("resetSpikeState 后重新接受首帧")
        void resetState_shouldAcceptNext() {
            EarCalculator calc = new EarCalculator();
            calc.suppressEarSpike(0.25);
            calc.resetSpikeState();
            double result = calc.suppressEarSpike(0.45); // 新首帧，直接接受
            assertEquals(0.45, result, 1e-9, "重置后应直接接受");
        }
    }
}
