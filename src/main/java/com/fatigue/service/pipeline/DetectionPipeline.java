package com.fatigue.service.pipeline;

import com.fatigue.config.AppConfig;
import com.fatigue.db.entity.Person;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.service.AutoExposureService;
import com.fatigue.service.EarCalculator;
import com.fatigue.service.FaceDetectorService;
import com.fatigue.service.FaceRecognitionService;
import com.fatigue.service.FatigueJudge;
import com.fatigue.service.HeadPoseEstimator;
import com.fatigue.service.IrisTracker;
import com.fatigue.service.MouthFeatureCalculator;
import com.fatigue.service.PersonRegistry;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * 检测流水线编排器 - 串联从原始帧到疲劳判定的完整流程
 *
 * <p>
 * 此类是重构后的核心组件，负责编排各个Service的调用顺序， 将原本分散在 MainController 中的业务逻辑集中到这里。
 * </p>
 *
 * <p>
 * 处理流程：
 * 
 * <pre>
 * Frame → AutoExposureService → FaceDetector → EarCalculator
 *       → FatigueJudge → PipelineResult
 * </pre>
 *
 * <p>
 * 设计原则：
 * <ul>
 * <li>单一职责：只负责流程编排，不包含具体算法实现</li>
 * <li>依赖注入：所有Service通过构造函数注入，便于测试</li>
 * <li>无状态：本身不保存状态，状态由各Service管理</li>
 * </ul>
 */
public class DetectionPipeline {

    private static final Logger logger = LoggerFactory.getLogger(DetectionPipeline.class);

    private final FaceDetectorService faceDetector;
    private final EarCalculator earCalculator;
    private final FatigueJudge fatigueJudge;
    private final AutoExposureService exposureService;
    private final FaceRecognitionService faceRecognition;
    private final PersonRegistry personRegistry;

    // ========== 新增特征计算器 (2026-07) ==========

    private final HeadPoseEstimator headPoseEstimator;
    private final MouthFeatureCalculator mouthFeatureCalculator;
    private final IrisTracker irisTracker;

    /** Frame ↔ Mat 转换器（用于提取人脸裁剪区域） */
    private final OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();

    // ========== EAR 平滑状态 ==========

    /** EAR 平滑用的历史队列（最近 N 帧） */
    private final Queue<Double> earHistory = new LinkedList<>();
    private static final int EAR_SMOOTH_WINDOW = 5;

    // ========== 人脸丢失追踪 ==========

    /** 连续无人脸帧计数器 */
    private int noFaceFrameCount = 0;

    // ========== 人脸识别降频 ==========

    /** 人脸识别帧间隔（每 N 帧执行一次识别，降低 ONNX 推理开销） */
    private static final int FACE_RECOGNITION_INTERVAL = 10;

    /** 人脸识别帧计数器 */
    private int faceRecognitionFrameCount = 0;

    /** 缓存的最近一次人脸识别结果（降频间隔内复用） */
    private Map<Integer, Person> cachedFaceIdentities = new HashMap<>();

    /** 缓存的最近一次人脸 embedding（人脸卡片点击注册时使用） */
    private Map<Integer, float[]> cachedEmbeddings = new HashMap<>();

    /** 缓存人脸识别时的人脸质量（用于画质波动时失效缓存） */
    private FaceQuality cachedRecognitionQuality = FaceQuality.INVALID;

    /**
     * 构造检测流水线（兼容旧代码，无人脸识别）。
     */
    public DetectionPipeline(FaceDetectorService detector, EarCalculator earCalc, FatigueJudge judge,
            AutoExposureService exposure) {
        this(detector, earCalc, judge, exposure, null, null);
    }

    /**
     * 构造检测流水线（含人脸识别）。
     *
     * @param detector
     *            人脸检测服务
     * @param earCalc
     *            EAR计算器（含基线管理）
     * @param judge
     *            疲劳判定器
     * @param exposure
     *            自动曝光服务
     * @param recognition
     *            人脸识别服务（可为 null，启用人脸识别）
     * @param registry
     *            人脸注册管理器（可为 null）
     */
    public DetectionPipeline(FaceDetectorService detector, EarCalculator earCalc, FatigueJudge judge,
            AutoExposureService exposure, FaceRecognitionService recognition, PersonRegistry registry) {
        this.faceDetector = detector;
        this.earCalculator = earCalc;
        this.fatigueJudge = judge;
        this.exposureService = exposure;
        this.faceRecognition = recognition;
        this.personRegistry = registry;
        this.headPoseEstimator = new HeadPoseEstimator();
        this.mouthFeatureCalculator = new MouthFeatureCalculator();
        this.irisTracker = new IrisTracker();
    }

    /**
     * 处理单帧 - 执行完整的检测流程并返回结果。
     *
     * <p>
     * 此方法运行在非UI线程（摄像头回调线程）中， 所有UI更新应由调用方在 Platform.runLater 中执行。
     * </p>
     *
     * @param frame
     *            摄像头原始帧
     * @return 结构化的检测结果
     */
    public PipelineResult processFrame(Frame frame) {
        try {
            // Step 1: 自动曝光调整
            if (exposureService != null) {
                exposureService.update(frame);
            }

            // Step 2: 人脸检测（多脸模式）
            List<FaceLandmarks> faces = faceDetector.detectAll(frame);

            // Step 3: 无人脸处理 — 注入伪睁眼EAR，执行平滑+疲劳判定后返回
            if (faces == null || faces.isEmpty()) {
                noFaceFrameCount++;
                double smoothedEar = applyEarSmoothing(false, false, -1);
                fatigueJudge.update(smoothedEar, AppConfig.getInstance().getEarThreshold(), 0.1);
                checkFaceTimeout();
                return new PipelineResult(Collections.emptyList(), -1.0, false, FaceQuality.INVALID,
                        fatigueJudge.getFatigueIndex(), fatigueJudge.getCurrentState(),
                        AppConfig.getInstance().getEarThreshold(), 0.1, smoothedEar, null, null);
            }

            // Step 4: 选取最佳质量的人脸
            FaceLandmarks bestFace = selectBestFace(faces);
            noFaceFrameCount = 0;

            // Step 5: EAR计算
            double rawEar = earCalculator.calculateAverageEar(bestFace);

            // Step 5b: EAR 跳变抑制（E8）— 单帧突变 > 0.18 时回退到上一帧有效值
            double avgEar = earCalculator.suppressEarSpike(rawEar);
            boolean earValid = avgEar >= 0;

            // Step 6: EAR 平滑（min-filter）
            double smoothedEar = applyEarSmoothing(true, earValid, avgEar);

            // Step 7: 基线更新（仅当EAR有效且眼睛睁开时）+ 自适应阈值
            // 闭眼/眯眼时不更新基线，防止低EAR值污染基线导致阈值下漂
            double threshold = AppConfig.getInstance().getEarThreshold();
            if (earValid && smoothedEar >= threshold) {
                earCalculator.updateBaseline(avgEar);
                threshold = earCalculator.getCalibratedThreshold(threshold);
            }

            // Step 8: 确定置信度（基于人脸质量 + EAR有效性）
            double confidence = computeConfidence(bestFace, earValid);

            // Step 9: 疲劳判定（使用平滑后的EAR）
            fatigueJudge.update(smoothedEar, threshold, confidence);
            FatigueState fatigueState = fatigueJudge.getCurrentState();

            // Step 9b: 嘴部特征（MAR + 哈欠检测）
            double mar = mouthFeatureCalculator.computeMar(bestFace);
            mouthFeatureCalculator.updateYawnDetection(mar);
            int yawnCount = mouthFeatureCalculator.getYawnCount();
            boolean isYawning = mouthFeatureCalculator.isMouthOpen(mar);
            fatigueJudge.notifyYawn(isYawning);

            // Step 9c: 头部姿态估计
            double[] headPose = headPoseEstimator.estimate(bestFace);

            // Step 9d: 视线估计
            double[] gaze = irisTracker.estimateGaze(bestFace);

            // Step 9e: 眉毛间距
            double leftBrowEyeDist = bestFace.computeLeftBrowEyeDistance();
            double rightBrowEyeDist = bestFace.computeRightBrowEyeDistance();

            // Step 10: 人脸识别（如果可用）— 降频执行，每 N 帧识别一次，降低 ONNX 推理开销
            // 画质波动时提前失效缓存：质量下降超过1级时立即重新识别
            // 始终提取并缓存 embedding（即使无已注册人员），供右键"新建档案"使用
            Person identifiedPerson = null;
            Map<Integer, Person> faceIdentities;
            faceRecognitionFrameCount++;
            if (faceRecognition != null) {
                boolean qualityDropped = bestFace.getQuality().ordinal() > cachedRecognitionQuality.ordinal() + 1;
                if (faceRecognitionFrameCount >= FACE_RECOGNITION_INTERVAL || qualityDropped) {
                    // 执行识别并更新缓存
                    faceRecognitionFrameCount = 0;
                    cachedRecognitionQuality = bestFace.getQuality();
                    cachedFaceIdentities = new HashMap<>();
                    cachedEmbeddings = new HashMap<>();
                    for (int i = 0; i < faces.size(); i++) {
                        // 始终提取并缓存 embedding（供右键"新建档案"使用）
                        float[] embedding = extractFaceEmbedding(frame, faces.get(i));
                        if (embedding != null) {
                            cachedEmbeddings.put(i, embedding);
                        }
                        // 匹配识别（含质量校验，仅匹配已注册人员）
                        Person p = identifyFace(embedding, faces.get(i));
                        cachedFaceIdentities.put(i, p);
                    }
                }
                // 使用缓存（或刚更新的）识别结果
                faceIdentities = new HashMap<>(cachedFaceIdentities);
                // 从缓存中获取 bestFace 的识别结果
                for (int i = 0; i < faces.size(); i++) {
                    if (faces.get(i) == bestFace && cachedFaceIdentities.containsKey(i)) {
                        identifiedPerson = cachedFaceIdentities.get(i);
                        break;
                    }
                }
            } else {
                faceIdentities = new HashMap<>();
                cachedFaceIdentities.clear();
            }

            // Step 11: 人脸丢失超时检查
            checkFaceTimeout();

            // Step 13: 构建结果（含所有特征）
            return new PipelineResult(faces, avgEar, earValid, bestFace.getQuality(), fatigueJudge.getFatigueIndex(),
                    fatigueState, threshold, confidence, smoothedEar, identifiedPerson, faceIdentities,
                    mar, yawnCount, isYawning, headPose, gaze, leftBrowEyeDist, rightBrowEyeDist);
        } catch (Exception e) {
            logger.error("检测管线处理帧时发生异常", e);
            return PipelineResult.empty();
        }
    }

    /**
     * 从多张人脸中选择最佳质量的一张。
     *
     * @param faces
     *            检测到的人脸列表
     * @return 质量最高的人脸
     */
    private FaceLandmarks selectBestFace(List<FaceLandmarks> faces) {
        // FaceQuality.ordinal(): HIGH=0, MEDIUM=1, LOW=2, INVALID=3
        // 使用 min() 选择 ordinal 最小的（即质量最高的）
        return faces.stream().min(Comparator.comparingInt(f -> f.getQuality().ordinal())).orElse(faces.get(0));
    }

    /**
     * 根据人脸质量和 EAR 有效性计算置信度。
     *
     * <p>
     * 质量映射：HIGH=1.0, MEDIUM=0.8, LOW=0.6, INVALID=0.3。 EAR 无效时（关键点坍塌），置信度上限为 0.4。
     * </p>
     *
     * @param face
     *            最佳人脸
     * @param earValid
     *            EAR 是否有效
     * @return 0.0-1.0的置信度值
     */
    private double computeConfidence(FaceLandmarks face, boolean earValid) {
        double confidence;
        switch (face.getQuality()) {
            case HIGH :
                confidence = 1.0;
                break;
            case MEDIUM :
                confidence = 0.8;
                break;
            case LOW :
                confidence = 0.6;
                break;
            default :
                confidence = 0.3;
                break;
        }
        if (!earValid) {
            confidence = Math.min(confidence, 0.4);
        }
        return confidence;
    }

    /**
     * EAR 平滑 — 最小值滤波（min-filter）。
     *
     * <p>
     * 眨眼时 EAR 急剧下降，最小值保留此信号。 旧方案用均值，1帧低EAR + 4帧高EAR → 均值仍高于阈值，眨眼被稀释。
     * </p>
     *
     * @param faceDetected
     *            是否检测到人脸
     * @param earValid
     *            EAR 是否有效
     * @param rawEar
     *            原始 EAR 值
     * @return 平滑后的 EAR
     */
    private double applyEarSmoothing(boolean faceDetected, boolean earValid, double rawEar) {
        if (faceDetected) {
            if (earValid) {
                earHistory.add(rawEar);
            } else {
                // EAR 无效（闭眼导致关键点坍塌）：注入伪闭眼 EAR
                earHistory.add(0.005);
            }
        } else {
            // 无人脸：注入伪睁眼 EAR 使疲劳指数自然衰减
            earHistory.add(1.0);
        }

        // 保持滑窗大小
        while (earHistory.size() > EAR_SMOOTH_WINDOW) {
            earHistory.poll();
        }

        // 最小值滤波
        if (earHistory.isEmpty()) {
            return 0.0;
        }
        double min = Double.MAX_VALUE;
        for (double v : earHistory) {
            if (v < min)
                min = v;
        }
        return min;
    }

    /**
     * 人脸丢失超时重置：连续无人脸超过阈值时重置疲劳判定器和 EAR 历史。
     */
    private void checkFaceTimeout() {
        int timeout = AppConfig.getInstance().getFaceLostTimeout();
        if (noFaceFrameCount >= timeout) {
            fatigueJudge.reset("人脸丢失超时 (" + noFaceFrameCount + " 帧)");
            earHistory.clear();
            noFaceFrameCount = 0;
        }
    }

    /**
     * 提取人脸 embedding（独立于识别匹配）。
     *
     * <p>
     * 从帧中提取人脸裁剪区域并计算 embedding，不做质量校验，
     * 确保每次检测到人脸都能缓存 embedding，供右键"新建档案"使用。
     * </p>
     *
     * @param frame         原始帧
     * @param faceLandmarks 人脸关键点
     * @return embedding 向量，提取失败返回 null
     */
    private float[] extractFaceEmbedding(Frame frame, FaceLandmarks faceLandmarks) {
        try {
            // 1. 将 Frame 转为 Mat
            Mat bgr = converter.convert(frame);
            if (bgr == null || bgr.empty()) {
                return null;
            }

            // 2. 优先使用人脸对齐（基于眼部+鼻尖仿射变换），失败则回退到 bbox 裁剪
            Mat faceCrop = null;
            if (faceRecognition != null) {
                faceCrop = faceRecognition.alignFace(bgr, faceLandmarks);
            }

            if (faceCrop == null) {
                // 回退：从关键点计算人脸边界框 → resize
                int[] bbox = computeFaceBBox(faceLandmarks, bgr.cols(), bgr.rows());
                if (bbox == null) {
                    bgr.release();
                    return null;
                }
                int x = bbox[0], y = bbox[1], w = bbox[2], h = bbox[3];
                Mat faceROI = new Mat(bgr, new Rect(x, y, w, h));
                faceCrop = new Mat();
                opencv_imgproc.resize(faceROI, faceCrop, new Size(112, 112));
                faceROI.release();
            }

            // 3. 亮度补偿：确保人脸识别输入与注册时亮度一致
            int manualBrightness = AppConfig.getInstance().getCameraBrightness();
            int autoExposure = AppConfig.getInstance().getAutoExposureAdjustment();
            int totalBrightness = manualBrightness + autoExposure;
            if (totalBrightness != 0) {
                Mat adjusted = new Mat();
                faceCrop.convertTo(adjusted, -1, 1.0, (double) totalBrightness);
                faceCrop.release();
                faceCrop = adjusted;
            }

            // 4. 提取 embedding
            float[] embedding = faceRecognition.extractEmbedding(faceCrop);
            faceCrop.release();

            return embedding;
        } catch (Exception e) {
            logger.error("提取人脸 embedding 失败", e);
            return null;
        }
    }

    /**
     * 人脸识别匹配：使用已提取的 embedding 与数据库比对。
     *
     * <p>
     * 仅在五官质量校验通过时才执行匹配，避免低质量 embedding 污染识别结果。
     * </p>
     *
     * @param embedding     已提取的 embedding 向量
     * @param faceLandmarks 人脸关键点（用于质量校验）
     * @return 识别到的人员，未识别返回 null
     */
    private Person identifyFace(float[] embedding, FaceLandmarks faceLandmarks) {
        try {
            if (embedding == null) {
                return null;
            }

            // 五官综合质量校验：确保面部特征足够完整再做匹配
            if (faceRecognition != null && !faceRecognition.validateFaceFeatures(faceLandmarks)) {
                logger.debug("五官质量校验未通过，跳过本帧匹配");
                return null;
            }

            // 识别
            return personRegistry.identify(embedding);
        } catch (Exception e) {
            logger.error("人脸识别匹配失败", e);
            return null;
        }
    }

    /**
     * 从人脸关键点计算边界框（像素坐标）。
     *
     * @param faceLandmarks
     *            人脸关键点
     * @param imgW
     *            图像宽度
     * @param imgH
     *            图像高度
     * @return [x, y, width, height]，失败返回 null
     */
    private int[] computeFaceBBox(FaceLandmarks faceLandmarks, int imgW, int imgH) {
        List<FaceLandmarks.Point> points = faceLandmarks.getAllPoints();
        if (points == null || points.isEmpty()) {
            return null;
        }

        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (FaceLandmarks.Point p : points) {
            double px = p.x() * imgW;
            double py = p.y() * imgH;
            if (px < minX)
                minX = px;
            if (px > maxX)
                maxX = px;
            if (py < minY)
                minY = py;
            if (py > maxY)
                maxY = py;
        }

        // 扩大边界框 20%
        double expandX = (maxX - minX) * 0.1;
        double expandY = (maxY - minY) * 0.1;

        int x = Math.max(0, (int) (minX - expandX));
        int y = Math.max(0, (int) (minY - expandY));
        int w = Math.min(imgW - x, (int) (maxX - minX + expandX * 2));
        int h = Math.min(imgH - y, (int) (maxY - minY + expandY * 2));

        if (w < 40 || h < 40) {
            return null;
        }

        return new int[]{x, y, w, h};
    }

    /**
     * 重置所有状态（切换摄像头或重新校准时调用）。
     */
    public void reset() {
        if (fatigueJudge != null) {
            fatigueJudge.reset("Pipeline重置");
        }
        if (earCalculator != null) {
            earCalculator.resetBaseline();
            earCalculator.resetSpikeState();
        }
        if (exposureService != null) {
            exposureService.reset();
        }
        if (mouthFeatureCalculator != null) {
            mouthFeatureCalculator.reset();
        }
        earHistory.clear();
        noFaceFrameCount = 0;
        faceRecognitionFrameCount = 0;
        cachedFaceIdentities.clear();
        cachedEmbeddings.clear();
        cachedRecognitionQuality = FaceQuality.INVALID;
    }

    /**
     * 获取最近一次识别的人脸 embedding 缓存（人脸卡片点击注册时使用）。
     *
     * @return 人脸索引 → embedding 的映射
     */
    public Map<Integer, float[]> getCachedEmbeddings() {
        return cachedEmbeddings;
    }

    /**
     * 使识别缓存失效，强制下一帧立即重新识别。
     *
     * <p>
     * 在注册/删除人员后调用，确保 UI 立即反映变更。
     * </p>
     */
    public void invalidateRecognitionCache() {
        faceRecognitionFrameCount = FACE_RECOGNITION_INTERVAL;
        cachedFaceIdentities.clear();
        cachedRecognitionQuality = FaceQuality.INVALID;
    }

    /**
     * 获取疲劳判定器引用（用于高级用法）。
     */
    public FatigueJudge getFatigueJudge() {
        return fatigueJudge;
    }

    /**
     * 获取EAR计算器引用（含基线管理）。
     */
    public EarCalculator getEarCalculator() {
        return earCalculator;
    }

    /**
     * 获取人脸识别服务引用。
     */
    public FaceRecognitionService getFaceRecognition() {
        return faceRecognition;
    }

    /**
     * 获取人脸注册管理器引用。
     */
    public PersonRegistry getPersonRegistry() {
        return personRegistry;
    }
}
