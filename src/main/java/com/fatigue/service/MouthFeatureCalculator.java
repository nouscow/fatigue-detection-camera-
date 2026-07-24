package com.fatigue.service;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedList;
import java.util.Queue;

/**
 * 嘴部特征计算器 — MAR（Mouth Aspect Ratio）与哈欠检测。
 *
 * <p>
 * MAR 公式与 EAR 类似：MAR = |上唇-下唇| / |左嘴角-右嘴角|。
 * 正常闭嘴时 MAR ≈ 0.05~0.15，张嘴时 MAR 显著增大，哈欠时 MAR > 0.4。
 * </p>
 *
 * <p>
 * 哈欠检测：MAR 超过阈值并持续一定帧数判定为一次哈欠。
 * </p>
 */
public class MouthFeatureCalculator {

    private static final Logger logger = LoggerFactory.getLogger(MouthFeatureCalculator.class);

    /** MAR 哈欠阈值安全下限（基线自适应阈值的保底） */
    private static final double YAWN_MAR_FLOOR = 0.35;

    /** 自适应 MAR 基线乘数（张嘴时 MAR 通常是闭嘴的 3~5 倍） */
    private static final double YAWN_BASELINE_MULTIPLIER = 3.0;

    /** 基线校准所需的最少采样数（约 2 秒 @30fps） */
    private static final int MAR_BASELINE_MIN_SAMPLES = 60;

    /** 基线更新的学习率 */
    private static final double MAR_BASELINE_ALPHA = 0.05;

    /** 低于此值的 MAR 不参与基线更新（排除张嘴帧） */
    private static final double MAR_BASELINE_MIN_VALUE = 0.02;

    /** 高于此值的 MAR 不参与基线更新（排除哈欠帧） */
    private static final double MAR_BASELINE_MAX_VALUE = 0.30;

    /** 哈欠判定所需的最小持续帧数（约 0.5s @30fps） */
    private static final int YAWN_MIN_FRAMES = 15;

    /** 哈欠判定所需的最小张嘴比例（容忍哈欠过程中的短暂闭合） */
    private static final double YAWN_OPEN_RATIO = 0.80;

    /** 两次哈欠之间的最小间隔帧数（约 3s @30fps），防止重复计数 */
    private static final int YAWN_COOLDOWN_FRAMES = 90;

    /** 哈欠滑窗：记录最近 N 帧的张口状态 */
    private final Queue<Boolean> yawnWindow = new LinkedList<>();

    /** 距上次哈欠的帧数（冷却计时器） */
    private int framesSinceLastYawn = YAWN_COOLDOWN_FRAMES;

    /** 总哈欠次数 */
    private int yawnCount = 0;

    // ========== MAR 自适应基线 ==========

    /** 闭嘴状态的 MAR 基线值 */
    private double baselineMar = 0.0;

    /** 基线是否已校准 */
    private boolean marBaselineReady = false;

    /** 基线校准采样计数 */
    private int marBaselineSamples = 0;

    /**
     * 计算 MAR（Mouth Aspect Ratio）。
     *
     * @param landmarks 人脸关键点
     * @return MAR 值（0.0~1.0），关键点不可用时返回 -1
     */
    public double computeMar(FaceLandmarks landmarks) {
        Point[] marPoints = landmarks.getMouthMarPoints();
        if (marPoints.length < 4) {
            return -1;
        }
        Point upperLip = marPoints[0];  // index 13
        Point lowerLip = marPoints[1];  // index 14
        Point leftCorner = marPoints[2]; // index 61
        Point rightCorner = marPoints[3]; // index 291

        double vertical = distance(upperLip, lowerLip);
        double horizontal = distance(leftCorner, rightCorner);

        if (horizontal < 1e-6) {
            return -1;
        }
        return vertical / horizontal;
    }

    /**
     * 更新哈欠检测状态（每帧调用一次）。
     *
     * <p>
     * 使用自适应 MAR 阈值：基线校准完成前使用固定下限 0.35，
     * 校准后使用 baselineMar * 3.0（取较大值）。
     * 哈欠判定从"全部张嘴"改为"80% 帧张嘴"，容忍哈欠过程中的短暂闭合。
     * </p>
     *
     * @param mar 当前帧的 MAR 值（-1 表示无效）
     * @return 本次是否检测到一次新的哈欠
     */
    public boolean updateYawnDetection(double mar) {
        framesSinceLastYawn++;

        // 更新 MAR 基线（仅闭嘴状态的低 MAR 值参与）
        updateMarBaseline(mar);

        // 自适应阈值：基线 * 3.0，但不低于安全下限
        double adaptiveThreshold = marBaselineReady
                ? Math.max(YAWN_MAR_FLOOR, baselineMar * YAWN_BASELINE_MULTIPLIER)
                : YAWN_MAR_FLOOR;

        boolean isMouthOpen = mar > adaptiveThreshold;
        yawnWindow.add(isMouthOpen);
        while (yawnWindow.size() > YAWN_MIN_FRAMES) {
            yawnWindow.poll();
        }

        // 滑窗未满时不判定
        if (yawnWindow.size() < YAWN_MIN_FRAMES) {
            return false;
        }

        // 比例判定：滑窗中至少 80% 的帧为张嘴状态 → 哈欠
        int openCount = 0;
        for (boolean b : yawnWindow) {
            if (b) openCount++;
        }
        double openRatio = (double) openCount / yawnWindow.size();

        if (openRatio >= YAWN_OPEN_RATIO && framesSinceLastYawn >= YAWN_COOLDOWN_FRAMES) {
            yawnCount++;
            framesSinceLastYawn = 0;
            yawnWindow.clear();
            logger.debug("检测到哈欠 #{} (自适应阈值={}, 基线={})", yawnCount,
                    String.format("%.3f", adaptiveThreshold), String.format("%.4f", baselineMar));
            return true;
        }

        return false;
    }

    /**
     * 更新 MAR 基线（仅闭嘴状态的低 MAR 值参与，防止张嘴帧污染基线）。
     *
     * @param mar 当前帧的 MAR 值
     */
    private void updateMarBaseline(double mar) {
        if (mar < MAR_BASELINE_MIN_VALUE || mar > MAR_BASELINE_MAX_VALUE) {
            return; // 无效或张嘴帧，跳过
        }

        if (!marBaselineReady) {
            baselineMar += mar;
            marBaselineSamples++;
            if (marBaselineSamples >= MAR_BASELINE_MIN_SAMPLES) {
                baselineMar /= marBaselineSamples;
                marBaselineReady = true;
                logger.debug("MAR 基线校准完成: {}", String.format("%.4f", baselineMar));
            }
            return;
        }

        // 校准完成后：指数移动平均更新（只向上微调，避免张嘴拉高基线）
        if (mar <= baselineMar * 1.5) {
            baselineMar = baselineMar * (1 - MAR_BASELINE_ALPHA) + mar * MAR_BASELINE_ALPHA;
        }
    }

    /**
     * 判断当前是否正在张嘴（用于实时状态显示）。
     *
     * @param mar 当前帧的 MAR 值
     * @return true 表示张嘴中
     */
    public boolean isMouthOpen(double mar) {
        double adaptiveThreshold = marBaselineReady
                ? Math.max(YAWN_MAR_FLOOR, baselineMar * YAWN_BASELINE_MULTIPLIER)
                : YAWN_MAR_FLOOR;
        return mar > adaptiveThreshold;
    }

    /** 获取本会话的哈欠总数 */
    public int getYawnCount() {
        return yawnCount;
    }

    /** 重置所有状态 */
    public void reset() {
        yawnWindow.clear();
        framesSinceLastYawn = YAWN_COOLDOWN_FRAMES;
        yawnCount = 0;
        baselineMar = 0.0;
        marBaselineReady = false;
        marBaselineSamples = 0;
    }

    private double distance(Point a, Point b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        return Math.sqrt(dx * dx + dy * dy);
    }
}
