git# 技术规范 · 人物疲劳监测系统

> 版本：v2.0
> 最后更新：2026-07-20

---

## 一、项目概述

基于 Java 17 + JavaFX 的桌面端实时疲劳监测系统，通过摄像头捕捉人脸关键点，计算眼部开合度（EAR），综合判断疲劳程度并发出预警。

### 1.1 技术栈

| 类别 | 技术 | 版本 | 用途 |
|------|------|------|------|
| 开发语言 | Java | 17 LTS | 主语言 |
| GUI 框架 | JavaFX | 17.0.6 | 桌面界面、CSS 美化 |
| 计算机视觉 | JavaCV (OpenCV) | 1.5.10 | 摄像头采集、图像处理 |
| 推理引擎 | ONNX Runtime | 1.17.0 | MediaPipe Face Mesh 推理 |
| 构建工具 | Maven | 3.8+ | 依赖管理、打包 |
| 版本控制 | Git + Gitee | - | 协作、备份 |

### 1.2 Maven 依赖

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
    <!-- JavaCV (OpenCV) -->
    <dependency>
        <groupId>org.bytedeco</groupId>
        <artifactId>javacv-platform</artifactId>
        <version>1.5.10</version>
    </dependency>
    <!-- ONNX Runtime -->
    <dependency>
        <groupId>com.microsoft.onnxruntime</groupId>
        <artifactId>onnxruntime</artifactId>
        <version>1.17.0</version>
    </dependency>
    <!-- Gson -->
    <dependency>
        <groupId>com.google.code.gson</groupId>
        <artifactId>gson</artifactId>
        <version>2.11.0</version>
    </dependency>
</dependencies>
```

---

## 二、系统架构

### 2.1 架构图

```
┌─────────────────────────────────────────────────────────┐
│                    JavaFX 客户端                          │
│                                                          │
│  ┌────────────┐  ┌──────────┐  ┌─────────┐  ┌────────┐  │
│  │ 实时视频面板 │  │ 疲劳仪表盘│  │ 预警弹窗 │  │ 人脸库 │  │
│  │ (摄像头画面) │  │ (指数+状态)│  │ (闪烁+音)│  │  管理  │  │
│  └──────┬─────┘  └────┬─────┘  └────┬────┘  └───┬────┘  │
│         └──────────────┼─────────────┘           │       │
│                  Controller 层                   │       │
│            (视频帧处理、事件分发)                  │       │
│                       │                          │       │
│                  Service 层                      │       │
│         ┌─────────────┼──────────────┐           │       │
│    帧源抽象(FrameSource)              │           │       │
│    ┌────┴────┐    ┌───┴───┐          │           │       │
│  CameraService│  VideoFileService    │           │       │
│  (摄像头采集) │  (视频文件读取)        │           │       │
│         └────┬────┘                   │           │       │
│    人脸检测引擎    EAR 特征提取    疲劳判定器      │       │
│  (ONNX Runtime)  (关键点计算)    (滑窗+阈值)     │       │
│         │                              │           │       │
│    人脸识别引擎                    人脸注册管理     │       │
│  (ArcFace ONNX)                  (PersonRegistry)│       │
│    └──────────────┬───────────────────┘           │       │
│              数据库层 (PostgreSQL/H2)              │       │
│         ┌─────────┼─────────┐                     │       │
│      persons    sessions   records                │       │
│    (人员信息)  (会话统计)  (检测记录)               │       │
└─────────────────────────────────────────────────────────┘
```

### 2.2 核心管线

```
帧源采集 (FrameSource: CameraService / VideoFileService)
  → Frame 转换 (FrameConverter, ByteBuffer + PixelWriter 双缓冲)
  → 人脸关键点检测 (FaceDetectorService, ONNX Runtime, 478 点)
  → 遮挡状态判断 (OcclusionHint: NONE / NO_FACE / EYES_OCCLUDED / LOW_QUALITY / FACE_ANGLE_TOO_LARGE)
  → EAR 计算 (EarCalculator, 左右眼平均 + 5 帧滑动平均)
  → 疲劳判定 (FatigueJudge, 90 帧滑窗 + 阈值)
  → 人脸识别 (FaceRecognitionService, ArcFace ONNX, 512 维 embedding；DetectionPipeline 对每帧所有脸逐一识别，结果经 PipelineResult.faceIdentities 传回 UI)
  → 人脸注册管理 (PersonRegistry, 未知脸跟踪 + 注册流程)
  → UI 更新 (MainController, Platform.runLater)
```

### 2.3 包结构

```
com.fatigue
├── controller/
│   ├── MainController.java          # 视频帧处理、事件分发
│   ├── SettingsDialog.java          # 齿轮设置面板
│   ├── SystemTrayManager.java       # 系统托盘后台运行
│   ├── SessionDetailDialog.java     # 会话详情对话框
│   ├── NotificationPopup.java       # 通知弹窗
│   ├── VideoRenderer.java           # 视频渲染（眼部轮廓绘制）
│   ├── FaceCardManager.java         # 人脸卡片管理
│   ├── AgentAdvisor.java            # 智能体建议展示
│   ├── NetworkMonitor.java          # 网络状态监测
│   └── settings/                    # 设置面板子模块
│       ├── SettingsPanel.java       # 设置面板接口
│       ├── DetectionPanel.java      # 检测参数设置
│       ├── AlarmPanel.java          # 报警设置
│       ├── DemoPanel.java           # 演示模式设置
│       ├── AgentPanel.java          # 智能体设置
│       ├── NotificationPanel.java   # 通知设置
│       ├── ProfilePanel.java        # 个人档案管理
│       └── AudioTrimDialog.java     # 音频截取对话框
├── service/
│   ├── lifecycle/                   # 服务生命周期管理（OCP 扩展点）
│   │   ├── Lifecycle.java           # start/stop/shutdown 接口
│   │   ├── Resettable.java          # reset 接口
│   │   └── ServiceRegistry.java     # 服务注册表（统一生命周期管理）
│   ├── alarm/                       # 告警子系统（Handler 链模式，OCP 扩展点）
│   │   ├── AlarmHandler.java        # 告警处理器接口
│   │   ├── SoundAlarmHandler.java   # 声音告警实现
│   │   └── AlarmService.java        # 告警调度器（遍历 Handler 分发）
│   ├── detection/                   # 人脸检测抽象层（OCP 扩展点）
│   │   ├── FaceDetectionModel.java  # 人脸检测模型接口
│   │   └── MediaPipeFaceMeshModel.java # MediaPipe ONNX 实现
│   ├── agent/                       # AI 智能体（工厂模式，OCP 扩展点）
│   │   ├── AgentProviderFactory.java # 提供者工厂接口
│   │   ├── OpenAiProviderFactory.java # OpenAI 兼容工厂
│   │   ├── PromptBuilder.java       # 提示词构建器接口
│   │   └── DefaultPromptBuilder.java # 默认提示词实现
│   ├── audit/                       # 审计日志
│   │   ├── AuditEvent.java          # 审计事件枚举（20 种事件类型）
│   │   └── AuditLogger.java         # 审计日志核心类（单例，输出到 audit.log）
│   ├── pipeline/
│   │   ├── DetectionPipeline.java   # 检测流水线编排（串联所有 Service）
│   │   └── PipelineResult.java      # 流水线结果（含人脸识别+多信号结果）
│   ├── FrameSource.java             # 帧源抽象接口
│   ├── CameraService.java           # 摄像头采集线程（实现 FrameSource）
│   ├── VideoFileService.java        # 视频文件帧源（实现 FrameSource，FFmpegFrameGrabber）
│   ├── FaceDetector.java            # ONNX Runtime + Face Mesh ONNX（关键点检测）
│   ├── FaceDetectorService.java     # 人脸检测服务（含质量评估，注入 FaceDetectionModel）
│   ├── FaceRecognitionService.java  # ArcFace ONNX 人脸识别（embedding 提取 + 比对）
│   ├── PersonRegistry.java          # 人脸注册管理（未知脸跟踪 + 注册流程）
│   ├── EarCalculator.java           # EAR 计算 + D6 位置校验
│   ├── EarBaselineManager.java      # EAR 基线管理（自适应阈值）
│   ├── FatigueJudge.java            # 疲劳指数 + 预警判定 + 哈欠信号集成
│   ├── MouthFeatureCalculator.java  # MAR 哈欠检测（OCP 可插拔）
│   ├── HeadPoseEstimator.java       # 头部姿态估计（yaw/pitch/roll）
│   ├── IrisTracker.java             # 虹膜视线追踪（gazeX/gazeY）
│   ├── AutoExposureService.java     # 自动曝光调节
│   ├── DataExportService.java       # 数据导出服务
│   ├── SessionService.java          # 会话管理
│   ├── FrameProcessingService.java  # 帧处理服务
│   ├── DemoService.java             # 演示模式服务
│   ├── AgentClient.java             # 智能体客户端（使用 AgentProviderFactory + PromptBuilder）
│   └── OpenAiCompatibleProvider.java # OpenAI 兼容提供者
├── model/
│   ├── FaceLandmarks.java           # 关键点数据类（支持多人脸+MAR/眉毛/虹膜/姿态索引）
│   ├── FaceQuality.java             # 人脸质量枚举（HIGH/MEDIUM/LOW/INVALID）
│   ├── FatigueState.java            # 疲劳状态枚举（含 triggersAlarm/getAgentStateLabel）
│   ├── OcclusionHint.java           # 遮挡提示枚举
│   ├── FatigueReport.java           # 疲劳报告模型
│   └── DetectionResult.java         # 检测结果模型
├── exception/
│   ├── ErrorCode.java               # 错误码枚举（18 个错误码覆盖 8 个模块）
│   └── BusinessException.java       # 业务异常基类（4 种构造方式）
├── db/
│   ├── DatabaseManager.java         # 数据库连接管理（PostgreSQL/H2 降级）
│   ├── FaceDataRepository.java      # 数据访问层（persons/sessions/records CRUD）
│   ├── AppConfigRepository.java     # 配置仓库
│   └── entity/
│       ├── Person.java              # 人员实体（含 embedding 字段）
│       ├── Session.java             # 会话实体
│       └── Record.java              # 检测记录实体
├── config/
│   ├── AppConfig.java               # JSON 配置读取与热加载
│   ├── Theme.java                   # 主题枚举
│   └── ThemeManager.java            # 主题管理器
├── util/
│   ├── FrameConverter.java          # JavaCV Frame → JavaFX Image（双缓冲）
│   ├── LandmarkValidator.java       # 关键点验证工具
│   ├── FileResolver.java            # 文件路径解析
│   ├── ModelFileManager.java        # 模型文件管理
│   └── NetworkUtils.java            # 网络工具
└── tools/
    └── GenSounds.java               # 声音生成工具
```

---

## 三、核心算法

### 3.1 EAR（Eye Aspect Ratio）

```
        P2    P3
       /        \
 P1 ——            —— P4
       \        /
        P6    P5

EAR = (|P2-P6| + |P3-P5|) / (2 × |P1-P4|)
```

- 睁眼时 EAR ≈ 0.25–0.35
- 闭眼时 EAR 急剧下降至 < 0.2
- 判定条件：EAR < 0.2 且连续 ≥ 8 帧（约 0.5 秒）

### 3.2 疲劳指数计算

采用 90 帧滑动窗口（约 6 秒），统计窗口内闭眼事件占比：

```
fatigueIndex = (闭眼帧数 / 窗口总帧数) × 100
```

| 疲劳指数 | 状态 | 颜色 |
|----------|------|------|
| 0 – 29 | 正常 | 薄荷 #A8E6CF |
| 30 – 59 | 轻度疲劳 | 浅琥珀 #FFD3B6 |
| ≥ 60 | 重度疲劳 | 珊瑚粉 #FF8B94 |

### 3.3 多人脸检测

- Haar cascade 检测人脸区域
- 按面积降序排序（#1 = 最大脸）
- 逐脸裁剪 expand 30% → resize 256×256 → ONNX 推理
- 坐标映射回原图
- 主脸使用薄荷色标注，其他人脸使用海雾紫标注

---

## 四、人脸识别算法

### 4.1 ArcFace 模型

| 项目 | 说明 |
|------|------|
| 模型 | ArcFace ResNet100 (int8 量化) |
| 输入 | 112×112 RGB 人脸图像，归一化到 [-1, 1] |
| 输出 | 512 维 L2 归一化特征向量 |
| 模型文件 | `models/arcface.onnx`（需手动下载） |
| 下载地址 | https://huggingface.co/garavv/arcface-onnx/resolve/main/arc.onnx |

### 4.2 特征提取流程

```
人脸裁剪区域 (FaceDetectorService 检测)
  → Resize 到 112×112
  → BGR → RGB 通道转换
  → 归一化: (pixel - 127.5) / 128.0
  → 转换为 NCHW 格式 [1, 3, 112, 112]
  → ONNX Runtime 推理
  → L2 归一化
  → 512 维特征向量
```

### 4.3 人脸识别比对

| 项目 | 说明 |
|------|------|
| 相似度度量 | 余弦相似度（L2 归一化后等价于点积） |
| 默认阈值 | 0.6（可配置） |
| 匹配策略 | 遍历所有已注册 embedding，返回最高相似度 > 阈值的人员 |
| 存储方式 | float32 数组序列化为 byte[]，存储在 PostgreSQL BLOB 列 |

### 4.4 人脸注册流程

```
1. 检测到人脸 → 提取 embedding
2. 与已注册 embedding 比对
3. 未匹配 → 标记为未知脸，缓存 embedding
4. 用户命名 → 创建 Person 记录 → 写入 embedding
5. 后续检测 → 自动识别并显示姓名
```

---

## 五、配置参数

### 5.1 config.json

```json
{
  "camera": {
    "index": 0,
    "brightness": 0,
    "autoExposure": false,
    "source": "camera",
    "videoPath": "",
    "videoLoop": true
  },
  "model": {
    "path": "models/face_mesh.onnx"
  },
  "ear": {
    "threshold": 0.2,
    "closedFrames": 5
  },
  "window": {
    "size": 45,
    "closeBehavior": "ask"
  },
  "fatigue": {
    "yellow": 30.0,
    "red": 60.0
  },
  "face": {
    "lostTimeout": 180
  },
  "alarm": {
    "sound": "audio/beep.wav",
    "trimStart": -1.0,
    "trimEnd": -1.0
  },
  "notification": {
    "enabled": true
  },
  "agent": {
    "enabled": false,
    "endpoint": "https://api.openai.com/v1/chat/completions",
    "model": "gpt-3.5-turbo"
  },
  "database": {
    "enabled": true,
    "url": "jdbc:postgresql://localhost:5432/fatigue",
    "user": "fatigue",
    "password": "fatigue123",
    "maxPoolSize": 5,
    "fallbackUrl": "jdbc:h2:mem:fatigue;MODE=PostgreSQL"
  },
  "ui": {
    "theme": "CYBER"
  }
}
```

### 5.2 参数说明

| 字段 | 说明 | 默认值 |
|------|------|--------|
| `camera.index` | 摄像头编号（0 = 默认，1 = 外接） | 0 |
| `camera.brightness` | 摄像头亮度 | 0 |
| `camera.autoExposure` | 自动曝光 | false |
| `camera.source` | 帧源类型：`"camera"` 摄像头 / `"video"` 视频文件 | `"camera"` |
| `camera.videoPath` | 视频文件路径（source 为 video 时生效） | `""` |
| `camera.videoLoop` | 视频播放完毕后是否循环 | `true` |
| `model.path` | 人脸关键点 ONNX 模型路径 | `models/face_mesh.onnx` |
| `ear.threshold` | EAR 闭眼阈值 | 0.2 |
| `ear.closedFrames` | 闭眼持续帧数 | 5 |
| `window.size` | 滑窗大小（帧数） | 45 |
| `window.closeBehavior` | 关闭行为：`"ask"` 每次询问 / `"tray"` 最小化到托盘 / `"exit"` 直接退出 | `"ask"` |
| `fatigue.yellow` | 轻度疲劳阈值 | 30.0 |
| `fatigue.red` | 重度疲劳阈值 | 60.0 |
| `face.lostTimeout` | 人脸丢失超时帧数 | 180 |
| `alarm.sound` | 报警音效文件路径 | `audio/beep.wav` |
| `alarm.trimStart` | 音频截取开始时间（秒） | -1.0（不截取） |
| `alarm.trimEnd` | 音频截取结束时间（秒） | -1.0（不截取） |
| `notification.enabled` | 是否启用通知弹窗 | true |
| `agent.enabled` | 是否启用云端智能体 | false |
| `agent.endpoint` | 智能体 API 端点 | `https://api.openai.com/v1/chat/completions` |
| `agent.model` | 智能体模型 | `gpt-3.5-turbo` |
| `database.enabled` | 是否启用数据库 | true |
| `database.url` | PostgreSQL 连接地址 | `jdbc:postgresql://localhost:5432/fatigue` |
| `database.user` | 数据库用户名 | `fatigue` |
| `database.password` | 数据库密码 | `fatigue123` |
| `database.maxPoolSize` | 最大连接池大小 | 5 |
| `database.fallbackUrl` | H2 降级连接地址 | `jdbc:h2:mem:fatigue;MODE=PostgreSQL` |
| `ui.theme` | 当前主题 | `CYBER` |

---

## 七、UI 规范

### 7.1 配色方案

| 状态 | 色名 | 色值 |
|------|------|------|
| 正常 | 薄荷 | #A8E6CF |
| 轻度疲劳 | 浅琥珀 | #FFD3B6 |
| 重度疲劳 | 珊瑚粉 | #FF8B94 |
| 主色 | 薰衣草紫 | #C3AED6 |
| 背景 | 暖白霜 | #FDF6F0 |
| 视频区 | 深紫 | #2A2540 |

### 7.2 界面布局

```
┌────────────────────────────────────────────────────────┐
│  人物疲劳监测系统 | 实时视觉分析  [开始监测] ● 正常 ⚙   │
├──────────────────────────┬─────────────────────────────┤
│                          │  人脸监测列表 (340px)        │
│    摄像头画面             │  ┌─────────────────────────┐│
│   (640×480)             │  │ 张三           正常      ││
│                          │  │ EAR  ████░░  0.31       ││
│                          │  │ 疲劳 ███░░░  12         ││
│                          │  │      ┌────┐             ││
│                          │  │      │ 12 │ 仪表环      ││
│                          │  │      └────┘             ││
│                          │  └─────────────────────────┘│
├──────────────────────────┴─────────────────────────────┤
│  观测已启 | 张三 | 模型在线 | 运行时长 | 视觉智能实验室  │
└────────────────────────────────────────────────────────┘
```

### 7.3 尺寸规格

| 区域 | 尺寸 | 说明 |
|------|------|------|
| 视频区 | 640 x 480 | 固定尺寸，4:3 |
| 右侧面板 | 340px 宽 | 卡片式人脸列表 |
| 仪表环 | 80 x 80 | ProgressIndicator |
| 工具栏 | 50px 高 | 纯白底 + 微阴影 |
| 状态栏 | 32px 高 | 米灰底 |

### 7.4 人脸识别 UI

| 组件 | 说明 |
|------|------|
| 监测卡片标题 | 显示人名（已识别）或 #N（未识别） |
| 状态栏 | 显示当前识别到的人员姓名 |
| 设置面板 | 新增「人脸库管理」分类，支持增删改查人员、上传/删除人脸特征 |
| 未知脸提示 | 检测到未注册人脸时，弹出命名对话框 |

---

## 八、文件结构

```
opencv_project/
├── src/main/java/com/fatigue/
│   ├── App.java
│   ├── Launcher.java
│   ├── controller/
│   │   ├── MainController.java
│   │   ├── SettingsDialog.java
│   │   ├── SystemTrayManager.java
│   │   ├── SessionDetailDialog.java
│   │   ├── NotificationPopup.java
│   │   ├── VideoRenderer.java
│   │   ├── FaceCardManager.java
│   │   ├── AgentAdvisor.java
│   │   ├── NetworkMonitor.java
│   │   └── settings/
│   │       ├── SettingsPanel.java
│   │       ├── DetectionPanel.java
│   │       ├── AlarmPanel.java
│   │       ├── DemoPanel.java
│   │       ├── AgentPanel.java
│   │       ├── NotificationPanel.java
│   │       ├── ProfilePanel.java
│   │       └── AudioTrimDialog.java
│   ├── service/
│   │   ├── lifecycle/
│   │   │   ├── Lifecycle.java
│   │   │   ├── Resettable.java
│   │   │   └── ServiceRegistry.java
│   │   ├── alarm/
│   │   │   ├── AlarmHandler.java
│   │   │   ├── SoundAlarmHandler.java
│   │   │   └── AlarmService.java
│   │   ├── detection/
│   │   │   ├── FaceDetectionModel.java
│   │   │   └── MediaPipeFaceMeshModel.java
│   │   ├── agent/
│   │   │   ├── AgentProviderFactory.java
│   │   │   ├── OpenAiProviderFactory.java
│   │   │   ├── PromptBuilder.java
│   │   │   └── DefaultPromptBuilder.java
│   │   ├── audit/
│   │   │   ├── AuditEvent.java
│   │   │   └── AuditLogger.java
│   │   ├── pipeline/
│   │   │   ├── DetectionPipeline.java
│   │   │   └── PipelineResult.java
│   │   ├── FrameSource.java
│   │   ├── CameraService.java
│   │   ├── VideoFileService.java
│   │   ├── FaceDetector.java
│   │   ├── FaceDetectorService.java
│   │   ├── FaceRecognitionService.java
│   │   ├── PersonRegistry.java
│   │   ├── EarCalculator.java
│   │   ├── EarBaselineManager.java
│   │   ├── FatigueJudge.java
│   │   ├── MouthFeatureCalculator.java
│   │   ├── HeadPoseEstimator.java
│   │   ├── IrisTracker.java
│   │   ├── AutoExposureService.java
│   │   ├── DataExportService.java
│   │   ├── SessionService.java
│   │   ├── FrameProcessingService.java
│   │   ├── DemoService.java
│   │   ├── AgentClient.java
│   │   └── OpenAiCompatibleProvider.java
│   ├── model/
│   │   ├── FaceLandmarks.java
│   │   ├── FaceQuality.java
│   │   ├── FatigueState.java
│   │   ├── OcclusionHint.java
│   │   ├── FatigueReport.java
│   │   └── DetectionResult.java
│   ├── exception/
│   │   ├── ErrorCode.java
│   │   └── BusinessException.java
│   ├── db/
│   │   ├── DatabaseManager.java
│   │   ├── FaceDataRepository.java
│   │   ├── AppConfigRepository.java
│   │   └── entity/
│   │       ├── Person.java
│   │       ├── Session.java
│   │       └── Record.java
│   ├── config/
│   │   ├── AppConfig.java
│   │   ├── Theme.java
│   │   └── ThemeManager.java
│   ├── util/
│   │   ├── FrameConverter.java
│   │   ├── LandmarkValidator.java
│   │   ├── FileResolver.java
│   │   ├── ModelFileManager.java
│   │   └── NetworkUtils.java
│   └── tools/
│       └── GenSounds.java
├── src/main/resources/
│   ├── fxml/main.fxml
│   ├── css/
│   │   ├── style.css
│   │   ├── theme-cyber.css
│   │   ├── theme-dark.css
│   │   ├── theme-forest.css
│   │   ├── theme-minimal.css
│   │   ├── theme-sunshine.css
│   │   ├── theme-lavender.css
│   │   ├── theme-morandi.css
│   │   ├── theme-techblue.css
│   │   ├── theme-accessible.css
│   │   └── components.css
│   ├── images/icon.png
│   ├── audio/*.wav
│   ├── models/face_mesh.onnx
│   ├── logback.xml
│   └── sql/schema.sql
├── src/test/java/com/fatigue/
│   ├── EarCalculatorTest.java
│   ├── FatigueJudgeTest.java
│   ├── LandmarkValidatorTest.java
│   ├── DetectionPipelineTest.java
│   ├── D6EyeLockingTest.java
│   ├── AlarmServiceTest.java
│   ├── ServiceRegistryTest.java
│   ├── PipelineResultTest.java
│   ├── FaceDataRepositoryTest.java
│   ├── AppConfigRepositoryTest.java
│   ├── IntegrationTest.java
│   └── TestDbHelper.java
├── models/
│   ├── face_mesh.onnx
│   ├── arcface.onnx
│   ├── haarcascade_frontalface_default.xml
│   └── haarcascade_profileface.xml
├── config/
│   ├── pmd/pmd-ruleset.xml
│   └── spotless/eclipse-java-formatter.xml
├── config.json
├── pom.xml
├── spec.md
├── task.md
├── PLAN.md
├── README.md
└── CHANGELOG.md
```

---

## 九、开发规范

### 9.1 编码规范

- **语言版本**：Java 17，避免高于 17 的语法特性
- **编码格式**：UTF-8
- **缩进**：4 空格，不使用 Tab
- **命名**：类名 PascalCase，方法/变量 camelCase，常量 UPPER_SNAKE_CASE
- **注释**：公开类/方法写 Javadoc；关键算法注明负责人

### 9.2 资源管理

- JavaCV/ONNX 原生对象必须 `close()`/`release()`
- 禁止持有悬挂指针
- Frame 使用后立即释放

### 9.3 线程模型

- 摄像头采集在独立线程
- UI 更新统一通过 `Platform.runLater()`
- 双缓冲避免画面撕裂

### 9.4 设计原则（SOLID）

本项目遵循 SOLID 设计原则，确保代码可维护、可扩展：

| 原则 | 定义 | 项目中的实践 |
|------|------|-------------|
| **S** — 单一职责 | 一个类只做一件事 | `FaceDetector` 只做 ONNX 推理，`FaceDetectorService` 负责编排；`AlarmService` 只调度告警，`SoundAlarmHandler` 只发声音 |
| **O** — 开闭原则 | 对扩展开放、对修改关闭 | 新增告警渠道只需实现 `AlarmHandler`，新增检测模型只需实现 `FaceDetectionModel`，无需改现有代码 |
| **L** — 里氏替换 | 子类可替换父类使用 | `CameraService` / `VideoFileService` 均实现 `FrameSource`，`DetectionPipeline` 可无差别使用 |
| **I** — 接口隔离 | 接口小而专一 | `Lifecycle` 与 `Resettable` 分离；`AlarmHandler` 与 `FaceDetectionModel` 独立 |
| **D** — 依赖倒置 | 依赖抽象而非具体 | `MainController` 依赖 `ServiceRegistry`、`AlarmHandler` 接口；`FaceDetectorService` 注入 `FaceDetectionModel` 接口 |

### 9.5 KISS 原则

> Keep It Simple, Stupid — 保持简单，避免过度设计

- **简单优先**：能用简单方案解决的，不引入复杂架构
- **最小接口**：每个接口只暴露调用方需要的方法
- **避免提前抽象**：只有当第二个具体实现出现时才提取接口（Rule of Three）
- **配置驱动**：通过 `config.json` 控制行为，而非代码硬编码

### 9.6 DRY 原则

> Don't Repeat Yourself — 避免重复代码

- **逻辑复用**：EAR 计算、疲劳判定等核心逻辑只在一个类中实现
- **配置复用**：`AppConfig` 作为全局配置入口，避免各模块各自读取配置文件
- **常量复用**：`FatigueState` 枚举集中管理状态、阈值和 UI 映射
- **模板复用**：Handler 链模式复用告警分发逻辑，避免每个告警渠道写重复调度代码

### 9.7 Git 规范

| type | 含义 |
|------|------|
| `feat` | 新功能 |
| `fix` | Bug 修复 |
| `docs` | 文档变更 |
| `refactor` | 重构 |
| `test` | 测试 |
| `style` | 代码格式 |
| `chore` | 构建/依赖 |

### 9.8 AI 开发规范

本项目使用 AI 辅助开发工具（QoderWork / opencode），以下规范确保 AI 生成代码的质量与一致性。

#### 9.8.1 基本原则

| 原则 | 说明 |
|------|------|
| **人类决策优先** | AI 提供方案建议，最终架构决策由团队成员做出 |
| **最小改动** | AI 生成的代码只修改必要的部分，不做超出任务范围的重构 |
| **保持现有风格** | AI 生成的代码必须匹配当前文件的缩进、命名、注释风格 |
| **不引入新依赖** | AI 不得自行添加 Maven 依赖，除非明确要求或经团队确认 |

#### 9.8.2 AI 辅助流程

```
1. 人类明确任务目标和约束条件
2. AI 提供方案（含风险评估）
3. 人类审核并选择方案
4. AI 生成代码 + 测试
5. 人类 review 代码（重点检查 AI 常见问题）
6. 编译验证 + 运行测试
7. 人类决定是否提交
```

#### 9.8.3 AI 代码审查清单

AI 生成代码后，人类必须检查以下项目：

| 检查项 | 说明 |
|--------|------|
| **资源释放** | JavaCV/ONNX 原生对象是否在 finally/try-with-resources 中关闭 |
| **线程安全** | UI 操作是否通过 `Platform.runLater()`，共享变量是否需要同步 |
| **异常处理** | 是否吞掉异常（空 catch），是否需要向上传播 |
| **魔法值** | 魔法数字/字符串是否提取为常量或配置项 |
| **循环边界** | for/while 循环是否有正确的退出条件，防止死循环 |
| **向后兼容** | 是否破坏现有 API 签名或配置格式 |
| **包结构** | 新文件是否放在正确的包下，module-info.java 是否需要更新 |

#### 9.8.4 AI 禁止事项

| 禁止行为 | 原因 |
|----------|------|
| 删除未被要求修改的代码 | 可能引入回归 Bug |
| 修改测试用例的预期结果 | 掩盖真实问题 |
| 在未运行测试的情况下声称"已修复" | 无法验证正确性 |
| 硬编码密码/密钥/Token | 安全风险 |
| 使用 `System.out.println` 替代日志 | 生产环境不应有调试输出 |
| 修改 `pom.xml` 依赖版本（除非明确要求） | 可能引入兼容性问题 |

#### 9.8.5 AI 辅助编码的 Commit 规范

AI 辅助完成的代码提交，commit message 需标注辅助工具：

```
feat: 新增 XXX 功能（AI 辅助实现）
fix: 修复 XXX Bug（AI 辅助定位）
refactor: 重构 XXX（AI 辅助重构）
```

在 CHANGELOG 中记录时，参与人标注格式：`负责人（AI 工具名 辅助）`

#### 9.8.6 AI 辅助范围

| 适用场景 | 不适用场景 |
|---------|-----------|
| 单元测试编写 | 架构设计决策 |
| 代码重构（保持行为不变） | 安全关键代码（加密/认证） |
| Bug 定位与修复 | 数据库迁移脚本 |
| 文档生成与更新 | 生产环境配置变更 |
| 重复性代码模式 | 性能关键路径优化 |

---

## 十、已知问题与风险

| 问题 | 状态 | 说明 |
|------|------|------|
| ONNX 模型加载 | ✅ 已解决 | 从 OpenCV DNN 迁移至 ONNX Runtime |
| 摄像头黑屏 | ✅ 已解决 | frame.clone() 防 buffer 复用 |
| 眼部轮廓不可见 | ✅ 已解决 | normalizePoints() 坐标归一化 |
| 原生内存泄漏 | ✅ 已解决 | RectVector 及时释放 |
| 答辩时摄像头不可用 | ✅ 已解决 | VideoFileService 支持从视频文件加载 |
| JavaFX 模块警告 | ✅ 已解决 | 添加 module-info.java 或忽略 |
| ArcFace 模型未下载 | ✅ 已解决 | 支持自动下载 arcface.onnx |
| 多脸 pitchRatio 污染 | ✅ 已解决 | 边缘裁剪脸跳过 pitchJump 时序检查 |
| 亮度滑块配置污染 | ✅ 已解决 | getManualBrightness() 分离手动值 |
| 闭眼检测失效 | ✅ 已解决 | EAR 无效时注入伪闭眼 EAR |
| config.json 默认配置缺失 | ✅ 已解决 | generateDefaultConfig() 补充所有段 |
| models 文件夹不存在 | ✅ 已解决 | resolveProjectFile() 修复路径查找 |
