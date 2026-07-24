package com.fatigue.service;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.service.audit.AuditEvent;
import com.fatigue.service.audit.AuditLogger;
import com.fatigue.util.FileResolver;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 人脸识别服务 — 支持 ArcFace / MobileFaceNet ONNX 模型
 *
 * <p>
 * 技术方案：
 * <ul>
 * <li>优先加载 MobileFaceNet（~5MB，128维，推理 ~10ms，适合 5 人以内场景）</li>
 * <li>回退到 ArcFace ResNet100（~130MB，512维，推理 ~50ms，更高精度）</li>
 * <li>输入：112×112 RGB 人脸图像，归一化到 [-1, 1]</li>
 * <li>embedding 维度从模型输出自动推断</li>
 * <li>比对：余弦相似度（由于 L2 归一化，等价于点积）</li>
 * </ul>
 * </p>
 */
public class FaceRecognitionService {

    private static final Logger logger = LoggerFactory.getLogger(FaceRecognitionService.class);

    /** ArcFace 模型文件路径（相对于项目根目录） */
    private static final String ARCFACE_MODEL = "models/arcface.onnx";

    /** MobileFaceNet 轻量模型文件路径（优先级高于 ArcFace） */
    private static final String MOBILEFACENET_MODEL = "models/mobilefacenet.onnx";

    /** 模型输入尺寸：112×112（ArcFace 和 MobileFaceNet 通用） */
    private static final int INPUT_SIZE = 112;

    /** ArcFace 特征向量维度 */
    public static final int EMBEDDING_DIM_ARCFACE = 512;

    /** MobileFaceNet 特征向量维度 */
    public static final int EMBEDDING_DIM_MOBILEFACENET = 128;

    /** 默认特征向量维度（ArcFace，向后兼容） */
    public static final int EMBEDDING_DIM = EMBEDDING_DIM_ARCFACE;

    /** 当前模型实际输出维度（运行时从模型推断） */
    private int currentEmbeddingDim = EMBEDDING_DIM_ARCFACE;

    /** 当前使用的模型名称 */
    private String currentModelName = "ArcFace";

    /** 默认相似度阈值（高于此值认为是同一人） */
    private static final float DEFAULT_THRESHOLD = 0.6f;

    /** 当前使用的相似度阈值（volatile: UI线程写，摄像头线程读） */
    private volatile float threshold = DEFAULT_THRESHOLD;

    /** ONNX Runtime 环境 */
    private OrtEnvironment ortEnv;

    /** ONNX Runtime 推理会话 */
    private OrtSession session;

    /** 模型输入 tensor 的名称 */
    private String inputName;

    /** 数据访问层 */
    private final FaceDataRepository repository;

    /** 内存缓存：personId → embedding列表（支持多角度，ConcurrentHashMap保证线程安全） */
    private final Map<Long, List<float[]>> embeddingCache = new ConcurrentHashMap<>();

    /**
     * 构造函数。
     *
     * @param repository
     *            数据访问层（用于读取已注册的人脸特征）
     */
    public FaceRecognitionService(FaceDataRepository repository) {
        this.repository = repository;
    }

    /**
     * 初始化人脸识别模型。
     *
     * <p>
     * 优先加载 MobileFaceNet（轻量，~5MB，128维，推理 ~10ms），
     * 若不存在则回退到 ArcFace（精确，~130MB，512维，推理 ~50ms）。
     * embedding 维度从模型输出自动推断。
     * </p>
     *
     * @return 是否初始化成功
     */
    public boolean init() {
        // 优先尝试 MobileFaceNet（轻量模型）
        File mobileModel = FileResolver.resolve(MOBILEFACENET_MODEL);
        File modelFile;
        if (mobileModel.exists()) {
            modelFile = mobileModel;
            currentModelName = "MobileFaceNet";
            logger.info("检测到 MobileFaceNet 轻量模型，优先加载...");
        } else {
            modelFile = FileResolver.resolve(ARCFACE_MODEL);
            currentModelName = "ArcFace";
            logger.info("初始化 ArcFace 模型...");
        }

        if (!modelFile.exists()) {
            logger.error("人脸识别模型文件未找到: {}", modelFile.getAbsolutePath());
            logger.error("请下载模型到 models/ 目录:");
            logger.error("  ArcFace (130MB): https://huggingface.co/garavv/arcface-onnx/resolve/main/arc.onnx");
            logger.error("  MobileFaceNet (5MB): https://github.com/deepinsight/insightface/releases");
            return false;
        }

        try {
            ortEnv = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            opts.setIntraOpNumThreads(Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
            session = ortEnv.createSession(modelFile.getAbsolutePath(), opts);

            inputName = session.getInputNames().iterator().next();
            logger.info("{} 模型输入: {}", currentModelName, inputName);

            // 自动检测 embedding 维度（通过一次 dummy 推理）
            detectEmbeddingDim();

            // 预热模型
            warmup();

            // 加载已注册的人脸特征到内存缓存
            loadEmbeddingCache();

            logger.info("{} 模型初始化完成 (embeddingDim={})", currentModelName, currentEmbeddingDim);
            return true;
        } catch (Exception e) {
            logger.error("模型加载失败", e);
            session = null;
            return false;
        }
    }

    /**
     * 通过一次 dummy 推理自动检测模型的 embedding 维度。
     */
    private void detectEmbeddingDim() {
        if (session == null) return;
        try {
            float[] dummy = new float[INPUT_SIZE * INPUT_SIZE * 3];
            long[] shape = {1, INPUT_SIZE, INPUT_SIZE, 3};
            OnnxTensor tensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(dummy), shape);
            OrtSession.Result result = null;
            try {
                result = session.run(Map.of(inputName, tensor));
                for (var entry : result) {
                    Object value = entry.getValue().getValue();
                    if (value instanceof float[][]) {
                        float[][] arr = (float[][]) value;
                        if (arr.length > 0) {
                            currentEmbeddingDim = arr[0].length;
                            break;
                        }
                    }
                }
            } finally {
                tensor.close();
                if (result != null) result.close();
            }
            logger.info("模型输出维度检测: {} 维", currentEmbeddingDim);
        } catch (Exception e) {
            logger.warn("embedding 维度检测失败，使用默认值 {}: {}", EMBEDDING_DIM, e.getMessage());
        }
    }

    /**
     * 获取当前模型的实际 embedding 维度。
     */
    public int getCurrentEmbeddingDim() {
        return currentEmbeddingDim;
    }

    /**
     * 获取当前使用的模型名称。
     */
    public String getCurrentModelName() {
        return currentModelName;
    }

    /**
     * 从人脸裁剪区域提取特征向量。
     *
     * @param faceCrop
     *            BGR 格式的人脸裁剪图像
     * @return 特征向量（ArcFace: 512维, MobileFaceNet: 128维），失败返回 null
     */
    public float[] extractEmbedding(Mat faceCrop) {
        if (session == null || faceCrop == null || faceCrop.empty()) {
            return null;
        }

        try {
            // 1. 预处理：resize 到 112×112，BGR→RGB，归一化到 [-1, 1]
            Mat resized = new Mat();
            opencv_imgproc.resize(faceCrop, resized, new Size(INPUT_SIZE, INPUT_SIZE));

            // 2. 创建 ONNX 输入 tensor — NHWC [1, 112, 112, 3]（模型实际期望 NHWC）
            float[] nhwcData = matToNHWC(resized);
            resized.release();

            long[] shape = {1, INPUT_SIZE, INPUT_SIZE, 3};
            OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(nhwcData), shape);
            OrtSession.Result result = null;
            float[] embedding = null;
            try {
                // 3. 推理
                result = session.run(Map.of(inputName, inputTensor));

                // 4. 解析输出 → N 维特征向量
                embedding = parseOutput(result);
            } finally {
                inputTensor.close();
                if (result != null) {
                    result.close();
                }
            }

            // 5. L2 归一化
            if (embedding != null) {
                embedding = l2Normalize(embedding);
            }

            return embedding;
        } catch (Exception e) {
            logger.error("特征提取失败", e);
            return null;
        }
    }

    /**
     * 识别人脸：将输入人脸与所有已注册的人脸进行比对。
     *
     * @param embedding
     *            待识别的特征向量
     * @return 最匹配的人员（相似度 > 阈值），未匹配返回 null
     */
    public Person identify(float[] embedding) {
        if (embedding == null || embeddingCache.isEmpty()) {
            return null;
        }

        Long bestPersonId = null;
        float bestSimilarity = -1f;

        /** 高置信度早停阈值：超过此值无需继续比对 */
        final float EARLY_STOP_THRESHOLD = 0.90f;

        for (Map.Entry<Long, List<float[]>> entry : embeddingCache.entrySet()) {
            long personId = entry.getKey();
            List<float[]> embeddings = entry.getValue();

            // 多角度：取该人所有 embedding 中的最高相似度
            for (float[] storedEmbedding : embeddings) {
                float similarity = cosineSimilarity(embedding, storedEmbedding);
                if (similarity > bestSimilarity) {
                    bestSimilarity = similarity;
                    bestPersonId = personId;
                }
            }

            // 早停：已匹配到极高相似度，跳过后续比对
            if (bestSimilarity >= EARLY_STOP_THRESHOLD) {
                logger.debug("早停: 相似度={}>{}，跳过剩余比对", String.format("%.3f", bestSimilarity),
                        String.format("%.3f", EARLY_STOP_THRESHOLD));
                break;
            }
        }

        Person bestMatch = null;
        if (bestPersonId != null && bestSimilarity >= threshold) {
            bestMatch = repository.getPersonById(bestPersonId);
        }

        if (bestMatch != null) {
            logger.info("识别成功: {} (相似度={})", bestMatch.getName(), String.format("%.3f", bestSimilarity));
            return bestMatch;
        }

        logger.info("未匹配 (最高相似度={}, 阈值={})", String.format("%.3f", bestSimilarity), String.format("%.3f", threshold));
        return null;
    }

    /**
     * 注册新人脸：将人脸特征向量与人员关联。
     *
     * @param personId
     *            人员 ID
     * @param embedding
     *            特征向量（维度须与当前模型匹配：ArcFace=512, MobileFaceNet=128）
     * @return 是否注册成功
     */
    public boolean registerFace(long personId, float[] embedding) {
        return registerFace(personId, embedding, null);
    }

    /**
     * 注册新人脸（带角度标签）：将人脸特征向量与人员关联。
     *
     * <p>
     * 同时写入 persons.embedding（向后兼容，存最新一帧）和
     * person_embeddings 子表（多角度存储）。
     * </p>
     *
     * @param personId
     *            人员 ID
     * @param embedding
     *            特征向量（维度须与当前模型匹配：ArcFace=512, MobileFaceNet=128）
     * @param angleLabel
     *            角度标签（FRONT/LEFT/RIGHT/UP/DOWN，可为 null）
     * @return 是否注册成功
     */
    public boolean registerFace(long personId, float[] embedding, String angleLabel) {
        if (embedding == null || embedding.length != currentEmbeddingDim) {
            logger.error("特征向量维度错误: 期望={}, 实际={}", currentEmbeddingDim,
                    (embedding == null ? "null" : embedding.length));
            return false;
        }

        // 序列化为 byte[]
        byte[] embeddingBytes = floatArrayToBytes(embedding);

        // 写入 person_embeddings 子表（多角度）
        long embedId = repository.insertEmbedding(personId, embeddingBytes, angleLabel);

        // 同时更新 persons.embedding（向后兼容，始终存最新）
        boolean personUpdated = repository.updateEmbedding(personId, embeddingBytes);

        if (embedId > 0 || personUpdated) {
            // 更新内存缓存：追加到列表
            embeddingCache.computeIfAbsent(personId, k -> new ArrayList<>()).add(embedding);
            logger.info("人脸注册成功: personId={}, angle={}", personId, angleLabel);
            AuditLogger.getInstance().log(AuditEvent.FACE_REGISTERED,
                    "personId=" + personId + ", angle=" + angleLabel);
            return true;
        }

        return false;
    }

    /**
     * 删除人员的人脸特征。
     *
     * @param personId
     *            人员 ID
     * @return 是否删除成功
     */
    public boolean removeFace(long personId) {
        boolean success = repository.updateEmbedding(personId, null);
        repository.deleteEmbeddingsByPerson(personId);
        if (success) {
            embeddingCache.remove(personId);
            logger.info("人脸特征已删除: personId={}", personId);
            AuditLogger.getInstance().log(AuditEvent.FACE_REMOVED, "personId=" + personId);
        }
        return success;
    }

    /**
     * 计算两个特征向量的余弦相似度。
     *
     * <p>
     * 由于 ArcFace 输出已经 L2 归一化，余弦相似度等价于点积。
     * </p>
     *
     * @param a
     *            特征向量 a
     * @param b
     *            特征向量 b
     * @return 相似度 [-1, 1]
     */
    public static float cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) {
            return -1f;
        }

        float dotProduct = 0f;
        for (int i = 0; i < a.length; i++) {
            dotProduct += a[i] * b[i];
        }

        // L2 归一化后，点积即为余弦相似度
        return Math.max(-1f, Math.min(1f, dotProduct));
    }

    /**
     * L2 归一化特征向量。
     */
    private static float[] l2Normalize(float[] embedding) {
        float norm = 0f;
        for (float v : embedding) {
            norm += v * v;
        }
        norm = (float) Math.sqrt(norm);

        if (norm > 0f) {
            for (int i = 0; i < embedding.length; i++) {
                embedding[i] /= norm;
            }
        }
        return embedding;
    }

    /**
     * 设置相似度阈值。
     *
     * @param threshold
     *            新阈值 [0.0, 1.0]
     */
    public void setThreshold(float threshold) {
        this.threshold = Math.max(0f, Math.min(1f, threshold));
        logger.info("阈值已更新: {}", this.threshold);
    }

    /**
     * 获取当前相似度阈值。
     */
    public float getThreshold() {
        return threshold;
    }

    /**
     * 获取已注册的人脸数量。
     */
    public int getRegisteredCount() {
        return embeddingCache.size();
    }

    /**
     * 获取指定人员已注册的特征向量数量（多角度）。
     *
     * @param personId
     *            人员 ID
     * @return 特征向量数量，人员不存在返回 0
     */
    public int getEmbeddingCount(long personId) {
        List<float[]> embeddings = embeddingCache.get(personId);
        return embeddings != null ? embeddings.size() : 0;
    }

    /**
     * 从数据库加载所有已注册的人脸特征到内存缓存。
     *
     * <p>
     * 优先从 person_embeddings 子表加载多角度特征；
     * 若子表无数据，则回退到 persons.embedding 列（向后兼容）。
     * </p>
     */
    private void loadEmbeddingCache() {
        embeddingCache.clear();
        int skippedCount = 0;

        // 1. 从 person_embeddings 子表加载多角度特征
        List<Long> personIdsWithEmbeddings = repository.getAllPersonIdsWithEmbeddings();
        for (Long personId : personIdsWithEmbeddings) {
            List<byte[]> rawEmbeddings = repository.getEmbeddingsByPerson(personId);
            List<float[]> floatEmbeddings = new ArrayList<>();
            for (byte[] raw : rawEmbeddings) {
                float[] emb = bytesToFloatArray(raw);
                if (emb != null && emb.length == currentEmbeddingDim) {
                    floatEmbeddings.add(emb);
                } else if (emb != null) {
                    skippedCount++;
                }
            }
            if (!floatEmbeddings.isEmpty()) {
                embeddingCache.put(personId, floatEmbeddings);
            }
        }

        // 2. 回退兼容：从 persons.embedding 列加载（仅当子表无数据时）
        List<Person> persons = repository.getAllPersonsWithEmbedding();
        for (Person p : persons) {
            if (!embeddingCache.containsKey(p.getId()) && p.getEmbedding() != null) {
                float[] embedding = bytesToFloatArray(p.getEmbedding());
                if (embedding != null && embedding.length == currentEmbeddingDim) {
                    List<float[]> list = new ArrayList<>();
                    list.add(embedding);
                    embeddingCache.put(p.getId(), list);
                } else if (embedding != null) {
                    skippedCount++;
                }
            }
        }

        int totalEmbeddings = embeddingCache.values().stream().mapToInt(List::size).sum();
        logger.info("加载 {} 人共 {} 个特征向量 (dim={})", embeddingCache.size(), totalEmbeddings, currentEmbeddingDim);
        if (skippedCount > 0) {
            logger.warn("跳过 {} 个维度不匹配的历史特征（需重新注册）", skippedCount);
        }
    }

    /**
     * 刷新内存缓存（从数据库重新加载）。
     */
    public void refreshCache() {
        loadEmbeddingCache();
    }

    /**
     * 人脸对齐：基于眼部和鼻尖关键点做仿射变换，使双眼水平、面部居中。
     *
     * <p>
     * ArcFace 训练数据经过 5 点对齐（左眼中心、右眼中心、鼻尖、左嘴角、右嘴角），
     * 对齐后的 embedding 质量显著优于直接 resize。
     * </p>
     *
     * @param bgr       原始 BGR 帧图像
     * @param landmarks 人脸关键点（含像素坐标）
     * @return 对齐后的 112×112 BGR 人脸图像，失败返回 null
     */
    public Mat alignFace(Mat bgr, com.fatigue.model.FaceLandmarks landmarks) {
        if (bgr == null || bgr.empty() || landmarks == null) {
            return null;
        }
        try {
            // 提取 3 个对齐参考点（像素坐标）
            com.fatigue.model.FaceLandmarks.Point leftEyeCenter = landmarks.computeCentroidPixel(
                    com.fatigue.model.FaceLandmarks.LEFT_EYE_INDICES);
            com.fatigue.model.FaceLandmarks.Point rightEyeCenter = landmarks.computeCentroidPixel(
                    com.fatigue.model.FaceLandmarks.RIGHT_EYE_INDICES);
            com.fatigue.model.FaceLandmarks.Point noseTip = landmarks.getPoint(
                    com.fatigue.model.FaceLandmarks.NOSE_TIP_INDEX);

            // 计算双眼中心
            double eyeCenterX = (leftEyeCenter.x() + rightEyeCenter.x()) / 2.0;
            double eyeCenterY = (leftEyeCenter.y() + rightEyeCenter.y()) / 2.0;

            // 计算旋转角度（使双眼水平）
            double dx = rightEyeCenter.x() - leftEyeCenter.x();
            double dy = rightEyeCenter.y() - leftEyeCenter.y();
            double angle = Math.toDegrees(Math.atan2(dy, dx));

            // 计算缩放：眼间距映射到 ArcFace 标准模板的 35.24 像素（112×112 中两眼间距约 35%）
            double eyeDist = Math.sqrt(dx * dx + dy * dy);
            double desiredEyeDist = INPUT_SIZE * 0.315; // ArcFace 标准两眼距离比
            double scale = desiredEyeDist / Math.max(eyeDist, 1.0);

            // 目标中心（112×112 中面部居中偏上）
            double dstCenterX = INPUT_SIZE / 2.0;
            double dstCenterY = INPUT_SIZE * 0.35;

            // 手动构建 2×3 仿射变换矩阵（避免 JavaCV 的 Mat 元素访问 API 问题）
            // M = [[s*cos, -s*sin, tx], [s*sin, s*cos, ty]]
            double cosA = Math.cos(Math.toRadians(angle));
            double sinA = Math.sin(Math.toRadians(angle));
            double m00 = scale * cosA;
            double m01 = -scale * sinA;
            double m10 = scale * sinA;
            double m11 = scale * cosA;
            // 平移量：旋转缩放后的源中心 → 目标中心
            double m02 = dstCenterX - (m00 * eyeCenterX + m01 * eyeCenterY);
            double m12 = dstCenterY - (m10 * eyeCenterX + m11 * eyeCenterY);

            Mat affineMat = new Mat(2, 3, org.bytedeco.opencv.global.opencv_core.CV_64F);
            org.bytedeco.javacpp.indexer.DoubleIndexer indexer = affineMat.createIndexer();
            indexer.put(0, 0, m00);
            indexer.put(0, 1, m01);
            indexer.put(0, 2, m02);
            indexer.put(1, 0, m10);
            indexer.put(1, 1, m11);
            indexer.put(1, 2, m12);
            indexer.release();

            // 应用仿射变换
            Mat aligned = new Mat();
            org.bytedeco.opencv.global.opencv_imgproc.warpAffine(bgr, aligned, affineMat,
                    new Size(INPUT_SIZE, INPUT_SIZE));
            affineMat.release();

            return aligned;
        } catch (Exception e) {
            logger.debug("人脸对齐失败，回退到普通裁剪: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 五官综合质量校验 — 确保识别不因发型遮挡或画质问题而失败。
     *
     * <p>
     * 综合检查眼睛、鼻子、嘴部、下巴多个面部特征的可用性，
     * 而非仅依赖眉毛区域（眉毛易被刘海/发型遮挡）。
     * 至少 3/4 个特征区域通过检查时才认为适合识别。
     * </p>
     *
     * @param landmarks 人脸关键点
     * @return true 表示面部特征足够完整，可以进行可靠的识别
     */
    public boolean validateFaceFeatures(com.fatigue.model.FaceLandmarks landmarks) {
        if (landmarks == null || landmarks.getAllPoints() == null || landmarks.getAllPoints().size() < 300) {
            return false;
        }

        int passCount = 0;

        // 1. 眼部检查：至少一只眼的 spread 足够大
        com.fatigue.model.FaceLandmarks.Point[] leftEye = landmarks.getLeftEyePoints();
        com.fatigue.model.FaceLandmarks.Point[] rightEye = landmarks.getRightEyePoints();
        double leftSpread = computePointSpread(leftEye);
        double rightSpread = computePointSpread(rightEye);
        if (leftSpread > 0.005 || rightSpread > 0.005) {
            passCount++;
        }

        // 2. 鼻部检查：鼻尖关键点在画面内且非零
        com.fatigue.model.FaceLandmarks.Point noseTip = landmarks.getPoint(
                com.fatigue.model.FaceLandmarks.NOSE_TIP_INDEX);
        if (noseTip.x() > 0.01 && noseTip.x() < 0.99 && noseTip.y() > 0.01 && noseTip.y() < 0.99) {
            passCount++;
        }

        // 3. 嘴部检查：左右嘴角展开度足够
        com.fatigue.model.FaceLandmarks.Point[] mouthPts = landmarks.getMouthMarPoints();
        if (mouthPts.length >= 4) {
            double mouthWidth = Math.sqrt(
                    Math.pow(mouthPts[2].x() - mouthPts[3].x(), 2) +
                    Math.pow(mouthPts[2].y() - mouthPts[3].y(), 2));
            if (mouthWidth > 0.01) {
                passCount++;
            }
        }

        // 4. 下巴检查：下巴关键点在画面内且在鼻尖下方
        com.fatigue.model.FaceLandmarks.Point chin = landmarks.getPoint(
                com.fatigue.model.FaceLandmarks.CHIN_INDEX);
        if (chin.y() > noseTip.y() && chin.x() > 0.01 && chin.x() < 0.99) {
            passCount++;
        }

        // 至少 3/4 个特征区域通过
        // 放宽（方案B）：当特征区域仅 2/4 通过，但至少一只眼通过 D6 位置校验时仍允许识别，
        // 使识别门禁与 EarCalculator 的 EAR 门禁一致，避免仰视/俯视等姿态被整体静默拒绝（P1 根因）
        boolean leftEyePosOk = eyePositionValid(landmarks, landmarks.getLeftEyePoints(),
                com.fatigue.model.FaceLandmarks.LEFT_EYE_INDICES);
        boolean rightEyePosOk = eyePositionValid(landmarks, landmarks.getRightEyePoints(),
                com.fatigue.model.FaceLandmarks.RIGHT_EYE_INDICES);

        if (passCount >= 3) {
            return true;
        }
        if (passCount >= 2 && (leftEyePosOk || rightEyePosOk)) {
            return true;
        }
        return false;
    }

    /**
     * 眼部 D6 位置校验（与 EarCalculator 一致）：关键点展开度足够、未落在鼻部区域、
     * 左右眼位置正确、眼-鼻垂直关系合理。用于放宽识别门禁，避免 EAR 已判定可用的人脸
     * 因识别侧的独立质量校验而被静默跳过。
     *
     * @param landmarks 人脸关键点
     * @param eyePoints 单眼关键点数组
     * @param eyeIndices 单眼关键点索引
     * @return true 表示该眼位置可靠，可放心比对
     */
    private boolean eyePositionValid(com.fatigue.model.FaceLandmarks landmarks,
            com.fatigue.model.FaceLandmarks.Point[] eyePoints, int[] eyeIndices) {
        if (eyePoints == null || eyePoints.length < 2) {
            return false;
        }
        if (computePointSpread(eyePoints) <= 0.005) {
            return false; // 关键点坍塌
        }
        if (landmarks.isInNoseRegion(eyeIndices)) {
            return false;
        }
        if (!landmarks.checkLeftRightEyePosition(eyeIndices)) {
            return false;
        }
        if (!landmarks.checkEyeNoseRelationship(eyeIndices)) {
            return false;
        }
        return true;
    }

    /**
     * 计算关键点数组的 X 方向展开度。
     */
    private double computePointSpread(com.fatigue.model.FaceLandmarks.Point[] points) {
        if (points == null || points.length < 2) return 0;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        for (com.fatigue.model.FaceLandmarks.Point p : points) {
            if (p.x() < minX) minX = p.x();
            if (p.x() > maxX) maxX = p.x();
        }
        return maxX - minX;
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
            embeddingCache.clear();
        } catch (Exception e) {
            logger.error("释放资源失败", e);
        }
        logger.info("资源已释放");
    }

    // ========== 内部方法 ==========

    /**
     * 预热模型：用空白图跑一次推理，避免首帧卡顿。
     */
    private void warmup() {
        if (session == null)
            return;
        try {
            float[] dummy = new float[INPUT_SIZE * INPUT_SIZE * 3];
            long[] shape = {1, INPUT_SIZE, INPUT_SIZE, 3};
            OnnxTensor tensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(dummy), shape);
            OrtSession.Result result = session.run(Map.of(inputName, tensor));
            tensor.close();
            result.close();
            logger.info("ArcFace 模型预热完成");
        } catch (Exception e) {
            logger.error("预热失败（不影响运行）", e);
        }
    }

    /**
     * 将 BGR Mat 转换为 NHWC 格式的 float 数组（RGB, 归一化到 [-1, 1]）。
     *
     * <p>
     * ArcFace 模型期望 NHWC 输入 [1, 112, 112, 3]，通道均值 [127.5, 127.5, 127.5]， 标准差 [128.0,
     * 128.0, 128.0]，即 (pixel - 127.5) / 128.0。
     * </p>
     *
     * @param bgrMat
     *            BGR 格式的 Mat（已 resize 到 112×112）
     * @return float 数组，长度 = 112 × 112 × 3，布局为 HWC（逐像素 RGB 交错）
     */
    private float[] matToNHWC(Mat bgrMat) {
        Mat floatMat = new Mat();
        bgrMat.convertTo(floatMat, opencv_core.CV_32F);

        try {
            int pixelCount = INPUT_SIZE * INPUT_SIZE;
            float[] nhwc = new float[3 * pixelCount];

            FloatBuffer buffer = floatMat.createBuffer();

            // BGR → RGB + 归一化到 [-1, 1]，逐像素交错存储（HWC）
            for (int i = 0; i < pixelCount; i++) {
                float b = buffer.get(i * 3);
                float g = buffer.get(i * 3 + 1);
                float r = buffer.get(i * 3 + 2);

                nhwc[i * 3] = (r - 127.5f) / 128.0f; // R
                nhwc[i * 3 + 1] = (g - 127.5f) / 128.0f; // G
                nhwc[i * 3 + 2] = (b - 127.5f) / 128.0f; // B
            }

            return nhwc;
        } finally {
            floatMat.release();
        }
    }

    /**
     * 解析 ONNX Runtime 的输出，提取特征向量。
     */
    private float[] parseOutput(OrtSession.Result result) {
        try {
            for (var entry : result) {
                Object value = entry.getValue().getValue();
                if (value instanceof float[][] embeddings) {
                    return embeddings[0]; // 返回第一个（也是唯一一个）样本的 embedding
                }
            }
        } catch (Exception e) {
            logger.error("输出解析失败", e);
        }
        return null;
    }

    /**
     * float[] 序列化为 byte[]（大端序）。
     */
    public static byte[] floatArrayToBytes(float[] floats) {
        ByteBuffer buffer = ByteBuffer.allocate(floats.length * 4);
        buffer.order(ByteOrder.BIG_ENDIAN);
        for (float f : floats) {
            buffer.putFloat(f);
        }
        return buffer.array();
    }

    /**
     * byte[] 反序列化为 float[]（大端序）。
     */
    public static float[] bytesToFloatArray(byte[] bytes) {
        if (bytes == null || bytes.length % 4 != 0) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        buffer.order(ByteOrder.BIG_ENDIAN);
        float[] floats = new float[bytes.length / 4];
        for (int i = 0; i < floats.length; i++) {
            floats[i] = buffer.getFloat();
        }
        return floats;
    }
}
