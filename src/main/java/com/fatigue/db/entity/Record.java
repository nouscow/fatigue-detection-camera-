package com.fatigue.db.entity;

import java.time.LocalDateTime;

/**
 * 检测记录实体类 - 对应 records 表
 *
 * <p>
 * 存储每帧检测的原始数据，字段与 DetectionResult 对应。 通过 session_id 关联到所属会话。
 * </p>
 */
public class Record {

    private Long id;
    private Long sessionId;
    private LocalDateTime timestamp;
    private Integer faceCount;
    private Double primaryEar;
    private Boolean earValid;
    private Double fatigueIndex;
    private String fatigueState;
    private String quality;
    private Double confidence;

    public Record() {
        this.timestamp = LocalDateTime.now();
        this.faceCount = 0;
        this.earValid = true;
        this.fatigueIndex = 0.0;
        this.fatigueState = "NORMAL";
        this.confidence = 1.0;
    }

    /**
     * 从 DetectionResult 快速构建 Record。
     *
     * @param sessionId
     *            所属会话 ID
     * @param faceCount
     *            检测到的人脸数
     * @param avgEar
     *            平均 EAR 值
     * @param earValid
     *            EAR 是否有效
     * @param fatigueIndex
     *            疲劳指数
     * @param fatigueState
     *            疲劳状态名称
     * @param quality
     *            人脸质量等级名称
     * @param confidence
     *            置信度
     */
    public Record(Long sessionId, int faceCount, double avgEar, boolean earValid, double fatigueIndex,
            String fatigueState, String quality, double confidence) {
        this.sessionId = sessionId;
        this.timestamp = LocalDateTime.now();
        this.faceCount = faceCount;
        this.primaryEar = avgEar;
        this.earValid = earValid;
        this.fatigueIndex = fatigueIndex;
        this.fatigueState = fatigueState;
        this.quality = quality;
        this.confidence = confidence;
    }

    // ========== Getters & Setters ==========

    public Long getId() {
        return id;
    }
    public void setId(Long id) {
        this.id = id;
    }

    public Long getSessionId() {
        return sessionId;
    }
    public void setSessionId(Long sessionId) {
        this.sessionId = sessionId;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }
    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }

    public Integer getFaceCount() {
        return faceCount;
    }
    public void setFaceCount(Integer faceCount) {
        this.faceCount = faceCount;
    }

    public Double getPrimaryEar() {
        return primaryEar;
    }
    public void setPrimaryEar(Double primaryEar) {
        this.primaryEar = primaryEar;
    }

    public Boolean getEarValid() {
        return earValid;
    }
    public void setEarValid(Boolean earValid) {
        this.earValid = earValid;
    }

    public Double getFatigueIndex() {
        return fatigueIndex;
    }
    public void setFatigueIndex(Double fatigueIndex) {
        this.fatigueIndex = fatigueIndex;
    }

    public String getFatigueState() {
        return fatigueState;
    }
    public void setFatigueState(String fatigueState) {
        this.fatigueState = fatigueState;
    }

    public String getQuality() {
        return quality;
    }
    public void setQuality(String quality) {
        this.quality = quality;
    }

    public Double getConfidence() {
        return confidence;
    }
    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    @Override
    public String toString() {
        return String.format("Record{id=%d, session=%d, ear=%.3f, fatigue=%.1f, state='%s'}", id, sessionId,
                primaryEar != null ? primaryEar : 0.0, fatigueIndex, fatigueState);
    }
}
