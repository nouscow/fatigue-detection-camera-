package com.fatigue.service;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.model.FaceQuality;
import com.fatigue.service.detection.FaceDetectionModel;
import com.fatigue.service.detection.SCRFDModel;
import com.fatigue.util.FileResolver;
import com.fatigue.util.LandmarkValidator;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.RectVector;
import org.bytedeco.opencv.opencv_core.Scalar;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 人脸检测服务 - 协调器模式（OCP 重构版）
 *
 * <p>
 * 职责：
 * <ul>
 * <li>主区域检测器：SCRFD 500M（ONNX 端到端人脸检测，支持大角度、精度远超 Haar）</li>
 * <li>关键点引擎：MediaPipe FaceMesh（478 点，供 EAR 计算与质量评估，SCRFD 仅出区域）</li>
 * <li>后备：SCRFD 不可用（模型缺失/下载失败/加载失败）时，自动回退到 MediaPipe + Haar 级联组合</li>
 * <li>时序平滑、NMS 去重、质量评估等编排逻辑</li>
 * </ul>
 *
 * <p>
 * 设计要点：区域检测与关键点推理解耦为两个可插拔模型。
 * 区域检测器 {@code detectionModel} 优先用 SCRFD（{@code supportsRegionDetection()=true}）；
 * 关键点引擎 {@code landmarkModel} 始终为 MediaPipe，因为 EAR/质量评估依赖其 478 点。
 * 当 SCRFD 加载失败时 {@code detectionModel} 回退为 {@code landmarkModel}（此时走 Haar 区域检测）。
 * </p>
 *
 * <p>
 * OCP 保证：换用 YOLO-Face → 创建 YoloFaceModel implements FaceDetectionModel，
 * 注入即可，此协调器无需任何修改。
 * </p>
 *
 * <p>
 * 从原 FaceDetector 重构，ONNX 推理逻辑已下沉到各 FaceDetectionModel 实现。
 * </p>
 */
public class FaceDetectorService {

    private static final Logger logger = LoggerFactory.getLogger(FaceDetectorService.class);

    /** 可插拔的人脸检测模型（OCP 扩展点）— 负责区域检测（SCRFD 端到端，或 MediaPipe 走 Haar 后备） */
    private FaceDetectionModel detectionModel;

    /** 关键点引擎 — 始终为 MediaPipe FaceMesh，提供 478 点供 EAR 计算与质量评估使用 */
    private FaceDetectionModel landmarkModel;

    /** Haar 级联人脸检测器（用于 detectAll 多人脸检测） */
    private CascadeClassifier faceCascade;

    /** Haar 侧面级联人脸检测器 */
    private CascadeClassifier profileCascade;

    /** Frame ↔ Mat 转换器 */
    private final OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();

    /** 最大显示人脸数量（防止误检导致面板膨胀） */
    private static final int MAX_DISPLAY_FACES = 5;

    // ===== 时序平滑状态 =====

    /** 上一帧平滑后的人脸区域 [x, y, w, h]（像素坐标），用于 EMA 时序平滑防止检测框跳变 */
    private int[] smoothedFaceRect = null;

    /** 上一帧头部俯仰比（pitchRatio = (noseY - eyeMidY) / (chinY - eyeMidY)），用于时序一致性检查 */
    private double prevPitchRatio = Double.NaN;

    /** 上一帧俯仰变化方向（+1 变大/低头，-1 变小/抬头，0 未知），用于区分真实跳点和帧间抖动 */
    private int prevPitchDirection = 0;

    /** 平滑后人脸区域连续使用帧数，超过阈值后强制重置以避免收敛到错误位置 */
    private int smoothedFrameCount = 0;

    // ===== 自适应清晰度参考 =====

    /** 前 30 帧的 sharpness 均值（用作自适应模糊阈值的参考） */
    private double sharpnessReference = 0;

    /** sharpness 参考值采样计数 */
    private int sharpnessSampleCount = 0;

    /** sharpness 参考值采样窗口大小 */
    private static final int SHARPNESS_REFERENCE_SAMPLES = 30;

    /**
     * 默认构造函数 — SCRFD 作为主区域检测器，MediaPipe FaceMesh 作为关键点引擎。
     *
     * <p>
     * SCRFD 不可用时会自动回退到 MediaPipe + Haar 组合（见 {@link #init()}）。
     * </p>
     */
    public FaceDetectorService() {
        this(new com.fatigue.service.detection.SCRFDModel(),
                new com.fatigue.service.detection.MediaPipeFaceMeshModel());
    }

    /**
     * 构造函数 — 注入可插拔的区域检测器（OCP 扩展点），关键点引擎默认使用 MediaPipe FaceMesh。
     *
     * <p>
     * 换用其他区域检测模型（如 YOLO-Face）只需传入不同的 FaceDetectionModel 实现。
     * </p>
     *
     * @param detectionModel
     *            区域检测器（负责 detectRegions）
     */
    public FaceDetectorService(FaceDetectionModel detectionModel) {
        this(detectionModel, new com.fatigue.service.detection.MediaPipeFaceMeshModel());
    }

    /**
     * 构造函数 — 同时注入区域检测器与关键点引擎（OCP 扩展点）。
     *
     * @param detectionModel
     *            区域检测器（负责 detectRegions）
     * @param landmarkModel
     *            关键点引擎（负责 inferLandmarks，提供 EAR 所需的 478 点）
     */
    public FaceDetectorService(FaceDetectionModel detectionModel, FaceDetectionModel landmarkModel) {
        this.detectionModel = detectionModel;
        this.landmarkModel = landmarkModel;
    }

    /**
     * 初始化人脸检测服务。
     *
     * <p>
     * 加载顺序：
     * <ol>
     * <li>始终加载关键点引擎（MediaPipe FaceMesh，EAR 需要 478 点）</li>
     * <li>加载主区域检测器（SCRFD）；若失败，{@code detectionModel} 回退为关键点引擎（走 Haar 区域检测）</li>
     * <li>加载 Haar 级联（作为后备区域检测器）</li>
     * </ol>
     * </p>
     */
    public void init() {
        // Step 1: 始终加载关键点引擎（EAR 计算与质量评估依赖 MediaPipe 478 点）
        if (!landmarkModel.load()) {
            logger.error("关键点引擎 ({}) 加载失败", landmarkModel.getName());
        } else {
            logger.info("关键点引擎初始化完成: {}", landmarkModel.getName());
        }

        // Step 2: 加载主区域检测器（SCRFD）
        logger.info("初始化区域检测器 ({})...", detectionModel.getName());
        if (!detectionModel.load()) {
            logger.warn("主区域检测器 ({}) 加载失败，回退到 MediaPipe + Haar 组合",
                    detectionModel.getName());
            detectionModel = landmarkModel;
        } else {
            logger.info("区域检测器初始化完成: {}", detectionModel.getName());
        }

        // Step 3: 加载 Haar 级联（后备区域检测）
        loadHaarCascades();

        logger.info("人脸检测服务初始化完成（区域检测={}, 关键点={}）",
                detectionModel.getName(), landmarkModel.getName());
    }

    /**
     * 从帧中检测单个人脸并提取关键点。
     *
     * @param frame
     *            摄像头采集的原始帧
     * @return 人脸关键点数据，未检测到人脸或模型未加载时返回 null
     */
    public FaceLandmarks detect(Frame frame) {
        List<FaceLandmarks> results = detectAll(frame);
        return results.isEmpty() ? null : results.get(0);
    }

    /**
     * 检测帧中的所有人脸并提取关键点。
     *
     * @param frame
     *            摄像头原始帧
     * @return 所有检测到的人脸关键点列表，未检测到时返回空列表
     */
    public synchronized List<FaceLandmarks> detectAll(Frame frame) {
        List<FaceLandmarks> results = new ArrayList<>();

        if (detectionModel == null) {
            return results;
        }

        // 如果检测模型不提供区域检测（如 MediaPipeFaceMesh），则需要 Haar 级联作为后备
        if (!detectionModel.supportsRegionDetection() && (faceCascade == null || faceCascade.empty())) {
            return results;
        }

        // Step 1: Frame → Mat
        Mat bgr = converter.convert(frame);
        if (bgr == null || bgr.empty()) {
            return results;
        }

        // Step 1.5: 亮度补偿
        int brightness = AppConfig.getInstance().getCameraBrightness();
        if (brightness != 0) {
            Mat adjusted = new Mat();
            bgr.convertTo(adjusted, -1, 1.0, (double) brightness);
            bgr.release();
            bgr = adjusted;
        }

        int imgW = bgr.cols();
        int imgH = bgr.rows();

        // Step 2: Haar 级联检测人脸区域
        Mat gray = new Mat();
        Size minSize = new Size(100, 100);
        Size maxSize = new Size();
        Mat resized = new Mat();
        Size inputSize = new Size(detectionModel.getInputSize(), detectionModel.getInputSize());

        try {
            opencv_imgproc.cvtColor(bgr, gray, opencv_imgproc.COLOR_BGR2GRAY);

            // Step 2: 检测人脸区域 — 优先使用深度检测模型（如 SCRFD），回退到 Haar 级联
            List<int[]> allRects = new ArrayList<>();
            List<int[]> modelRects = detectionModel.detectRegions(gray);
            if (modelRects != null && !modelRects.isEmpty()) {
                // 深度检测模型（SCRFD 等）已提供检测结果
                allRects.addAll(modelRects);
                logger.info("[诊断] {} 检测到 {} 个区域", detectionModel.getName(), allRects.size());
            } else {
                logger.info("[诊断] {} 未检测到区域，回退 Haar 级联", detectionModel.getName());
                // 回退到 Haar 级联
                RectVector frontalFaces = new RectVector();
                RectVector profileFaces = new RectVector();

                // 正脸级联检测（minNeighbors=3 兼顾大角度检测与误检控制）
                if (faceCascade != null && !faceCascade.empty()) {
                    faceCascade.detectMultiScale(gray, frontalFaces, 1.1, 3, 0, minSize, maxSize);
                } else {
                    logger.warn("Haar 正脸级联未加载，跳过 Haar 检测");
                }

                // 侧面级联检测（minNeighbors=3 兼顾大角度检测与误检控制）
                if (profileCascade != null && !profileCascade.empty()) {
                    profileCascade.detectMultiScale(gray, profileFaces, 1.1, 3, 0, minSize, maxSize);

                    // 水平镜像后再次检测右侧脸：haarcascade_profileface 仅对左侧脸敏感
                    Mat flipped = new Mat();
                    opencv_core.flip(gray, flipped, 1);
                    RectVector flippedFaces = new RectVector();
                    profileCascade.detectMultiScale(flipped, flippedFaces, 1.1, 3, 0, minSize, maxSize);
                    for (long i = 0; i < flippedFaces.size(); i++) {
                        Rect r = flippedFaces.get(i);
                        // 映射回原图：x = imgW - x - w, y 不变
                        profileFaces.push_back(new Rect(imgW - r.x() - r.width(), r.y(), r.width(), r.height()));
                    }
                    flippedFaces.close();
                    flipped.release();
                }

                for (long i = 0; i < frontalFaces.size(); i++) {
                    Rect r = frontalFaces.get(i);
                    allRects.add(new int[]{r.x(), r.y(), r.width(), r.height()});
                }
                frontalFaces.close();
                for (long i = 0; i < profileFaces.size(); i++) {
                    Rect r = profileFaces.get(i);
                    allRects.add(new int[]{r.x(), r.y(), r.width(), r.height()});
                }
                frontalFaces.close();
                profileFaces.close();
            }

            if (allRects.isEmpty()) {
                // 无人脸时重置时序平滑状态
                smoothedFaceRect = null;
                prevPitchRatio = Double.NaN;
                smoothedFrameCount = 0;
                return results;
            }

            // NMS 去重
            List<int[]> faceRects = nonMaxSuppression(allRects, 0.3);

            // ===== 时序平滑：防止 Haar 级联在俯仰角时检测框跳变 =====
            // 对最佳人脸（质量最高/面积最大）做 EMA 平滑，避免 15° 俯仰时 bbox 突变
            if (!faceRects.isEmpty()) {
                // 选面积最大的人脸做平滑（通常是主脸）
                int[] largest = faceRects.get(0);
                for (int[] r : faceRects) {
                    if (r[2] * r[3] > largest[2] * largest[3])
                        largest = r;
                }

                // 检查当前最大人脸是否在画面边缘（半脸出画场景）
                boolean isEdgeClipped = (largest[0] <= 5 || largest[1] <= 5
                        || largest[0] + largest[2] >= imgW - 5 || largest[1] + largest[3] >= imgH - 5);

                if (smoothedFaceRect == null) {
                    // 首帧或重置：直接使用检测结果
                    smoothedFaceRect = largest.clone();
                    smoothedFrameCount = 0;
                } else {
                    // 检查是否是同一人脸（位置变化不超过 50% 脸高）
                    double posChange = Math.abs(largest[1] - smoothedFaceRect[1])
                            + Math.abs(largest[0] - smoothedFaceRect[0]);
                    double threshold = Math.max(smoothedFaceRect[2], smoothedFaceRect[3]) * 0.5;

                    if (posChange > threshold || smoothedFrameCount > 120) {
                        // 大幅跳变（换人/重新入画）或连续使用过久 → 强制重置
                        smoothedFaceRect = largest.clone();
                        smoothedFrameCount = 0;
                    } else {
                        // EMA 平滑：边缘裁剪时用更低的 alpha 维持位置稳定
                        double alpha = isEdgeClipped ? 0.2 : 0.4;
                        smoothedFaceRect[0] = (int) (alpha * largest[0] + (1 - alpha) * smoothedFaceRect[0]);
                        smoothedFaceRect[1] = (int) (alpha * largest[1] + (1 - alpha) * smoothedFaceRect[1]);
                        smoothedFaceRect[2] = (int) (alpha * largest[2] + (1 - alpha) * smoothedFaceRect[2]);
                        smoothedFaceRect[3] = (int) (alpha * largest[3] + (1 - alpha) * smoothedFaceRect[3]);
                        smoothedFrameCount++;
                    }
                }

                // 将平滑后的值写回最大人脸矩形
                largest[0] = smoothedFaceRect[0];
                largest[1] = smoothedFaceRect[1];
                largest[2] = smoothedFaceRect[2];
                largest[3] = smoothedFaceRect[3];
            }

            // Step 3: 对每张人脸裁剪+推理+映射坐标
            for (int[] fr : faceRects) {
                FaceLandmarks face = processSingleFace(bgr, fr, imgW, imgH, resized, inputSize);
                if (face != null && face.getQuality() != FaceQuality.INVALID) {
                    results.add(face);
                }
            }

            // 按质量排序（HIGH优先），同质量按面积降序（大脸优先）
            results.sort((a, b) -> {
                int qCompare = Integer.compare(a.getQuality().ordinal(), b.getQuality().ordinal());
                if (qCompare != 0)
                    return qCompare;
                // 同质量时面积大的排前面
                double areaA = computeFaceArea(a);
                double areaB = computeFaceArea(b);
                return Double.compare(areaB, areaA);
            });

            // 限制最大显示人脸数，避免误检 flooding
            if (results.size() > MAX_DISPLAY_FACES) {
                results = new ArrayList<>(results.subList(0, MAX_DISPLAY_FACES));
            }

        } finally {
            gray.release();
            minSize.close();
            maxSize.close();
            resized.release();
            inputSize.close();
        }

        return results;
    }

    /**
     * 处理单张人脸区域。
     */
    private FaceLandmarks processSingleFace(Mat bgr, int[] fr, int imgW, int imgH, Mat resized, Size inputSize) {
        int fx = fr[0], fy = fr[1], fw = fr[2], fh = fr[3];

        // 扩大裁剪区域 30%（15% 每侧），人脸在模型输入中居中
        int expandX = (int) (fw * 0.15);
        int expandY = (int) (fh * 0.15);
        int x = Math.max(0, fx - expandX);
        int y = Math.max(0, fy - expandY);
        int w = Math.min(imgW - x, fw + expandX * 2);
        int h = Math.min(imgH - y, fh + expandY * 2);

        if (w < 40 || h < 40) {
            logger.info("[诊断] 区域过小被丢弃: 原始={}x{}, 扩展后={}x{}", fw, fh, w, h);
            return null;
        }

        // 检测边缘裁剪：扩展后的裁剪区域是否触碰画面边界
        boolean isEdgeClipped = (x == 0 || y == 0 || x + w == imgW || y + h == imgH);
        double clipRatio = 0;
        if (isEdgeClipped) {
            int clipLeft = Math.max(0, -expandX);
            int clipRight = Math.max(0, (fx + fw + expandX) - imgW);
            int clipTop = Math.max(0, -expandY);
            int clipBottom = Math.max(0, (fy + fh + expandY) - imgH);
            int clippedArea = (clipLeft + clipRight) * fh + (clipTop + clipBottom) * fw;
            clipRatio = (double) clippedArea / (fw * fh);
        }

        Mat faceROI = new Mat(bgr, new Rect(x, y, w, h));
        opencv_imgproc.resize(faceROI, resized, inputSize);
        faceROI.release();

        // OCP: 通过关键点引擎推理 478 点（EAR 计算依赖此结果）
        List<Point> mappedPoints = landmarkModel.inferLandmarks(resized, x, y, w, h, imgW, imgH);

        if (mappedPoints.isEmpty()) {
            logger.info("[诊断] 关键点推理返回空（区域: x={},y={},w={},h={})", x, y, w, h);
            return null;
        }
        logger.info("[诊断] 关键点数量={}, 质量评估中", mappedPoints.size());

        FaceLandmarks face = new FaceLandmarks(mappedPoints, imgW, imgH);

        // 质量评估（含图像画质检查：模糊度 + 对比度）
        FaceQuality quality = assessQuality(resized, mappedPoints, imgW, imgH, isEdgeClipped, clipRatio);
        face.setQuality(quality);

        return face;
    }

    /**
     * 质量评估 — 多层纵深防御判定人脸关键点质量。
     *
     * <p>
     * 验证层级（按优先级递降）：
     * <ol>
     * <li>图像画质：模糊度（Laplacian方差）和对比度（灰度标准差）检查</li>
     * <li>整体展开度：面部关键点 X/Y spread 是否足够大</li>
     * <li>眼部展开度：双眼 spread 是否足够（双眼都 &lt; 0.005 → INVALID）</li>
     * <li>双眼对称性：左右眼 spread 比值是否合理</li>
     * <li>双眼眼-鼻空间关系：双眼与鼻尖距离都必须在合理范围，任一异常 → INVALID</li>
     * <li>双眼比例校验：眼-鼻距离/眼-嘴距离，任一异常 → INVALID</li>
     * <li>时序一致性：帧间眼-鼻距离突变检测，双眼同向跳变→头部运动保留，单眼跳变→INVALID</li>
     * <li>人脸完整度：部分出画时降级为 LOW</li>
     * <li>EAR-轮廓一致性：EAR 8点与轮廓16点的空间一致性</li>
     * </ol>
     */
    private FaceQuality assessQuality(Mat faceImage, List<Point> points, int imgW, int imgH,
            boolean isEdgeClipped, double clipRatio) {
        // P0: 图像画质检查 — 模糊度（Laplacian方差）和对比度（灰度标准差）
        // 模糊或低对比度的人脸会导致关键点不可靠，直接影响 EAR 计算和人脸识别精度
        if (faceImage != null && !faceImage.empty()) {
            double sharpness = computeImageSharpness(faceImage);
            double contrast = computeImageContrast(faceImage);
            // 自适应模糊阈值：取前 30 帧均值为参考，低于参考 50% 时才降级
            updateSharpnessReference(sharpness);
            double adaptiveSharpnessThreshold = sharpnessReference > 0
                    ? sharpnessReference * 0.5
                    : 50.0;
            if (sharpness < adaptiveSharpnessThreshold) {
                logger.debug("人脸图像模糊(sharpness={}, threshold={})", String.format("%.1f", sharpness),
                        String.format("%.1f", adaptiveSharpnessThreshold));
                return FaceQuality.LOW;
            }
            // 低对比度阈值：灰度标准差 < 20 视为低对比度（正常人脸 > 40）
            if (contrast < 20.0) {
                logger.debug("人脸图像低对比度(contrast={})", String.format("%.1f", contrast));
                return FaceQuality.LOW;
            }
        }

        double[] spread = LandmarkValidator.computeFaceSpread(points);
        double spreadX = spread[0];
        double spreadY = spread[1];

        if (spreadX < 0.03 || spreadY < 0.03)
            return FaceQuality.INVALID;

        // 眼部关键点展开度
        double leftEyeSpread = computeEyeSpreadFromPoints(points, FaceLandmarks.LEFT_EYE_INDICES);
        double rightEyeSpread = computeEyeSpreadFromPoints(points, FaceLandmarks.RIGHT_EYE_INDICES);

        if (leftEyeSpread < 0.005 && rightEyeSpread < 0.005)
            return FaceQuality.INVALID;

        // 单眼展开度骤降 → 侧脸/遮挡，跳过逐眼校验直接返回 MEDIUM
        // 侧脸时不可见眼的关键点不可靠，不应用于位置/眼-鼻校验
        if (leftEyeSpread < 0.005 != rightEyeSpread < 0.005) {
            return FaceQuality.MEDIUM;
        }

        // 双眼对称性
        double symmetry = 1.0;
        if (leftEyeSpread > 0 && rightEyeSpread > 0) {
            symmetry = Math.min(leftEyeSpread, rightEyeSpread) / Math.max(leftEyeSpread, rightEyeSpread);
        }

        if (isEdgeClipped && clipRatio > 0.3)
            return FaceQuality.LOW;
        if (symmetry < 0.15)
            return FaceQuality.MEDIUM;

        // 头部俯仰检测：低头/抬头时降级为 MEDIUM 而非 INVALID
        // 头部姿态是正常行为，不是跟踪失败，不应丢弃
        if (points.size() > 1) {
            double pitchRatio = computePitchRatio(points);

            // 正常平视 0.22~0.45，低头 > 0.55，抬头 < 0.15（放宽阈值减少正常动作的误拦截）
            if (pitchRatio > 0.55 || pitchRatio < 0.15) {
                prevPitchRatio = Double.NaN;
                return FaceQuality.MEDIUM;
            }

            // P0: 双眼左右位置校验 — 左眼在鼻左、右眼在鼻右，任一异常 → INVALID
            if (!checkEyeLeftRightPosition(points)) {
                prevPitchRatio = Double.NaN;
                return FaceQuality.INVALID;
            }

            // 时序一致性检查：帧间 pitchRatio 突变检测
            // 正常头部运动帧间变化 < 0.05，眼轮廓跳到眉毛/额头约 0.10
            // 帧间抖动（0.38↔0.48 交替）方向交替，不是真正的跟踪异常
            double pitchJump = !Double.isNaN(prevPitchRatio)
                    ? Math.abs(pitchRatio - prevPitchRatio) : 0;
            // 边缘裁剪的脸跳过帧间时序检查：其关键点不可靠，
            // 且 prevPitchRatio 被前一张脸的值污染（类级字段跨脸共享）。
            if (pitchJump > 0.09 && !isEdgeClipped) {
                // 检查变化方向是否与上一帧相同（持续同一方向变化才是真实跳点）
                int direction = pitchRatio > prevPitchRatio ? 1 : -1;
                boolean sustainedJump = prevPitchDirection != 0 && direction == prevPitchDirection;
                if (sustainedJump) {
                    logger.warn("俯仰帧间突变(跟踪异常): prev={} curr={} jump={}",
                            String.format("%.4f", prevPitchRatio),
                            String.format("%.4f", pitchRatio), String.format("%.4f", pitchJump));
                    prevPitchRatio = Double.NaN;
                    prevPitchDirection = 0;
                    return FaceQuality.INVALID;
                }
                // 方向交替的跳动 → 帧间抖动，仅日志不拦截
                logger.debug("俯仰帧间抖动(方向交替): prev={} curr={} jump={}",
                        String.format("%.4f", prevPitchRatio),
                        String.format("%.4f", pitchRatio), String.format("%.4f", pitchJump));
            }

            // 更新时序状态（仅非边缘脸参与，防止边缘脸污染主脸历史）
            if (!isEdgeClipped) {
                prevPitchDirection = Double.isNaN(prevPitchRatio) ? 0
                        : (pitchRatio > prevPitchRatio ? 1 : -1);
                prevPitchRatio = pitchRatio;
            }
        }

        // P2: 人脸完整度检查 — 部分出画时降级并加宽验证容差
        double completeness = computeFaceCompleteness(points);
        if (completeness < 0.3)
            return FaceQuality.LOW;

        // P2: EAR 8 点与轮廓 16 点空间一致性检查
        // 人脸不完整时（completeness < 0.5）模型预测精度下降，
        // 轮廓不一致时仅降级为 LOW 而非 INVALID
        // 边缘裁剪时进一步放宽：只要有一侧轮廓OK即可保留
        boolean leftContourOk = isEyeContourConsistent(points, FaceLandmarks.LEFT_EYE_INDICES,
                FaceLandmarks.LEFT_EYE_CONTOUR_INDICES);
        boolean rightContourOk = isEyeContourConsistent(points, FaceLandmarks.RIGHT_EYE_INDICES,
                FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES);
        if (!leftContourOk && !rightContourOk) {
            // 双眼轮廓都不一致时才降级
            if (completeness < 0.5 || isEdgeClipped) {
                return FaceQuality.LOW; // 半脸出画/边缘裁剪时容差：降级而非丢弃
            }
            return FaceQuality.INVALID;
        } else if ((!leftContourOk || !rightContourOk) && completeness < 0.3) {
            // 单侧轮廓不一致且人脸严重不完整 → 降级
            return FaceQuality.LOW;
        }

        if (leftEyeSpread < 0.005 || rightEyeSpread < 0.005 || symmetry < 0.4) {
            return FaceQuality.MEDIUM;
        }

        return FaceQuality.HIGH;
    }

    private double computeEyeSpreadFromPoints(List<Point> points, int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 2)
            return 0;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        for (int idx : eyeIndices) {
            if (idx >= points.size())
                continue;
            double x = points.get(idx).x();
            if (x < minX)
                minX = x;
            if (x > maxX)
                maxX = x;
        }
        return maxX - minX;
    }

    private double computeEyeCenterY(List<Point> points, int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length == 0)
            return 0;
        double sumY = 0;
        int count = 0;
        for (int idx : eyeIndices) {
            if (idx >= points.size())
                continue;
            sumY += points.get(idx).y();
            count++;
        }
        return count > 0 ? sumY / count : 0;
    }

    /**
     * P0: 检查双眼左右水平位置（左眼在鼻左，右眼在鼻右）。 防止鼻孔暗区被误认为眼睛。任一异常 → 整帧 INVALID。
     */
    private boolean checkEyeLeftRightPosition(List<Point> points) {
        if (points.size() <= 1)
            return true;
        Point noseTip = points.get(1);

        double tolerance = 0.04;
        double leftEyeX = computeEyeCenterX(points, FaceLandmarks.LEFT_EYE_INDICES);
        if (leftEyeX > noseTip.x() + tolerance)
            return false;

        double rightEyeX = computeEyeCenterX(points, FaceLandmarks.RIGHT_EYE_INDICES);
        if (rightEyeX < noseTip.x() - tolerance)
            return false;

        return true;
    }

    /**
     * 计算头部俯仰比（pitchRatio），基于归一化关键点的 Y 坐标比值。
     * <p>
     * pitchRatio = (noseTipY - eyeMidY) / (chinY - eyeMidY)
     * </p>
     * 正常平视 0.22~0.45，低头 > 0.50，抬头 < 0.20。
     */
    private double computePitchRatio(List<Point> points) {
        if (points.size() <= 1)
            return 0.33;
        double noseTipY = points.get(1).y();
        double eyeMidY = (computeEyeCenterY(points, FaceLandmarks.LEFT_EYE_INDICES)
                + computeEyeCenterY(points, FaceLandmarks.RIGHT_EYE_INDICES)) / 2.0;
        // MediaPipe Face Mesh chin index 152
        double chinY;
        if (points.size() > 152) {
            chinY = points.get(152).y();
        } else if (points.size() > 14) {
            // fallback: use mouth center as lower reference
            chinY = (points.get(13).y() + points.get(14).y()) / 2.0;
        } else {
            return 0.33;
        }
        double denom = chinY - eyeMidY;
        if (Math.abs(denom) < 1e-6)
            return 0.33;
        return (noseTipY - eyeMidY) / denom;
    }

    private double computeEyeCenterX(List<Point> points, int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length == 0)
            return 0;
        double sumX = 0;
        int count = 0;
        for (int idx : eyeIndices) {
            if (idx >= points.size())
                continue;
            sumX += points.get(idx).x();
            count++;
        }
        return count > 0 ? sumX / count : 0;
    }

    /**
     * P2: 检查 EAR 8 点与轮廓 16 点的空间一致性。 EAR 8 点的质心应在轮廓 16 点的边界框内（允许 50% 容差）。
     */
    private boolean isEyeContourConsistent(List<Point> points, int[] earIndices, int[] contourIndices) {
        if (earIndices == null || earIndices.length < 3)
            return true;
        if (contourIndices == null || contourIndices.length < 3)
            return true;

        // EAR 8 点质心
        double earCenterX = 0, earCenterY = 0;
        int earCount = 0;
        for (int idx : earIndices) {
            if (idx >= points.size())
                continue;
            earCenterX += points.get(idx).x();
            earCenterY += points.get(idx).y();
            earCount++;
        }
        if (earCount == 0)
            return true;
        earCenterX /= earCount;
        earCenterY /= earCount;

        // 轮廓 16 点边界框
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (int idx : contourIndices) {
            if (idx >= points.size())
                continue;
            double x = points.get(idx).x();
            double y = points.get(idx).y();
            if (x < minX)
                minX = x;
            if (x > maxX)
                maxX = x;
            if (y < minY)
                minY = y;
            if (y > maxY)
                maxY = y;
        }

        // EAR 中心应在轮廓 bbox 内（50% 容差）
        double padX = (maxX - minX) * 0.5;
        double padY = (maxY - minY) * 0.5;
        return earCenterX >= minX - padX && earCenterX <= maxX + padX && earCenterY >= minY - padY
                && earCenterY <= maxY + padY;
    }

    /**
     * P2: 计算人脸完整度（0.0~1.0），基于关键特征点到画面边缘的距离。
     */
    private double computeFaceCompleteness(List<Point> points) {
        if (points.isEmpty())
            return 0;

        // 关键特征点：鼻尖(1)、左嘴角(61)、右嘴角(291)
        int[] keyIndices = {1, 61, 291};
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (int idx : keyIndices) {
            if (idx < points.size()) {
                Point p = points.get(idx);
                if (p.x() < minX)
                    minX = p.x();
                if (p.x() > maxX)
                    maxX = p.x();
                if (p.y() < minY)
                    minY = p.y();
                if (p.y() > maxY)
                    maxY = p.y();
            }
        }

        // 纳入左右眼中心
        double leftEyeX = computeEyeCenterX(points, FaceLandmarks.LEFT_EYE_INDICES);
        double leftEyeY = computeEyeCenterY(points, FaceLandmarks.LEFT_EYE_INDICES);
        double rightEyeX = computeEyeCenterX(points, FaceLandmarks.RIGHT_EYE_INDICES);
        double rightEyeY = computeEyeCenterY(points, FaceLandmarks.RIGHT_EYE_INDICES);
        minX = Math.min(minX, Math.min(leftEyeX, rightEyeX));
        maxX = Math.max(maxX, Math.max(leftEyeX, rightEyeX));
        minY = Math.min(minY, Math.min(leftEyeY, rightEyeY));
        maxY = Math.max(maxY, Math.max(leftEyeY, rightEyeY));

        // 四边距画面边缘的最小距离
        double edgeMargin = 0.10;
        double distLeft = minX;
        double distRight = 1.0 - maxX;
        double distTop = minY;
        double distBottom = 1.0 - maxY;
        double minDist = Math.min(Math.min(distLeft, distRight), Math.min(distTop, distBottom));

        if (minDist >= edgeMargin)
            return 1.0;
        return Math.max(0.0, minDist / edgeMargin);
    }

    /**
     * 从人脸关键点估算面积（归一化坐标），用于同质量排序。
     */
    private double computeFaceArea(FaceLandmarks face) {
        List<FaceLandmarks.Point> pts = face.getAllPoints();
        if (pts == null || pts.isEmpty())
            return 0;
        double minX = 1, maxX = 0, minY = 1, maxY = 0;
        for (FaceLandmarks.Point p : pts) {
            if (p.x() < minX)
                minX = p.x();
            if (p.x() > maxX)
                maxX = p.x();
            if (p.y() < minY)
                minY = p.y();
            if (p.y() > maxY)
                maxY = p.y();
        }
        return (maxX - minX) * (maxY - minY);
    }

    /**
     * NMS 去重。
     */
    private List<int[]> nonMaxSuppression(List<int[]> rects, double iouThreshold) {
        if (rects.size() <= 1)
            return new ArrayList<>(rects);

        rects.sort((a, b) -> (b[2] * b[3]) - (a[2] * a[3]));

        boolean[] suppressed = new boolean[rects.size()];
        List<int[]> kept = new ArrayList<>();

        for (int i = 0; i < rects.size(); i++) {
            if (suppressed[i])
                continue;
            kept.add(rects.get(i));

            for (int j = i + 1; j < rects.size(); j++) {
                if (suppressed[j])
                    continue;
                if (computeIoU(rects.get(i), rects.get(j)) > iouThreshold) {
                    suppressed[j] = true;
                }
            }
        }

        return kept;
    }

    private double computeIoU(int[] a, int[] b) {
        int x1 = Math.max(a[0], b[0]);
        int y1 = Math.max(a[1], b[1]);
        int x2 = Math.min(a[0] + a[2], b[0] + b[2]);
        int y2 = Math.min(a[1] + a[3], b[1] + b[3]);

        if (x2 <= x1 || y2 <= y1)
            return 0;

        double intersection = (x2 - x1) * (y2 - y1);
        double areaA = a[2] * a[3];
        double areaB = b[2] * b[3];
        double union = areaA + areaB - intersection;

        return union > 0 ? intersection / union : 0;
    }

    /**
     * 释放模型资源。
     */
    public void release() {
        try {
            // 释放区域检测器与关键点引擎（二者可能指向同一实例，避免重复释放）
            if (detectionModel != null) {
                detectionModel.release();
            }
            if (landmarkModel != null && landmarkModel != detectionModel) {
                landmarkModel.release();
            }
            if (faceCascade != null) {
                faceCascade.close();
                faceCascade = null;
            }
            if (profileCascade != null) {
                profileCascade.close();
                profileCascade = null;
            }
        } catch (Exception e) {
            logger.error("释放资源失败", e);
        }
        logger.info("资源已释放");
    }

    /**
     * 运行时重新加载模型。
     *
     * <p>
     * 重新加载关键点引擎与主区域检测器；若主区域检测器加载失败则回退到关键点引擎（Haar 区域检测）。
     * </p>
     */
    public boolean reloadModel() {
        logger.info("重新加载模型...");

        // 释放旧模型（两者可能同一实例，避免重复释放）
        if (detectionModel != null) {
            detectionModel.release();
        }
        if (landmarkModel != null && landmarkModel != detectionModel) {
            landmarkModel.release();
        }

        // 重新加载关键点引擎
        if (!landmarkModel.load()) {
            logger.error("关键点引擎重新加载失败");
        }

        // 重新加载主区域检测器
        if (!detectionModel.load()) {
            logger.warn("主区域检测器重新加载失败，回退到 MediaPipe + Haar 组合");
            detectionModel = landmarkModel;
        }

        loadHaarCascades();
        logger.info("模型重新加载完成（区域检测={}, 关键点={}）",
                detectionModel.getName(), landmarkModel.getName());
        return true;
    }

    /**
     * 模型下载完成后热重载区域检测器（SCRFD）。
     * <p>
     * 仅当当前区域检测器不支持区域检测（即 init 时 SCRFD 尚未下载完成、已回退到
     * MediaPipe + Haar 组合）时，尝试重新加载 SCRFD；成功则原子替换为新检测器，
     * 失败则保持回退。若当前已是 SCRFD（{@code supportsRegionDetection()=true}）则直接跳过。
     * 由 {@code ModelFileManager} 的初始化完成回调触发（在下载线程执行，本方法自带同步）。
     * </p>
     *
     * @return 是否成功热重载为主检测器
     */
    public synchronized boolean reloadDetectionModelIfNeeded() {
        if (detectionModel != null && detectionModel.supportsRegionDetection()) {
            logger.debug("区域检测器已为 {}，无需热重载", detectionModel.getName());
            return false;
        }
        logger.info("尝试热重载 SCRFD 区域检测器（下载完成后升级）...");
        SCRFDModel candidate = new SCRFDModel();
        if (!candidate.load()) {
            try {
                candidate.release();
            } catch (Exception ignored) {
                // 释放失败忽略
            }
            logger.warn("SCRFD 热重载失败（模型文件可能仍未就绪），保持回退检测器");
            return false;
        }
        // 先加载成功，再原子替换，最后释放旧检测器（避免检测线程 use-after-release）
        FaceDetectionModel old = this.detectionModel;
        this.detectionModel = candidate;
        if (old != null && old != landmarkModel && old != candidate) {
            try {
                old.release();
            } catch (Exception e) {
                logger.warn("释放旧区域检测器失败", e);
            }
        }
        logger.info("SCRFD 热重载成功，区域检测器升级为 {}", candidate.getName());
        return true;
    }

    // ========== 私有辅助方法 ==========

    /**
     * 更新清晰度参考值（前 30 帧的均值）。
     *
     * <p>
     * 用于自适应模糊阈值：低分辨率摄像头的常态 sharpness 可能低于 50，
     * 使用固定阈值会过度拦截。取前 30 帧均值作为参考，低于参考 50% 时才降级。
     * </p>
     *
     * @param sharpness 当前帧的清晰度值
     */
    private void updateSharpnessReference(double sharpness) {
        if (sharpnessSampleCount < SHARPNESS_REFERENCE_SAMPLES) {
            sharpnessReference = (sharpnessReference * sharpnessSampleCount + sharpness) / (sharpnessSampleCount + 1);
            sharpnessSampleCount++;
        }
    }

    /**
     * 计算图像清晰度（Laplacian方差）。
     *
     * <p>
     * 原理：对灰度图应用 Laplacian 算子，计算输出方差。
     * 方差越大表示边缘越丰富（清晰），方差越小表示图像越模糊。
     * 经验阈值：正常人脸 > 100，模糊人脸 < 50。
     * </p>
     *
     * @param image
     *            BGR 格式的人脸图像
     * @return Laplacian 方差值，越大越清晰
     */
    private double computeImageSharpness(Mat image) {
        Mat gray = new Mat();
        opencv_imgproc.cvtColor(image, gray, opencv_imgproc.COLOR_BGR2GRAY);

        Mat laplacian = new Mat();
        opencv_imgproc.Laplacian(gray, laplacian, opencv_core.CV_64F);

        // 计算方差: Var(X) = E(X^2) - E(X)^2
        Scalar mean = opencv_core.mean(laplacian);
        Mat squared = new Mat();
        opencv_core.multiply(laplacian, laplacian, squared);
        Scalar meanSq = opencv_core.mean(squared);
        double variance = meanSq.get(0) - mean.get(0) * mean.get(0);

        gray.release();
        laplacian.release();
        squared.release();

        return variance;
    }

    /**
     * 计算图像对比度（灰度标准差）。
     *
     * <p>
     * 原理：灰度标准差反映像素值分布的离散程度。
     * 标准差越大表示对比度越高，越小表示图像灰蒙蒙（低对比度）。
     * 经验阈值：正常人脸 > 40，低对比度人脸 < 20。
     * </p>
     *
     * @param image
     *            BGR 格式的人脸图像
     * @return 灰度标准差值，越大对比度越高
     */
    private double computeImageContrast(Mat image) {
        Mat gray = new Mat();
        opencv_imgproc.cvtColor(image, gray, opencv_imgproc.COLOR_BGR2GRAY);

        // 计算标准差: Std(X) = sqrt(E(X^2) - E(X)^2)
        Scalar mean = opencv_core.mean(gray);
        Mat squared = new Mat();
        opencv_core.multiply(gray, gray, squared);
        Scalar meanSq = opencv_core.mean(squared);
        double variance = meanSq.get(0) - mean.get(0) * mean.get(0);

        gray.release();
        squared.release();

        return Math.sqrt(variance);
    }

    private void loadHaarCascades() {
        File cascadeFile = FileResolver.resolve("models/haarcascade_frontalface_default.xml");
        if (cascadeFile.exists()) {
            File loadFile = cascadeFile;
            if (!FileResolver.isAsciiPath(cascadeFile.getAbsolutePath())) {
                try {
                    File tempCascade = new File(System.getProperty("java.io.tmpdir"),
                            "haarcascade_frontalface_default.xml");
                    java.nio.file.Files.copy(cascadeFile.toPath(), tempCascade.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    loadFile = tempCascade;
                } catch (Exception copyEx) {
                    logger.error("复制 Haar 级联到临时目录失败", copyEx);
                }
            }

            faceCascade = new CascadeClassifier(loadFile.getAbsolutePath());
            if (faceCascade.empty()) {
                logger.error("Haar 级联文件加载失败");
                faceCascade = null;
            }
        }

        File profileCascadeFile = FileResolver.resolve("models/haarcascade_profileface.xml");
        if (profileCascadeFile.exists()) {
            File profileLoadFile = profileCascadeFile;
            if (!FileResolver.isAsciiPath(profileCascadeFile.getAbsolutePath())) {
                try {
                    File tempProfile = new File(System.getProperty("java.io.tmpdir"), "haarcascade_profileface.xml");
                    java.nio.file.Files.copy(profileCascadeFile.toPath(), tempProfile.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    profileLoadFile = tempProfile;
                } catch (Exception copyEx) {
                    logger.error("复制侧面级联到临时目录失败", copyEx);
                }
            }
            profileCascade = new CascadeClassifier(profileLoadFile.getAbsolutePath());
            if (profileCascade.empty()) {
                profileCascade = null;
            }
        }
    }

}
