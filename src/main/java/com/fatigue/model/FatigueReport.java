package com.fatigue.model;

/**
 * 疲劳分析报告 - 聚合一段时间的统计数据
 *
 * <p>
 * 此类用于汇总整个监测会话或指定时间段内的疲劳相关统计信息， 可用于生成报告、历史记录或导出分析结果。
 * </p>
 *
 * <p>
 * 典型使用场景：
 * <ul>
 * <li>会话结束时生成总结报告</li>
 * <li>定时（如每小时）生成阶段性报告</li>
 * <li>导出CSV/Excel格式的疲劳历史</li>
 * <li>UI显示"今日统计"面板</li>
 * </ul>
 */
public class FatigueReport {

    /** 最大疲劳指数（0-100） */
    private final double maxFatigueIndex;

    /** 平均疲劳指数（0-100） */
    private final double avgFatigueIndex;

    /** 总眨眼次数 */
    private final int totalBlinkCount;

    /** 会话持续时间（秒） */
    private final long sessionDurationSeconds;

    /** 最终疲劳状态 */
    private final FatigueState finalState;

    /** 重度疲劳（RED）累计时长（秒） */
    private final long redStateDurationSeconds;

    /** 轻度疲劳（YELLOW）累计时长（秒） */
    private final long yellowStateDurationSeconds;

    /** 正常状态（NORMAL）累计时长（秒） */
    private final long normalStateDurationSeconds;

    /** 检测到的总人脸次数 */
    private final long totalFaceDetections;

    /** 未检测到人脸的帧数 */
    private final long noFaceFrameCount;

    /** 报告生成时间戳 */
    private final long reportTimestamp;

    /**
     * 构造疲劳报告。
     *
     * @param maxFatigueIdx
     *            最大疲劳指数
     * @param avgFatigueIdx
     *            平均疲劳指数
     * @param blinkCount
     *            总眨眼次数
     * @param durationSec
     *            会话持续时间（秒）
     * @param finalSt
     *            最终疲劳状态
     * @param redDurSec
     *            RED状态累计时长（秒）
     * @param yellowDurSec
     *            YELLOW状态累计时长（秒）
     * @param normalDurSec
     *            NORMAL状态累计时长（秒）
     * @param faceDetectCount
     *            检测到人脸的总次数
     * @param noFaceCount
     *            未检测到人脸的帧数
     */
    public FatigueReport(double maxFatigueIdx, double avgFatigueIdx, int blinkCount, long durationSec,
            FatigueState finalSt, long redDurSec, long yellowDurSec, long normalDurSec, long faceDetectCount,
            long noFaceCount) {
        this.maxFatigueIndex = maxFatigueIdx;
        this.avgFatigueIndex = avgFatigueIdx;
        this.totalBlinkCount = blinkCount;
        this.sessionDurationSeconds = durationSec;
        this.finalState = finalSt != null ? finalSt : FatigueState.NORMAL;
        this.redStateDurationSeconds = redDurSec;
        this.yellowStateDurationSeconds = yellowDurSec;
        this.normalStateDurationSeconds = normalDurSec;
        this.totalFaceDetections = faceDetectCount;
        this.noFaceFrameCount = noFaceCount;
        this.reportTimestamp = System.currentTimeMillis();
    }

    // ========== Getters ==========

    public double getMaxFatigueIndex() {
        return maxFatigueIndex;
    }

    public double getAvgFatigueIndex() {
        return avgFatigueIndex;
    }

    public int getTotalBlinkCount() {
        return totalBlinkCount;
    }

    public long getSessionDurationSeconds() {
        return sessionDurationSeconds;
    }

    public FatigueState getFinalState() {
        return finalState;
    }

    public long getRedStateDurationSeconds() {
        return redStateDurationSeconds;
    }

    public long getYellowStateDurationSeconds() {
        return yellowStateDurationSeconds;
    }

    public long getNormalStateDurationSeconds() {
        return normalStateDurationSeconds;
    }

    public long getTotalFaceDetections() {
        return totalFaceDetections;
    }

    public long getNoFaceFrameCount() {
        return noFaceFrameCount;
    }

    public long getReportTimestamp() {
        return reportTimestamp;
    }

    // ========== 辅助计算方法 ==========

    /**
     * 计算RED状态占比（百分比）。
     *
     * @return 0-100的百分比值
     */
    public double getRedStatePercentage() {
        if (sessionDurationSeconds <= 0)
            return 0.0;
        return (double) redStateDurationSeconds / sessionDurationSeconds * 100.0;
    }

    /**
     * 计算YELLOW状态占比（百分比）。
     *
     * @return 0-100的百分比值
     */
    public double getYellowStatePercentage() {
        if (sessionDurationSeconds <= 0)
            return 0.0;
        return (double) yellowStateDurationSeconds / sessionDurationSeconds * 100.0;
    }

    /**
     * 计算NORMAL状态占比（百分比）。
     *
     * @return 0-100的百分比值
     */
    public double getNormalStatePercentage() {
        if (sessionDurationSeconds <= 0)
            return 0.0;
        return (double) normalStateDurationSeconds / sessionDurationSeconds * 100.0;
    }

    /**
     * 格式化会话持续时间为可读字符串。
     *
     * @return "HH:MM:SS" 格式
     */
    public String getFormattedDuration() {
        long hours = sessionDurationSeconds / 3600;
        long minutes = (sessionDurationSeconds % 3600) / 60;
        long seconds = sessionDurationSeconds % 60;
        return String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }

    /**
     * 生成简要报告摘要。
     *
     * @return 人类可读的报告摘要
     */
    public String generateSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== 疲劳监测报告 ===\n");
        sb.append(String.format("监测时长: %s\n", getFormattedDuration()));
        sb.append(String.format("最大疲劳指数: %.1f\n", maxFatigueIndex));
        sb.append(String.format("平均疲劳指数: %.1f\n", avgFatigueIndex));
        sb.append(String.format("总眨眼次数: %d\n", totalBlinkCount));
        sb.append(String.format("最终状态: %s\n", finalState.getLabel()));
        sb.append(String.format("RED状态占比: %.1f%%\n", getRedStatePercentage()));
        sb.append(String.format("YELLOW状态占比: %.1f%%\n", getYellowStatePercentage()));
        sb.append(String.format("NORMAL状态占比: %.1f%%\n", getNormalStatePercentage()));
        sb.append(String.format("人脸检测成功率: %.1f%%\n",
                getTotalFaceDetections() > 0
                        ? (double) (totalFaceDetections) / (totalFaceDetections + noFaceFrameCount) * 100.0
                        : 0.0));
        return sb.toString();
    }

    @Override
    public String toString() {
        return String.format("FatigueReport{max=%.1f, avg=%.1f, blinks=%d, duration=%s, final=%s}", maxFatigueIndex,
                avgFatigueIndex, totalBlinkCount, getFormattedDuration(), finalState.getLabel());
    }
}
