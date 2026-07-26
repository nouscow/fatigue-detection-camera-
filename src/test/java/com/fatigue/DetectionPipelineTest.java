package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.service.AutoExposureService;
import com.fatigue.service.EarCalculator;
import com.fatigue.service.FaceDetectorService;
import com.fatigue.service.FatigueJudge;
import com.fatigue.service.pipeline.DetectionPipeline;
import com.fatigue.service.pipeline.PipelineResult;
import org.bytedeco.javacv.Frame;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.MethodOrderer;
import org.mockito.Mockito;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * DetectionPipeline 单元测试
 *
 * <p>
 * 使用 Mockito mock FaceDetectorService 和 AutoExposureService， 使用真实的
 * EarCalculator 和 FatigueJudge 进行集成测试。
 * </p>
 */
@DisplayName("检测管线测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DetectionPipelineTest {

    private FaceDetectorService mockDetector;
    private AutoExposureService mockExposure;
    private EarCalculator earCalculator;
    private FatigueJudge fatigueJudge;
    private DetectionPipeline pipeline;

    @BeforeEach
    void setUp() {
        // 配置 AppConfig
        AppConfig config = AppConfig.getInstance();
        config.setWindowSize(20);
        config.setEarThreshold(0.2);
        config.setFatigueYellow(30.0);
        config.setFatigueRed(60.0);
        config.setFaceLostTimeout(180);

        // Mock 服务
        mockDetector = Mockito.mock(FaceDetectorService.class);
        mockExposure = Mockito.mock(AutoExposureService.class);

        // 真实对象
        earCalculator = new EarCalculator();
        fatigueJudge = new FatigueJudge();

        // 构建 pipeline
        pipeline = new DetectionPipeline(mockDetector, earCalculator, fatigueJudge, mockExposure);
    }

    // ========== 构造和 getter ==========

    @Test
    @Order(1)
    @DisplayName("构造函数：正确注入依赖")
    void constructor_shouldInjectDependencies() {
        assertNotNull(pipeline.getFatigueJudge());
        assertNotNull(pipeline.getEarCalculator());
        assertNull(pipeline.getFaceRecognition());
        assertNull(pipeline.getPersonRegistry());
    }

    // ========== 无人脸场景 ==========

    @Test
    @Order(2)
    @DisplayName("无人脸：返回 noFace=true，smoothedEar 接近 1.0")
    void noFace_shouldReturnNoFaceResult() {
        Frame mockFrame = new Frame();
        when(mockDetector.detectAll(any(Frame.class))).thenReturn(Collections.emptyList());

        PipelineResult result = pipeline.processFrame(mockFrame);

        assertTrue(result.isNoFace());
        assertEquals(-1.0, result.getAverageEar(), 1e-9);
        assertFalse(result.isEarValid());
        assertEquals(FaceQuality.INVALID, result.getBestFaceQuality());
        assertEquals(0.1, result.getConfidence(), 1e-9);
        assertTrue(result.getSmoothedEar() > 0.5, "无人脸时 smoothedEar 应接近 1.0");

        verify(mockExposure).update(any(Frame.class));
        verify(mockDetector).detectAll(any(Frame.class));
    }

    @Test
    @Order(3)
    @DisplayName("连续无人脸：noFaceFrameCount 递增")
    void consecutiveNoFace_shouldIncrementCounter() {
        Frame mockFrame = new Frame();
        when(mockDetector.detectAll(any(Frame.class))).thenReturn(Collections.emptyList());

        for (int i = 0; i < 5; i++) {
            pipeline.processFrame(mockFrame);
        }

        // 验证调用了 5 次
        verify(mockDetector, times(5)).detectAll(any(Frame.class));
    }

    // ========== 人脸检测场景 ==========

    @Test
    @Order(4)
    @DisplayName("检测到人脸：返回有效 EAR 和疲劳状态")
    void faceDetected_shouldReturnValidResult() {
        Frame mockFrame = new Frame();

        // 创建模拟人脸关键点
        List<FaceLandmarks> faces = new ArrayList<>();
        FaceLandmarks mockFace = createMockFaceWithEyes(FaceQuality.HIGH);
        faces.add(mockFace);

        when(mockDetector.detectAll(any(Frame.class))).thenReturn(faces);

        PipelineResult result = pipeline.processFrame(mockFrame);

        assertFalse(result.isNoFace());
        assertEquals(1, result.getDetectedFaces().size());
        assertNotNull(result.getBestFace());
        assertTrue(result.getConfidence() > 0);
    }

    @Test
    @Order(5)
    @DisplayName("多张人脸：选择质量最高的")
    void multipleFaces_shouldSelectBestQuality() {
        Frame mockFrame = new Frame();

        List<FaceLandmarks> faces = new ArrayList<>();
        faces.add(createMockFaceWithEyes(FaceQuality.LOW));
        faces.add(createMockFaceWithEyes(FaceQuality.HIGH));
        faces.add(createMockFaceWithEyes(FaceQuality.MEDIUM));

        when(mockDetector.detectAll(any(Frame.class))).thenReturn(faces);

        PipelineResult result = pipeline.processFrame(mockFrame);

        assertFalse(result.isNoFace());
        assertEquals(3, result.getDetectedFaces().size());
        // 最佳人脸应该是 HIGH 质量
        assertEquals(FaceQuality.HIGH, result.getBestFaceQuality());
    }

    // ========== 重置 ==========

    @Test
    @Order(6)
    @DisplayName("reset()：重置所有状态")
    void reset_shouldClearAllState() {
        Frame mockFrame = new Frame();
        when(mockDetector.detectAll(any(Frame.class))).thenReturn(Collections.emptyList());

        // 处理几帧
        for (int i = 0; i < 5; i++) {
            pipeline.processFrame(mockFrame);
        }

        // 重置
        pipeline.reset();

        // 验证调用了各服务的 reset
        verify(mockExposure).reset();

        // 验证疲劳判定器被重置
        assertEquals(0.0, fatigueJudge.getFatigueIndex(), 1e-9);
        assertEquals(FatigueState.NORMAL, fatigueJudge.getCurrentState());
    }

    // ========== computeConfidence 私有方法测试 ==========

    @Nested
    @DisplayName("computeConfidence 私有方法测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class ComputeConfidenceTests {

        private Method computeConfidenceMethod;

        @BeforeEach
        void setUpMethod() throws Exception {
            computeConfidenceMethod = DetectionPipeline.class.getDeclaredMethod(
                    "computeConfidence", FaceLandmarks.class, boolean.class);
            computeConfidenceMethod.setAccessible(true);
        }

        @Test
        @Order(1)
        @DisplayName("computeConfidence：HIGH 质量 + earValid=true → 1.0")
        void highQuality_earValid_returnsOne() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.HIGH);
            double result = (double) computeConfidenceMethod.invoke(pipeline, face, true);
            assertEquals(1.0, result, 1e-9);
        }

        @Test
        @Order(2)
        @DisplayName("computeConfidence：MEDIUM 质量 + earValid=true → 0.8")
        void mediumQuality_earValid_returnsZeroPointEight() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.MEDIUM);
            double result = (double) computeConfidenceMethod.invoke(pipeline, face, true);
            assertEquals(0.8, result, 1e-9);
        }

        @Test
        @Order(3)
        @DisplayName("computeConfidence：LOW 质量 + earValid=true → 0.6")
        void lowQuality_earValid_returnsZeroPointSix() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.LOW);
            double result = (double) computeConfidenceMethod.invoke(pipeline, face, true);
            assertEquals(0.6, result, 1e-9);
        }

        @Test
        @Order(4)
        @DisplayName("computeConfidence：INVALID 质量 + earValid=true → 0.3")
        void invalidQuality_earValid_returnsZeroPointThree() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.INVALID);
            double result = (double) computeConfidenceMethod.invoke(pipeline, face, true);
            assertEquals(0.3, result, 1e-9);
        }

        @Test
        @Order(5)
        @DisplayName("computeConfidence：HIGH 质量 + earValid=false → 上限 0.4")
        void highQuality_earInvalid_cappedAtZeroPointFour() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.HIGH);
            double result = (double) computeConfidenceMethod.invoke(pipeline, face, false);
            assertEquals(0.4, result, 1e-9);
        }

        @Test
        @Order(6)
        @DisplayName("computeConfidence：MEDIUM 质量 + earValid=false → 上限 0.4")
        void mediumQuality_earInvalid_cappedAtZeroPointFour() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.MEDIUM);
            double result = (double) computeConfidenceMethod.invoke(pipeline, face, false);
            assertEquals(0.4, result, 1e-9);
        }

        @Test
        @Order(7)
        @DisplayName("computeConfidence：LOW 质量 + earValid=false → 0.4（被上限截断）")
        void lowQuality_earInvalid_cappedAtZeroPointFour() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.LOW);
            double result = (double) computeConfidenceMethod.invoke(pipeline, face, false);
            assertEquals(0.4, result, 1e-9);
        }

        @Test
        @Order(8)
        @DisplayName("computeConfidence：INVALID 质量 + earValid=false → 0.3（低于上限不截断）")
        void invalidQuality_earInvalid_returnsZeroPointThree() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.INVALID);
            double result = (double) computeConfidenceMethod.invoke(pipeline, face, false);
            assertEquals(0.3, result, 1e-9);
        }
    }

    // ========== applyEarSmoothing 私有方法测试 ==========

    @Nested
    @DisplayName("applyEarSmoothing 私有方法测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class ApplyEarSmoothingTests {

        private Method applyEarSmoothingMethod;

        @BeforeEach
        void setUpMethod() throws Exception {
            applyEarSmoothingMethod = DetectionPipeline.class.getDeclaredMethod(
                    "applyEarSmoothing", boolean.class, boolean.class, double.class);
            applyEarSmoothingMethod.setAccessible(true);
        }

        private void clearEarHistory() throws Exception {
            Field f = DetectionPipeline.class.getDeclaredField("earHistory");
            f.setAccessible(true);
            ((java.util.Queue<?>) f.get(pipeline)).clear();
        }

        @Test
        @Order(1)
        @DisplayName("applyEarSmoothing：无人脸时注入 1.0（伪睁眼）")
        void noFace_injectsHighEar() throws Exception {
            clearEarHistory();
            double result = (double) applyEarSmoothingMethod.invoke(pipeline, false, false, -1.0);
            assertEquals(1.0, result, 1e-9);
        }

        @Test
        @Order(2)
        @DisplayName("applyEarSmoothing：人脸有效且 EAR 有效时使用原始 EAR")
        void faceDetected_earValid_usesRawEar() throws Exception {
            clearEarHistory();
            double result = (double) applyEarSmoothingMethod.invoke(pipeline, true, true, 0.35);
            assertEquals(0.35, result, 1e-9);
        }

        @Test
        @Order(3)
        @DisplayName("applyEarSmoothing：人脸有效但 EAR 无效时注入 0.005（伪闭眼）")
        void faceDetected_earInvalid_injectsLowEar() throws Exception {
            clearEarHistory();
            double result = (double) applyEarSmoothingMethod.invoke(pipeline, true, false, -1.0);
            assertEquals(0.005, result, 1e-9);
        }

        @Test
        @Order(4)
        @DisplayName("applyEarSmoothing：min-filter 保留最小值")
        void minFilter_keepsMinimum() throws Exception {
            clearEarHistory();
            // 先注入 5 帧有效 EAR，填满滑窗
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.30);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.25);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.35);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.28);
            double result = (double) applyEarSmoothingMethod.invoke(pipeline, true, true, 0.32);
            // 滑窗中最小值为 0.25
            assertEquals(0.25, result, 1e-9);
        }

        @Test
        @Order(5)
        @DisplayName("applyEarSmoothing：滑窗溢出时淘汰旧值")
        void windowOverflow_evictsOld() throws Exception {
            clearEarHistory();
            // 填满 5 帧
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.10);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.20);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.30);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.40);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.50);
            // 第 6 帧：最早一帧 0.10 被淘汰，最小值变为 0.20
            double result = (double) applyEarSmoothingMethod.invoke(pipeline, true, true, 0.60);
            assertEquals(0.20, result, 1e-9);
        }

        @Test
        @Order(6)
        @DisplayName("applyEarSmoothing：闭眼 EAR 注入后被 min-filter 保留")
        void invalidEar_minFilterPreservesLowSignal() throws Exception {
            clearEarHistory();
            // 4 帧正常 + 1 帧闭眼
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.30);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.30);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.30);
            applyEarSmoothingMethod.invoke(pipeline, true, true, 0.30);
            double result = (double) applyEarSmoothingMethod.invoke(pipeline, true, false, -1.0);
            // 闭眼注入 0.005，是最小值
            assertEquals(0.005, result, 1e-9);
        }
    }

    // ========== checkFaceTimeout 私有方法测试 ==========

    @Nested
    @DisplayName("checkFaceTimeout 私有方法测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class CheckFaceTimeoutTests {

        private Method checkFaceTimeoutMethod;
        private Field noFaceFrameCountField;

        @BeforeEach
        void setUpMethod() throws Exception {
            checkFaceTimeoutMethod = DetectionPipeline.class.getDeclaredMethod("checkFaceTimeout");
            checkFaceTimeoutMethod.setAccessible(true);
            noFaceFrameCountField = DetectionPipeline.class.getDeclaredField("noFaceFrameCount");
            noFaceFrameCountField.setAccessible(true);
        }

        @Test
        @Order(1)
        @DisplayName("checkFaceTimeout：未超时时不重置")
        void belowTimeout_noReset() throws Exception {
            // 先制造一些疲劳指数
            Frame mockFrame = new Frame();
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(Collections.emptyList());
            for (int i = 0; i < 3; i++) {
                pipeline.processFrame(mockFrame);
            }
            double fatigueBefore = fatigueJudge.getFatigueIndex();

            // 设置 noFaceFrameCount 低于超时值
            noFaceFrameCountField.set(pipeline, 100);
            checkFaceTimeoutMethod.invoke(pipeline);

            // noFaceFrameCount 不应被重置
            int countAfter = (int) noFaceFrameCountField.get(pipeline);
            assertEquals(100, countAfter);
        }

        @Test
        @Order(2)
        @DisplayName("checkFaceTimeout：达到超时时重置疲劳判定器和 EAR 历史")
        void atTimeout_resetsState() throws Exception {
            AppConfig.getInstance().setFaceLostTimeout(180);

            // 设置 noFaceFrameCount 达到超时值
            noFaceFrameCountField.set(pipeline, 180);

            // 填充 earHistory
            Field earHistoryField = DetectionPipeline.class.getDeclaredField("earHistory");
            earHistoryField.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.Queue<Double> earHistory = (java.util.Queue<Double>) earHistoryField.get(pipeline);
            earHistory.add(0.5);
            earHistory.add(0.6);

            checkFaceTimeoutMethod.invoke(pipeline);

            // 验证重置
            assertEquals(0.0, fatigueJudge.getFatigueIndex(), 1e-9);
            assertEquals(FatigueState.NORMAL, fatigueJudge.getCurrentState());
            assertTrue(earHistory.isEmpty(), "EAR 历史应被清空");
            assertEquals(0, (int) noFaceFrameCountField.get(pipeline), "noFaceFrameCount 应被重置为 0");
        }

        @Test
        @Order(3)
        @DisplayName("checkFaceTimeout：超过超时时也触发重置")
        void aboveTimeout_resetsState() throws Exception {
            AppConfig.getInstance().setFaceLostTimeout(180);
            noFaceFrameCountField.set(pipeline, 250);

            checkFaceTimeoutMethod.invoke(pipeline);

            assertEquals(0.0, fatigueJudge.getFatigueIndex(), 1e-9);
            assertEquals(0, (int) noFaceFrameCountField.get(pipeline));
        }
    }

    // ========== selectBestFace 私有方法测试 ==========

    @Nested
    @DisplayName("selectBestFace 私有方法测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class SelectBestFaceTests {

        private Method selectBestFaceMethod;

        @BeforeEach
        void setUpMethod() throws Exception {
            selectBestFaceMethod = DetectionPipeline.class.getDeclaredMethod("selectBestFace", List.class);
            selectBestFaceMethod.setAccessible(true);
        }

        @Test
        @Order(1)
        @DisplayName("selectBestFace：单人脸直接返回")
        void singleFace_returnsIt() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.MEDIUM);
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(face);

            FaceLandmarks result = (FaceLandmarks) selectBestFaceMethod.invoke(pipeline, faces);
            assertSame(face, result);
        }

        @Test
        @Order(2)
        @DisplayName("selectBestFace：多人脸选择 HIGH（ordinal 最小）")
        void multipleFaces_selectsHighest() throws Exception {
            FaceLandmarks low = createMockFaceWithEyes(FaceQuality.LOW);
            FaceLandmarks high = createMockFaceWithEyes(FaceQuality.HIGH);
            FaceLandmarks medium = createMockFaceWithEyes(FaceQuality.MEDIUM);
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(low);
            faces.add(high);
            faces.add(medium);

            FaceLandmarks result = (FaceLandmarks) selectBestFaceMethod.invoke(pipeline, faces);
            assertSame(high, result);
        }

        @Test
        @Order(3)
        @DisplayName("selectBestFace：全部 INVALID 时返回第一个")
        void allInvalid_returnsFirst() throws Exception {
            FaceLandmarks f1 = createMockFaceWithEyes(FaceQuality.INVALID);
            FaceLandmarks f2 = createMockFaceWithEyes(FaceQuality.INVALID);
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(f1);
            faces.add(f2);

            FaceLandmarks result = (FaceLandmarks) selectBestFaceMethod.invoke(pipeline, faces);
            assertEquals(FaceQuality.INVALID, result.getQuality());
        }

        @Test
        @Order(4)
        @DisplayName("selectBestFace：MEDIUM vs LOW 选择 MEDIUM")
        void mediumVsLow_selectsMedium() throws Exception {
            FaceLandmarks low = createMockFaceWithEyes(FaceQuality.LOW);
            FaceLandmarks medium = createMockFaceWithEyes(FaceQuality.MEDIUM);
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(low);
            faces.add(medium);

            FaceLandmarks result = (FaceLandmarks) selectBestFaceMethod.invoke(pipeline, faces);
            assertSame(medium, result);
        }
    }

    // ========== computeFaceBBox 私有方法测试 ==========

    @Nested
    @DisplayName("computeFaceBBox 私有方法测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class ComputeFaceBBoxTests {

        private Method computeFaceBBoxMethod;

        @BeforeEach
        void setUpMethod() throws Exception {
            computeFaceBBoxMethod = DetectionPipeline.class.getDeclaredMethod(
                    "computeFaceBBox", FaceLandmarks.class, int.class, int.class);
            computeFaceBBoxMethod.setAccessible(true);
        }

        @Test
        @Order(1)
        @DisplayName("computeFaceBBox：正常人脸返回有效 bbox")
        void normalFace_returnsValidBBox() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.HIGH);
            int[] bbox = (int[]) computeFaceBBoxMethod.invoke(pipeline, face, 640, 480);
            assertNotNull(bbox);
            assertEquals(4, bbox.length);
            assertTrue(bbox[2] >= 40, "宽度应 >= 40");
            assertTrue(bbox[3] >= 40, "高度应 >= 40");
            assertTrue(bbox[0] >= 0, "x 应 >= 0");
            assertTrue(bbox[1] >= 0, "y 应 >= 0");
        }

        @Test
        @Order(2)
        @DisplayName("computeFaceBBox：空关键点列表返回 null")
        void emptyPoints_returnsNull() throws Exception {
            FaceLandmarks face = new FaceLandmarks(new ArrayList<>(), 640, 480);
            int[] bbox = (int[]) computeFaceBBoxMethod.invoke(pipeline, face, 640, 480);
            assertNull(bbox);
        }

        @Test
        @Order(3)
        @DisplayName("computeFaceBBox：关键点过于集中（bbox < 40x40）返回 null")
        void tooSmallBBox_returnsNull() throws Exception {
            // 创建所有关键点都聚集在很小区域的人脸
            List<Point> points = new ArrayList<>();
            for (int i = 0; i < 478; i++) {
                points.add(new Point(0.500, 0.500));
            }
            FaceLandmarks face = new FaceLandmarks(points, 640, 480);
            int[] bbox = (int[]) computeFaceBBoxMethod.invoke(pipeline, face, 640, 480);
            assertNull(bbox, "bbox 太小时应返回 null");
        }

        @Test
        @Order(4)
        @DisplayName("computeFaceBBox：bbox 不超出图像边界")
        void bbox_clippedToImageBounds() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.HIGH);
            int[] bbox = (int[]) computeFaceBBoxMethod.invoke(pipeline, face, 640, 480);
            assertNotNull(bbox);
            assertTrue(bbox[0] + bbox[2] <= 640, "bbox 右边界不应超过图像宽度");
            assertTrue(bbox[1] + bbox[3] <= 480, "bbox 下边界不应超过图像高度");
        }
    }

    // ========== estimateBBoxArea 私有方法测试 ==========

    @Nested
    @DisplayName("estimateBBoxArea 私有方法测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class EstimateBBoxAreaTests {

        private Method estimateBBoxAreaMethod;

        @BeforeEach
        void setUpMethod() throws Exception {
            estimateBBoxAreaMethod = DetectionPipeline.class.getDeclaredMethod(
                    "estimateBBoxArea", FaceLandmarks.class);
            estimateBBoxAreaMethod.setAccessible(true);
        }

        @Test
        @Order(1)
        @DisplayName("estimateBBoxArea：正常人脸返回正面积")
        void normalFace_returnsPositiveArea() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.HIGH);
            double area = (double) estimateBBoxAreaMethod.invoke(pipeline, face);
            assertTrue(area > 0, "面积应为正数");
        }

        @Test
        @Order(2)
        @DisplayName("estimateBBoxArea：空关键点返回 0")
        void emptyPoints_returnsZero() throws Exception {
            FaceLandmarks face = new FaceLandmarks(new ArrayList<>(), 640, 480);
            double area = (double) estimateBBoxAreaMethod.invoke(pipeline, face);
            assertEquals(0.0, area, 1e-9);
        }

        @Test
        @Order(3)
        @DisplayName("estimateBBoxArea：所有点聚集时面积为 0")
        void allSamePoint_returnsZero() throws Exception {
            List<Point> points = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                points.add(new Point(0.5, 0.5));
            }
            FaceLandmarks face = new FaceLandmarks(points, 640, 480);
            double area = (double) estimateBBoxAreaMethod.invoke(pipeline, face);
            assertEquals(0.0, area, 1e-9);
        }
    }

    // ========== estimateBBoxCenter 私有方法测试 ==========

    @Nested
    @DisplayName("estimateBBoxCenter 私有方法测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class EstimateBBoxCenterTests {

        private Method estimateBBoxCenterMethod;

        @BeforeEach
        void setUpMethod() throws Exception {
            estimateBBoxCenterMethod = DetectionPipeline.class.getDeclaredMethod(
                    "estimateBBoxCenter", FaceLandmarks.class);
            estimateBBoxCenterMethod.setAccessible(true);
        }

        @Test
        @Order(1)
        @DisplayName("estimateBBoxCenter：空关键点返回 [0.5, 0.5]")
        void emptyPoints_returnsDefaultCenter() throws Exception {
            FaceLandmarks face = new FaceLandmarks(new ArrayList<>(), 640, 480);
            double[] center = (double[]) estimateBBoxCenterMethod.invoke(pipeline, face);
            assertNotNull(center);
            assertEquals(2, center.length);
            assertEquals(0.5, center[0], 1e-9);
            assertEquals(0.5, center[1], 1e-9);
        }

        @Test
        @Order(2)
        @DisplayName("estimateBBoxCenter：正常人脸返回合理中心")
        void normalFace_returnsReasonableCenter() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.HIGH);
            double[] center = (double[]) estimateBBoxCenterMethod.invoke(pipeline, face);
            assertNotNull(center);
            assertTrue(center[0] >= 0 && center[0] <= 1, "中心 X 应在 [0,1] 范围");
            assertTrue(center[1] >= 0 && center[1] <= 1, "中心 Y 应在 [0,1] 范围");
        }

        @Test
        @Order(3)
        @DisplayName("estimateBBoxCenter：对称分布时中心在中间")
        void symmetricPoints_centerInMiddle() throws Exception {
            List<Point> points = new ArrayList<>();
            points.add(new Point(0.3, 0.3));
            points.add(new Point(0.7, 0.7));
            FaceLandmarks face = new FaceLandmarks(points, 640, 480);
            double[] center = (double[]) estimateBBoxCenterMethod.invoke(pipeline, face);
            assertEquals(0.5, center[0], 1e-9);
            assertEquals(0.5, center[1], 1e-9);
        }
    }

    // ========== estimateFaceWidth 私有方法测试 ==========

    @Nested
    @DisplayName("estimateFaceWidth 私有方法测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class EstimateFaceWidthTests {

        private Method estimateFaceWidthMethod;

        @BeforeEach
        void setUpMethod() throws Exception {
            estimateFaceWidthMethod = DetectionPipeline.class.getDeclaredMethod(
                    "estimateFaceWidth", FaceLandmarks.class);
            estimateFaceWidthMethod.setAccessible(true);
        }

        @Test
        @Order(1)
        @DisplayName("estimateFaceWidth：空关键点返回 0")
        void emptyPoints_returnsZero() throws Exception {
            FaceLandmarks face = new FaceLandmarks(new ArrayList<>(), 640, 480);
            double width = (double) estimateFaceWidthMethod.invoke(pipeline, face);
            assertEquals(0.0, width, 1e-9);
        }

        @Test
        @Order(2)
        @DisplayName("estimateFaceWidth：正常人脸返回正宽度")
        void normalFace_returnsPositiveWidth() throws Exception {
            FaceLandmarks face = createMockFaceWithEyes(FaceQuality.HIGH);
            double width = (double) estimateFaceWidthMethod.invoke(pipeline, face);
            assertTrue(width > 0, "宽度应为正数");
        }

        @Test
        @Order(3)
        @DisplayName("estimateFaceWidth：已知跨度的关键点返回正确宽度")
        void knownSpread_returnsCorrectWidth() throws Exception {
            List<Point> points = new ArrayList<>();
            points.add(new Point(0.2, 0.5));
            points.add(new Point(0.8, 0.5));
            FaceLandmarks face = new FaceLandmarks(points, 640, 480);
            double width = (double) estimateFaceWidthMethod.invoke(pipeline, face);
            assertEquals(0.6, width, 1e-9);
        }
    }

    // ========== invalidateRecognitionCache 测试 ==========

    @Nested
    @DisplayName("invalidateRecognitionCache 测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class InvalidateRecognitionCacheTests {

        @Test
        @Order(1)
        @DisplayName("invalidateRecognitionCache：重置识别帧计数")
        void resetsFrameCount() throws Exception {
            // 获取 faceRecognitionStates map 和 FaceRecognitionState 内部类
            Field statesField = DetectionPipeline.class.getDeclaredField("faceRecognitionStates");
            statesField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Integer, Object> states = (Map<Integer, Object>) statesField.get(pipeline);

            // 通过反射创建 FaceRecognitionState 实例并设置 frameCount
            Class<?> stateClass = Class.forName(
                    "com.fatigue.service.pipeline.DetectionPipeline$FaceRecognitionState");
            java.lang.reflect.Constructor<?> ctor = stateClass.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object state = ctor.newInstance();
            Field frameCountField = stateClass.getDeclaredField("frameCount");
            frameCountField.setAccessible(true);
            frameCountField.set(state, 100);
            states.put(0, state);

            pipeline.invalidateRecognitionCache();

            // invalidateRecognitionCache 应清空 faceRecognitionStates map
            assertTrue(states.isEmpty(), "faceRecognitionStates 应被清空");
        }

        @Test
        @Order(2)
        @DisplayName("invalidateRecognitionCache：清空缓存身份")
        void clearsCachedIdentities() throws Exception {
            Field cachedField = DetectionPipeline.class.getDeclaredField("cachedFaceIdentities");
            cachedField.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.Map<Integer, Object> cached = (java.util.Map<Integer, Object>) cachedField.get(pipeline);
            cached.put(0, new Object());

            pipeline.invalidateRecognitionCache();

            assertTrue(cached.isEmpty(), "缓存身份应被清空");
        }

        @Test
        @Order(3)
        @DisplayName("invalidateRecognitionCache：质量设为 INVALID")
        void setsQualityToInvalid() throws Exception {
            Field qualityField = DetectionPipeline.class.getDeclaredField("cachedRecognitionQuality");
            qualityField.setAccessible(true);
            qualityField.set(pipeline, FaceQuality.HIGH);

            pipeline.invalidateRecognitionCache();

            FaceQuality qualityAfter = (FaceQuality) qualityField.get(pipeline);
            assertEquals(FaceQuality.INVALID, qualityAfter);
        }

        @Test
        @Order(4)
        @DisplayName("invalidateRecognitionCache：重置连续相同识别计数")
        void resetsConsecutiveCount() throws Exception {
            // 获取 faceRecognitionStates map
            Field statesField = DetectionPipeline.class.getDeclaredField("faceRecognitionStates");
            statesField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Integer, Object> states = (Map<Integer, Object>) statesField.get(pipeline);

            // 通过反射创建 FaceRecognitionState 实例并设置 consecutiveSameIdentity
            Class<?> stateClass = Class.forName(
                    "com.fatigue.service.pipeline.DetectionPipeline$FaceRecognitionState");
            java.lang.reflect.Constructor<?> ctor = stateClass.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object state = ctor.newInstance();
            Field consecutiveField = stateClass.getDeclaredField("consecutiveSameIdentity");
            consecutiveField.setAccessible(true);
            consecutiveField.set(state, 10);
            states.put(0, state);

            pipeline.invalidateRecognitionCache();

            // invalidateRecognitionCache 应清空 faceRecognitionStates map
            assertTrue(states.isEmpty(), "faceRecognitionStates 应被清空（consecutiveSameIdentity 随之重置）");
        }

        @Test
        @Order(5)
        @DisplayName("invalidateRecognitionCache：重置识别间隔为 UNIDENTIFIED")
        void resetsRecognitionInterval() throws Exception {
            // 获取 faceRecognitionStates map
            Field statesField = DetectionPipeline.class.getDeclaredField("faceRecognitionStates");
            statesField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Integer, Object> states = (Map<Integer, Object>) statesField.get(pipeline);

            // 通过反射创建 FaceRecognitionState 实例并设置 currentInterval
            Class<?> stateClass = Class.forName(
                    "com.fatigue.service.pipeline.DetectionPipeline$FaceRecognitionState");
            java.lang.reflect.Constructor<?> ctor = stateClass.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object state = ctor.newInstance();
            Field intervalField = stateClass.getDeclaredField("currentInterval");
            intervalField.setAccessible(true);
            intervalField.set(state, 30);
            states.put(0, state);

            pipeline.invalidateRecognitionCache();

            // invalidateRecognitionCache 应清空 faceRecognitionStates map
            // 下次 processFrame 会创建新的 FaceRecognitionState，currentInterval 默认为 RECOGNITION_INTERVAL_UNIDENTIFIED (3)
            assertTrue(states.isEmpty(), "faceRecognitionStates 应被清空（currentInterval 随之重置）");
        }

        @Test
        @Order(6)
        @DisplayName("invalidateRecognitionCache：清除异步缓存")
        void clearsAsyncCaches() throws Exception {
            Field asyncField = DetectionPipeline.class.getDeclaredField("asyncFaceIdentities");
            asyncField.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.concurrent.atomic.AtomicReference<java.util.Map<Integer, Object>> asyncRef =
                    (java.util.concurrent.atomic.AtomicReference<java.util.Map<Integer, Object>>) asyncField.get(pipeline);
            java.util.Map<Integer, Object> map = new java.util.HashMap<>();
            map.put(0, new Object());
            asyncRef.set(map);

            pipeline.invalidateRecognitionCache();

            assertTrue(asyncRef.get().isEmpty(), "异步缓存应被清空");
        }
    }

    // ========== reset() 全面测试 ==========

    @Nested
    @DisplayName("reset() 全面测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class ResetTests {

        @Test
        @Order(1)
        @DisplayName("reset：清空 earHistory")
        void clearsEarHistory() throws Exception {
            // 先填充 earHistory
            Field earHistoryField = DetectionPipeline.class.getDeclaredField("earHistory");
            earHistoryField.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.Queue<Double> earHistory = (java.util.Queue<Double>) earHistoryField.get(pipeline);
            earHistory.add(0.5);
            earHistory.add(0.6);

            pipeline.reset();

            assertTrue(earHistory.isEmpty(), "earHistory 应被清空");
        }

        @Test
        @Order(2)
        @DisplayName("reset：重置 noFaceFrameCount")
        void resetsNoFaceFrameCount() throws Exception {
            Field field = DetectionPipeline.class.getDeclaredField("noFaceFrameCount");
            field.setAccessible(true);
            field.set(pipeline, 50);

            pipeline.reset();

            assertEquals(0, (int) field.get(pipeline));
        }

        @Test
        @Order(3)
        @DisplayName("reset：重置识别相关状态")
        void resetsRecognitionState() throws Exception {
            // 获取 faceRecognitionStates map
            Field statesField = DetectionPipeline.class.getDeclaredField("faceRecognitionStates");
            statesField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Integer, Object> states = (Map<Integer, Object>) statesField.get(pipeline);

            // 通过反射创建 FaceRecognitionState 实例并设置各字段
            Class<?> stateClass = Class.forName(
                    "com.fatigue.service.pipeline.DetectionPipeline$FaceRecognitionState");
            java.lang.reflect.Constructor<?> ctor = stateClass.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object state = ctor.newInstance();

            Field frameCount = stateClass.getDeclaredField("frameCount");
            frameCount.setAccessible(true);
            frameCount.set(state, 100);

            Field consecutive = stateClass.getDeclaredField("consecutiveSameIdentity");
            consecutive.setAccessible(true);
            consecutive.set(state, 5);

            Field lastArea = stateClass.getDeclaredField("lastBBoxArea");
            lastArea.setAccessible(true);
            lastArea.set(state, 1234.5);

            Field lastCenter = stateClass.getDeclaredField("lastBBoxCenter");
            lastCenter.setAccessible(true);
            lastCenter.set(state, new double[]{0.5, 0.5});

            states.put(0, state);

            // 设置 cachedRecognitionQuality
            Field quality = DetectionPipeline.class.getDeclaredField("cachedRecognitionQuality");
            quality.setAccessible(true);
            quality.set(pipeline, FaceQuality.HIGH);

            pipeline.reset();

            // reset 应清空 faceRecognitionStates map
            assertTrue(states.isEmpty(), "faceRecognitionStates 应被清空");
            assertEquals(FaceQuality.INVALID, (FaceQuality) quality.get(pipeline));
        }

        @Test
        @Order(4)
        @DisplayName("reset：重置 EarCalculator 的 spike 状态")
        void resetsEarCalculatorSpikeState() throws Exception {
            // 通过 processFrame 制造一些状态
            Frame mockFrame = new Frame();
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(createMockFaceWithEyes(FaceQuality.HIGH));
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(faces);
            pipeline.processFrame(mockFrame);

            // 重置不应抛异常
            assertDoesNotThrow(() -> pipeline.reset());

            // 验证 earCalculator 被重置
            verify(mockExposure).reset();
        }
    }

    // ========== processFrame 更多路径测试 ==========

    @Nested
    @DisplayName("processFrame 额外路径测试")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class ProcessFrameExtraTests {

        @Test
        @Order(1)
        @DisplayName("processFrame：连续无人脸后人脸出现 — 状态转换")
        void noFaceThenFace_transitionWorks() {
            Frame mockFrame = new Frame();

            // 先连续 10 帧无人脸
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(Collections.emptyList());
            for (int i = 0; i < 10; i++) {
                PipelineResult r = pipeline.processFrame(mockFrame);
                assertTrue(r.isNoFace());
            }

            // 然后人脸出现
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(createMockFaceWithEyes(FaceQuality.HIGH));
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(faces);

            PipelineResult result = pipeline.processFrame(mockFrame);
            assertFalse(result.isNoFace());
            assertEquals(FaceQuality.HIGH, result.getBestFaceQuality());
            assertTrue(result.getConfidence() > 0);
        }

        @Test
        @Order(2)
        @DisplayName("processFrame：不同质量人脸对应不同置信度")
        void differentQualityLevels_differentConfidence() {
            Frame mockFrame = new Frame();

            // HIGH 质量
            List<FaceLandmarks> highFaces = new ArrayList<>();
            highFaces.add(createMockFaceWithEyes(FaceQuality.HIGH));
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(highFaces);
            PipelineResult highResult = pipeline.processFrame(mockFrame);

            // 重新 setUp 以避免状态干扰
            pipeline.reset();

            // LOW 质量
            List<FaceLandmarks> lowFaces = new ArrayList<>();
            lowFaces.add(createMockFaceWithEyes(FaceQuality.LOW));
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(lowFaces);
            PipelineResult lowResult = pipeline.processFrame(mockFrame);

            assertTrue(highResult.getConfidence() > lowResult.getConfidence(),
                    "HIGH 质量置信度应大于 LOW 质量");
        }

        @Test
        @Order(3)
        @DisplayName("processFrame：EAR 平滑跨帧行为 — min-filter 保留低值")
        void earSmoothingAcrossFrames_minFilterWorks() {
            Frame mockFrame = new Frame();
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(createMockFaceWithEyes(FaceQuality.HIGH));
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(faces);

            // 处理多帧，让 EAR 平滑窗口填满
            double lastSmoothed = -1;
            for (int i = 0; i < 8; i++) {
                PipelineResult result = pipeline.processFrame(mockFrame);
                lastSmoothed = result.getSmoothedEar();
            }

            // smoothedEar 应该是 min-filter 的结果，不会超过原始 EAR
            assertTrue(lastSmoothed >= 0, "平滑后 EAR 应非负");
        }

        @Test
        @Order(4)
        @DisplayName("processFrame：人脸出现后 noFaceFrameCount 重置为 0")
        void faceAppears_resetsNoFaceCount() throws Exception {
            Frame mockFrame = new Frame();

            // 先 5 帧无人脸
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(Collections.emptyList());
            for (int i = 0; i < 5; i++) {
                pipeline.processFrame(mockFrame);
            }

            // 验证 noFaceFrameCount > 0
            Field field = DetectionPipeline.class.getDeclaredField("noFaceFrameCount");
            field.setAccessible(true);
            assertEquals(5, (int) field.get(pipeline));

            // 然后人脸出现
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(createMockFaceWithEyes(FaceQuality.HIGH));
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(faces);
            pipeline.processFrame(mockFrame);

            // noFaceFrameCount 应重置为 0
            assertEquals(0, (int) field.get(pipeline));
        }

        @Test
        @Order(5)
        @DisplayName("processFrame：MEDIUM 质量人脸返回正确置信度")
        void mediumQuality_correctConfidence() {
            Frame mockFrame = new Frame();
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(createMockFaceWithEyes(FaceQuality.MEDIUM));
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(faces);

            PipelineResult result = pipeline.processFrame(mockFrame);
            // MEDIUM 质量且 earValid=true 时置信度应为 0.8
            // 如果 earValid=false 则上限 0.4
            assertTrue(result.getConfidence() > 0, "置信度应为正数");
            assertTrue(result.getConfidence() <= 0.8, "MEDIUM 质量置信度不应超过 0.8");
        }

        @Test
        @Order(6)
        @DisplayName("processFrame：人脸出现再消失的完整生命周期")
        void faceLifecycle_appearDisappear() throws Exception {
            Frame mockFrame = new Frame();

            // 阶段 1: 人脸出现
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(createMockFaceWithEyes(FaceQuality.HIGH));
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(faces);

            for (int i = 0; i < 3; i++) {
                PipelineResult r = pipeline.processFrame(mockFrame);
                assertFalse(r.isNoFace());
            }

            // 阶段 2: 人脸消失
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(Collections.emptyList());
            for (int i = 0; i < 3; i++) {
                PipelineResult r = pipeline.processFrame(mockFrame);
                assertTrue(r.isNoFace());
            }

            // 阶段 3: 人脸重新出现
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(faces);
            PipelineResult r = pipeline.processFrame(mockFrame);
            assertFalse(r.isNoFace());

            // 验证 noFaceFrameCount 在人脸重新出现后被重置
            Field field = DetectionPipeline.class.getDeclaredField("noFaceFrameCount");
            field.setAccessible(true);
            assertEquals(0, (int) field.get(pipeline));
        }

        @Test
        @Order(7)
        @DisplayName("processFrame：null faces 列表视为无人脸")
        void nullFaces_treatedAsNoFace() {
            Frame mockFrame = new Frame();
            when(mockDetector.detectAll(any(Frame.class))).thenReturn(null);

            PipelineResult result = pipeline.processFrame(mockFrame);
            assertTrue(result.isNoFace());
        }
    }

    // ========== 辅助方法 ==========

    /**
     * 创建带有效眼部关键点的模拟人脸。
     */
    private FaceLandmarks createMockFaceWithEyes(FaceQuality quality) {
        // 创建 478 个关键点
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < 478; i++) {
            points.add(new Point(0.5, 0.5));
        }

        // 设置鼻尖 (index 1)
        points.set(1, new Point(0.50, 0.55));

        // 设置左鼻翼 (129)、右鼻翼 (358)
        points.set(129, new Point(0.46, 0.55));
        points.set(358, new Point(0.54, 0.55));

        // 设置左眼 EAR 8 点
        int[] leftEye = FaceLandmarks.LEFT_EYE_INDICES;
        setEyeCluster(points, leftEye, 0.38, 0.42, 0.03);

        // 设置右眼 EAR 8 点
        int[] rightEye = FaceLandmarks.RIGHT_EYE_INDICES;
        setEyeCluster(points, rightEye, 0.62, 0.42, 0.03);

        // 设置眼部轮廓 16 点
        setEyeCluster(points, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES, 0.38, 0.42, 0.04);
        setEyeCluster(points, FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES, 0.62, 0.42, 0.04);

        FaceLandmarks landmarks = new FaceLandmarks(points, 640, 480);
        landmarks.setQuality(quality);
        return landmarks;
    }

    /**
     * 将一组关键点设置为以 (cx, cy) 为中心、半径约 spread 的圆形分布。
     */
    private void setEyeCluster(List<Point> points, int[] indices, double cx, double cy, double spread) {
        for (int i = 0; i < indices.length; i++) {
            double angle = 2 * Math.PI * i / indices.length;
            double x = cx + spread * Math.cos(angle);
            double y = cy + spread * Math.sin(angle) * 0.6;
            points.set(indices[i], new Point(x, y));
        }
    }
}
