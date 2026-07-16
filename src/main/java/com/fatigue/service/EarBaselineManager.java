package com.fatigue.service;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * EAR 基线管理器 - 负责自适应EAR阈值校准
 *
 * <p>此类从 EarCalculator 中提取出来，专门管理EAR基线的校准和更新逻辑。
 * 遵循单一职责原则，使EAR计算和基线管理分离。</p>
 *
 * <p>工作原理：
 * <ul>
 *   <li>收集用户睁眼时的EAR值作为基线参考</li>
 *   <li>基于基线动态计算闭眼阈值（基线 × 0.65）</li>
 *   <li>使用指数移动平均（EMA）平滑基线变化</li>
 *   <li>追踪最近60帧的EAR范围用于自适应阈值</li>
 * </ul>
 */
public class EarBaselineManager {

    /** 自适应基线：用户睁眼时的 EAR 参考值 */
    private double baselineEar = 0.0;

    /** 基线是否已校准 */
    private boolean baselineReady = false;

    /** 基线校准采样计数 */
    private int baselineSamples = 0;

    /** 基线校准所需的最少采样数（约 1 秒 @30fps） */
    private static final int BASELINE_MIN_SAMPLES = 30;

    /** 基线更新的学习率（越大适应越快，但越不稳定） */
    private static final double BASELINE_ALPHA = 0.05;

    /** 低于此值的 EAR 不参与基线更新（排除闭眼帧） */
    private static final double BASELINE_MIN_EAR = 0.05;

    /** 最近 N 帧的有效 EAR 值（用于计算自适应阈值） */
    private final Deque<Double> earRangeHistory = new ArrayDeque<>();

    /** EAR 范围追踪窗口大小 */
    private static final int EAR_RANGE_WINDOW = 40;

    /**
     * 更新自适应 EAR 基线。
     *
     * <p>每帧调用一次。当 EAR 明显处于睁眼状态时，用指数移动平均更新基线。
     * 基线偏向高值（只向上微调），这样眨眼不会把基线拉低。</p>
     *
     * @param ear 当前帧的 EAR 值（平滑后的）
     */
    public void updateBaseline(double ear) {
        if (ear < BASELINE_MIN_EAR) {
            // EAR 太低，可能是闭眼，跳过
            return;
        }

        // 记录到范围追踪队列
        earRangeHistory.addLast(ear);
        while (earRangeHistory.size() > EAR_RANGE_WINDOW) {
            earRangeHistory.pollFirst();
        }

        if (!baselineReady) {
            // 校准阶段：直接累加
            baselineEar += ear;
            baselineSamples++;
            if (baselineSamples >= BASELINE_MIN_SAMPLES) {
                baselineEar /= baselineSamples;
                baselineReady = true;
                System.out.println("[EarBaselineManager] EAR 基线校准完成: " + String.format("%.4f", baselineEar));
            }
            return;
        }

        // 校准完成后：只在新值 >= 当前基线时更新（偏向高值）
        if (ear >= baselineEar) {
            baselineEar = baselineEar * (1 - BASELINE_ALPHA) + ear * BASELINE_ALPHA;
        } else {
            // 新值低于基线时，用中等学习率下调
            baselineEar = baselineEar * (1 - BASELINE_ALPHA * 0.5) + ear * (BASELINE_ALPHA * 0.5);
        }
    }

    /**
     * 获取自适应校准后的闭眼阈值。
     *
     * <p>基于基线 EAR 的比例来判定闭眼：当 EAR 降到基线的 65% 以下时视为闭眼。
     * 如果基线尚未校准完成，返回用户设定的绝对阈值作为后备。</p>
     *
     * @param fallbackThreshold 基线未就绪时使用的默认阈值
     * @return 校准后的闭眼 EAR 阈值
     */
    public double getCalibratedThreshold(double fallbackThreshold) {
        if (!baselineReady) {
            // 采样不足，尝试使用EAR范围自适应
            if (earRangeHistory.size() >= 20) {
                double adaptiveThreshold = getAdaptiveThresholdFromRange(fallbackThreshold);
                if (adaptiveThreshold > 0) {
                    return adaptiveThreshold;
                }
            }
            return fallbackThreshold;
        }

        // 闭眼时 EAR 通常降到睁眼的 50%–70%，取 75% 作为判定线
        // 戴眼镜时 EAR 范围被压缩，0.65 太低导致闭眼检测不灵敏
        double calibrated = baselineEar * 0.75;
        // 取绝对阈值和比例阈值的较大值，避免过于敏感
        return Math.max(calibrated, fallbackThreshold * 0.8);
    }

    /**
     * 基于EAR范围计算自适应阈值。
     *
     * @param fallbackThreshold 回退默认阈值
     * @return 自适应阈值，采样不足时返回-1
     */
    private double getAdaptiveThresholdFromRange(double fallbackThreshold) {
        if (earRangeHistory.size() < 20) {
            return -1;
        }

        double min = Double.MAX_VALUE, max = Double.MIN_VALUE;
        for (double v : earRangeHistory) {
            if (v < min) min = v;
            if (v > max) max = v;
        }

        double range = max - min;
        if (range < 0.01) {
            return -1;
        }

        // 阈值设在 EAR 范围的 50% 位置（中点）
        // 戴眼镜时 EAR 范围被压缩，40% 太靠近闭眼端导致不灵敏
        double threshold = min + 0.5 * range;

        // 安全边界
        threshold = Math.max(threshold, 0.03);
        threshold = Math.min(threshold, 0.35);

        return threshold;
    }

    /**
     * 获取当前 EAR 基线值。
     */
    public double getBaselineEar() {
        return baselineEar;
    }

    /**
     * 基线是否已校准完成。
     */
    public boolean isBaselineReady() {
        return baselineReady;
    }

    /**
     * 重置自适应基线（切换摄像头或重新校准时调用）。
     */
    public void reset() {
        baselineEar = 0.0;
        baselineReady = false;
        baselineSamples = 0;
        earRangeHistory.clear();
        System.out.println("[EarBaselineManager] EAR 基线已重置");
    }

    /**
     * 获取范围追踪队列大小（用于调试）。
     */
    public int getRangeHistorySize() {
        return earRangeHistory.size();
    }
}
