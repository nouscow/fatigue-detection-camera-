package com.fatigue.service.pipeline;

import java.util.LinkedList;
import java.util.Queue;

/**
 * 逐脸 EAR 信号处理器。
 *
 * <p>
 * 封装尖峰抑制、最小值滤波、自适应基线三个有状态环节，
 * 为每张人脸提供独立的 EAR 信号处理链路。
 * </p>
 *
 * <p>
 * [Fix #1] 内置 missedFrames 计数，短暂漏检不销毁状态。
 * 30 帧积累的基线不会因为 1 帧漏检归零。
 * </p>
 */
public class PerFaceEarProcessor {

    // --- 尖峰抑制（来自 EarCalculator.suppressEarSpike）---
    private double lastValidEar = -1;
    private static final double SPIKE_THRESHOLD = 0.18;

    // --- 最小值滤波（来自 DetectionPipeline.applyEarSmoothing）---
    private final Queue<Double> smoothingQueue = new LinkedList<>();
    private static final int SMOOTH_WINDOW = 5;

    // --- 自适应基线（来自 EarCalculator.updateBaseline）---
    private double baselineEar = 0;
    private boolean baselineReady = false;
    private int baselineSamples = 0;
    private static final int CALIBRATION_FRAMES = 30;
    private static final double BASELINE_ALPHA = 0.08;
    private static final double BASELINE_MIN_EAR = 0.05;

    // --- [Fix #1] 漏检保活 ---
    private int missedFrames = 0;

    /**
     * 处理一帧 EAR 值，返回平滑后的 EAR。
     *
     * @param rawEar   原始 EAR 值（-1 表示无效）
     * @param earValid EAR 是否有效
     * @return 平滑后的 EAR 值
     */
    public double process(double rawEar, boolean earValid) {
        missedFrames = 0; // 本帧出现，重置漏检计数
        double suppressed = suppressSpike(rawEar);
        return applyMinFilter(suppressed, earValid);
    }

    /**
     * 尖峰抑制：单帧突变 > 0.18 时回退到上一帧有效值。
     */
    private double suppressSpike(double ear) {
        if (ear < 0) return ear;
        if (lastValidEar < 0) {
            lastValidEar = ear;
            return ear;
        }
        if (Math.abs(ear - lastValidEar) > SPIKE_THRESHOLD) {
            return lastValidEar;
        }
        lastValidEar = ear;
        return ear;
    }

    /**
     * 最小值滤波：窗口内取最小值，闭眼帧不被高 EAR 值稀释。
     */
    private double applyMinFilter(double ear, boolean earValid) {
        if (earValid && ear >= 0) {
            smoothingQueue.add(ear);
        } else {
            smoothingQueue.add(0.005);
        }
        while (smoothingQueue.size() > SMOOTH_WINDOW) {
            smoothingQueue.poll();
        }
        double min = Double.MAX_VALUE;
        for (double v : smoothingQueue) {
            if (v < min) min = v;
        }
        return min == Double.MAX_VALUE ? ear : min;
    }

    /**
     * 更新自适应基线（仅当 EAR 有效且眼睛睁开时调用）。
     *
     * <p>校准阶段（前 30 帧）取均值，之后 EMA 跟踪：
     * 上升 alpha=0.08，下降 alpha=0.048（慢降防止闭眼污染）。</p>
     */
    public void updateBaseline(double ear) {
        if (ear < BASELINE_MIN_EAR) return;
        if (!baselineReady) {
            baselineEar += ear;
            baselineSamples++;
            if (baselineSamples >= CALIBRATION_FRAMES) {
                baselineEar /= baselineSamples;
                baselineReady = true;
            }
            return;
        }
        double alpha = (ear >= baselineEar) ? BASELINE_ALPHA : BASELINE_ALPHA * 0.6;
        baselineEar = baselineEar * (1 - alpha) + ear * alpha;
    }

    /**
     * 获取校准后的 EAR 阈值。
     *
     * @param fallback 配置中的全局 fallback 阈值
     * @return max(baselineEar * 0.80, fallback * 0.8)
     */
    public double getCalibratedThreshold(double fallback) {
        if (!baselineReady) return fallback;
        return Math.max(baselineEar * 0.80, fallback * 0.8);
    }

    // --- [Fix #1] 漏检保活接口 ---

    /** 累加漏检帧数（每帧对不活跃的 processor 调用） */
    public void incrementMissedFrames() {
        missedFrames++;
    }

    /** 获取当前漏检帧数 */
    public int getMissedFrames() {
        return missedFrames;
    }

    /**
     * 人脸丢失时注入伪睁眼值，稀释最小值滤波窗口。
     *
     * <p>[Fix #2] 由 Pipeline 在检测到 faceId 消失时显式调用。
     * 短暂丢失 1 帧时疲劳指数被稀释，而非归零。</p>
     */
    public void onFaceLost() {
        smoothingQueue.add(1.0);
        while (smoothingQueue.size() > SMOOTH_WINDOW) {
            smoothingQueue.poll();
        }
    }

    /**
     * 重置所有状态。
     */
    public void reset() {
        lastValidEar = -1;
        smoothingQueue.clear();
        baselineEar = 0;
        baselineReady = false;
        baselineSamples = 0;
        missedFrames = 0;
    }
}
