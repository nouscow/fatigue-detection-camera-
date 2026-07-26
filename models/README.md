# 模型文件目录

将以下模型文件下载后放入本目录：

## face_mesh.onnx（必需）

MediaPipe Face Mesh 的 ONNX 格式模型，用于 478 个面部关键点检测（含轮廓关键点）。

下载地址（程序会自动从 Gitee 下载，也可手动获取）：

1. Gitee 自托管仓库（推荐，256×256 版本，~4.9MB）：
   https://gitee.com/dekao_nous/team-emergency-Food/raw/main/models/face_mesh.onnx

```bash
# 在项目根目录执行
curl -L -o models/face_mesh.onnx https://gitee.com/dekao_nous/team-emergency-Food/raw/main/models/face_mesh.onnx
```

> 注意：HuggingFace 上 hayashiLin/deepfacelivemodels 的 FaceMesh.onnx 为 192×192 版本（~2.3MB），
> 与本项目要求的 256×256 不兼容，请勿使用。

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

## arcface.onnx（可选 — 人脸识别）

ArcFace ResNet100 (int8 量化) ONNX 格式模型，用于人脸特征向量提取（512 维 embedding）。

下载地址：
https://huggingface.co/garavv/arcface-onnx/resolve/main/arc.onnx

```bash
# 在项目根目录执行
wget https://huggingface.co/garavv/arcface-onnx/resolve/main/arc.onnx -O models/arcface.onnx
```

模型参数：
- 输入：**112×112** NHWC `[1, 112, 112, 3]` RGB 图像，归一化到 [-1, 1]
- 输出：512 维 L2 归一化特征向量，shape `[1, 512]`
- 文件大小：约 130 MB
- 推理引擎：**ONNX Runtime Java**
- 相似度度量：余弦相似度（L2 归一化后等价于点积）
- 默认阈值：0.6

> 注意：模型实际输入为 NHWC 格式（非 NCHW），`FaceRecognitionService.java` 已修正。
> 国内可从 hf-mirror.com 镜像下载：
> `https://hf-mirror.com/garavv/arcface-onnx/resolve/main/arc.onnx`

### 使用说明

1. 下载模型文件到 `models/arcface.onnx`
2. 启用人脸识别功能后，系统会自动加载模型
3. 在设置面板中可调整相似度阈值

## haarcascade_frontalface_default.xml（必需 — 多人脸检测）

OpenCV 内置的 Haar 级联人脸检测器，用于多人脸检测的第一步：快速定位人脸区域。

检测流程：Haar 级联定位人脸区域 → 向外扩展 30% → 缩放至 256×256 → 逐脸送入 ONNX 模型推理。

OpenCV 源码自带，也可从以下地址下载：
https://github.com/opencv/opencv/blob/master/data/haarcascades/haarcascade_frontalface_default.xml

## haarcascade_profileface.xml（可选 — 侧面人脸检测）

OpenCV 内置的 Haar 级联侧面人脸检测器，用于提升侧脸检出率。

与正脸级联并行检测，取并集后 NMS 去重。

OpenCV 源码自带，也可从以下地址下载：
https://github.com/opencv/opencv/blob/master/data/haarcascades/haarcascade_profileface.xml
