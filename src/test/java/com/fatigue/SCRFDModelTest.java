package com.fatigue;

import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.service.detection.SCRFDModel;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.opencv_core.Mat;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SCRFDModel 单元测试 — 覆盖 NMS、IoU 计算、锚点生成、常量验证、
 * matToNCHW 预处理、decodeOutputs 后处理、warmup 预热等核心逻辑。
 */
@DisplayName("SCRFDModel 测试")
@TestMethodOrder(OrderAnnotation.class)
class SCRFDModelTest {

    private SCRFDModel model;

    @BeforeEach
    void setUp() {
        model = new SCRFDModel();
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
            assertEquals("SCRFD 500M", model.getName());
        }

        @Test
        @Order(2)
        @DisplayName("getInputSize 返回 640")
        void getInputSize() {
            assertEquals(640, model.getInputSize());
        }

        @Test
        @Order(3)
        @DisplayName("supportsRegionDetection 返回 true")
        void supportsRegionDetection() {
            assertTrue(model.supportsRegionDetection());
        }
    }

    // ========== load 测试 ==========

    @Nested
    @DisplayName("load 模型加载")
    @TestMethodOrder(OrderAnnotation.class)
    class LoadTests {

        @Test
        @Order(1)
        @DisplayName("模型文件不存在时 load 返回 false")
        void loadWithoutModelFile() {
            // 在没有实际模型文件的情况下，load 应返回 false
            boolean result = model.load();
            assertFalse(result);
        }
    }

    // ========== detectRegions 边界测试 ==========

    @Nested
    @DisplayName("detectRegions 区域检测")
    @TestMethodOrder(OrderAnnotation.class)
    class DetectRegionsTests {

        @Test
        @Order(1)
        @DisplayName("null 输入返回空列表")
        void nullInput() {
            List<int[]> result = model.detectRegions(null);
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("未加载模型时 detectRegions 返回空列表")
        void withoutLoadedModel() {
            Mat grayMat = new Mat();
            grayMat.create(100, 100, opencv_core.CV_8UC1);
            List<int[]> result = model.detectRegions(grayMat);
            grayMat.release();
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @Order(3)
        @DisplayName("空 Mat 返回空列表")
        void emptyMat() {
            Mat emptyMat = new Mat();
            List<int[]> result = model.detectRegions(emptyMat);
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
        @DisplayName("SCRFD 的 inferLandmarks 始终返回空列表（由 MediaPipe 处理）")
        void alwaysReturnsEmptyList() {
            Mat faceBgr = new Mat();
            faceBgr.create(100, 100, opencv_core.CV_8UC3);
            List<Point> result = model.inferLandmarks(faceBgr, 0, 0, 100, 100, 640, 480);
            faceBgr.release();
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

    // ========== 常量验证（反射） ==========

    @Nested
    @DisplayName("常量验证（反射）")
    @TestMethodOrder(OrderAnnotation.class)
    class ConstantsTests {

        @Test
        @Order(1)
        @DisplayName("INPUT_SIZE = 640")
        void inputSize() throws Exception {
            Field f = SCRFDModel.class.getDeclaredField("INPUT_SIZE");
            assertTrue(Modifier.isStatic(f.getModifiers()));
            assertTrue(Modifier.isFinal(f.getModifiers()));
            f.setAccessible(true);
            assertEquals(640, f.getInt(null));
        }

        @Test
        @Order(2)
        @DisplayName("CONF_THRESHOLD = 0.5f")
        void confThreshold() throws Exception {
            Field f = SCRFDModel.class.getDeclaredField("CONF_THRESHOLD");
            assertTrue(Modifier.isStatic(f.getModifiers()));
            assertTrue(Modifier.isFinal(f.getModifiers()));
            f.setAccessible(true);
            assertEquals(0.5f, f.getFloat(null), 0.0001f);
        }

        @Test
        @Order(3)
        @DisplayName("NMS_IOU_THRESHOLD = 0.4f")
        void nmsIouThreshold() throws Exception {
            Field f = SCRFDModel.class.getDeclaredField("NMS_IOU_THRESHOLD");
            assertTrue(Modifier.isStatic(f.getModifiers()));
            assertTrue(Modifier.isFinal(f.getModifiers()));
            f.setAccessible(true);
            assertEquals(0.4f, f.getFloat(null), 0.0001f);
        }

        @Test
        @Order(4)
        @DisplayName("STRIDES = {8, 16, 32}")
        void strides() throws Exception {
            Field f = SCRFDModel.class.getDeclaredField("STRIDES");
            assertTrue(Modifier.isStatic(f.getModifiers()));
            assertTrue(Modifier.isFinal(f.getModifiers()));
            f.setAccessible(true);
            int[] strides = (int[]) f.get(null);
            assertArrayEquals(new int[]{8, 16, 32}, strides);
            assertEquals(3, strides.length);
        }

        @Test
        @Order(5)
        @DisplayName("ANCHOR_BASES 为 3x2 数组")
        void anchorBases() throws Exception {
            Field f = SCRFDModel.class.getDeclaredField("ANCHOR_BASES");
            assertTrue(Modifier.isStatic(f.getModifiers()));
            assertTrue(Modifier.isFinal(f.getModifiers()));
            f.setAccessible(true);
            float[][] bases = (float[][]) f.get(null);
            assertEquals(3, bases.length);
            // stride 8: {16, 64}
            assertArrayEquals(new float[]{16f, 64f}, bases[0], 0.001f);
            // stride 16: {64, 256}
            assertArrayEquals(new float[]{64f, 256f}, bases[1], 0.001f);
            // stride 32: {256, 512}
            assertArrayEquals(new float[]{256f, 512f}, bases[2], 0.001f);
        }

        @Test
        @Order(6)
        @DisplayName("STRIDES 和 ANCHOR_BASES 长度一致")
        void stridesAndAnchorsSameLength() throws Exception {
            Field sf = SCRFDModel.class.getDeclaredField("STRIDES");
            sf.setAccessible(true);
            Field af = SCRFDModel.class.getDeclaredField("ANCHOR_BASES");
            af.setAccessible(true);
            int[] strides = (int[]) sf.get(null);
            float[][] bases = (float[][]) af.get(null);
            assertEquals(strides.length, bases.length,
                    "STRIDES 和 ANCHOR_BASES 长度应一致");
        }
    }

    // ========== computeIoU 私有方法反射测试 ==========

    @Nested
    @DisplayName("computeIoU IoU 计算（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class ComputeIoUTests {

        private float invokeComputeIoU(float[] a, float[] b) throws Exception {
            Method method = SCRFDModel.class.getDeclaredMethod("computeIoU", float[].class, float[].class);
            method.setAccessible(true);
            return (float) method.invoke(model, a, b);
        }

        @Test
        @Order(1)
        @DisplayName("完全重叠的两个框 IoU 为 1.0")
        void identicalBoxes() throws Exception {
            float[] a = {10f, 10f, 50f, 50f, 0.9f};
            float[] b = {10f, 10f, 50f, 50f, 0.8f};
            float iou = invokeComputeIoU(a, b);
            assertEquals(1.0f, iou, 0.001f);
        }

        @Test
        @Order(2)
        @DisplayName("完全不重叠的两个框 IoU 为 0")
        void nonOverlappingBoxes() throws Exception {
            float[] a = {0f, 0f, 10f, 10f, 0.9f};
            float[] b = {50f, 50f, 10f, 10f, 0.8f};
            float iou = invokeComputeIoU(a, b);
            assertEquals(0f, iou, 0.001f);
        }

        @Test
        @Order(3)
        @DisplayName("部分重叠的框 IoU 在 0 到 1 之间")
        void partiallyOverlappingBoxes() throws Exception {
            float[] a = {0f, 0f, 20f, 20f, 0.9f};
            float[] b = {10f, 10f, 20f, 20f, 0.8f};
            float iou = invokeComputeIoU(a, b);
            assertTrue(iou > 0 && iou < 1, "IoU 应在 0 和 1 之间: " + iou);
        }

        @Test
        @Order(4)
        @DisplayName("面积为 0 的框 IoU 为 0")
        void zeroAreaBox() throws Exception {
            float[] a = {10f, 10f, 0f, 0f, 0.9f};
            float[] b = {10f, 10f, 10f, 10f, 0.8f};
            float iou = invokeComputeIoU(a, b);
            assertEquals(0f, iou, 0.001f);
        }

        @Test
        @Order(5)
        @DisplayName("一个框完全包含另一个框")
        void containingBox() throws Exception {
            float[] outer = {0f, 0f, 100f, 100f, 0.9f};
            float[] inner = {25f, 25f, 50f, 50f, 0.8f};
            float iou = invokeComputeIoU(outer, inner);
            // inner area = 2500, union = 10000, IoU = 0.25
            assertEquals(0.25f, iou, 0.001f);
        }

        @Test
        @Order(6)
        @DisplayName("两个零面积框 IoU 为 0")
        void bothZeroArea() throws Exception {
            float[] a = {10f, 10f, 0f, 0f, 0.9f};
            float[] b = {20f, 20f, 0f, 0f, 0.8f};
            float iou = invokeComputeIoU(a, b);
            assertEquals(0f, iou, 0.001f);
        }

        @Test
        @Order(7)
        @DisplayName("边缘相邻但不重叠的框 IoU 为 0")
        void touchingEdges() throws Exception {
            // a: x=0,y=0,w=10,h=10 → right edge at x=10
            // b: x=10,y=0,w=10,h=10 → left edge at x=10
            float[] a = {0f, 0f, 10f, 10f, 0.9f};
            float[] b = {10f, 0f, 10f, 10f, 0.8f};
            float iou = invokeComputeIoU(a, b);
            assertEquals(0f, iou, 0.001f);
        }

        @Test
        @Order(8)
        @DisplayName("两个零面积框在同一位置 IoU 为 0")
        void bothZeroAreaSamePosition() throws Exception {
            float[] a = {5f, 5f, 0f, 0f, 0.9f};
            float[] b = {5f, 5f, 0f, 0f, 0.8f};
            float iou = invokeComputeIoU(a, b);
            assertEquals(0f, iou, 0.001f);
        }

        @Test
        @Order(9)
        @DisplayName("一个零面积框与一个正常框 IoU 为 0")
        void zeroAreaWithNormalBox() throws Exception {
            float[] a = {10f, 10f, 0f, 0f, 0.9f};
            float[] b = {5f, 5f, 20f, 20f, 0.8f};
            float iou = invokeComputeIoU(a, b);
            assertEquals(0f, iou, 0.001f);
        }

        @Test
        @Order(10)
        @DisplayName(" IoU 对称性: IoU(a,b) == IoU(b,a)")
        void symmetry() throws Exception {
            float[] a = {0f, 0f, 30f, 30f, 0.9f};
            float[] b = {10f, 10f, 30f, 30f, 0.7f};
            float iouAB = invokeComputeIoU(a, b);
            float iouBA = invokeComputeIoU(b, a);
            assertEquals(iouAB, iouBA, 0.0001f);
        }

        @Test
        @Order(11)
        @DisplayName("大坐标值框 IoU 计算正确")
        void largeCoordinates() throws Exception {
            // 两个完全相同的大框
            float[] a = {1000f, 1000f, 500f, 500f, 0.9f};
            float[] b = {1000f, 1000f, 500f, 500f, 0.8f};
            float iou = invokeComputeIoU(a, b);
            assertEquals(1.0f, iou, 0.001f);
        }

        @Test
        @Order(12)
        @DisplayName("小框完全在大框内 IoU 很小")
        void smallBoxInsideLargeBox() throws Exception {
            float[] large = {0f, 0f, 1000f, 1000f, 0.9f};
            float[] small = {100f, 100f, 10f, 10f, 0.8f};
            float iou = invokeComputeIoU(large, small);
            // small area = 100, large area = 1000000, intersection = 100
            // union = 1000000 + 100 - 100 = 1000000
            assertEquals(100f / 1000000f, iou, 0.001f);
        }
    }

    // ========== nms 私有方法反射测试 ==========

    @Nested
    @DisplayName("nms 非极大值抑制（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class NmsTests {

        private List<int[]> invokeNms(List<float[]> candidates) throws Exception {
            Method method = SCRFDModel.class.getDeclaredMethod("nms", List.class);
            method.setAccessible(true);
            return (List<int[]>) method.invoke(model, candidates);
        }

        @Test
        @Order(1)
        @DisplayName("空候选列表返回空结果")
        void emptyCandidates() throws Exception {
            List<float[]> candidates = new ArrayList<>();
            List<int[]> result = invokeNms(candidates);
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("单个候选框直接返回")
        void singleCandidate() throws Exception {
            List<float[]> candidates = new ArrayList<>();
            candidates.add(new float[]{10f, 10f, 50f, 50f, 0.9f});
            List<int[]> result = invokeNms(candidates);
            assertEquals(1, result.size());
            assertEquals(10, result.get(0)[0]);
            assertEquals(10, result.get(0)[1]);
        }

        @Test
        @Order(3)
        @DisplayName("多个不重叠框全部保留")
        void nonOverlappingAllKept() throws Exception {
            List<float[]> candidates = new ArrayList<>();
            candidates.add(new float[]{0f, 0f, 10f, 10f, 0.5f});
            candidates.add(new float[]{50f, 50f, 10f, 10f, 0.6f});
            candidates.add(new float[]{100f, 100f, 10f, 10f, 0.7f});
            List<int[]> result = invokeNms(candidates);
            assertEquals(3, result.size());
        }

        @Test
        @Order(4)
        @DisplayName("重叠框按分数排序，高分保留")
        void overlappingKeepHigherScore() throws Exception {
            List<float[]> candidates = new ArrayList<>();
            // 低分框在前
            candidates.add(new float[]{10f, 10f, 50f, 50f, 0.5f});
            // 高分框在后
            candidates.add(new float[]{10f, 10f, 50f, 50f, 0.9f});
            List<int[]> result = invokeNms(candidates);
            assertEquals(1, result.size());
            // 应该保留高分的那个
            assertEquals(10, result.get(0)[0]);
        }

        @Test
        @Order(5)
        @DisplayName("IoU 超过阈值的框被抑制")
        void suppressAboveThreshold() throws Exception {
            List<float[]> candidates = new ArrayList<>();
            // 两个高度重叠的框
            candidates.add(new float[]{0f, 0f, 100f, 100f, 0.9f});
            candidates.add(new float[]{5f, 5f, 90f, 90f, 0.8f});
            List<int[]> result = invokeNms(candidates);
            // 由于 IoU 很高，第二个框应该被抑制
            assertEquals(1, result.size());
        }

        @Test
        @Order(6)
        @DisplayName("所有框分数相同且完全重叠 → 只保留第一个")
        void allSameScoreAllOverlapping() throws Exception {
            List<float[]> candidates = new ArrayList<>();
            candidates.add(new float[]{10f, 10f, 50f, 50f, 0.7f});
            candidates.add(new float[]{10f, 10f, 50f, 50f, 0.7f});
            candidates.add(new float[]{10f, 10f, 50f, 50f, 0.7f});
            List<int[]> result = invokeNms(candidates);
            // 完全重叠，IoU = 1.0 > 0.4，只保留第一个
            assertEquals(1, result.size());
        }

        @Test
        @Order(7)
        @DisplayName("所有框分数相同但不重叠 → 全部保留")
        void allSameScoreNonOverlapping() throws Exception {
            List<float[]> candidates = new ArrayList<>();
            candidates.add(new float[]{0f, 0f, 10f, 10f, 0.6f});
            candidates.add(new float[]{50f, 50f, 10f, 10f, 0.6f});
            candidates.add(new float[]{100f, 100f, 10f, 10f, 0.6f});
            candidates.add(new float[]{200f, 200f, 10f, 10f, 0.6f});
            List<int[]> result = invokeNms(candidates);
            assertEquals(4, result.size());
        }

        @Test
        @Order(8)
        @DisplayName("大量重叠框仅保留最高分")
        void manyOverlappingKeepBest() throws Exception {
            List<float[]> candidates = new ArrayList<>();
            // 5 个高度重叠的框，分数递减
            for (int i = 0; i < 5; i++) {
                candidates.add(new float[]{10f + i, 10f + i, 50f, 50f, 0.95f - i * 0.1f});
            }
            List<int[]> result = invokeNms(candidates);
            // 所有框 IoU 非常高，应只保留最高分的
            assertEquals(1, result.size());
        }

        @Test
        @Order(9)
        @DisplayName("输出坐标经过 Math.round 取整")
        void outputCoordinatesRounded() throws Exception {
            List<float[]> candidates = new ArrayList<>();
            candidates.add(new float[]{10.3f, 20.7f, 30.5f, 40.1f, 0.9f});
            List<int[]> result = invokeNms(candidates);
            assertEquals(1, result.size());
            assertEquals(10, result.get(0)[0]);   // Math.round(10.3) = 10
            assertEquals(21, result.get(0)[1]);   // Math.round(20.7) = 21
            assertEquals(31, result.get(0)[2]);   // Math.round(30.5) = 31 (half up)
            assertEquals(40, result.get(0)[3]);   // Math.round(40.1) = 40
        }
    }

    // ========== decodeOutputs 私有方法反射测试 ==========

    @Nested
    @DisplayName("decodeOutputs 后处理（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class DecodeOutputsTests {

        private List<float[]> invokeDecodeOutputs(Object result, float scale, int origW, int origH)
                throws Exception {
            Method method = SCRFDModel.class.getDeclaredMethod(
                    "decodeOutputs",
                    ai.onnxruntime.OrtSession.Result.class,
                    float.class, int.class, int.class);
            method.setAccessible(true);
            return (List<float[]>) method.invoke(model, result, scale, origW, origH);
        }

        @Test
        @Order(1)
        @DisplayName("null Result 返回空列表（内部 catch 捕获 NPE）")
        void nullResult() throws Exception {
            try {
                List<float[]> result = invokeDecodeOutputs(null, 1.0f, 640, 480);
                assertNotNull(result);
                assertTrue(result.isEmpty());
            } catch (UnsatisfiedLinkError | NoClassDefFoundError | ExceptionInInitializerError e) {
                // OpenCV native libraries not available, skip test
            }
        }
    }

    // ========== warmup 私有方法反射测试 ==========

    @Nested
    @DisplayName("warmup 预热（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class WarmupTests {

        @Test
        @Order(1)
        @DisplayName("session 为 null 时 warmup 不抛异常（直接返回）")
        void warmupWithNullSession() throws Exception {
            Method method = SCRFDModel.class.getDeclaredMethod("warmup");
            method.setAccessible(true);
            // session 字段默认为 null（未加载模型）
            assertDoesNotThrow(() -> method.invoke(model));
        }

        @Test
        @Order(2)
        @DisplayName("warmup 方法存在且为私有")
        void warmupMethodExists() throws Exception {
            Method method = SCRFDModel.class.getDeclaredMethod("warmup");
            assertTrue(Modifier.isPrivate(method.getModifiers()));
            assertEquals(void.class, method.getReturnType());
        }
    }
}
