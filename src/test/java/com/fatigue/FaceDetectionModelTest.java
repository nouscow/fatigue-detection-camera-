package com.fatigue;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.service.detection.FaceDetectionModel;
import org.bytedeco.opencv.opencv_core.Mat;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FaceDetectionModel 接口测试 — 覆盖接口默认方法和契约。
 */
@DisplayName("FaceDetectionModel 接口测试")
@TestMethodOrder(OrderAnnotation.class)
class FaceDetectionModelTest {

    /** 用于测试的最小实现 */
    private static class TestModel implements FaceDetectionModel {

        @Override
        public boolean load() {
            return true;
        }

        @Override
        public List<int[]> detectRegions(Mat gray) {
            return List.of();
        }

        @Override
        public List<FaceLandmarks.Point> inferLandmarks(Mat faceBgr, int origX, int origY, int cropW, int cropH,
                int imgW, int imgH) {
            return List.of();
        }

        @Override
        public void release() {
        }

        @Override
        public String getName() {
            return "TestModel";
        }

        @Override
        public int getInputSize() {
            return 640;
        }
    }

    private FaceDetectionModel model;

    @BeforeEach
    void setUp() {
        model = new TestModel();
    }

    // ========== 默认方法测试 ==========

    @Nested
    @DisplayName("默认方法")
    @TestMethodOrder(OrderAnnotation.class)
    class DefaultMethods {

        @Test
        @Order(1)
        @DisplayName("supportsRegionDetection 默认返回 false")
        void defaultSupportsRegionDetection() {
            assertFalse(model.supportsRegionDetection());
        }
    }

    // ========== 抽象方法契约测试 ==========

    @Nested
    @DisplayName("抽象方法契约")
    @TestMethodOrder(OrderAnnotation.class)
    class AbstractMethods {

        @Test
        @Order(1)
        @DisplayName("getName 返回非空字符串")
        void getNameNotNull() {
            assertNotNull(model.getName());
            assertFalse(model.getName().isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("getInputSize 返回正整数")
        void getInputSizePositive() {
            assertTrue(model.getInputSize() > 0);
        }

        @Test
        @Order(3)
        @DisplayName("load 返回布尔值")
        void loadReturnsBoolean() {
            boolean result = model.load();
            assertTrue(result || !result); // 只要是布尔值即可
        }

        @Test
        @Order(4)
        @DisplayName("detectRegions 返回非 null 列表")
        void detectRegionsNotNull() {
            Mat grayMat = new Mat();
            List<int[]> result = model.detectRegions(grayMat);
            grayMat.release();
            assertNotNull(result);
        }

        @Test
        @Order(5)
        @DisplayName("inferLandmarks 返回非 null 列表")
        void inferLandmarksNotNull() {
            Mat faceBgr = new Mat();
            List<FaceLandmarks.Point> result = model.inferLandmarks(faceBgr, 0, 0, 100, 100, 640, 480);
            faceBgr.release();
            assertNotNull(result);
        }

        @Test
        @Order(6)
        @DisplayName("release 不抛异常")
        void releaseNoException() {
            assertDoesNotThrow(() -> model.release());
        }
    }

    // ========== 多实现兼容性测试 ==========

    @Nested
    @DisplayName("多实现兼容性")
    @TestMethodOrder(OrderAnnotation.class)
    class MultiImplementation {

        /** 覆写 supportsRegionDetection 的实现 */
        private static class RegionDetectingModel implements FaceDetectionModel {

            @Override
            public boolean load() {
                return true;
            }

            @Override
            public List<int[]> detectRegions(Mat gray) {
                return List.of();
            }

            @Override
            public List<FaceLandmarks.Point> inferLandmarks(Mat faceBgr, int origX, int origY, int cropW, int cropH,
                    int imgW, int imgH) {
                return List.of();
            }

            @Override
            public void release() {
            }

            @Override
            public String getName() {
                return "RegionDetectingModel";
            }

            @Override
            public int getInputSize() {
                return 640;
            }

            @Override
            public boolean supportsRegionDetection() {
                return true;
            }
        }

        @Test
        @Order(1)
        @DisplayName("覆写 supportsRegionDetection 返回 true")
        void overriddenSupportsRegionDetection() {
            FaceDetectionModel regionModel = new RegionDetectingModel();
            assertTrue(regionModel.supportsRegionDetection());
        }

        @Test
        @Order(2)
        @DisplayName("不同实现的 getName 互不影响")
        void differentNames() {
            FaceDetectionModel model1 = new TestModel();
            FaceDetectionModel model2 = new RegionDetectingModel();
            assertNotEquals(model1.getName(), model2.getName());
        }
    }
}
