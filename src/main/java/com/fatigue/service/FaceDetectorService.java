package com.fatigue.service;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.model.FaceQuality;
import com.fatigue.util.LandmarkValidator;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.RectVector;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 人脸检测服务 - 基于 ONNX Runtime + MediaPipe Face Mesh ONNX 模型
 *
 * <p>此类从原 FaceDetector 重构而来，专注于核心检测逻辑。
 * 图像预处理、质量评估等职责已分离到独立工具类。</p>
 *
 * <p>技术方案：使用 ONNX Runtime Java API 加载 MediaPipe Face Mesh 的 ONNX 模型，
 * 原生支持 NHWC 输入布局，无需修改模型图结构。</p>
 */
public class FaceDetectorService {

    /** 模型文件路径（相对于项目根目录） */
    private static final String FACE_MESH_MODEL = "models/face_mesh.onnx";

    /** Face Mesh 模型的输入尺寸：256×256 */
    private static final int INPUT_SIZE = 256;

    /** ONNX Runtime 环境 */
    private OrtEnvironment ortEnv;

    /** ONNX Runtime 推理会话 */
    private OrtSession session;

    /** 模型输入 tensor 的名称 */
    private String inputName;

    /** Haar 级联人脸检测器（用于 detectAll 多人脸检测） */
    private CascadeClassifier faceCascade;

    /** Haar 侧面级联人脸检测器 */
    private CascadeClassifier profileCascade;

    /** Frame ↔ Mat 转换器 */
    private final OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();

    /** 项目根目录缓存 */
    private static File projectRoot;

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
     * 初始化人脸关键点模型。
     */
    public void init() {
        System.out.println("[FaceDetectorService] 模型初始化 (ONNX Runtime)...");

        // Step 1: 检查模型文件
        String modelRelPath = AppConfig.getInstance().getModelPath();
        File modelFile = resolveProjectFile(modelRelPath);
        if (!modelFile.exists()) {
            System.err.println("[FaceDetectorService] ⚠️ 模型文件未找到: " + modelFile.getAbsolutePath());
            return;
        }

        try {
            // Step 2: 创建 ONNX Runtime 环境和会话
            ortEnv = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            session = ortEnv.createSession(modelFile.getAbsolutePath(), opts);

            // Step 3: 读取模型输入名称
            inputName = session.getInputNames().iterator().next();

            // Step 4: 预热
            warmup();

            System.out.println("[FaceDetectorService] 模型初始化完成 ✓");

            // Step 5: 加载 Haar 级联
            loadHaarCascades();

        } catch (Exception e) {
            System.err.println("[FaceDetectorService] 模型加载失败: " + e.getMessage());
            e.printStackTrace();
            session = null;
            ortEnv = null;
        }
    }

    /**
     * 从帧中检测单个人脸并提取关键点。
     *
     * @param frame 摄像头采集的原始帧
     * @return 人脸关键点数据，未检测到人脸或模型未加载时返回 null
     */
    public FaceLandmarks detect(Frame frame) {
        List<FaceLandmarks> results = detectAll(frame);
        return results.isEmpty() ? null : results.get(0);
    }

    /**
     * 检测帧中的所有人脸并提取关键点。
     *
     * @param frame 摄像头原始帧
     * @return 所有检测到的人脸关键点列表，未检测到时返回空列表
     */
    public List<FaceLandmarks> detectAll(Frame frame) {
        List<FaceLandmarks> results = new ArrayList<>();

        if (session == null || faceCascade == null || faceCascade.empty()) {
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
        Size minSize = new Size(80, 80);
        Size maxSize = new Size();
        Mat resized = new Mat();
        Size inputSize = new Size(INPUT_SIZE, INPUT_SIZE);

        try {
            opencv_imgproc.cvtColor(bgr, gray, opencv_imgproc.COLOR_BGR2GRAY);

            // 正脸级联检测
            faceCascade.detectMultiScale(gray, frontalFaces, 1.1, 3, 0, minSize, maxSize);

            // 侧面级联检测
            if (profileCascade != null && !profileCascade.empty()) {
                profileCascade.detectMultiScale(gray, profileFaces, 1.1, 3, 0, minSize, maxSize);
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
                    if (r[2] * r[3] > largest[2] * largest[3]) largest = r;
                }

                if (smoothedFaceRect == null) {
                    // 首帧或重置：直接使用检测结果
                    smoothedFaceRect = largest.clone();
                    smoothedFrameCount = 0;
                } else {
                    // 检查是否是同一人脸（位置变化不超过 50% 脸高）
                    double posChange = Math.abs(largest[1] - smoothedFaceRect[1])
                            + Math.abs(largest[0] - smoothedFaceRect[0]);
                    double threshold = Math.max(smoothedFaceRect[2], smoothedFaceRect[3]) * 0.5;

                    if (posChange > threshold || smoothedFrameCount > 90) {
                        // 大幅跳变（换人/重新入画）或连续使用过久 → 强制重置
                        smoothedFaceRect = largest.clone();
                        smoothedFrameCount = 0;
                    } else {
                        // EMA 平滑：alpha=0.4（新检测 40%，历史 60%）
                        double alpha = 0.4;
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
                if (face != null) {
                    results.add(face);
                }
            }

            // 按质量排序
            results.sort((a, b) -> Integer.compare(a.getQuality().ordinal(), b.getQuality().ordinal()));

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
    private FaceLandmarks processSingleFace(Mat bgr, int[] fr, int imgW, int imgH,
                                           Mat resized, Size inputSize) {
        int fx = fr[0], fy = fr[1], fw = fr[2], fh = fr[3];

        // 扩大裁剪区域 30%
        int expandX = (int) (fw * 0.15);
        int expandY = (int) (fh * 0.15);
        int x = Math.max(0, fx - expandX);
        int y = Math.max(0, fy - expandY);
        int w = Math.min(imgW - x, fw + expandX * 2);
        int h = Math.min(imgH - y, fh + expandY * 2);

        if (w < 40 || h < 40) return null;

        // 检测边缘裁剪
        boolean isEdgeClipped = (fx <= 0 || fy <= 0 || fx + fw >= imgW || fy + fh >= imgH);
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
        float[] nhwcData = matToNHWC(resized);
        faceROI.release();

        try {
            long[] shape = {1, INPUT_SIZE, INPUT_SIZE, 3};
            OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(nhwcData), shape);
            OrtSession.Result result = session.run(Map.of(inputName, inputTensor));
            List<Point> rawPoints = parseOutput(result);
            inputTensor.close();
            result.close();

            if (rawPoints.isEmpty() || !LandmarkValidator.hasFace(rawPoints)) {
                return null;
            }

            // 映射回原图坐标
            List<Point> mappedPoints = mapPointsToOriginal(rawPoints, x, y, w, h, imgW, imgH);

            FaceLandmarks face = new FaceLandmarks(mappedPoints, imgW, imgH);

            // 质量评估
            FaceQuality quality = assessQuality(mappedPoints, imgW, imgH, isEdgeClipped, clipRatio);
            face.setQuality(quality);

            return face;
        } catch (Exception e) {
            System.err.println("[FaceDetectorService] 人脸推理失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 将归一化关键点映射回原图像素坐标。
     */
    private List<Point> mapPointsToOriginal(List<Point> rawPoints, int offsetX, int offsetY,
                                            int width, int height, int imgW, int imgH) {
        List<Point> mapped = new ArrayList<>();
        for (Point p : rawPoints) {
            double mappedX = (offsetX + p.x() * width) / imgW;
            double mappedY = (offsetY + p.y() * height) / imgH;
            mapped.add(new Point(mappedX, mappedY, p.z()));
        }
        return mapped;
    }

    /**
     * 质量评估 — 多层纵深防御判定人脸关键点质量。
     *
     * <p>验证层级（按优先级递降）：
     * <ol>
     *   <li>整体展开度：面部关键点 X/Y spread 是否足够大</li>
     *   <li>眼部展开度：双眼 spread 是否足够（双眼都 &lt; 0.005 → INVALID）</li>
     *   <li>双眼对称性：左右眼 spread 比值是否合理</li>
     *   <li>逐眼眼-鼻空间关系：每只眼独立检查与鼻尖的距离，仅双眼都异常才判 INVALID</li>
     *   <li>逐眼比例校验：眼-鼻距离/眼-嘴距离，防止仰角关键点跳至额头</li>
     *   <li>逐眼时序一致性：帧间眼-鼻距离突变检测（跳点 &gt; 0.06）</li>
     *   <li>人脸完整度：部分出画时降级为 LOW</li>
     *   <li>EAR-轮廓一致性：EAR 8点与轮廓16点的空间一致性</li>
     * </ol>
     *
     * <p>【李】per-eye 策略：单眼异常不连累整张脸，仅当双眼都失败时才判 INVALID，
     * 保证单眼可见时仍能输出有效的 EAR 值。</p>
     */
    private FaceQuality assessQuality(List<Point> points, int imgW, int imgH,
                                     boolean isEdgeClipped, double clipRatio) {
        double[] spread = LandmarkValidator.computeFaceSpread(points);
        double spreadX = spread[0];
        double spreadY = spread[1];

        if (spreadX < 0.03 || spreadY < 0.03) return FaceQuality.INVALID;

        // 眼部关键点展开度
        double leftEyeSpread = computeEyeSpreadFromPoints(points, FaceLandmarks.LEFT_EYE_INDICES);
        double rightEyeSpread = computeEyeSpreadFromPoints(points, FaceLandmarks.RIGHT_EYE_INDICES);

        if (leftEyeSpread < 0.005 && rightEyeSpread < 0.005) return FaceQuality.INVALID;

        // 双眼对称性
        double symmetry = 1.0;
        if (leftEyeSpread > 0 && rightEyeSpread > 0) {
            symmetry = Math.min(leftEyeSpread, rightEyeSpread) / Math.max(leftEyeSpread, rightEyeSpread);
        }

        if (isEdgeClipped && clipRatio > 0.3) return FaceQuality.LOW;
        if (symmetry < 0.2) return FaceQuality.LOW;

        // P1: 逐眼检查眼-鼻空间关系 — 每只眼独立验证，一只眼bad landmark不连累整张脸
        // eyeNoseDist = eyeY - noseY（正常为负值，眼睛在鼻子上方）
        if (points.size() > 1) {
            double noseY = points.get(1).y();
            double leftEyeCenterY = computeEyeCenterY(points, FaceLandmarks.LEFT_EYE_INDICES);
            double rightEyeCenterY = computeEyeCenterY(points, FaceLandmarks.RIGHT_EYE_INDICES);
            double leftEyeNoseDist = leftEyeCenterY - noseY;
            double rightEyeNoseDist = rightEyeCenterY - noseY;

            // 逐眼验证：每只眼独立检查眼-鼻距离
            boolean leftEyeValid = (leftEyeNoseDist <= -0.05 && leftEyeNoseDist >= -0.25);
            boolean rightEyeValid = (rightEyeNoseDist <= -0.05 && rightEyeNoseDist >= -0.25);

            // 双眼都超出合理范围 → INVALID（关键点整体跳点）
            if (!leftEyeValid && !rightEyeValid) {
                prevEyeNoseDistLeft = Double.NaN;
                prevEyeNoseDistRight = Double.NaN;
                return FaceQuality.INVALID;
            }

            // P0: 逐眼左右位置校验 — 防止鼻孔被误认为眼睛
            if (!checkEyeLeftRightPosition(points, noseY)) {
                return FaceQuality.INVALID;
            }

            // 比例校验：对有效眼检查 眼-鼻距离 / 眼-嘴距离
            // 正常 ≈ 0.3~0.4，仰角 15° 正常 ≈ 0.5~0.6，跳点到额头 > 0.8
            if (points.size() > 14) {
                double mouthY = (points.get(13).y() + points.get(14).y()) / 2.0;
                if (leftEyeValid && mouthY > leftEyeCenterY) {
                    double ratio = -leftEyeNoseDist / (mouthY - leftEyeCenterY);
                    if (ratio > 0.7) {
                        leftEyeValid = false;
                    }
                }
                if (rightEyeValid && mouthY > rightEyeCenterY) {
                    double ratio = -rightEyeNoseDist / (mouthY - rightEyeCenterY);
                    if (ratio > 0.7) {
                        rightEyeValid = false;
                    }
                }
                // 双眼比例都异常 → INVALID
                if (!leftEyeValid && !rightEyeValid) {
                    prevEyeNoseDistLeft = Double.NaN;
                    prevEyeNoseDistRight = Double.NaN;
                    return FaceQuality.INVALID;
                }
            }

            // P1: 逐眼时序一致性检查 — 每只眼独立追踪帧间变化
            // 正常头部运动帧间变化 < 0.02，跳点时 > 0.05
            if (leftEyeValid && !Double.isNaN(prevEyeNoseDistLeft)) {
                double jump = Math.abs(leftEyeNoseDist - prevEyeNoseDistLeft);
                if (jump > 0.06) {
                    System.out.printf("[FaceDetectorService] 左眼-鼻距离帧间突变: prev=%.4f curr=%.4f jump=%.4f%n",
                            prevEyeNoseDistLeft, leftEyeNoseDist, jump);
                    leftEyeValid = false;
                }
            }
            if (rightEyeValid && !Double.isNaN(prevEyeNoseDistRight)) {
                double jump = Math.abs(rightEyeNoseDist - prevEyeNoseDistRight);
                if (jump > 0.06) {
                    System.out.printf("[FaceDetectorService] 右眼-鼻距离帧间突变: prev=%.4f curr=%.4f jump=%.4f%n",
                            prevEyeNoseDistRight, rightEyeNoseDist, jump);
                    rightEyeValid = false;
                }
            }
            // 双眼时序都异常 → INVALID
            if (!leftEyeValid && !rightEyeValid) {
                prevEyeNoseDistLeft = Double.NaN;
                prevEyeNoseDistRight = Double.NaN;
                return FaceQuality.INVALID;
            }

            // 更新时序状态（仅对有效眼）
            if (leftEyeValid) prevEyeNoseDistLeft = leftEyeNoseDist;
            if (rightEyeValid) prevEyeNoseDistRight = rightEyeNoseDist;
        }

        // P2: 人脸完整度检查 — 部分出画时降级并加宽验证容差
        double completeness = computeFaceCompleteness(points);
        if (completeness < 0.3) return FaceQuality.LOW;

        // P2: EAR 8 点与轮廓 16 点空间一致性检查
        // 人脸不完整时（completeness < 0.5）模型预测精度下降，
        // 轮廓不一致时仅降级为 LOW 而非 INVALID
        boolean leftContourOk = isEyeContourConsistent(points, FaceLandmarks.LEFT_EYE_INDICES,
                FaceLandmarks.LEFT_EYE_CONTOUR_INDICES);
        boolean rightContourOk = isEyeContourConsistent(points, FaceLandmarks.RIGHT_EYE_INDICES,
                FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES);
        if (!leftContourOk || !rightContourOk) {
            if (completeness < 0.5) {
                return FaceQuality.LOW; // 半脸出画时容差：降级而非丢弃
            }
            return FaceQuality.INVALID;
        }

        if (leftEyeSpread < 0.005 || rightEyeSpread < 0.005 || symmetry < 0.4) {
            return FaceQuality.MEDIUM;
        }

        return FaceQuality.HIGH;
    }

    private double computeEyeSpreadFromPoints(List<Point> points, int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length < 2) return 0;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        for (int idx : eyeIndices) {
            if (idx >= points.size()) continue;
            double x = points.get(idx).x();
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
        }
        return maxX - minX;
    }

    private double computeEyeCenterY(List<Point> points, int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length == 0) return 0;
        double sumY = 0;
        int count = 0;
        for (int idx : eyeIndices) {
            if (idx >= points.size()) continue;
            sumY += points.get(idx).y();
            count++;
        }
        return count > 0 ? sumY / count : 0;
    }

    /**
     * P0: 检查左右眼水平位置是否正确（左眼在鼻左，右眼在鼻右）。
     * 防止鼻孔暗区被误认为第二只眼睛。
     */
    private boolean checkEyeLeftRightPosition(List<Point> points, double noseY) {
        if (points.size() <= 1) return true;
        Point noseTip = points.get(1);

        // 左眼中心 X 应 < 鼻尖 X + 容差
        double leftEyeX = computeEyeCenterX(points, FaceLandmarks.LEFT_EYE_INDICES);
        if (leftEyeX > noseTip.x() + 0.02) return false;

        // 右眼中心 X 应 > 鼻尖 X - 容差
        double rightEyeX = computeEyeCenterX(points, FaceLandmarks.RIGHT_EYE_INDICES);
        if (rightEyeX < noseTip.x() - 0.02) return false;

        return true;
    }

    private double computeEyeCenterX(List<Point> points, int[] eyeIndices) {
        if (eyeIndices == null || eyeIndices.length == 0) return 0;
        double sumX = 0;
        int count = 0;
        for (int idx : eyeIndices) {
            if (idx >= points.size()) continue;
            sumX += points.get(idx).x();
            count++;
        }
        return count > 0 ? sumX / count : 0;
    }

    /**
     * P2: 检查 EAR 8 点与轮廓 16 点的空间一致性。
     * EAR 8 点的质心应在轮廓 16 点的边界框内（允许 50% 容差）。
     */
    private boolean isEyeContourConsistent(List<Point> points, int[] earIndices, int[] contourIndices) {
        if (earIndices == null || earIndices.length < 3) return true;
        if (contourIndices == null || contourIndices.length < 3) return true;

        // EAR 8 点质心
        double earCenterX = 0, earCenterY = 0;
        int earCount = 0;
        for (int idx : earIndices) {
            if (idx >= points.size()) continue;
            earCenterX += points.get(idx).x();
            earCenterY += points.get(idx).y();
            earCount++;
        }
        if (earCount == 0) return true;
        earCenterX /= earCount;
        earCenterY /= earCount;

        // 轮廓 16 点边界框
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (int idx : contourIndices) {
            if (idx >= points.size()) continue;
            double x = points.get(idx).x();
            double y = points.get(idx).y();
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }

        // EAR 中心应在轮廓 bbox 内（50% 容差）
        double padX = (maxX - minX) * 0.5;
        double padY = (maxY - minY) * 0.5;
        return earCenterX >= minX - padX && earCenterX <= maxX + padX
                && earCenterY >= minY - padY && earCenterY <= maxY + padY;
    }

    /**
     * P2: 计算人脸完整度（0.0~1.0），基于关键特征点到画面边缘的距离。
     */
    private double computeFaceCompleteness(List<Point> points) {
        if (points.isEmpty()) return 0;

        // 关键特征点：鼻尖(1)、左嘴角(61)、右嘴角(291)
        int[] keyIndices = {1, 61, 291};
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (int idx : keyIndices) {
            if (idx < points.size()) {
                Point p = points.get(idx);
                if (p.x() < minX) minX = p.x();
                if (p.x() > maxX) maxX = p.x();
                if (p.y() < minY) minY = p.y();
                if (p.y() > maxY) maxY = p.y();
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

        if (minDist >= edgeMargin) return 1.0;
        return Math.max(0.0, minDist / edgeMargin);
    }

    /**
     * NMS 去重。
     */
    private List<int[]> nonMaxSuppression(List<int[]> rects, double iouThreshold) {
        if (rects.size() <= 1) return new ArrayList<>(rects);

        rects.sort((a, b) -> (b[2] * b[3]) - (a[2] * a[3]));

        boolean[] suppressed = new boolean[rects.size()];
        List<int[]> kept = new ArrayList<>();

        for (int i = 0; i < rects.size(); i++) {
            if (suppressed[i]) continue;
            kept.add(rects.get(i));

            for (int j = i + 1; j < rects.size(); j++) {
                if (suppressed[j]) continue;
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

        if (x2 <= x1 || y2 <= y1) return 0;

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
            if (session != null) {
                session.close();
                session = null;
            }
            ortEnv = null;
            if (faceCascade != null) {
                faceCascade.close();
                faceCascade = null;
            }
            if (profileCascade != null) {
                profileCascade.close();
                profileCascade = null;
            }
        } catch (Exception e) {
            System.err.println("[FaceDetectorService] 释放资源失败: " + e.getMessage());
        }
        System.out.println("[FaceDetectorService] 资源已释放");
    }

    /**
     * 运行时切换模型。
     */
    public boolean reloadModel() {
        System.out.println("[FaceDetectorService] 重新加载模型...");

        try {
            if (session != null) {
                session.close();
                session = null;
            }
        } catch (Exception e) {
            System.err.println("[FaceDetectorService] 释放旧会话失败: " + e.getMessage());
        }

        String modelRelPath = AppConfig.getInstance().getModelPath();
        File modelFile = resolveProjectFile(modelRelPath);
        if (!modelFile.exists()) {
            System.err.println("[FaceDetectorService] ⚠️ 新模型文件未找到: " + modelFile.getAbsolutePath());
            return false;
        }

        try {
            if (ortEnv == null) {
                ortEnv = OrtEnvironment.getEnvironment();
            }
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            session = ortEnv.createSession(modelFile.getAbsolutePath(), opts);

            inputName = session.getInputNames().iterator().next();
            warmup();
            System.out.println("[FaceDetectorService] 模型切换完成 ✓ → " + modelRelPath);
            return true;
        } catch (Exception e) {
            System.err.println("[FaceDetectorService] 新模型加载失败: " + e.getMessage());
            session = null;
            return false;
        }
    }

    // ========== 私有辅助方法 ==========

    private void warmup() {
        if (session == null) return;
        try {
            float[] dummy = new float[INPUT_SIZE * INPUT_SIZE * 3];
            long[] shape = {1, INPUT_SIZE, INPUT_SIZE, 3};
            OnnxTensor tensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(dummy), shape);
            OrtSession.Result result = session.run(Map.of(inputName, tensor));
            tensor.close();
            result.close();
        } catch (Exception e) {
            System.err.println("[FaceDetectorService] 预热失败（不影响运行）: " + e.getMessage());
        }
    }

    private void loadHaarCascades() {
        File cascadeFile = resolveProjectFile("models/haarcascade_frontalface_default.xml");
        if (cascadeFile.exists()) {
            File loadFile = cascadeFile;
            if (!isAsciiPath(cascadeFile.getAbsolutePath())) {
                try {
                    File tempCascade = new File(System.getProperty("java.io.tmpdir"),
                            "haarcascade_frontalface_default.xml");
                    java.nio.file.Files.copy(cascadeFile.toPath(), tempCascade.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    loadFile = tempCascade;
                } catch (Exception copyEx) {
                    System.err.println("[FaceDetectorService] 复制 Haar 级联到临时目录失败: " + copyEx.getMessage());
                }
            }

            faceCascade = new CascadeClassifier(loadFile.getAbsolutePath());
            if (faceCascade.empty()) {
                System.err.println("[FaceDetectorService] ⚠️ Haar 级联文件加载失败");
                faceCascade = null;
            }
        }

        File profileCascadeFile = resolveProjectFile("models/haarcascade_profileface.xml");
        if (profileCascadeFile.exists()) {
            File profileLoadFile = profileCascadeFile;
            if (!isAsciiPath(profileCascadeFile.getAbsolutePath())) {
                try {
                    File tempProfile = new File(System.getProperty("java.io.tmpdir"),
                            "haarcascade_profileface.xml");
                    java.nio.file.Files.copy(profileCascadeFile.toPath(), tempProfile.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    profileLoadFile = tempProfile;
                } catch (Exception copyEx) {
                    System.err.println("[FaceDetectorService] 复制侧面级联到临时目录失败: " + copyEx.getMessage());
                }
            }
            profileCascade = new CascadeClassifier(profileLoadFile.getAbsolutePath());
            if (profileCascade.empty()) {
                profileCascade = null;
            }
        }
    }

    private float[] matToNHWC(Mat bgrMat) {
        Mat floatMat = new Mat();
        bgrMat.convertTo(floatMat, opencv_core.CV_32F);

        FloatBuffer buffer = floatMat.createBuffer();
        int pixelCount = INPUT_SIZE * INPUT_SIZE;
        float[] nhwc = new float[pixelCount * 3];

        for (int i = 0; i < pixelCount; i++) {
            nhwc[i * 3]     = buffer.get(i * 3 + 2) / 255.0f; // R
            nhwc[i * 3 + 1] = buffer.get(i * 3 + 1) / 255.0f; // G
            nhwc[i * 3 + 2] = buffer.get(i * 3)     / 255.0f; // B
        }

        floatMat.release();
        return nhwc;
    }

    private List<Point> parseOutput(OrtSession.Result result) {
        List<Point> points = new ArrayList<>();

        try {
            for (Map.Entry<String, OnnxValue> entry : result) {
                OnnxValue value = entry.getValue();
                if (!(value instanceof OnnxTensor tensor)) {
                    continue;
                }
                long[] tensorShape = tensor.getInfo().getShape();

                long totalElements = 1;
                for (long dim : tensorShape) {
                    totalElements *= dim;
                }

                if (totalElements >= 478 * 3) {
                    float[] data = new float[(int) totalElements];
                    Object rawValue = tensor.getValue();
                    flattenFloatArray(rawValue, data);

                    int numLandmarks = (int) (totalElements / 3);

                    for (int i = 0; i < numLandmarks; i++) {
                        float x = data[i * 3]     / INPUT_SIZE;
                        float y = data[i * 3 + 1] / INPUT_SIZE;
                        float z = data[i * 3 + 2];
                        points.add(new Point(x, y, z));
                    }
                    break;
                }
            }
        } catch (Exception e) {
            System.err.println("[FaceDetectorService] 输出解析失败: " + e.getMessage());
        }

        return points;
    }

    private void flattenFloatArray(Object raw, float[] dest) {
        int[] offset = {0};
        flattenRecursive(raw, dest, offset);
    }

    private void flattenRecursive(Object obj, float[] dest, int[] offset) {
        if (obj instanceof float[] arr) {
            System.arraycopy(arr, 0, dest, offset[0], arr.length);
            offset[0] += arr.length;
        } else if (obj instanceof Object[] arr) {
            for (Object element : arr) {
                flattenRecursive(element, dest, offset);
            }
        } else if (obj instanceof FloatBuffer fb) {
            fb.rewind();
            fb.get(dest, offset[0], dest.length - offset[0]);
            offset[0] = dest.length;
        }
    }

    private static boolean isAsciiPath(String path) {
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) > 127) {
                return false;
            }
        }
        return true;
    }

    private static File resolveProjectFile(String relativePath) {
        File direct = new File(relativePath);
        if (direct.exists()) {
            return direct;
        }

        if (projectRoot == null) {
            File dir = new File(System.getProperty("user.dir"));
            for (int i = 0; i < 10 && dir != null; i++) {
                if (new File(dir, "pom.xml").exists()) {
                    projectRoot = dir;
                    break;
                }
                dir = dir.getParentFile();
            }
        }

        if (projectRoot != null) {
            File resolved = new File(projectRoot, relativePath);
            if (resolved.exists()) {
                return resolved;
            }
        }

        String resourcePath = "/" + relativePath.replace("\\", "/");
        try (java.io.InputStream is = FaceDetectorService.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                File tempFile = new File(System.getProperty("java.io.tmpdir"),
                        relativePath.replace("/", "_").replace("\\", "_"));
                java.nio.file.Files.copy(is, tempFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return tempFile;
            }
        } catch (Exception e) {
            System.err.println("[FaceDetectorService] 从 classpath 提取资源失败: " + e.getMessage());
        }

        return direct;
    }
}
