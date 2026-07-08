# 模型文件目录

将以下模型文件下载后放入本目录：

## face_mesh.onnx（必需）

MediaPipe Face Mesh 的 ONNX 格式模型，用于 468 个面部关键点检测。

下载地址（任选其一）：

1. GitHub 社区转换版（推荐，可直接用 OpenCV DNN 加载）：
   https://github.com/hpc203/MediaPipe-opencv-dnn-cpp/releases

2. Google AI Studio 官方 TFLite（需要自行转换为 ONNX）：
   https://ai.google.dev/edge/mediapipe/solutions/vision/face_landmarker

模型参数：
- 输入：192×192 RGB 图像
- 输出：468 个 3D 关键点 (x, y, z)
- 文件大小：约 2–5 MB

## haarcascade_frontalface_default.xml（可选）

OpenCV 内置的 Haar 级联人脸检测器，用于第一步快速定位人脸区域。
如果不需要裁剪人脸区域（直接对全图推理），可以不下载。

OpenCV 源码自带，也可从以下地址下载：
https://github.com/opencv/opencv/blob/master/data/haarcascades/haarcascade_frontalface_default.xml
