package com.fatigue.service;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.Size;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.*;

/**
 * 人脸识别服务 — 基于 ArcFace ONNX 模型
 *
 * <p>技术方案：
 * <ul>
 *   <li>使用 ArcFace ResNet100 (int8) ONNX 模型提取 512 维人脸特征向量</li>
 *   <li>输入：112×112 RGB 人脸图像，归一化到 [-1, 1]</li>
 *   <li>输出：512 维 L2 归一化特征向量</li>
 *   <li>比对：余弦相似度（由于 L2 归一化，等价于点积）</li>
 * </ul>
 * </p>
 *
 * <p>【李】这是拓展二的核心模块。实现步骤：
 * <ol>
 *   <li>加载 ArcFace ONNX 模型</li>
 *   <li>从人脸裁剪区域提取 embedding</li>
 *   <li>与数据库中已注册的 embedding 进行余弦相似度比对</li>
 *   <li>返回最匹配的人员（相似度 > 阈值时）</li>
 * </ol>
 * </p>
 */
public class FaceRecognitionService {

    /** ArcFace 模型文件路径（相对于项目根目录） */
    private static final String ARCFACE_MODEL = "models/arcface.onnx";

    /** ArcFace 模型输入尺寸：112×112 */
    private static final int INPUT_SIZE = 112;

    /** 特征向量维度 */
    public static final int EMBEDDING_DIM = 512;

    /** 默认相似度阈值（高于此值认为是同一人） */
    private static final float DEFAULT_THRESHOLD = 0.6f;

    /** 当前使用的相似度阈值 */
    private float threshold = DEFAULT_THRESHOLD;

    /** ONNX Runtime 环境 */
    private OrtEnvironment ortEnv;

    /** ONNX Runtime 推理会话 */
    private OrtSession session;

    /** 模型输入 tensor 的名称 */
    private String inputName;

    /** 数据访问层 */
    private final FaceDataRepository repository;

    /** 内存缓存：personId → embedding（避免每次查询数据库） */
    private final Map<Long, float[]> embeddingCache = new HashMap<>();

    /** 项目根目录缓存 */
    private static File projectRoot;

    /**
     * 构造函数。
     *
     * @param repository 数据访问层（用于读取已注册的人脸特征）
     */
    public FaceRecognitionService(FaceDataRepository repository) {
        this.repository = repository;
    }

    /**
     * 初始化 ArcFace 模型。
     *
     * @return 是否初始化成功
     */
    public boolean init() {
        System.out.println("[FaceRecognitionService] 初始化 ArcFace 模型...");

        File modelFile = resolveProjectFile(ARCFACE_MODEL);
        if (!modelFile.exists()) {
            System.err.println("[FaceRecognitionService] ⚠️ ArcFace 模型文件未找到: " + modelFile.getAbsolutePath());
            System.err.println("[FaceRecognitionService] 请下载 arcface.onnx 到 models/ 目录");
            System.err.println("[FaceRecognitionService] 下载地址: https://huggingface.co/garavv/arcface-onnx/resolve/main/arc.onnx");
            return false;
        }

        try {
            ortEnv = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            session = ortEnv.createSession(modelFile.getAbsolutePath(), opts);

            inputName = session.getInputNames().iterator().next();
            System.out.println("[FaceRecognitionService] ArcFace 模型输入: " + inputName);

            // 预热模型
            warmup();

            // 加载已注册的人脸特征到内存缓存
            loadEmbeddingCache();

            System.out.println("[FaceRecognitionService] ArcFace 模型初始化完成 ✓");
            return true;
        } catch (Exception e) {
            System.err.println("[FaceRecognitionService] 模型加载失败: " + e.getMessage());
            e.printStackTrace();
            session = null;
            return false;
        }
    }

    /**
     * 从人脸裁剪区域提取特征向量。
     *
     * @param faceCrop BGR 格式的人脸裁剪图像
     * @return 512 维特征向量，失败返回 null
     */
    public float[] extractEmbedding(Mat faceCrop) {
        if (session == null || faceCrop == null || faceCrop.empty()) {
            return null;
        }

        try {
            // 1. 预处理：resize 到 112×112，BGR→RGB，归一化到 [-1, 1]
            Mat resized = new Mat();
            opencv_imgproc.resize(faceCrop, resized, new Size(INPUT_SIZE, INPUT_SIZE));

            float[] chwData = matToCHW(resized);
            resized.release();

            // 2. 创建 ONNX 输入 tensor — NCHW [1, 3, 112, 112]
            long[] shape = {1, 3, INPUT_SIZE, INPUT_SIZE};
            OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(chwData), shape);

            // 3. 推理
            OrtSession.Result result = session.run(Map.of(inputName, inputTensor));

            // 4. 解析输出 → 512 维特征向量
            float[] embedding = parseOutput(result);

            inputTensor.close();
            result.close();

            // 5. L2 归一化
            if (embedding != null) {
                embedding = l2Normalize(embedding);
            }

            return embedding;
        } catch (Exception e) {
            System.err.println("[FaceRecognitionService] 特征提取失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 识别人脸：将输入人脸与所有已注册的人脸进行比对。
     *
     * @param embedding 待识别的特征向量
     * @return 最匹配的人员（相似度 > 阈值），未匹配返回 null
     */
    public Person identify(float[] embedding) {
        if (embedding == null || embeddingCache.isEmpty()) {
            return null;
        }

        Person bestMatch = null;
        float bestSimilarity = -1f;

        for (Map.Entry<Long, float[]> entry : embeddingCache.entrySet()) {
            float[] storedEmbedding = entry.getValue();
            float similarity = cosineSimilarity(embedding, storedEmbedding);

            if (similarity > bestSimilarity) {
                bestSimilarity = similarity;
                Long personId = entry.getKey();
                bestMatch = repository.getPersonById(personId);
            }
        }

        if (bestMatch != null && bestSimilarity >= threshold) {
            System.out.printf("[FaceRecognitionService] 识别成功: %s (相似度=%.3f)%n",
                    bestMatch.getName(), bestSimilarity);
            return bestMatch;
        }

        System.out.printf("[FaceRecognitionService] 未匹配 (最高相似度=%.3f, 阈值=%.3f)%n",
                bestSimilarity, threshold);
        return null;
    }

    /**
     * 注册新人脸：将人脸特征向量与人员关联。
     *
     * @param personId 人员 ID
     * @param embedding 特征向量（512 维 float32）
     * @return 是否注册成功
     */
    public boolean registerFace(long personId, float[] embedding) {
        if (embedding == null || embedding.length != EMBEDDING_DIM) {
            System.err.println("[FaceRecognitionService] 特征向量维度错误: " +
                    (embedding == null ? "null" : embedding.length));
            return false;
        }

        // 序列化为 byte[]
        byte[] embeddingBytes = floatArrayToBytes(embedding);

        // 写入数据库
        boolean success = repository.updateEmbedding(personId, embeddingBytes);

        // 更新内存缓存
        if (success) {
            embeddingCache.put(personId, embedding);
            System.out.println("[FaceRecognitionService] 人脸注册成功: personId=" + personId);
        }

        return success;
    }

    /**
     * 删除人员的人脸特征。
     *
     * @param personId 人员 ID
     * @return 是否删除成功
     */
    public boolean removeFace(long personId) {
        boolean success = repository.updateEmbedding(personId, null);
        if (success) {
            embeddingCache.remove(personId);
            System.out.println("[FaceRecognitionService] 人脸特征已删除: personId=" + personId);
        }
        return success;
    }

    /**
     * 计算两个特征向量的余弦相似度。
     *
     * <p>由于 ArcFace 输出已经 L2 归一化，余弦相似度等价于点积。</p>
     *
     * @param a 特征向量 a
     * @param b 特征向量 b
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
     * @param threshold 新阈值 [0.0, 1.0]
     */
    public void setThreshold(float threshold) {
        this.threshold = Math.max(0f, Math.min(1f, threshold));
        System.out.println("[FaceRecognitionService] 阈值已更新: " + this.threshold);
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
     * 从数据库加载所有已注册的人脸特征到内存缓存。
     */
    private void loadEmbeddingCache() {
        embeddingCache.clear();
        List<Person> persons = repository.getAllPersonsWithEmbedding();
        for (Person p : persons) {
            if (p.getEmbedding() != null) {
                float[] embedding = bytesToFloatArray(p.getEmbedding());
                if (embedding != null && embedding.length == EMBEDDING_DIM) {
                    embeddingCache.put(p.getId(), embedding);
                }
            }
        }
        System.out.println("[FaceRecognitionService] 加载 " + embeddingCache.size() + " 个人脸特征");
    }

    /**
     * 刷新内存缓存（从数据库重新加载）。
     */
    public void refreshCache() {
        loadEmbeddingCache();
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
            System.err.println("[FaceRecognitionService] 释放资源失败: " + e.getMessage());
        }
        System.out.println("[FaceRecognitionService] 资源已释放");
    }

    // ========== 内部方法 ==========

    /**
     * 预热模型：用空白图跑一次推理，避免首帧卡顿。
     */
    private void warmup() {
        if (session == null) return;
        try {
            float[] dummy = new float[3 * INPUT_SIZE * INPUT_SIZE];
            long[] shape = {1, 3, INPUT_SIZE, INPUT_SIZE};
            OnnxTensor tensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(dummy), shape);
            OrtSession.Result result = session.run(Map.of(inputName, tensor));
            tensor.close();
            result.close();
            System.out.println("[FaceRecognitionService] ArcFace 模型预热完成");
        } catch (Exception e) {
            System.err.println("[FaceRecognitionService] 预热失败（不影响运行）: " + e.getMessage());
        }
    }

    /**
     * 将 BGR Mat 转换为 CHW 格式的 float 数组（RGB, 归一化到 [-1, 1]）。
     *
     * <p>ArcFace 模型期望 NCHW 输入，通道均值 [127.5, 127.5, 127.5]，
     * 标准差 [128.0, 128.0, 128.0]，即 (pixel - 127.5) / 128.0。</p>
     *
     * @param bgrMat BGR 格式的 Mat（已 resize 到 112×112）
     * @return float 数组，长度 = 3 × 112 × 112，布局为 CHW
     */
    private float[] matToCHW(Mat bgrMat) {
        Mat floatMat = new Mat();
        bgrMat.convertTo(floatMat, opencv_core.CV_32F);

        int pixelCount = INPUT_SIZE * INPUT_SIZE;
        float[] chw = new float[3 * pixelCount];

        // 直接从 Mat 读取 BGR 数据
        FloatBuffer buffer = floatMat.createBuffer();

        // BGR → RGB + 归一化到 [-1, 1]
        for (int i = 0; i < pixelCount; i++) {
            float b = buffer.get(i * 3);
            float g = buffer.get(i * 3 + 1);
            float r = buffer.get(i * 3 + 2);

            // ArcFace 归一化：(pixel - 127.5) / 128.0
            chw[i] = (r - 127.5f) / 128.0f;                     // R channel
            chw[pixelCount + i] = (g - 127.5f) / 128.0f;        // G channel
            chw[2 * pixelCount + i] = (b - 127.5f) / 128.0f;    // B channel
        }

        floatMat.release();
        return chw;
    }

    /**
     * 解析 ONNX Runtime 的输出，提取 512 维特征向量。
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
            System.err.println("[FaceRecognitionService] 输出解析失败: " + e.getMessage());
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

    /**
     * 智能解析项目文件路径（复用 FaceDetector 的逻辑）。
     */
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

        // 从 classpath 加载
        String resourcePath = "/" + relativePath.replace("\\", "/");
        try (java.io.InputStream is = FaceRecognitionService.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                File tempFile = new File(System.getProperty("java.io.tmpdir"),
                        relativePath.replace("/", "_").replace("\\", "_"));
                java.nio.file.Files.copy(is, tempFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return tempFile;
            }
        } catch (Exception e) {
            // 忽略
        }

        return direct;
    }
}
