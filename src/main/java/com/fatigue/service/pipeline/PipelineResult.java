package com.fatigue.service.pipeline;

import com.fatigue.db.entity.Person;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 检测流水线处理结果 - DetectionPipeline.processFrame() 的返回值
 *
 * <p>
 * 此类封装了从原始帧到疲劳判定的完整流程输出， 包含所有UI更新所需的数据，避免在Controller中分散访问多个Service。
 * </p>
 *
 * <p>
 * 与 DetectionResult 的区别：
 * <ul>
 * <li>DetectionResult: 纯数据模型，可用于报告、持久化等场景</li>
 * <li>PipelineResult: 面向UI更新的即时结果，包含更多调试信息</li>
 * </ul>
 */
public class PipelineResult {

    /** 检测到的人脸列表 */
    private final List<FaceLandmarks> detectedFaces;

    /** 平均EAR值（-1表示无效） */
    private final double averageEar;

    /** EAR值是否有效 */
    private final boolean earValid;

    /** 最佳人脸的质量等级 */
    private final FaceQuality bestFaceQuality;

    /** 当前疲劳指数（0-100） */
    private final double fatigueIndex;

    /** 当前疲劳状态 */
    private final FatigueState fatigueState;

    /** 使用的EAR阈值（用于调试） */
    private final double usedThreshold;

    /** 置信度（用于加权计算） */
    private final double confidence;

    /** 平滑后的 EAR 值（min-filter） */
    private final double smoothedEar;

    /** 是否无人脸 */
    private final boolean noFace;

    /** 识别到的人员（bestFace 单脸识别结果，向后兼容） */
    private final Person identifiedPerson;

    /** 所有人脸的识别结果：faceIndex → Person（可能为 null 表示未识别） */
    private final Map<Integer, Person> faceIdentities;

    // ========== 新增特征 (2026-07) ==========

    /** MAR（Mouth Aspect Ratio），-1 表示无效 */
    private final double mar;

    /** 本会话哈欠总数 */
    private final int yawnCount;

    /** 当前帧是否正在哈欠 */
    private final boolean isYawning;

    /** 头部姿态 [yaw, pitch, roll]（角度制），null 表示不可估计 */
    private final double[] headPose;

    /** 视线方向 [gazeX, gazeY]，null 表示不可估计 */
    private final double[] gaze;

    /** 左眉-眼间距（归一化） */
    private final double leftBrowEyeDist;

    /** 右眉-眼间距（归一化） */
    private final double rightBrowEyeDist;

    /**
     * 构造流水线结果（兼容旧代码，无人脸识别）。
     */
    public PipelineResult(List<FaceLandmarks> faces, double avgEar, boolean valid, FaceQuality quality,
            double fatigueIdx, FatigueState state, double threshold, double conf) {
        this(faces, avgEar, valid, quality, fatigueIdx, state, threshold, conf, 0.0, null, null);
    }

    /**
     * 构造流水线结果（仅 bestFace 单脸识别，向后兼容）。
     *
     * @param person
     *            识别到的人员（可为 null）
     */
    public PipelineResult(List<FaceLandmarks> faces, double avgEar, boolean valid, FaceQuality quality,
            double fatigueIdx, FatigueState state, double threshold, double conf, Person person) {
        this(faces, avgEar, valid, quality, fatigueIdx, state, threshold, conf, 0.0, person, null);
    }

    /**
     * 构造流水线结果（含多脸识别结果）。
     *
     * @param faces
     *            检测到的人脸列表
     * @param avgEar
     *            平均EAR值
     * @param valid
     *            EAR是否有效
     * @param quality
     *            最佳人脸质量
     * @param fatigueIdx
     *            疲劳指数
     * @param state
     *            疲劳状态
     * @param threshold
     *            使用的EAR阈值
     * @param conf
     *            置信度
     * @param smoothedEar
     *            平滑后的EAR值（min-filter）
     * @param person
     *            最佳人脸识别到的人员（可为 null）
     * @param faceIdentities
     *            所有人脸识别结果映射（faceIndex → Person），可为 null
     */
    public PipelineResult(List<FaceLandmarks> faces, double avgEar, boolean valid, FaceQuality quality,
            double fatigueIdx, FatigueState state, double threshold, double conf, double smoothedEar, Person person,
            Map<Integer, Person> faceIdentities) {
        this(faces, avgEar, valid, quality, fatigueIdx, state, threshold, conf, smoothedEar, person,
                faceIdentities, -1, 0, false, null, null, 0, 0);
    }

    /**
     * 完整构造方法（含所有特征）。
     */
    public PipelineResult(List<FaceLandmarks> faces, double avgEar, boolean valid, FaceQuality quality,
            double fatigueIdx, FatigueState state, double threshold, double conf, double smoothedEar, Person person,
            Map<Integer, Person> faceIdentities,
            double mar, int yawnCount, boolean isYawning,
            double[] headPose, double[] gaze,
            double leftBrowEyeDist, double rightBrowEyeDist) {
        this.detectedFaces = faces != null
                ? Collections.unmodifiableList(new java.util.ArrayList<>(faces))
                : Collections.emptyList();
        this.averageEar = avgEar;
        this.earValid = valid;
        this.bestFaceQuality = quality != null ? quality : FaceQuality.INVALID;
        this.fatigueIndex = fatigueIdx;
        this.fatigueState = state != null ? state : FatigueState.NORMAL;
        this.usedThreshold = threshold;
        this.confidence = conf;
        this.smoothedEar = smoothedEar;
        this.noFace = faces == null || faces.isEmpty();
        this.identifiedPerson = person;
        this.faceIdentities = faceIdentities != null
                ? Collections.unmodifiableMap(new HashMap<>(faceIdentities))
                : Collections.emptyMap();
        this.mar = mar;
        this.yawnCount = yawnCount;
        this.isYawning = isYawning;
        this.headPose = headPose;
        this.gaze = gaze;
        this.leftBrowEyeDist = leftBrowEyeDist;
        this.rightBrowEyeDist = rightBrowEyeDist;
    }

    /**
     * 创建无人脸的结果。
     */
    public static PipelineResult noFace() {
        return new PipelineResult(Collections.emptyList(), -1.0, false, FaceQuality.INVALID, 0.0, FatigueState.NORMAL,
                0.0, 0.0, 0.0, null, null,
                -1, 0, false, null, null, 0, 0);
    }

    /**
     * 创建异常兜底的空结果。
     *
     * <p>
     * 当检测管线发生未预期异常时返回此结果， 保证 UI 层始终能收到有效的 PipelineResult 而不会崩溃。
     * </p>
     */
    public static PipelineResult empty() {
        return new PipelineResult(Collections.emptyList(), -1.0, false, FaceQuality.INVALID, 0.0, FatigueState.NORMAL,
                0.0, 0.0, 0.0, null, null,
                -1, 0, false, null, null, 0, 0);
    }

    // ========== Getters ==========

    public List<FaceLandmarks> getDetectedFaces() {
        return detectedFaces;
    }

    public double getAverageEar() {
        return averageEar;
    }

    public boolean isEarValid() {
        return earValid;
    }

    public FaceQuality getBestFaceQuality() {
        return bestFaceQuality;
    }

    public double getFatigueIndex() {
        return fatigueIndex;
    }

    public FatigueState getFatigueState() {
        return fatigueState;
    }

    public double getUsedThreshold() {
        return usedThreshold;
    }

    public double getConfidence() {
        return confidence;
    }

    public double getSmoothedEar() {
        return smoothedEar;
    }

    public boolean isNoFace() {
        return noFace;
    }

    public Person getIdentifiedPerson() {
        // 向后兼容：优先返回 bestFace（index=0）的识别结果
        return faceIdentities.getOrDefault(0, identifiedPerson);
    }

    /**
     * 获取所有人脸的识别结果映射（faceIndex → Person）。
     *
     * @return 不可修改的识别结果映射，key 为人脸索引（0 基）
     */
    public Map<Integer, Person> getFaceIdentities() {
        return faceIdentities;
    }

    // ========== 新增特征 Getters ==========

    public double getMar() {
        return mar;
    }

    public int getYawnCount() {
        return yawnCount;
    }

    public boolean isYawning() {
        return isYawning;
    }

    /** 头部姿态 [yaw, pitch, roll]（角度制），可能为 null */
    public double[] getHeadPose() {
        return headPose;
    }

    public double getHeadYaw() {
        return headPose != null ? headPose[0] : 0;
    }

    public double getHeadPitch() {
        return headPose != null ? headPose[1] : 0;
    }

    public double getHeadRoll() {
        return headPose != null ? headPose[2] : 0;
    }

    /** 视线方向 [gazeX, gazeY]，可能为 null */
    public double[] getGaze() {
        return gaze;
    }

    public double getGazeX() {
        return gaze != null ? gaze[0] : 0;
    }

    public double getGazeY() {
        return gaze != null ? gaze[1] : 0;
    }

    public double getLeftBrowEyeDist() {
        return leftBrowEyeDist;
    }

    public double getRightBrowEyeDist() {
        return rightBrowEyeDist;
    }

    // ========== 综合状态判断 ==========

    /** 判断是否正在低头/甩头（头部姿态异常） */
    public boolean isHeadTilted(double yawThreshold, double pitchThreshold) {
        if (headPose == null) return false;
        return Math.abs(headPose[0]) > yawThreshold || Math.abs(headPose[1]) > pitchThreshold;
    }

    /**
     * 获取指定索引人脸的识别结果。
     *
     * @param faceIndex
     *            人脸索引（0 基）
     * @return 识别到的人员，未识别或不存在返回 null
     */
    public Person getIdentifiedPersonFor(int faceIndex) {
        return faceIdentities.get(faceIndex);
    }

    /**
     * 获取最佳质量的人脸（用于绘制）。
     */
    public FaceLandmarks getBestFace() {
        if (detectedFaces.isEmpty()) {
            return null;
        }
        return detectedFaces.stream().min((a, b) -> Integer.compare(a.getQuality().ordinal(), b.getQuality().ordinal()))
                .orElse(detectedFaces.get(0));
    }

    /**
     * 判断是否为重度疲劳状态。
     */
    public boolean isRedState() {
        return fatigueState == FatigueState.RED;
    }

    /**
     * 判断是否为轻度疲劳状态。
     */
    public boolean isYellowState() {
        return fatigueState == FatigueState.YELLOW;
    }

    /**
     * 判断是否为正常状态。
     */
    public boolean isNormalState() {
        return fatigueState == FatigueState.NORMAL;
    }

    @Override
    public String toString() {
        String pose = headPose != null ? String.format("yaw=%.1f,pitch=%.1f,roll=%.1f", headPose[0], headPose[1], headPose[2]) : "none";
        return String.format("PipelineResult{faces=%d, ear=%.3f, mar=%.3f, quality=%s, fatigue=%.1f, state=%s, pose=[%s]}",
                detectedFaces.size(), averageEar, mar, bestFaceQuality, fatigueIndex, fatigueState.getLabel(), pose);
    }
}
