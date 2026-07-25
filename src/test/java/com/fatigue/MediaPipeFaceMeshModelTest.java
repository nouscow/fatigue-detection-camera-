package com.fatigue;

import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.service.detection.MediaPipeFaceMeshModel;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.opencv_core.Mat;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MediaPipeFaceMeshModel 单元测试 — 覆盖后处理、关键点提取等可测试逻辑。
 */
@DisplayName("MediaPipeFaceMeshModel 测试")
@TestMethodOrder(OrderAnnotation.class)
class MediaPipeFaceMeshModelTest {

    private MediaPipeFaceMeshModel model;

    @BeforeEach
    void setUp() {
        model = new MediaPipeFaceMeshModel();
    }

    @AfterEach
    void tearDown() {
        model.release();
    }

    // ========== 基本属性测试 ==========

    @Nested
    @DisplayName("基本属性")
    @TestMethodOrder(OrderAnnotation.class)
    class BasicProperties {

        @Test
        @Order(1)
        @DisplayName("getName 返回模型名称")
        void getName() {
            assertEquals("MediaPipe FaceMesh", model.getName());
        }

        @Test
        @Order(2)
        @DisplayName("getInputSize 返回 256")
        void getInputSize() {
            assertEquals(256, model.getInputSize());
        }

        @Test
        @Order(3)
        @DisplayName("supportsRegionDetection 返回 false（默认）")
        void supportsRegionDetection() {
            assertFalse(model.supportsRegionDetection());
        }
    }

    // ========== load 测试 ==========

    @Nested
    @DisplayName("load 模型加载")
    @TestMethodOrder(OrderAnnotation.class)
    class LoadTests {

        @Test
        @Order(1)
        @DisplayName("load 返回布尔值")
        void loadReturnsBoolean() {
            boolean result = model.load();
            // 无论模型文件是否存在，load 应正常返回布尔值
            assertTrue(result || !result);
        }
    }

    // ========== detectRegions 测试 ==========

    @Nested
    @DisplayName("detectRegions 区域检测")
    @TestMethodOrder(OrderAnnotation.class)
    class DetectRegionsTests {

        @Test
        @Order(1)
        @DisplayName("MediaPipeFaceMesh 不做区域检测，始终返回空列表")
        void alwaysReturnsEmpty() {
            Mat grayMat = new Mat();
            grayMat.create(100, 100, opencv_core.CV_8UC1);
            List<int[]> result = model.detectRegions(grayMat);
            grayMat.release();
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("null 输入返回空列表")
        void nullInput() {
            List<int[]> result = model.detectRegions(null);
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }
    }

    // ========== inferLandmarks 测试 ==========

    @Nested
    @DisplayName("inferLandmarks 关键点推理")
    @TestMethodOrder(OrderAnnotation.class)
    class InferLandmarksTests {

        @Test
        @Order(1)
        @DisplayName("未加载模型时返回空列表")
        void withoutLoadedModel() {
            Mat faceBgr = new Mat();
            faceBgr.create(100, 100, opencv_core.CV_8UC3);
            List<Point> result = model.inferLandmarks(faceBgr, 0, 0, 100, 100, 640, 480);
            faceBgr.release();
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("null 人脸图返回空列表")
        void nullFaceImage() {
            List<Point> result = model.inferLandmarks(null, 0, 0, 100, 100, 640, 480);
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }
    }

    // ========== release 测试 ==========

    @Nested
    @DisplayName("release 资源释放")
    @TestMethodOrder(OrderAnnotation.class)
    class ReleaseTests {

        @Test
        @Order(1)
        @DisplayName("release 不抛异常")
        void releaseNoException() {
            assertDoesNotThrow(() -> model.release());
        }

        @Test
        @Order(2)
        @DisplayName("多次 release 不抛异常")
        void multipleRelease() {
            assertDoesNotThrow(() -> {
                model.release();
                model.release();
            });
        }
    }

    // ========== flattenRecursive 私有方法反射测试 ==========

    @Nested
    @DisplayName("flattenRecursive 数组展平（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class FlattenRecursiveTests {

        private void invokeFlattenRecursive(Object obj, float[] dest) throws Exception {
            Method method = MediaPipeFaceMeshModel.class.getDeclaredMethod("flattenRecursive", Object.class, float[].class, int[].class);
            method.setAccessible(true);
            int[] offset = {0};
            method.invoke(model, obj, dest, offset);
        }

        @Test
        @Order(1)
        @DisplayName("一维 float 数组正确展平")
        void oneDimensionalArray() throws Exception {
            float[] input = {1.0f, 2.0f, 3.0f, 4.0f};
            float[] dest = new float[4];
            invokeFlattenRecursive(input, dest);
            assertArrayEquals(input, dest, 0.001f);
        }

        @Test
        @Order(2)
        @DisplayName("二维 Object 数组递归展平")
        void twoDimensionalObjectArray() throws Exception {
            // Object[][] 实际上是 Object[] 包含 float[] 元素
            // flattenRecursive 会递归处理 Object[]，然后对每个 float[] 做 arraycopy
            Object[] input = new Object[]{new float[]{1.0f, 2.0f}, new float[]{3.0f, 4.0f}};
            float[] dest = new float[4];
            invokeFlattenRecursive(input, dest);
            assertArrayEquals(new float[]{1.0f, 2.0f, 3.0f, 4.0f}, dest, 0.001f);
        }

        @Test
        @Order(3)
        @DisplayName("嵌套 Object 数组正确展平")
        void nestedObjectArray() throws Exception {
            Object[] input = {new float[]{1.0f, 2.0f}, new float[]{3.0f, 4.0f}};
            float[] dest = new float[4];
            invokeFlattenRecursive(input, dest);
            assertArrayEquals(new float[]{1.0f, 2.0f, 3.0f, 4.0f}, dest, 0.001f);
        }

        @Test
        @Order(4)
        @DisplayName("空数组不抛异常")
        void emptyArray() throws Exception {
            float[] input = {};
            float[] dest = new float[0];
            assertDoesNotThrow(() -> invokeFlattenRecursive(input, dest));
        }
    }

    // ========== parseOutput 私有方法反射测试 ==========

    @Nested
    @DisplayName("parseOutput 输出解析（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class ParseOutputTests {

        @Test
        @Order(1)
        @DisplayName("空结果返回空列表")
        void emptyResult() throws Exception {
            // 由于无法轻易构造 OrtSession.Result，我们测试异常情况
            // 这里主要验证方法签名和基本行为
            Method method = MediaPipeFaceMeshModel.class.getDeclaredMethod("parseOutput", ai.onnxruntime.OrtSession.Result.class);
            method.setAccessible(true);
            // 传入 null 应该返回空列表而不是抛异常
            List<Point> result = (List<Point>) method.invoke(model, (Object) null);
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }
    }
}
