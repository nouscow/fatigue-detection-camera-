package com.fatigue.service.detection;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.util.FileResolver;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Scalar;
import org.bytedeco.opencv.opencv_core.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.*;

/**
 * SCRFD 人脸检测模型 — 基于 ONNX Runtime 的高效人脸检测器。
 *
 * <p>
 * SCRFD (Sample and Computation Redistribution for Efficient Face Detection)
 * 在 WIDER FACE 上 Easy/Medium/Hard 分别达到 95.2/93.7/82.1，
 * 远超 Haar 级联，且推理速度适合 CPU 部署。
 * </p>
 *
 * <p>
 * 实现 {@link FaceDetectionModel} 接口，遵循 OCP 原则，
 * 可通过 {@code FaceDetectorService} 构造函数注入替换 Haar 级联。
 * </p>
 *
 * <p>
 * 使用方式：
 * <ol>
 * <li>下载 SCRFD ONNX 模型到 models/ 目录</li>
 * <li>构造 SCRFDModel 实例并调用 load()</li>
 * <li>注入到 FaceDetectorService 或直接在 DetectionPipeline 中使用</li>
 * </ol>
 * </p>
 */
public class SCRFDModel implements FaceDetectionModel {

    private static final Logger logger = LoggerFactory.getLogger(SCRFDModel.class);

    /** SCRFD ONNX 模型文件路径 */
    private static final String MODEL_PATH = "models/scrfd_500m.onnx";

    /** 模型输入尺寸 */
    private static final int INPUT_SIZE = 640;

    /** 置信度阈值 */
    private static final float CONF_THRESHOLD = 0.6f;

    /** NMS IoU 阈值 */
    private static final float NMS_IOU_THRESHOLD = 0.4f;

    /** SCRFD 锚点步长（三个特征层级） */
    private static final int[] STRIDES = {8, 16, 32};

    /** ONNX Runtime */
    private OrtEnvironment ortEnv;
    private OrtSession session;
    private String inputName;
    private List<String> outputNames;

    @Override
    public String getName() {
        return "SCRFD 500M";
    }

    @Override
    public int getInputSize() {
        return INPUT_SIZE;
    }

    @Override
    public boolean supportsRegionDetection() {
        return true;
    }

    /**
     * 加载 SCRFD ONNX 模型。
     */
    @Override
    public boolean load() {
        File modelFile = FileResolver.resolve(MODEL_PATH);
        if (!modelFile.exists()) {
            logger.error("SCRFD 模型文件未找到: {}", modelFile.getAbsolutePath());
            logger.error("请下载 scrfd_500m.onnx 到 models/ 目录");
            logger.error("下载地址: https://github.com/deepinsight/insightface/releases");
            return false;
        }

        try {
            ortEnv = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            opts.setIntraOpNumThreads(Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
            session = ortEnv.createSession(modelFile.getAbsolutePath(), opts);

            inputName = session.getInputNames().iterator().next();
            outputNames = new ArrayList<>(session.getOutputNames());

            logger.info("SCRFD 模型加载完成: input={}, outputs={}", inputName, outputNames);

            warmup();
            return true;
        } catch (Exception e) {
            logger.error("SCRFD 模型加载失败", e);
            session = null;
            return false;
        }
    }

    /**
     * 检测灰度图中所有人脸区域。
     *
     * @param gray 灰度图
     * @return 人脸矩形列表 [x, y, w, h]（像素坐标）
     */
    @Override
    public List<int[]> detectRegions(Mat gray) {
        if (session == null || gray == null || gray.empty()) {
            return new ArrayList<>();
        }

        int origH = gray.rows();
        int origW = gray.cols();

        try {
            // 1. 预处理：BGR 三通道（灰度→三通道复制），letterbox resize 到 640x640
            Mat bgr = new Mat();
            if (gray.channels() == 1) {
                org.bytedeco.opencv.global.opencv_imgproc.cvtColor(gray, bgr,
                        org.bytedeco.opencv.global.opencv_imgproc.COLOR_GRAY2BGR);
            } else {
                bgr = gray;
            }

            // Letterbox resize（保持宽高比，空白区域填灰）
            float scale = Math.min((float) INPUT_SIZE / origW, (float) INPUT_SIZE / origH);
            int newW = Math.round(origW * scale);
            int newH = Math.round(origH * scale);
            Mat resized = new Mat();
            opencv_imgproc.resize(bgr, resized, new Size(newW, newH));

            Mat padded = new Mat();
            int padW = INPUT_SIZE - newW;
            int padH = INPUT_SIZE - newH;
            opencv_core.copyMakeBorder(resized, padded, 0, padH, 0, padW,
                    opencv_core.BORDER_CONSTANT, new Scalar(114, 114, 114, 0));
            resized.release();
            if (bgr != gray) {
                bgr.release();
            }

            // 2. 转换为 float tensor（NCHW, 归一化到 [0,1]）
            float[] inputData = matToNCHW(padded);
            padded.release();

            long[] shape = {1, 3, INPUT_SIZE, INPUT_SIZE};
            OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(inputData), shape);
            OrtSession.Result result = null;
            try {
                result = session.run(Map.of(inputName, inputTensor));
            } finally {
                inputTensor.close();
            }

            if (result == null) {
                return new ArrayList<>();
            }

            // 3. 后处理：解析输出 → anchor decode + NMS
            List<float[]> candidates = decodeOutputs(result, scale, origW, origH);
            result.close();

            // 4. NMS 去重
            List<int[]> faces = nms(candidates);

            // 5. 过滤明显过小的误检框（SCRFD 500M 会产生大量 6-10px 垃圾框）
            List<int[]> filtered = new ArrayList<>();
            final int MIN_FACE_SIZE = 30;
            for (int[] box : faces) {
                int w = box[2] - box[0];
                int h = box[3] - box[1];
                if (w >= MIN_FACE_SIZE && h >= MIN_FACE_SIZE) {
                    filtered.add(box);
                } else {
                    logger.debug("SCRFD 过滤过小检测框: {}x{}", w, h);
                }
            }

            logger.debug("SCRFD 检测到 {} 张人脸（过滤前 {} 张）", filtered.size(), faces.size());
            return filtered;

        } catch (Exception e) {
            logger.error("SCRFD 检测失败", e);
            return new ArrayList<>();
        }
    }

    /**
     * 关键点推理 — SCRFD 本身输出 5 个人脸关键点（双眼、鼻尖、嘴角），
     * 但精细关键点仍由 MediaPipe Face Mesh 提取，此方法返回 SCRFD 的 5 点。
     */
    @Override
    public List<Point> inferLandmarks(Mat faceBgr, int origX, int origY, int cropW, int cropH,
            int imgW, int imgH) {
        // SCRFD 的 5 点关键点在 detectRegions 阶段已随检测一起输出
        // 精细关键点推理仍由 MediaPipeFaceMeshModel 完成
        // 此处返回空列表，由协调器调用 MediaPipeFaceMeshModel
        return new ArrayList<>();
    }

    @Override
    public void release() {
        try {
            if (session != null) {
                session.close();
                session = null;
            }
            ortEnv = null;
        } catch (Exception e) {
            logger.error("释放 SCRFD 资源失败", e);
        }
    }

    // ========== 内部方法 ==========

    /**
     * 将 BGR Mat 转换为 NCHW float 数组（归一化到 [0, 1]）。
     */
    private float[] matToNCHW(Mat bgrMat) {
        Mat floatMat = new Mat();
        bgrMat.convertTo(floatMat, opencv_core.CV_32F);

        try {
            int pixelCount = INPUT_SIZE * INPUT_SIZE;
            float[] nchw = new float[3 * pixelCount];
            FloatBuffer buffer = floatMat.createBuffer();

            // BGR → RGB, HWC → NCHW, 归一化到 [0, 1]
            for (int i = 0; i < pixelCount; i++) {
                float b = buffer.get(i * 3) / 255.0f;
                float g = buffer.get(i * 3 + 1) / 255.0f;
                float r = buffer.get(i * 3 + 2) / 255.0f;

                nchw[i] = r;                        // R channel
                nchw[pixelCount + i] = g;           // G channel
                nchw[2 * pixelCount + i] = b;       // B channel
            }

            return nchw;
        } finally {
            floatMat.release();
        }
    }

    /**
     * 解析模型输出，执行 anchor decode。
     *
     * <p>
     * 适配 yakhyo / InsightFace 风格的 SCRFD_500m ONNX：输出为扁平 2D 张量，
     * 每个 stride 提供 cls（通道=1，已 Sigmoid 的置信度）、reg（通道=4，距离回归）、
     * kps（通道=10，5 点关键点）；输出名称是数字节点名，无法靠名称匹配，
     * 因此按<b>通道数</b>分类。每个特征点位置有 2 个锚点（N = feat² × 2）。
     * </p>
     *
     * @param result ONNX 推理结果
     * @param scale  letterbox 缩放比
     * @param origW  原图宽度
     * @param origH  原图高度
     * @return 候选框列表，每个元素 [x, y, w, h, score]（原图像素坐标）
     */
    private List<float[]> decodeOutputs(OrtSession.Result result, float scale, int origW, int origH) {
        List<float[]> candidates = new ArrayList<>();

        // 按通道数(C = 最后一维)分类输出：1→score, 4→bbox, 10→kps
        // 用 N(行数) 作为 key，使 score 与 bbox 按锚点总数配对，与输出顺序解耦
        Map<Integer, float[][]> scoreByN = new LinkedHashMap<>();
        Map<Integer, float[][]> bboxByN = new LinkedHashMap<>();
        try {
            for (var entry : result) {
                Object value = entry.getValue().getValue();
                long[] dims = ((ai.onnxruntime.TensorInfo) entry.getValue().getInfo()).getShape();
                float[][] flat = to2D(value, dims);
                if (flat == null || flat.length == 0) {
                    continue;
                }
                int channels = (int) dims[dims.length - 1];
                switch (channels) {
                    case 1:
                        scoreByN.put(flat.length, flat);
                        break;
                    case 4:
                        bboxByN.put(flat.length, flat);
                        break;
                    case 10:
                        // 5 点关键点（双眼/鼻尖/嘴角）。本系统精细关键点由 MediaPipe 提供，
                        // SCRFD 的 kps 此处不用于 EAR，仅记录以便将来扩展。
                        break;
                    default:
                        logger.debug("忽略未知通道数的输出: C={}", channels);
                }
            }
        } catch (Exception e) {
            logger.error("输出解析失败", e);
            return candidates;
        }

        // 对每个 stride 解码：用 N 定位对应 score / bbox
        for (Map.Entry<Integer, float[][]> e : scoreByN.entrySet()) {
            int n = e.getKey();
            float[][] scores = e.getValue();
            float[][] bboxes = bboxByN.get(n);
            if (bboxes == null) {
                continue;
            }

            int stride = strideForAnchorCount(n);
            if (stride <= 0) {
                logger.warn("无法由锚点总数 {} 推断 stride，跳过该层级", n);
                continue;
            }

            int feat = INPUT_SIZE / stride;            // 特征图边长
            int anchorsPerLoc = n / (feat * feat);    // 每位置锚点数（本模型 = 2）
            if (anchorsPerLoc < 1) {
                anchorsPerLoc = 1;
            }

            for (int h = 0; h < feat; h++) {
                for (int w = 0; w < feat; w++) {
                    for (int a = 0; a < anchorsPerLoc; a++) {
                        int idx = (h * feat + w) * anchorsPerLoc + a;
                        if (idx >= scores.length || idx >= bboxes.length) {
                            break;
                        }
                        float score = scores[idx][0];
                        if (score < CONF_THRESHOLD) {
                            continue;
                        }

                        float[] bbox = bboxes[idx];
                        if (bbox.length < 4) {
                            continue;
                        }
                        float l = bbox[0], t = bbox[1], r = bbox[2], b = bbox[3];

                        // 锚点中心（letterbox 左上对齐，无偏移）
                        float cx = (w + 0.5f) * stride;
                        float cy = (h + 0.5f) * stride;

                        // 距离解码（SCRFD/RetinaFace 风格：直接距离，单位已是输入像素）
                        float x1 = (cx - l) / scale;
                        float y1 = (cy - t) / scale;
                        float x2 = (cx + r) / scale;
                        float y2 = (cy + b) / scale;

                        // 裁剪到原图范围
                        x1 = Math.max(0, Math.min(x1, origW - 1));
                        y1 = Math.max(0, Math.min(y1, origH - 1));
                        x2 = Math.max(0, Math.min(x2, origW - 1));
                        y2 = Math.max(0, Math.min(y2, origH - 1));

                        float bw = x2 - x1;
                        float bh = y2 - y1;
                        if (bw > 0 && bh > 0) {
                            candidates.add(new float[]{x1, y1, bw, bh, score});
                        }
                    }
                }
            }
        }

        return candidates;
    }

    /**
     * 将 ONNX 输出值统一转换为 2D 张量 [N][C]。
     *
     * <p>
     * 兼容多种布局：
     * <ul>
     * <li>2D [N, C] — 本模型（yakhyo/InsightFace SCRFD_500m）实际形态，直接返回</li>
     * <li>3D [1, N, C] — 取第 0 维展平</li>
     * <li>4D [1, C, H, W] — 转置为 [H×W, C]（N = H×W）</li>
     * </ul>
     * </p>
     */
    private float[][] to2D(Object value, long[] dims) {
        if (value instanceof float[][]) {
            return (float[][]) value;
        }
        if (value instanceof float[][][]) {
            float[][][] a = (float[][][]) value;
            return a.length > 0 ? a[0] : new float[0][0];
        }
        if (value instanceof float[][][][]) {
            // [1, C, H, W] → [H*W, C]
            float[][][][] a = (float[][][][]) value;
            if (dims.length != 4) {
                return new float[0][0];
            }
            int c = (int) dims[1];
            int h = (int) dims[2];
            int w = (int) dims[3];
            int n = h * w;
            float[][] out = new float[n][c];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    for (int k = 0; k < c; k++) {
                        out[y * w + x][k] = a[0][k][y][x];
                    }
                }
            }
            return out;
        }
        return null;
    }

    /**
     * 由锚点总数 N 反推 stride。
     *
     * <p>
     * N = (INPUT_SIZE / stride)² × 每位置锚点数（1 或 2）。
     * 模型固定为 2 锚点/位置，故 N 必为 feat² 或 feat²×2。
     * </p>
     */
    private int strideForAnchorCount(int n) {
        for (int stride : STRIDES) {
            int feat = INPUT_SIZE / stride;
            int base = feat * feat;
            if (n == base || n == base * 2 || n == base * 3) {
                return stride;
            }
        }
        return 0;
    }

    /**
     * 非极大值抑制（NMS）去重。
     *
     * @param candidates 候选框 [x, y, w, h, score]
     * @return 去重后的人脸矩形 [x, y, w, h]
     */
    private List<int[]> nms(List<float[]> candidates) {
        if (candidates.isEmpty()) {
            return new ArrayList<>();
        }

        // 按分数降序排序
        candidates.sort((a, b) -> Float.compare(b[4], a[4]));

        boolean[] suppressed = new boolean[candidates.size()];
        List<int[]> result = new ArrayList<>();

        for (int i = 0; i < candidates.size(); i++) {
            if (suppressed[i]) continue;

            float[] a = candidates.get(i);
            result.add(new int[]{
                    Math.round(a[0]), Math.round(a[1]),
                    Math.round(a[2]), Math.round(a[3])
            });

            for (int j = i + 1; j < candidates.size(); j++) {
                if (suppressed[j]) continue;
                float[] b = candidates.get(j);
                if (computeIoU(a, b) > NMS_IOU_THRESHOLD) {
                    suppressed[j] = true;
                }
            }
        }

        return result;
    }

    /**
     * 计算两个框的 IoU。
     *
     * @param a [x, y, w, h, score]
     * @param b [x, y, w, h, score]
     */
    private float computeIoU(float[] a, float[] b) {
        float ax1 = a[0], ay1 = a[1], ax2 = a[0] + a[2], ay2 = a[1] + a[3];
        float bx1 = b[0], by1 = b[1], bx2 = b[0] + b[2], by2 = b[1] + b[3];

        float interX1 = Math.max(ax1, bx1);
        float interY1 = Math.max(ay1, by1);
        float interX2 = Math.min(ax2, bx2);
        float interY2 = Math.min(ay2, by2);

        float interArea = Math.max(0, interX2 - interX1) * Math.max(0, interY2 - interY1);
        float areaA = a[2] * a[3];
        float areaB = b[2] * b[3];
        float union = areaA + areaB - interArea;

        return union > 0 ? interArea / union : 0;
    }

    /**
     * 预热模型。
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
            logger.info("SCRFD 模型预热完成");
        } catch (Exception e) {
            logger.debug("SCRFD 预热失败（不影响运行）: {}", e.getMessage());
        }
    }
}
