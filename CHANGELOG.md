# 团队协作日志（CHANGELOG）

> 本文件记录项目的重要变更、团队决策和技术踩坑，供三人协作时参考。
> 每次提交代码前请在此追加一条记录。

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
