package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.model.OcclusionHint;
import com.fatigue.service.AutoExposureService;
import com.fatigue.service.FrameProcessingResult;
import com.fatigue.service.FrameProcessingService;
import com.fatigue.service.FatigueJudge;
import com.fatigue.service.pipeline.DetectionPipeline;
import com.fatigue.service.pipeline.PipelineResult;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * FrameProcessingService 单元测试
 *
 * <p>
 * 覆盖帧处理、遮挡防抖、摄像头遮挡检测、重置等逻辑。
 * </p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("FrameProcessingService 测试")
@TestMethodOrder(OrderAnnotation.class)
class FrameProcessingServiceTest {

    @Mock
    private DetectionPipeline pipeline;

    @Mock
    private AutoExposureService autoExposureService;

    @Mock
    private FatigueJudge fatigueJudge;

    private FrameProcessingService service;

    @BeforeEach
    void setUp() {
        // 确保 AppConfig 单例存在
        AppConfig.getInstance();
        service = new FrameProcessingService(pipeline, autoExposureService);
    }

    // ========== 基本帧处理 ==========

    @Nested
    @DisplayName("帧处理测试")
    @TestMethodOrder(OrderAnnotation.class)
    class FrameProcessingTest {

        @Test
        @Order(1)
        @DisplayName("processFrame：有人脸正常帧返回正确结果")
        void processFrame_normalFace_shouldReturnResult() {
            List<FaceLandmarks> faces = List.of(createMockFace(FaceQuality.HIGH));
            PipelineResult pr = createPipelineResult(faces, 0.3, true, FatigueState.NORMAL, 10.0);
            when(pipeline.processFrame(any())).thenReturn(pr);

            FrameProcessingResult result = service.processFrame(new org.bytedeco.javacv.Frame());

            assertTrue(result.isFaceDetected());
            assertEquals(0.3, result.getRawEar(), 1e-9);
            assertTrue(result.isEarValid());
            assertEquals(FatigueState.NORMAL, result.getFatigueState());
            assertEquals(1, service.getFrameCount());
        }

        @Test
        @Order(2)
        @DisplayName("processFrame：帧计数器递增")
        void processFrame_shouldIncrementFrameCount() {
            PipelineResult pr = createPipelineResult(List.of(createMockFace(FaceQuality.HIGH)),
                    0.3, true, FatigueState.NORMAL, 10.0);
            when(pipeline.processFrame(any())).thenReturn(pr);

            service.processFrame(new org.bytedeco.javacv.Frame());
            service.processFrame(new org.bytedeco.javacv.Frame());
            service.processFrame(new org.bytedeco.javacv.Frame());

            assertEquals(3, service.getFrameCount());
        }

        @Test
        @Order(3)
        @DisplayName("processFrame：无人脸帧")
        void processFrame_noFace_shouldReturnNoFace() {
            PipelineResult pr = PipelineResult.noFace();
            when(pipeline.processFrame(any())).thenReturn(pr);
            when(autoExposureService.getSmoothedBrightness()).thenReturn(128.0);

            FrameProcessingResult result = service.processFrame(new org.bytedeco.javacv.Frame());

            assertFalse(result.isFaceDetected());
        }
    }

    // ========== 遮挡检测 ==========

    @Nested
    @DisplayName("遮挡检测测试")
    @TestMethodOrder(OrderAnnotation.class)
    class OcclusionDetectionTest {

        @Test
        @Order(1)
        @DisplayName("初始状态：遮挡提示为 NONE")
        void initialState_occlusionHintNone() {
            assertEquals(OcclusionHint.NONE, service.getCurrentOcclusionHint());
        }

        @Test
        @Order(2)
        @DisplayName("遮挡防抖：连续5帧才切换状态")
        void occlusionDebounce_shouldWait5Frames() {
            // 前4帧无人脸，不应切换
            for (int i = 0; i < 4; i++) {
                PipelineResult pr = PipelineResult.noFace();
                when(pipeline.processFrame(any())).thenReturn(pr);
                when(autoExposureService.getSmoothedBrightness()).thenReturn(128.0);
                service.processFrame(new org.bytedeco.javacv.Frame());
            }
            assertEquals(OcclusionHint.NONE, service.getCurrentOcclusionHint());

            // 第5帧应切换
            PipelineResult pr = PipelineResult.noFace();
            when(pipeline.processFrame(any())).thenReturn(pr);
            when(autoExposureService.getSmoothedBrightness()).thenReturn(128.0);
            service.processFrame(new org.bytedeco.javacv.Frame());
            // 防抖后应切换到 NO_FACE
            assertEquals(OcclusionHint.NO_FACE, service.getCurrentOcclusionHint());
        }

        @Test
        @Order(3)
        @DisplayName("遮挡恢复：检测到正常人脸后立即恢复 NONE")
        void occlusionRecovery_normalFace_shouldResetToNone() {
            // 先建立 NO_FACE 状态
            for (int i = 0; i < 6; i++) {
                PipelineResult pr = PipelineResult.noFace();
                when(pipeline.processFrame(any())).thenReturn(pr);
                when(autoExposureService.getSmoothedBrightness()).thenReturn(128.0);
                service.processFrame(new org.bytedeco.javacv.Frame());
            }
            assertEquals(OcclusionHint.NO_FACE, service.getCurrentOcclusionHint());

            // 恢复正常人脸
            PipelineResult pr = createPipelineResult(List.of(createMockFace(FaceQuality.HIGH)),
                    0.3, true, FatigueState.NORMAL, 10.0);
            when(pipeline.processFrame(any())).thenReturn(pr);
            service.processFrame(new org.bytedeco.javacv.Frame());
            assertEquals(OcclusionHint.NONE, service.getCurrentOcclusionHint());
        }

        @Test
        @Order(4)
        @DisplayName("低质量人脸：返回 LOW_QUALITY 提示")
        void lowQualityFace_shouldShowLowQualityHint() {
            // 先建立正常状态
            PipelineResult normalPr = createPipelineResult(List.of(createMockFace(FaceQuality.HIGH)),
                    0.3, true, FatigueState.NORMAL, 10.0);
            when(pipeline.processFrame(any())).thenReturn(normalPr);
            service.processFrame(new org.bytedeco.javacv.Frame());

            // 连续5帧低质量人脸
            for (int i = 0; i < 5; i++) {
                PipelineResult pr = createPipelineResult(List.of(createMockFace(FaceQuality.LOW)),
                        0.3, true, FatigueState.NORMAL, 10.0);
                when(pipeline.processFrame(any())).thenReturn(pr);
                service.processFrame(new org.bytedeco.javacv.Frame());
            }
            assertEquals(OcclusionHint.LOW_QUALITY, service.getCurrentOcclusionHint());
        }
    }

    // ========== 摄像头遮挡检测 ==========

    @Nested
    @DisplayName("摄像头遮挡检测")
    @TestMethodOrder(OrderAnnotation.class)
    class CameraObstructionTest {

        @Test
        @Order(1)
        @DisplayName("初始状态：摄像头未被遮挡")
        void initialState_cameraNotObstructed() {
            assertFalse(service.isCameraObstructed());
        }

        @Test
        @Order(2)
        @DisplayName("连续30帧暗帧无人脸：触发摄像头遮挡")
        void cameraObstruction_30DarkFrames_shouldTrigger() {
            for (int i = 0; i < 30; i++) {
                PipelineResult pr = PipelineResult.noFace();
                when(pipeline.processFrame(any())).thenReturn(pr);
                when(autoExposureService.getSmoothedBrightness()).thenReturn(30.0); // < 60
                service.processFrame(new org.bytedeco.javacv.Frame());
            }
            assertTrue(service.isCameraObstructed());
        }

        @Test
        @Order(3)
        @DisplayName("亮度恢复：遮挡解除")
        void cameraObstruction_brightnessRecovers_shouldClear() {
            // 触发遮挡
            for (int i = 0; i < 30; i++) {
                PipelineResult pr = PipelineResult.noFace();
                when(pipeline.processFrame(any())).thenReturn(pr);
                when(autoExposureService.getSmoothedBrightness()).thenReturn(30.0);
                service.processFrame(new org.bytedeco.javacv.Frame());
            }
            assertTrue(service.isCameraObstructed());

            // 亮度恢复
            PipelineResult pr = PipelineResult.noFace();
            when(pipeline.processFrame(any())).thenReturn(pr);
            when(autoExposureService.getSmoothedBrightness()).thenReturn(150.0); // > 60
            service.processFrame(new org.bytedeco.javacv.Frame());
            assertFalse(service.isCameraObstructed());
        }

        @Test
        @Order(4)
        @DisplayName("检测到人脸：清除摄像头遮挡")
        void cameraObstruction_faceDetected_shouldClear() {
            // 触发遮挡
            for (int i = 0; i < 30; i++) {
                PipelineResult pr = PipelineResult.noFace();
                when(pipeline.processFrame(any())).thenReturn(pr);
                when(autoExposureService.getSmoothedBrightness()).thenReturn(30.0);
                service.processFrame(new org.bytedeco.javacv.Frame());
            }
            assertTrue(service.isCameraObstructed());

            // 检测到人脸
            PipelineResult pr = createPipelineResult(List.of(createMockFace(FaceQuality.HIGH)),
                    0.3, true, FatigueState.NORMAL, 10.0);
            when(pipeline.processFrame(any())).thenReturn(pr);
            service.processFrame(new org.bytedeco.javacv.Frame());
            assertFalse(service.isCameraObstructed());
        }

        @Test
        @Order(5)
        @DisplayName("亮度高于阈值但无人脸：不触发遮挡")
        void cameraObstruction_brightNoFace_shouldNotTrigger() {
            for (int i = 0; i < 35; i++) {
                PipelineResult pr = PipelineResult.noFace();
                when(pipeline.processFrame(any())).thenReturn(pr);
                when(autoExposureService.getSmoothedBrightness()).thenReturn(100.0); // > 60
                service.processFrame(new org.bytedeco.javacv.Frame());
            }
            assertFalse(service.isCameraObstructed());
        }
    }

    // ========== 重置 ==========

    @Nested
    @DisplayName("重置测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ResetTest {

        @Test
        @Order(1)
        @DisplayName("reset：清除所有状态")
        void reset_shouldClearAll() {
            // 建立一些状态
            for (int i = 0; i < 5; i++) {
                PipelineResult pr = PipelineResult.noFace();
                when(pipeline.processFrame(any())).thenReturn(pr);
                when(autoExposureService.getSmoothedBrightness()).thenReturn(128.0);
                service.processFrame(new org.bytedeco.javacv.Frame());
            }

            service.reset();

            assertEquals(0, service.getFrameCount());
            assertEquals(OcclusionHint.NONE, service.getCurrentOcclusionHint());
            assertFalse(service.isCameraObstructed());
        }
    }

    // ========== 辅助方法 ==========

    private FaceLandmarks createMockFace(FaceQuality quality) {
        List<FaceLandmarks.Point> points = new ArrayList<>();
        for (int i = 0; i < 478; i++) {
            points.add(new FaceLandmarks.Point(0.5, 0.5, 0.0));
        }
        FaceLandmarks face = new FaceLandmarks(points, 640, 480);
        face.setQuality(quality);
        return face;
    }

    private PipelineResult createPipelineResult(List<FaceLandmarks> faces, double avgEar, boolean earValid,
            FatigueState state, double fatigueIndex) {
        FaceQuality quality = faces.isEmpty() ? FaceQuality.INVALID : faces.get(0).getQuality();
        return new PipelineResult(faces, avgEar, earValid, quality, fatigueIndex, state, 0.2, 1.0,
                avgEar, null, null);
    }
}
