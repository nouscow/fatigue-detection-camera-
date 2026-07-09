# 团队协作日志（CHANGELOG）

> 本文件记录项目的重要变更、团队决策和技术踩坑，供三人协作时参考。
> 每次提交代码前请在此追加一条记录。

---

## 2026-07-09 · 边界情况处理（人脸丢失 / 光线异常 / 摄像头故障）

**参与人**：coder 李（QoderWork 辅助）

### 功能实现：边界情况处理

**需求**：处理人脸丢失、画面无人、光线变化等异常场景，提升系统鲁棒性。

**实现方案**：

| 文件 | 变更 |
|------|------|
| FaceDetector.java | 新增 `hasFace()` 静态方法：检查关键点空间分布（spreadX/spreadY > 0.05）和鼻尖位置合理性，过滤无效检测结果 |
| MainController.java | 新增 `estimateBrightness()` 方法：采样帧中间行像素估算环境亮度，极端亮度（< 30 或 > 220）时显示橙色警告；新增人脸丢失计数器和超时机制（默认 180 帧 ≈ 12 秒），超时后重置疲劳状态；UI 状态提示：光线异常（橙色）→ 人脸丢失进度（灰色）→ 正常疲劳状态 |
| FatigueJudge.java | 新增 `reset(String reason)` 带日志重置方法；新增 `onNoFaceDetected()` 方法：向滑窗注入"未闭眼"帧，渐进降低疲劳指数 |
| CameraService.java | 新增连续抓取失败计数器和自动重启机制（连续 30 次失败后尝试重启 grabber）；`captureLoop()` 增加失败追踪和恢复逻辑 |
| AppConfig.java | 新增 `getFaceLostTimeout()` 配置项（默认 180 帧） |
| config.properties | 新增 `face.lost.timeout=180` 参数 |

### 技术细节

1. **人脸有效性验证**：`FaceDetector.hasFace()` 通过关键点空间分布范围和鼻尖位置判断检测结果是否有效，避免模型在无人脸时输出随机坐标导致误判。
2. **渐进式疲劳衰减**：人脸丢失后不立即清零疲劳指数，而是通过 `onNoFaceDetected()` 逐帧注入"未闭眼"数据，使疲劳指数自然下降，避免状态跳变。
3. **摄像头自动恢复**：连续 30 次 grab 失败后自动关闭并重启 grabber，应对摄像头临时断开或占用。
4. **亮度估算**：采样帧中间行 200 个像素点计算平均亮度，低于 30（过暗）或高于 220（过曝）时提示用户调整光线。

### 验证结果

```
mvn compile             → 11 source files, 0 errors
mvn javafx:run          → BUILD SUCCESS
```

---

## 2026-07-08 · ONNX Runtime 迁移 & 摄像头显示修复

**参与人**：coder 李、designer 樊（QoderWork 辅助）

### P0 问题修复：ONNX 模型加载失败

**问题**：OpenCV DNN 无法加载 face_mesh.onnx 模型，因为模型期望 NHWC `[1,256,256,3]` 输入，而 OpenCV DNN 强制以 NCHW 解读所有 tensor。

**解决方案**：从 OpenCV DNN 迁移到 ONNX Runtime Java API。

| 文件 | 变更 |
|------|------|
| pom.xml | 新增 `com.microsoft.onnxruntime:onnxruntime:1.17.0` 依赖 |
| FaceDetector.java | 完全重写：`Net faceMeshNet` → `OrtEnvironment` + `OrtSession`；`init()` 创建 OrtSession；`detect()` 使用 `OnnxTensor.createTensor()` 构建 NHWC 输入；新增 `matToNHWC()` 方法完成 BGR→RGB 转换 + /255.0 归一化；新增 `flattenFloatArray()` / `flattenRecursive()` 处理 4D 输出数组 |
| models/face_mesh.onnx | 恢复为原始 NHWC 输入状态（perm=[0,3,1,2]） |
| models/README.md | 更新推理引擎说明 |

### P0 问题修复：摄像头黑屏

**问题**：点击"开始监测"按钮后摄像头画面不显示（黑屏）。

**根因**：
1. `MainController.onToggleMonitor()` 方法体被注释掉，按钮点击无效果
2. `CameraService.captureLoop()` 中 `grabber.grab()` 复用底层 buffer，导致帧数据被覆盖

**修复**：

| 文件 | 变更 |
|------|------|
| MainController.java | 取消注释 `onToggleMonitor()` 方法体，恢复摄像头启停逻辑 |
| CameraService.java | `callback.onFrame(frame)` → `callback.onFrame(frame.clone())`，防止 buffer 复用导致黑帧 |

### P1 问题修复：OnnxTensor 输出解析 ClassCastException

**问题**：`tensor.getValue()` 返回 `float[][][][]`（4D 数组，对应 shape [1,1,1,1434]），代码错误地强制转换为 `FloatBuffer`。

**修复**：在 `FaceDetector.parseOutput()` 中新增 `flattenFloatArray()` 方法，递归展平任意维度的 float 数组为 1D `float[]`，同时兼容 `FloatBuffer` 返回。

### 验证结果

```
mvn compile             → 11 source files, 0 errors
mvn javafx:run          → BUILD SUCCESS
摄像头启动              → 正常显示画面
人脸检测                → 每帧解析 478 个关键点，无错误
应用关闭                → 资源正确释放
```

---

## 2026-07-08 · ONNX 模型调试 & NCHW/NHWC 兼容性问题

**参与人**：coder 李（QoderWork 辅助调试）

### 问题发现

**ONNX 模型已成功下载到 models/ 目录**，但 OpenCV DNN 加载时报错：

```
[ERROR] DNN/ONNX: ERROR during processing node with 1 inputs and 1 outputs:
[Transpose]:(onnx_node_output_0!input_nhwc) from domain='ai.onnx'
> error: (-215:Assertion failed) inputs.size() > 0 in function 'cv::dnn::PermuteLayerImpl::getMemoryShapes'
```

### 根因分析

1. **模型输入格式不匹配**：face_mesh.onnx 从 TensorFlow 导出，内部期望 NHWC `[1, 256, 256, 3]` 输入布局。但 OpenCV DNN 的 `blobFromImage()` 始终产出 NCHW `[1, 3, H, W]` 格式，且 OpenCV DNN 读取 blob 时**强制按 NCHW 解读**，无法更改。

2. **模型实际输入尺寸**：256×256（非最初文档中写的 192×192），代码中 `INPUT_SIZE` 常量需更新。

3. **ONNX 图修改尝试**：尝试用 Python `onnx` 库修改模型图 —— 将原输入重命名为 `input_nhwc`，插入新的 Transpose 节点（NCHW→NHWC, perm=[0,2,3,1]）。但 OpenCV DNN 的 ONNX 解析器无法正确连接新节点的输入，导致 `inputs.size() > 0` 断言失败。

### 技术踩坑记录

- OpenCV DNN 的 `readNetFromONNX()` 不支持任意 ONNX 图操作，对 Transpose 节点的输入解析有限制
- `onnx` Python 库修改图结构后，需要确保 graph.input 的 ValueInfoProto 与新节点正确关联
- JavaCV `Mat.createIndexer(true)` 的 `true` 参数表示 `physicalSize`，可用于多维索引

### 当前阻塞项（P0）

| 问题 | 说明 |
|------|------|
| ONNX 模型加载失败 | 需要修复模型图修改方案，或寻找兼容的 NCHW 模型，或换用 ONNX Runtime Java |

### 可选解决方案

1. **方案一**：修复 ONNX 图修改 — 不新增节点，而是直接修改现有第一个 Transpose 的 perm 属性和输入 shape
2. **方案二**：寻找社区已转换好的 NCHW 兼容 face_mesh.onnx
3. **方案三**：引入 ONNX Runtime Java 替代 OpenCV DNN（需额外 Maven 依赖）
4. **方案四**：改用 OpenCV Haar 级联做 68 关键点检测（放弃 468 点 Face Mesh）

### 代码变更

| 文件 | 变更 |
|------|------|
| FaceDetector.java | `createBlobNHWC()` 简化为标准 `blobFromImage()` 调用；移除未使用的 `UByteIndexer` 导入 |
| models/face_mesh.onnx | 被 Python 脚本修改过（当前状态：不可用，需恢复或重新下载） |

---

## 2026-07-08 · Launcher 修复与应用启动验证

**参与人**：designer 樊（QoderWork 辅助）

### 完成事项

- **创建 Launcher.java**：解决 JavaFX 11+ 模块系统"missing runtime components"错误。App.java 继承 Application 且有 main 方法时，JVM 会检查模块配置。Launcher.java 不继承 Application，作为入口转发调用，绕过此限制。pom.xml 中 javafx-maven-plugin 和 shade-plugin 的 mainClass 均已更新为 `com.fatigue.Launcher`。
- **添加应用图标**：将 icon.png 放入 `src/main/resources/images/`，App.java 中设置 `primaryStage.getIcons()`，标题栏和任务栏显示图标。
- **启动验证**：`mvn javafx:run` → BUILD SUCCESS，应用正常启动、显示窗口、干净关闭。日志确认 AppConfig 加载、FaceDetector 初始化（模型缺失提示正常）、资源释放均无报错。

### 编译验证

```
mvn compile     → 11 source files, 0 errors
mvn javafx:run  → 应用启动成功，关闭正常
```

---

## 2026-07-08 · 项目初始化

**参与人**：designer 樊、coder 李（QoderWork 辅助搭建）

### 完成事项

**项目骨架搭建**
- 创建 Maven 项目（groupId: com.fatigue），配置 pom.xml
- 建立包结构：controller / service / model / config / util
- 初始化 .gitignore（Java + IntelliJ + Maven + OS）
- 生成 Maven Wrapper（mvnw / mvnw.cmd），团队无需单独安装 Maven

**全部 Java 源文件编写完成（10 个）**

| 文件 | 负责人 | 状态 |
|------|--------|------|
| App.java | 樊 | ✅ 可直接使用 |
| MainController.java | 樊 | ⚠️ 需实现 onToggleMonitor、预警动画 |
| CameraService.java | 李 | ⚠️ captureLoop 需实现 |
| FaceDetector.java | 李 | ⚠️ 需下载模型并调试 DNN 推理 |
| EarCalculator.java | 李 | ✅ 算法完整，单元测试通过 |
| FatigueJudge.java | 李 | ✅ 滑窗算法完整 |
| FaceLandmarks.java | 李 | ✅ 数据类完整 |
| FatigueState.java | 李 | ✅ 枚举完整，单元测试通过 |
| AppConfig.java | 樊 | ✅ 配置加载+热加载+自动生成默认配置 |
| FrameConverter.java | 李/樊 | ✅ Frame→Image 转换，编译通过 |

**资源文件**
- main.fxml — BorderPane 布局（顶部工具栏 + 中央视频 + 右侧仪表盘）
- style.css — 暗色主题，三态颜色（绿/黄/红）
- config.properties — 6 个运行时参数
- models/README.md — ONNX 模型下载说明

**单元测试**
- EarCalculatorTest.java — 4 个测试用例全部通过

### 技术决策

1. **人脸检测方案变更**：原计划使用 bytedeco mediapipe 绑定 → 发现 Maven Central 上不存在该包 → 改用 OpenCV DNN + Face Mesh ONNX 模型（功能等价，javacv-platform 内置支持）

2. **bytedeco API 踩坑记录**（重要！后续开发时注意）：
   - `opencv_dnn.blobFromImage()` 需要 **7 个参数**（含 `ddepth=CV_32F`），不是标准 OpenCV 的 6 个
   - `Mat.createIndexer()` 返回的是通用 `Indexer`，没有 `getFloatBuffer()` 方法，需要转型为 `FloatIndexer`，用 `.get(long)` 读取数据
   - JavaFX `PixelWriter.setPixels(ByteRgb)` 需要 `ByteBuffer`，不能直接传 `byte[]`，需要用 `ByteBuffer.wrap(byte[])` 包装

3. **分工原则**：ppter 沈不参与任何代码编写，所有代码由 designer 樊和 coder 李完成

### 编译验证

```
mvn dependency:resolve  → BUILD SUCCESS
mvn compile             → 10 source files, 0 errors
mvn test                → 4 tests, 0 failures
```

### 待办事项（下一步）

| 优先级 | 任务 | 负责人 |
|--------|------|--------|
| P0 | 下载 face_mesh.onnx 模型到 models/ 目录 | 李 |
| P0 | 实现 CameraService.captureLoop 采集循环 | 李 |
| P0 | 调试 FaceDetector DNN 推理，确认输出 tensor 格式 | 李 |
| P1 | 实现 MainController.onToggleMonitor 按钮逻辑 | 樊 |
| P1 | 实现预警闪烁动画（Timeline）+ 报警音效 | 樊 |
| P1 | 实现眼部关键点绘制叠加层 | 樊 |
| P2 | 设计 UI 布局方案和配色 | 沈 |
| P2 | 制作答辩 PPT 大纲 | 沈 |

---

> **格式说明**：每次提交代码后，在此文件顶部（"---" 下方）追加新记录。
> 格式：`## 日期 · 标题`，然后列出完成事项、技术决策、待办更新。
