package com.fatigue.service.detection;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks.Point;
import com.fatigue.util.FileResolver;
import com.fatigue.util.LandmarkValidator;
import org.bytedeco.opencv.opencv_core.Mat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * MediaPipe Face Mesh ONNX 模型实现。
 *
 * <p>
 * 使用 ONNX Runtime Java API 加载 MediaPipe Face Mesh 的 ONNX 模型， 原生支持 NHWC
 * 输入布局，提取面部 478 个关键点。
 * </p>
 *
 * <p>
 * 从 FaceDetectorService 中提取，职责单一：模型加载 + 推理。
 * </p>
 */
public class MediaPipeFaceMeshModel implements FaceDetectionModel {

    private static final Logger logger = LoggerFactory.getLogger(MediaPipeFaceMeshModel.class);

    /** 模型文件路径 */
    private static final String MODEL_PATH = "models/face_mesh.onnx";

    /** 输入尺寸：256×256 */
    private static final int INPUT_SIZE = 256;

    private OrtEnvironment ortEnv;
    private OrtSession session;
    private String inputName;

    @Override
    public String getName() {
        return "MediaPipe FaceMesh";
    }

    @Override
    public int getInputSize() {
        return INPUT_SIZE;
    }

    @Override
    public boolean load() {
        String configPath = AppConfig.getInstance().getModelPath();
        File modelFile = FileResolver.resolve(configPath);
        if (!modelFile.exists()) {
            // 回退到默认路径（防止用户 config.json 中误配了 SCRFD 路径）
            modelFile = FileResolver.resolve(MODEL_PATH);
            if (!modelFile.exists()) {
                logger.error("模型文件未找到: {}", modelFile.getAbsolutePath());
                return false;
            }
            logger.warn("配置路径 {} 不存在，回退到默认路径 {}", configPath, MODEL_PATH);
        }

        try {
            ortEnv = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            opts.setIntraOpNumThreads(Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
            session = ortEnv.createSession(modelFile.getAbsolutePath(), opts);
            inputName = session.getInputNames().iterator().next();
            warmup();
            logger.info("模型初始化完成");
            return true;
        } catch (Exception e) {
            logger.error("模型加载失败", e);
            session = null;
            ortEnv = null;
            return false;
        }
    }

    @Override
    public List<int[]> detectRegions(Mat gray) {
        // FaceMesh 模型不做区域检测，区域检测由 Haar 级联完成
        // 此方法留空（由 FaceDetectorService 中的 CascadeClassifier 处理）
        return new ArrayList<>();
    }

    @Override
    public List<Point> inferLandmarks(Mat faceBgr, int origX, int origY, int cropW, int cropH, int imgW, int imgH) {
        if (session == null)
            return new ArrayList<>();

        try {
            // resize 到模型输入尺寸
            Mat resized = new Mat();
            org.bytedeco.opencv.global.opencv_imgproc.resize(faceBgr, resized,
                    new org.bytedeco.opencv.opencv_core.Size(INPUT_SIZE, INPUT_SIZE));

            float[] nhwcData = matToNHWC(resized);
            resized.release();

            long[] shape = {1, INPUT_SIZE, INPUT_SIZE, 3};
            OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(nhwcData), shape);
            OrtSession.Result result = session.run(Map.of(inputName, inputTensor));
            List<Point> rawPoints = parseOutput(result);
            inputTensor.close();
            result.close();

            if (rawPoints.isEmpty() || !LandmarkValidator.hasFace(rawPoints)) {
                if (!rawPoints.isEmpty()) {
                    double[] spread = com.fatigue.util.LandmarkValidator.computeFaceSpread(rawPoints);
                    logger.info("[诊断] hasFace 拒绝: 点数={}, spreadX={}, spreadY={}",
                            rawPoints.size(),
                            String.format("%.4f", spread[0]),
                            String.format("%.4f", spread[1]));
                }
                return new ArrayList<>();
            }

            // 映射回原图坐标
            List<Point> mapped = new ArrayList<>();
            for (Point p : rawPoints) {
                double mappedX = (origX + p.x() * cropW) / imgW;
                double mappedY = (origY + p.y() * cropH) / imgH;
                mapped.add(new Point(mappedX, mappedY, p.z()));
            }
            return mapped;
        } catch (Exception e) {
            logger.error("推理失败", e);
            return new ArrayList<>();
        }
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
            logger.error("释放资源失败", e);
        }
        logger.info("资源已释放");
    }

    // ========== 内部方法 ==========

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
        } catch (Exception e) {
            logger.error("预热失败（不影响运行）", e);
        }
    }

    private float[] matToNHWC(Mat bgrMat) {
        Mat floatMat = new Mat();
        bgrMat.convertTo(floatMat, org.bytedeco.opencv.global.opencv_core.CV_32F);

        FloatBuffer buffer = floatMat.createBuffer();
        int pixelCount = INPUT_SIZE * INPUT_SIZE;
        float[] nhwc = new float[pixelCount * 3];

        for (int i = 0; i < pixelCount; i++) {
            nhwc[i * 3] = buffer.get(i * 3 + 2) / 255.0f;
            nhwc[i * 3 + 1] = buffer.get(i * 3 + 1) / 255.0f;
            nhwc[i * 3 + 2] = buffer.get(i * 3) / 255.0f;
        }

        floatMat.release();
        return nhwc;
    }

    private List<Point> parseOutput(OrtSession.Result result) {
        List<Point> points = new ArrayList<>();
        try {
            for (var entry : result) {
                var value = entry.getValue();
                if (!(value instanceof OnnxTensor tensor))
                    continue;
                long[] tensorShape = tensor.getInfo().getShape();

                long totalElements = 1;
                for (long dim : tensorShape)
                    totalElements *= dim;

                if (totalElements >= 478 * 3) {
                    float[] data = new float[(int) totalElements];
                    Object rawValue = tensor.getValue();
                    flattenFloatArray(rawValue, data);

                    int numLandmarks = (int) (totalElements / 3);
                    for (int i = 0; i < numLandmarks; i++) {
                        float x = data[i * 3] / INPUT_SIZE;
                        float y = data[i * 3 + 1] / INPUT_SIZE;
                        float z = data[i * 3 + 2];
                        points.add(new Point(x, y, z));
                    }
                    break;
                }
            }
        } catch (Exception e) {
            logger.error("输出解析失败", e);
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
}
