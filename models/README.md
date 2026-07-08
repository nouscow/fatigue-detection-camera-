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
- 输入：**256×256** RGB 图像（注意：非 192×192）
- 输出：468 个 3D 关键点 (x, y, z)
- 文件大小：约 2–5 MB

### ⚠️ NCHW / NHWC 兼容性警告

从 TensorFlow 导出的 face_mesh.onnx 内部期望 **NHWC** `[1, 256, 256, 3]` 数据布局，
但 OpenCV DNN 的 `blobFromImage()` 始终产出 **NCHW** `[1, 3, H, W]` 格式，
且 OpenCV DNN 读取 blob 时**强制按 NCHW 解读**，无法更改。

**解决方案**（按优先级排序）：

1. **修改 ONNX 图**：用 Python `onnx` 库修改模型输入 shape 为 `[1, 3, 256, 256]`，
   并将第一个 Transpose 节点的 `perm` 从 `[0,3,1,2]` 改为 `[0,2,3,1]`（NCHW→NHWC），
   使模型接受 NCHW 输入。注意：不能新增节点，只能修改现有节点属性。
2. **寻找 NCHW 兼容模型**：社区可能已有转换好的 NCHW 版本。
3. **换用 ONNX Runtime Java**：引入 `com.microsoft.onnxruntime:onnxruntime` 依赖，
   它原生支持 NHWC 输入布局。

当前状态：模型已下载，但存在此兼容性问题，正在修复中。详见 CHANGELOG.md。

## haarcascade_frontalface_default.xml（可选）

OpenCV 内置的 Haar 级联人脸检测器，用于第一步快速定位人脸区域。
如果不需要裁剪人脸区域（直接对全图推理），可以不下载。

OpenCV 源码自带，也可从以下地址下载：
https://github.com/opencv/opencv/blob/master/data/haarcascades/haarcascade_frontalface_default.xml
