package com.fatigue.service.detection;

import com.fatigue.model.FaceLandmarks;
import org.bytedeco.opencv.opencv_core.Mat;

import java.util.List;

/**
 * 人脸检测模型接口 — 可插拔的检测引擎抽象。
 *
 * <p>
 * 新增检测模型（如 YOLO-Face、RetinaFace）只需实现此接口并注册， FaceDetectorService（协调器）无需任何修改。
 * </p>
 *
 * <p>
 * 实现类职责：
 * <ul>
 * <li>load(): 加载模型文件（ONNX/TFLite/自定义格式）</li>
 * <li>detectRegions(): 在灰度图上检测人脸区域（返回矩形列表）</li>
 * <li>inferLandmarks(): 对裁剪后的 BGR 人脸区域做关键点推理</li>
 * <li>release(): 释放原生资源</li>
 * </ul>
 * </p>
 *
 * <p>
 * OCP 保证：换用 YOLO-Face → 创建 YoloFaceModel implements FaceDetectionModel，
 * MainController / FaceDetectorService 无需任何修改。
 * </p>
 */
public interface FaceDetectionModel {

    /**
     * 加载模型。
     *
     * @return 是否加载成功
     */
    boolean load();

    /**
     * 在灰度图上检测所有人脸区域。
     *
     * @param gray
     *            灰度图
     * @return 人脸矩形列表 [x, y, w, h]
     */
    List<int[]> detectRegions(Mat gray);

    /**
     * 对裁剪后的 BGR 人脸区域做关键点推理。
     *
     * @param faceBgr
     *            人脸 BGR 裁剪图（已 resize 到模型输入尺寸）
     * @param origX
     *            裁剪区域在原图的 X 偏移
     * @param origY
     *            裁剪区域在原图的 Y 偏移
     * @param cropW
     *            裁剪区域宽度
     * @param cropH
     *            裁剪区域高度
     * @param imgW
     *            原图宽度
     * @param imgH
     *            原图高度
     * @return 归一化关键点列表，推理失败返回空列表
     */
    List<FaceLandmarks.Point> inferLandmarks(Mat faceBgr, int origX, int origY, int cropW, int cropH, int imgW,
            int imgH);

    /**
     * 释放模型资源。
     */
    void release();

    /**
     * 模型名称（用于日志和 UI 显示）。
     */
    String getName();

    /**
     * 模型输入尺寸。
     */
    int getInputSize();

    /**
     * 是否支持独立区域检测（detectRegions 返回有效结果）。
     *
     * <p>
     * 默认返回 false（如 MediaPipeFaceMesh 仅做关键点推理，区域检测依赖 Haar 级联）。
     * SCRFD 等端到端检测器覆写为 true，此时协调器跳过 Haar 级联。
     * </p>
     */
    default boolean supportsRegionDetection() {
        return false;
    }
}
