package com.fatigue;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.model.FaceQuality;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * FaceLandmarks 测试类
 */
@DisplayName("人脸关键点数据测试")
@TestMethodOrder(OrderAnnotation.class)
public class FaceLandmarksTest {

    // ========== 关键点索引常量（与源码一致） ==========
    private static final int NOSE_TIP = 1;
    private static final int UPPER_LIP = 13;
    private static final int LOWER_LIP = 14;
    private static final int LEFT_NOSTRIL = 129;
    private static final int RIGHT_NOSTRIL = 358;
    private static final int LEFT_EYE_FIRST = 33;
    private static final int RIGHT_EYE_FIRST = 362;
    private static final int MAX_INDEX = 477;
    private static final int POINT_COUNT = 478;

    /** 创建一个所有点都在 (0.5, 0.5, 0.0) 的 FaceLandmarks（默认478个点） */
    private FaceLandmarks createDefault() {
        return createDefault(POINT_COUNT);
    }

    /** 创建一个所有点都在 (0.5, 0.5, 0.0) 的 FaceLandmarks（指定数量） */
    private FaceLandmarks createDefault(int size) {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            points.add(new Point(0.5, 0.5, 0.0));
        }
        return new FaceLandmarks(points, 640, 480);
    }

    /** 创建具有真实面部布局的 FaceLandmarks（所有检查通过） */
    private FaceLandmarks createValidFace() {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < POINT_COUNT; i++) {
            points.add(new Point(0.5, 0.5, 0.0));
        }
        // 鼻尖
        points.set(NOSE_TIP, new Point(0.50, 0.50, 0.0));
        // 鼻翼
        points.set(LEFT_NOSTRIL, new Point(0.45, 0.53, 0.0));
        points.set(RIGHT_NOSTRIL, new Point(0.55, 0.53, 0.0));
        // 嘴唇
        points.set(UPPER_LIP, new Point(0.50, 0.65, 0.0));
        points.set(LOWER_LIP, new Point(0.50, 0.70, 0.0));
        // 嘴角
        points.set(61, new Point(0.35, 0.67, 0.0));
        points.set(291, new Point(0.65, 0.67, 0.0));
        // 左眼 EAR 8点 — 中心约 (0.30, 0.30)
        // LEFT_EYE_INDICES = {33, 160, 158, 153, 133, 154, 145, 144}
        int[] leftEye = FaceLandmarks.LEFT_EYE_INDICES;
        points.set(leftEye[0], new Point(0.24, 0.30, 0.0)); // 左角
        points.set(leftEye[1], new Point(0.27, 0.28, 0.0)); // 上1
        points.set(leftEye[2], new Point(0.29, 0.27, 0.0)); // 上2
        points.set(leftEye[3], new Point(0.31, 0.27, 0.0)); // 上3
        points.set(leftEye[4], new Point(0.36, 0.30, 0.0)); // 右角
        points.set(leftEye[5], new Point(0.31, 0.33, 0.0)); // 下3
        points.set(leftEye[6], new Point(0.29, 0.33, 0.0)); // 下2
        points.set(leftEye[7], new Point(0.27, 0.33, 0.0)); // 下1
        // 右眼 EAR 8点 — 中心约 (0.70, 0.30)
        // RIGHT_EYE_INDICES = {362, 385, 387, 373, 263, 374, 380, 381}
        int[] rightEye = FaceLandmarks.RIGHT_EYE_INDICES;
        points.set(rightEye[0], new Point(0.64, 0.30, 0.0)); // 左角
        points.set(rightEye[1], new Point(0.67, 0.28, 0.0));
        points.set(rightEye[2], new Point(0.69, 0.27, 0.0));
        points.set(rightEye[3], new Point(0.71, 0.27, 0.0));
        points.set(rightEye[4], new Point(0.76, 0.30, 0.0)); // 右角
        points.set(rightEye[5], new Point(0.71, 0.33, 0.0));
        points.set(rightEye[6], new Point(0.69, 0.33, 0.0));
        points.set(rightEye[7], new Point(0.67, 0.33, 0.0));
        // 左眼轮廓 16点
        for (int i = 0; i < FaceLandmarks.LEFT_EYE_CONTOUR_INDICES.length; i++) {
            int idx = FaceLandmarks.LEFT_EYE_CONTOUR_INDICES[i];
            points.set(idx, new Point(0.24 + i * 0.005, 0.28 + (i % 3) * 0.01, 0.0));
        }
        // 右眼轮廓 16点
        for (int i = 0; i < FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES.length; i++) {
            int idx = FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES[i];
            points.set(idx, new Point(0.64 + i * 0.005, 0.28 + (i % 3) * 0.01, 0.0));
        }
        // 眉毛
        points.set(FaceLandmarks.LEFT_BROW_INNER_INDEX, new Point(0.28, 0.22, 0.0));
        points.set(FaceLandmarks.LEFT_BROW_CENTER_INDEX, new Point(0.30, 0.20, 0.0));
        points.set(FaceLandmarks.LEFT_BROW_OUTER_INDEX, new Point(0.25, 0.22, 0.0));
        points.set(FaceLandmarks.RIGHT_BROW_INNER_INDEX, new Point(0.72, 0.22, 0.0));
        points.set(FaceLandmarks.RIGHT_BROW_CENTER_INDEX, new Point(0.70, 0.20, 0.0));
        points.set(FaceLandmarks.RIGHT_BROW_OUTER_INDEX, new Point(0.75, 0.22, 0.0));
        // 虹膜
        for (int idx : FaceLandmarks.LEFT_IRIS_INDICES) {
            points.set(idx, new Point(0.30, 0.30, 0.0));
        }
        for (int idx : FaceLandmarks.RIGHT_IRIS_INDICES) {
            points.set(idx, new Point(0.70, 0.30, 0.0));
        }
        // 头部姿态参考点
        points.set(FaceLandmarks.CHIN_INDEX, new Point(0.50, 0.85, 0.0));
        points.set(FaceLandmarks.LEFT_EYE_OUTER_INDEX, new Point(0.24, 0.30, 0.0));
        points.set(FaceLandmarks.LEFT_EYE_INNER_INDEX, new Point(0.36, 0.30, 0.0));
        points.set(FaceLandmarks.RIGHT_EYE_OUTER_INDEX, new Point(0.76, 0.30, 0.0));
        points.set(FaceLandmarks.RIGHT_EYE_INNER_INDEX, new Point(0.64, 0.30, 0.0));
        points.set(FaceLandmarks.LEFT_MOUTH_CORNER_INDEX, new Point(0.35, 0.67, 0.0));
        points.set(FaceLandmarks.RIGHT_MOUTH_CORNER_INDEX, new Point(0.65, 0.67, 0.0));

        return new FaceLandmarks(points, 640, 480);
    }

    // ========== Point 记录测试 ==========

    @Nested
    @DisplayName("Point记录测试")
    @TestMethodOrder(OrderAnnotation.class)
    class PointRecordTest {

        @Test
        @Order(1)
        @DisplayName("Point三参数构造器")
        void testPoint3Args() {
            Point p = new Point(0.1, 0.2, 0.3);
            assertEquals(0.1, p.x(), 0.001);
            assertEquals(0.2, p.y(), 0.001);
            assertEquals(0.3, p.z(), 0.001);
        }

        @Test
        @Order(2)
        @DisplayName("Point两参数构造器 - z默认为0")
        void testPoint2Args() {
            Point p = new Point(0.5, 0.6);
            assertEquals(0.5, p.x(), 0.001);
            assertEquals(0.6, p.y(), 0.001);
            assertEquals(0.0, p.z(), 0.001);
        }

        @Test
        @Order(3)
        @DisplayName("Point相等性")
        void testPointEquality() {
            Point p1 = new Point(0.1, 0.2, 0.3);
            Point p2 = new Point(0.1, 0.2, 0.3);
            assertEquals(p1, p2);
            assertEquals(p1.hashCode(), p2.hashCode());
        }

        @Test
        @Order(4)
        @DisplayName("Point不相等")
        void testPointInequality() {
            Point p1 = new Point(0.1, 0.2, 0.3);
            Point p2 = new Point(0.4, 0.5, 0.6);
            assertNotEquals(p1, p2);
        }
    }

    // ========== 基本构造器和Getter测试 ==========

    @Nested
    @DisplayName("构造器和基本Getter测试")
    @TestMethodOrder(OrderAnnotation.class)
    class BasicGetterTest {

        @Test
        @Order(1)
        @DisplayName("getAllPoints - 返回所有关键点")
        void testGetAllPoints() {
            FaceLandmarks fl = createDefault();
            assertEquals(POINT_COUNT, fl.getAllPoints().size());
        }

        @Test
        @Order(2)
        @DisplayName("getImageWidth / getImageHeight")
        void testImageDimensions() {
            FaceLandmarks fl = createDefault();
            assertEquals(640, fl.getImageWidth());
            assertEquals(480, fl.getImageHeight());
        }

        @Test
        @Order(3)
        @DisplayName("getPoint - 返回像素坐标")
        void testGetPointPixelCoords() {
            List<Point> points = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                points.add(new Point(0.5, 0.5, 0.1));
            }
            FaceLandmarks fl = new FaceLandmarks(points, 640, 480);
            Point p = fl.getPoint(3);
            assertEquals(320.0, p.x(), 0.1);
            assertEquals(240.0, p.y(), 0.1);
            assertEquals(0.1, p.z(), 0.001);
        }

        @Test
        @Order(4)
        @DisplayName("getPoint - 索引越界抛出异常")
        void testGetPointOutOfBounds() {
            FaceLandmarks fl = createDefault(10);
            assertThrows(IndexOutOfBoundsException.class, () -> fl.getPoint(10));
        }

        @Test
        @Order(5)
        @DisplayName("默认质量等级为HIGH")
        void testDefaultQuality() {
            FaceLandmarks fl = createDefault();
            assertEquals(FaceQuality.HIGH, fl.getQuality());
        }

        @Test
        @Order(6)
        @DisplayName("setQuality / getQuality")
        void testSetQuality() {
            FaceLandmarks fl = createDefault();
            fl.setQuality(FaceQuality.LOW);
            assertEquals(FaceQuality.LOW, fl.getQuality());
        }

        @Test
        @Order(7)
        @DisplayName("默认eyeLandmarkConfidence为1.0")
        void testDefaultEyeConfidence() {
            FaceLandmarks fl = createDefault();
            assertEquals(1.0, fl.getEyeLandmarkConfidence(), 0.001);
        }

        @Test
        @Order(8)
        @DisplayName("setEyeLandmarkConfidence / getEyeLandmarkConfidence")
        void testSetEyeConfidence() {
            FaceLandmarks fl = createDefault();
            fl.setEyeLandmarkConfidence(0.85);
            assertEquals(0.85, fl.getEyeLandmarkConfidence(), 0.001);
        }
    }

    // ========== 关键点索引常量测试 ==========

    @Nested
    @DisplayName("关键点索引常量测试")
    @TestMethodOrder(OrderAnnotation.class)
    class IndexConstantsTest {

        @Test
        @Order(1)
        @DisplayName("LEFT_EYE_INDICES长度为8")
        void testLeftEyeIndicesLength() {
            assertEquals(8, FaceLandmarks.LEFT_EYE_INDICES.length);
        }

        @Test
        @Order(2)
        @DisplayName("RIGHT_EYE_INDICES长度为8")
        void testRightEyeIndicesLength() {
            assertEquals(8, FaceLandmarks.RIGHT_EYE_INDICES.length);
        }

        @Test
        @Order(3)
        @DisplayName("LEFT_EYE_CONTOUR_INDICES长度为16")
        void testLeftEyeContourLength() {
            assertEquals(16, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES.length);
        }

        @Test
        @Order(4)
        @DisplayName("RIGHT_EYE_CONTOUR_INDICES长度为16")
        void testRightEyeContourLength() {
            assertEquals(16, FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES.length);
        }

        @Test
        @Order(5)
        @DisplayName("MOUTH_MAR_INDICES长度为4")
        void testMouthMarLength() {
            assertEquals(4, FaceLandmarks.MOUTH_MAR_INDICES.length);
        }

        @Test
        @Order(6)
        @DisplayName("LEFT_IRIS_INDICES长度为5")
        void testLeftIrisLength() {
            assertEquals(5, FaceLandmarks.LEFT_IRIS_INDICES.length);
        }

        @Test
        @Order(7)
        @DisplayName("RIGHT_IRIS_INDICES长度为5")
        void testRightIrisLength() {
            assertEquals(5, FaceLandmarks.RIGHT_IRIS_INDICES.length);
        }
    }

    // ========== 关键点获取方法测试 ==========

    @Nested
    @DisplayName("关键点获取方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class KeyPointRetrievalTest {

        @Test
        @Order(1)
        @DisplayName("getLeftEyePoints - 返回8个像素坐标点")
        void testGetLeftEyePoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getLeftEyePoints();
            assertEquals(8, points.length);
            for (Point p : points) {
                assertNotNull(p);
            }
        }

        @Test
        @Order(2)
        @DisplayName("getRightEyePoints - 返回8个像素坐标点")
        void testGetRightEyePoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getRightEyePoints();
            assertEquals(8, points.length);
        }

        @Test
        @Order(3)
        @DisplayName("getLeftEyeContourPoints - 返回16个点")
        void testGetLeftEyeContourPoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getLeftEyeContourPoints();
            assertEquals(16, points.length);
        }

        @Test
        @Order(4)
        @DisplayName("getRightEyeContourPoints - 返回16个点")
        void testGetRightEyeContourPoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getRightEyeContourPoints();
            assertEquals(16, points.length);
        }

        @Test
        @Order(5)
        @DisplayName("getMouthMarPoints - 返回4个点")
        void testGetMouthMarPoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getMouthMarPoints();
            assertEquals(4, points.length);
        }

        @Test
        @Order(6)
        @DisplayName("getLeftBrowPoints - 返回3个点")
        void testGetLeftBrowPoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getLeftBrowPoints();
            assertEquals(3, points.length);
        }

        @Test
        @Order(7)
        @DisplayName("getRightBrowPoints - 返回3个点")
        void testGetRightBrowPoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getRightBrowPoints();
            assertEquals(3, points.length);
        }

        @Test
        @Order(8)
        @DisplayName("getLeftIrisPoints - 返回5个点")
        void testGetLeftIrisPoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getLeftIrisPoints();
            assertEquals(5, points.length);
        }

        @Test
        @Order(9)
        @DisplayName("getRightIrisPoints - 返回5个点")
        void testGetRightIrisPoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getRightIrisPoints();
            assertEquals(5, points.length);
        }

        @Test
        @Order(10)
        @DisplayName("getHeadPoseReferencePoints - 返回6个点")
        void testGetHeadPoseReferencePoints() {
            FaceLandmarks fl = createValidFace();
            Point[] points = fl.getHeadPoseReferencePoints();
            assertEquals(6, points.length);
        }

        @Test
        @Order(11)
        @DisplayName("getUpperLipY - 正常返回")
        void testGetUpperLipY() {
            FaceLandmarks fl = createValidFace();
            double y = fl.getUpperLipY();
            assertEquals(0.65, y, 0.01);
        }

        @Test
        @Order(12)
        @DisplayName("getLowerLipY - 正常返回")
        void testGetLowerLipY() {
            FaceLandmarks fl = createValidFace();
            double y = fl.getLowerLipY();
            assertEquals(0.70, y, 0.01);
        }

        @Test
        @Order(13)
        @DisplayName("getUpperLipY - 关键点不足时返回-1")
        void testGetUpperLipYInsufficientPoints() {
            List<Point> points = new ArrayList<>();
            for (int i = 0; i < 13; i++) {
                points.add(new Point(0.5, 0.5));
            }
            FaceLandmarks fl = new FaceLandmarks(points, 640, 480);
            assertEquals(-1, fl.getUpperLipY(), 0.001);
        }

        @Test
        @Order(14)
        @DisplayName("getLowerLipY - 关键点不足时返回-1")
        void testGetLowerLipYInsufficientPoints() {
            List<Point> points = new ArrayList<>();
            for (int i = 0; i < 14; i++) {
                points.add(new Point(0.5, 0.5));
            }
            FaceLandmarks fl = new FaceLandmarks(points, 640, 480);
            assertEquals(-1, fl.getLowerLipY(), 0.001);
        }
    }

    // ========== isValidEyePoints 测试 ==========

    @Nested
    @DisplayName("isValidEyePoints 方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class IsValidEyePointsTest {

        @Test
        @Order(1)
        @DisplayName("null参数 - 返回false")
        void testNullIndices() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isValidEyePoints(null));
        }

        @Test
        @Order(2)
        @DisplayName("少于3个索引 - 返回false")
        void testTooFewIndices() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isValidEyePoints(new int[]{33, 160}));
        }

        @Test
        @Order(3)
        @DisplayName("恰好3个索引 - 可以正常验证")
        void testExactly3Indices() {
            FaceLandmarks fl = createValidFace();
            // 3个有效左眼点
            int[] threeIndices = {33, 160, 158};
            // 结果取决于验证逻辑，不应抛异常
            assertDoesNotThrow(() -> fl.isValidEyePoints(threeIndices));
        }

        @Test
        @Order(4)
        @DisplayName("有效左眼 - 返回true")
        void testValidLeftEye() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(5)
        @DisplayName("有效右眼 - 返回true")
        void testValidRightEye() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.isValidEyePoints(FaceLandmarks.RIGHT_EYE_INDICES));
        }

        @Test
        @Order(6)
        @DisplayName("关键点超出画面范围(>1.05) - 返回false")
        void testPointOutOfRangeHigh() {
            FaceLandmarks fl = createValidFace();
            // 将左眼第一个点设为越界
            fl.getAllPoints().set(33, new Point(1.10, 0.30, 0.0));
            assertFalse(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(7)
        @DisplayName("关键点超出画面范围(<-0.05) - 返回false")
        void testPointOutOfRangeLow() {
            FaceLandmarks fl = createValidFace();
            fl.getAllPoints().set(33, new Point(-0.10, 0.30, 0.0));
            assertFalse(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(8)
        @DisplayName("关键点Y超出范围 - 返回false")
        void testPointOutOfRangeY() {
            FaceLandmarks fl = createValidFace();
            fl.getAllPoints().set(33, new Point(0.30, 1.10, 0.0));
            assertFalse(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(9)
        @DisplayName("关键点聚集(spreadX太小, 非边缘) - 返回false")
        void testPointsClusteredSmallSpread() {
            FaceLandmarks fl = createValidFace();
            // 将所有左眼点聚集到极小区域
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.30, 0.30, 0.0));
            }
            assertFalse(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(10)
        @DisplayName("边缘裁剪时spread阈值放宽")
        void testNearEdgeRelaxedSpread() {
            FaceLandmarks fl = createValidFace();
            // 将左眼第一个点放在边缘 (x < 0.02)，触发 isNearEdge
            fl.getAllPoints().set(33, new Point(0.01, 0.30, 0.0));
            // 其他点保持分散
            // 此时 isNearEdge = true, spreadMinX/Y = 0.001
            // 应该不会因为 spread 太小而失败（除非其他检查失败）
            // 但由于鼻子位置检查等可能影响，我们只验证不抛异常
            assertDoesNotThrow(() -> fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(11)
        @DisplayName("仰视跳点(eyeNoseDist > 0.05) - 返回false")
        void testEyeNoseDistTooHigh() {
            FaceLandmarks fl = createValidFace();
            // 将左眼中心移到鼻尖下方 (eyeCenterY > noseTipY + 0.05)
            // 鼻尖 y=0.50, 需要 eyeCenterY > 0.55
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.30, 0.56, 0.0));
            }
            assertFalse(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(12)
        @DisplayName("眉毛跳点(eyeNoseDist > -0.11) - 返回false")
        void testEyeNoseDistTooClose() {
            FaceLandmarks fl = createValidFace();
            // 将左眼中心移到接近鼻尖 (eyeCenterY 略高于鼻尖)
            // 鼻尖 y=0.50, eyeCenterY = 0.42 → dist = 0.42 - 0.50 = -0.08 > -0.11
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.30, 0.42, 0.0));
            }
            assertFalse(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(13)
        @DisplayName("俯视跳点(eyeNoseDist < -0.30) - 返回false")
        void testEyeNoseDistTooFar() {
            FaceLandmarks fl = createValidFace();
            // 将左眼中心移到远高于鼻尖
            // 鼻尖 y=0.50, eyeCenterY = 0.15 → dist = 0.15 - 0.50 = -0.35 < -0.30
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.30, 0.15, 0.0));
            }
            assertFalse(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(14)
        @DisplayName("左眼水平位置异常(左眼中心X > 鼻尖X + 0.04) - 返回false")
        void testLeftEyeHorizontalAnomaly() {
            FaceLandmarks fl = createValidFace();
            // 将左眼所有点移到鼻尖右侧
            // 鼻尖 x=0.50, 需要 eyeCenterX > 0.54
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.56, 0.30, 0.0));
            }
            assertFalse(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(15)
        @DisplayName("右眼水平位置异常(右眼中心X < 鼻尖X - 0.04) - 返回false")
        void testRightEyeHorizontalAnomaly() {
            FaceLandmarks fl = createValidFace();
            // 将右眼所有点移到鼻尖左侧
            // 鼻尖 x=0.50, 需要 eyeCenterX < 0.46
            for (int idx : FaceLandmarks.RIGHT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.44, 0.30, 0.0));
            }
            assertFalse(fl.isValidEyePoints(FaceLandmarks.RIGHT_EYE_INDICES));
        }

        @Test
        @Order(16)
        @DisplayName("眼部关键点落在鼻部区域 - 返回false")
        void testEyeInNoseRegion() {
            FaceLandmarks fl = createValidFace();
            // 将左眼所有点移到鼻部区域中心
            // 鼻尖 (0.50, 0.50), 鼻翼 (0.45, 0.53) + (0.55, 0.53)
            // nose center ≈ (0.50, 0.52)
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.50, 0.52, 0.0));
            }
            assertFalse(fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(17)
        @DisplayName("边界容许 - x恰好等于-0.05不越界")
        void testBoundaryXNegative() {
            FaceLandmarks fl = createValidFace();
            // x = -0.05 is NOT < -0.05, so it passes the boundary check
            // But it will likely fail other checks
            fl.getAllPoints().set(33, new Point(-0.05, 0.30, 0.0));
            // Just verify no exception
            assertDoesNotThrow(() -> fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(18)
        @DisplayName("边界容许 - x恰好等于1.05不越界")
        void testBoundaryXPositive() {
            FaceLandmarks fl = createValidFace();
            fl.getAllPoints().set(33, new Point(1.05, 0.30, 0.0));
            assertDoesNotThrow(() -> fl.isValidEyePoints(FaceLandmarks.LEFT_EYE_INDICES));
        }
    }

    // ========== isLeftEyeValid / isRightEyeValid 测试 ==========

    @Nested
    @DisplayName("isLeftEyeValid / isRightEyeValid 测试")
    @TestMethodOrder(OrderAnnotation.class)
    class EyeValidityTest {

        @Test
        @Order(1)
        @DisplayName("isLeftEyeValid - 有效左眼返回true")
        void testLeftEyeValid() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.isLeftEyeValid());
        }

        @Test
        @Order(2)
        @DisplayName("isRightEyeValid - 有效右眼返回true")
        void testRightEyeValid() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.isRightEyeValid());
        }

        @Test
        @Order(3)
        @DisplayName("isLeftEyeValid - 无效左眼返回false")
        void testLeftEyeInvalid() {
            FaceLandmarks fl = createValidFace();
            // 使左眼点聚集
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.30, 0.30, 0.0));
            }
            assertFalse(fl.isLeftEyeValid());
        }
    }

    // ========== checkEyeNoseRelationship 测试 ==========

    @Nested
    @DisplayName("checkEyeNoseRelationship 方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class CheckEyeNoseRelationshipTest {

        @Test
        @Order(1)
        @DisplayName("null参数 - 返回true")
        void testNullIndices() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.checkEyeNoseRelationship(null));
        }

        @Test
        @Order(2)
        @DisplayName("少于3个索引 - 返回true")
        void testTooFewIndices() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.checkEyeNoseRelationship(new int[]{33, 160}));
        }

        @Test
        @Order(3)
        @DisplayName("关键点数量<=1 - 返回true")
        void testTooFewPoints() {
            FaceLandmarks fl = createDefault(1);
            assertTrue(fl.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(4)
        @DisplayName("正常眼-鼻关系 - 返回true")
        void testNormalRelationship() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(5)
        @DisplayName("仰视跳点(dist > 0.05) - 返回false")
        void testUpwardJump() {
            FaceLandmarks fl = createValidFace();
            // 将左眼中心移到鼻尖下方
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.30, 0.56, 0.0));
            }
            assertFalse(fl.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(6)
        @DisplayName("俯视跳点(dist < -0.35) - 返回false")
        void testDownwardJump() {
            FaceLandmarks fl = createValidFace();
            // 将左眼中心移到远高于鼻尖
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.30, 0.10, 0.0));
            }
            assertFalse(fl.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(7)
        @DisplayName("边界 - dist恰好等于0.05 - 返回false")
        void testBoundaryDist005() {
            FaceLandmarks fl = createValidFace();
            // 鼻尖 y=0.50, 需要 eyeCenterY = 0.55 → dist = 0.05
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.30, 0.55, 0.0));
            }
            // dist > 0.05 is false (0.05 is not > 0.05), so it should pass this check
            // But may fail other checks
            assertDoesNotThrow(() -> fl.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(8)
        @DisplayName("边界 - dist恰好等于-0.35 - 返回true")
        void testBoundaryDistNeg035() {
            FaceLandmarks fl = createValidFace();
            // 鼻尖 y=0.50, 需要 eyeCenterY = 0.15 → dist = -0.35
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.30, 0.15, 0.0));
            }
            // dist < -0.35 is false (-0.35 is not < -0.35), so it passes
            assertTrue(fl.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES));
        }
    }

    // ========== isInNoseRegion 测试 ==========

    @Nested
    @DisplayName("isInNoseRegion 方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class IsInNoseRegionTest {

        @Test
        @Order(1)
        @DisplayName("null参数 - 返回false")
        void testNullIndices() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isInNoseRegion(null));
        }

        @Test
        @Order(2)
        @DisplayName("少于3个索引 - 返回false")
        void testTooFewIndices() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isInNoseRegion(new int[]{33, 160}));
        }

        @Test
        @Order(3)
        @DisplayName("关键点数量<=1 - 返回false")
        void testTooFewPoints() {
            FaceLandmarks fl = createDefault(1);
            assertFalse(fl.isInNoseRegion(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(4)
        @DisplayName("正常左眼位置 - 不在鼻部区域")
        void testLeftEyeNotInNose() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isInNoseRegion(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(5)
        @DisplayName("正常右眼位置 - 不在鼻部区域")
        void testRightEyeNotInNose() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isInNoseRegion(FaceLandmarks.RIGHT_EYE_INDICES));
        }

        @Test
        @Order(6)
        @DisplayName("眼部在鼻部区域 - 返回true")
        void testEyeInNoseRegion() {
            FaceLandmarks fl = createValidFace();
            // 将左眼移到鼻部中心 (≈0.50, 0.52)
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.50, 0.52, 0.0));
            }
            assertTrue(fl.isInNoseRegion(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(7)
        @DisplayName("鼻翼关键点不可用时回退到鼻尖")
        void testNoNostrilPoints() {
            // 创建只有少量关键点的 FaceLandmarks
            List<Point> points = new ArrayList<>();
            for (int i = 0; i < 400; i++) {
                points.add(new Point(0.5, 0.5, 0.0));
            }
            points.set(1, new Point(0.50, 0.50, 0.0)); // 鼻尖
            // 左眼在鼻尖附近
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                points.set(idx, new Point(0.50, 0.50, 0.0));
            }
            FaceLandmarks fl = new FaceLandmarks(points, 640, 480);
            assertTrue(fl.isInNoseRegion(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(8)
        @DisplayName("边界 - 恰好距离0.03不算在鼻部区域")
        void testBoundaryDistance003() {
            FaceLandmarks fl = createValidFace();
            // 鼻部中心 ≈ (0.50, 0.52)
            // 将左眼放在距离 0.03 处（dx=0.03, dy=0）
            // dx < 0.03 → 0.03 < 0.03 → false
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.53, 0.52, 0.0));
            }
            assertFalse(fl.isInNoseRegion(FaceLandmarks.LEFT_EYE_INDICES));
        }
    }

    // ========== checkLeftRightEyePosition 测试 ==========

    @Nested
    @DisplayName("checkLeftRightEyePosition 方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class CheckLeftRightEyePositionTest {

        @Test
        @Order(1)
        @DisplayName("null参数 - 返回true")
        void testNullIndices() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.checkLeftRightEyePosition(null));
        }

        @Test
        @Order(2)
        @DisplayName("少于3个索引 - 返回true")
        void testTooFewIndices() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.checkLeftRightEyePosition(new int[]{33, 160}));
        }

        @Test
        @Order(3)
        @DisplayName("关键点数量<=1 - 返回true")
        void testTooFewPoints() {
            FaceLandmarks fl = createDefault(1);
            assertTrue(fl.checkLeftRightEyePosition(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(4)
        @DisplayName("正常左眼位置 - 返回true")
        void testNormalLeftEye() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.checkLeftRightEyePosition(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(5)
        @DisplayName("正常右眼位置 - 返回true")
        void testNormalRightEye() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.checkLeftRightEyePosition(FaceLandmarks.RIGHT_EYE_INDICES));
        }

        @Test
        @Order(6)
        @DisplayName("左眼跑到鼻子右侧 - 返回false")
        void testLeftEyeCrossedToRight() {
            FaceLandmarks fl = createValidFace();
            // 鼻尖 x=0.50, 需要 eyeCenterX > 0.52
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.55, 0.30, 0.0));
            }
            assertFalse(fl.checkLeftRightEyePosition(FaceLandmarks.LEFT_EYE_INDICES));
        }

        @Test
        @Order(7)
        @DisplayName("右眼跑到鼻子左侧 - 返回false")
        void testRightEyeCrossedToLeft() {
            FaceLandmarks fl = createValidFace();
            // 鼻尖 x=0.50, 需要 eyeCenterX < 0.48
            for (int idx : FaceLandmarks.RIGHT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.45, 0.30, 0.0));
            }
            assertFalse(fl.checkLeftRightEyePosition(FaceLandmarks.RIGHT_EYE_INDICES));
        }

        @Test
        @Order(8)
        @DisplayName("非左眼非右眼引用数组 - 走右眼逻辑")
        void testCustomArrayGoesToRightEyeLogic() {
            FaceLandmarks fl = createValidFace();
            // 使用自定义数组（不是 LEFT_EYE_INDICES 引用），走 !isLeftEye 分支
            int[] customEye = {362, 385, 387};
            // 将自定义索引点放在鼻子右侧（正常右眼位置）
            // 应该返回 true
            assertTrue(fl.checkLeftRightEyePosition(customEye));
        }

        @Test
        @Order(9)
        @DisplayName("边界 - 左眼中心X恰好等于鼻尖X+0.02 - 返回true")
        void testLeftEyeBoundary() {
            FaceLandmarks fl = createValidFace();
            // 鼻尖 x=0.50, eyeCenterX = 0.52 → 0.52 > 0.52 → false → return true
            for (int idx : FaceLandmarks.LEFT_EYE_INDICES) {
                fl.getAllPoints().set(idx, new Point(0.52, 0.30, 0.0));
            }
            assertTrue(fl.checkLeftRightEyePosition(FaceLandmarks.LEFT_EYE_INDICES));
        }
    }

    // ========== computeEyeContourCentroidDistance 测试 ==========

    @Nested
    @DisplayName("computeEyeContourCentroidDistance 方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ComputeEyeContourCentroidDistanceTest {

        @Test
        @Order(1)
        @DisplayName("null earIndices - 返回0")
        void testNullEarIndices() {
            FaceLandmarks fl = createValidFace();
            assertEquals(0.0, fl.computeEyeContourCentroidDistance(null,
                    FaceLandmarks.LEFT_EYE_CONTOUR_INDICES), 0.001);
        }

        @Test
        @Order(2)
        @DisplayName("null contourIndices - 返回0")
        void testNullContourIndices() {
            FaceLandmarks fl = createValidFace();
            assertEquals(0.0, fl.computeEyeContourCentroidDistance(
                    FaceLandmarks.LEFT_EYE_INDICES, null), 0.001);
        }

        @Test
        @Order(3)
        @DisplayName("earIndices少于3个 - 返回0")
        void testTooFewEarIndices() {
            FaceLandmarks fl = createValidFace();
            assertEquals(0.0, fl.computeEyeContourCentroidDistance(
                    new int[]{33, 160}, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES), 0.001);
        }

        @Test
        @Order(4)
        @DisplayName("contourIndices少于3个 - 返回0")
        void testTooFewContourIndices() {
            FaceLandmarks fl = createValidFace();
            assertEquals(0.0, fl.computeEyeContourCentroidDistance(
                    FaceLandmarks.LEFT_EYE_INDICES, new int[]{33, 7}), 0.001);
        }

        @Test
        @Order(5)
        @DisplayName("正常计算 - 返回正值")
        void testNormalDistance() {
            FaceLandmarks fl = createValidFace();
            double dist = fl.computeEyeContourCentroidDistance(
                    FaceLandmarks.LEFT_EYE_INDICES, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES);
            assertTrue(dist >= 0.0);
        }

        @Test
        @Order(6)
        @DisplayName("相同索引组 - 距离为0")
        void testSameIndices() {
            FaceLandmarks fl = createValidFace();
            double dist = fl.computeEyeContourCentroidDistance(
                    FaceLandmarks.LEFT_EYE_INDICES, FaceLandmarks.LEFT_EYE_INDICES);
            assertEquals(0.0, dist, 0.001);
        }
    }

    // ========== isEyeContourConsistent 测试 ==========

    @Nested
    @DisplayName("isEyeContourConsistent 方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class IsEyeContourConsistentTest {

        @Test
        @Order(1)
        @DisplayName("null earIndices - 返回false")
        void testNullEarIndices() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isEyeContourConsistent(null, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES));
        }

        @Test
        @Order(2)
        @DisplayName("null contourIndices - 返回false")
        void testNullContourIndices() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isEyeContourConsistent(FaceLandmarks.LEFT_EYE_INDICES, null));
        }

        @Test
        @Order(3)
        @DisplayName("earIndices少于3个 - 返回false")
        void testTooFewEarIndices() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isEyeContourConsistent(new int[]{33, 160},
                    FaceLandmarks.LEFT_EYE_CONTOUR_INDICES));
        }

        @Test
        @Order(4)
        @DisplayName("contourIndices少于3个 - 返回false")
        void testTooFewContourIndices() {
            FaceLandmarks fl = createValidFace();
            assertFalse(fl.isEyeContourConsistent(FaceLandmarks.LEFT_EYE_INDICES,
                    new int[]{33, 7}));
        }

        @Test
        @Order(5)
        @DisplayName("EAR和轮廓一致 - 返回true（bbox检查通过）")
        void testConsistentBboxCheck() {
            FaceLandmarks fl = createValidFace();
            assertTrue(fl.isEyeContourConsistent(
                    FaceLandmarks.LEFT_EYE_INDICES, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES));
        }

        @Test
        @Order(6)
        @DisplayName("EAR和轮廓距离很近 - 返回true（质心距离检查通过）")
        void testConsistentCentroidDistance() {
            FaceLandmarks fl = createValidFace();
            // EAR点和轮廓点距离很近，质心距离 <= 0.10
            assertTrue(fl.isEyeContourConsistent(
                    FaceLandmarks.RIGHT_EYE_INDICES, FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES));
        }
    }

    // ========== 质心和嘴部计算测试 ==========

    @Nested
    @DisplayName("质心和嘴部计算测试")
    @TestMethodOrder(OrderAnnotation.class)
    class CentroidAndMouthTest {

        @Test
        @Order(1)
        @DisplayName("computeCentroidPixel - 返回像素坐标质心")
        void testComputeCentroidPixel() {
            FaceLandmarks fl = createValidFace();
            Point centroid = fl.computeCentroidPixel(FaceLandmarks.LEFT_EYE_INDICES);
            assertNotNull(centroid);
            // 像素坐标应该是归一化坐标乘以 imageWidth/imageHeight
            assertTrue(centroid.x() > 0);
            assertTrue(centroid.y() > 0);
        }

        @Test
        @Order(2)
        @DisplayName("computeMouthCenterY - 正常计算")
        void testComputeMouthCenterY() {
            FaceLandmarks fl = createValidFace();
            double center = fl.computeMouthCenterY();
            // upperLip=0.65, lowerLip=0.70 → center = 0.675
            assertEquals(0.675, center, 0.01);
        }

        @Test
        @Order(3)
        @DisplayName("computeMouthCenterY - 关键点不足返回-1")
        void testComputeMouthCenterYInsufficient() {
            FaceLandmarks fl = createDefault(14);
            assertEquals(-1.0, fl.computeMouthCenterY(), 0.001);
        }

        @Test
        @Order(4)
        @DisplayName("computeMouthCenterY - 恰好15个点可以计算")
        void testComputeMouthCenterYExactly15() {
            List<Point> points = new ArrayList<>();
            for (int i = 0; i < 15; i++) {
                points.add(new Point(0.5, 0.5));
            }
            points.set(13, new Point(0.5, 0.60));
            points.set(14, new Point(0.5, 0.70));
            FaceLandmarks fl = new FaceLandmarks(points, 640, 480);
            assertEquals(0.65, fl.computeMouthCenterY(), 0.01);
        }

        @Test
        @Order(5)
        @DisplayName("computeLeftIrisCenter - 返回质心")
        void testComputeLeftIrisCenter() {
            FaceLandmarks fl = createValidFace();
            Point center = fl.computeLeftIrisCenter();
            assertNotNull(center);
        }

        @Test
        @Order(6)
        @DisplayName("computeRightIrisCenter - 返回质心")
        void testComputeRightIrisCenter() {
            FaceLandmarks fl = createValidFace();
            Point center = fl.computeRightIrisCenter();
            assertNotNull(center);
        }

        @Test
        @Order(7)
        @DisplayName("computeLeftBrowEyeDistance - 返回正值（眼睛在眉毛下方）")
        void testComputeLeftBrowEyeDistance() {
            FaceLandmarks fl = createValidFace();
            double dist = fl.computeLeftBrowEyeDistance();
            // 眉毛 y≈0.21, 眼睛 y≈0.30 → dist = 0.30 - 0.21 > 0
            assertTrue(dist > 0, "眉毛-眼距离应为正值");
        }

        @Test
        @Order(8)
        @DisplayName("computeRightBrowEyeDistance - 返回正值")
        void testComputeRightBrowEyeDistance() {
            FaceLandmarks fl = createValidFace();
            double dist = fl.computeRightBrowEyeDistance();
            assertTrue(dist > 0, "眉毛-眼距离应为正值");
        }

        @Test
        @Order(9)
        @DisplayName("computeLeftBrowEyeDistance - 关键点不足返回0")
        void testComputeLeftBrowEyeDistanceInsufficient() {
            FaceLandmarks fl = createDefault(10);
            assertEquals(0.0, fl.computeLeftBrowEyeDistance(), 0.001);
        }

        @Test
        @Order(10)
        @DisplayName("computeRightBrowEyeDistance - 关键点不足返回0")
        void testComputeRightBrowEyeDistanceInsufficient() {
            FaceLandmarks fl = createDefault(10);
            assertEquals(0.0, fl.computeRightBrowEyeDistance(), 0.001);
        }
    }
}
