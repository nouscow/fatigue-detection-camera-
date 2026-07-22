package com.fatigue.service;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.model.OcclusionHint;
import com.fatigue.service.pipeline.DetectionPipeline;
import com.fatigue.service.pipeline.PipelineResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 帧处理服务 — 封装 DetectionPipeline 之后的轻量后处理逻辑。
 *
 * <p>
 * 职责：
 * <ul>
 * <li>调用 DetectionPipeline 进行完整检测（含 EAR 平滑 + 疲劳判定）</li>
 * <li>遮挡提示判定（含防抖）</li>
 * <li>摄像头遮挡检测（暗帧计数）</li>
 * </ul>
 *
 * <p>
 * EAR 平滑、FatigueJudge 调用、人脸丢失超时重置均已下沉到 DetectionPipeline。
 * FrameProcessingService 只负责 Pipeline 结果到 UI 状态的桥接。
 *
 * <p>
 * 设计原则：Controller 只消费 FrameProcessingResult，不直接操作内部状态。
 */
public class FrameProcessingService {

    private static final Logger logger = LoggerFactory.getLogger(FrameProcessingService.class);

    private final DetectionPipeline detectionPipeline;
    private final AutoExposureService autoExposureService;

    // ========== 遮挡检测状态 ==========

    /** 遮挡提示当前状态 */
    private OcclusionHint currentOcclusionHint = OcclusionHint.NONE;

    /** 遮挡提示防抖计数器 */
    private int occlusionFrameCount = 0;
    private static final int OCCLUSION_DEBOUNCE_FRAMES = 5;

    /** 上一帧是否检测到人脸（用于区分"角度过大"和"人脸离开画面"） */
    private boolean prevFrameFaceDetected = false;

    /** 上一帧人脸质量（用于角度过大提示判定） */
    private FaceQuality prevFrameFaceQuality = FaceQuality.INVALID;

    /** 人脸消失后维持角度过大提示的最大帧数 */
    private int faceLostFrameCount = 0;
    private static final int ANGLE_HINT_MAX_FRAMES = 30;

    // ========== 摄像头遮挡检测 ==========

    /** 连续暗帧无人脸计数器 */
    private int consecutiveDarkNoFaceFrames = 0;
    private static final int CAMERA_OBSTRUCTION_THRESHOLD = 30;
    private static final double DARK_FRAME_BRIGHTNESS = 60.0;
    private boolean cameraObstructed = false;

    // ========== 帧计数 ==========

    private int frameCount = 0;

    /**
     * 构造帧处理服务。
     *
     * @param pipeline
     *            检测流水线（已包含 EAR 平滑 + 疲劳判定）
     * @param autoExposureService
     *            自动曝光服务（用于摄像头遮挡检测的亮度读取）
     */
    public FrameProcessingService(DetectionPipeline pipeline, AutoExposureService autoExposureService) {
        this.detectionPipeline = pipeline;
        this.autoExposureService = autoExposureService;
    }

    /**
     * 处理一帧：调用 Pipeline 检测 + 后处理（遮挡检测、摄像头遮挡检测）。
     *
     * @param frame
     *            摄像头原始帧（处理完成后由调用方释放）
     * @return 不可变的帧处理结果
     */
    public FrameProcessingResult processFrame(org.bytedeco.javacv.Frame frame) {
        // Step 1: Pipeline 检测（含 EAR 平滑 + 疲劳判定）
        PipelineResult pipelineResult = detectionPipeline.processFrame(frame);

        // Step 2: 提取 Pipeline 结果（疲劳状态已由 Pipeline 计算完毕）
        List<FaceLandmarks> faces = pipelineResult.getDetectedFaces();
        boolean faceDetected = !pipelineResult.isNoFace();
        double rawEar = pipelineResult.getAverageEar();
        boolean earValid = pipelineResult.isEarValid();
        double smoothedEar = pipelineResult.getSmoothedEar();
        FatigueState state = pipelineResult.getFatigueState();
        double fatigueIndex = pipelineResult.getFatigueIndex();
        double confidence = pipelineResult.getConfidence();
        double adaptiveThreshold = pipelineResult.getUsedThreshold();
        FaceLandmarks primaryFace = faceDetected ? faces.get(0) : null;

        // Step 3: 遮挡提示判定（含防抖）
        OcclusionHint hint = detectOcclusion(faceDetected, earValid, primaryFace);

        // Step 4: 摄像头遮挡检测
        if (!faceDetected) {
            detectCameraObstruction();
        } else {
            clearCameraObstruction();
        }

        // Step 5: 帧计数
        frameCount++;

        // Step 6: 周期性诊断日志（每 100 帧，减少 I/O 开销）
        if (frameCount % 100 == 0) {
            logDiagnostic(frameCount, faceDetected, rawEar, smoothedEar, earValid, state);
        }

        return new FrameProcessingResult(faces, rawEar, earValid, faceDetected, smoothedEar, state, fatigueIndex,
                confidence, adaptiveThreshold, currentOcclusionHint, cameraObstructed, pipelineResult, frameCount);
    }

    // ========== 内部方法 ==========

    /** 遮挡提示判定（含防抖） */
    private OcclusionHint detectOcclusion(boolean faceDetected, boolean earValid, FaceLandmarks primaryFace) {
        OcclusionHint frameHint;
        if (!faceDetected) {
            // 人脸消失时，根据上一帧质量判断是"角度过大"还是"离开画面"
            if (prevFrameFaceDetected && prevFrameFaceQuality != FaceQuality.INVALID) {
                // 上一帧有人脸且非 INVALID → 可能是角度过大导致检测丢失
                faceLostFrameCount++;
                if (faceLostFrameCount <= ANGLE_HINT_MAX_FRAMES) {
                    frameHint = OcclusionHint.FACE_ANGLE_TOO_LARGE;
                } else {
                    frameHint = OcclusionHint.NO_FACE;
                }
            } else {
                frameHint = OcclusionHint.NO_FACE;
                faceLostFrameCount++;
            }
        } else {
            faceLostFrameCount = 0;
            if (!earValid) {
                frameHint = OcclusionHint.EYES_OCCLUDED;
            } else if (primaryFace.getQuality() == FaceQuality.INVALID) {
                frameHint = OcclusionHint.NO_FACE;
            } else if (primaryFace.getQuality() == FaceQuality.LOW) {
                frameHint = OcclusionHint.LOW_QUALITY;
            } else {
                frameHint = OcclusionHint.NONE;
            }
        }

        // 更新上一帧状态
        prevFrameFaceDetected = faceDetected;
        if (faceDetected && primaryFace != null) {
            prevFrameFaceQuality = primaryFace.getQuality();
        }

        // 防抖：连续 N 帧才切换
        if (frameHint != OcclusionHint.NONE && frameHint != currentOcclusionHint) {
            occlusionFrameCount++;
            if (occlusionFrameCount >= OCCLUSION_DEBOUNCE_FRAMES) {
                currentOcclusionHint = frameHint;
                occlusionFrameCount = 0;
            }
        } else if (frameHint == OcclusionHint.NONE) {
            currentOcclusionHint = OcclusionHint.NONE;
            occlusionFrameCount = 0;
        }

        return currentOcclusionHint;
    }

    /** 摄像头遮挡检测：连续暗帧无人脸 */
    private void detectCameraObstruction() {
        double brightness = autoExposureService.getSmoothedBrightness();
        if (brightness < DARK_FRAME_BRIGHTNESS) {
            consecutiveDarkNoFaceFrames++;
            if (consecutiveDarkNoFaceFrames >= CAMERA_OBSTRUCTION_THRESHOLD && !cameraObstructed) {
                cameraObstructed = true;
                logger.warn("检测到摄像头可能被遮挡（连续 {} 帧暗帧无人脸，亮度={}）", consecutiveDarkNoFaceFrames,
                        String.format("%.1f", brightness));
            }
        } else {
            consecutiveDarkNoFaceFrames = 0;
            if (cameraObstructed) {
                cameraObstructed = false;
                logger.info("摄像头遮挡已解除（亮度恢复正常）");
            }
        }
    }

    /** 清除摄像头遮挡状态 */
    private void clearCameraObstruction() {
        consecutiveDarkNoFaceFrames = 0;
        if (cameraObstructed) {
            cameraObstructed = false;
            logger.info("摄像头遮挡已解除（检测到人脸）");
        }
    }

    /** 周期性诊断日志 */
    private void logDiagnostic(int frameCount, boolean faceDetected, double rawEar, double smoothedEar,
            boolean earValid, FatigueState state) {
        logger.debug("帧#{} | 人脸:{} | EAR原始:{} | EAR平滑:{} | earValid:{} | 疲劳:{} | 状态:{} | 亮度:{} | 曝光调整:{}", frameCount,
                faceDetected, String.format("%.4f", rawEar), String.format("%.4f", smoothedEar), earValid,
                String.format("%.1f", detectionPipeline.getFatigueJudge().getFatigueIndex()), state,
                String.format("%.1f", autoExposureService.getSmoothedBrightness()),
                com.fatigue.config.AppConfig.getInstance().getAutoExposureAdjustment());
    }

    // ========== 公共方法 ==========

    /** 重置所有状态（停止监测时调用） */
    public void reset() {
        occlusionFrameCount = 0;
        currentOcclusionHint = OcclusionHint.NONE;
        consecutiveDarkNoFaceFrames = 0;
        cameraObstructed = false;
        frameCount = 0;
        prevFrameFaceDetected = false;
        prevFrameFaceQuality = FaceQuality.INVALID;
        faceLostFrameCount = 0;
    }

    /** 获取当前遮挡提示状态 */
    public OcclusionHint getCurrentOcclusionHint() {
        return currentOcclusionHint;
    }

    /** 获取摄像头是否被遮挡 */
    public boolean isCameraObstructed() {
        return cameraObstructed;
    }

    /** 获取帧计数器 */
    public int getFrameCount() {
        return frameCount;
    }
}
