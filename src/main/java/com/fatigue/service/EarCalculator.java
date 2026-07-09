package com.fatigue.service;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;

/**
 * EAR（Eye Aspect Ratio）计算器
 *
 * <p>根据人脸关键点的眼部坐标计算眼睛纵横比，用于判断是否闭眼。</p>
 *
 * <p>【算法原理】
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
 * <p>【李】此类的计算逻辑已完整，无需修改。
 * 只需确保 FaceLandmarks 中的眼部关键点索引正确。</p>
 */
public class EarCalculator {

    /**
     * 计算单只眼睛的 EAR 值。
     *
     * <p>输入 6 个关键点（按顺序）：
     * P1=眼角左, P2=上眼睑1, P3=上眼睑2, P4=眼角右, P5=下眼睑1, P6=下眼睑2</p>
     *
     * @param eyePoints 6 个眼部关键点（像素坐标）
     * @return EAR 值（通常 0.1–0.4 之间）
     */
    public double calculateEar(Point[] eyePoints) {
        if (eyePoints.length != 6) {
            throw new IllegalArgumentException("需要恰好 6 个眼部关键点，当前: " + eyePoints.length);
        }

        Point p1 = eyePoints[0]; // 左眼角
        Point p2 = eyePoints[1]; // 上眼睑 1
        Point p3 = eyePoints[2]; // 上眼睑 2
        Point p4 = eyePoints[3]; // 右眼角
        Point p5 = eyePoints[4]; // 下眼睑 1
        Point p6 = eyePoints[5]; // 下眼睑 2

        // 垂直距离：上眼睑到对应下眼睑
        double vertical1 = distance(p2, p6);
        double vertical2 = distance(p3, p5);

        // 水平距离：左眼角到右眼角
        double horizontal = distance(p1, p4);

        // 防止除零
        if (horizontal < 1e-6) {
            return 0.0;
        }

        return (vertical1 + vertical2) / (2.0 * horizontal);
    }

    /**
     * 计算左右眼的平均 EAR 值（仅计算有效的眼睛）。
     *
     * <p>分别检查左右眼关键点是否有效（未被遮挡、在画面内），
     * 只计算有效眼睛的 EAR 并取平均。双眼都无效时返回 -1。</p>
     *
     * @param landmarks 人脸关键点数据
     * @return 有效眼睛的平均 EAR 值；双眼都无效时返回 -1
     */
    public double calculateAverageEar(FaceLandmarks landmarks) {
        boolean leftValid = landmarks.isLeftEyeValid();
        boolean rightValid = landmarks.isRightEyeValid();

        if (!leftValid && !rightValid) {
            return -1; // 双眼都无效（遮挡或超出画面），无法计算 EAR
        }

        if (leftValid && rightValid) {
            double leftEar = calculateEar(landmarks.getLeftEyePoints());
            double rightEar = calculateEar(landmarks.getRightEyePoints());
            return (leftEar + rightEar) / 2.0;
        } else if (leftValid) {
            return calculateEar(landmarks.getLeftEyePoints());
        } else {
            return calculateEar(landmarks.getRightEyePoints());
        }
    }

    /**
     * 对 EAR 序列做滑动平均（平滑滤波），减少关键点抖动导致的噪声。
     *
     * <p>【李】建议在 MainController 中维护一个 earHistory 队列，
     * 每帧调用此方法获取平滑后的 EAR。</p>
     *
     * @param earValues 最近 N 帧的 EAR 值数组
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

    /**
     * 计算两点之间的欧氏距离。
     */
    private double distance(Point a, Point b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        return Math.sqrt(dx * dx + dy * dy);
    }
}
