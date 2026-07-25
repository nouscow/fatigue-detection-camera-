# 技术规范 · 人物疲劳监测系统

> **版本**: v3  
> **最后更新**: 2026-07-24  
> **作者**: Team Emergency-Food  
> **状态**: 有效

---

## 一、项目概述 (Project Overview)

### 1.1 系统简介

人物疲劳监测系统（Fatigue Detection System）是一个基于计算机视觉的实时疲劳检测与人脸识别桌面应用。系统通过摄像头实时采集面部图像，运用 EAR（Eye Aspect Ratio）、MAR（Mouth Aspect Ratio）、头部姿态估计、虹膜检测等多维度算法综合判断疲劳状态，并支持多人脸同时检测与识别注册。

### 1.2 技术栈

| 技术 | 说明 | 版本 |
|------|------|------|
| Java | 主开发语言 | 17 (LTS) |
| JavaFX | UI 框架 | 17.0.6 |
| JavaCV (bytedeco，内含 OpenCV) | 图像处理 / 摄像头采集 | 1.5.10 |
| ONNX Runtime | Face Mesh + ArcFace 推理 | 1.17.0 |
| Gson | JSON 配置序列化 | 2.11.0 |
| PostgreSQL + H2 | 主数据库 + 文件库降级 | 42.7.3 / 2.2.224 |
| HikariCP | 数据库连接池 | 5.1.0 |
| SLF4J + Logback | 日志框架 | 2.0.13 / 1.5.6 |
| Maven | 构建工具 | 3.9.6（内置 Wrapper） |

### 1.3 Maven 核心依赖

```xml
<dependencies>
    <dependency>
        <groupId>org.openjfx</groupId>
        <artifactId>javafx-controls</artifactId>
        <version>17.0.6</version>
    </dependency>
    <dependency>
        <groupId>org.bytedeco</groupId>
        <artifactId>javacv-platform</artifactId>
        <version>1.5.10</version>
    </dependency>
    <dependency>
        <groupId>com.microsoft.onnxruntime</groupId>
        <artifactId>onnxruntime</artifactId>
        <version>1.17.0</version>
    </dependency>
    <dependency>
        <groupId>com.google.code.gson</groupId>
        <artifactId>gson</artifactId>
        <version>2.11.0</version>
    </dependency>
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
</dependencies>
```

---

## 二、系统架构 (System Architecture)

### 2.1 架构总览

系统采用分层架构设计，核心流程为：

```
摄像头采集 → 预处理 → 人脸检测 → 特征点提取 → 多维疲劳判断 → 告警/记录
                                          ↓
                                     人脸识别匹配
                                          ↓
                                    人脸注册/管理
```

### 2.2 核心处理流水线 (Core Pipeline)

```
┌─────────────┐    ┌──────────────┐    ┌──────────────┐
│  VideoInput  │───▶│  Preprocessor│───▶│  FaceDetector│
│  (摄像头)    │    │  (预处理)     │    │  (OpenCV/DNN)│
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
│  SessionLog │                       │  FaceRecognizer│
│  (会话记录)   │                       │  (ArcFace)    │
└─────────────┘                       └──────────────┘
```

### 2.3 包结构 (Package Structure)

> 以下为实际代码结构，与 `README.md` 目录结构章节一致。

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
│   └── settings/
│       ├── SettingsPanel.java
│       ├── SettingsContext.java
│       ├── SettingsUtils.java
│       ├── PanelSaveResult.java
│       ├── DetectionPanel.java
│       ├── AlarmPanel.java
│       ├── ProfilePanel.java
│       ├── AgentPanel.java
│       ├── DemoPanel.java
│       ├── NotificationPanel.java
│       └── AudioTrimDialog.java
├── service/
│   ├── lifecycle/
│   │   ├── Lifecycle.java
│   │   ├── Resettable.java
│   │   └── ServiceRegistry.java
│   ├── alarm/
│   │   ├── AlarmHandler.java
│   │   ├── SoundAlarmHandler.java
│   │   └── AlarmService.java
│   ├── detection/
│   │   ├── FaceDetectionModel.java
│   │   └── MediaPipeFaceMeshModel.java
│   ├── agent/
│   │   ├── AgentProviderFactory.java
│   │   ├── OpenAiProviderFactory.java
│   │   ├── PromptBuilder.java
│   │   └── DefaultPromptBuilder.java
│   ├── audit/
│   │   ├── AuditEvent.java
│   │   └── AuditLogger.java
│   ├── pipeline/
│   │   ├── DetectionPipeline.java
│   │   └── PipelineResult.java
│   ├── EarCalculator.java
│   ├── FatigueJudge.java
│   ├── MouthFeatureCalculator.java
│   ├── HeadPoseEstimator.java
│   ├── IrisTracker.java
│   ├── FaceDetectorService.java
│   ├── FaceRecognitionService.java
│   ├── PersonRegistry.java
│   ├── CameraService.java
│   ├── VideoFileService.java
│   ├── FrameSource.java
│   ├── AutoExposureService.java
│   ├── FrameProcessingService.java
│   ├── FrameProcessingResult.java
│   ├── DemoService.java
│   ├── DataExportService.java
│   ├── SessionService.java
│   ├── AgentClient.java
│   ├── AgentProvider.java
│   ├── AgentException.java
│   └── OpenAiCompatibleProvider.java
├── model/
│   ├── FaceLandmarks.java
│   ├── FaceQuality.java
│   ├── FatigueState.java
│   ├── OcclusionHint.java
│   ├── FatigueReport.java
│   └── DetectionResult.java
├── db/
│   ├── DatabaseManager.java
│   ├── FaceDataRepository.java
│   ├── AppConfigRepository.java
│   └── entity/
│       ├── Person.java
│       ├── Session.java
│       └── Record.java
├── config/
│   ├── AppConfig.java
│   ├── Theme.java
│   └── ThemeManager.java
├── exception/
│   ├── ErrorCode.java
│   └── BusinessException.java
├── util/
│   ├── FrameConverter.java
│   ├── LandmarkValidator.java
│   ├── FileResolver.java
│   ├── NetworkUtils.java
│   └── ModelFileManager.java
└── tools/
    └── GenSounds.java
```

---

## 三、核心算法 (Core Algorithms)

### 3.1 EAR 算法 (Eye Aspect Ratio)

EAR 用于检测眼部闭合程度，是疲劳判断的核心指标之一。

**计算公式**：

```
          ||p2 - p6|| + ||p3 - p5||
EAR = ─────────────────────────────
              2 × ||p1 - p4||
```

其中 p1–p6 为眼部 6 个特征点（水平 2 点 + 垂直 4 点）。

**判定逻辑**：

| 参数 | 说明 | 默认值 |
|------|------|--------|
| `earThreshold` | EAR 低于此值视为闭眼 | 0.21 |
| `earConsecFrames` | 连续闭眼帧数超过此值触发告警 | 20 |
| `earBlinkMinDuration` | 最短有效眨眼时间 (ms) | 150 |
| `earBlinkMaxDuration` | 最长有效眨眼时间 (ms) | 400 |

### 3.2 MAR 算法 (Mouth Aspect Ratio)

MAR 用于检测打哈欠行为。

**计算公式**：

```
          ||p2 - p8|| + ||p3 - p7|| + ||p4 - p6||
MAR = ──────────────────────────────────────────
                    3 × ||p1 - p5||
```

**判定逻辑**：

| 参数 | 说明 | 默认值 |
|------|------|--------|
| `marThreshold` | MAR 高于此值视为张嘴 | 0.55 |
| `marConsecFrames` | 连续张嘴帧数超过此值触发告警 | 15 |
| `yawnMinDuration` | 哈欠最短持续时间 (ms) | 1000 |

### 3.3 头部姿态估计 (Head Pose Estimation)

通过 solvePnP 从面部特征点估算欧拉角（pitch, yaw, roll）。

**判定逻辑**：

| 参数 | 说明 | 默认值 |
|------|------|--------|
| `headPitchThreshold` | 俯仰角阈值 (°) | 15.0 |
| `headYawThreshold` | 偏航角阈值 (°) | 15.0 |
| `headRollThreshold` | 翻滚角阈值 (°) | 15.0 |
| `headPoseConsecFrames` | 异常姿态连续帧阈值 | 15 |

### 3.4 虹膜检测 (Iris Detection)

利用 MediaPipe Face Mesh 的虹膜特征点（478–497）检测视线偏移和眨眼。

**判定逻辑**：

| 参数 | 说明 | 默认值 |
|------|------|--------|
| `irisGazeThreshold` | 视线偏移阈值 | 0.08 |
| `irisClosedThreshold` | 虹膜遮挡比例阈值 | 0.35 |

### 3.5 疲劳综合指数 (Fatigue Index)

综合多维指标计算疲劳等级。

```
FatigueIndex = w1 × EAR_score + w2 × MAR_score + w3 × HeadPose_score + w4 × Iris_score
```

**疲劳等级映射**：

| 等级 | 指数范围 | 状态 | 响应 |
|------|----------|------|------|
| 0 | 0.0 – 0.3 | 清醒 (Alert) | 无 |
| 1 | 0.3 – 0.5 | 轻微疲劳 (Mild) | 状态栏提示 |
| 2 | 0.5 – 0.7 | 中度疲劳 (Moderate) | 通知弹窗 + 声音 |
| 3 | 0.7 – 1.0 | 重度疲劳 (Severe) | 持续告警 + 自动截图 |

### 3.6 多人脸检测 (Multi-Face Detection)

系统支持同时检测和追踪多张人脸：

- 每个检测到的人脸分配唯一 ID
- 每张人脸独立维护疲劳状态
- 人脸丢失后保留 30 帧后清除
- 使用匈牙利算法进行帧间人脸匹配（基于欧氏距离）

---

## 四、人脸识别算法 (Face Recognition)

### 4.1 ArcFace 模型

系统采用 ArcFace 模型进行人脸识别，模型以 ONNX 格式加载。

| 参数 | 值 |
|------|-----|
| 输入尺寸 | 112 × 112 |
| 嵌入维度 | 512 |
| 预处理 | 归一化到 [-1, 1] |
| 推理引擎 | ONNX Runtime |

### 4.2 特征提取流程

```
原始人脸图像
    │
    ▼
对齐与裁剪 (112×112)
    │
    ▼
预处理 (BGR→RGB, 归一化)
    │
    ▼
ONNX Runtime 推理
    │
    ▼
L2 归一化 → 512 维嵌入向量
```

### 4.3 人脸注册 (Face Registration)

| 参数 | 说明 | 默认值 |
|------|------|--------|
| `recognitionThreshold` | 识别匹配阈值 | 0.65 |
| `minRegistrationSamples` | 最少注册样本数 | 3 |
| `maxRegistrationSamples` | 最多注册样本数 | 10 |
| `embeddingAveraging` | 嵌入向量平均策略 | L2-normalized mean |

### 4.4 人脸比对

- 使用余弦相似度（余弦距离 = 1 - 余弦相似度）进行匹配
- 匹配阈值可在设置中调整（`recognitionThreshold`）
- 低于阈值的匹配视为"陌生人"

---

## 五、配置参数 (Configuration)

### 5.1 config.json 完整内容

```json
{
  "detection": {
    "cameraIndex": 0,
    "frameWidth": 640,
    "frameHeight": 480,
    "fps": 30,
    "detectionInterval": 100,
    "minFaceSize": 30,
    "maxFaces": 10,
    "confidenceThreshold": 0.5
  },
  "ear": {
    "threshold": 0.21,
    "consecFrames": 20,
    "blinkMinDuration": 150,
    "blinkMaxDuration": 400
  },
  "mar": {
    "threshold": 0.55,
    "consecFrames": 15,
    "yawnMinDuration": 1000
  },
  "headpose": {
    "pitchThreshold": 15.0,
    "yawThreshold": 15.0,
    "rollThreshold": 15.0,
    "consecFrames": 15
  },
  "iris": {
    "gazeThreshold": 0.08,
    "closedThreshold": 0.35,
    "enabled": true
  },
  "fatigue": {
    "weights": {
      "ear": 0.35,
      "mar": 0.20,
      "headpose": 0.25,
      "iris": 0.20
    },
    "mildThreshold": 0.3,
    "moderateThreshold": 0.5,
    "severeThreshold": 0.7,
    "stateHoldFrames": 30
  },
  "alarm": {
    "enabled": true,
    "soundPath": "resources/sounds/alert.wav",
    "volume": 0.8,
    "cooldownSeconds": 10,
    "maxContinuousSeconds": 60,
    "trimStart": 0,
    "trimEnd": 0
  },
  "recognition": {
    "enabled": true,
    "modelPath": "models/arcface.onnx",
    "threshold": 0.65,
    "minSamples": 3,
    "maxSamples": 10,
    "embeddingDim": 512
  },
  "session": {
    "autoSave": true,
    "screenshotOnAlert": true,
    "screenshotDir": "screenshots",
    "logDir": "logs",
    "maxSessionHours": 8
  },
  "agent": {
    "enabled": false,
    "apiKey": "",
    "model": "gpt-4",
    "baseUrl": "https://api.openai.com/v1",
    "systemPrompt": "你是一个疲劳检测系统的智能顾问。",
    "maxTokens": 1024,
    "temperature": 0.7
  },
  "notification": {
    "enabled": true,
    "position": "top-right",
    "durationMs": 5000,
    "maxVisible": 3
  },
  "ui": {
    "theme": "DEFAULT",
    "language": "zh_CN",
    "minimizeToTray": true,
    "startMinimized": false,
    "showAgentPanel": false
  },
  "database": {
    "enabled": true,
    "url": "jdbc:postgresql://localhost:5432/fatigue",
    "user": "fatigue",
    "password": "fatigue123",
    "maxPoolSize": 5,
    "fallbackUrl": "jdbc:h2:file:./data/fatigue;MODE=PostgreSQL"
  }
}
```

> 注：以上为配置样例。实际运行时由 `AppConfig.generateDefaultConfig()` 自动生成 `config.json`（已被 `.gitignore` 忽略），字段分组可能与样例略有差异（如采用 `camera` / `model` / `window` / `face` 等分组），以首次运行生成的文件为准。`database.fallbackUrl` 为 H2 文件库（`MODE=PostgreSQL`），已移除 `AUTO_SERVER=TRUE`。

### 5.2 参数说明

| 类别 | 参数 | 说明 | 类型 | 范围 |
|------|------|------|------|------|
| detection | cameraIndex | 摄像头索引 | int | 0–10 |
| detection | frameWidth | 帧宽度 | int | 320–1920 |
| detection | frameHeight | 帧高度 | int | 240–1080 |
| detection | fps | 帧率 | int | 15–60 |
| detection | detectionInterval | 检测间隔 (ms) | int | 50–500 |
| detection | minFaceSize | 最小人脸尺寸 (px) | int | 20–100 |
| detection | maxFaces | 最大检测人脸数 | int | 1–20 |
| detection | confidenceThreshold | 置信度阈值 | double | 0.1–1.0 |
| ear | threshold | EAR 闭眼阈值 | double | 0.10–0.40 |
| ear | consecFrames | 连续闭眼帧数 | int | 5–60 |
| mar | threshold | MAR 张嘴阈值 | double | 0.30–0.80 |
| mar | consecFrames | 连续张嘴帧数 | int | 5–30 |
| headpose | pitchThreshold | 俯仰角阈值 | double | 5.0–30.0 |
| headpose | yawThreshold | 偏航角阈值 | double | 5.0–30.0 |
| headpose | rollThreshold | 翻滚角阈值 | double | 5.0–30.0 |
| iris | gazeThreshold | 视线偏移阈值 | double | 0.02–0.15 |
| iris | closedThreshold | 虹膜遮挡阈值 | double | 0.20–0.50 |
| fatigue | weights.* | 各维度权重 | double | 0.0–1.0 |
| alarm | cooldownSeconds | 告警冷却时间 (s) | int | 5–60 |
| alarm | trimStart | 声音裁剪起始位置 (ms) | int | ≥0 |
| alarm | trimEnd | 声音裁剪结束位置 (ms) | int | ≥0 |
| recognition | threshold | 人脸匹配阈值 | double | 0.30–0.90 |

---

## 七、UI 规范 (UI Specification)

### 7.1 配色方案

主色调基于 Material Design 3 风格，支持明暗两种模式。

| 元素 | 亮色值 | 暗色值 |
|------|--------|--------|
| Primary | `#1565C0` | `#90CAF9` |
| Secondary | `#00897B` | `#80CBC4` |
| Background | `#FAFAFA` | `#121212` |
| Surface | `#FFFFFF` | `#1E1E1E` |
| Error | `#D32F2F` | `#EF5350` |
| On Primary | `#FFFFFF` | `#000000` |
| On Background | `#212121` | `#E0E0E0` |

### 7.2 主题列表（9 个主题）

| # | 主题名 | 主色调 | 说明 |
|---|--------|--------|------|
| 1 | DEFAULT | `#1565C0` | 默认蓝 |
| 2 | OCEAN | `#0277BD` | 海洋蓝 |
| 3 | FOREST | `#2E7D32` | 森林绿 |
| 4 | SUNSET | `#E65100` | 日落橙 |
| 5 | LAVENDER | `#7B1FA2` | 薰衣草紫 |
| 6 | ROSE | `#C62828` | 玫瑰红 |
| 7 | MINT | `#00695C` | 薄荷绿 |
| 8 | AMBER | `#F57F17` | 琥珀黄 |
| 9 | CHARCOAL | `#424242` | 炭灰 |

### 7.3 布局

```
┌──────────────────────────────────────────────────┐
│  顶部工具栏 (Toolbar)                             │
│  [摄像头选择] [开始/停止] [设置] [截图] [最小化]   │
├───────────────────────┬──────────────────────────┤
│                       │                          │
│   视频预览区域         │   侧边面板                │
│   (Video Preview)     │   ├─ 实时数据             │
│                       │   ├─ 疲劳状态             │
│                       │   ├─ 人脸列表             │
│                       │   └─ AI 顾问 (可选)       │
│                       │                          │
├───────────────────────┴──────────────────────────┤
│  底部状态栏 (Status Bar)                          │
│  [摄像头状态] [检测状态] [疲劳等级] [FPS] [会话时长]│
└──────────────────────────────────────────────────┘
```

### 7.4 人脸识别 UI

- 人脸卡片显示头像缩略图、姓名、匹配分数
- 未注册人脸显示为"未知 #1"，带注册按钮
- 注册流程：采集 3–10 张样本 → 生成嵌入 → 存入数据库
- 人脸管理页面支持查看、重命名、删除已注册人脸

---

## 八、文件结构 (File Structure)

```
fatigue-detection/
├── pom.xml
├── README.md
├── config.json
├── .gitignore
├── docs/
│   └── spec.md
├── models/
│   ├── scrfd_500m.onnx                      # SCRFD 500M 端到端人脸检测（主区域检测器，~2.5MB，启动必下载）
│   ├── face_mesh.onnx                       # MediaPipe Face Mesh（478 关键点，关键点引擎，主模型）
│   ├── arcface.onnx                         # ArcFace 人脸识别（512 维嵌入，~130MB）
│   ├── haarcascade_frontalface_default.xml  # OpenCV Haar 正脸级联（SCRFD 不可用时的区域检测兜底）
│   └── haarcascade_profileface.xml          # OpenCV Haar 侧脸级联（区域检测兜底）
│   # 注：SCRFDModel 已接入运行路径——FaceDetectorService 默认以 SCRFD 做区域检测，
│   # 关键点由 MediaPipe Face Mesh 提供；SCRFD 加载失败自动回退 MediaPipe + Haar。
├── resources/
│   ├── sounds/
│   │   ├── alert.wav
│   │   ├── warning.wav
│   │   └── severe.wav
│   ├── icons/
│   │   ├── app_icon.png
│   │   ├── camera.png
│   │   ├── settings.png
│   │   └── tray_icon.png
│   └── faces/
│       └── (注册人脸嵌入缓存)
├── screenshots/
├── logs/
├── data/
│   └── faces.db
├── src/
│   └── main/
│       ├── java/
│       │   └── com/fatigue/
│       │       ├── FatigueApp.java
│       │       ├── controller/
│       │       │   ├── MainController.java
│       │       │   ├── SettingsDialog.java
│       │       │   ├── SystemTrayManager.java
│       │       │   ├── SessionDetailDialog.java
│       │       │   ├── NotificationPopup.java
│       │       │   ├── AgentAdvisor.java
│       │       │   ├── FaceCardManager.java
│       │       │   ├── NetworkMonitor.java
│       │       │   ├── VideoRenderer.java
│       │       │   └── settings/
│       │       │       ├── DetectionPanel.java
│       │       │       ├── AlarmPanel.java
│       │       │       ├── ProfilePanel.java
│       │       │       ├── AgentPanel.java
│       │       │       ├── DemoPanel.java
│       │       │       ├── NotificationPanel.java
│       │       │       ├── AudioTrimDialog.java
│       │       │       ├── SettingsContext.java
│       │       │       ├── SettingsUtils.java
│       │       │       └── PanelSaveResult.java
│       │       ├── service/
│       │       │   ├── lifecycle/
│       │       │   │   ├── DetectionService.java
│       │       │   │   ├── SessionManager.java
│       │       │   │   └── LifecycleManager.java
│       │       │   ├── alarm/
│       │       │   │   ├── AlarmManager.java
│       │       │   │   ├── SoundPlayer.java
│       │       │   │   └── AlertLevel.java
│       │       │   ├── detection/
│       │       │   │   ├── FaceDetector.java
│       │       │   │   ├── LandmarkDetector.java
│       │       │   │   ├── EarCalculator.java
│       │       │   │   ├── MarCalculator.java
│       │       │   │   ├── HeadPoseEstimator.java
│       │       │   │   ├── IrisDetector.java
│       │       │   │   └── FatigueIndexCalculator.java
│       │       │   └── agent/
│       │       │       ├── AgentService.java
│       │       │       └── AdvisorPromptBuilder.java
│       │       ├── model/
│       │       │   ├── FaceInfo.java
│       │       │   ├── FatigueState.java
│       │       │   ├── SessionRecord.java
│       │       │   ├── FaceEmbedding.java
│       │       │   ├── DetectionConfig.java
│       │       │   ├── AlertConfig.java
│       │       │   ├── AgentConfig.java
│       │       │   └── Theme.java
│       │       ├── db/
│       │       │   ├── DatabaseManager.java
│       │       │   ├── FaceRepository.java
│       │       │   └── SessionRepository.java
│       │       ├── config/
│       │       │   ├── ConfigManager.java
│       │       │   └── Constants.java
│       │       ├── util/
│       │       │   ├── MatUtils.java
│       │       │   ├── ImageUtils.java
│       │       │   ├── MathUtils.java
│       │       │   └── PlatformUtils.java
│       │       ├── exception/
│       │       │   ├── CameraException.java
│       │       │   ├── ModelLoadException.java
│       │       │   └── ConfigException.java
│       │       └── tools/
│       │           ├── CameraEnumerator.java
│       │           └── PerformanceMonitor.java
│       └── resources/
│           └── fxml/
│               ├── main_view.fxml
│               ├── settings_dialog.fxml
│               ├── detection_panel.fxml
│               ├── alarm_panel.fxml
│               ├── profile_panel.fxml
│               ├── agent_panel.fxml
│               ├── demo_panel.fxml
│               └── notification_panel.fxml
└── target/
    ├── classes/
    └── fatigue-detection-1.0.jar
```

---

## 九、开发规范 (Development Standards)

### 9.1 设计原则

| 原则 | 说明 |
|------|------|
| **SOLID** | 单一职责、开闭原则、里氏替换、接口隔离、依赖倒置 |
| **KISS** | 保持简单，避免过度设计 |
| **DRY** | 不重复自己，公共逻辑提取为工具类或服务 |

### 9.2 Git 提交规范

```
<type>(<scope>): <description>

[optional body]
[optional footer]
```

**Type 类型**：
- `feat`: 新功能
- `fix`: 修复 bug
- `docs`: 文档
- `style`: 格式（不影响代码运行）
- `refactor`: 重构
- `test`: 测试
- `chore`: 构建/工具变更

### 9.3 AI 开发标准

- 生成代码必须通过编译和类型检查
- 新增公共方法必须包含 Javadoc 注释
- 算法相关代码必须附带公式说明
- 配置项变更必须同步更新 config.json 和本文档
- 模型文件不纳入版本控制（通过 .gitignore 排除）

### 9.4 代码风格

- 缩进：4 空格
- 行宽：120 字符
- 命名：camelCase（变量/方法），PascalCase（类），UPPER_SNAKE_CASE（常量）
- 空行：方法之间 1 空行，类之间 2 空行
- import：禁止使用 `*` 通配符

### 9.5 分支策略

- `main`: 稳定发布版本
- `develop`: 开发主线
- `feature/*`: 功能分支
- `fix/*`: 修复分支
- `release/*`: 发布准备分支

---

## 十、已知问题与风险 (Known Issues)

### 10.1 已知问题

| ID | 问题描述 | 严重性 | 状态 |
|----|----------|--------|------|
| KI-001 | 低光照环境下人脸检测成功率下降 | 低 | 已修复（自动曝光 + 识别帧亮度补偿） |
| KI-002 | 佩戴眼镜时 EAR 计算可能不准确 | 中 | 已知限制 |
| KI-003 | 多人脸场景下 ID 切换频繁 | 低 | 已优化（多脸 pitch 修复） |
| KI-004 | ONNX 模型首次加载耗时较长（~2s） | 低 | 已知限制 |
| KI-005 | 部分 USB 摄像头在 Linux 下无法枚举 | 中 | 已知限制（建议使用 V4L2 兼容驱动） |
| KI-006 | 摄像头画质过差（模糊/低对比度）导致识别精度过低 | 中 | 已修复（质量评估增加图像画质检查） |
| KI-007 | 人脸识别降频期间画质波动导致缓存结果过时 | 低 | 已修复（质量下降时自动失效缓存重新识别） |

### 10.2 技术风险

| 风险 | 影响 | 缓解措施 |
|------|------|----------|
| OpenCV JNI 版本不兼容 | 无法启动 | 锁定 JavaCV 1.5.10（bytedeco 内置 OpenCV），CI 固定测试 |
| MediaPipe 模型文件缺失 | 虹膜检测失败 | 启动时校验模型完整性，降级为无虹膜模式 |
| 内存泄漏（JavaFX + OpenCV Mat） | OOM | 使用 try-with-resources，定期调用 Mat.release() |
| 摄像头被其他程序占用 | 无法初始化 | 提供摄像头释放和重试机制 |
| Windows 高 DPI 缩放导致 UI 变形 | 显示异常 | 启用 JavaFX 高 DPI 支持，测试多分辨率 |

### 10.3 未来优化路线（不在当前版本范围内）

- GPU 加速推理（CUDA / DirectML）
- 支持 RTSP 网络摄像头流
- 人脸数据库云端同步
- 多语言支持（英文界面）
- 导出疲劳报告为 PDF
- 支持自定义主题配色（用户导入 .json）

---

> **文档结束** · 版本 v3 · 2026-07-24 · 项目已完成 · Team Emergency-Food
