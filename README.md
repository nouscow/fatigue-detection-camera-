# 人物疲劳监测摄像头（Fatigue Detection Camera）

基于 Java 17 + JavaFX 的桌面端实时疲劳监测系统，通过摄像头捕捉人脸关键点，计算眼部开合度（EAR），综合判断疲劳程度并发出预警。

> 南昌航空大学 · 软件工程2025级暑期实训项目
> 主题：Agentic 数字团队协同项目实训 —— "人作为指挥官，AI 作为数字队员"
> 项目类型：**SDD（规范驱动开发与项目交付 / Specification-Driven Development and Project Delivery）**

## 项目目标

开发一款桌面应用，通过摄像头实时检测人脸，分析眼部开合度（EAR），判断疲劳程度并在界面中发出预警。系统面向驾驶、办公、课堂等场景，核心功能可在 20 天内交付。

本项目遵循 SDD 方法论，强调以规范文档驱动开发过程：需求规格、设计文档、接口定义先行于编码，每个阶段产出可审查的交付物（企划书、技术方案、测试报告、用户手册），确保开发过程可追溯、可复现。

## 核心功能（第一优先级）

本项目的最小可交付版本聚焦以下五项核心能力：

1. **摄像头实时画面显示** — JavaFX 界面中嵌入摄像头画面，帧率 ≥ 15fps。
2. **人脸关键点检测** — 基于 ONNX Runtime 加载 MediaPipe Face Mesh ONNX 模型，提取面部 478 个关键点，在画面上叠加眼部、嘴部轮廓。
3. **EAR 闭眼检测** — 计算 Eye Aspect Ratio（眼纵横比），当 EAR 低于阈值且持续若干帧时判定为闭眼事件。
4. **简单疲劳指数** — 基于滑窗内闭眼事件频率，归一化为 0–100 的疲劳指数，实时显示在仪表盘上。
5. **预警弹窗** — 疲劳指数超过阈值时，界面闪烁预警提示并播放提示音。
6. **多人脸检测与监测列表** — FaceDetector.detectAll() 使用 Haar 级联检测人脸区域，逐脸执行 ONNX 推理并映射坐标；主脸使用薄荷色标注，其他人脸使用海雾紫标注；眼部矩形框显示 `#N EAR: x.xxx` 编号标签（按面积排序，#1 = 最大脸）；右侧面板卡片式多脸监测区域实时展示每张脸的编号、EAR 进度条、疲劳进度条、仪表环和疲劳状态。

## 团队成员

| 角色 | 代号 | 职责 |
|------|------|------|
| 架构师/开发者 | designer 樊 | 项目规划、技术选型、JavaFX UI 实现、模块集成、Git 版本管理、打包部署、答辩主讲 |
| 核心开发者 | coder 李 | 摄像头采集、MediaPipe 人脸检测、EAR 计算、疲劳判定算法、帧处理管线 |
| 文档与演示 | ppter 沈 | UI 设计方案（供樊实现）、答辩 PPT、演示视频录制与剪辑、用户手册、测试验收 |

## 技术方案

### 总体架构

```
┌─────────────────────────────────────────────┐
│              JavaFX 客户端                    │
│                                              │
│  ┌────────────┐  ┌──────────┐  ┌─────────┐  │
│  │ 实时视频面板 │  │ 疲劳仪表盘│  │ 预警弹窗 │  │
│  │ (摄像头画面) │  │ (指数+状态)│  │ (闪烁+音)│  │
│  └──────┬─────┘  └────┬─────┘  └────┬────┘  │
│         └──────────────┼─────────────┘       │
│                  Controller 层               │
│            (视频帧处理、事件分发)              │
│                       │                      │
│                  Service 层                  │
│         ┌─────────────┼──────────────┐       │
│    人脸检测引擎    EAR 特征提取    疲劳判定器  │
│  (ONNX Runtime)  (关键点计算)    (滑窗+阈值) │
└─────────────────────────────────────────────┘
```

### 核心技术栈

| 类别 | 技术 | 用途 |
|------|------|------|
| 开发语言 | Java 17 | 主语言 |
| GUI 框架 | JavaFX 17 | 桌面界面、CSS 美化 |
| 计算机视觉 | JavaCV (OpenCV) + ONNX Runtime + Face Mesh ONNX 模型 | 摄像头采集、ONNX Runtime 推理、人脸 478 关键点提取 |
| 构建工具 | Maven 3.8+ | 依赖管理、打包 |
| 版本控制 | Git + Gitee | 协作、备份 |

### Maven 依赖

```xml
<dependencies>
    <!-- JavaFX -->
    <dependency>
        <groupId>org.openjfx</groupId>
        <artifactId>javafx-controls</artifactId>
        <version>17.0.6</version>
    </dependency>
    <dependency>
        <groupId>org.openjfx</groupId>
        <artifactId>javafx-fxml</artifactId>
        <version>17.0.6</version>
    </dependency>
    <dependency>
        <groupId>org.openjfx</groupId>
        <artifactId>javafx-media</artifactId>
        <version>17.0.6</version>
    </dependency>
    <!-- JavaCV (OpenCV) — 摄像头采集、图像处理 -->
    <dependency>
        <groupId>org.bytedeco</groupId>
        <artifactId>javacv-platform</artifactId>
        <version>1.5.10</version>
    </dependency>
    <!-- ONNX Runtime — MediaPipe Face Mesh 推理（原生支持 NHWC 输入） -->
    <dependency>
        <groupId>com.microsoft.onnxruntime</groupId>
        <artifactId>onnxruntime</artifactId>
        <version>1.17.0</version>
    </dependency>
    <!-- Gson — config.json 序列化/反序列化 -->
    <dependency>
        <groupId>com.google.code.gson</groupId>
        <artifactId>gson</artifactId>
        <version>2.11.0</version>
    </dependency>
</dependencies>
```

> ⚠️ MediaPipe 没有官方 Java/Maven 绑定，本项目改用 ONNX Runtime Java API 加载 MediaPipe Face Mesh 的 ONNX 模型，原生支持 NHWC 输入布局。模型文件需手动下载到 `models/` 目录，详见 `models/README.md`。

### EAR 算法原理

EAR（Eye Aspect Ratio）通过眼部 6 个关键点计算：

```
        P2    P3
       /        \
 P1 ——            —— P4
       \        /
        P6    P5

EAR = (|P2-P6| + |P3-P5|) / (2 × |P1-P4|)
```

睁眼时 EAR ≈ 0.25–0.35，闭眼时 EAR 急剧下降至 < 0.2。当 EAR < 0.2 且连续 ≥ 8 帧（约 0.5 秒），判定为一次闭眼事件。

### 疲劳指数计算

采用 90 帧滑动窗口（约 6 秒），统计窗口内闭眼事件占比：

```
fatigueIndex = (闭眼帧数 / 窗口总帧数) × 100
```

| 疲劳指数 | 状态 | 表现 |
|----------|------|------|
| 0 – 29 | 正常 | 薄荷色（#A8E6CF），无操作 |
| 30 – 59 | 轻度疲劳 | 浅琥珀色（#FFD3B6），界面提示 |
| ≥ 60 | 重度疲劳 | 珊瑚粉色（#FF8B94）闪烁 + 报警音 |

## 迭代计划

详细的 20 天迭代计划及进度追踪见 [PLAN.md](PLAN.md)（🟢 已完成 / 🔴 未完成 / 🟡 部分完成）。

## 目录结构

```
opencv_project/
├── src/
│   ├── main/
│   │   └── java/com/fatigue/
│   │       ├── App.java                  # 应用入口（JavaFX Application + 系统托盘）
│   │       ├── Launcher.java             # 启动器（解决 JavaFX 11+ 模块检查）
│   │       ├── controller/
│   │       │   ├── MainController.java   # 视频帧处理、事件分发、多脸监测列表
│   │       │   ├── SettingsDialog.java   # 齿轮设置面板（运行时调参，读写 config.json）
│   │       │   └── SystemTrayManager.java # 系统托盘后台运行（AWT SystemTray + Swing JPopupMenu）
│   │       ├── service/
│   │       │   ├── CameraService.java    # 摄像头采集线程
│   │       │   ├── FaceDetector.java     # ONNX Runtime + Face Mesh ONNX
│   │       │   ├── EarCalculator.java    # EAR 计算
│   │       │   └── FatigueJudge.java     # 疲劳指数 + 预警判定
│   │       ├── model/
│   │       │   ├── FaceLandmarks.java    # 关键点数据类（支持多人脸）
│   │       │   └── FatigueState.java     # 疲劳状态枚举（薄荷/浅琥珀/珊瑚粉）
│   │       ├── config/
│   │       │   └── AppConfig.java        # JSON 配置读取与热加载
│   │       └── util/
│   │           └── FrameConverter.java   # JavaCV Frame → JavaFX Image（双缓冲）
│   │   └── resources/
│   │       ├── fxml/main.fxml            # FXML 布局（暖色调/薰衣草主题）
│   │       ├── css/style.css             # 暖色调/薰衣草主题样式
│   │       ├── images/icon.png           # 应用图标
│   │       └── audio/                    # 报警音效（alert.wav / beep.wav / chime.wav / ding.wav）
│   └── test/java/com/fatigue/
│       └── EarCalculatorTest.java        # EAR + FatigueState 单元测试
├── models/                               # ONNX 模型文件（需手动下载）
│   ├── haarcascade_frontalface_default.xml  # Haar 级联人脸检测模型（多人脸检测必需）
│   └── README.md                         # 模型下载说明
├── .mvn/wrapper/                         # Maven Wrapper
├── mvnw / mvnw.cmd                       # Maven Wrapper 脚本
├── config.json                           # 运行时配置（JSON 格式）
├── pom.xml                               # Maven 依赖（含 Gson）
├── CHANGELOG.md                          # 团队协作日志
├── PLAN.md                               # 20天迭代计划与进度追踪
├── .gitignore
└── README.md
```

## 快速开始

### 环境要求

- JDK 17（推荐 Adoptium Temurin 或 Microsoft OpenJDK）
- USB 摄像头（或笔记本内置摄像头）
- Face Mesh ONNX 模型（下载到 `models/` 目录，详见 `models/README.md`）

### 运行

```bash
# 编译（项目自带 Maven Wrapper，无需单独安装 Maven）
./mvnw clean package        # Linux/Mac
mvnw.cmd clean package      # Windows

# 运行
./mvnw javafx:run           # Linux/Mac
mvnw.cmd javafx:run         # Windows

# 运行测试
./mvnw test
```

### 配置参数（config.json）

```json
{
  "camera": {
    "index": 0
  },
  "model": {
    "path": "models/face_mesh.onnx"
  },
  "ear": {
    "threshold": 0.2,
    "closedFrames": 8
  },
  "window": {
    "size": 90
  },
  "fatigue": {
    "yellow": 30.0,
    "red": 60.0
  },
  "face": {
    "lostTimeout": 180
  },
  "alarm": {
    "sound": "audio/alert.wav"
  }
}
```

> 也可通过界面右上角 ⚙ 齿轮按钮打开设置面板，运行时修改参数并即时生效（无需重启）。

## 风险与对策

| 风险 | 对策 |
|------|------|
| ~~MediaPipe Java 绑定不可用~~ | ✅ 已解决：改用 ONNX Runtime Java API + Face Mesh ONNX 模型，原生支持 NHWC 输入 |
| ~~摄像头 Frame → JavaFX Image 转换卡顿~~ | ✅ 已解决：FrameConverter 使用 PixelWriter + ByteBuffer 直接写 WritableImage，复用缓存避免每帧分配 |
| ~~不同光照下 EAR 误判~~ | ✅ 已解决：EarCalculator.smoothEar() 实现 5 帧滑动平均滤波，AppConfig 支持运行时调参 |
| ~~ONNX 模型 NCHW/NHWC 不兼容~~ | ✅ 已解决：从 OpenCV DNN 迁移至 ONNX Runtime Java API，原生支持 NHWC 输入布局 |
| ~~FaceDetector INPUT_SIZE 不一致~~ | ✅ 已解决：`INPUT_SIZE = 256` 与模型实际输入一致 |
| 答辩时摄像头不可用 | 准备预录视频文件作为离线演示模式 |
| ~~打包后原生库加载失败~~ | ✅ 已解决：shade plugin 排除签名文件 + ServicesResourceTransformer，fat jar 在 Windows 上启动成功，ONNX Runtime 模型加载正常 |
| ~~isValidEye 坐标空间不匹配~~ | ✅ 已解决：normalizePoints() 将像素坐标归一化后再进行验证，眼部轮廓正确显示 |
| ~~RectVector 原生指针悬挂~~ | ✅ 已解决：立即提取原始值（x/y/width/height），close() 及时释放，避免 JVM 崩溃 |

## 待办事项（TODO）

> 🟢 已完成 / 🔴 未完成 / 🟡 部分完成

### P0 — 阻塞项（已全部解决 ✅）

- [x] **ONNX 模型 NCHW/NHWC 兼容性**（coder 李）— 从 OpenCV DNN 迁移至 ONNX Runtime Java，原生支持 NHWC 输入
- [x] **FaceDetector.INPUT_SIZE 更新为 256**（coder 李）— `INPUT_SIZE = 256` 与模型实际输入一致
- [x] **摄像头画面黑屏修复**（李 + 樊）— `frame.clone()` 防 buffer 复用；`onToggleMonitor()` 完整启停逻辑
- [x] **ONNX Runtime 输出解析 ClassCastException**（coder 李）— `flattenFloatArray()` 递归展平任意维度 float 数组

### P2 — 打磨与答辩准备

- [x] **UI 布局方案和配色设计稿**（ppter 沈）— 已合并为 `UI设计方案_疲劳监测系统.md`，暖色调/薰衣草主题已全面实现（#FDF6F0 暖白霜背景、#C3AED6 薰衣草紫主色、薄荷/浅琥珀/珊瑚粉三态、卡片式多脸监测含 ProgressIndicator 仪表环、EAR/疲劳进度条、齿轮设置面板、系统托盘后台运行）
- [x] **答辩 PPT 大纲**（ppter 沈）— 13 页结构 + 演讲话术 + Q&A 预案，见 `答辩PPT大纲_疲劳监测系统.md`
- [x] **fat jar 打包验证**（designer 樊 + coder 李）— `mvn package` BUILD SUCCESS，shade plugin 签名排除 + ServicesResourceTransformer，Windows 启动验证通过（~766 MB，含全平台原生库）
- [x] **眼部轮廓不可见 bug 修复**（coder 李）— isValidEye() 接收像素坐标但期望归一化坐标，增加 normalizePoints() 辅助方法解决
- [x] **FaceDetector 原生内存泄漏修复**（coder 李）— RectVector.get() 在 GC 后返回悬挂指针，改为立即提取原始值并 close() 释放
- [x] **多人脸编号与监测列表**（coder 李）— 眼部矩形框显示 `#N EAR: x.xxx` 编号标签，右侧面板卡片式多脸监测列表（EAR 进度条 + 疲劳进度条 + 仪表环）
- [x] **齿轮设置面板**（coder 李）— SettingsDialog.java，运行时调参（模型路径、摄像头编号、EAR 阈值、滑窗大小、疲劳阈值等），读写 config.json，支持模型热切换
- [x] **后台运行（系统托盘）**（coder 李）— SystemTrayManager.java，AWT SystemTray + Swing JPopupMenu，窗口最小化时缩至托盘继续监测，中文正常显示
- [ ] **离线演示模式**（designer 樊）— 准备预录视频文件，答辩时摄像头不可用作为备选
- [ ] **端到端测试**（全员）— 不同光照、不同人脸、不同角度下的稳定性测试

### 已完成 ✅

- [x] MediaPipe → ONNX Runtime 方案切换
- [x] 项目骨架搭建（Maven + 包结构 + .gitignore + Maven Wrapper）
- [x] 全部 13 个 Java 源文件编写（App / Launcher / MainController / SettingsDialog / SystemTrayManager / AppConfig / CameraService / FaceDetector / EarCalculator / FatigueJudge / FaceLandmarks / FatigueState / FrameConverter）
- [x] FXML 布局 + CSS 暖色调/薰衣草主题
- [x] Launcher.java 修复 JavaFX 模块检查错误
- [x] EarCalculator 算法 + 4 个单元测试通过
- [x] FatigueJudge 滑窗算法实现
- [x] CameraService 采集循环（captureLoop）
- [x] AppConfig JSON 配置加载 + 热加载 + 自动生成默认配置
- [x] FrameConverter 双缓冲 + PixelWriter 性能优化
- [x] config.json 运行时参数（Gson 序列化）
- [x] 多人脸检测与编号标注（Haar + ONNX 逐脸推理）
- [x] 多脸监测列表（右侧面板实时显示编号/EAR/状态）
- [x] 眼部轮廓不可见 bug 修复（归一化坐标验证）
- [x] FaceDetector 原生内存管理修复（RectVector 指针安全释放）
- [x] 运行时长移至底部状态栏
- [x] 齿轮设置面板（SettingsDialog）+ 系统托盘后台运行（SystemTrayManager）

## 许可证

本项目仅用于课程学习，不作商业用途。
