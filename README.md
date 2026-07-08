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
2. **人脸关键点检测** — 基于 OpenCV DNN 加载 MediaPipe Face Mesh ONNX 模型，提取面部 468 个关键点，在画面上叠加眼部、嘴部轮廓。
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
│   (OpenCV DNN)   (关键点计算)    (滑窗+阈值) │
└─────────────────────────────────────────────┘
```

### 核心技术栈

| 类别 | 技术 | 用途 |
|------|------|------|
| 开发语言 | Java 17 | 主语言 |
| GUI 框架 | JavaFX 17 | 桌面界面、CSS 美化 |
| 计算机视觉 | JavaCV (OpenCV) + Face Mesh ONNX 模型 | 摄像头采集、OpenCV DNN 推理、人脸 468 关键点提取 |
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
    <!-- JavaCV (OpenCV) — 已包含 DNN 模块，可加载 ONNX 模型 -->
    <dependency>
        <groupId>org.bytedeco</groupId>
        <artifactId>javacv-platform</artifactId>
        <version>1.5.10</version>
    </dependency>
</dependencies>
```

> ⚠️ MediaPipe 没有官方 Java/Maven 绑定，本项目改用 OpenCV DNN 加载 MediaPipe Face Mesh 的 ONNX 模型实现等价功能。模型文件需手动下载到 `models/` 目录，详见 `models/README.md`。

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

## 迭代计划（20 天）

### 第一阶段：核心骨架（第 1–7 天）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| D1 | 创建 Maven 项目，配置 pom.xml，建立包结构，初始化 Git 仓库；用 Scene Builder 搭建 JavaFX 窗口骨架（BorderPane + ImageView + 仪表盘区域） | 搭建 JavaCV 环境，编写摄像头打开/关闭 Demo，验证 FrameGrabber 能拿到帧 | 设计 UI 布局方案（手绘或工具出草图），确定界面分区与交互流程 |
| D2 | 编写 FXML + CSS 美化界面，添加"开始监测"按钮和帧率显示 | 实现 MediaPipe Face Mesh 调用，提取 468 个关键点，验证输出 | 设计配色方案（正常/预警/报警三态颜色），输出色值给樊 |
| D3 | 实现摄像头线程管理（独立线程采集，Platform.runLater 更新 UI），添加眼部关键点绘制叠加层 | 实现 EAR 计算（左右眼各 6 个关键点），单元测试验证数值合理性 | 在真机上体验原型，记录交互问题和改进建议 |
| D4 | 在右侧仪表盘添加 ProgressBar 显示实时 EAR 值 | 实现闭眼事件判定（EAR < 0.2 且连续 ≥ 8 帧），编写测试用例 | 制作答辩 PPT 大纲（项目背景、技术方案、演示环节） |
| D5 | 集成疲劳指数计算（调用李的算法），添加仪表盘（圆形 ProgressIndicator），颜色渐变绿→黄→红 | 设计疲劳指数算法（滑窗累加），实现数据结构，输出 0–100 归一化数值 | 搜集竞品参考（驾驶疲劳检测类产品截图），整理对比分析 |
| D6 | 集成预警系统：判断疲劳指数区间，用 JavaFX Timeline 实现闪烁效果，添加 MediaPlayer 报警音 | 处理边界情况：人脸丢失、画面无人、光线变化 | 撰写用户手册草稿（安装步骤、操作流程、常见问题） |
| D7 | **阶段审查**：完整演示 摄像头→关键点→EAR→疲劳指数→预警 全链路，修复审查发现的 Bug | 调优阈值参数，在不同人脸上测试 EAR 稳定性 | 录制第一阶段演示视频，整理阶段成果截图 |

### 第二阶段：稳定性与打磨（第 8–14 天）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| D8 | 代码审查，整理包结构，统一命名规范；界面微调：统一字体、配色，添加状态栏 | 优化帧传递：解决 Frame 内存泄漏（确保 release），稳定 15fps | 按测试清单逐项验收功能，记录 Bug 和体验问题 |
| D9 | 编写配置文件 config.properties，实现"设置"面板（运行时可调阈值参数） | 增加平滑滤波（滑动平均 EAR），减少关键点抖动带来的误判 | 设计设置面板的布局方案，输出给樊实现 |
| D10 | 实现配置热加载和异常状态提示（弹窗或状态栏文字） | 处理异常场景：摄像头被占用、中途断开、权限不足 | 编写操作说明文档（图文版） |
| D11 | 打包为可执行 fat jar（mvn package shade:shade），在不同机器上测试并修复问题 | 修复原生库加载问题，验证打包产物在 Windows 10/11 上运行 | 制作答辩 PPT 初稿 |
| D12 | 端到端测试：不同光照、不同人脸、不同角度 | 根据测试结果微调阈值和滑窗参数 | 录制演示视频（启动→监测→闭眼→预警→恢复正常） |
| D13 | 编写 README 用户手册（环境要求、运行方式、参数说明） | 准备离线演示方案：若摄像头不可用，使用预录视频文件 | 剪辑演示视频，加字幕和分镜标注 |
| D14 | **阶段审查**：完整功能 + 稳定性测试，确认可以答辩 | 最终 Bug 修复 | PPT 终稿，排练演讲 |

### 第三阶段：答辩准备（第 15–20 天）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| D15 | 预演答辩：模拟评委提问，准备应答话术 | 准备演示环境（测试摄像头、光照条件） | 排练演讲，控制时间 8 分钟内 |
| D16 | 整理答辩话术：重点讲疲劳检测原理、EAR 算法、阈值确定依据 | 关键代码加注释，确保可读性 | 制作最终版 PPT |
| D17 | 准备 Q&A 应答材料（MediaPipe 原理、JavaFX 线程模型、性能优化） | 最终回归测试 | 录制备用演示视频 |
| D18 | 打印纸质材料 | 检查打包产物完整性 | 打印用户手册 |
| D19 | 设备检查，备用方案确认 | 准备两台电脑（主力 + 备用） | 确认 PPT、视频、文档齐全 |
| D20 | **终验答辩** | 现场演示 + 回答技术问题 | 配合操作 PPT |

## 目录结构

```
opencv_project/
├── src/
│   ├── main/
│   │   └── java/com/fatigue/
│   │       ├── App.java                  # 应用入口
│   │       ├── controller/
│   │       │   └── MainController.java   # 视频帧处理、事件分发
│   │       ├── service/
│   │       │   ├── CameraService.java    # 摄像头采集线程
│   │       │   ├── FaceDetector.java     # OpenCV DNN + Face Mesh ONNX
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
| ~~MediaPipe Java 绑定不可用~~ | ✅ 已解决：改用 OpenCV DNN + ONNX 模型，javacv-platform 内置支持 |
| ONNX 模型文件获取 | 从 GitHub 社区项目下载转换好的 face_mesh.onnx，放入 models/ 目录 |
| 摄像头 Frame → JavaFX Image 转换卡顿 | 使用 PixelWriter + ByteBuffer 直接写 WritableImage，复用缓存避免每帧分配 |
| 不同光照下 EAR 误判 | 增加滑动平均滤波（5 帧），config.properties 支持运行时调参 |
| 答辩时摄像头不可用 | 准备预录视频文件作为离线演示模式 |
| 打包后原生库加载失败 | javacv-platform 已包含 Windows native 库，fat jar 直接可用 |

## 许可证

本项目仅用于课程学习，不作商业用途。
