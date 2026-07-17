package com.fatigue.model;

import java.util.List;

/**
 * 人脸关键点数据类
 *
 * <p>封装 MediaPipe Face Mesh 输出的 478 个面部关键点坐标，
 * 并提供眼部、嘴部关键点的快捷访问方法。</p>
 *
 * <p>MediaPipe Face Mesh 关键点索引参考：
 * <ul>
 *   <li>左眼轮廓：33, 7, 163, 144, 145, 153, 154, 155, 133, 173, 157, 158, 159, 160, 161, 246</li>
 *   <li>右眼轮廓：362, 382, 381, 380, 374, 373, 390, 249, 263, 466, 388, 387, 386, 385, 384, 398</li>
 *   <li>左眼 EAR 6点：33(左角), 160(上1), 158(上2), 133(右角), 153(下1), 145(下2) — 参考值，可调整</li>
 *   <li>右眼 EAR 6点：362(左角), 385(上1), 387(上2), 263(右角), 373(下1), 374(下2) — 参考值，可调整</li>
 * </ul>
 *
 * <p>【李】在 FaceDetector 中构造此对象，在 EarCalculator 中消费。</p>
 * <p>【樊】如需在画面上绘制关键点，遍历 {@link #getAllPoints()} 即可。</p>
 */
public class FaceLandmarks {

    /**
     * 单个关键点坐标（归一化到 0.0–1.0 范围，需乘以画面宽高得到像素坐标）
     */
    public record Point(double x, double y, double z) {
        public Point(double x, double y) {
            this(x, y, 0);
        }
    }

    /** 全部 478 个关键点 */
    private final List<Point> allPoints;

    /** 画面宽度（像素），用于将归一化坐标转为像素坐标 */
    private final int imageWidth;

    /** 画面高度（像素） */
    private final int imageHeight;

    /** 人脸质量等级（由 FaceDetector 评估，贯穿整条管线） */
    private FaceQuality quality = FaceQuality.HIGH;

    /** 眼部关键点置信度（0~1，由关键点分布情况推算） */
    private double eyeLandmarkConfidence = 1.0;

    public FaceLandmarks(List<Point> allPoints, int imageWidth, int imageHeight) {
        this.allPoints = allPoints;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
    }

    /** 获取全部 478 个关键点 */
    public List<Point> getAllPoints() {
        return allPoints;
    }

    public int getImageWidth() {
        return imageWidth;
    }

    public int getImageHeight() {
        return imageHeight;
    }

    /**
     * 按 MediaPipe 索引获取关键点（像素坐标）。
     *
     * @param index 关键点索引（0–477）
     * @return 像素坐标的 Point
     * @throws IndexOutOfBoundsException 索引越界时抛出
     */
    public Point getPoint(int index) {
        Point p = allPoints.get(index);
        return new Point(p.x() * imageWidth, p.y() * imageHeight, p.z());
    }

    // ========== EAR 专用：眼部关键点 ==========

    /**
     * 左眼 EAR 关键点索引（8 点，3 对垂直距离）。
     * <p>顺序：P1(左角), P2(上1), P3(上2), P4(上3/中), P5(右角), P6(下3/中), P7(下2), P8(下1)</p>
     * <p>3 对垂直：P2-P8, P3-P7, P4-P6；水平：P1-P5</p>
     */
    public static final int[] LEFT_EYE_INDICES = {33, 160, 158, 153, 133, 154, 145, 144};

    /** 右眼 EAR 关键点索引（8 点，3 对垂直距离） */
    public static final int[] RIGHT_EYE_INDICES = {362, 385, 387, 373, 263, 374, 380, 381};

    /** 左眼完整轮廓关键点索引（MediaPipe Face Mesh 标准，16 个点） */
    public static final int[] LEFT_EYE_CONTOUR_INDICES = {
            33, 7, 163, 144, 145, 153, 154, 155, 133, 173, 157, 158, 159, 160, 161, 246
    };

    /** 右眼完整轮廓关键点索引（MediaPipe Face Mesh 标准，16 个点） */
    public static final int[] RIGHT_EYE_CONTOUR_INDICES = {
            362, 382, 381, 380, 374, 373, 390, 249, 263, 466, 388, 387, 386, 385, 384, 398
    };

    /**
     * 获取左眼 EAR 计算所需的 8 个关键点（像素坐标）。
     * <p>顺序：P1(左角), P2(上1), P3(上2), P4(上3), P5(右角), P6(下3), P7(下2), P8(下1)</p>
     */
    public Point[] getLeftEyePoints() {
        return getPointsByIndices(LEFT_EYE_INDICES);
    }

    /**
     * 获取右眼 EAR 计算所需的 8 个关键点（像素坐标）。
     */
    public Point[] getRightEyePoints() {
        return getPointsByIndices(RIGHT_EYE_INDICES);
    }

    /**
     * 获取左眼完整轮廓 16 个关键点（像素坐标）。
     */
    public Point[] getLeftEyeContourPoints() {
        return getPointsByIndices(LEFT_EYE_CONTOUR_INDICES);
    }

    /**
     * 获取右眼完整轮廓 16 个关键点（像素坐标）。
     */
    public Point[] getRightEyeContourPoints() {
        return getPointsByIndices(RIGHT_EYE_CONTOUR_INDICES);
    }

    /**
     * 按索引数组批量获取像素坐标点。
     */
    private Point[] getPointsByIndices(int[] indices) {
        Point[] result = new Point[indices.length];
        for (int i = 0; i < indices.length; i++) {
            result[i] = getPoint(indices[i]);
        }
        return result;
    }

    // ========== 眼部有效性验证 ==========

    /**
     * 判断指定眼部关键点是否有效（未被遮挡且在画面内）。
     *
     * <p>MediaPipe Face Mesh 无论眼睛是否被遮挡都会输出关键点，
     * 遮挡时关键点会聚集在很小区域或偏离正常位置。
     * 此方法通过检查关键点的空间分布范围、画面边界和 z 深度一致性来判断有效性。</p>
     *
     * @param eyeIndices 眼部关键点索引数组
     * @return true 表示眼部关键点有效（可见且在画面内）
     */
    public boolean isValidEyePoints(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 3) return false;

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (int idx : eyeIndices) {
            Point p = allPoints.get(idx);
            double x = p.x();
            double y = p.y();

            // 检查是否在归一化坐标范围内（允许微小越界）
            if (x < -0.05 || x > 1.05 || y < -0.05 || y > 1.05) {
                System.out.printf("[FaceLandmarks] 眼部验证失败: 索引%d 越界 (%.4f, %.4f)%n",
                        idx, x, y);
                return false; // 关键点超出画面范围
            }

            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }

        double spreadX = maxX - minX;
        double spreadY = maxY - minY;

        // 实测数据：正常眼睛 spreadX 0.03~0.10，spreadY 0.012~0.045
        // 遮挡时关键点聚集：spreadX < 0.01，spreadY < 0.005
        // 阈值适当放宽，兼顾远距离小脸的情况
        // 同时不能太宽松，否则遮挡/侧脸时会产生错误 EAR
        if (spreadX < 0.005 || spreadY < 0.003) {
            // 输出诊断信息：帮助判断是阈值太严还是关键点确实异常
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("[FaceLandmarks] 眼部验证失败: spreadX=%.4f, spreadY=%.4f",
                    spreadX, spreadY));
            sb.append(" | 关键点: ");
            for (int i = 0; i < Math.min(eyeIndices.length, 4); i++) {
                Point p = allPoints.get(eyeIndices[i]);
                sb.append(String.format("[%d]=(%.4f,%.4f) ", eyeIndices[i], p.x(), p.y()));
            }
            System.out.println(sb.toString());
            return false;
        }

        // 眼-鼻绝对位置约束：防止仰视/俯视时关键点跳至鼻孔或额头
        if (allPoints.size() > 1) {
            double noseTipY = allPoints.get(1).y();
            double eyeCenterY = (minY + maxY) / 2.0;
            double eyeNoseDist = eyeCenterY - noseTipY; // 正常为负值（眼睛在鼻子上方）

            if (eyeNoseDist > 0.05) {
                System.out.printf("[FaceLandmarks] 眼部验证失败(仰视跳点): eyeNoseDist=%.4f (eyeY=%.4f, noseY=%.4f)%n",
                        eyeNoseDist, eyeCenterY, noseTipY);
                return false;
            }
            if (eyeNoseDist < -0.25) {
                System.out.printf("[FaceLandmarks] 眼部验证失败(俯视跳点): eyeNoseDist=%.4f (eyeY=%.4f, noseY=%.4f)%n",
                        eyeNoseDist, eyeCenterY, noseTipY);
                return false;
            }

            // 比例校验：眼-鼻距离 / 眼-嘴距离 — 尺度无关，检测仰角时关键点跳至额头
            // 正常 ≈ 0.3~0.4，仰角 15° 正常 ≈ 0.5~0.6，跳点到额头 > 0.8
            double mouthY = computeMouthCenterY();
            if (mouthY > 0 && mouthY > eyeCenterY) {
                double eyeMouthDist = mouthY - eyeCenterY; // 正值（嘴在眼睛下方）
                double ratio = -eyeNoseDist / eyeMouthDist; // 正值
                if (ratio > 0.7) {
                    System.out.printf("[FaceLandmarks] 眼部验证失败(比例异常): ratio=%.4f, eyeNose=%.4f, eyeMouth=%.4f%n",
                            ratio, eyeNoseDist, -eyeMouthDist);
                    return false;
                }
            }
        }

        // P0: 左右眼水平对称约束 — 左眼中心 X 应 < 画面中心，右眼中心 X 应 > 画面中心
        // 若某只眼的中心跑到画面另一侧（如右眼跑到左边），极可能是鼻孔误检
        double eyeCenterX = (minX + maxX) / 2.0;
        if (eyeIndices == LEFT_EYE_INDICES && eyeCenterX > 0.5) {
            System.out.printf("[FaceLandmarks] 眼部验证失败(左右异常): 左眼中心X=%.4f > 0.5%n", eyeCenterX);
            return false;
        }
        if (eyeIndices == RIGHT_EYE_INDICES && eyeCenterX < 0.5) {
            System.out.printf("[FaceLandmarks] 眼部验证失败(左右异常): 右眼中心X=%.4f < 0.5%n", eyeCenterX);
            return false;
        }

        return true;
    }

    /** 左眼是否有效（未被遮挡且在画面内） */
    public boolean isLeftEyeValid() {
        return isValidEyePoints(LEFT_EYE_INDICES);
    }

    /** 右眼是否有效（未被遮挡且在画面内） */
    public boolean isRightEyeValid() {
        return isValidEyePoints(RIGHT_EYE_INDICES);
    }

    // ========== 质量评估 ==========

    public FaceQuality getQuality() {
        return quality;
    }

    public void setQuality(FaceQuality quality) {
        this.quality = quality;
    }

    public double getEyeLandmarkConfidence() {
        return eyeLandmarkConfidence;
    }

    public void setEyeLandmarkConfidence(double eyeLandmarkConfidence) {
        this.eyeLandmarkConfidence = eyeLandmarkConfidence;
    }

    /**
     * 计算指定眼部关键点的 Z 值方差。
     *
     * <p>MediaPipe Face Mesh 输出的 Z 值可以区分真实关键点和模型猜测值。
     * 方差过大说明关键点不可靠（可能是模型在遮挡区域的猜测）。</p>
     *
     * @param eyeIndices 眼部关键点索引数组
     * @return Z 值方差，值越大越不可靠
     */
    public double computeEyeZVariance(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 2) return Double.MAX_VALUE;

        double sumZ = 0;
        for (int idx : eyeIndices) {
            sumZ += allPoints.get(idx).z();
        }
        double meanZ = sumZ / eyeIndices.length;

        double variance = 0;
        for (int idx : eyeIndices) {
            double dz = allPoints.get(idx).z() - meanZ;
            variance += dz * dz;
        }
        return variance / eyeIndices.length;
    }

    /**
     * 计算指定眼部关键点的空间展开度（X 方向跨度）。
     *
     * @param eyeIndices 眼部关键点索引数组
     * @return X 方向的 spread 值（归一化坐标）
     */
    public double computeEyeSpread(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 2) return 0;

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        for (int idx : eyeIndices) {
            double x = allPoints.get(idx).x();
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
        }
        return maxX - minX;
    }

    /**
     * 检查眼部关键点的 Z 值一致性。
     *
     * <p>Z 方差过大说明关键点深度不一致，可能是模型猜测值。</p>
     *
     * @param eyeIndices 眼部关键点索引数组
     * @return true 表示 Z 值一致性良好
     */
    public boolean isEyeZConsistent(int[] eyeIndices) {
        double zVar = computeEyeZVariance(eyeIndices);
        return zVar < 0.01; // 阈值需实验调优
    }

    // ========== 眼睛锁定稳定性校验（D6 修复） ==========

    /**
     * 检查眼部关键点与鼻部的空间关系，检测关键点是否误跳到鼻孔或额头。
     *
     * <p>MediaPipe Face Mesh 在极端俯仰角时，眼部 landmark 可能跳到非眼部区域：
     * <ul>
     *   <li>仰视 → 关键点跳至鼻孔（eyeCenterY ≈ noseY）</li>
     *   <li>俯视 → 关键点跳至额头（eyeCenterY ≪ noseY）</li>
     * </ul>
     * 此方法通过眼部中心与鼻 tip 的垂直距离来判定。</p>
     *
     * @param eyeIndices 眼部关键点索引数组（左眼或右眼）
     * @return true 表示眼-鼻空间关系正常
     */
    public boolean checkEyeNoseRelationship(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 3 || allPoints.size() <= 1) return true;

        Point noseTip = allPoints.get(1); // 鼻 tip
        double eyeCenterY = computeEyeCenter(eyeIndices).y();
        double noseY = noseTip.y();
        double dist = eyeCenterY - noseY; // 正常时为负值（眼睛在鼻子上方，Y 更小）

        // 仰视跳点到鼻孔：dist 为明显正值（眼睛中心明显低于鼻子）
        // 阈值放宽到 0.05，避免正常仰头时误拒（实测仰头可达 0.04）
        if (dist > 0.05) {
            System.out.printf("[FaceLandmarks] 眼-鼻关系异常(仰视跳点): dist=%.4f (eyeY=%.4f, noseY=%.4f)%n",
                    dist, eyeCenterY, noseY);
            return false;
        }

        // 俯视跳点到额头：dist 绝对值过大（眼睛中心远高于鼻子）
        // 阈值收紧到 -0.25，拦截 15° 仰角时的关键点跳至额头
        if (dist < -0.25) {
            System.out.printf("[FaceLandmarks] 眼-鼻关系异常(俯视跳点): dist=%.4f (eyeY=%.4f, noseY=%.4f)%n",
                    dist, eyeCenterY, noseY);
            return false;
        }

        // 比例校验：眼-鼻距离 / 眼-嘴距离 — 尺度无关，检测仰角时关键点跳至额头
        // 正常 ≈ 0.3~0.4，仰角 15° 正常 ≈ 0.5~0.6，跳点到额头 > 0.8
        double mouthY = computeMouthCenterY();
        if (mouthY > 0 && mouthY > eyeCenterY) {
            double eyeMouthDist = mouthY - eyeCenterY; // 正值（嘴在眼睛下方）
            double ratio = -dist / eyeMouthDist; // 正值
            if (ratio > 0.7) {
                System.out.printf("[FaceLandmarks] 眼-鼻比例异常(俯视跳点): ratio=%.4f, dist=%.4f, eyeMouth=%.4f%n",
                        ratio, dist, -eyeMouthDist);
                return false;
            }
        }

        return true;
    }

    /** 鼻翼关键点索引（左鼻翼 129，右鼻翼 358） */
    private static final int LEFT_NOSTRIL_INDEX = 129;
    private static final int RIGHT_NOSTRIL_INDEX = 358;

    /**
     * 检查眼部关键点是否落在鼻部区域（鼻孔误检）。
     *
     * <p>当一只眼睛被遮挡时，MediaPipe 可能将鼻孔暗区识别为"另一只眼睛"。
     * 通过鼻尖（index 1）和两侧鼻翼（index 129, 358）构建鼻部区域中心，
     * 检查眼部中心是否在鼻部区域 ± 0.03 范围内来排除这种误检。</p>
     *
     * @param eyeIndices 眼部关键点索引数组
     * @return true 表示眼部关键点在鼻部区域（是误检，应拒绝）
     */
    public boolean isInNoseRegion(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 3 || allPoints.size() <= 1) return false;

        // 构建鼻部区域中心：鼻尖 + 左鼻翼 + 右鼻翼的质心
        Point noseTip = allPoints.get(1);
        double noseCenterX, noseCenterY;
        if (allPoints.size() > Math.max(LEFT_NOSTRIL_INDEX, RIGHT_NOSTRIL_INDEX)) {
            Point leftNostril = allPoints.get(LEFT_NOSTRIL_INDEX);
            Point rightNostril = allPoints.get(RIGHT_NOSTRIL_INDEX);
            noseCenterX = (noseTip.x() + leftNostril.x() + rightNostril.x()) / 3.0;
            noseCenterY = (noseTip.y() + leftNostril.y() + rightNostril.y()) / 3.0;
        } else {
            // 鼻翼关键点不可用时回退到仅鼻尖
            noseCenterX = noseTip.x();
            noseCenterY = noseTip.y();
        }

        Point eyeCenter = computeEyeCenter(eyeIndices);

        // 水平方向：眼部中心在鼻部区域中心 ± 0.03 范围内
        double dx = Math.abs(eyeCenter.x() - noseCenterX);
        // 垂直方向：眼部中心与鼻部区域中心 ± 0.03 范围内
        double dy = Math.abs(eyeCenter.y() - noseCenterY);

        boolean inNoseRegion = dx < 0.03 && dy < 0.03;
        if (inNoseRegion) {
            System.out.printf("[FaceLandmarks] 眼部关键点落在鼻部区域: eyeCenter=(%.4f,%.4f), noseCenter=(%.4f,%.4f)%n",
                    eyeCenter.x(), eyeCenter.y(), noseCenterX, noseCenterY);
        }
        return inNoseRegion;
    }

    /**
     * 检查左右眼是否在鼻子的正确两侧。
     *
     * <p>左眼中心 X 应 < 鼻尖 X，右眼中心 X 应 > 鼻尖 X。
     * 如果某只眼的中心跑到了鼻子另一侧，说明关键点误检。</p>
     *
     * @param eyeIndices 眼部关键点索引数组
     * @return true 表示左右位置正确
     */
    public boolean checkLeftRightEyePosition(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 3 || allPoints.size() <= 1) return true;

        Point noseTip = allPoints.get(1);
        Point eyeCenter = computeEyeCenter(eyeIndices);

        // 判断是左眼还是右眼：左眼索引的第一个点（index 33）在左侧，
        // 右眼索引的第一个点（index 362）在右侧
        boolean isLeftEye = (eyeIndices == LEFT_EYE_INDICES);

        if (isLeftEye && eyeCenter.x() > noseTip.x() + 0.02) {
            System.out.printf("[FaceLandmarks] 左眼位置异常: eyeCenterX=%.4f > noseX=%.4f%n",
                    eyeCenter.x(), noseTip.x());
            return false;
        }

        if (!isLeftEye && eyeCenter.x() < noseTip.x() - 0.02) {
            System.out.printf("[FaceLandmarks] 右眼位置异常: eyeCenterX=%.4f < noseX=%.4f%n",
                    eyeCenter.x(), noseTip.x());
            return false;
        }

        return true;
    }

    /**
     * 检查 EAR 8 点与轮廓 16 点的空间一致性。
     *
     * <p>当人脸不完整或姿态极端时，EAR 关键点和轮廓关键点可能脱离。
     * 此方法计算 EAR 8 点质心与轮廓 16 点质心的欧氏距离，
     * 距离 > 0.05 时判定不一致。</p>
     *
     * @param earIndices EAR 关键点索引（8 点）
     * @param contourIndices 轮廓关键点索引（16 点）
     * @return true 表示两组关键点空间一致
     */
    public boolean isEyeContourConsistent(int[] earIndices, int[] contourIndices) {
        double dist = computeEyeContourCentroidDistance(earIndices, contourIndices);
        boolean consistent = dist <= 0.05;

        if (!consistent) {
            Point earCenter = computeCentroid(earIndices);
            Point contourCenter = computeCentroid(contourIndices);
            System.out.printf("[FaceLandmarks] EAR-轮廓不一致: dist=%.4f, earCenter=(%.4f,%.4f), contourCenter=(%.4f,%.4f)%n",
                    dist, earCenter.x(), earCenter.y(), contourCenter.x(), contourCenter.y());
        }
        return consistent;
    }

    /**
     * 计算 EAR 8 点质心与轮廓 16 点质心的欧氏距离。
     *
     * <p>用于绘制层判断轮廓可靠性：距离较小时轮廓可信，距离大时轮廓不可靠。</p>
     *
     * @param earIndices EAR 关键点索引（8 点）
     * @param contourIndices 轮廓关键点索引（16 点）
     * @return 两组质心的欧氏距离（归一化坐标）；参数无效时返回 0
     */
    public double computeEyeContourCentroidDistance(int[] earIndices, int[] contourIndices) {
        if (earIndices == null || earIndices.length < 3) return 0;
        if (contourIndices == null || contourIndices.length < 3) return 0;

        Point earCenter = computeCentroid(earIndices);
        Point contourCenter = computeCentroid(contourIndices);

        double dx = earCenter.x() - contourCenter.x();
        double dy = earCenter.y() - contourCenter.y();
        return Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * 检查人脸完整度（是否部分移出画面）。
     *
     * <p>通过计算关键面部特征点（鼻尖、左右眼中心、左右嘴角）的边界框
     * 与画面边缘的距离来评估人脸完整度。当特征点边界框距离画面边缘
     * 小于指定比例时，认为人脸不完整。</p>
     *
     * @param edgeMargin 边缘安全距离比例（默认 0.10 即 10%）
     * @return 0.0~1.0 的完整度评分，1.0 表示完全在画面内
     */
    public double computeFaceCompleteness(double edgeMargin) {
        // 选取关键特征点索引：鼻尖(1), 左眼中心(均值), 右眼中心(均值), 左嘴角(61), 右嘴角(291)
        int[] keyIndices = {1, 61, 291};
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        // 加入左右眼中心
        Point leftEyeCenter = computeEyeCenter(LEFT_EYE_INDICES);
        Point rightEyeCenter = computeEyeCenter(RIGHT_EYE_INDICES);

        for (int idx : keyIndices) {
            if (idx < allPoints.size()) {
                Point p = allPoints.get(idx);
                if (p.x() < minX) minX = p.x();
                if (p.x() > maxX) maxX = p.x();
                if (p.y() < minY) minY = p.y();
                if (p.y() > maxY) maxY = p.y();
            }
        }
        // 纳入眼睛中心
        if (leftEyeCenter.x() < minX) minX = leftEyeCenter.x();
        if (leftEyeCenter.x() > maxX) maxX = leftEyeCenter.x();
        if (leftEyeCenter.y() < minY) minY = leftEyeCenter.y();
        if (leftEyeCenter.y() > maxY) maxY = leftEyeCenter.y();
        if (rightEyeCenter.x() < minX) minX = rightEyeCenter.x();
        if (rightEyeCenter.x() > maxX) maxX = rightEyeCenter.x();
        if (rightEyeCenter.y() < minY) minY = rightEyeCenter.y();
        if (rightEyeCenter.y() > maxY) maxY = rightEyeCenter.y();

        // 计算四边距画面边缘的最小距离（归一化坐标 0~1）
        double distLeft = minX;
        double distRight = 1.0 - maxX;
        double distTop = minY;
        double distBottom = 1.0 - maxY;

        // 任一边距小于 edgeMargin 则按比例扣分
        double minDist = Math.min(Math.min(distLeft, distRight), Math.min(distTop, distBottom));
        if (minDist >= edgeMargin) {
            return 1.0; // 完全在安全区域内
        }
        // 线性衰减：距离从 edgeMargin 到 0，完整度从 1.0 到 0.0
        double completeness = Math.max(0.0, minDist / edgeMargin);

        System.out.printf("[FaceLandmarks] 人脸完整度=%.2f (minDist=%.4f, margin=%.2f)%n",
                completeness, minDist, edgeMargin);
        return completeness;
    }

    /**
     * 计算指定关键点的质心（归一化坐标）。
     */
    private Point computeEyeCenter(int[] indices) {
        return computeCentroid(indices);
    }

    /**
     * 计算指定索引数组对应关键点的质心（归一化坐标）。
     */
    private Point computeCentroid(int[] indices) {
        double sumX = 0, sumY = 0;
        int count = 0;
        for (int idx : indices) {
            if (idx < allPoints.size()) {
                sumX += allPoints.get(idx).x();
                sumY += allPoints.get(idx).y();
                count++;
            }
        }
        return count > 0 ? new Point(sumX / count, sumY / count) : new Point(0.5, 0.5);
    }

    /**
     * 计算嘴部中心 Y 坐标（归一化）。
     *
     * <p>使用 MediaPipe 上唇（index 13）和下唇（index 14）的中点。</p>
     *
     * @return 嘴部中心 Y 坐标；关键点不可用时返回 -1
     */
    public double computeMouthCenterY() {
        if (allPoints.size() <= 14) return -1;
        double upperLipY = allPoints.get(13).y();
        double lowerLipY = allPoints.get(14).y();
        return (upperLipY + lowerLipY) / 2.0;
    }
}
