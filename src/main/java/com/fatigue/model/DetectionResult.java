package com.fatigue.model;

import java.util.Collections;
import java.util.List;

/**
 * 单次检测结果封装 - 替代直接在Controller中传递多个分散的值
 *
 * <p>
 * 此类用于封装从原始视频帧到疲劳判定的完整检测流程的输出， 包含人脸关键点、EAR值、质量评估和疲劳状态等所有关键信息。
 * </p>
 *
 * <p>
 * 使用场景：
 * <ul>
 * <li>DetectionPipeline.processFrame() 的返回值</li>
 * <li>MainController 接收处理结果并更新UI</li>
 * <li>单元测试中验证检测流程的正确性</li>
 * </ul>
 */
public class DetectionResult {

    /** 检测到的人脸列表（可能为空） */
    private final List<FaceLandmarks> detectedFaces;

    /** 平均EAR值（-1表示无效） */
    private final double averageEar;

    /** EAR值是否有效（>= 0） */
    private final boolean earValid;

    /** 整体人脸质量等级 */
    private final FaceQuality overallQuality;

    /** 当前疲劳指数（0-100） */
    private final double fatigueIndex;

    /** 当前疲劳状态 */
    private final FatigueState fatigueState;

    /** 检测时间戳（毫秒） */
    private final long timestamp;

    /**
     * 构造完整的检测结果。
     *
     * @param faces
     *            检测到的人脸列表
     * @param avgEar
     *            平均EAR值（-1表示无效）
     * @param valid
     *            EAR值是否有效
     * @param quality
     *            整体人脸质量
     * @param fatigueIdx
     *            疲劳指数（0-100）
     * @param state
     *            疲劳状态
     */
    public DetectionResult(List<FaceLandmarks> faces, double avgEar, boolean valid, FaceQuality quality,
            double fatigueIdx, FatigueState state) {
        this.detectedFaces = faces != null ? Collections.unmodifiableList(faces) : Collections.emptyList();
        this.averageEar = avgEar;
        this.earValid = valid;
        this.overallQuality = quality != null ? quality : FaceQuality.INVALID;
        this.fatigueIndex = fatigueIdx;
        this.fatigueState = state != null ? state : FatigueState.NORMAL;
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * 创建无人脸检测的结果。
     */
    public static DetectionResult noFace() {
        return new DetectionResult(Collections.emptyList(), -1.0, false, FaceQuality.INVALID, 0.0, FatigueState.NORMAL);
    }

    /**
     * 获取检测到的人脸列表。
     *
     * @return 不可变的人脸列表，未检测到时为空列表
     */
    public List<FaceLandmarks> getDetectedFaces() {
        return detectedFaces;
    }

    /**
     * 获取平均EAR值。
     *
     * @return EAR值，-1表示无效（双眼都不可见或关键点异常）
     */
    public double getAverageEar() {
        return averageEar;
    }

    /**
     * 判断EAR值是否有效。
     *
     * @return true 表示EAR值可用于疲劳判定
     */
    public boolean isEarValid() {
        return earValid;
    }

    /**
     * 获取整体人脸质量等级。
     *
     * @return 质量等级（HIGH/MEDIUM/LOW/INVALID）
     */
    public FaceQuality getOverallQuality() {
        return overallQuality;
    }

    /**
     * 获取当前疲劳指数。
     *
     * @return 0-100的疲劳指数，值越高越疲劳
     */
    public double getFatigueIndex() {
        return fatigueIndex;
    }

    /**
     * 获取当前疲劳状态。
     *
     * @return 疲劳状态枚举（NORMAL/YELLOW/RED）
     */
    public FatigueState getFatigueState() {
        return fatigueState;
    }

    /**
     * 获取检测时间戳。
     *
     * @return 毫秒级时间戳
     */
    public long getTimestamp() {
        return timestamp;
    }

    /**
     * 判断是否检测到人脸。
     *
     * @return true 表示至少检测到一张人脸
     */
    public boolean hasFace() {
        return !detectedFaces.isEmpty();
    }

    /**
     * 获取最佳质量的人脸（用于单脸模式）。
     *
     * @return 质量最高的人脸，未检测到时返回null
     */
    public FaceLandmarks getBestFace() {
        if (detectedFaces.isEmpty()) {
            return null;
        }
        // 按质量排序，返回最高质量的
        return detectedFaces.stream().max((a, b) -> Integer.compare(b.getQuality().ordinal(), a.getQuality().ordinal()))
                .orElse(detectedFaces.get(0));
    }

    @Override
    public String toString() {
        return String.format("DetectionResult{faces=%d, ear=%.3f, valid=%s, quality=%s, fatigue=%.1f, state=%s}",
                detectedFaces.size(), averageEar, earValid, overallQuality, fatigueIndex, fatigueState.getLabel());
    }
}
