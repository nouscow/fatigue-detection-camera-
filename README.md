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

## 团队成员

| 角色 | 代号 | 职责 |
|------|------|------|
| 架构师/开发者 | designer 樊 | 项目规划、技术选型、JavaFX UI 实现、模块集成、Git 版本管理、打包部署、答辩主讲 |
| 核心开发者 | coder 李 | 摄像头采集、MediaPipe 人脸检测、EAR 计算、疲劳判定算法、帧处理管线 |
| 文档与演示 | ppter 沈 | UI 设计稿与配色方案（供樊实现）、答辩 PPT、演示视频录制与剪辑、用户手册、测试验收 |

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
│  (ONNX Runtime)   (关键点计算)    (滑窗+阈值) │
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
    <!-- JavaCV (OpenCV) — 摄像头采集 + 图像预处理 -->
    <dependency>
        <groupId>org.bytedeco</groupId>
        <artifactId>javacv-platform</artifactId>
        <version>1.5.10</version>
    </dependency>
    <!-- ONNX Runtime — MediaPipe Face Mesh 推理（支持 NHWC 输入布局） -->
    <dependency>
        <groupId>com.microsoft.onnxruntime</groupId>
        <artifactId>onnxruntime</artifactId>
        <version>1.17.0</version>
    </dependency>
</dependencies>
```

> MediaPipe 没有官方 Java/Maven 绑定，本项目使用 ONNX Runtime Java API 加载 MediaPipe Face Mesh 的 ONNX 模型。模型文件需手动下载到 `models/` 目录，详见 `models/README.md`。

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
| 0 – 29 | 正常 | 绿色，无操作 |
| 30 – 59 | 轻度疲劳 | 黄色，界面提示 |
| ≥ 60 | 重度疲劳 | 红色闪烁 + 报警音 |

## 迭代计划

详细的 20 天迭代计划及进度追踪见 [PLAN.md](PLAN.md)（🟢 已完成 / 🔴 未完成 / 🟡 部分完成）。

## 目录结构

```
opencv_project/
├── src/
│   ├── main/
│   │   └── java/com/fatigue/
│   │       ├── App.java                  # 应用入口（JavaFX Application）
│   │       ├── Launcher.java             # 启动器（解决 JavaFX 11+ 模块检查）
│   │       ├── controller/
│   │       │   └── MainController.java   # 视频帧处理、事件分发
│   │       ├── service/
│   │       │   ├── CameraService.java    # 摄像头采集线程
│   │       │   ├── FaceDetector.java     # ONNX Runtime + Face Mesh ONNX
│   │       │   ├── EarCalculator.java    # EAR 计算
│   │       │   └── FatigueJudge.java     # 疲劳指数 + 预警判定
│   │       ├── model/
│   │       │   ├── FaceLandmarks.java    # 关键点数据类
│   │       │   └── FatigueState.java     # 疲劳状态枚举
│   │       ├── config/
│   │       │   └── AppConfig.java        # 配置读取
│   │       └── util/
│   │           └── FrameConverter.java   # JavaCV Frame → JavaFX Image
│   │   └── resources/
│   │       ├── fxml/main.fxml            # FXML 布局
│   │       ├── css/style.css             # 样式
│   │       ├── images/icon.png           # 应用图标
│   │       └── audio/                    # 报警音效（需自行添加 alarm.wav）
│   └── test/java/com/fatigue/
│       └── EarCalculatorTest.java        # EAR + FatigueState 单元测试
├── models/                               # ONNX 模型文件（需手动下载）
│   └── README.md                         # 模型下载说明
├── .mvn/wrapper/                         # Maven Wrapper
├── mvnw / mvnw.cmd                       # Maven Wrapper 脚本
├── config.properties                     # 运行时配置
├── pom.xml                               # Maven 依赖
├── CHANGELOG.md                          # 团队协作日志
├── PLAN.md                               # 20天迭代计划与进度追踪
├── .gitignore
└── README.md
```

## 快速开始

### 环境要求

- **JDK 17**（任意发行版：Adoptium Temurin、Zulu、Microsoft OpenJDK、Oracle JDK 等均可）
- **USB 摄像头**（或笔记本内置摄像头）
- **Face Mesh ONNX 模型**（下载到 `models/` 目录，详见 `models/README.md`）
- **操作系统**：Windows 10/11、macOS、Linux 均可（JavaCV 和 ONNX Runtime 均提供各平台原生库）

> 本项目**无硬编码路径**，所有文件路径均为相对路径。将整个项目文件夹复制到另一台电脑即可运行。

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

### 配置参数（config.properties）

```properties
# 摄像头编号（默认 0，即默认摄像头）
camera.index=0

# EAR 闭眼阈值（低于此值视为闭眼）
ear.threshold=0.2

# 闭眼持续帧数（连续多少帧判定为闭眼事件）
ear.closed.frames=8

# 滑窗大小（帧数）
window.size=90

# 轻度疲劳阈值
fatigue.yellow=30

# 重度疲劳阈值
fatigue.red=60
```

## 风险与对策

| 风险 | 对策 |
|------|------|
| ~~MediaPipe Java 绑定不可用~~ | ✅ 已解决：使用 ONNX Runtime Java API 加载 Face Mesh ONNX 模型 |
| ~~ONNX 模型 NCHW/NHWC 兼容性~~ | ✅ 已解决：ONNX Runtime 原生支持 NHWC 输入布局，无需修改模型图 |
| ONNX 模型文件获取 | 从 GitHub 社区项目下载转换好的 face_mesh.onnx，放入 models/ 目录 |
| 摄像头 Frame → JavaFX Image 转换卡顿 | 使用 PixelWriter + ByteBuffer 直接写 WritableImage，复用缓存避免每帧分配 |
| 不同光照下 EAR 误判 | 增加滑动平均滤波（5 帧），config.properties 支持运行时调参 |
| 答辩时摄像头不可用 | 准备预录视频文件作为离线演示模式 |
| 打包后原生库加载失败 | javacv-platform + onnxruntime 已包含各平台原生库，fat jar 直接可用 |

## 许可证

本项目仅用于课程学习，不作商业用途。
