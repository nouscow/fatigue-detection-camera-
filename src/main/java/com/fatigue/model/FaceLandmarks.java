package com.fatigue.model;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 人脸关键点数据类
 *
 * <p>
 * 封装 MediaPipe Face Mesh 输出的 478 个面部关键点坐标， 并提供眼部、嘴部关键点的快捷访问方法。
 * </p>
 *
 * <p>
 * MediaPipe Face Mesh 关键点索引参考：
 * <ul>
 * <li>左眼轮廓：33, 7, 163, 144, 145, 153, 154, 155, 133, 173, 157, 158, 159, 160,
 * 161, 246</li>
 * <li>右眼轮廓：362, 382, 381, 380, 374, 373, 390, 249, 263, 466, 388, 387, 386,
 * 385, 384, 398</li>
 * <li>左眼 EAR 6点：33(左角), 160(上1), 158(上2), 133(右角), 153(下1), 145(下2) —
 * 参考值，可调整</li>
 * <li>右眼 EAR 6点：362(左角), 385(上1), 387(上2), 263(右角), 373(下1), 374(下2) —
 * 参考值，可调整</li>
 * </ul>
 *
 * <p>
 * 【李】在 FaceDetector 中构造此对象，在 EarCalculator 中消费。
 * </p>
 * <p>
 * 【樊】如需在画面上绘制关键点，遍历 {@link #getAllPoints()} 即可。
 * </p>
 */
public class FaceLandmarks {

    private static final Logger logger = LoggerFactory.getLogger(FaceLandmarks.class);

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

    /** 人脸识别结果（由 DetectionPipeline 异步识别后绑定，供 UI 层直接读取） */
    private com.fatigue.db.entity.Person identifiedPerson;

    /** 人脸 embedding 向量（由 DetectionPipeline 异步提取后绑定，供注册功能使用） */
    private float[] faceEmbedding;

    // ========== 多人脸优化 v3：逐脸跟踪与信号处理字段 ==========

    /** 原始检测矩形 [x, y, w, h]（像素坐标），由 FaceDetectorService 写入，用于 IoU 匹配 */
    private int[] detectionRect;

    /** 跨帧稳定标识，-1 表示未分配。由 DetectionPipeline.assignFaceIds 写入 */
    private int faceId = -1;

    /** 经信号处理后的 EAR（由 Pipeline 逐脸处理填充，-1 表示无效） */
    private double currentEar = -1;

    /** EAR 是否有效 */
    private boolean earValid = false;

    /** 逐脸疲劳指数 0-100（由 Pipeline 逐脸处理填充） */
    private double fatigueIndex = 0;

    /** 逐脸疲劳状态（由 Pipeline 逐脸处理填充） */
    private FatigueState fatigueState = FatigueState.NORMAL;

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
     * @param index
     *            关键点索引（0–477）
     * @return 像素坐标的 Point
     * @throws IndexOutOfBoundsException
     *             索引越界时抛出
     */
    public Point getPoint(int index) {
        Point p = allPoints.get(index);
        return new Point(p.x() * imageWidth, p.y() * imageHeight, p.z());
    }

    // ========== EAR 专用：眼部关键点 ==========

    /**
     * 左眼 EAR 关键点索引（8 点，3 对垂直距离）。
     * <p>
     * 顺序：P1(左角), P2(上1), P3(上2), P4(上3/中), P5(右角), P6(下3/中), P7(下2), P8(下1)
     * </p>
     * <p>
     * 3 对垂直：P2-P8, P3-P7, P4-P6；水平：P1-P5
     * </p>
     */
    public static final int[] LEFT_EYE_INDICES = {33, 160, 158, 153, 133, 154, 145, 144};

    /** 右眼 EAR 关键点索引（8 点，3 对垂直距离） */
    public static final int[] RIGHT_EYE_INDICES = {362, 385, 387, 373, 263, 374, 380, 381};

    /** 左眼完整轮廓关键点索引（MediaPipe Face Mesh 标准，16 个点） */
    public static final int[] LEFT_EYE_CONTOUR_INDICES = {33, 7, 163, 144, 145, 153, 154, 155, 133, 173, 157, 158, 159,
            160, 161, 246};

    /** 右眼完整轮廓关键点索引（MediaPipe Face Mesh 标准，16 个点） */
    public static final int[] RIGHT_EYE_CONTOUR_INDICES = {362, 382, 381, 380, 374, 373, 390, 249, 263, 466, 388, 387,
            386, 385, 384, 398};

    // ========== 嘴部关键点（MAR - Mouth Aspect Ratio） ==========

    /** 上唇中心（用于 MAR 垂直距离） */
    public static final int UPPER_LIP_CENTER_INDEX = 13;
    /** 下唇中心（用于 MAR 垂直距离） */
    public static final int LOWER_LIP_CENTER_INDEX = 14;
    /** 左嘴角（用于 MAR 水平距离） */
    public static final int LEFT_MOUTH_CORNER_INDEX = 61;
    /** 右嘴角（用于 MAR 水平距离） */
    public static final int RIGHT_MOUTH_CORNER_INDEX = 291;
    /** MAR 嘴部关键点索引集合 */
    public static final int[] MOUTH_MAR_INDICES = {13, 14, 61, 291};

    // ========== 眉毛关键点 ==========

    /** 左眉内端 */
    public static final int LEFT_BROW_INNER_INDEX = 70;
    /** 左眉中心 */
    public static final int LEFT_BROW_CENTER_INDEX = 105;
    /** 左眉外端 */
    public static final int LEFT_BROW_OUTER_INDEX = 66;
    /** 右眉内端 */
    public static final int RIGHT_BROW_INNER_INDEX = 300;
    /** 右眉中心 */
    public static final int RIGHT_BROW_CENTER_INDEX = 334;
    /** 右眉外端 */
    public static final int RIGHT_BROW_OUTER_INDEX = 296;
    /** 左眉毛关键点索引集合 */
    public static final int[] LEFT_BROW_INDICES = {70, 105, 66};
    /** 右眉毛关键点索引集合 */
    public static final int[] RIGHT_BROW_INDICES = {300, 334, 296};

    // ========== 虹膜关键点（MediaPipe Face Mesh 468-477） ==========

    /** 左虹膜关键点索引（5 点，中心在 468） */
    public static final int[] LEFT_IRIS_INDICES = {468, 469, 470, 471, 472};
    /** 右虹膜关键点索引（5 点，中心在 473） */
    public static final int[] RIGHT_IRIS_INDICES = {473, 474, 475, 476, 477};

    // ========== 头部姿态参考关键点 ==========

    /** 鼻尖 */
    public static final int NOSE_TIP_INDEX = 1;
    /** 下巴 */
    public static final int CHIN_INDEX = 152;
    /** 左眼外眼角 */
    public static final int LEFT_EYE_OUTER_INDEX = 33;
    /** 左眼内眼角 */
    public static final int LEFT_EYE_INNER_INDEX = 133;
    /** 右眼外眼角 */
    public static final int RIGHT_EYE_OUTER_INDEX = 362;
    /** 右眼内眼角 */
    public static final int RIGHT_EYE_INNER_INDEX = 263;

    /**
     * 获取左眼 EAR 计算所需的 8 个关键点（像素坐标）。
     * <p>
     * 顺序：P1(左角), P2(上1), P3(上2), P4(上3), P5(右角), P6(下3), P7(下2), P8(下1)
     * </p>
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

    // ========== 嘴部关键点（MAR） ==========

    /**
     * 获取 MAR 计算所需的嘴部关键点（像素坐标）。
     * <p>
     * 顺序：[上唇中心(13), 下唇中心(14), 左嘴角(61), 右嘴角(291)]
     * </p>
     */
    public Point[] getMouthMarPoints() {
        return getPointsByIndices(MOUTH_MAR_INDICES);
    }

    /** 获取上唇中心 Y 坐标（归一化） */
    public double getUpperLipY() {
        return allPoints.size() > UPPER_LIP_CENTER_INDEX
                ? allPoints.get(UPPER_LIP_CENTER_INDEX).y() : -1;
    }

    /** 获取下唇中心 Y 坐标（归一化） */
    public double getLowerLipY() {
        return allPoints.size() > LOWER_LIP_CENTER_INDEX
                ? allPoints.get(LOWER_LIP_CENTER_INDEX).y() : -1;
    }

    // ========== 眉毛关键点 ==========

    /** 获取左眉关键点（像素坐标） */
    public Point[] getLeftBrowPoints() {
        return getPointsByIndices(LEFT_BROW_INDICES);
    }

    /** 获取右眉关键点（像素坐标） */
    public Point[] getRightBrowPoints() {
        return getPointsByIndices(RIGHT_BROW_INDICES);
    }

    /** 计算眉-眼间距左眼（归一化），负值表示眉毛在眼睛上方 */
    public double computeLeftBrowEyeDistance() {
        if (allPoints.size() <= Math.max(LEFT_BROW_CENTER_INDEX, LEFT_EYE_INDICES[0]))
            return 0;
        double browY = computeCentroid(LEFT_BROW_INDICES).y();
        double eyeY = computeCentroid(LEFT_EYE_INDICES).y();
        return eyeY - browY; // 正值为眼睛在眉下方（正常）
    }

    /** 计算眉-眼间距右眼（归一化） */
    public double computeRightBrowEyeDistance() {
        if (allPoints.size() <= Math.max(RIGHT_BROW_CENTER_INDEX, RIGHT_EYE_INDICES[0]))
            return 0;
        double browY = computeCentroid(RIGHT_BROW_INDICES).y();
        double eyeY = computeCentroid(RIGHT_EYE_INDICES).y();
        return eyeY - browY;
    }

    // ========== 虹膜关键点 ==========

    /** 获取左虹膜关键点（像素坐标） */
    public Point[] getLeftIrisPoints() {
        return getPointsByIndices(LEFT_IRIS_INDICES);
    }

    /** 获取右虹膜关键点（像素坐标） */
    public Point[] getRightIrisPoints() {
        return getPointsByIndices(RIGHT_IRIS_INDICES);
    }

    /** 计算左虹膜中心（归一化坐标） */
    public Point computeLeftIrisCenter() {
        return computeCentroid(LEFT_IRIS_INDICES);
    }

    /** 计算右虹膜中心（归一化坐标） */
    public Point computeRightIrisCenter() {
        return computeCentroid(RIGHT_IRIS_INDICES);
    }

    // ========== 头部姿态参考点 ==========

    /** 获取头部姿态估计所需的 6 个参考点（像素坐标） */
    public Point[] getHeadPoseReferencePoints() {
        return getPointsByIndices(new int[]{NOSE_TIP_INDEX, CHIN_INDEX,
                LEFT_EYE_OUTER_INDEX, RIGHT_EYE_OUTER_INDEX,
                LEFT_MOUTH_CORNER_INDEX, RIGHT_MOUTH_CORNER_INDEX});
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
     * <p>
     * MediaPipe Face Mesh 无论眼睛是否被遮挡都会输出关键点， 遮挡时关键点会聚集在很小区域或偏离正常位置。
     * 此方法通过检查关键点的空间分布范围、画面边界和 z 深度一致性来判断有效性。
     * </p>
     *
     * @param eyeIndices
     *            眼部关键点索引数组
     * @return true 表示眼部关键点有效（可见且在画面内）
     */
    public boolean isValidEyePoints(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 3)
            return false;

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (int idx : eyeIndices) {
            Point p = allPoints.get(idx);
            double x = p.x();
            double y = p.y();

            // 检查是否在归一化坐标范围内（允许微小越界）
            if (x < -0.05 || x > 1.05 || y < -0.05 || y > 1.05) {
                logger.debug("眼部验证失败: 索引{} 越界 ({}, {})", idx, String.format("%.4f", x), String.format("%.4f", y));
                return false; // 关键点超出画面范围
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

        // 边缘裁剪检测：半脸出画时关键点可能部分在画面外
        boolean isNearEdge = (minX < 0.02 || maxX > 0.98 || minY < 0.02 || maxY > 0.98);

        // 实测数据：正常眼睛 spreadX 0.03~0.10，spreadY 0.012~0.045
        // 遮挡时关键点聚集：spreadX < 0.01，spreadY < 0.005
        // 阈值适当放宽，兼顾远距离小脸和轻微侧脸的情况
        // 同时不能太宽松，否则遮挡/侧脸时会产生错误 EAR
        // 边缘裁剪时进一步放宽：半脸出画时关键点可能部分在画面外
        double spreadMinX = isNearEdge ? 0.001 : 0.003;
        double spreadMinY = isNearEdge ? 0.001 : 0.003;
        if (spreadX < spreadMinX || spreadY < spreadMinY) {
            // 输出诊断信息：帮助判断是阈值太严还是关键点确实异常
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("眼部验证失败: spreadX=%.4f, spreadY=%.4f", spreadX, spreadY));
            sb.append(" | 关键点: ");
            for (int i = 0; i < Math.min(eyeIndices.length, 4); i++) {
                Point p = allPoints.get(eyeIndices[i]);
                sb.append(String.format("[%d]=(%.4f,%.4f) ", eyeIndices[i], p.x(), p.y()));
            }
            logger.debug(sb.toString());
            return false;
        }

        // 眼-鼻绝对位置约束：防止仰视/俯视时关键点跳至鼻孔或额头
        // 边缘裁剪时放宽阈值：半脸出画时鼻子可能不在画面中，约束不可靠
        if (allPoints.size() > 1 && !isNearEdge) {
            double noseTipY = allPoints.get(1).y();
            double eyeCenterY = (minY + maxY) / 2.0;
            double eyeNoseDist = eyeCenterY - noseTipY; // 正常为负值（眼睛在鼻子上方）

            if (eyeNoseDist > 0.05) {
                logger.debug("眼部验证失败(仰视跳点): eyeNoseDist={} (eyeY={}, noseY={})", String.format("%.4f", eyeNoseDist),
                        String.format("%.4f", eyeCenterY), String.format("%.4f", noseTipY));
                return false;
            }
            // 眉毛跳点检测：正常眼-鼻距离 -0.12~-0.16，眉毛跳点 -0.05~-0.08
            // 上限从 -0.30 收紧逻辑：增加 -0.09 上限拦截眉毛区域跳点
            if (eyeNoseDist > -0.11) {
                logger.debug("眼部验证失败(眉毛跳点): eyeNoseDist={} (eyeY={}, noseY={})", String.format("%.4f", eyeNoseDist),
                        String.format("%.4f", eyeCenterY), String.format("%.4f", noseTipY));
                return false;
            }
            if (eyeNoseDist < -0.30) {
                logger.debug("眼部验证失败(俯视跳点): eyeNoseDist={} (eyeY={}, noseY={})", String.format("%.4f", eyeNoseDist),
                        String.format("%.4f", eyeCenterY), String.format("%.4f", noseTipY));
                return false;
            }

            // 比例校验：眼-鼻距离 / 眼-嘴距离 — 尺度无关，检测仰角时关键点跳至额头
            // 正常 ≈ 0.3~0.4，仰角 15° 正常 ≈ 0.5~0.6，跳点到额头 > 0.8
            double mouthY = computeMouthCenterY();
            if (mouthY > 0 && mouthY > eyeCenterY) {
                double eyeMouthDist = mouthY - eyeCenterY; // 正值（嘴在眼睛下方）
                double ratio = -eyeNoseDist / eyeMouthDist; // 正值
                if (ratio > 0.7) {
                    logger.debug("眼部验证失败(比例异常): ratio={}, eyeNose={}, eyeMouth={}", String.format("%.4f", ratio),
                            String.format("%.4f", eyeNoseDist), String.format("%.4f", -eyeMouthDist));
                    return false;
                }
            }
        }

        // P0: 左右眼水平位置约束 — 以鼻尖X为参考（而非画面中心0.5）
        // 左眼中心 X 应 < 鼻尖 X + 容差，右眼中心 X 应 > 鼻尖 X - 容差
        // 使用鼻尖而非画面中心，适应人脸侧转时的自然偏移
        // 侧脸时鼻尖偏移大，容差放宽到 0.04
        // 边缘裁剪时跳过（鼻子可能不在画面中）
        if (allPoints.size() > 1 && !isNearEdge) {
            double noseTipX = allPoints.get(1).x();
            double eyeCenterX = (minX + maxX) / 2.0;
            double lrTolerance = 0.04;
            if (eyeIndices == LEFT_EYE_INDICES && eyeCenterX > noseTipX + lrTolerance) {
                logger.debug("眼部验证失败(左右异常): 左眼中心X={} > 鼻尖X+tolerance={}", String.format("%.4f", eyeCenterX),
                        String.format("%.4f", noseTipX + lrTolerance));
                return false;
            }
            if (eyeIndices == RIGHT_EYE_INDICES && eyeCenterX < noseTipX - lrTolerance) {
                logger.debug("眼部验证失败(左右异常): 右眼中心X={} < 鼻尖X-tolerance={}", String.format("%.4f", eyeCenterX),
                        String.format("%.4f", noseTipX - lrTolerance));
                return false;
            }
        }

        // P0: 鼻孔误检排除 — 眼部关键点落在鼻部区域时视为无效
        // 与 EarCalculator.calculateAverageEar() 的 P0 检查对齐，
        // 防止遮挡时关键点退化到鼻翼附近仍被绘制
        // 边缘裁剪时跳过：鼻子可能不在画面中，位置不可靠
        if (!isNearEdge && isInNoseRegion(eyeIndices)) {
            return false;
        }

        // Z 深度一致性辅助标记（仅用于日志，不拦截）：
        // MediaPipe Face Mesh 眼部关键点围绕眼球曲面分布，
        // 正常上眼睑→下眼睑 z 变化可达 0.02-0.04，方差 > 0.01 常见，
        // 因此不作为拒绝条件，避免误杀正常眼眶绘制。
        if (eyeIndices.length >= 3) {
            double sumZ = 0;
            int validZ = 0;
            for (int idx : eyeIndices) {
                if (idx < allPoints.size()) {
                    sumZ += allPoints.get(idx).z();
                    validZ++;
                }
            }
            if (validZ >= 3) {
                double meanZ = sumZ / validZ;
                double variance = 0;
                for (int idx : eyeIndices) {
                    if (idx < allPoints.size()) {
                        double dz = allPoints.get(idx).z() - meanZ;
                        variance += dz * dz;
                    }
                }
                variance /= validZ;
                if (variance > 0.05) {
                    logger.debug("眼部Z深度偏大(仅供参考): variance={}", String.format("%.6f", variance));
                }
            }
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
     * 获取绑定到此人脸的识别结果。
     *
     * <p>由 {@code DetectionPipeline} 异步识别后调用 {@link #setIdentifiedPerson} 绑定，
     * UI 层（如 {@code FaceCardManager}）直接通过此方法读取，无需依赖外部索引映射。</p>
     *
     * @return 识别到的人员，未识别或尚未识别返回 null
     */
    public com.fatigue.db.entity.Person getIdentifiedPerson() {
        return identifiedPerson;
    }

    /**
     * 绑定识别结果到此人脸对象。
     *
     * <p>由 {@code DetectionPipeline} 的异步识别任务调用，将识别结果直接写入
     * FaceLandmarks 对象，使身份信息与几何数据绑定，避免跨帧索引错位。</p>
     *
     * @param person 识别到的人员，null 表示未识别
     */
    public void setIdentifiedPerson(com.fatigue.db.entity.Person person) {
        this.identifiedPerson = person;
    }

    /**
     * 获取人脸 embedding 向量。
     *
     * <p>由 {@code DetectionPipeline} 异步提取后绑定，供右键注册功能使用。
     * 通过空间匹配跨帧传递，确保当前帧的 FaceLandmarks 对象始终有最新 embedding。</p>
     *
     * @return 512 维 embedding 向量，或 null（尚未提取）
     */
    public float[] getFaceEmbedding() {
        return faceEmbedding;
    }

    /**
     * 绑定 embedding 向量到此人脸对象。
     *
     * @param embedding 512 维 embedding 向量
     */
    public void setFaceEmbedding(float[] embedding) {
        this.faceEmbedding = embedding;
    }

    // ========== 多人脸优化 v3：getter/setter ==========

    /** 获取原始检测矩形 [x, y, w, h]（像素坐标） */
    public int[] getDetectionRect() {
        return detectionRect;
    }

    /** 设置原始检测矩形（由 FaceDetectorService 写入） */
    public void setDetectionRect(int[] detectionRect) {
        this.detectionRect = detectionRect;
    }

    /** 获取跨帧稳定人脸标识（-1 表示未分配） */
    public int getFaceId() {
        return faceId;
    }

    /** 设置跨帧稳定人脸标识（由 DetectionPipeline.assignFaceIds 写入） */
    public void setFaceId(int faceId) {
        this.faceId = faceId;
    }

    /** 获取经信号处理后的 EAR（-1 表示无效） */
    public double getCurrentEar() {
        return currentEar;
    }

    /** 设置经信号处理后的 EAR（由 Pipeline 逐脸处理填充） */
    public void setCurrentEar(double currentEar) {
        this.currentEar = currentEar;
    }

    /** EAR 是否有效 */
    public boolean isEarValid() {
        return earValid;
    }

    /** 设置 EAR 有效性 */
    public void setEarValid(boolean earValid) {
        this.earValid = earValid;
    }

    /** 获取逐脸疲劳指数 0-100 */
    public double getFatigueIndex() {
        return fatigueIndex;
    }

    /** 设置逐脸疲劳指数（由 Pipeline 逐脸处理填充） */
    public void setFatigueIndex(double fatigueIndex) {
        this.fatigueIndex = fatigueIndex;
    }

    /** 获取逐脸疲劳状态 */
    public FatigueState getFatigueState() {
        return fatigueState;
    }

    /** 设置逐脸疲劳状态（由 Pipeline 逐脸处理填充） */
    public void setFatigueState(FatigueState fatigueState) {
        this.fatigueState = fatigueState;
    }

    // ========== 眼睛锁定稳定性校验（D6 修复） ==========

    /**
     * 检查眼部关键点与鼻部的空间关系，检测关键点是否误跳到鼻孔或额头。
     *
     * <p>
     * MediaPipe Face Mesh 在极端俯仰角时，眼部 landmark 可能跳到非眼部区域：
     * <ul>
     * <li>仰视 → 关键点跳至鼻孔（eyeCenterY ≈ noseY）</li>
     * <li>俯视 → 关键点跳至额头（eyeCenterY ≪ noseY）</li>
     * </ul>
     * 此方法通过眼部中心与鼻 tip 的垂直距离来判定。
     * </p>
     *
     * @param eyeIndices
     *            眼部关键点索引数组（左眼或右眼）
     * @return true 表示眼-鼻空间关系正常
     */
    public boolean checkEyeNoseRelationship(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 3 || allPoints.size() <= 1)
            return true;

        Point noseTip = allPoints.get(1); // 鼻 tip
        double eyeCenterY = computeEyeCenter(eyeIndices).y();
        double noseY = noseTip.y();
        double dist = eyeCenterY - noseY; // 正常时为负值（眼睛在鼻子上方，Y 更小）

        // 仰视跳点到鼻孔：dist 为明显正值（眼睛中心明显低于鼻子）
        // 阈值放宽到 0.05，避免正常仰头时误拒（实测仰头可达 0.04）
        if (dist > 0.05) {
            logger.debug("眼-鼻关系异常(仰视跳点): dist={} (eyeY={}, noseY={})", String.format("%.4f", dist),
                    String.format("%.4f", eyeCenterY), String.format("%.4f", noseY));
            return false;
        }

        // 俯视跳点到额头：dist 绝对值过大（眼睛中心远高于鼻子）
        // 阈值 -0.35：从 -0.25 放宽到 -0.35，兼容 30° 俯角实测值
        // 正常低头可达 -0.20，15° 俯角约 -0.22，30° 俯角约 -0.32
        if (dist < -0.35) {
            logger.debug("眼-鼻关系异常(俯视跳点): dist={} (eyeY={}, noseY={})", String.format("%.4f", dist),
                    String.format("%.4f", eyeCenterY), String.format("%.4f", noseY));
            return false;
        }

        return true;
    }

    /** 鼻翼关键点索引（左鼻翼 129，右鼻翼 358） */
    private static final int LEFT_NOSTRIL_INDEX = 129;
    private static final int RIGHT_NOSTRIL_INDEX = 358;

    /**
     * 检查眼部关键点是否落在鼻部区域（鼻孔误检）。
     *
     * <p>
     * 当一只眼睛被遮挡时，MediaPipe 可能将鼻孔暗区识别为"另一只眼睛"。 通过鼻尖（index 1）和两侧鼻翼（index 129,
     * 358）构建鼻部区域中心， 检查眼部中心是否在鼻部区域 ± 0.03 范围内来排除这种误检。
     * </p>
     *
     * @param eyeIndices
     *            眼部关键点索引数组
     * @return true 表示眼部关键点在鼻部区域（是误检，应拒绝）
     */
    public boolean isInNoseRegion(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 3 || allPoints.size() <= 1)
            return false;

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
            logger.debug("眼部关键点落在鼻部区域: eyeCenter=({},{}), noseCenter=({},{})", String.format("%.4f", eyeCenter.x()),
                    String.format("%.4f", eyeCenter.y()), String.format("%.4f", noseCenterX),
                    String.format("%.4f", noseCenterY));
        }
        return inNoseRegion;
    }

    /**
     * 检查左右眼是否在鼻子的正确两侧。
     *
     * <p>
     * 左眼中心 X 应 < 鼻尖 X，右眼中心 X 应 > 鼻尖 X。 如果某只眼的中心跑到了鼻子另一侧，说明关键点误检。
     * </p>
     *
     * @param eyeIndices
     *            眼部关键点索引数组
     * @return true 表示左右位置正确
     */
    public boolean checkLeftRightEyePosition(int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 3 || allPoints.size() <= 1)
            return true;

        Point noseTip = allPoints.get(1);
        Point eyeCenter = computeEyeCenter(eyeIndices);

        // 判断是左眼还是右眼：左眼索引的第一个点（index 33）在左侧，
        // 右眼索引的第一个点（index 362）在右侧
        boolean isLeftEye = (eyeIndices == LEFT_EYE_INDICES);

        if (isLeftEye && eyeCenter.x() > noseTip.x() + 0.02) {
            logger.debug("左眼位置异常: eyeCenterX={} > noseX={}", String.format("%.4f", eyeCenter.x()),
                    String.format("%.4f", noseTip.x()));
            return false;
        }

        if (!isLeftEye && eyeCenter.x() < noseTip.x() - 0.02) {
            logger.debug("右眼位置异常: eyeCenterX={} < noseX={}", String.format("%.4f", eyeCenter.x()),
                    String.format("%.4f", noseTip.x()));
            return false;
        }

        return true;
    }

    /**
     * 计算 EAR 8 点质心与轮廓 16 点质心的欧氏距离。
     *
     * <p>
     * 用于绘制层判断轮廓可靠性：距离较小时轮廓可信，距离大时轮廓不可靠。
     * </p>
     *
     * @param earIndices
     *            EAR 关键点索引（8 点）
     * @param contourIndices
     *            轮廓关键点索引（16 点）
     * @return 两组质心的欧氏距离（归一化坐标）；参数无效时返回 0
     */
    public double computeEyeContourCentroidDistance(int[] earIndices, int[] contourIndices) {
        if (earIndices == null || earIndices.length < 3)
            return 0;
        if (contourIndices == null || contourIndices.length < 3)
            return 0;

        Point earCenter = computeCentroid(earIndices);
        Point contourCenter = computeCentroid(contourIndices);

        double dx = earCenter.x() - contourCenter.x();
        double dy = earCenter.y() - contourCenter.y();
        return Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * 检查 EAR 8 点与轮廓 16 点的空间一致性。
     *
     * <p>
     * 双重验证（bbox 包含 + 质心距离），解决仰视时 EAR 点落在轮廓框外的问题：
     * <ol>
     * <li>Bbox 包含检查：EAR 质心是否在轮廓包围盒（含 50% 容差）内</li>
     * <li>质心距离检查：EAR 质心与轮廓质心的欧氏距离是否在合理范围内</li>
     * </ol>
     * 任一检查通过即视为一致（OR 逻辑），避免仰视角度下 bbox 容差不足导致的误拒。
     * </p>
     *
     * @param earIndices
     *            EAR 关键点索引（8 点）
     * @param contourIndices
     *            轮廓关键点索引（16 点）
     * @return EAR 与轮廓空间一致时返回 true；参数无效时返回 false
     */
    public boolean isEyeContourConsistent(int[] earIndices, int[] contourIndices) {
        if (earIndices == null || earIndices.length < 3)
            return false;
        if (contourIndices == null || contourIndices.length < 3)
            return false;

        // 检查 1: Bbox 包含检查（含 50% 外扩容差）
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (int idx : contourIndices) {
            if (idx >= allPoints.size())
                continue;
            Point p = allPoints.get(idx);
            minX = Math.min(minX, p.x());
            maxX = Math.max(maxX, p.x());
            minY = Math.min(minY, p.y());
            maxY = Math.max(maxY, p.y());
        }

        double padX = (maxX - minX) * 0.5;
        double padY = (maxY - minY) * 0.5;

        Point earCenter = computeCentroid(earIndices);

        boolean bboxConsistent = earCenter.x() >= minX - padX && earCenter.x() <= maxX + padX
                && earCenter.y() >= minY - padY && earCenter.y() <= maxY + padY;

        if (bboxConsistent)
            return true;

        // 检查 2: 质心距离检查（仰视时 bbox 容差不足的兜底）
        // 正常眼睛 EAR 质心与轮廓质心距离 < 0.06，仰视偏移时可达 0.08
        // 阈值 0.10 兼顾正常仰角和真正的关键点跳位
        double centroidDist = computeEyeContourCentroidDistance(earIndices, contourIndices);
        return centroidDist <= 0.10;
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
     * 计算指定索引数组对应关键点的质心（像素坐标）。
     *
     * <p>
     * 与 {@link #computeCentroid(int[])} 不同，此方法将归一化坐标乘以
     * imageWidth / imageHeight 转为像素坐标，用于人脸对齐（alignFace）等
     * 需要像素级精度的场景。
     * </p>
     *
     * @param indices
     *            关键点索引数组
     * @return 像素坐标质心；索引无效或无有效关键点时回退到画面中心
     */
    public Point computeCentroidPixel(int[] indices) {
        Point norm = computeCentroid(indices);
        return new Point(norm.x() * imageWidth, norm.y() * imageHeight);
    }

    /**
     * 计算嘴部中心 Y 坐标（归一化）。
     *
     * <p>
     * 使用 MediaPipe 上唇（index 13）和下唇（index 14）的中点。
     * </p>
     *
     * @return 嘴部中心 Y 坐标；关键点不可用时返回 -1
     */
    public double computeMouthCenterY() {
        if (allPoints.size() <= 14)
            return -1;
        double upperLipY = allPoints.get(13).y();
        double lowerLipY = allPoints.get(14).y();
        return (upperLipY + lowerLipY) / 2.0;
    }
}
