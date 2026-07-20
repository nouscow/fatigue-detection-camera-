package com.fatigue.service;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.model.FaceQuality;
import com.fatigue.service.detection.FaceDetectionModel;
import com.fatigue.util.FileResolver;
import com.fatigue.util.LandmarkValidator;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.RectVector;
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
 * <li>协调 FaceDetectionModel（可插拔检测引擎）+ Haar 级联 + 质量评估</li>
 * <li>Haar 级联定位人脸区域，FaceDetectionModel 推理关键点</li>
 * <li>时序平滑、NMS 去重、质量评估等编排逻辑</li>
 * </ul>
 *
 * <p>
 * OCP 保证：换用 YOLO-Face → 创建 YoloFaceModel implements FaceDetectionModel，
 * 注入即可，此协调器无需任何修改。
 * </p>
 *
 * <p>
 * 从原 FaceDetector 重构，ONNX 推理逻辑已下沉到 MediaPipeFaceMeshModel。
 * </p>
 */
public class FaceDetectorService {

    private static final Logger logger = LoggerFactory.getLogger(FaceDetectorService.class);

    /** 可插拔的人脸检测模型（OCP 扩展点） */
    private FaceDetectionModel detectionModel;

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

    /** 上一帧左眼的眼-鼻归一化距离（leftEyeCenterY - noseY），用于逐眼时序一致性检查 */
    private double prevEyeNoseDistLeft = Double.NaN;

    /** 上一帧右眼的眼-鼻归一化距离（rightEyeCenterY - noseY），用于逐眼时序一致性检查 */
    private double prevEyeNoseDistRight = Double.NaN;

    /** 平滑后人脸区域连续使用帧数，超过阈值后强制重置以避免收敛到错误位置 */
    private int smoothedFrameCount = 0;

    /**
     * 构造函数 — 使用默认的 MediaPipeFaceMeshModel。
     */
    public FaceDetectorService() {
        this(new com.fatigue.service.detection.MediaPipeFaceMeshModel());
    }

    /**
     * 构造函数 — 注入可插拔的检测模型（OCP 扩展点）。
     *
     * <p>
     * 换用其他检测模型只需传入不同的 FaceDetectionModel 实现。
     * </p>
     *
     * @param detectionModel
     *            人脸检测模型
     */
    public FaceDetectorService(FaceDetectionModel detectionModel) {
        this.detectionModel = detectionModel;
    }

    /**
     * 初始化人脸关键点模型。
     */
    public void init() {
        logger.info("初始化 ({})...", detectionModel.getName());

        // Step 1: 加载可插拔模型
        if (!detectionModel.load()) {
            logger.error("模型加载失败");
            return;
        }

        logger.info("模型初始化完成");

        // Step 2: 加载 Haar 级联
        loadHaarCascades();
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
    public List<FaceLandmarks> detectAll(Frame frame) {
        List<FaceLandmarks> results = new ArrayList<>();

        if (detectionModel == null || faceCascade == null || faceCascade.empty()) {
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
        RectVector frontalFaces = new RectVector();
        RectVector profileFaces = new RectVector();
        Size minSize = new Size(100, 100);
        Size maxSize = new Size();
        Mat resized = new Mat();
        Size inputSize = new Size(detectionModel.getInputSize(), detectionModel.getInputSize());

        try {
            opencv_imgproc.cvtColor(bgr, gray, opencv_imgproc.COLOR_BGR2GRAY);

            // 正脸级联检测（minNeighbors=3 兼顾大角度检测与误检控制）
            faceCascade.detectMultiScale(gray, frontalFaces, 1.1, 3, 0, minSize, maxSize);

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

            // 合并检测结果并 NMS 去重
            List<int[]> allRects = new ArrayList<>();
            for (long i = 0; i < frontalFaces.size(); i++) {
                Rect r = frontalFaces.get(i);
                allRects.add(new int[]{r.x(), r.y(), r.width(), r.height()});
            }
            frontalFaces.close();
            for (long i = 0; i < profileFaces.size(); i++) {
                Rect r = profileFaces.get(i);
                allRects.add(new int[]{r.x(), r.y(), r.width(), r.height()});
            }
            profileFaces.close();

            if (allRects.isEmpty()) {
                // 无人脸时重置时序平滑状态
                smoothedFaceRect = null;
                prevEyeNoseDistLeft = Double.NaN;
                prevEyeNoseDistRight = Double.NaN;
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
            frontalFaces.close();
            profileFaces.close();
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

        if (w < 40 || h < 40)
            return null;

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

        // OCP: 通过可插拔模型推理关键点
        List<Point> mappedPoints = detectionModel.inferLandmarks(resized, x, y, w, h, imgW, imgH);

        if (mappedPoints.isEmpty()) {
            return null;
        }

        FaceLandmarks face = new FaceLandmarks(mappedPoints, imgW, imgH);

        // 质量评估
        FaceQuality quality = assessQuality(mappedPoints, imgW, imgH, isEdgeClipped, clipRatio);
        face.setQuality(quality);

        return face;
    }

    /**
     * 质量评估 — 多层纵深防御判定人脸关键点质量。
     *
     * <p>
     * 验证层级（按优先级递降）：
     * <ol>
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
    private FaceQuality assessQuality(List<Point> points, int imgW, int imgH, boolean isEdgeClipped, double clipRatio) {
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
        if (symmetry < 0.2)
            return FaceQuality.LOW;

        // 双眼眼-鼻空间关系验证：每只眼的眼-鼻距离都必须在合理范围，任一异常 → INVALID
        // eyeNoseDist = eyeY - noseY（正常为负值，眼睛在鼻子上方）
        // 边缘裁剪时放宽阈值：半脸出画时关键点可能偏移
        if (points.size() > 1) {
            double noseY = points.get(1).y();
            double leftEyeCenterY = computeEyeCenterY(points, FaceLandmarks.LEFT_EYE_INDICES);
            double rightEyeCenterY = computeEyeCenterY(points, FaceLandmarks.RIGHT_EYE_INDICES);
            double leftEyeNoseDist = leftEyeCenterY - noseY;
            double rightEyeNoseDist = rightEyeCenterY - noseY;

            // 正常眼-鼻距离 -0.14~-0.18，眉毛跳点 -0.09~-0.11
            // 上限 -0.11 拦截眉毛；边缘裁剪时放宽到 -0.09（模型输入偏中心，关键点偏移）
            double upperBound = isEdgeClipped ? -0.09 : -0.11;
            double lowerBound = isEdgeClipped ? -0.40 : -0.35;
            boolean leftEyeValid = (leftEyeNoseDist <= upperBound && leftEyeNoseDist >= lowerBound);
            boolean rightEyeValid = (rightEyeNoseDist <= upperBound && rightEyeNoseDist >= lowerBound);

            // 双眼识别：任一异常 → INVALID
            if (!leftEyeValid || !rightEyeValid) {
                prevEyeNoseDistLeft = Double.NaN;
                prevEyeNoseDistRight = Double.NaN;
                return FaceQuality.INVALID;
            }

            // P0: 双眼左右位置校验 — 左眼在鼻左、右眼在鼻右，任一异常 → INVALID
            if (!checkEyeLeftRightPosition(points)) {
                prevEyeNoseDistLeft = Double.NaN;
                prevEyeNoseDistRight = Double.NaN;
                return FaceQuality.INVALID;
            }

            // 比例校验：眼-鼻距离 / 眼-嘴距离，防止仰角关键点跳至额头
            // 正常 ≈ 0.3~0.4，仰角 15° 正常 ≈ 0.5~0.6，跳点到额头 > 0.8
            if (points.size() > 14) {
                double mouthY = (points.get(13).y() + points.get(14).y()) / 2.0;
                boolean leftRatioBad = mouthY > leftEyeCenterY
                        && -leftEyeNoseDist / (mouthY - leftEyeCenterY) > 0.7;
                boolean rightRatioBad = mouthY > rightEyeCenterY
                        && -rightEyeNoseDist / (mouthY - rightEyeCenterY) > 0.7;
                if (leftRatioBad || rightRatioBad) {
                    prevEyeNoseDistLeft = Double.NaN;
                    prevEyeNoseDistRight = Double.NaN;
                    return FaceQuality.INVALID;
                }
            }

            // 时序一致性检查：帧间眼-鼻距离突变检测
            // 正常头部运动帧间变化 < 0.02，仰头可能到 0.05，跳点 > 0.06
            // 双眼同向跳变 → 头部运动保留；单眼跳变或双眼异向 → INVALID
            double leftJump = !Double.isNaN(prevEyeNoseDistLeft)
                    ? Math.abs(leftEyeNoseDist - prevEyeNoseDistLeft) : 0;
            double rightJump = !Double.isNaN(prevEyeNoseDistRight)
                    ? Math.abs(rightEyeNoseDist - prevEyeNoseDistRight) : 0;
            boolean leftJumped = leftJump > 0.06;
            boolean rightJumped = rightJump > 0.06;

            if (leftJumped || rightJumped) {
                boolean bothJumped = leftJumped && rightJumped;
                boolean sameDirection = !Double.isNaN(prevEyeNoseDistLeft)
                        && !Double.isNaN(prevEyeNoseDistRight)
                        && Math.signum(leftEyeNoseDist - prevEyeNoseDistLeft)
                                == Math.signum(rightEyeNoseDist - prevEyeNoseDistRight);

                if (bothJumped && sameDirection) {
                    // 头部自然运动：双眼同向变化，直接通过
                } else {
                    // 单眼跳变或双眼异向 → 跳点，整帧 INVALID
                    if (leftJumped)
                        logger.warn("左眼-鼻距离帧间突变(跳点): prev={} curr={} jump={}",
                                String.format("%.4f", prevEyeNoseDistLeft),
                                String.format("%.4f", leftEyeNoseDist), String.format("%.4f", leftJump));
                    if (rightJumped)
                        logger.warn("右眼-鼻距离帧间突变(跳点): prev={} curr={} jump={}",
                                String.format("%.4f", prevEyeNoseDistRight),
                                String.format("%.4f", rightEyeNoseDist), String.format("%.4f", rightJump));
                    prevEyeNoseDistLeft = Double.NaN;
                    prevEyeNoseDistRight = Double.NaN;
                    return FaceQuality.INVALID;
                }
            }

            // 更新时序状态
            prevEyeNoseDistLeft = leftEyeNoseDist;
            prevEyeNoseDistRight = rightEyeNoseDist;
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
            // 释放可插拔模型
            if (detectionModel != null) {
                detectionModel.release();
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
     * 运行时切换模型。
     */
    public boolean reloadModel() {
        logger.info("重新加载模型...");

        // 释放旧模型
        if (detectionModel != null) {
            detectionModel.release();
        }

        // 重新加载
        if (detectionModel.load()) {
            logger.info("模型切换完成");
            return true;
        } else {
            logger.error("新模型加载失败");
            return false;
        }
    }

    // ========== 私有辅助方法 ==========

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
