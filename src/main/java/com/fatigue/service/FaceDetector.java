package com.fatigue.service;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceLandmarks.Point;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.global.opencv_dnn;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.Scalar;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.opencv.opencv_dnn.Net;
import org.bytedeco.javacpp.indexer.FloatIndexer;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 人脸检测服务 — 基于 OpenCV DNN + MediaPipe Face Mesh ONNX 模型
 *
 * <p>⚠️ 技术说明：MediaPipe 没有官方 Java/Maven 绑定，因此采用 OpenCV DNN 方案 —
 * 加载 MediaPipe 团队发布的 Face Mesh ONNX 模型，通过 javacv-platform 内置的
 * OpenCV DNN 模块进行推理。</p>
 *
 * <p>【模型文件】
 * 需要手动下载以下模型文件，放入项目根目录的 models/ 文件夹：
 * <ul>
 *   <li><b>face_detection_short_range.onnx</b> — 人脸检测（0–2米范围）
 *       <br>下载：https://storage.googleapis.com/mediapipe-models/face_detector/blaze_face_short_range/float16/1/blaze_face_short_range.tflite
 *       <br>或使用 OpenCV Haar 级联替代（已内置，无需下载）</li>
 *   <li><b>face_landmarker.onnx</b> — 468 关键点检测
 *       <br>下载：https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task
 *       <br>备选：https://github.com/hpc203/MediaPipe-opencv-dnn-cpp 项目中提供了转换好的 ONNX</li>
 * </ul>
 *
 * <p>【李】这是整个项目最核心的模块。实现步骤：
 * <ol>
 *   <li>先用 Haar 级联检测人脸矩形框（简单快速，无需额外模型）</li>
 *   <li>裁剪人脸区域，送入 Face Mesh DNN 模型推理</li>
 *   <li>解析输出的 468 个关键点坐标</li>
 * </ol>
 * </p>
 *
 * <p>【樊】在 MainController 的画面叠加层中用 {@link FaceLandmarks#getAllPoints()} 绘制关键点。</p>
 */
public class FaceDetector {

    /**
     * 模型文件路径（相对于项目根目录）。
     * TODO【李】如果模型文件放在其他位置，修改这里。
     */
    private static final String FACE_MESH_MODEL = "models/face_mesh.onnx";

    /** Face Mesh 模型的输入尺寸（MediaPipe 标准：192×192） */
    private static final int INPUT_SIZE = 192;

    /** OpenCV DNN 网络实例 */
    private Net faceMeshNet;

    /** Haar 级联人脸检测器（用于第一步：找到人脸位置） */
    // TODO【李】如需使用 Haar 级联做初步人脸检测：
    // private CascadeClassifier faceCascade;

    /** Frame ↔ Mat 转换器 */
    private final OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();

    /**
     * 初始化人脸检测和关键点模型。
     *
     * <p>TODO【李】实现要点：
     * <ol>
     *   <li>检查模型文件是否存在</li>
     *   <li>加载 ONNX 模型到 OpenCV DNN</li>
     *   <li>（可选）加载 Haar 级联做初步人脸检测</li>
     *   <li>预热模型（跑一次空推理，避免首帧延迟）</li>
     * </ol>
     */
    public void init() {
        System.out.println("[FaceDetector] 模型初始化...");

        // Step 1: 检查模型文件
        File modelFile = new File(FACE_MESH_MODEL);
        if (!modelFile.exists()) {
            System.err.println("[FaceDetector] ⚠️ 模型文件未找到: " + modelFile.getAbsolutePath());
            System.err.println("[FaceDetector] 请将 face_mesh.onnx 放入 models/ 目录");
            System.err.println("[FaceDetector] 下载地址: https://github.com/hpc203/MediaPipe-opencv-dnn-cpp/releases");
            // 不抛异常 — 允许在没有模型的情况下启动（detect 会返回 null）
            return;
        }

        // Step 2: 加载 DNN 模型
        faceMeshNet = opencv_dnn.readNetFromONNX(FACE_MESH_MODEL);
        if (faceMeshNet == null || faceMeshNet.empty()) {
            System.err.println("[FaceDetector] 模型加载失败");
            faceMeshNet = null;
            return;
        }

        // Step 3: 设置推理后端（优先使用 CUDA，不支持则回退到 CPU）
        // faceMeshNet.setPreferableBackend(opencv_dnn.DNN_BACKEND_CUDA);    // GPU
        // faceMeshNet.setPreferableTarget(opencv_dnn.DNN_TARGET_CUDA);
        faceMeshNet.setPreferableBackend(opencv_dnn.DNN_BACKEND_OPENCV);  // CPU
        faceMeshNet.setPreferableTarget(opencv_dnn.DNN_TARGET_CPU);

        // Step 4:（可选）加载 Haar 级联
        // String haarPath = "models/haarcascade_frontalface_default.xml";
        // faceCascade = new CascadeClassifier(haarPath);

        // Step 5: 预热 — 用一张空白图跑一次推理
        warmup();

        System.out.println("[FaceDetector] 模型初始化完成 ✓");
    }

    /**
     * 从帧中检测人脸并提取 468 个关键点。
     *
     * <p>TODO【李】实现要点：
     * <ol>
     *   <li>将 Frame 转为 OpenCV Mat（BGR）</li>
     *   <li>（可选）用 Haar 级联检测人脸矩形区域</li>
     *   <li>裁剪人脸区域 → resize 到 192×192 → 归一化</li>
     *   <li>blobFromImage → setInput → forward</li>
     *   <li>解析输出 tensor 为 468 个 (x, y, z) 坐标</li>
     *   <li>坐标还原到原图尺寸，构造 FaceLandmarks 返回</li>
     *   <li>无人脸时返回 null</li>
     * </ol>
     *
     * @param frame 摄像头采集的原始帧
     * @return 人脸关键点数据，未检测到人脸返回 null
     */
    public FaceLandmarks detect(Frame frame) {
        if (faceMeshNet == null) {
            return null; // 模型未加载
        }

        // Step 1: Frame → Mat
        Mat bgr = converter.convert(frame);
        if (bgr == null || bgr.empty()) {
            return null;
        }

        int imgW = bgr.cols();
        int imgH = bgr.rows();

        // Step 2:（可选）Haar 级联检测人脸位置
        // TODO【李】如果不用 Haar，可以跳过此步，直接对整张图做 face mesh
        // Rect faceRect = detectFaceROI(bgr);
        // if (faceRect == null) return null;

        // Step 3: 预处理 — resize + 归一化
        Mat input = new Mat();
        opencv_imgproc.resize(bgr, input, new Size(INPUT_SIZE, INPUT_SIZE));

        // blobFromImage 产生 NCHW [1,3,192,192]，但此模型期望 NHWC [1,192,192,3]
        // 使用自定义方法构建 NHWC 格式的 blob
        Mat blob = createBlobNHWC(input);

        // Step 4: 推理
        faceMeshNet.setInput(blob);
        Mat output = faceMeshNet.forward();

        // Step 5: 解析 468 个关键点
        // TODO【李】输出 tensor 的格式取决于具体模型：
        //   - 常见格式：[1, 468, 3] 或 [1, 1404]（468×3 展平）
        //   - 需要根据实际模型的输出来调整解析逻辑
        //
        // 以下为 [1, 468, 3] 格式的示例解析：
        List<Point> points = new ArrayList<>();
        FloatIndexer indexer = output.createIndexer(true);

        // 注意：实际的 output shape 需要通过 output.size(0), output.size(1), output.size(2) 确认
        // TODO【李】用 System.out.println 打印 output 的 shape，确认格式
        int numLandmarks = 468;
        for (int i = 0; i < numLandmarks; i++) {
            // TODO【李】根据实际输出格式调整偏移量计算
            float x = indexer.get(i * 3);      // 归一化 x (0–1)
            float y = indexer.get(i * 3 + 1);  // 归一化 y (0–1)
            float z = indexer.get(i * 3 + 2);  // 深度 z
            points.add(new Point(x, y, z));
        }
        indexer.release();

        // Step 6: 释放临时 Mat
        input.release();
        blob.release();
        output.release();

        return new FaceLandmarks(points, imgW, imgH);
    }

    /**
     * 释放模型资源。
     */
    public void release() {
        if (faceMeshNet != null) {
            faceMeshNet.close();
            faceMeshNet = null;
        }
        // if (faceCascade != null) {
        //     faceCascade.close();
        //     faceCascade = null;
        // }
        System.out.println("[FaceDetector] 资源已释放");
    }

    /**
     * 预热模型：用空白图跑一次推理，避免首帧卡顿。
     */
    private void warmup() {
        if (faceMeshNet == null) return;
        try {
            Mat dummy = new Mat(INPUT_SIZE, INPUT_SIZE, org.bytedeco.opencv.global.opencv_core.CV_8UC3);
            Mat blob = createBlobNHWC(dummy);
            faceMeshNet.setInput(blob);
            faceMeshNet.forward();
            dummy.release();
            blob.release();
            System.out.println("[FaceDetector] 模型预热完成");
        } catch (Exception e) {
            System.err.println("[FaceDetector] 预热失败（不影响运行）: " + e.getMessage());
        }
    }

    /**
     * 构建模型所需的输入 blob。
     *
     * <p>模型已预处理：在 ONNX 图中添加了 NCHW→NHWC 的 Transpose 节点，
     * 因此可以直接使用 OpenCV DNN 标准的 blobFromImage（输出 NCHW 格式）。</p>
     *
     * @param bgrMat 输入的 BGR 图像（已 resize 到 INPUT_SIZE × INPUT_SIZE）
     * @return NCHW 格式的 float32 blob，shape = [1, 3, INPUT_SIZE, INPUT_SIZE]
     */
    private Mat createBlobNHWC(Mat bgrMat) {
        return opencv_dnn.blobFromImage(
                bgrMat, 1.0 / 255.0,
                new Size(bgrMat.cols(), bgrMat.rows()),
                new Scalar(0, 0, 0, 0),
                true, false, opencv_core.CV_32F);
    }
}
