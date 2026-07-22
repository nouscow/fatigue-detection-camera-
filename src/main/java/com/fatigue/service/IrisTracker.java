package com.fatigue.service;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 虹膜追踪器 — 计算视线方向。
 *
 * <p>
 * 使用 MediaPipe 虹膜关键点（468-477）和眼角关键点，
 * 计算虹膜中心相对于眼角的偏移比例，作为视线方向的近似。
 * </p>
 *
 * <p>
 * 输出：
 * <ul>
 * <li>gazeX ∈ [-1, 1]：负值看左，正值看右</li>
 * <li>gazeY ∈ [-1, 1]：负值看上，正值看下</li>
 * </ul>
 * 值越大表示偏离中心越远。
 * </p>
 */
public class IrisTracker {

    private static final Logger logger = LoggerFactory.getLogger(IrisTracker.class);

    /** 虹膜偏移归一化到 [-1, 1] 的缩放因子 */
    private static final double GAZE_NORMALIZE_FACTOR = 3.0;

    /**
     * 估计视线方向。
     *
     * @param landmarks 人脸关键点
     * @return double[2] = {gazeX, gazeY}，或 null 表示不可估计
     */
    public double[] estimateGaze(FaceLandmarks landmarks) {
        try {
            // 左眼虹膜中心
            Point leftIris = landmarks.computeLeftIrisCenter();
            Point leftEyeInner = landmarks.getPoint(FaceLandmarks.LEFT_EYE_INNER_INDEX);
            Point leftEyeOuter = landmarks.getPoint(FaceLandmarks.LEFT_EYE_OUTER_INDEX);

            // 右眼虹膜中心
            Point rightIris = landmarks.computeRightIrisCenter();
            Point rightEyeInner = landmarks.getPoint(FaceLandmarks.RIGHT_EYE_INNER_INDEX);
            Point rightEyeOuter = landmarks.getPoint(FaceLandmarks.RIGHT_EYE_OUTER_INDEX);

            // 左右眼分别计算水平偏移
            double leftEyeWidth = distance(leftEyeInner, leftEyeOuter);
            double rightEyeWidth = distance(rightEyeInner, rightEyeOuter);

            if (leftEyeWidth < 1e-6 || rightEyeWidth < 1e-6) {
                return null;
            }

            // 左眼水平偏移：正→看右（虹膜靠近内眼角），负→看左（虹膜靠近外眼角）
            double leftGazeX = (leftIris.x() - leftEyeOuter.x()) / leftEyeWidth * 2.0 - 1.0;
            // 右眼水平偏移：正→看左（虹膜靠近内眼角），负→看右（虹膜靠近外眼角）
            double rightGazeX = (rightIris.x() - rightEyeOuter.x()) / rightEyeWidth * 2.0 - 1.0;

            // 双眼平均水平偏移（右眼取反以对齐方向）
            double gazeX = (leftGazeX + rightGazeX) / 2.0;

            // 水平偏移归一化到 [-1, 1]
            gazeX = Math.max(-1.0, Math.min(1.0, gazeX * GAZE_NORMALIZE_FACTOR));

            // 垂直方向：使用左眼和右眼的平均值
            double leftEyeHeight = (leftIris.y() - leftEyeOuter.y()) / leftEyeWidth;
            double rightEyeHeight = (rightIris.y() - rightEyeOuter.y()) / rightEyeWidth;
            double gazeY = (leftEyeHeight + rightEyeHeight) / 2.0;
            gazeY = Math.max(-1.0, Math.min(1.0, gazeY * GAZE_NORMALIZE_FACTOR));

            return new double[]{gazeX, gazeY};
        } catch (Exception e) {
            logger.debug("视线估计失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 判断是否正在看向偏离中心的方向。
     *
     * @param gaze      视线方向数组 [gazeX, gazeY]
     * @param threshold 偏离阈值（默认 0.5）
     * @return true 表示偏离中心
     */
    public boolean isLookingAway(double[] gaze, double threshold) {
        if (gaze == null || gaze.length < 2) {
            return false;
        }
        return Math.abs(gaze[0]) > threshold || Math.abs(gaze[1]) > threshold;
    }

    /**
     * 判断眼睛是否闭合（虹膜不可见）。
     * <p>
     * 当虹膜关键点 spread 骤降时，表示虹膜不可见（闭眼或遮挡）。
     * </p>
     */
    public boolean isIrisOccluded(FaceLandmarks landmarks) {
        try {
            Point[] leftIris = landmarks.getLeftIrisPoints();
            Point[] rightIris = landmarks.getRightIrisPoints();
            double leftSpread = computeSpread(leftIris);
            double rightSpread = computeSpread(rightIris);
            return leftSpread < 0.002 && rightSpread < 0.002;
        } catch (Exception e) {
            return true;
        }
    }

    private double computeSpread(Point[] points) {
        if (points == null || points.length < 2) return 0;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        for (Point p : points) {
            if (p.x() < minX) minX = p.x();
            if (p.x() > maxX) maxX = p.x();
        }
        return maxX - minX;
    }

    private double distance(Point a, Point b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        return Math.sqrt(dx * dx + dy * dy);
    }
}
