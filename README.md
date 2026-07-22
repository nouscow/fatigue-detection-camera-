# 人物疲劳监测摄像头（Fatigue Detection Camera）

基于 Java 17 + JavaFX 的桌面端实时疲劳监测系统，通过摄像头捕捉人脸关键点，计算眼部开合度（EAR），综合判断疲劳程度并发出预警。

> 南昌航空大学 · 软件工程2025级暑期实训项目
> 主题：Agentic 数字团队协同项目实训 —— "人作为指挥官，AI 作为数字队员"
> 项目类型：**SDD（规范驱动开发与项目交付 / Specification-Driven Development and Project Delivery）**

## 项目目标

开发一款桌面应用，通过摄像头实时检测人脸，分析眼部开合度（EAR），判断疲劳程度并在界面中发出预警。系统面向驾驶、办公、课堂等场景，核心功能可在 20 天内交付。

本项目遵循 SDD 方法论，强调以规范文档驱动开发过程：需求规格、设计文档、接口定义先行于编码，每个阶段产出可审查的交付物（企划书、技术方案、测试报告、用户手册），确保开发过程可追溯、可复现。

## 核心功能

1. **摄像头实时画面显示** — JavaFX 界面中嵌入摄像头画面，帧率 ≥ 15fps。
2. **人脸关键点检测** — 基于 ONNX Runtime 加载 MediaPipe Face Mesh ONNX 模型，提取面部 478 个关键点，在画面上叠加眼部、嘴部轮廓。
3. **EAR 闭眼检测** — 计算 Eye Aspect Ratio（眼纵横比），当 EAR 低于阈值且持续若干帧时判定为闭眼事件。
4. **简单疲劳指数** — 基于滑窗内闭眼事件频率，归一化为 0–100 的疲劳指数，实时显示在仪表盘上。
5. **预警弹窗** — 疲劳指数超过阈值时，界面闪烁预警提示并播放提示音。
6. **多人脸检测与监测列表** — FaceDetector.detectAll() 使用 Haar 级联检测人脸区域，逐脸执行 ONNX 推理并映射坐标；主脸使用薄荷色标注，其他人脸使用海雾紫标注；眼部矩形框显示 `#N EAR: x.xxx` 编号标签（按面积排序，#1 = 最大脸）；右侧面板卡片式多脸监测区域实时展示每张脸的编号、EAR 进度条、疲劳进度条、仪表环和疲劳状态。**已识别的人脸在卡片头部直接显示个人档案名称，未识别保持「人脸 #N」。**
7. **遮挡提示优化** — 摄像头前有遮挡物时显示"请勿遮挡摄像头"提示，区分无人脸、眼部遮挡、画面质量差三种空状态，通过 OcclusionHint 枚举与 5 帧防抖机制精准提示。
8. **离线演示模式** — 支持从视频文件加载帧源（无摄像头时），FrameSource 接口抽象摄像头与视频文件，设置面板可切换帧源、浏览选择视频文件、开启循环播放。
9. **多主题切换** — 支持 10 套主题配色方案（薰衣草暖阳、深海静谧、森林清新、极简纯净、活力橙黄、科技蓝境、莫兰迪灰粉、赛博霓虹、大地暖棕、高对比无障碍），设置面板可实时切换，config.json 持久化主题选择。
10. **自动曝光调节** — 基于 P 控制器 + EMA 平滑的自动曝光调节，适应不同光照环境。
11. **MAR 哈欠检测** — MouthFeatureCalculator 计算嘴部纵横比（MAR），阈值 0.40 持续 15 帧触发哈欠判定，90 帧冷却防重复。
12. **头部姿态估计** — HeadPoseEstimator 基于 6 个面部参考点比值估计 yaw/pitch/roll，分别映射 ±90°/±60°/±45°。
13. **虹膜视线追踪** — IrisTracker 利用 MediaPipe 虹膜关键点（468-477）计算虹膜中心偏移，输出 gazeX/gazeY ∈ [-1,1]。
14. **人脸识别** — ArcFace ONNX 模型提取 512 维 embedding，余弦相似度比对，已识别人脸在监测卡片显示姓名。
15. **人脸注册与人员管理** — PersonRegistry 管理已注册人员，支持从照片或实时画面注册人脸；设置面板提供人脸库管理 UI（增删改查、上传/删除人脸特征）。
16. **数据持久化** — PostgreSQL 16 本地/容器部署 + H2 内存数据库降级（PostgreSQL 不可用时自动切换），存储人员信息、会话统计与逐帧检测记录。
17. **AI 智能体顾问** — AgentClient 异步调用 OpenAI 兼容 API，疲劳预警时获取健康建议展示在界面底部 adviceBar，支持 30 秒超时 + 2 次重试。
18. **数据导出** — DataExportService 将会话记录导出为 CSV 格式，支持按人员筛选导出。
19. **会话管理** — SessionService 管理监测会话生命周期，自动关联已识别人员，汇总统计最高疲劳指数、总帧数等。
20. **审计日志** — AuditLogger 记录 15 种事件（应用启停、会话开始/结束、配置变更、摄像头启停、人脸注册/删除、主题切换、服务启停、数据导出），输出到独立 audit.log 文件。
21. **系统托盘后台运行** — 最小化时缩至系统托盘继续监测，右键菜单支持恢复窗口/暂停监测/退出。
22. **视频文件拖放导入** — 支持将视频文件拖放到窗口以快速切换到离线演示模式。

## 团队成员

| 角色 | 代号 | 职责 |
|------|------|------|
| 架构师/开发者 | designer 樊 | 项目规划、技术选型、JavaFX UI 实现、模块集成、Git 版本管理、打包部署、答辩主讲 |
| 核心开发者 | coder 李 | 摄像头采集、MediaPipe 人脸检测、EAR 计算、疲劳判定算法、帧处理管线 |
| 文档与演示 | ppter 沈 | UI 设计方案（供樊实现）、答辩 PPT、演示视频录制与剪辑、用户手册、测试验收 |

## 技术方案

### 总体架构

```
┌─────────────────────────────────────────────────────────────┐
│                      JavaFX 客户端                            │
│  ┌────────────┐  ┌──────────┐  ┌────────┐  ┌─────────────┐  │
│  │ 实时视频面板 │  │ 疲劳仪表盘│  │ 预警弹窗│  │ 人脸库管理  │  │
│  │  + 视频渲染 │  │ EAR+状态 │  │闪烁+音 │  │ 注册/删除   │  │
│  └──────┬─────┘  └────┬─────┘  └────┬───┘  └──────┬──────┘  │
│         └──────────────┴─────────────┴─────────────┘         │
│                       Controller 层                          │
│            (视频帧处理、事件分发、设置面板、系统托盘)              │
│                        │                                     │
│   ┌─────────────────── Service 层 ──────────────────────┐    │
│   │  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌──────┐ │    │
│   │  │ 帧源抽象  │  │ 人脸检测  │  │ 扩展特征  │  │ 疲劳 │ │    │
│   │  │ Camera/  │  │ ONNX/Haar│  │ MAR/姿态/ │  │ 判定  │ │    │
│   │  │ 视频文件  │  │ 质量/遮挡 │  │ 视线/MAR │  │ 滑窗  │ │    │
│   │  └────┬─────┘  └────┬─────┘  └─────┬────┘  └──┬───┘ │    │
│   │       │              │              │          │      │    │
│   │  ┌────┴─────┐  ┌────┴─────┐  ┌──────┴─────┐   │      │    │
│   │  │ 人脸识别  │  │ 数据库    │  │ AI 智能体  │   │      │    │
│   │  │ArcFace   │  │ Pg/H2   │  │ OpenAI    │   │      │    │
│   │  │ 512维    │  │ Session/ │  │ 异步+重试  │   │      │    │
│   │  │ 注册管理  │  │ 记录/人员│  │ 建议展示   │   │      │    │
│   │  └──────────┘  └──────────┘  └───────────┘   │      │    │
│   └───────────────────────────────────────────────┘      │
│                        │                                  │
│   ┌──────────────────── Pouch ─────────────────────┐      │
│   │  DetectionPipeline  │  ServiceRegistry         │      │
│   │  AuditLogger        │  DataExportService       │      │
│   │  SessionService     │  PersonRegistry          │      │
│   └─────────────────────────────────────────────────┘      │
│                        │                                   │
│   ┌──────────────── Databases ─────────────────────┐       │
│   │  PostgreSQL 16 (local/container)               │       │
│   │  H2 (fallback, MODE=PostgreSQL)                │       │
│   │  persons / sessions / records                  │       │
│   └─────────────────────────────────────────────────┘      │
└─────────────────────────────────────────────────────────┘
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
    <!-- SLF4J + Logback — 日志系统 -->
    <dependency>
        <groupId>org.slf4j</groupId>
        <artifactId>slf4j-api</artifactId>
        <version>2.0.13</version>
    </dependency>
    <dependency>
        <groupId>ch.qos.logback</groupId>
        <artifactId>logback-classic</artifactId>
        <version>1.5.6</version>
    </dependency>
    <!-- Gson — config.json 序列化/反序列化 -->
    <dependency>
        <groupId>com.google.code.gson</groupId>
        <artifactId>gson</artifactId>
        <version>2.11.0</version>
    </dependency>
    <!-- PostgreSQL + HikariCP + H2 — 数据库 -->
    <dependency>
        <groupId>org.postgresql</groupId>
        <artifactId>postgresql</artifactId>
        <version>42.7.3</version>
    </dependency>
    <dependency>
        <groupId>com.zaxxer</groupId>
        <artifactId>HikariCP</artifactId>
        <version>5.1.0</version>
    </dependency>
    <dependency>
        <groupId>com.h2database</groupId>
        <artifactId>h2</artifactId>
        <version>2.2.224</version>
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

## 项目文档

| 文档 | 说明 |
|------|------|
| [spec.md](spec.md) | 技术规范：架构、算法、配置、UI 规范 |
| [task.md](task.md) | 任务清单：当前任务与进度追踪 |
| [PLAN.md](PLAN.md) | 迭代计划：20 天开发排期 |
| [CHANGELOG.md](CHANGELOG.md) | 变更日志：团队协作记录 |
| [docs/设计方案_疲劳监测系统.md](docs/设计方案_疲劳监测系统.md) | UI 设计方案：薰衣草暖阳主题 |
| [docs/UI切换配色设计方案_疲劳监测系统.md](docs/UI切换配色设计方案_疲劳监测系统.md) | 10 套主题配色设计方案 |
| [docs/用户手册_疲劳监测系统.md](docs/用户手册_疲劳监测系统.md) | 用户操作手册 |
| [docs/系统设计说明书_疲劳监测系统.md](docs/系统设计说明书_疲劳监测系统.md) | 系统设计说明书 |
| [docs/SRS_疲劳监测系统.md](docs/SRS_疲劳监测系统.md) | 软件需求规格说明书 |
| [docs/项目计划_疲劳监测系统.md](docs/项目计划_疲劳监测系统.md) | 项目计划与进度管理 |
| [docs/立项报告_疲劳监测系统.md](docs/立项报告_疲劳监测系统.md) | 立项分析报告 |
| [docs/竞品分析_疲劳监测系统.md](docs/竞品分析_疲劳监测系统.md) | 竞品对比分析

## 目录结构

```
opencv_project/
├── src/main/java/com/fatigue/
│   ├── App.java                  # 应用入口
│   ├── Launcher.java             # 启动器
│   ├── controller/
│   │   ├── MainController.java   # 视频帧处理、事件分发
│   │   ├── SettingsDialog.java   # 齿轮设置面板（含 settings/ 子面板）
│   │   ├── SystemTrayManager.java # 系统托盘后台运行
│   │   ├── SessionDetailDialog.java # 会话详情对话框
│   │   └── NotificationPopup.java # 通知弹窗
│   │   └── settings/             # 设置子面板
│   │       ├── SettingsPanel.java # 面板接口
│   │       ├── DetectionPanel.java
│   │       ├── AlarmPanel.java
│   │       ├── ProfilePanel.java
│   │       ├── AgentPanel.java
│   │       ├── ThemePanel.java
│   │       ├── DatabasePanel.java
│   │       ├── ExportPanel.java
│   │       ├── PerformancePanel.java
│   │       ├── AboutPanel.java
│   │       └── AdvancedPanel.java
│   ├── service/
│   │   ├── lifecycle/            # 服务生命周期（OCP 扩展点）
│   │   │   ├── Lifecycle.java
│   │   │   ├── Resettable.java
│   │   │   └── ServiceRegistry.java
│   │   ├── alarm/                # 告警子系统（Handler 链模式）
│   │   │   ├── AlarmHandler.java
│   │  nder│   ├── SoundAlarmHandler.java
│   │   │   └── AlarmService.java
│   │   ├── detection/            # 人脸检测抽象层（OCP 扩展点）
│   │   │   ├── FaceDetectionModel.java
│   │   │   └── MediaPipeFaceMeshModel.java
│   │   ├── agent/                # AI 智能体（工厂模式）
│   │   │   ├── AgentProviderFactory.java
│   │   │   ├── OpenAiProviderFactory.java
│   │   │   ├── PromptBuilder.java
│   │   │   └── DefaultPromptBuilder.java
│   │   ├── audit/                # 审计日志
│   │   │   ├── AuditEvent.java
│   │   │   └── AuditLogger.java
│   │   ├── FrameSource.java        # 帧源抽象接口
│   │   ├── CameraService.java      # 摄像头采集线程
│   │   ├── VideoFileService.java   # 视频文件帧源
│   │   ├── FaceDetector.java       # ONNX Runtime + Face Mesh
│   │   ├── FaceDetectorService.java # 人脸检测服务（含质量评估）
│   │   ├── FaceRecognitionService.java # ArcFace ONNX 人脸识别
│   │   ├── PersonRegistry.java     # 人脸注册管理
│   │   ├── EarCalculator.java      # EAR 计算
│   │   ├── EarBaselineManager.java # EAR 基线管理
│   │   ├── FatigueJudge.java       # 疲劳指数 + 预警判定
│   │   ├── AutoExposureService.java # 自动曝光调节
│   │   ├── DataExportService.java  # 数据导出服务
│   │   ├── AgentProvider.java      # 智能体接口
│   │   ├── AgentClient.java        # 智能体客户端
│   │   ├── AgentException.java     # 智能体异常
│   │   ├── OpenAiCompatibleProvider.java # OpenAI兼容提供者
│   │   ├── HeadPoseEstimator.java  # 头部姿态估计
│   │   ├── MouthFeatureCalculator.java # MAR 哈欠检测
│   │   ├── IrisTracker.java        # 虹膜视线追踪
│   │   ├── DemoService.java        # 演示数据服务
│   │   ├── SessionService.java     # 会话管理
│   │   ├── FrameProcessingService.java # 帧处理服务
│   │   └── pipeline/
│   │       ├── DetectionPipeline.java # 检测流水线编排
│   │       └── PipelineResult.java    # 流水线结果
│   ├── model/
│   │   ├── FaceLandmarks.java      # 关键点数据类
│   │   ├── FaceQuality.java        # 人脸质量枚举
│   │   ├── FatigueState.java       # 疲劳状态枚举
│   │   ├── OcclusionHint.java      # 遮挡提示枚举
│   │   ├── FatigueReport.java      # 疲劳报告模型
│   │   └── DetectionResult.java    # 检测结果模型
│   ├── db/
│   │   ├── DatabaseManager.java    # 数据库连接管理（PostgreSQL/H2）
│   │   ├── FaceDataRepository.java # 数据访问层
│   │   └── entity/
│   │       ├── Person.java         # 人员实体
│   │       ├── Session.java        # 会话实体
│   │       └── Record.java         # 检测记录实体
│   ├── config/
│   │   ├── AppConfig.java          # JSON 配置读取与热加载
│   │   └── Theme.java              # 主题枚举（9+1 套主题）
│   ├── controller/
│   │   └── VideoRenderer.java      # 视频渲染器
│   ├── util/
│   │   ├── FrameConverter.java     # Frame → Image（双缓冲）
│   │   ├── LandmarkValidator.java  # 关键点验证工具
│   │   ├── FileResolver.java       # 文件路径解析
│   │   ├── NetworkUtils.java       # 网络工具
│   │   └── ModelFileManager.java   # 模型文件管理
│   └── tools/
│       └── GenSounds.java          # 声音生成工具
├── src/main/resources/
│   ├── fxml/main.fxml                # FXML 布局
│   ├── css/
│   │   ├── style.css                 # 暖色调/薰衣草主题（默认）
│   │   ├── theme-dark.css            # 深海静谧（暗色主题）
│   │   ├── theme-forest.css          # 森林清新
│   │   ├── theme-minimal.css         # 极简纯净
│   │   ├── theme-sunshine.css        # 活力橙黄
│   │   ├── theme-techblue.css        # 科技蓝境
│   │   ├── theme-morandi.css         # 莫兰迪灰粉
│   │   ├── theme-cyber.css           # 赛博霓虹
│   │   ├── theme-earth.css           # 大地暖棕
│   │   ├── theme-accessible.css      # 高对比无障碍
│   │   └── components.css            # 通用组件样式
│   ├── images/icon.png               # 应用图标
│   ├── audio/                        # 报警音效
│   └── sql/schema.sql               # 数据库建表脚本
├── models/                               # ONNX 模型文件
│   ├── face_mesh.onnx
│   ├── arcface.onnx
│   ├── haarcascade_frontalface_default.xml
│   └── haarcascade_profileface.xml
├── config.json                           # 运行时配置
├── pom.xml                               # Maven 依赖
├── spec.md                               # 技术规范
├── task.md                               # 任务清单
├── PLAN.md                               # 迭代计划
├── CHANGELOG.md                          # 变更日志
└── README.md
```

## 安装步骤

> 📦 **v1 安装包**：可直接下载 [FatigueDetection-1.0.0.msi](relase/FatigueDetection-1.0.0.msi) 进行安装（仅限 Windows）。

本节汇总从零搭建运行环境所需的全部依赖、环境要求与安装命令。项目使用 **Maven** 构建（已内置 Maven Wrapper，无需单独安装 Maven）；因是纯 Java 桌面项目，**npm / yarn 不适用**。

### 1. 环境要求

| 依赖 / 环境 | 版本要求 | 说明 |
|-------------|----------|------|
| JDK | 17（LTS） | 推荐 Adoptium Temurin 17 或 Microsoft OpenJDK 17 |
| Maven | 3.8+（可选） | 项目已内置 `mvnw` / `mvnw.cmd` Wrapper，可免装 |
| 操作系统 | Windows 10/11（主要测试环境） | 理论上支持 Linux / macOS（需自行验证摄像头权限） |
| 摄像头 | USB 摄像头 / 笔记本内置摄像头 | 画面需清晰、光线充足 |
| 内存 | ≥ 4 GB | ONNX Runtime 推理较占 CPU |
| ONNX 模型文件 | `face_mesh.onnx` + `haarcascade_frontalface_default.xml` | 需手动下载（见步骤 3） |
| Git | 较新版本 | 协作与版本管理（Gitee） |

> ⚠️ 项目**不包含** npm / yarn / Node.js 依赖。模型文件因体积较大不纳入 Git（见 `.gitignore`），必须按步骤 3 手动下载；缺模型时应用仍可启动，但 `FaceDetector` 会跳过检测并在日志中提示「模型文件未找到」。

### 2. 依赖清单（Maven）

`pom.xml` 已声明全部依赖，执行 `mvnw package` 时自动解析：

| 依赖 | 坐标 / 版本 | 用途 |
|------|-------------|------|
| JavaFX Controls / FXML / Media | `org.openjfx:javafx-*:17.0.6` | 桌面 GUI、布局、CSS、音效 |
| JavaCV (OpenCV) | `org.bytedeco:javacv-platform:1.5.10` | 摄像头采集、图像处理 |
| ONNX Runtime | `com.microsoft.onnxruntime:onnxruntime:1.17.0` | MediaPipe Face Mesh 推理（NHWC 输入） |
| Gson | `com.google.code.gson:gson:2.11.0` | `config.json` 序列化 / 反序列化 |
| JUnit 5 | `org.junit.jupiter:junit-jupiter:5.10.2`（test 作用域） | 单元测试 |

### 3. 安装模型文件（必需）

从 `models/README.md` 获取下载地址，将以下两个文件放入 `models/` 目录：

- `face_mesh.onnx` — MediaPipe Face Mesh ONNX 模型（478 个关键点）
- `haarcascade_frontalface_default.xml` — OpenCV Haar 级联人脸检测（多人脸检测必需）

```bash
# 目录结构应如下（模型文件必须存在，否则启动会跳过检测）
ls models/
# haarcascade_frontalface_default.xml   face_mesh.onnx   README.md
```

### 4. 安装方式

#### 方式一：Maven Wrapper（推荐，零额外安装）

项目根目录已包含 `mvnw`（Linux/macOS）与 `mvnw.cmd`（Windows），会自动下载匹配版本的 Maven：

```bash
# Linux / macOS
./mvnw clean package

# Windows
mvnw.cmd clean package
```

#### 方式二：系统 Maven

若已自行安装 Maven 3.8+，可直接使用 `mvn` 命令；未安装时参考以下安装方式：

```bash
# Ubuntu / Debian
sudo apt update && sudo apt install -y maven

# macOS（Homebrew）
brew install maven

# Windows（Chocolatey）
choco install maven

# 验证版本
mvn -version

# 编译打包
mvn clean package
```

> Windows 也可从 https://maven.apache.org/download.cgi 下载二进制包，解压后将 `bin` 目录加入 `PATH`。

#### 方式三（可选）：Docker 容器化运行

> 当前仓库**尚未提供** Dockerfile。下方给出一份适用于 **无界面（headless）+ 预录视频/网络摄像头** 场景的参考 Dockerfile，开发者可将其保存为项目根目录的 `Dockerfile` 后使用。桌面 GUI 需要额外配置 X11 转发，超出本指南范围。

```dockerfile
# 基于 Eclipse Temurin JDK 17
FROM eclipse-temurin:17-jdk

WORKDIR /app

# 复制 Maven Wrapper 与源码（模型文件需另行挂载或复制）
COPY .mvn mvnw pom.xml ./
COPY src ./src
COPY models ./models
COPY config.json ./

# 构建（跳过测试以加速镜像层；本地如需校验可去掉 -DskipTests）
RUN chmod +x mvnw && ./mvnw -q clean package -DskipTests

# 运行时需挂载摄像头设备，并传入视频源参数
ENTRYPOINT ["java", "-jar", "target/fatigue-detection-camera-1.0-SNAPSHOT.jar"]
```

构建与运行（摄像头设备映射需按宿主机调整）：

```bash
docker build -t fatigue-camera .
docker run --rm -v /dev/video0:/dev/video0 fatigue-camera
```

### 5. 安装后验证

```bash
# 编译是否通过（0 错误）
./mvnw compile

# 运行单元测试（EAR 计算 + 疲劳状态判定，共 4 个用例）
./mvnw test

# 启动应用（需先连接摄像头）
./mvnw javafx:run
```

预期：控制台打印 `[FaceDetector] 模型初始化完成 ✓` 与 `[App] 应用已启动`，主窗口出现摄像头画面与关键点叠加。

## 快速开始

> 完整的环境要求、依赖清单与多种安装方式（Maven Wrapper / 系统 Maven / 可选 Docker）见上文 [安装步骤](#安装步骤)。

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
  },
  "audio": {
    "enabled": true,
    "volume": 0.7
  },
  "ui": {
    "theme": "lavender",
    "animations": true
  },
  "source": "camera",
  "videoPath": "",
  "videoLoop": true,
  "exposure": {
    "enabled": true,
    "targetBrightness": 0.45,
    "kp": 0.02
  },
  "mar": {
    "threshold": 0.40,
    "consecutiveFrames": 15,
    "coolDownFrames": 90
  },
  "headpose": {
    "yawThreshold": 45.0,
    "pitchThreshold": 30.0,
    "rollThreshold": 45.0
  },
  "iris": {
    "enabled": true
  },
  "recognition": {
    "enabled": true,
    "threshold": 0.60
  },
  "database": {
    "url": "jdbc:postgresql://localhost:5432/fatigue",
    "user": "fatigue_app",
    "password": "changeme",
    "poolSize": 5
  },
  "session": {
    "autoSession": true
  },
  "agent": {
    "enabled": false,
    "provider": "openai",
    "apiKey": "",
    "model": "gpt-4o-mini",
    "baseUrl": "https://api.openai.com/v1",
    "prompt": "You are an AI assistant..."
  },
  "export": {
    "defaultPath": "./exports"
  },
  "debug": {
    "bypassOcclusion": false,
    "disableAutoExposure": false
  }
}
```

> 也可通过界面右上角 ⚙ 齿轮按钮打开设置面板，运行时修改参数并即时生效（无需重启）。

## 使用示例

以下示例演示核心 API 的典型用法，均基于包 `com.fatigue`。示例 1/2/4 可直接在 `src/test` 或独立 `main` 方法中运行；示例 3 需要在真实摄像头或预录视频环境下运行。

### 示例 1：计算 EAR（眼纵横比）

`EarCalculator` 根据单眼 6 个关键点计算 EAR。输入为 `FaceLandmarks.Point[]`，顺序为：P1 左眼角、P2 上眼睑1、P3 上眼睑2、P4 右眼角、P5 下眼睑1、P6 下眼睑2。

- **输入**：6 个像素坐标点（睁眼时上下眼睑距离较大）
- **输出**：`double` 类型 EAR 值，睁眼约 0.25–0.35，闭眼 < 0.2

```java
import com.fatigue.model.FaceLandmarks;
import com.fatigue.service.EarCalculator;

EarCalculator calculator = new EarCalculator();

// 模拟睁眼：6 个关键点
FaceLandmarks.Point[] openEye = {
    new FaceLandmarks.Point(10, 50),  // P1 左眼角
    new FaceLandmarks.Point(30, 35),  // P2 上眼睑1
    new FaceLandmarks.Point(50, 35),  // P3 上眼睑2
    new FaceLandmarks.Point(70, 50),  // P4 右眼角
    new FaceLandmarks.Point(50, 65),  // P5 下眼睑1
    new FaceLandmarks.Point(30, 65),  // P6 下眼睑2
};

double ear = calculator.calculateEar(openEye);
System.out.println("EAR = " + ear);   // 输出: EAR = 0.30（示例值，睁眼）
```

- `calculateAverageEar(landmarks)`：传入 `FaceLandmarks`，自动取左右眼中有效眼的均值；双眼都无效时返回 `-1`。
- `smoothEar(double[] earValues)`：对最近 N 帧 EAR 做滑动平均，抑制关键点抖动噪声。

### 示例 2：疲劳指数与状态判定

`FatigueJudge` 接收每帧 EAR，维护滑动窗口并输出 0–100 的疲劳指数与 `FatigueState` 状态。

- **输入**：每帧平滑后的 EAR 值（`double`）
- **输出**：`getFatigueIndex()` 返回 0–100 的疲劳指数；`getCurrentState()` 返回 `NORMAL` / `YELLOW` / `RED`

```java
import com.fatigue.service.FatigueJudge;
import com.fatigue.model.FatigueState;

FatigueJudge judge = new FatigueJudge();

// 模拟一帧序列：前 80 帧睁眼，后 20 帧闭眼（窗口 90）
for (int i = 0; i < 80; i++) {
    judge.update(0.30);   // 睁眼
}
for (int i = 0; i < 20; i++) {
    judge.update(0.15);   // 闭眼
}

double index = judge.getFatigueIndex();       // 输出: ~22.2（约 20/90 × 100）
FatigueState state = judge.getCurrentState(); // 输出: NORMAL（< 30）

System.out.println("疲劳指数=" + index + "，状态=" + state.getLabel());

// 无人脸时调用，使历史闭眼帧自然稀释，指数逐步归零
judge.onNoFaceDetected();

// 切换摄像头或重新校准时重置
judge.reset("camera switched");
```

> 阈值由 `config.json` 的 `fatigue.yellow` / `fatigue.red` 决定（默认 30 / 60），可在设置面板（⚙）或代码中通过 `AppConfig` 调整。

### 示例 3：人脸检测与关键点提取

`FaceDetector` 基于 ONNX Runtime 加载 Face Mesh 模型，从摄像头帧提取 478 个关键点。

- **输入**：JavaCV `Frame`（来自 `CameraService` 或 `OpenCVFrameGrabber`）
- **输出**：`FaceLandmarks`，含 478 个归一化关键点；无人脸或模型未加载时返回 `null`

```java
import com.fatigue.service.FaceDetector;
import com.fatigue.model.FaceLandmarks;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameGrabber;

// 1. 初始化（自动从 config.json 读取模型路径，并预热）
FaceDetector detector = new FaceDetector();
detector.init();   // 必须在 detect 之前调用

// 2. 从摄像头抓取一帧并检测
OpenCVFrameGrabber grabber = new OpenCVFrameGrabber(0);
grabber.setImageWidth(640);
grabber.setImageHeight(480);
grabber.start();

Frame frame = grabber.grab();
FaceLandmarks landmarks = detector.detect(frame);   // 单脸检测

if (landmarks != null) {
    // 遍历全部 478 个关键点（归一化坐标 0–1，乘以画面宽高得像素坐标）
    for (FaceLandmarks.Point p : landmarks.getAllPoints()) {
        int px = (int) (p.x() * landmarks.getImageWidth());
        int py = (int) (p.y() * landmarks.getImageHeight());
        // ... 在 Canvas 上绘制
    }

    // 直接获取左/右眼 EAR 所需的 6 个像素坐标
    FaceLandmarks.Point[] leftEye = landmarks.getLeftEyePoints();
    double ear = new EarCalculator().calculateAverageEar(landmarks);
    System.out.println("平均 EAR=" + ear);
}

// 多人脸检测（需 haarcascade_frontalface_default.xml）
java.util.List<FaceLandmarks> all = detector.detectAll(frame);

// 3. 释放原生资源（务必调用，避免内存泄漏）
detector.release();
grabber.stop();
grabber.release();
```

> 注意：`detect()` / `detectAll()` 涉及的 `Frame`、`Mat` 均为 JavaCV 原生对象，使用后需 `close()` / `release()`（详见 `CHANGELOG.md` 中原生内存修复记录）。

### 示例 4：读取运行时配置

`AppConfig` 为单例，从 `config.json` 读取参数，支持运行时热加载。

- **输入**：`config.json` 文件（不存在时自动生成默认配置）
- **输出**：各配置项的取值（`int` / `double` / `String`）

```java
import com.fatigue.config.AppConfig;

AppConfig config = AppConfig.getInstance();
config.load();   // 应用启动时调用一次

int cameraIndex  = config.getCameraIndex();      // 0
double earTh     = config.getEarThreshold();     // 0.2
int closedFrames = config.getEarClosedFrames();  // 8
int windowSize   = config.getWindowSize();       // 90
double yellow    = config.getFatigueYellow();    // 30.0
double red       = config.getFatigueRed();       // 60.0

// 运行时修改后写回磁盘并热加载
config.setEarThreshold(0.18);
config.save();
config.reload();
```

### 运行测试与示例

```bash
# 运行全部单元测试
./mvnw test

# 在 IDE 中：右键 EarCalculatorTest.java → Run
```

更多可运行示例见 `src/test/java/com/fatigue/EarCalculatorTest.java`。

## 风险与对策

| 风险 | 对策 |
|------|------|
| ~~MediaPipe Java 绑定不可用~~ | ✅ 已解决：改用 ONNX Runtime Java API + Face Mesh ONNX 模型，原生支持 NHWC 输入 |
| ~~摄像头 Frame → JavaFX Image 转换卡顿~~ | ✅ 已解决：FrameConverter 使用 PixelWriter + ByteBuffer 直接写 WritableImage，复用缓存避免每帧分配 |
| ~~不同光照下 EAR 误判~~ | ✅ 已解决：EarCalculator.smoothEar() 实现 5 帧滑动平均滤波，AppConfig 支持运行时调参 |
| ~~ONNX 模型 NCHW/NHWC 不兼容~~ | ✅ 已解决：从 OpenCV DNN 迁移至 ONNX Runtime Java API，原生支持 NHWC 输入布局 |
| ~~FaceDetector INPUT_SIZE 不一致~~ | ✅ 已解决：`INPUT_SIZE = 256` 与模型实际输入一致 |
| ~~答辩时摄像头不可用~~ | ✅ 已解决：VideoFileService 支持从视频文件加载，设置面板可切换摄像头/视频源 |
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
- [x] **UI 切换配色设计方案**（ppter 沈）— 5 套主题配色方案设计完成，见 `UI切换配色设计方案_疲劳监测系统.md`（薰衣草暖阳、深海静谧、森林清新、极简纯净、活力橙黄）
- [x] **答辩 PPT 大纲**（ppter 沈）— 13 页结构 + 演讲话术 + Q&A 预案，见 `答辩PPT大纲_疲劳监测系统.md`
- [x] **fat jar 打包验证**（designer 樊 + coder 李）— `mvn package` BUILD SUCCESS，shade plugin 签名排除 + ServicesResourceTransformer，Windows 启动验证通过（~766 MB，含全平台原生库）。**pom.xml 已新增 shade 过滤器排除 android 等移动端平台原生库，体积进一步缩减，待重新打包测量实际大小。**
- [x] **眼部轮廓不可见 bug 修复**（coder 李）— isValidEye() 接收像素坐标但期望归一化坐标，增加 normalizePoints() 辅助方法解决
- [x] **FaceDetector 原生内存泄漏修复**（coder 李）— RectVector.get() 在 GC 后返回悬挂指针，改为立即提取原始值并 close() 释放
- [x] **多人脸编号与监测列表**（coder 李）— 眼部矩形框显示 `#N EAR: x.xxx` 编号标签，右侧面板卡片式多脸监测列表（EAR 进度条 + 疲劳进度条 + 仪表环）
- [x] **齿轮设置面板**（coder 李）— SettingsDialog.java，运行时调参（模型路径、摄像头编号、EAR 阈值、滑窗大小、疲劳阈值等），读写 config.json，支持模型热切换
- [x] **后台运行（系统托盘）**（coder 李）— SystemTrayManager.java，AWT SystemTray + Swing JPopupMenu，窗口最小化时缩至托盘继续监测，中文正常显示
- [x] **离线演示模式**（designer 樊）— FrameSource 接口抽象 + VideoFileService 视频文件帧源，设置面板可切换摄像头/视频源
- [x] **遮挡提示优化**（designer 樊）— OcclusionHint 枚举 + 5 帧防抖，区分无人脸/眼部遮挡/画面质量差
- [ ] **UI 切换功能实现**（coder 李 + ppter 沈）— SettingsDialog 新增外观设置，支持 5 套主题实时切换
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

## 贡献指南

欢迎团队成员与协作者参与改进。请遵循以下工作流与规范，确保三人协作（designer 樊 / coder 李 / ppter 沈）有序进行。

### 开发工作流

1. 从 `develop` 分支切出特性 / 修复分支（见分支策略）。
2. 编码并补充必要的 Javadoc 与单元测试。
3. 本地验证：`mvn clean compile` 与 `mvn test` 均通过。
4. 若修改了接口、配置项或 UI，同步更新相关文档（`README.md` / `用户手册_疲劳监测系统.md` / `UI设计方案_疲劳监测系统.md` 等）。
5. 在 `CHANGELOG.md` 顶部追加一条变更记录（格式见下文）。
6. 提交（遵循提交信息规范）并发起 Pull Request 到 `develop`。
7. 至少一名其他成员 Code Review 通过后合并；`develop` 稳定后由负责人合并至 `main`。

### 编码规范

- **语言与版本**：Java 17，避免使用高于 17 的语法特性；源文件统一 UTF-8 编码。
- **包结构**：严格使用 `com.fatigue.{controller, service, model, config, util}`，新增类放入对应包。
- **注释与文档**：公开类 / 方法写 Javadoc；关键算法注明负责人【樊】/【李】；日志统一以 `[类名]` 前缀输出（如 `[FaceDetector]`）。
- **命名**：类名 `PascalCase`，方法 / 变量 `camelCase`，常量 `UPPER_SNAKE_CASE`。
- **资源管理**：JavaCV / ONNX 原生对象（`Frame`、`Mat`、`OrtSession` 等）必须 `close()` / `release()`，禁止持有悬挂指针（参考 `CHANGELOG.md` 内存修复记录）。
- **线程模型**：摄像头采集在独立线程，UI 更新统一通过 `Platform.runLater()`。
- **格式化**：缩进 4 空格，不使用 Tab；保持与现有代码风格一致。

### 分支策略

| 分支 | 用途 | 说明 |
|------|------|------|
| `main` | 稳定可发布版本 | 仅通过 PR 从 `develop` 合并，禁止直接推送 |
| `develop` | 集成开发分支 | 日常集成分支，所有特性最终汇入此处 |
| `feature/xxx` | 新功能 | 从 `develop` 切出，如 `feature/settings-dialog` |
| `fix/xxx` | Bug 修复 | 从 `develop` 切出，如 `fix/memory-leak` |
| `docs/xxx` | 文档更新 | 纯文档变更，如 `docs/readme-install` |

> 当前项目托管于 Gitee，使用 Gitee 的 Pull Request / Merge Request 机制；如迁移至 GitHub，流程一致。

### 提交信息规范

提交信息采用 **`类型(范围): 简述`** 格式，便于追溯变更：

```
<type>(<scope>): <subject>

[可选正文]
```

| type | 含义 |
|------|------|
| `feat` | 新功能 |
| `fix` | Bug 修复 |
| `docs` | 文档变更 |
| `refactor` | 重构（不改变外部行为） |
| `test` | 新增 / 修改测试 |
| `style` | 代码格式（不影响逻辑） |
| `chore` | 构建 / 依赖 / 杂项 |

示例：

```
feat(service): 新增多人脸 detectAll 推理
fix(detector): 修复 RectVector 原生指针悬挂导致的 JVM 崩溃
docs(readme): 补充安装步骤与使用示例
```

### Pull Request 流程

1. PR 标题清晰概括变更，描述中说明「做了什么 / 为什么 / 如何验证」。
2. 关联 `CHANGELOG.md` 对应记录（格式：`## 日期 · 标题`）。
3. 勾选自查清单：
   - [ ] `mvn clean compile` 通过
   - [ ] `mvn test` 全部通过
   - [ ] 新增公开 API 已写 Javadoc
   - [ ] 配置 / 接口变更已同步文档
   - [ ] 已在真机或预录视频下验证核心流程
4. 至少一名成员 Review 通过；`ppter 沈` 不参与代码评审，仅负责文档 / 演示。
5. 合并后删除特性分支（可选）。

> 评审重点：原生资源释放、JavaFX 线程安全、多人脸坐标映射正确性、阈值 / 参数改动对疲劳判定的影响。

## 许可证

本项目仅用于课程学习，不作商业用途。
[点击跳转github仓库](https://github.com/nouscow/fatigue-detection-camera-)