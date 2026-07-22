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

    /** MAR 哈欠阈值：超过此值视为张嘴 */
    private static final double YAWN_MAR_THRESHOLD = 0.40;

    /** 哈欠判定所需的最小持续帧数（约 0.5s @30fps） */
    private static final int YAWN_MIN_FRAMES = 15;

    /** 两次哈欠之间的最小间隔帧数（约 3s @30fps），防止重复计数 */
    private static final int YAWN_COOLDOWN_FRAMES = 90;

    /** 哈欠滑窗：记录最近 N 帧的张口状态 */
    private final Queue<Boolean> yawnWindow = new LinkedList<>();

    /** 距上次哈欠的帧数（冷却计时器） */
    private int framesSinceLastYawn = YAWN_COOLDOWN_FRAMES;

    /** 总哈欠次数 */
    private int yawnCount = 0;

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
     * @param mar 当前帧的 MAR 值（-1 表示无效）
     * @return 本次是否检测到一次新的哈欠
     */
    public boolean updateYawnDetection(double mar) {
        framesSinceLastYawn++;

        boolean isMouthOpen = mar > YAWN_MAR_THRESHOLD;
        yawnWindow.add(isMouthOpen);
        while (yawnWindow.size() > YAWN_MIN_FRAMES) {
            yawnWindow.poll();
        }

        // 滑窗未满时不判定
        if (yawnWindow.size() < YAWN_MIN_FRAMES) {
            return false;
        }

        // 滑窗内所有帧都为张嘴状态 → 哈欠
        boolean allOpen = true;
        for (boolean b : yawnWindow) {
            if (!b) {
                allOpen = false;
                break;
            }
        }

        if (allOpen && framesSinceLastYawn >= YAWN_COOLDOWN_FRAMES) {
            yawnCount++;
            framesSinceLastYawn = 0;
            yawnWindow.clear();
            logger.debug("检测到哈欠 #{}", yawnCount);
            return true;
        }

        return false;
    }

    /**
     * 判断当前是否正在张嘴（用于实时状态显示）。
     *
     * @param mar 当前帧的 MAR 值
     * @return true 表示张嘴中
     */
    public boolean isMouthOpen(double mar) {
        return mar > YAWN_MAR_THRESHOLD;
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
    }

    private double distance(Point a, Point b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        return Math.sqrt(dx * dx + dy * dy);
    }
}
