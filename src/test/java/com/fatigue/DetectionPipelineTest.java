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
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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
    @DisplayName("构造函数：正确注入依赖")
    void constructor_shouldInjectDependencies() {
        assertNotNull(pipeline.getFatigueJudge());
        assertNotNull(pipeline.getEarCalculator());
        assertNull(pipeline.getFaceRecognition());
        assertNull(pipeline.getPersonRegistry());
    }

    // ========== 无人脸场景 ==========

    @Test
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
