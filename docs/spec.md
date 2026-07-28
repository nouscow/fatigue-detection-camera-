# 技术规范 · 人物疲劳监测系统

> **版本**: v4  
> **最后更新**: 2026-07-28（项目结项）  
> **作者**: Team Emergency-Food  
> **状态**: 有效（已结项）

---

## 一、项目概述

### 1.1 系统简介

人物疲劳监测系统（Fatigue Detection System）是一个基于计算机视觉的实时疲劳检测与人脸识别桌面应用。系统通过摄像头实时采集面部图像，运用 EAR、MAR、头部姿态估计、虹膜检测等多维度算法综合判断疲劳状态，并支持多人脸同时检测与识别注册。

### 1.2 技术栈

| 技术 | 说明 | 版本 |
|------|------|------|
| Java | 主开发语言 | 17 (LTS) |
| JavaFX | UI 框架 | 17.0.6 |
| JavaCV (bytedeco) | 图像处理 / 摄像头采集 | 1.5.10 |
| ONNX Runtime | Face Mesh + ArcFace 推理 | 1.17.0 |
| Gson | JSON 配置序列化 | 2.11.0 |
| PostgreSQL + H2 | 主数据库 + 文件库降级 | 42.7.3 / 2.2.224 |
| HikariCP | 数据库连接池 | 5.1.0 |
| SLF4J + Logback | 日志框架 | 2.0.13 / 1.5.6 |
| Maven | 构建工具 | 3.9.6（内置 Wrapper） |
| JUnit 5 + Mockito | 单元测试 | 5.10.2 / 5.11.0 |
| SpotBugs + PMD + Spotless | 代码质量 | 4.8.5 / 3.23 / 2.43 |

---

## 二、系统架构

### 2.1 架构总览

```
摄像头采集 → 预处理 → 人脸检测 → 特征点提取 → 多维疲劳判断 → 命警/记录
                                          ↓
                                     人脸识别匹配
                                          ↓
                                    人脸注册/管理
```

### 2.2 核心处理流水线

```
┌─────────────┐    ┌──────────────┐    ┌──────────────┐
│  VideoInput  │───▶│  Preprocessor│───▶│  FaceDetector│
│  (摄像头)    │    │  (预处理)     │    │  (Haar/MediaPipe)│
└─────────────┘    └──────────────┘    └──────────────┘
                                              │
                                              ▼
┌─────────────┐    ┌──────────────┐    ┌──────────────┐
│  AlarmManager│◀───│ FatigueEngine│◀───│LandmarkDetect│
│  (告警输出)   │    │  (疲劳判定)   │    │(MediaPipe)  │
└─────────────┘    └──────────────┘    └──────────────┘
       │                                      │
       ▼                                      ▼
┌─────────────┐                       ┌──────────────┐
│  SessionLog │                       │ FaceRecognizer│
│  (会话记录)   │                       │  (ArcFace)    │
└─────────────┘                       └──────────────┘
```

### 2.3 包结构

```
com.fatigue/
├── App.java / Launcher.java
├── controller/
│   ├── MainController.java
│   ├── SettingsDialog.java
│   ├── SystemTrayManager.java
│   ├── SessionDetailDialog.java
│   ├── NotificationPopup.java
│   ├── AgentAdvisor.java
│   ├── FaceCardManager.java
│   ├── NetworkMonitor.java
│   ├── VideoRenderer.java
│   └── settings/ (11 files)
├── service/
│   ├── lifecycle/ (Lifecycle, Resettable, ServiceRegistry)
│   ├── alarm/ (AlarmHandler, SoundAlarmHandler, AlarmService)
│   ├── detection/ (FaceDetectionModel, MediaPipeFaceMeshModel)
│   ├── agent/ (AgentProviderFactory, OpenAiProviderFactory, PromptBuilder, DefaultPromptBuilder)
│   ├── audit/ (AuditEvent, AuditLogger)
│   ├── pipeline/ (DetectionPipeline, PipelineResult)
│   ├── EarCalculator.java, FatigueJudge.java
│   ├── MouthFeatureCalculator.java, HeadPoseEstimator.java, IrisTracker.java
│   ├── FaceDetectorService.java, FaceRecognitionService.java, PersonRegistry.java
│   ├── CameraService.java, VideoFileService.java, FrameSource.java
│   ├── AutoExposureService.java, SessionService.java
│   ├── AgentClient.java, AgentProvider.java, OpenAiCompatibleProvider.java
│   └── ... (27 files total)
├── model/ (FaceLandmarks, FaceQuality, FatigueState, OcclusionHint, FatigueReport, DetectionResult)
├── db/ (DatabaseManager, FaceDataRepository, AppConfigRepository, entity/)
├── config/ (AppConfig, Theme, ThemeManager)
├── exception/ (ErrorCode, BusinessException)
├── util/ (FrameConverter, LandmarkValidator, FileResolver, NetworkUtils, ModelFileManager)
└── tools/ (GenSounds)
```

---

## 三、核心算法

### 3.1 EAR 算法 (Eye Aspect Ratio)

```
          ||p2 - p6|| + ||p3 - p5||
EAR = ─────────────────────────────
              2 × ||p1 - p4||
```

睁眼时 EAR ≈ 0.25–0.35，闭眼时 < 0.2。

**源码实测参数（EMA 自适应方案）**：

| 参数 | 值 | 源码位置 |
|------|-----|----------|
| 固定阈值（fallback） | `DEFAULT_EAR_THRESHOLD = 0.2` | `AppConfig.java:58` |
| EMA 自适应 α（上升） | `BASELINE_ALPHA = 0.08` | `PerFaceEarProcessor.java:34` |
| EMA 自适应 α（下降） | `BASELINE_ALPHA × 0.6 = 0.048` | `PerFaceEarProcessor.java:105` |
| 校准帧数 | `CALIBRATION_FRAMES = 30` | `PerFaceEarProcessor.java:33` |
| 自适应阈值公式 | `max(基线 × 0.80, 0.2 × 0.8)` | `PerFaceEarProcessor.java:113-117` |
| 连续闭眼帧阈值 | `DEFAULT_EAR_CLOSED_FRAMES = 5` | `AppConfig.java:59` |
| EAR 有效范围 | `0.01 ~ 0.45` | `EarCalculator.java:225` |
| 尖峰抑制阈值 | `EAR_SPIKE_THRESHOLD = 0.18` | `EarCalculator.java:273` |

### 3.2 MAR 算法 (Mouth Aspect Ratio)

```
          ||p2 - p8|| + ||p3 - p7|| + ||p4 - p6||
MAR = ──────────────────────────────────────────
                    3 × ||p1 - p5||
```

| 参数 | 值 | 源码位置 |
|------|-----|----------|
| MAR 哈欠阈值 | 0.40 | `MouthFeatureCalculator.java` |
| 连续张嘴帧数 | 15 帧 | `MouthFeatureCalculator.java:46` |
| 哈欠冷却帧数 | 90 帧 | `MouthFeatureCalculator.java:52` |
| MAR 校准最小样本数 | 60 帧 | `MouthFeatureCalculator.java:34` |
| MAR 基线 α | 0.05 | `MouthFeatureCalculator.java:37` |

### 3.3 头部姿态估计

基于 6 个标准面部参考点的比值估计 yaw/pitch/roll，避免 solvePnP 相机标定依赖。

| 参数 | 值 |
|------|-----|
| yaw 映射范围 | ±90° |
| pitch 映射范围 | ±60° |
| roll 映射范围 | ±45° |

### 3.4 虹膜视线追踪

利用 MediaPipe 虹膜关键点（468-477）计算虹膜中心相对眼角的偏移 → gazeX/gazeY ∈ [-1,1]。头部姿态补偿系数 k=0.4。

### 3.5 疲劳综合指数

```
FatigueIndex = w1×EAR_score + w2×MAR_score + w3×HeadPose_score + w4×Iris_score
```

| 等级 | 指数范围 | 状态 | 响应 |
|------|----------|------|------|
| 0 | 0.0 – 0.3 | 清醒 | 无 |
| 1 | 0.3 – 0.5 | 轻微疲劳 | 状态栏提示 |
| 2 | 0.5 – 0.7 | 中度疲劳 | 通知弹窗 + 声音 |
| 3 | 0.7 – 1.0 | 重度疲劳 | 持续告警 + 自动截图 |

### 3.6 视频平滑与信号处理参数

| 参数 | 值 | 源码位置 |
|------|-----|----------|
| EAR 平滑窗口（min-filter） | 5 帧 | `PerFaceEarProcessor.java:27` |
| 疲劳指数滑动窗口 | 45 帧 | `AppConfig.java:60` |
| 人脸 bbox EMA α（边缘裁剪） | 0.2 | `FaceDetectorService.java:273` |
| 人脸 bbox EMA α（正常） | 0.4 | `FaceDetectorService.java:273` |
| 自动曝光 EMA α | 0.05 | `AutoExposureService.java:39` |
| 自动曝光死区 | 8.0 | `AutoExposureService.java:36` |
| 自动曝光最大调整量 | 80.0 | `AutoExposureService.java:42` |
| 检测管线最大丢失帧 | 20 帧 | `DetectionPipeline.java:143` |
| 实时处理帧率 TARGET_FPS | 12.0 | `CameraService.java:65` |

---

## 四、人脸识别算法

### 4.1 ArcFace 模型

| 参数 | 值 |
|------|-----|
| 输入尺寸 | 112 × 112 |
| 嵌入维度 | 512 |
| 预处理 | 归一化到 [-1, 1] |
| 推理引擎 | ONNX Runtime |
| 识别匹配阈值 | 0.65 |

### 4.2 多角度 embedding

`person_embeddings` 子表支持每人存储多角度 embedding，取最高相似度匹配。Pipeline 异步化：ArcFace 识别放入独立线程，检测+识别并行。

---

## 五、模型文件说明

| 文件名 | 大小 | 必需性 | 功能 |
|--------|------|--------|------|
| `face_mesh.onnx` | 5MB | **必需** | MediaPipe Face Mesh 478 点面部关键点提取 |
| `arcface.onnx` | 130MB | 可选 | ArcFace 人脸识别（512 维嵌入） |
| `mobilefacenet.onnx` | ~5MB | 可选 | MobileFaceNet 轻量人脸识别（128 维嵌入） |
| `haarcascade_frontalface_default.xml` | 940KB | 备用 | OpenCV Haar 正面人脸检测 |
| `haarcascade_profileface.xml` | 838KB | 备用 | OpenCV Haar 侧面人脸检测 |

程序启动时 `ModelFileManager` 自动下载缺失的模型（HTTPS，含主源与备源）。区域检测统一使用 Haar 级联分类器（正脸 + 侧面 + 镜像侧面），关键点由 MediaPipe Face Mesh 提供。

---

## 六、配置参数

### 6.1 config.json 完整内容

```json
{
  "camera": { "index": 0, "brightness": 0, "autoExposure": true, "source": "camera", "videoPath": "", "videoLoop": true },
  "model": { "path": "models/face_mesh.onnx" },
  "ear": { "threshold": 0.2, "closedFrames": 5 },
  "window": { "size": 45, "closeBehavior": "exit" },
  "fatigue": { "yellow": 30.0, "red": 60.0 },
  "face": { "lostTimeout": 180 },
  "alarm": { "sound": "audio/beep.wav", "trimStart": -1.0, "trimEnd": -1.0 },
  "notification": { "enabled": true },
  "agent": { "enabled": false, "endpoint": "", "model": "" },
  "database": {
    "enabled": true,
    "url": "jdbc:postgresql://localhost:5432/fatigue",
    "user": "fatigue",
    "password": "fatigue123",
    "maxPoolSize": 5,
    "fallbackUrl": "jdbc:h2:file:./data/fatigue;MODE=PostgreSQL"
  },
  "ui": { "theme": "LAVENDER" }
}
```

> `config.json` 由程序自动管理（`.gitignore` 忽略），首次运行自动生成。`database.fallbackUrl` 为 H2 文件库，已移除 `AUTO_SERVER=TRUE`。

### 6.2 实训参数确认

| 参数 | PPT/总报告值 | 源码实际值 |
|------|-------------|-----------|
| EAR 闭眼阈值 | 固定 0.2 | EMA 自适应（基线×0.80） |
| 实时帧率 | ≥15fps | **12fps** |
| 审计事件类型 | 15 种 | **20 种** |
| 主题套数 | 10 套 | **9 套** |
| 实训天数 | 21 天 | **20 天** |

---

## 七、UI 规范

### 7.1 设计理念

暖色调设计语言，薰衣草紫（Lavender）为核心强调色，暖白霜底色。三态颜色：薄荷#A8E6CF（正常）、浅琥珀#FFD3B6（轻度疲劳）、珊瑚粉#FF8B94（重度疲劳）。

### 7.2 主题列表（9 个）

| # | 枚举名 | 显示名称 | 主色 |
|---|--------|----------|------|
| 1 | LAVENDER | 薰衣草暖阳 | #C3AED6 |
| 2 | DARK | 简约清爽 | #0969DA |
| 3 | FOREST | 森林清新 | #66BB6A |
| 4 | MINIMAL | 极简纯净 | #616161 |
| 5 | SUNSHINE | 活力橙黄 | #FFB74D |
| 6 | TECHBLUE | 科技蓝境 | #2563EB |
| 7 | MORANDI | 莫兰迪灰粉 | #B4928E |
| 8 | CYBER | 赛博霓虹 | #161628 |
| 9 | ACCESSIBLE | 高对比无障碍 | #0057B7 |

### 7.3 布局

```
┌──────────────────────────────────────────────────┐
│  顶部工具栏 (Toolbar)                             │
│  [摄像头选择] [开始/停止] [设置] [截图] [最小化]   │
├───────────────────────┬──────────────────────────┤
│   视频预览区域         │   侧边面板                │
│   (Video Preview)     │   ├─ 实时数据             │
│                       │   ├─ 疲劳状态             │
│                       │   ├─ 人脸列表             │
│                       │   └─ AI 顾问 (可选)       │
├───────────────────────┴──────────────────────────┤
│  底部状态栏 (Status Bar)                          │
│  [摄像头状态] [检测状态] [疲劳等级] [FPS] [会话时长]│
└──────────────────────────────────────────────────┘
```

---

## 八、AI 智能体架构

### 8.1 四个核心 AI 智能体

| 智能体 | 技术 | 触发条件 |
|--------|------|----------|
| 人脸检测 | Haar 级联 + MediaPipe ONNX 本地推理 | 每帧 |
| 人脸识别 | ArcFace ONNX 本地推理 | 自适应调度（3~30帧/次） |
| 云端 AI 顾问 | OpenAI Compatible API 调用 | 疲劳状态首次进入红色 |
| 报警 | 声音/视觉 Handler 链 | 疲劳等级变化 |

### 8.2 调用链路

```
MainController.processFrame()
  → DetectionPipeline.processFrame()
    → FaceDetectorService.detectAll()        [人脸检测]
    → EarCalculator + FatigueJudge           [疲劳计算]
    → FaceRecognitionService (异步)          [人脸识别]
    → AgentClient.getAdviceAsync()           [云端AI，触发时]
    → AlarmService.dispatch()                [报警分发]
```

### 8.3 配置三级优先级

数据库 > `secrets.properties` > `config.json`

### 8.4 工厂模式扩展点

| 接口 | 当前实现 | 扩展示例 |
|------|---------|---------|
| `AgentProviderFactory` | `OpenAiProviderFactory` | 本地 LLM |
| `PromptBuilder` | `DefaultPromptBuilder` | 自定义提示词 |
| `AlarmHandler` | `SoundAlarmHandler` | 短信/振动/推送 |
| `FaceDetectionModel` | `MediaPipeFaceMeshModel` | YOLO-Face |
| `FrameSource` | `CameraService` / `VideoFileService` | RTSP 流 |

---

## 九、数据结构与数据库设计

### 9.1 E-R 图

```
┌──────────┐     1:N     ┌──────────┐     1:N     ┌──────────┐
│  Person  │────────────▶│ Session  │────────────▶│  Record  │
│ (人员)    │             │ (会话)    │             │ (检测记录) │
└──────────┘             └──────────┘             └──────────┘
     │
     │ 1:N
     ▼
┌──────────────────┐
│ person_embeddings │
│ (多角度embedding) │
└──────────────────┘
```

### 9.2 表结构

```sql
CREATE TABLE persons (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    employee_id VARCHAR(50),
    face_embedding BYTEA,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE person_embeddings (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    person_id BIGINT NOT NULL,
    embedding BYTEA NOT NULL,
    angle_label VARCHAR(50),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (person_id) REFERENCES persons(id) ON DELETE CASCADE
);

CREATE TABLE sessions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    person_id BIGINT,
    start_time TIMESTAMP,
    end_time TIMESTAMP,
    max_fatigue DOUBLE,
    avg_fatigue DOUBLE,
    total_frames INT,
    blink_count INT,
    FOREIGN KEY (person_id) REFERENCES persons(id)
);

CREATE TABLE records (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    timestamp TIMESTAMP,
    ear_value DOUBLE,
    fatigue_index DOUBLE,
    is_eyes_closed BOOLEAN,
    FOREIGN KEY (session_id) REFERENCES sessions(id)
);
```

---

## 十、开发规范

### 10.1 设计原则

| 原则 | 说明 |
|------|------|
| **SOLID** | 单一职责、开闭原则、里氏替换、接口隔离、依赖倒置 |
| **KISS** | 保持简单，避免过度设计 |
| **DRY** | 不重复自己 |

### 10.2 代码风格

- 缩进：4 空格，行宽：120 字符
- 命名：camelCase（变量/方法），PascalCase（类），UPPER_SNAKE_CASE（常量）
- 日志：统一 SLF4J + Logback，禁止 `System.out.println`
- 资源管理：JavaCV / ONNX 原生对象必须 `close()` / `release()`
- 线程模型：摄像头采集独立线程，UI 更新通过 `Platform.runLater()`

### 10.3 分支策略

| 分支 | 用途 |
|------|------|
| `main` | 稳定发布版本 |
| `develop` | 集成开发主线 |
| `feature/*` | 新功能 |
| `fix/*` | Bug 修复 |

---

## 十一、已知问题与风险

### 11.1 已修复的关键 Bug

| Bug | 问题 | 修复 |
|-----|------|------|
| Bug 1 | 仰视/俯视关键点误跳 | D6 眼部位置校验 + 时序一致性检查 |
| Bug 2 | 半脸出画 + 眼睛轮廓脱离 | 质心欧氏距离 + 三档轮廓渲染 |
| Bug 3 | 鼻孔误检为第二只眼 | 左右眼水平对称约束 + 鼻翼三点质心 |
| Bug 5 | SCRFD 检测框尺寸异常 | MIN_FACE_SIZE = 30 过滤 |
| Bug 6 | Settings 保存后 MediaPipe 崩溃 | 固定 MODEL_PATH 常量 |
| Bug 7 | AI 模型切换无效 | saveToConfig 同步写入数据库 |
| Bug 8 | 智能体无用户提示 | showThinking() + ProgressIndicator |
| Bug 10 | 历史会话 person_id 为 NULL | updateIdentifiedPerson 逻辑修复 |

### 11.2 已知限制

| 问题 | 影响 | 状态 |
|------|------|------|
| 低光照检测率下降 | 检测精度降低 | 已启用自动曝光缓解 |
| 佩戴眼镜 EAR 不准确 | 闭眼检测偏差 | 已知限制 |
| 半脸出画眼眶消失 | 可见眼框应保持显示 | 几何缺失，检测器能力边界 |
| PostgreSQL 运行时无重连 | 数据持久化不一致 | H2 降级可用 |
| 30° 大角度人脸消失 | 检测器能力边界 | EMA 无法恢复 |
| 手掌/口罩遮挡 | 疲劳检测失效 | 检测器能力边界 |

### 11.3 技术风险

| 风险 | 缓解措施 |
|------|----------|
| OpenCV JNI 版本不兼容 | 锁定 JavaCV 1.5.10 |
| MediaPipe 模型缺失 | 启动时校验，降级为无虹膜模式 |
| 内存泄漏（OpenCV Mat） | try-with-resources，定期 release() |
| Windows 高 DPI 缩放 | 启用 JavaFX 高 DPI 支持 |

---

> **文档结束** · 版本 v4 · 2026-07-28（项目结项） · Team Emergency-Food
