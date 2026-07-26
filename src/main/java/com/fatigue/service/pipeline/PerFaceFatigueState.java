package com.fatigue.service.pipeline;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FatigueState;

import java.util.LinkedList;
import java.util.Queue;

/**
 * 逐脸疲劳状态评估。
 *
 * <p>
 * 与 FatigueJudge 相同的加权滑窗算法，不含 yawn boost（非主脸无 MAR 数据）。
 * </p>
 *
 * <p>
 * [Fix #2] onFaceLost() 由 Pipeline 在检测到 faceId 消失时显式调用，
 * 注入伪开放帧稀释疲劳指数，而非归零。
 * </p>
 */
public class PerFaceFatigueState {

    private record WeightedBoolean(boolean value, double weight) {}

    private final Queue<WeightedBoolean> window = new LinkedList<>();
    private final int windowSize;
    private double fatigueIndex = 0;
    private FatigueState currentState = FatigueState.NORMAL;
    private int missedFrames = 0;

    public PerFaceFatigueState(int windowSize) {
        this.windowSize = windowSize;
    }

    /**
     * 更新疲劳状态。
     *
     * @param ear        处理后的 EAR 值
     * @param threshold  校准后的 EAR 阈值
     * @param confidence 人脸质量置信度
     */
    public void update(double ear, double threshold, double confidence) {
        missedFrames = 0;
        if (ear < 0) return;
        boolean isClosed = ear < threshold;
        double weight = Math.max(0.5, confidence);
        window.add(new WeightedBoolean(isClosed, weight));
        while (window.size() > windowSize) {
            window.poll();
        }
        recalculate();
    }

    /**
     * [Fix #2] 人脸丢失时注入伪开放帧，稀释疲劳指数。
     *
     * <p>由 Pipeline 在发现 faceId 从上一帧存在变为本帧消失时调用。
     * 短暂丢失 1 帧时疲劳指数被稀释（而非归零），连续丢失超过
     * grace period 后 processor 被清理。</p>
     */
    public void onFaceLost() {
        missedFrames++;
        window.add(new WeightedBoolean(false, 1.0));
        while (window.size() > windowSize) {
            window.poll();
        }
        recalculate();
    }

    private void recalculate() {
        double totalWeight = 0, closedWeight = 0;
        for (WeightedBoolean wb : window) {
            totalWeight += wb.weight();
            if (wb.value()) closedWeight += wb.weight();
        }
        fatigueIndex = totalWeight > 0 ? closedWeight / totalWeight * 100.0 : 0;
        currentState = FatigueState.fromIndex(fatigueIndex,
                AppConfig.getInstance().getFatigueYellow(),
                AppConfig.getInstance().getFatigueRed());
    }

    /** 累加漏检帧数 */
    public void incrementMissedFrames() {
        missedFrames++;
    }

    /** 获取当前漏检帧数 */
    public int getMissedFrames() {
        return missedFrames;
    }

    /** 获取疲劳指数 0-100 */
    public double getFatigueIndex() {
        return fatigueIndex;
    }

    /** 获取当前疲劳状态 */
    public FatigueState getCurrentState() {
        return currentState;
    }
}
