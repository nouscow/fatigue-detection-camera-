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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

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

    // ========== 人脸识别自适应调度 ==========

    /** 未识别人脸时的识别帧间隔（快速响应新面孔） */
    private static final int RECOGNITION_INTERVAL_UNIDENTIFIED = 3;

    /** 已识别且稳定时的识别帧间隔（节省算力） */
    private static final int RECOGNITION_INTERVAL_STABLE = 30;

    /** 连续相同识别次数阈值：达到后降频 */
    private static final int STABLE_IDENTITY_COUNT = 5;

    /** 人脸面积变化触发立即识别的阈值 */
    private static final double BBOX_AREA_CHANGE_THRESHOLD = 0.30;

    /** 人脸位置偏移触发立即识别的阈值（相对于脸宽） */
    private static final double BBOX_POSITION_CHANGE_THRESHOLD = 0.20;

    /** 空间匹配距离阈值（归一化坐标，用于跨帧身份绑定） */
    private static final double SPATIAL_MATCH_THRESHOLD = 0.15;

    /** IoU 匹配阈值：低于此值认为不是同一人（用于 assignFaceIds 的 detectionRect 匹配） */
    private static final double IOU_MATCH_THRESHOLD = 0.25;

    /** 每张人脸的独立识别状态（用于多人脸独立调度） */
    private static class FaceRecognitionState {
        int frameCount = 0;
        int consecutiveSameIdentity = 0;
        double lastBBoxArea = 0;
        double[] lastBBoxCenter = null;
        int currentInterval = RECOGNITION_INTERVAL_UNIDENTIFIED;
        Person lastIdentifiedPerson = null;
    }

    /** 每张人脸的独立识别状态映射（key = faceId，由 assignFaceIds 分配的跨帧稳定标识） */
    private final Map<Integer, FaceRecognitionState> faceRecognitionStates = new HashMap<>();

    /** 下一个可分配的 faceId（单调递增，保证唯一性） */
    private int nextFaceId = 0;

    // ========== Phase 2: 逐脸 EAR 信号处理 ==========

    /** 逐脸 EAR 信号处理器（key = faceId） */
    private final Map<Integer, PerFaceEarProcessor> perFaceEarProcessors = new HashMap<>();

    /** 逐脸疲劳状态评估（key = faceId） */
    private final Map<Integer, PerFaceFatigueState> perFaceFatigueStates = new HashMap<>();

    /** [Fix #1] 漏检保活阈值：超过此帧数不出现才销毁 processor（约 0.7 秒 @30fps） */
    private static final int PROCESSOR_MAX_MISSED = 20;

    /** [Fix #7] 跟踪主脸 faceId，切换时重置 FatigueJudge 自适应状态 */
    private int lastBestFaceId = -1;

    /** 缓存的最近一次人脸识别结果（降频间隔内复用） */
    private Map<Integer, Person> cachedFaceIdentities = new HashMap<>();

    /** 缓存的最近一次人脸 embedding（人脸卡片点击注册时使用）。volatile 保证摄像头线程写入后 UI 线程立即可见 */
    private volatile Map<Integer, float[]> cachedEmbeddings = new HashMap<>();

    /** 缓存人脸识别时的人脸质量（用于画质波动时失效缓存） */
    private FaceQuality cachedRecognitionQuality = FaceQuality.INVALID;

    // ========== 异步识别 ==========

    /** 识别线程池（单线程，保证 ONNX 推理串行） */
    private final ExecutorService recognitionExecutor;

    /** 异步识别结果（识别线程写，主线程读） */
    private final AtomicReference<Map<Integer, Person>> asyncFaceIdentities = new AtomicReference<>(new HashMap<>());

    /** 异步 embedding 缓存结果 */
    private final AtomicReference<Map<Integer, float[]>> asyncEmbeddings = new AtomicReference<>(new HashMap<>());

    /** 上一次异步识别的人脸快照（用于跨帧空间匹配，将身份绑定到当前帧的人脸对象） */
    private volatile List<FaceLandmarks> lastRecognizedSnapshot = Collections.emptyList();

    /** 上一帧的人脸列表（每帧更新，用于识别状态继承的空间匹配，不依赖异步任务完成） */
    private List<FaceLandmarks> previousFrameFaces = Collections.emptyList();

    /** 是否正在进行异步识别（防止重复提交） */
    private volatile boolean recognitionInProgress = false;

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
        this.recognitionExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "face-recognition-worker");
            t.setDaemon(true);
            return t;
        });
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

            // Step 2b: 为每张人脸分配跨帧稳定 faceId（Phase 1）
            // stableFaceId 关闭时退化为 faceId=faceIndex，行为与原来完全一致
            if (faces != null && !faces.isEmpty()) {
                assignFaceIds(faces);
            }

            // Step 2c: 逐脸 EAR 信号处理 + 疲劳评估（Phase 2）
            if (faces != null && !faces.isEmpty() && AppConfig.getInstance().isPerFaceEarEnabled()) {
                double fallbackThreshold = AppConfig.getInstance().getEarThreshold();
                int windowSize = AppConfig.getInstance().getWindowSize();

                // 当前帧活跃 faceId 集合
                Set<Integer> currIds = new HashSet<>();
                for (FaceLandmarks f : faces) currIds.add(f.getFaceId());

                // [Fix #2] 检测上一帧存在但本帧消失的 faceId，调用 onFaceLost
                for (FaceLandmarks prevFace : previousFrameFaces) {
                    int prevId = prevFace.getFaceId();
                    if (!currIds.contains(prevId)) {
                        PerFaceEarProcessor earProc = perFaceEarProcessors.get(prevId);
                        if (earProc != null) earProc.onFaceLost();
                        PerFaceFatigueState fatState = perFaceFatigueStates.get(prevId);
                        if (fatState != null) fatState.onFaceLost();
                    }
                }

                // 逐脸信号处理
                for (FaceLandmarks face : faces) {
                    int faceId = face.getFaceId();

                    PerFaceEarProcessor earProc = perFaceEarProcessors
                        .computeIfAbsent(faceId, k -> new PerFaceEarProcessor());
                    PerFaceFatigueState fatState = perFaceFatigueStates
                        .computeIfAbsent(faceId, k -> new PerFaceFatigueState(windowSize));

                    // 无状态 EAR 计算（EarCalculator.calculateAverageEar 是纯函数）
                    double rawEar = earCalculator.calculateAverageEar(face);
                    boolean earValid = rawEar >= 0;

                    // 有状态信号处理（尖峰抑制 + 最小值滤波）
                    // process() 内部自动重置 missedFrames
                    double processedEar = earProc.process(rawEar, earValid);

                    // 自适应基线更新
                    if (earValid && processedEar >= fallbackThreshold) {
                        earProc.updateBaseline(processedEar);
                    }
                    double calibratedThreshold = earProc.getCalibratedThreshold(fallbackThreshold);

                    // [Fix #9] 逐脸 confidence 计算
                    double confidence = computeFaceConfidence(face, earValid);

                    // 疲劳评估（update 内部自动重置 missedFrames）
                    fatState.update(processedEar, calibratedThreshold, confidence);

                    // 写回 FaceLandmarks
                    face.setCurrentEar(processedEar);
                    face.setEarValid(earValid);
                    face.setFatigueIndex(fatState.getFatigueIndex());
                    face.setFatigueState(fatState.getCurrentState());
                }

                // [Fix #1] Grace period 清理：不立即删除，累加 missedFrames
                for (Map.Entry<Integer, PerFaceEarProcessor> e : perFaceEarProcessors.entrySet()) {
                    if (!currIds.contains(e.getKey())) {
                        e.getValue().incrementMissedFrames();
                    }
                }
                for (Map.Entry<Integer, PerFaceFatigueState> e : perFaceFatigueStates.entrySet()) {
                    if (!currIds.contains(e.getKey())) {
                        e.getValue().incrementMissedFrames();
                    }
                }
                perFaceEarProcessors.entrySet().removeIf(e -> e.getValue().getMissedFrames() > PROCESSOR_MAX_MISSED);
                perFaceFatigueStates.entrySet().removeIf(e -> e.getValue().getMissedFrames() > PROCESSOR_MAX_MISSED);
            }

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

            // [Fix #7] 主脸切换时重置 FatigueJudge 的自适应状态
            // 避免 A 和 B 交替喂数据导致基线收敛到两人均值
            int bestFaceId = bestFace.getFaceId();
            if (bestFaceId != lastBestFaceId && lastBestFaceId >= 0) {
                logger.info("主脸切换: faceId {} → {}, 重置 EAR 自适应状态", lastBestFaceId, bestFaceId);
                earCalculator.resetBaseline();
                earCalculator.resetSpikeState();
                earHistory.clear(); // 最小值滤波窗口也重置
            }
            lastBestFaceId = bestFaceId;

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

            // Step 9c: 头部姿态估计（先于视线估计，用于补偿头部转动对视线的影响）
            double[] headPose = headPoseEstimator.estimate(bestFace);

            // Step 9d: 视线估计 + 头部姿态补偿
            double[] gaze = irisTracker.estimateGaze(bestFace);
            if (gaze != null && headPose != null) {
                // 补偿系数 k：头部转动时虹膜在眼眶中的相对位置会变化，
                // 用 headPose 的 yaw/pitch 校正 gaze 的同向偏差
                final double GAZE_COMPENSATION_K = 0.4;
                double yawNorm = headPose[0] / 90.0;   // yaw 归一化到 [-1,1]
                double pitchNorm = headPose[1] / 60.0;  // pitch 归一化到 [-1,1]
                gaze[0] = Math.max(-1.0, Math.min(1.0, gaze[0] - GAZE_COMPENSATION_K * yawNorm));
                gaze[1] = Math.max(-1.0, Math.min(1.0, gaze[1] - GAZE_COMPENSATION_K * pitchNorm));
            }

            // Step 9e: 眉毛间距
            double leftBrowEyeDist = bestFace.computeLeftBrowEyeDistance();
            double rightBrowEyeDist = bestFace.computeRightBrowEyeDistance();

            // Step 10: 人脸识别（如果可用）— 异步执行，多人脸独立调度
            // ArcFace 推理在独立线程中运行，不阻塞主检测管线
            // 主线程始终使用上一次异步识别的缓存结果
            Person identifiedPerson = null;
            Map<Integer, Person> faceIdentities;
            if (faceRecognition != null) {
                // 为每张人脸更新独立识别状态
                // faceId 已在 assignFaceIds 中完成跨帧匹配，直接按 faceId 查找状态
                // 不再需要 findClosestFaceInSnapshot 做二次空间匹配
                List<Integer> facesToRecognize = new ArrayList<>(); // 需要识别的人脸索引（按质量排序）

                for (int i = 0; i < faces.size(); i++) {
                    FaceLandmarks currentFace = faces.get(i);
                    int faceId = currentFace.getFaceId();
                    FaceRecognitionState state = faceRecognitionStates.get(faceId);
                    if (state == null) {
                        state = new FaceRecognitionState();
                    }

                    // 每张人脸的帧计数器递增
                    state.frameCount++;

                    // 检测该人脸 bbox 是否剧变
                    double currentArea = estimateBBoxArea(currentFace);
                    boolean bboxChanged = false;
                    if (state.lastBBoxArea > 0 && state.lastBBoxCenter != null) {
                        double areaChange = Math.abs(currentArea - state.lastBBoxArea) / Math.max(state.lastBBoxArea, 1.0);
                        double[] currentCenter = estimateBBoxCenter(currentFace);
                        double posShift = Math.sqrt(
                                Math.pow(currentCenter[0] - state.lastBBoxCenter[0], 2) +
                                Math.pow(currentCenter[1] - state.lastBBoxCenter[1], 2));
                        double faceWidth = estimateFaceWidth(currentFace);
                        bboxChanged = areaChange > BBOX_AREA_CHANGE_THRESHOLD
                                || (faceWidth > 0 && posShift / faceWidth > BBOX_POSITION_CHANGE_THRESHOLD);
                    }

                    // 检测质量是否下降（触发立即识别）
                    boolean qualityDropped = currentFace.getQuality().ordinal() > cachedRecognitionQuality.ordinal() + 1;

                    // 判断该人脸是否需要识别
                    boolean needsRecognition = state.frameCount >= state.currentInterval
                            || qualityDropped || bboxChanged;

                    if (needsRecognition) {
                        facesToRecognize.add(i);
                    }

                    // 更新 bbox 追踪状态
                    state.lastBBoxArea = currentArea;
                    state.lastBBoxCenter = estimateBBoxCenter(currentFace);
                    faceRecognitionStates.put(faceId, state);
                }

                // 按质量排序：优先识别质量最高的人脸（ordinal 越小质量越高）
                facesToRecognize.sort(Comparator.comparingInt(idx -> faces.get(idx).getQuality().ordinal()));

                // Phase 3: 移除 MAX_FACES_TO_RECOGNIZE 硬截断，所有需要识别的人脸都处理
                // 质量排序保留，确保高质量人脸优先

                // 提交异步识别任务
                if (!facesToRecognize.isEmpty() && !recognitionInProgress) {
                    recognitionInProgress = true;
                    cachedRecognitionQuality = faces.get(facesToRecognize.get(0)).getQuality();

                    // 深拷贝帧数据：主线程 finally 会 frame.close() 释放原生内存，
                    // 异步任务必须使用独立的克隆帧，否则 converter.convert() 读到已释放的内存
                    final Frame frameClone = frame.clone();
                    final List<FaceLandmarks> facesSnapshot = new ArrayList<>(faces);
                    final List<Integer> facesToRecognizeFinal = new ArrayList<>(facesToRecognize);

                    // [Fix #8] faceId 值拷贝快照：异步线程读取时不受相机线程下一帧 assignFaceIds 影响
                    final int[] faceIdSnapshot = new int[facesSnapshot.size()];
                    for (int i = 0; i < facesSnapshot.size(); i++) {
                        faceIdSnapshot[i] = facesSnapshot.get(i).getFaceId();
                    }

                    recognitionExecutor.submit(() -> {
                        long startMs = System.currentTimeMillis();
                        try {
                            logger.info("异步识别任务开始, 总人脸={}, 本次识别={}", facesSnapshot.size(), facesToRecognizeFinal.size());
                            Map<Integer, Person> newIdentities = new HashMap<>();   // faceId → Person
                            Map<Integer, float[]> newEmbeddings = new HashMap<>();  // faceId → embedding
                            // 为所有人脸提取 embedding（供注册功能使用）
                            for (int i = 0; i < facesSnapshot.size(); i++) {
                                float[] embedding = extractFaceEmbedding(frameClone, facesSnapshot.get(i));
                                if (embedding != null) {
                                    newEmbeddings.put(faceIdSnapshot[i], embedding);
                                    facesSnapshot.get(i).setFaceEmbedding(embedding);
                                }
                            }
                            // 对需要识别的人脸做身份匹配
                            for (int i : facesToRecognizeFinal) {
                                float[] embedding = newEmbeddings.get(faceIdSnapshot[i]);
                                Person p = identifyFace(embedding, facesSnapshot.get(i));
                                newIdentities.put(faceIdSnapshot[i], p);
                                facesSnapshot.get(i).setIdentifiedPerson(p);
                            }
                            // 原子更新缓存结果
                            asyncFaceIdentities.set(newIdentities);
                            asyncEmbeddings.set(newEmbeddings);
                            // 存储快照用于跨帧空间匹配
                            lastRecognizedSnapshot = facesSnapshot;
                            long elapsedMs = System.currentTimeMillis() - startMs;
                            logger.info("异步识别完成: 耗时={}ms, 总人脸={}, 本次识别={}",
                                    elapsedMs, facesSnapshot.size(), facesToRecognizeFinal.size());
                        } catch (Exception e) {
                            logger.error("异步人脸识别异常", e);
                        } finally {
                            frameClone.close(); // 释放克隆帧的原生内存
                            recognitionInProgress = false;
                        }
                    });
                }

                // 清理不再存在的 faceId 的识别状态（保留现有 removeIf 模式）
                Set<Integer> activeFaceIds = new HashSet<>();
                for (FaceLandmarks f : faces) activeFaceIds.add(f.getFaceId());
                faceRecognitionStates.keySet().removeIf(id -> !activeFaceIds.contains(id));

                // 使用异步缓存的识别结果 — 通过空间匹配绑定到当前帧的人脸对象
                // 上一帧的异步识别结果已通过 setIdentifiedPerson() 写入快照的 FaceLandmarks 对象
                // 当前帧需要用空间匹配找到对应的快照人脸，复制身份信息和 embedding
                faceIdentities = new HashMap<>(); // faceId → Person
                List<FaceLandmarks> snapshot = lastRecognizedSnapshot;
                if (snapshot != null && !snapshot.isEmpty()) {
                    for (int i = 0; i < faces.size(); i++) {
                        FaceLandmarks currentFace = faces.get(i);
                        // 在快照中找空间位置最近的人脸
                        FaceLandmarks bestMatch = findClosestFaceInSnapshot(currentFace, snapshot, null);
                        if (bestMatch != null) {
                            // 复制身份信息
                            if (bestMatch.getIdentifiedPerson() != null) {
                                currentFace.setIdentifiedPerson(bestMatch.getIdentifiedPerson());
                                faceIdentities.put(currentFace.getFaceId(), bestMatch.getIdentifiedPerson());
                            }
                            // 复制 embedding（供右键注册使用）
                            if (bestMatch.getFaceEmbedding() != null) {
                                currentFace.setFaceEmbedding(bestMatch.getFaceEmbedding());
                            }
                        }
                    }
                }
                // 确定 bestFace 的识别结果
                identifiedPerson = bestFace.getIdentifiedPerson();
                cachedEmbeddings = new HashMap<>(asyncEmbeddings.get());

                // 更新每张人脸的自适应调度状态（基于各自的识别结果）
                // [Fix] 收集本帧实际提交了识别的 faceId，只对这些人脸重置帧计数器
                // 旧 bug：无条件对所有人脸 frameCount=0，导致 frameCount 永远无法累加到
                // currentInterval（默认3），识别只能靠 bboxChanged 触发，人脸静止时永远不识别
                Set<Integer> recognizedFaceIds = new HashSet<>();
                for (int idx : facesToRecognize) {
                    recognizedFaceIds.add(faces.get(idx).getFaceId());
                }

                for (Map.Entry<Integer, FaceRecognitionState> entry : faceRecognitionStates.entrySet()) {
                    int faceId = entry.getKey();
                    FaceRecognitionState state = entry.getValue();
                    
                    // 从 faceIdentities（faceId → Person）获取该人脸的识别结果
                    Person facePerson = faceIdentities.get(faceId);
                    
                    // 更新连续相同识别计数
                    if (facePerson != null && facePerson.equals(state.lastIdentifiedPerson)) {
                        state.consecutiveSameIdentity++;
                    } else {
                        state.consecutiveSameIdentity = 0;
                    }
                    state.lastIdentifiedPerson = facePerson;
                    
                    // 根据稳定性调整识别间隔
                    if (state.consecutiveSameIdentity >= STABLE_IDENTITY_COUNT) {
                        state.currentInterval = RECOGNITION_INTERVAL_STABLE;
                    } else if (facePerson == null) {
                        state.currentInterval = RECOGNITION_INTERVAL_UNIDENTIFIED;
                    } else {
                        state.currentInterval = RECOGNITION_INTERVAL_UNIDENTIFIED +
                                (RECOGNITION_INTERVAL_STABLE - RECOGNITION_INTERVAL_UNIDENTIFIED)
                                * state.consecutiveSameIdentity / STABLE_IDENTITY_COUNT;
                    }
                    
                    // 只对本帧实际提交了识别的人脸重置帧计数器
                    // 未提交识别的人脸继续累加 frameCount，直到达到 currentInterval 触发识别
                    if (recognizedFaceIds.contains(faceId)) {
                        state.frameCount = 0;
                    }
                }
                // 更新上一帧人脸引用（每帧更新，供下一帧状态继承匹配使用）
                previousFrameFaces = faces;
            } else {
                faceIdentities = new HashMap<>();
                cachedFaceIdentities.clear();
                faceRecognitionStates.clear();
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
     * [Fix #9] 逐脸 confidence 计算。
     *
     * <p>与主脸的 computeConfidence 使用相同的质量→置信度映射，
     * 但作为独立方法以便未来逐脸处理链路独立演化。</p>
     *
     * @param face     人脸对象
     * @param earValid EAR 是否有效
     * @return 0.0-1.0 的置信度值
     */
    private double computeFaceConfidence(FaceLandmarks face, boolean earValid) {
        double confidence = switch (face.getQuality()) {
            case HIGH -> 1.0;
            case MEDIUM -> 0.8;
            case LOW -> 0.6;
            default -> 0.3;
        };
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
                logger.info("识别跳过: embedding 提取失败(null)，本帧不比对");
                return null;
            }

            // 五官综合质量校验：确保面部特征足够完整再做匹配
            if (faceRecognition != null && !faceRecognition.validateFaceFeatures(faceLandmarks)) {
                int pts = faceLandmarks.getAllPoints() != null ? faceLandmarks.getAllPoints().size() : -1;
                logger.info("识别跳过: 五官质量校验未通过(landmarks.size={})", pts);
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
        cachedFaceIdentities.clear();
        cachedEmbeddings.clear();
        cachedRecognitionQuality = FaceQuality.INVALID;
        // 清除异步识别缓存，防止停止后再开始时读到上一轮旧人名（方案C）
        asyncFaceIdentities.set(new HashMap<>());
        asyncEmbeddings.set(new HashMap<>());
        lastRecognizedSnapshot = Collections.emptyList();
        previousFrameFaces = Collections.emptyList();
        faceRecognitionStates.clear();
        nextFaceId = 0;
        // Phase 2: 逐脸处理状态
        perFaceEarProcessors.clear();
        perFaceFatigueStates.clear();
        lastBestFaceId = -1;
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
     * 同时清除异步缓存，防止下一帧仍读到旧的识别结果。
     * </p>
     */
    public void invalidateRecognitionCache() {
        cachedFaceIdentities.clear();
        cachedRecognitionQuality = FaceQuality.INVALID;
        // 清除异步缓存，防止下一帧 processFrame 读到注册前的旧结果
        asyncFaceIdentities.set(new HashMap<>());
        asyncEmbeddings.set(new HashMap<>());
        lastRecognizedSnapshot = Collections.emptyList();
        previousFrameFaces = Collections.emptyList();
        faceRecognitionStates.clear();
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

    /**
     * 释放识别线程池（重建 Pipeline 前调用，避免旧实例 Executor 泄漏，方案D）。
     */
    public void shutdown() {
        if (recognitionExecutor != null && !recognitionExecutor.isShutdown()) {
            recognitionExecutor.shutdownNow();
        }
    }

    // ========== 自适应调度辅助方法 ==========

    /**
     * 估算人脸 bounding box 面积（归一化坐标）。
     */
    private double estimateBBoxArea(FaceLandmarks face) {
        List<FaceLandmarks.Point> pts = face.getAllPoints();
        if (pts == null || pts.isEmpty()) return 0;
        double minX = 1, maxX = 0, minY = 1, maxY = 0;
        for (FaceLandmarks.Point p : pts) {
            if (p.x() < minX) minX = p.x();
            if (p.x() > maxX) maxX = p.x();
            if (p.y() < minY) minY = p.y();
            if (p.y() > maxY) maxY = p.y();
        }
        return (maxX - minX) * (maxY - minY);
    }

    /**
     * 估算人脸 bounding box 中心（归一化坐标）。
     */
    private double[] estimateBBoxCenter(FaceLandmarks face) {
        List<FaceLandmarks.Point> pts = face.getAllPoints();
        if (pts == null || pts.isEmpty()) return new double[]{0.5, 0.5};
        double minX = 1, maxX = 0, minY = 1, maxY = 0;
        for (FaceLandmarks.Point p : pts) {
            if (p.x() < minX) minX = p.x();
            if (p.x() > maxX) maxX = p.x();
            if (p.y() < minY) minY = p.y();
            if (p.y() > maxY) maxY = p.y();
        }
        return new double[]{(minX + maxX) / 2.0, (minY + maxY) / 2.0};
    }

    /**
     * 估算人脸宽度（归一化坐标 X 方向 spread）。
     */
    private double estimateFaceWidth(FaceLandmarks face) {
        List<FaceLandmarks.Point> pts = face.getAllPoints();
        if (pts == null || pts.isEmpty()) return 0;
        double minX = 1, maxX = 0;
        for (FaceLandmarks.Point p : pts) {
            if (p.x() < minX) minX = p.x();
            if (p.x() > maxX) maxX = p.x();
        }
        return maxX - minX;
    }

    // ========== Phase 1: 稳定 faceId 分配 ==========

    /**
     * 为当前帧人脸分配稳定 faceId。
     *
     * <p>[Fix #5] n≤5 时暴力穷举所有分配方案取总 IoU 最大，避免贪心的顺序依赖。
     * [Fix #4] IoU 基于 detectionRect（原始检测矩形），而非关键点包络框。</p>
     *
     * <p>stableFaceId 关闭时退化为 faceId=faceIndex，行为与当前完全一致。</p>
     */
    private void assignFaceIds(List<FaceLandmarks> currentFaces) {
        if (!AppConfig.getInstance().isStableFaceIdEnabled()) {
            // fallback：faceId = faceIndex，行为与当前完全一致
            for (int i = 0; i < currentFaces.size(); i++) {
                currentFaces.get(i).setFaceId(i);
            }
            return;
        }

        List<FaceLandmarks> prevFaces = previousFrameFaces;
        if (prevFaces.isEmpty()) {
            for (FaceLandmarks face : currentFaces) {
                face.setFaceId(nextFaceId++);
            }
            return;
        }

        int n = currentFaces.size();
        int m = prevFaces.size();

        // 构建 IoU 矩阵 [n][m]
        double[][] iouMatrix = new double[n][m];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < m; j++) {
                iouMatrix[i][j] = computeIoU(currentFaces.get(i), prevFaces.get(j));
            }
        }

        // [Fix #5] 暴力最优匹配：穷举所有 prev→curr 分配，取总 IoU 最大
        // n,m ≤ 5 时最多 5! = 120 种排列，微秒级
        int[] bestAssignment = bruteForceOptimalMatch(iouMatrix, n, m);
        // bestAssignment[i] = 匹配到的 prevFaces 索引，-1 表示未匹配

        boolean[] prevMatched = new boolean[m];
        for (int i = 0; i < n; i++) {
            int j = bestAssignment[i];
            if (j >= 0 && iouMatrix[i][j] >= IOU_MATCH_THRESHOLD) {
                currentFaces.get(i).setFaceId(prevFaces.get(j).getFaceId());
                prevMatched[j] = true;
            }
        }

        // 第二级：中心距离兜底（处理快速移动导致 IoU=0 的情况）
        for (int i = 0; i < n; i++) {
            if (currentFaces.get(i).getFaceId() >= 0) continue; // 已匹配
            FaceLandmarks closest = findClosestFaceInSnapshot(
                currentFaces.get(i), prevFaces, prevMatched);
            if (closest != null) {
                currentFaces.get(i).setFaceId(closest.getFaceId());
                prevMatched[prevFaces.indexOf(closest)] = true;
            }
        }

        // 未匹配：分配新 faceId
        for (int i = 0; i < n; i++) {
            if (currentFaces.get(i).getFaceId() < 0) {
                currentFaces.get(i).setFaceId(nextFaceId++);
            }
        }
    }

    /**
     * [Fix #4] 基于 detectionRect 计算 IoU。
     * detectionRect 为 null 时返回 0（退化为纯距离匹配）。
     */
    private double computeIoU(FaceLandmarks a, FaceLandmarks b) {
        int[] ra = a.getDetectionRect();
        int[] rb = b.getDetectionRect();
        if (ra == null || rb == null) return 0;

        int x1 = Math.max(ra[0], rb[0]);
        int y1 = Math.max(ra[1], rb[1]);
        int x2 = Math.min(ra[0] + ra[2], rb[0] + rb[2]);
        int y2 = Math.min(ra[1] + ra[3], rb[1] + rb[3]);

        if (x2 <= x1 || y2 <= y1) return 0;

        double intersection = (double) (x2 - x1) * (y2 - y1);
        double areaA = (double) ra[2] * ra[3];
        double areaB = (double) rb[2] * rb[3];
        return intersection / (areaA + areaB - intersection);
    }

    /**
     * [Fix #5] 暴力穷举最优分配。
     * 对 n×m 的 IoU 矩阵，穷举 min(n,m)! 种排列，取总 IoU 最大的分配。
     * n,m ≤ 5 时最多 120 种，耗时可忽略。
     *
     * @return assignment[i] = 匹配到的 prev 索引，-1 表示未匹配
     */
    private int[] bruteForceOptimalMatch(double[][] iouMatrix, int n, int m) {
        int[] bestAssignment = new int[n];
        Arrays.fill(bestAssignment, -1);

        // 生成 prev 索引的排列，分配给 curr 的前 min(n,m) 个
        int permLen = Math.min(n, m);
        int[] perm = new int[permLen];
        boolean[] used = new boolean[m];

        // 递归穷举
        permuteAndEvaluate(iouMatrix, n, m, perm, used, 0, 0, bestAssignment, 0);
        return bestAssignment;
    }

    /**
     * 递归穷举排列并评估总 IoU。
     */
    private double permuteAndEvaluate(double[][] iouMatrix, int n, int m,
            int[] perm, boolean[] used, int depth, double currentIou,
            int[] bestAssignment, double bestTotalIou) {
        if (depth == perm.length) {
            if (currentIou > bestTotalIou) {
                bestTotalIou = currentIou;
                Arrays.fill(bestAssignment, -1);
                for (int i = 0; i < perm.length; i++) {
                    bestAssignment[i] = perm[i];
                }
            }
            return bestTotalIou;
        }
        for (int j = 0; j < m; j++) {
            if (used[j]) continue;
            // 剪枝：IoU 为 0 的分配跳过（不可能成为最优）
            if (iouMatrix[depth][j] <= 0 && currentIou <= bestTotalIou) continue;
            used[j] = true;
            perm[depth] = j;
            bestTotalIou = permuteAndEvaluate(iouMatrix, n, m, perm, used,
                depth + 1, currentIou + iouMatrix[depth][j], bestAssignment, bestTotalIou);
            used[j] = false;
        }
        return bestTotalIou;
    }

    /**
     * 在快照中查找与当前人脸空间位置最近的人脸。
     *
     * <p>通过 bbox 中心距离进行空间匹配，用于跨帧身份绑定。
     * 距离阈值为 SPATIAL_MATCH_THRESHOLD（归一化坐标），超过此阈值认为不是同一人。</p>
     *
     * @param currentFace 当前帧的人脸
     * @param snapshot 上一帧的人脸快照
     * @param matched 已匹配标记数组（跳过已匹配的快照人脸），null 表示不跳过
     * @return 空间位置最近的快照人脸，距离过远或无匹配时返回 null
     */
    private FaceLandmarks findClosestFaceInSnapshot(FaceLandmarks currentFace,
            List<FaceLandmarks> snapshot, boolean[] matched) {
        if (snapshot == null || snapshot.isEmpty()) {
            return null;
        }

        double[] currentCenter = estimateBBoxCenter(currentFace);
        if (currentCenter == null) return null;

        FaceLandmarks bestMatch = null;
        double bestDistance = SPATIAL_MATCH_THRESHOLD;

        for (int j = 0; j < snapshot.size(); j++) {
            if (matched != null && matched[j]) continue;
            double[] snapshotCenter = estimateBBoxCenter(snapshot.get(j));
            if (snapshotCenter == null) continue;
            double distance = Math.sqrt(
                    Math.pow(currentCenter[0] - snapshotCenter[0], 2) +
                    Math.pow(currentCenter[1] - snapshotCenter[1], 2));

            if (distance < bestDistance) {
                bestDistance = distance;
                bestMatch = snapshot.get(j);
            }
        }

        return bestMatch;
    }
}
