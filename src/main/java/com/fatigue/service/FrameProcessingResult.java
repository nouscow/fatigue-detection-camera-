package com.fatigue.service;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FatigueState;
import com.fatigue.model.OcclusionHint;
import com.fatigue.service.pipeline.PipelineResult;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 帧处理结果 — FrameProcessingService.processFrame() 的不可变返回值。
 *
 * <p>
 * 封装了从原始帧到疲劳判定的完整后处理输出， 包含 Controller 进行 UI 更新、告警触发、会话记录所需的全部数据。
 * </p>
 */
public class FrameProcessingResult {

    private final List<FaceLandmarks> faces;
    private final double rawEar;
    private final boolean earValid;
    private final boolean faceDetected;
    private final double smoothedEar;
    private final FatigueState fatigueState;
    private final double fatigueIndex;
    private final double confidence;
    private final double adaptiveThreshold;
    private final OcclusionHint occlusionHint;
    private final boolean cameraObstructed;
    private final PipelineResult pipelineResult;
    private final int frameCount;

    public FrameProcessingResult(List<FaceLandmarks> faces, double rawEar, boolean earValid, boolean faceDetected,
            double smoothedEar, FatigueState fatigueState, double fatigueIndex, double confidence,
            double adaptiveThreshold, OcclusionHint occlusionHint, boolean cameraObstructed,
            PipelineResult pipelineResult, int frameCount) {
        this.faces = faces != null ? Collections.unmodifiableList(faces) : Collections.emptyList();
        this.rawEar = rawEar;
        this.earValid = earValid;
        this.faceDetected = faceDetected;
        this.smoothedEar = smoothedEar;
        this.fatigueState = fatigueState != null ? fatigueState : FatigueState.NORMAL;
        this.fatigueIndex = fatigueIndex;
        this.confidence = confidence;
        this.adaptiveThreshold = adaptiveThreshold;
        this.occlusionHint = occlusionHint != null ? occlusionHint : OcclusionHint.NONE;
        this.cameraObstructed = cameraObstructed;
        this.pipelineResult = pipelineResult;
        this.frameCount = frameCount;
    }

    // ========== Getters ==========

    public List<FaceLandmarks> getFaces() {
        return faces;
    }
    public double getRawEar() {
        return rawEar;
    }
    public boolean isEarValid() {
        return earValid;
    }
    public boolean isFaceDetected() {
        return faceDetected;
    }
    public double getSmoothedEar() {
        return smoothedEar;
    }
    public FatigueState getFatigueState() {
        return fatigueState;
    }
    public double getFatigueIndex() {
        return fatigueIndex;
    }
    public double getConfidence() {
        return confidence;
    }
    public double getAdaptiveThreshold() {
        return adaptiveThreshold;
    }
    public OcclusionHint getOcclusionHint() {
        return occlusionHint;
    }
    public boolean isCameraObstructed() {
        return cameraObstructed;
    }
    public PipelineResult getPipelineResult() {
        return pipelineResult;
    }
    public int getFrameCount() {
        return frameCount;
    }

    /** 获取主脸（faces 列表第一个），无人脸时返回 null */
    public FaceLandmarks getPrimaryFace() {
        return faces.isEmpty() ? null : faces.get(0);
    }

    /** 获取所有人脸的识别结果映射 */
    public Map<Integer, com.fatigue.db.entity.Person> getFaceIdentities() {
        return pipelineResult != null ? pipelineResult.getFaceIdentities() : Collections.emptyMap();
    }
}
