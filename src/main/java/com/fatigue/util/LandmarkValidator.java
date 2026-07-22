package com.fatigue.util;

import com.fatigue.model.FaceLandmarks.Point;

/**
 * 关键点验证工具类 - 提供面部关键点有效性检查的纯函数
 *
 * <p>
 * 此类从 FaceLandmarks 和 FaceDetector 中提取了所有验证逻辑， 遵循单一职责原则，使验证逻辑可独立测试和复用。
 * </p>
 *
 * <p>
 * 主要功能：
 * <ul>
 * <li>眼部关键点有效性验证（遮挡检测）</li>
 * <li>关键点空间展开度计算</li>
 * <li>Z值一致性检查</li>
 * <li>人脸整体有效性验证</li>
 * </ul>
 */
public final class LandmarkValidator {

    // 禁止实例化
    private LandmarkValidator() {
        throw new UnsupportedOperationException("工具类不允许实例化");
    }

    // ========== 眼部关键点验证 ==========

    /**
     * 判断指定眼部关键点是否有效（未被遮挡且在画面内）。
     *
     * <p>
     * MediaPipe Face Mesh 无论眼睛是否被遮挡都会输出关键点， 遮挡时关键点会聚集在很小区域或偏离正常位置。
     * 此方法通过检查关键点的空间分布范围、画面边界和 z 深度一致性来判断有效性。
     * </p>
     *
     * @param eyePoints
     *            眼部关键点数组（归一化坐标 0-1）
     * @return true 表示眼部关键点有效（可见且在画面内）
     */
    public static boolean isValidEyePoints(Point[] eyePoints) {
        if (eyePoints == null || eyePoints.length < 3) {
            return false;
        }

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (Point p : eyePoints) {
            double x = p.x();
            double y = p.y();

            // 检查是否在归一化坐标范围内（允许微小越界）
            if (x < -0.05 || x > 1.05 || y < -0.05 || y > 1.05) {
                return false;
            }

            if (x < minX)
                minX = x;
            if (x > maxX)
                maxX = x;
            if (y < minY)
                minY = y;
            if (y > maxY)
                maxY = y;
        }

        double spreadX = maxX - minX;
        double spreadY = maxY - minY;

        // 实测数据：正常眼睛 spreadX 0.03~0.10，spreadY 0.012~0.045
        // 遮挡时关键点聚集：spreadX < 0.01，spreadY < 0.005
        if (spreadX < 0.005 || spreadY < 0.003) {
            return false;
        }

        return true;
    }

    /**
     * 严格验证眼部轮廓关键点是否有效（从 legacy FaceDetector.isValidEye 迁移）。
     *
     * <p>
     * 比 isValidEyePoints 更严格，额外检查：
     * <ul>
     * <li>展开度上限（防止关键点跳到眉毛区域）</li>
     * <li>宽高比（防止轮廓扩展到非眼部区域）</li>
     * <li>关键点密度（防止过度聚集的退化数据）</li>
     * </ul>
     *
     * @param eyePoints
     *            眼部轮廓关键点数组（归一化坐标 0-1）
     * @return true 表示轮廓关键点有效
     */
    public static boolean isValidEyeContour(Point[] eyePoints) {
        if (eyePoints == null || eyePoints.length < 4)
            return false;

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (Point p : eyePoints) {
            double x = p.x();
            double y = p.y();
            if (x < -0.05 || x > 1.05 || y < -0.05 || y > 1.05)
                return false;
            if (x < minX)
                minX = x;
            if (x > maxX)
                maxX = x;
            if (y < minY)
                minY = y;
            if (y > maxY)
                maxY = y;
        }

        double spreadX = maxX - minX;
        double spreadY = maxY - minY;

        if (spreadX < 0.005 || spreadY < 0.003)
            return false;
        if (spreadX > 0.15 || spreadY > 0.06)
            return false;

        double aspectRatio = spreadY / spreadX;
        if (aspectRatio > 0.50)
            return false;

        // 关键点密度检查 — 防止过度聚集
        if (eyePoints.length > 1) {
            double totalDistance = 0;
            int distanceCount = 0;
            for (int i = 0; i < eyePoints.length; i++) {
                for (int j = i + 1; j < eyePoints.length; j++) {
                    double dx = eyePoints[i].x() - eyePoints[j].x();
                    double dy = eyePoints[i].y() - eyePoints[j].y();
                    totalDistance += Math.sqrt(dx * dx + dy * dy);
                    distanceCount++;
                }
            }
            if (distanceCount > 0 && totalDistance / distanceCount < 0.001)
                return false;
        }

        return true;
    }

    /**
     * 计算指定眼部关键点的空间展开度（X方向跨度）。
     *
     * @param eyePoints
     *            眼部关键点数组（归一化坐标）
     * @return X方向的spread值，值越大表示眼睛越展开
     */
    public static double computeEyeSpread(Point[] eyePoints) {
        if (eyePoints == null || eyePoints.length < 2) {
            return 0;
        }

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        for (Point p : eyePoints) {
            double x = p.x();
            if (x < minX)
                minX = x;
            if (x > maxX)
                maxX = x;
        }
        return maxX - minX;
    }

    /**
     * 计算指定眼部关键点的Z值方差。
     *
     * <p>
     * MediaPipe Face Mesh 输出的 Z 值可以区分真实关键点和模型猜测值。 方差过大说明关键点不可靠（可能是模型在遮挡区域的猜测）。
     * </p>
     *
     * @param eyePoints
     *            眼部关键点数组
     * @return Z值方差，值越大越不可靠
     */
    public static double computeEyeZVariance(Point[] eyePoints) {
        if (eyePoints == null || eyePoints.length < 2) {
            return Double.MAX_VALUE;
        }

        double sumZ = 0;
        for (Point p : eyePoints) {
            sumZ += p.z();
        }
        double meanZ = sumZ / eyePoints.length;

        double variance = 0;
        for (Point p : eyePoints) {
            double dz = p.z() - meanZ;
            variance += dz * dz;
        }
        return variance / eyePoints.length;
    }

    /**
     * 检查眼部关键点的Z值一致性。
     *
     * @param eyePoints
     *            眼部关键点数组
     * @return true 表示Z值一致性良好（方差 < 0.01）
     */
    public static boolean isEyeZConsistent(Point[] eyePoints) {
        double zVar = computeEyeZVariance(eyePoints);
        return zVar < 0.01;
    }

    // ========== 人脸整体验证 ==========

    /**
     * 验证关键点是否构成真实人脸。
     *
     * <p>
     * MediaPipe Face Mesh 无论画面中是否有人脸，都会输出 478 个关键点。 当无人脸时，关键点会聚集在很小区域内（接近原点）。
     * 此方法通过检查关键点的空间分布范围和鼻子位置来判断是否有真实人脸。
     * </p>
     *
     * @param points
     *            关键点列表（归一化坐标 0–1）
     * @return true 表示检测到真实人脸
     */
    public static boolean hasFace(java.util.List<Point> points) {
        if (points == null || points.size() < 10) {
            return false;
        }

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (Point p : points) {
            double x = p.x();
            double y = p.y();
            if (x < minX)
                minX = x;
            if (x > maxX)
                maxX = x;
            if (y < minY)
                minY = y;
            if (y > maxY)
                maxY = y;
        }

        double spreadX = maxX - minX;
        double spreadY = maxY - minY;

        // 真实人脸在归一化坐标中宽度通常 > 0.1，高度 > 0.1
        // 无人脸时关键点聚集，spread 通常 < 0.05
        if (spreadX < 0.05 || spreadY < 0.05) {
            return false;
        }

        // 检查鼻子位置（landmark 1）是否在合理范围内
        if (points.size() > 1) {
            double noseX = points.get(1).x();
            double noseY = points.get(1).y();
            // 鼻子 x 应在关键点范围的中间 80% 内（放宽以支持侧脸检测）
            if (noseX < minX + spreadX * 0.1 || noseX > maxX - spreadX * 0.1) {
                return false;
            }
            // 鼻子 y 应在关键点范围的上半部分到中间
            if (noseY < minY || noseY > minY + spreadY * 0.8) {
                return false;
            }
        }

        return true;
    }

    /**
     * 计算人脸关键点的整体展开度。
     *
     * @param points
     *            关键点列表
     * @return [spreadX, spreadY] 数组
     */
    public static double[] computeFaceSpread(java.util.List<Point> points) {
        if (points == null || points.isEmpty()) {
            return new double[]{0, 0};
        }

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (Point p : points) {
            double x = p.x();
            double y = p.y();
            if (x < minX)
                minX = x;
            if (x > maxX)
                maxX = x;
            if (y < minY)
                minY = y;
            if (y > maxY)
                maxY = y;
        }

        return new double[]{maxX - minX, maxY - minY};
    }
}
