package com.fatigue.service;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * EAR（Eye Aspect Ratio）计算器
 *
 * <p>
 * 根据人脸关键点的眼部坐标计算眼睛纵横比，用于判断是否闭眼。
 * </p>
 *
 * <p>
 * 【算法原理】
 * 
 * <pre>
 *         P2    P3
 *        /        \
 *  P1 ——            —— P4
 *        \        /
 *         P6    P5
 *
 *  EAR = (|P2-P6| + |P3-P5|) / (2 × |P1-P4|)
 * </pre>
 *
 * 睁眼时 EAR ≈ 0.25–0.35，闭眼时 EAR 急剧下降至 &lt; 0.2。
 * </p>
 *
 * <p>
 * 【李】此类的计算逻辑已完整，无需修改。 只需确保 FaceLandmarks 中的眼部关键点索引正确。
 * </p>
 */
public class EarCalculator {

    private static final Logger logger = LoggerFactory.getLogger(EarCalculator.class);

    /**
     * 计算单只眼睛的 EAR 值。
     *
     * <p>
     * 支持两种输入：
     * </p>
     * <ul>
     * <li>8 点（推荐）：3 对垂直距离，更稳定
     * 
     * <pre>
     * P1(左角), P2(上1), P3(上2), P4(上3), P5(右角), P6(下3), P7(下2), P8(下1)
     *EAR = (|P2-P8| + |P3-P7| + |P4-P6|) / (3 × |P1-P5|)
     * </pre>
     * 
     * </li>
     * <li>6 点（兼容旧版）：2 对垂直距离
     * 
     * <pre>
     * EAR = (|P2-P6| + |P3-P5|) / (2 × |P1-P4|)
     * </pre>
     * 
     * </li>
     * </ul>
     *
     * @param eyePoints
     *            6 或 8 个眼部关键点（像素坐标）
     * @return EAR 值（通常 0.1–0.4 之间）
     */
    public double calculateEar(Point[] eyePoints) {
        if (eyePoints.length == 8) {
            // 8 点模式：3 对垂直距离（更稳定）
            Point p1 = eyePoints[0]; // 左眼角
            Point p2 = eyePoints[1]; // 上眼睑 1
            Point p3 = eyePoints[2]; // 上眼睑 2
            Point p4 = eyePoints[3]; // 上眼睑 3
            Point p5 = eyePoints[4]; // 右眼角
            Point p6 = eyePoints[5]; // 下眼睑 3
            Point p7 = eyePoints[6]; // 下眼睑 2
            Point p8 = eyePoints[7]; // 下眼睑 1

            double v1 = distance(p2, p8);
            double v2 = distance(p3, p7);
            double v3 = distance(p4, p6);
            double h = distance(p1, p5);

            if (h < 1e-6)
                return -1; // 关键点聚集，无法计算 EAR（返回 -1 表示无效）
            return (v1 + v2 + v3) / (3.0 * h);
        }

        if (eyePoints.length == 6) {
            // 6 点模式（兼容旧版）
            Point p1 = eyePoints[0];
            Point p2 = eyePoints[1];
            Point p3 = eyePoints[2];
            Point p4 = eyePoints[3];
            Point p5 = eyePoints[4];
            Point p6 = eyePoints[5];

            double v1 = distance(p2, p6);
            double v2 = distance(p3, p5);
            double h = distance(p1, p4);

            if (h < 1e-6)
                return -1; // 关键点聚集，无法计算 EAR
            return (v1 + v2) / (2.0 * h);
        }

        throw new IllegalArgumentException("需要 6 或 8 个眼部关键点，当前: " + eyePoints.length);
    }

    /**
     * 计算左右眼的平均 EAR 值（含关键点预校验）。
     *
     * <p>
     * B2 优化：在 EAR 计算前先检查眼部关键点的空间展开度， 展开度不足的眼睛（关键点可能坍塌或退化）不参与 EAR 计算，
     * 避免退化数据产生看似合理但实际错误的 EAR 值。
     * </p>
     *
     * <p>
     * 双眼 EAR 都不在合理范围时返回 -1。
     * </p>
     *
     * @param landmarks
     *            人脸关键点数据
     * @return 有效眼睛的平均 EAR 值；双眼都无效时返回 -1
     */
    public double calculateAverageEar(FaceLandmarks landmarks) {
        // B2: 预校验 — 检查每只眼睛的关键点展开度
        double leftSpread = computeEyePointSpread(landmarks.getLeftEyePoints());
        double rightSpread = computeEyePointSpread(landmarks.getRightEyePoints());

        boolean leftUsable = leftSpread > 0.005; // 放宽阈值，提高灵敏度
        boolean rightUsable = rightSpread > 0.005;

        // P0: 鼻孔误检排除 — 检查眼部关键点是否落在鼻部区域
        if (leftUsable && landmarks.isInNoseRegion(FaceLandmarks.LEFT_EYE_INDICES)) {
            leftUsable = false;
        }
        if (rightUsable && landmarks.isInNoseRegion(FaceLandmarks.RIGHT_EYE_INDICES)) {
            rightUsable = false;
        }

        // P0: 左右眼位置校验 — 左眼应在鼻子左侧，右眼应在右侧
        if (leftUsable && !landmarks.checkLeftRightEyePosition(FaceLandmarks.LEFT_EYE_INDICES)) {
            leftUsable = false;
        }
        if (rightUsable && !landmarks.checkLeftRightEyePosition(FaceLandmarks.RIGHT_EYE_INDICES)) {
            rightUsable = false;
        }

        // P1: 眼-鼻垂直关系校验 — 防止仰视跳点到鼻孔、俯视跳点到额头
        if (leftUsable && !landmarks.checkEyeNoseRelationship(FaceLandmarks.LEFT_EYE_INDICES)) {
            leftUsable = false;
        }
        if (rightUsable && !landmarks.checkEyeNoseRelationship(FaceLandmarks.RIGHT_EYE_INDICES)) {
            rightUsable = false;
        }

        // E4: 左右眼对称性检查 — spread 比值过小时，较小 spread 的眼更可能是噪声
        // 回归测试清单 E4 要求：左右眼 spread 比值 > 0.3
        if (leftUsable && rightUsable && leftSpread > 0 && rightSpread > 0) {
            double symmetryRatio = Math.min(leftSpread, rightSpread) / Math.max(leftSpread, rightSpread);
            if (symmetryRatio < 0.3) {
                if (leftSpread < rightSpread) {
                    leftUsable = false;
                } else {
                    rightUsable = false;
                }
            }
        }

        if (!leftUsable && !rightUsable)
            return -1;

        // 只对可用的眼睛计算 EAR
        double leftEar = leftUsable ? calculateEar(landmarks.getLeftEyePoints()) : -1;
        double rightEar = rightUsable ? calculateEar(landmarks.getRightEyePoints()) : -1;

        boolean leftValid = isEarInRange(leftEar);
        boolean rightValid = isEarInRange(rightEar);

        if (!leftValid && !rightValid) {
            return -1; // 双眼 EAR 都不在合理范围
        }

        if (leftValid && rightValid) {
            return (leftEar + rightEar) / 2.0;
        }

        return leftValid ? leftEar : rightEar;
    }

    /**
     * 计算眼部关键点的 X 方向空间展开度。
     *
     * @param eyePoints
     *            眼部关键点数组（像素坐标）
     * @return X 方向的 spread 值（归一化后）
     */
    private double computeEyePointSpread(Point[] eyePoints) {
        if (eyePoints == null || eyePoints.length < 2)
            return 0;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        for (Point p : eyePoints) {
            if (p.x() < minX)
                minX = p.x();
            if (p.x() > maxX)
                maxX = p.x();
        }
        return maxX - minX;
    }

    /**
     * 判断 EAR 值是否在合理范围内（用于替代 spread 前置验证）。
     *
     * <p>
     * 正常睁眼 EAR 约 0.15–0.40，闭眼约 0.05–0.15。 EAR &lt; 0.05 通常表示关键点聚集或退化（模型未检测到人眼）； EAR
     * &gt; 0.45 通常表示关键点错位或退化数据。
     * </p>
     *
     * @param ear
     *            计算得到的 EAR 值
     * @return true 表示 EAR 值在合理范围内
     */
    private boolean isEarInRange(double ear) {
        return ear >= 0.01 && ear <= 0.45; // 下限从0.03降到0.01：允许眨眼产生的极低EAR通过，不再误判为无效
    }

    /**
     * 对 EAR 序列做滑动平均（平滑滤波），减少关键点抖动导致的噪声。
     *
     * <p>
     * 【李】建议在 MainController 中维护一个 earHistory 队列， 每帧调用此方法获取平滑后的 EAR。
     * </p>
     *
     * @param earValues
     *            最近 N 帧的 EAR 值数组
     * @return 滑动平均后的 EAR 值
     */
    public double smoothEar(double[] earValues) {
        if (earValues == null || earValues.length == 0) {
            return 0.0;
        }
        double sum = 0;
        for (double v : earValues) {
            sum += v;
        }
        return sum / earValues.length;
    }

    // ========== 自适应 EAR 基线校准 ==========

    /** 自适应基线：用户睁眼时的 EAR 参考值 */
    private double baselineEar = 0.0;

    /** 基线是否已校准（收集了足够多的睁眼帧） */
    private boolean baselineReady = false;

    /** 基线校准采样计数 */
    private int baselineSamples = 0;

    /** 基线校准所需的最少采样数（约 1 秒 @30fps） */
    private static final int BASELINE_MIN_SAMPLES = 30;

    /** 基线更新的学习率（越大适应越快，但越不稳定） */
    private static final double BASELINE_ALPHA = 0.08;

    /** 低于此值的 EAR 不参与基线更新（排除闭眼帧） */
    private static final double BASELINE_MIN_EAR = 0.05;

    // ========== EAR 跳变抑制（E8） ==========

    /** EAR 单帧跳变抑制阈值：变化量超过此值视为跳变 */
    private static final double EAR_SPIKE_THRESHOLD = 0.18;

    /** 上一帧有效 EAR 值（用于跳变抑制） */
    private double lastValidEar = -1;

    /**
     * 检测并抑制 EAR 单帧突变。
     *
     * <p>
     * 回归测试清单 E8 要求：单帧 EAR 突变 > 0.18 时丢弃， 返回上一帧有效值以平滑过渡。防止仰视/俯视时关键点跳变 导致的 EAR
     * 尖峰触发误报。
     * </p>
     *
     * @param currentEar
     *            当前帧的 EAR 值（-1 表示无效）
     * @return 抑制后的 EAR 值
     */
    public double suppressEarSpike(double currentEar) {
        if (currentEar < 0) {
            // 无效 EAR 不更新 lastValidEar，直接透传
            return currentEar;
        }
        if (lastValidEar < 0) {
            // 首帧，直接接受
            lastValidEar = currentEar;
            return currentEar;
        }
        double jump = Math.abs(currentEar - lastValidEar);
        if (jump > EAR_SPIKE_THRESHOLD) {
            // 跳变：返回上一帧有效值，不更新 lastValidEar
            return lastValidEar;
        }
        lastValidEar = currentEar;
        return currentEar;
    }

    /**
     * 重置 EAR 跳变抑制状态（切换摄像头或重新校准时调用）。
     */
    public void resetSpikeState() {
        lastValidEar = -1;
    }

    // ========== 自适应 EAR 阈值（基于 EAR 范围） ==========

    /** 最近 N 帧的有效 EAR 值（用于计算 EAR 范围和自适应阈值） */
    private final java.util.Deque<Double> earRangeHistory = new java.util.ArrayDeque<>();

    /** EAR 范围追踪窗口大小 */
    private static final int EAR_RANGE_WINDOW = 40;

    /**
     * 记录一帧的有效 EAR 值到范围追踪队列。
     *
     * <p>
     * 仅当 EAR 有效（>= 0）时调用。保留最近 60 帧用于计算自适应阈值。
     * </p>
     *
     * @param ear
     *            当前帧的有效 EAR 值
     */
    public void updateEarRange(double ear) {
        if (ear < 0)
            return;
        earRangeHistory.addLast(ear);
        while (earRangeHistory.size() > EAR_RANGE_WINDOW) {
            earRangeHistory.pollFirst();
        }
    }

    /**
     * 获取自适应 EAR 闭眼阈值。
     *
     * <p>
     * 根据最近 60 帧的 EAR 范围自动计算阈值： threshold = minEar + 0.4 × (maxEar - minEar)。 无论用户的
     * EAR 绝对值是多少（0.1 还是 0.5）， 都能正确区分睁眼和闭眼状态。
     * </p>
     *
     * <p>
     * 如果采样不足（< 20 帧），回退到基线校准阈值。
     * </p>
     *
     * @param fallbackThreshold
     *            回退默认阈值
     * @return 自适应闭眼阈值
     */
    public double getAdaptiveThreshold(double fallbackThreshold) {
        if (earRangeHistory.size() < 20) {
            // 采样不足，回退到基线校准
            return getCalibratedThreshold(fallbackThreshold);
        }

        double min = Double.MAX_VALUE, max = Double.MIN_VALUE;
        for (double v : earRangeHistory) {
            if (v < min)
                min = v;
            if (v > max)
                max = v;
        }

        double range = max - min;
        if (range < 0.01) {
            // EAR 值几乎没有变化，使用基线校准
            return getCalibratedThreshold(fallbackThreshold);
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
     * 更新自适应 EAR 基线。
     *
     * <p>
     * 每帧调用一次。当 EAR 明显处于睁眼状态时，用指数移动平均更新基线。 基线偏向高值（只向上微调），这样眨眼不会把基线拉低。
     * </p>
     *
     * @param ear
     *            当前帧的 EAR 值（平滑后的）
     */
    public void updateBaseline(double ear) {
        if (ear < BASELINE_MIN_EAR) {
            // EAR 太低，可能是闭眼，跳过
            return;
        }

        if (!baselineReady) {
            // 校准阶段：直接累加
            baselineEar += ear;
            baselineSamples++;
            if (baselineSamples >= BASELINE_MIN_SAMPLES) {
                baselineEar /= baselineSamples;
                baselineReady = true;
                logger.debug("EAR 基线校准完成: {}", String.format("%.4f", baselineEar));
            }
            return;
        }

        // 校准完成后：只在新值 >= 当前基线时更新（偏向高值）
        if (ear >= baselineEar) {
            baselineEar = baselineEar * (1 - BASELINE_ALPHA) + ear * BASELINE_ALPHA;
        } else {
            // 新值低于基线时，用中等学习率下调（适应光线/距离变化，但避免眨眼拉低基线）
            baselineEar = baselineEar * (1 - BASELINE_ALPHA * 0.6) + ear * (BASELINE_ALPHA * 0.6);
        }
    }

    /**
     * 获取自适应校准后的闭眼阈值。
     *
     * <p>
     * 基于基线 EAR 的比例来判定闭眼：当 EAR 降到基线的 65% 以下时视为闭眼。 如果基线尚未校准完成，返回用户设定的绝对阈值作为后备。
     * </p>
     *
     * @param fallbackThreshold
     *            基线未就绪时使用的默认阈值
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
        // 闭眼时 EAR 通常降到睁眼的 50%–80%，取 80% 作为判定线以提高灵敏度
        double calibrated = baselineEar * 0.80;
        // 取绝对阈值和比例阈值的较大值，避免过于敏感
        return Math.max(calibrated, fallbackThreshold * 0.8);
    }

    /**
     * 基于EAR范围计算自适应阈值。
     *
     * @param fallbackThreshold
     *            回退默认阈值
     * @return 自适应阈值，采样不足时返回-1
     */
    private double getAdaptiveThresholdFromRange(double fallbackThreshold) {
        if (earRangeHistory.size() < 20) {
            return -1;
        }

        double min = Double.MAX_VALUE, max = Double.MIN_VALUE;
        for (double v : earRangeHistory) {
            if (v < min)
                min = v;
            if (v > max)
                max = v;
        }

        double range = max - min;
        if (range < 0.01) {
            return -1;
        }

        // 阈值设在 EAR 范围的 50% 位置（中点）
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
    public void resetBaseline() {
        baselineEar = 0.0;
        baselineReady = false;
        baselineSamples = 0;
        earRangeHistory.clear();
        logger.debug("EAR 基线已重置");
    }

    /**
     * 计算两点之间的欧氏距离。
     */
    private double distance(Point a, Point b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        return Math.sqrt(dx * dx + dy * dy);
    }
}
