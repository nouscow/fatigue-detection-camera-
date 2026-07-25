package com.fatigue;

import com.fatigue.model.DetectionResult;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * DetectionResult 测试类
 */
@DisplayName("检测结果封装测试")
@TestMethodOrder(OrderAnnotation.class)
public class DetectionResultTest {

    /** 创建一个包含478个点的简单 FaceLandmarks 对象 */
    private FaceLandmarks createFaceLandmarks(FaceQuality quality) {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < 478; i++) {
            points.add(new Point(0.5, 0.5, 0.0));
        }
        FaceLandmarks fl = new FaceLandmarks(points, 640, 480);
        fl.setQuality(quality);
        return fl;
    }

    @Nested
    @DisplayName("构造器测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ConstructorTest {

        @Test
        @Order(1)
        @DisplayName("构造器 - 正常构造，所有字段正确赋值")
        void testNormalConstruction() {
            List<FaceLandmarks> faces = List.of(createFaceLandmarks(FaceQuality.HIGH));
            DetectionResult result = new DetectionResult(faces, 0.25, true,
                    FaceQuality.HIGH, 35.0, FatigueState.YELLOW);

            assertEquals(1, result.getDetectedFaces().size());
            assertEquals(0.25, result.getAverageEar(), 0.001);
            assertTrue(result.isEarValid());
            assertEquals(FaceQuality.HIGH, result.getOverallQuality());
            assertEquals(35.0, result.getFatigueIndex(), 0.001);
            assertEquals(FatigueState.YELLOW, result.getFatigueState());
        }

        @Test
        @Order(2)
        @DisplayName("构造器 - timestamp应自动设置")
        void testTimestampAutoSet() {
            long before = System.currentTimeMillis();
            DetectionResult result = new DetectionResult(List.of(), 0.0, false,
                    FaceQuality.INVALID, 0.0, FatigueState.NORMAL);
            long after = System.currentTimeMillis();

            assertTrue(result.getTimestamp() >= before);
            assertTrue(result.getTimestamp() <= after);
        }

        @Test
        @Order(3)
        @DisplayName("构造器 - faces为null时应返回空列表")
        void testNullFaces() {
            DetectionResult result = new DetectionResult(null, -1.0, false,
                    FaceQuality.INVALID, 0.0, FatigueState.NORMAL);
            assertNotNull(result.getDetectedFaces());
            assertTrue(result.getDetectedFaces().isEmpty());
        }

        @Test
        @Order(4)
        @DisplayName("构造器 - quality为null时应默认为INVALID")
        void testNullQuality() {
            DetectionResult result = new DetectionResult(List.of(), 0.0, false,
                    null, 0.0, FatigueState.NORMAL);
            assertEquals(FaceQuality.INVALID, result.getOverallQuality());
        }

        @Test
        @Order(5)
        @DisplayName("构造器 - fatigueState为null时应默认为NORMAL")
        void testNullFatigueState() {
            DetectionResult result = new DetectionResult(List.of(), 0.0, false,
                    FaceQuality.INVALID, 0.0, null);
            assertEquals(FatigueState.NORMAL, result.getFatigueState());
        }

        @Test
        @Order(6)
        @DisplayName("构造器 - 人脸列表应为不可变")
        void testFacesListIsUnmodifiable() {
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(createFaceLandmarks(FaceQuality.HIGH));
            DetectionResult result = new DetectionResult(faces, 0.25, true,
                    FaceQuality.HIGH, 35.0, FatigueState.YELLOW);

            assertThrows(UnsupportedOperationException.class, () ->
                    result.getDetectedFaces().add(createFaceLandmarks(FaceQuality.LOW)));
        }

        @Test
        @Order(7)
        @DisplayName("构造器 - 多张人脸")
        void testMultipleFaces() {
            List<FaceLandmarks> faces = List.of(
                    createFaceLandmarks(FaceQuality.HIGH),
                    createFaceLandmarks(FaceQuality.MEDIUM),
                    createFaceLandmarks(FaceQuality.LOW));
            DetectionResult result = new DetectionResult(faces, 0.20, true,
                    FaceQuality.HIGH, 40.0, FatigueState.YELLOW);
            assertEquals(3, result.getDetectedFaces().size());
        }
    }

    @Nested
    @DisplayName("noFace工厂方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class NoFaceTest {

        @Test
        @Order(1)
        @DisplayName("noFace - 人脸列表为空")
        void testNoFaceEmptyList() {
            DetectionResult result = DetectionResult.noFace();
            assertTrue(result.getDetectedFaces().isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("noFace - EAR为-1.0")
        void testNoFaceEar() {
            DetectionResult result = DetectionResult.noFace();
            assertEquals(-1.0, result.getAverageEar(), 0.001);
        }

        @Test
        @Order(3)
        @DisplayName("noFace - EAR无效")
        void testNoFaceEarInvalid() {
            DetectionResult result = DetectionResult.noFace();
            assertFalse(result.isEarValid());
        }

        @Test
        @Order(4)
        @DisplayName("noFace - 质量为INVALID")
        void testNoFaceQuality() {
            DetectionResult result = DetectionResult.noFace();
            assertEquals(FaceQuality.INVALID, result.getOverallQuality());
        }

        @Test
        @Order(5)
        @DisplayName("noFace - 疲劳指数为0")
        void testNoFaceFatigueIndex() {
            DetectionResult result = DetectionResult.noFace();
            assertEquals(0.0, result.getFatigueIndex(), 0.001);
        }

        @Test
        @Order(6)
        @DisplayName("noFace - 状态为NORMAL")
        void testNoFaceState() {
            DetectionResult result = DetectionResult.noFace();
            assertEquals(FatigueState.NORMAL, result.getFatigueState());
        }

        @Test
        @Order(7)
        @DisplayName("noFace - hasFace返回false")
        void testNoFaceHasFace() {
            DetectionResult result = DetectionResult.noFace();
            assertFalse(result.hasFace());
        }
    }

    @Nested
    @DisplayName("hasFace方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class HasFaceTest {

        @Test
        @Order(1)
        @DisplayName("hasFace - 有人脸时返回true")
        void testHasFaceTrue() {
            DetectionResult result = new DetectionResult(
                    List.of(createFaceLandmarks(FaceQuality.HIGH)),
                    0.25, true, FaceQuality.HIGH, 35.0, FatigueState.YELLOW);
            assertTrue(result.hasFace());
        }

        @Test
        @Order(2)
        @DisplayName("hasFace - 无人脸时返回false")
        void testHasFaceFalse() {
            DetectionResult result = new DetectionResult(List.of(),
                    -1.0, false, FaceQuality.INVALID, 0.0, FatigueState.NORMAL);
            assertFalse(result.hasFace());
        }

        @Test
        @Order(3)
        @DisplayName("hasFace - 多张人脸时返回true")
        void testHasFaceMultiple() {
            DetectionResult result = new DetectionResult(
                    List.of(createFaceLandmarks(FaceQuality.HIGH),
                            createFaceLandmarks(FaceQuality.LOW)),
                    0.20, true, FaceQuality.MEDIUM, 40.0, FatigueState.YELLOW);
            assertTrue(result.hasFace());
        }
    }

    @Nested
    @DisplayName("getBestFace方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class GetBestFaceTest {

        @Test
        @Order(1)
        @DisplayName("getBestFace - 无人脸时返回null")
        void testGetBestFaceNoFace() {
            DetectionResult result = DetectionResult.noFace();
            assertNull(result.getBestFace());
        }

        @Test
        @Order(2)
        @DisplayName("getBestFace - 单张人脸时返回该人脸")
        void testGetBestFaceSingleFace() {
            FaceLandmarks face = createFaceLandmarks(FaceQuality.HIGH);
            DetectionResult result = new DetectionResult(
                    List.of(face), 0.25, true, FaceQuality.HIGH, 35.0, FatigueState.YELLOW);
            assertSame(face, result.getBestFace());
        }

        @Test
        @Order(3)
        @DisplayName("getBestFace - 多张人脸时返回质量最高的")
        void testGetBestFaceMultipleFaces() {
            FaceLandmarks lowFace = createFaceLandmarks(FaceQuality.LOW);
            FaceLandmarks highFace = createFaceLandmarks(FaceQuality.HIGH);
            FaceLandmarks mediumFace = createFaceLandmarks(FaceQuality.MEDIUM);

            DetectionResult result = new DetectionResult(
                    List.of(lowFace, highFace, mediumFace),
                    0.20, true, FaceQuality.HIGH, 40.0, FatigueState.YELLOW);

            assertSame(highFace, result.getBestFace());
        }

        @Test
        @Order(4)
        @DisplayName("getBestFace - 质量相同时返回其中一个")
        void testGetBestFaceSameQuality() {
            FaceLandmarks face1 = createFaceLandmarks(FaceQuality.MEDIUM);
            FaceLandmarks face2 = createFaceLandmarks(FaceQuality.MEDIUM);

            DetectionResult result = new DetectionResult(
                    List.of(face1, face2),
                    0.20, true, FaceQuality.MEDIUM, 40.0, FatigueState.YELLOW);

            FaceLandmarks best = result.getBestFace();
            assertNotNull(best);
            // 应该返回两者之一
            assertTrue(best == face1 || best == face2);
        }

        @Test
        @Order(5)
        @DisplayName("getBestFace - HIGH vs INVALID 选择HIGH")
        void testGetBestFaceHighVsInvalid() {
            FaceLandmarks invalidFace = createFaceLandmarks(FaceQuality.INVALID);
            FaceLandmarks highFace = createFaceLandmarks(FaceQuality.HIGH);

            DetectionResult result = new DetectionResult(
                    List.of(invalidFace, highFace),
                    0.20, true, FaceQuality.HIGH, 40.0, FatigueState.YELLOW);

            assertSame(highFace, result.getBestFace());
        }
    }

    @Nested
    @DisplayName("toString方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ToStringTest {

        @Test
        @Order(1)
        @DisplayName("toString - 包含关键字段")
        void testToStringContainsFields() {
            DetectionResult result = new DetectionResult(
                    List.of(createFaceLandmarks(FaceQuality.HIGH)),
                    0.250, true, FaceQuality.HIGH, 35.0, FatigueState.YELLOW);
            String str = result.toString();

            assertTrue(str.contains("DetectionResult{"));
            assertTrue(str.contains("faces=1"));
            assertTrue(str.contains("ear=0.250"));
            assertTrue(str.contains("valid=true"));
            assertTrue(str.contains("quality=HIGH"));
            assertTrue(str.contains("fatigue=35.0"));
            assertTrue(str.contains("state=轻度疲劳"));
        }

        @Test
        @Order(2)
        @DisplayName("toString - 无人脸时")
        void testToStringNoFace() {
            DetectionResult result = DetectionResult.noFace();
            String str = result.toString();
            assertTrue(str.contains("faces=0"));
            assertTrue(str.contains("ear=-1.000"));
            assertTrue(str.contains("state=正常"));
        }
    }
}
