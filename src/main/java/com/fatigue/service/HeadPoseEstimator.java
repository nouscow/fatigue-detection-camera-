package com.fatigue.service;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 头部姿态估计器 — 基于关键点比值的 yaw/pitch/roll 估计。
 *
 * <p>
 * 使用 6 个标准面部参考点的几何关系计算近似角度，避免 solvePnP 的相机标定依赖。
 * </p>
 *
 * <p>
 * 输出角度（度）：yaw（左右转动）、pitch（上下俯仰）、roll（头部倾斜）。
 * </p>
 */
public class HeadPoseEstimator {

    private static final Logger logger = LoggerFactory.getLogger(HeadPoseEstimator.class);

    /** 人脸 6 参考点索引：[鼻尖, 下巴, 左外眼角, 右外眼角, 左嘴角, 右嘴角] */
    private static final int[] POSE_REF_INDICES = {
        FaceLandmarks.NOSE_TIP_INDEX,
        FaceLandmarks.CHIN_INDEX,
        FaceLandmarks.LEFT_EYE_OUTER_INDEX,
        FaceLandmarks.RIGHT_EYE_OUTER_INDEX,
        FaceLandmarks.LEFT_MOUTH_CORNER_INDEX,
        FaceLandmarks.RIGHT_MOUTH_CORNER_INDEX
    };

    /**
     * 估计头部姿态角度。
     *
     * @param landmarks 人脸关键点
     * @return double[3] = {yaw, pitch, roll}（角度制），失败返回 null
     */
    public double[] estimate(FaceLandmarks landmarks) {
        try {
            Point[] refPoints = landmarks.getHeadPoseReferencePoints();
            if (refPoints.length < 6) {
                return null;
            }

            Point noseTip = refPoints[0];
            Point chin = refPoints[1];
            Point leftEye = refPoints[2];
            Point rightEye = refPoints[3];
            Point leftMouth = refPoints[4];
            Point rightMouth = refPoints[5];

            // 面部参考中线
            double eyeMidX = (leftEye.x() + rightEye.x()) / 2.0;
            double eyeMidY = (leftEye.y() + rightEye.y()) / 2.0;
            double mouthMidX = (leftMouth.x() + rightMouth.x()) / 2.0;

            // Yaw（左右转动）：鼻尖水平偏移相对于眼-嘴中线的比例
            // 正值表示看向右侧，负值表示看向左侧
            double faceMidX = (eyeMidX + mouthMidX) / 2.0;
            double faceWidth = Math.abs(rightEye.x() - leftEye.x()) * 2.5;
            double yaw = faceWidth > 0
                    ? (noseTip.x() - faceMidX) / faceWidth * 90
                    : 0;
            yaw = clampAngle(yaw, 90);

            // Pitch（上下俯仰）：(noseY - eyeMidY) / (chinY - eyeMidY) 映射到角度
            // 正值表示低头，负值表示抬头
            double faceHeight = chin.y() - eyeMidY;
            double pitchRatio = faceHeight > 1e-6
                    ? (noseTip.y() - eyeMidY) / faceHeight
                    : 0.33;
            // pitchRatio 0.22~0.45 映射到 ±30 度
            double pitch = (0.33 - pitchRatio) * 180;
            pitch = clampAngle(pitch, 60);

            // Roll（头部倾斜）：两眼连线与水平线的夹角
            double eyeDy = rightEye.y() - leftEye.y();
            double eyeDx = rightEye.x() - leftEye.x();
            double roll = Math.toDegrees(Math.atan2(eyeDy, eyeDx));
            roll = clampAngle(roll, 45);

            return new double[]{yaw, pitch, roll};
        } catch (Exception e) {
            logger.debug("头部姿态估计失败: {}", e.getMessage());
            return null;
        }
    }

    private static double clampAngle(double value, double maxAbs) {
        return Math.max(-maxAbs, Math.min(maxAbs, value));
    }
}
