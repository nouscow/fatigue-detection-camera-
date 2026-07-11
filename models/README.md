# 模型文件目录

将以下模型文件下载后放入本目录：

## face_mesh.onnx（必需）

MediaPipe Face Mesh 的 ONNX 格式模型，用于 478 个面部关键点检测（含轮廓关键点）。

下载地址（任选其一）：

1. GitHub 社区转换版（推荐）：
   https://github.com/hpc203/MediaPipe-opencv-dnn-cpp/releases

2. Google AI Studio 官方 TFLite（需要自行转换为 ONNX）：
   https://ai.google.dev/edge/mediapipe/solutions/vision/face_landmarker

模型参数：
- 输入：**256×256** NHWC `[1, 256, 256, 3]` RGB 图像，像素值 0–1
- 输出：478 个 3D 关键点 (x, y, z)，shape 通常为 `[1, 1, 1, 1434]`（1434 = 478 × 3）
- 文件大小：约 2–5 MB
- 推理引擎：**ONNX Runtime Java**（`com.microsoft.onnxruntime:onnxruntime:1.17.0`）

### 技术方案说明

本项目使用 ONNX Runtime Java API 进行推理，原生支持 NHWC 输入布局，
无需修改模型图结构。详见 `FaceDetector.java` 中的实现。

> 历史备注：早期尝试过 OpenCV DNN 方案，但 OpenCV DNN 内部强制以 NCHW 解读所有
> tensor 数据，无法正确运行 NHWC 模型。已于 2026-07-08 切换到 ONNX Runtime。

## haarcascade_frontalface_default.xml（必需 — 多人脸检测）

OpenCV 内置的 Haar 级联人脸检测器，用于多人脸检测的第一步：快速定位人脸区域。

检测流程：Haar 级联定位人脸区域 → 向外扩展 30% → 缩放至 256×256 → 逐脸送入 ONNX 模型推理。

OpenCV 源码自带，也可从以下地址下载：
https://github.com/opencv/opencv/blob/master/data/haarcascades/haarcascade_frontalface_default.xml
