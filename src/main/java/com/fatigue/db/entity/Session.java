package com.fatigue.db.entity;

import java.time.LocalDateTime;

/**
 * 监测会话实体类 - 对应 sessions 表
 *
 * <p>
 * 存储一次完整监测会话的聚合统计数据， 字段与 FatigueReport 对应。
 * </p>
 */
public class Session {

    private Long id;
    private Long personId;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long durationSeconds;
    private Double maxFatigueIndex;
    private Double avgFatigueIndex;
    private Integer totalBlinkCount;
    private String finalState;
    private Long redDurationSeconds;
    private Long yellowDurationSeconds;
    private Long normalDurationSeconds;
    private Long totalFaceDetections;
    private Long noFaceFrameCount;
    private LocalDateTime createdAt;

    public Session() {
        this.startTime = LocalDateTime.now();
        this.durationSeconds = 0L;
        this.maxFatigueIndex = 0.0;
        this.avgFatigueIndex = 0.0;
        this.totalBlinkCount = 0;
        this.finalState = "NORMAL";
        this.redDurationSeconds = 0L;
        this.yellowDurationSeconds = 0L;
        this.normalDurationSeconds = 0L;
        this.totalFaceDetections = 0L;
        this.noFaceFrameCount = 0L;
    }

    // ========== Getters & Setters ==========

    public Long getId() {
        return id;
    }
    public void setId(Long id) {
        this.id = id;
    }

    public Long getPersonId() {
        return personId;
    }
    public void setPersonId(Long personId) {
        this.personId = personId;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }
    public void setStartTime(LocalDateTime startTime) {
        this.startTime = startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }
    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime;
    }

    public Long getDurationSeconds() {
        return durationSeconds;
    }
    public void setDurationSeconds(Long durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    public Double getMaxFatigueIndex() {
        return maxFatigueIndex;
    }
    public void setMaxFatigueIndex(Double maxFatigueIndex) {
        this.maxFatigueIndex = maxFatigueIndex;
    }

    public Double getAvgFatigueIndex() {
        return avgFatigueIndex;
    }
    public void setAvgFatigueIndex(Double avgFatigueIndex) {
        this.avgFatigueIndex = avgFatigueIndex;
    }

    public Integer getTotalBlinkCount() {
        return totalBlinkCount;
    }
    public void setTotalBlinkCount(Integer totalBlinkCount) {
        this.totalBlinkCount = totalBlinkCount;
    }

    public String getFinalState() {
        return finalState;
    }
    public void setFinalState(String finalState) {
        this.finalState = finalState;
    }

    public Long getRedDurationSeconds() {
        return redDurationSeconds;
    }
    public void setRedDurationSeconds(Long redDurationSeconds) {
        this.redDurationSeconds = redDurationSeconds;
    }

    public Long getYellowDurationSeconds() {
        return yellowDurationSeconds;
    }
    public void setYellowDurationSeconds(Long yellowDurationSeconds) {
        this.yellowDurationSeconds = yellowDurationSeconds;
    }

    public Long getNormalDurationSeconds() {
        return normalDurationSeconds;
    }
    public void setNormalDurationSeconds(Long normalDurationSeconds) {
        this.normalDurationSeconds = normalDurationSeconds;
    }

    public Long getTotalFaceDetections() {
        return totalFaceDetections;
    }
    public void setTotalFaceDetections(Long totalFaceDetections) {
        this.totalFaceDetections = totalFaceDetections;
    }

    public Long getNoFaceFrameCount() {
        return noFaceFrameCount;
    }
    public void setNoFaceFrameCount(Long noFaceFrameCount) {
        this.noFaceFrameCount = noFaceFrameCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return String.format("Session{id=%s, personId=%s, state='%s', duration=%ds}", id, personId, finalState,
                durationSeconds);
    }
}
