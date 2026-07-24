# 人物疲劳监测摄像头（Fatigue Detection Camera）

基于 Java 17 + JavaFX 的桌面端实时疲劳监测系统，通过摄像头捕捉人脸关键点，多维度综合判断疲劳程度并发出预警。

> 南昌航空大学 · 软件工程2025级暑期实训项目
> 主题：Agentic 数字团队协同项目实训 —— "人作为指挥官，AI 作为数字队员"
> 项目类型：**SDD（规范驱动开发与项目交付）**

## 项目目标

开发一款桌面应用，通过摄像头实时检测人脸，多维度分析疲劳状态（EAR 闭眼检测、MAR 哈欠检测、头部姿态估计、虹膜视线追踪），判断疲劳程度并在界面中发出预警。系统面向驾驶、办公、课堂等场景，支持多人脸同时检测与人脸识别注册。

## 核心功能

1. **摄像头实时画面显示** — JavaFX 界面中嵌入摄像头画面，帧率 ≥ 15fps。
2. **人脸关键点检测** — 基于 ONNX Runtime 加载 MediaPipe Face Mesh ONNX 模型，提取面部 478 个关键点（人脸区域由 SCRFD 500M 端到端检测器定位）。
3. **EAR 闭眼检测** — 计算 Eye Aspect Ratio（眼纵横比），低于阈值且持续若干帧时判定为闭眼事件。
4. **MAR 哈欠检测** — 嘴部纵横比（MAR），阈值 0.40 持续 15 帧触发哈欠判定，90 帧冷却防重复。
5. **头部姿态估计** — 基于 6 个面部参考点比值估计 yaw/pitch/roll。
6. **虹膜视线追踪** — 利用 MediaPipe 虹膜关键点计算虹膜中心偏移，输出 gazeX/gazeY ∈ [-1,1]。
7. **多维度疲劳指数** — 综合 EAR + MAR + 头部姿态 + 虹膜多维度加权计算疲劳等级（清醒/轻度/中度/重度）。
8. **预警弹窗与声音告警** — 疲劳指数超过阈值时，界面闪烁预警提示并播放提示音（Handler 链模式，可扩展）。
9. **多人脸检测与监测列表** — SCRFD 500M 端到端人脸检测（主区域检测器）定位人脸区域，MediaPipe Face Mesh 逐脸提取 478 关键点；SCRFD 不可用时自动回退 Haar 级联 + ONNX 逐脸推理。卡片式多脸监测区域实时展示。
10. **人脸识别** — ArcFace ONNX 模型提取 512 维 embedding，余弦相似度比对，已识别人脸显示姓名。
11. **人脸注册与人员管理** — 支持从照片或实时画面注册人脸，设置面板提供人脸库管理 UI。
12. **遮挡提示** — 区分无人脸、眼部遮挡、画面质量差三种空状态，5 帧防抖机制精准提示。
13. **离线演示模式** — 支持从视频文件加载帧源，FrameSource 接口抽象摄像头与视频文件。
14. **多主题切换** — 10 套主题配色方案（薰衣草暖阳、深海静谧、森林清新等），实时切换。
15. **自动曝光调节** — 基于 P 控制器 + EMA 平滑，适应不同光照环境。
16. **数据持久化** — PostgreSQL 16 + H2 文件数据库降级，存储人员、会话与检测记录。
17. **AI 智能体顾问** — 异步调用 OpenAI 兼容 API，疲劳预警时获取健康建议，工厂模式可扩展。
18. **数据导出** — 会话记录导出为 CSV 格式，支持按人员筛选。
19. **会话管理** — 自动关联已识别人员，汇总统计最高疲劳指数、总帧数等。
20. **审计日志** — 记录 15+ 种事件，输出到独立 audit.log 文件。
21. **系统托盘后台运行** — 最小化时缩至系统托盘继续监测。
22. **OCP 可扩展架构** — 告警 Handler 链、检测模型接口、AI 提供者工厂、帧源抽象，新增功能无需修改现有代码。

## 技术架构

```
┌──────────────────────────────────────────────────────────────┐
│                      JavaFX 客户端                             │
│  ┌────────────┐  ┌──────────┐  ┌────────┐  ┌──────────────┐  │
│  │ 实时视频面板 │  │ 疲劳仪表盘│  │ 预警弹窗│  │ 人脸库管理   │  │
│  └──────┬─────┘  └────┬─────┘  └────┬───┘  └──────┬───────┘  │
│         └──────────────┴─────────────┴─────────────┘          │
│                       Controller 层                            │
│                        │                                       │
│   ┌─────────────────── Service 层 ──────────────────────┐     │
│   │  帧源抽象 │ 人脸检测 │ 扩展特征(MAR/姿态/虹膜) │ 疲劳判定 │     │
│   │  人脸识别 │ 数据库(Pg/H2) │ AI智能体(工厂模式)          │     │
│   └───────────────────────────────────────────────┘          │
│                        │                                      │
│   ┌──────────────── 基础设施 ───────────────────────┐        │
│   │  DetectionPipeline │ ServiceRegistry             │        │
│   │  AuditLogger │ ErrorCode │ SLF4J+Logback          │        │
│   └───────────────────────────────────────────────────┘        │
│                        │                                      │
│   ┌──────────────── Databases ─────────────────────┐          │
│   │  PostgreSQL 16 │ H2 (fallback)                   │          │
│   └─────────────────────────────────────────────────┘         │
└──────────────────────────────────────────────────────────────┘
```

### 核心技术栈

| 类别 | 技术 | 版本 | 用途 |
|------|------|------|------|
| 开发语言 | Java | 17 (LTS) | 主语言 |
| GUI 框架 | JavaFX | 17.0.6 | 桌面界面、CSS 美化、FXML 布局 |
| 计算机视觉 | JavaCV (OpenCV) | 1.5.10 | 摄像头采集、图像处理 |
| 模型推理 | ONNX Runtime | 1.17.0 | SCRFD 人脸检测 + Face Mesh 关键点 + ArcFace 人脸识别推理 |
| 构建工具 | Maven | 3.8+ | 依赖管理、打包（内置 Wrapper） |
| 日志框架 | SLF4J + Logback | 2.0.13 / 1.5.6 | 结构化日志、文件归档 |
| 配置序列化 | Gson | 2.11.0 | config.json 读写 |
| 数据库 | PostgreSQL + H2 | 42.7.3 / 2.2.224 | 持久化 + 降级方案 |
| 连接池 | HikariCP | 5.1.0 | 数据库连接池管理 |
| 单元测试 | JUnit 5 + Mockito | 5.10.2 / 5.11.0 | 测试框架（254+ 用例） |
| 代码质量 | SpotBugs + PMD + Spotless | 4.8.5 / 3.23 / 2.43 | 静态分析 + 格式化 |

### 核心算法

**EAR（眼纵横比）**：

```
EAR = (|P2-P6| + |P3-P5|) / (2 × |P1-P4|)
```

睁眼时 EAR ≈ 0.25–0.35，闭眼时 < 0.2。低于阈值且持续 ≥ 8 帧判定为闭眼事件。

**疲劳综合指数**：

```
FatigueIndex = w1×EAR_score + w2×MAR_score + w3×HeadPose_score + w4×Iris_score
```

| 等级 | 指数范围 | 状态 | 响应 |
|------|----------|------|------|
| 0 | 0.0 – 0.3 | 清醒 | 无 |
| 1 | 0.3 – 0.5 | 轻微疲劳 | 状态栏提示 |
| 2 | 0.5 – 0.7 | 中度疲劳 | 通知弹窗 + 声音 |
| 3 | 0.7 – 1.0 | 重度疲劳 | 持续告警 + 自动截图 |

## 安装步骤

[GitHub 仓库](https://github.com/nouscow/fatigue-detection-camera-) 有 v1 的 msi 安装包。

### 1. 环境要求

| 依赖 | 版本要求 | 说明 |
|------|----------|------|
| JDK | 17 (LTS) | 推荐 Adoptium Temurin 17 |
| Maven | 3.8+（可选） | 项目已内置 Wrapper |
| 操作系统 | Windows 10/11（主要测试） | 理论支持 Linux / macOS |
| 摄像头 | USB / 内置 | 或使用离线演示模式 |
| 内存 | ≥ 4 GB | ONNX Runtime 推理较占 CPU |
| 模型文件 | 见步骤 3 | 缺失时自动下载（也可手动预置） |
| 数据库（可选） | PostgreSQL 16 | 不安装时自动降级为 H2 |

### 2. 安装模型文件

从 `models/README.md` 获取下载地址，或将以下文件放入 `models/` 目录。程序启动时 `ModelFileManager` 会自动下载缺失的模型（HTTPS，含主源与备源），**通常无需手动操作**：

- `scrfd_500m.onnx` — **SCRFD 500M 端到端人脸检测（主区域检测器，~2.5MB，启动时必下载）**
- `face_mesh.onnx` — MediaPipe Face Mesh（478 关键点，关键点引擎，主模型）
- `arcface.onnx` — ArcFace 人脸识别（512 维 embedding，可选）
- `haarcascade_frontalface_default.xml` — Haar 正脸级联（SCRFD 不可用时的区域检测兜底）
- `haarcascade_profileface.xml` — Haar 侧脸级联（区域检测兜底）

### 3. 构建与运行

```bash
# 编译打包（内置 Maven Wrapper，无需单独安装 Maven）
./mvnw clean package        # Linux/Mac
mvnw.cmd clean package      # Windows

# 运行
./mvnw javafx:run           # Linux/Mac
mvnw.cmd javafx:run         # Windows

# 运行测试（254+ 用例）
./mvnw test
```

### 4. 配置参数（config.json）

> **`config.json` 由程序自动管理**：该文件已被 `.gitignore` 忽略，**首次运行由 `AppConfig` 自动生成**（含完整的 `database` 配置），无需手动创建。如需自定义，直接编辑已生成的文件即可。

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

> **数据库降级说明**：`database.fallbackUrl` 为 H2 **文件库**（`MODE=PostgreSQL` 兼容模式，数据持久化到本地 `./data/fatigue`），**非内存库**。已移除 `AUTO_SERVER=TRUE`，以避免程序被强杀/崩溃后锁文件与子进程残留，导致二次启动数据库初始化失败。
> **旧配置迁移**：若你本地已有的 `config.json` 中 `database.fallbackUrl` 仍含 `AUTO_SERVER=TRUE`（早于本次修复的版本），请删除该文件一次，程序会自动重新生成干净配置。
>
> 也可通过界面右上角齿轮按钮打开设置面板，运行时修改参数即时生效。

## 使用示例

### 计算 EAR

```java
import com.fatigue.model.FaceLandmarks;
import com.fatigue.service.EarCalculator;

EarCalculator calculator = new EarCalculator();
FaceLandmarks.Point[] openEye = {
    new FaceLandmarks.Point(10, 50), new FaceLandmarks.Point(30, 35),
    new FaceLandmarks.Point(50, 35), new FaceLandmarks.Point(70, 50),
    new FaceLandmarks.Point(50, 65), new FaceLandmarks.Point(30, 65),
};
double ear = calculator.calculateEar(openEye);  // 睁眼约 0.25–0.35
```

### 疲劳判定

```java
import com.fatigue.service.FatigueJudge;
import com.fatigue.model.FatigueState;

FatigueJudge judge = new FatigueJudge();
for (int i = 0; i < 80; i++) judge.update(0.30);  // 睁眼
for (int i = 0; i < 20; i++) judge.update(0.15);  // 闭眼
double index = judge.getFatigueIndex();
FatigueState state = judge.getCurrentState();  // NORMAL / YELLOW / RED
```

### 读取配置

```java
import com.fatigue.config.AppConfig;
AppConfig config = AppConfig.getInstance();
config.load();
int cameraIndex = config.getCameraIndex();
double earTh = config.getEarThreshold();
```

## 风险与对策

| 风险 | 对策 |
|------|------|
| ~~MediaPipe Java 绑定不可用~~ | ✅ 改用 ONNX Runtime Java API + Face Mesh ONNX |
| ~~摄像头 Frame → Image 卡顿~~ | ✅ FrameConverter 双缓冲 + PixelWriter |
| ~~不同光照 EAR 误判~~ | ✅ 自适应基线校准 + 滑动平均滤波 |
| ~~ONNX NCHW/NHWC 不兼容~~ | ✅ 原生支持 NHWC 输入 |
| ~~眼部关键点误跳~~ | ✅ D6 位置校验 + 辅助信号增强 |
| ~~原生内存泄漏~~ | ✅ try-finally 确保释放 |
| ~~闭眼检测失效~~ | ✅ 伪闭眼 EAR 注入 + 遮挡优先级修正 |
| 低光照检测率下降 | 已知限制（已启用自动曝光缓解） |
| 佩戴眼镜 EAR 不准确 | 已知限制 |
| 半脸出画眼眶消失 | 已知限制（待增加降级逻辑） |

### 近期修复（开发中，待合并）

- **P1 人脸识别二次启动失效**：根因为识别路径"静默跳过"（`validateFaceFeatures` 过严 / `embedding` 提取失败，且旧代码无 INFO 日志），已通过方案 A–E 修复并合入分支 `fix/face-recognition-restart`，待可编译环境回归 `mvn test` 与 PR 评审。详见 [docs/diagnosis-face-recognition-restart.md](docs/diagnosis-face-recognition-restart.md) 与 [docs/CHANGELOG.md](docs/CHANGELOG.md)。
- **H2 `AUTO_SERVER` 锁风险消除**：数据库降级 URL 已移除 `AUTO_SERVER=TRUE`（见上节 `database.fallbackUrl`）。
- **SCRFD 500M 接入为主区域检测器**：`SCRFDModel` 实现 `FaceDetectionModel` 接口，`FaceDetectorService` 默认以 SCRFD 做区域检测，关键点仍由 MediaPipe Face Mesh（478 点）提供；`scrfd_500m.onnx` 由 `ModelFileManager` 在启动时自动下载（主源 yakhyo release，备 OpenCV Zoo），加载失败时自动回退 MediaPipe + Haar 级联，系统始终可用；若启动时模型尚未下载完（已回退 Haar），下载完成后 `FaceDetectorService` 会自动热重载为主检测器，**无需重启**。详见 [docs/系统设计说明书_疲劳监测系统.md](docs/系统设计说明书_疲劳监测系统.md) 与 [docs/CHANGELOG.md](docs/CHANGELOG.md)。

## 目录结构

```
opencv_project/
├── src/main/java/com/fatigue/
│   ├── App.java / Launcher.java         # 应用入口
│   ├── controller/                       # 控制器层（10 个文件）
│   │   ├── MainController.java           # 视频帧处理、事件分发
│   │   ├── SettingsDialog.java           # 设置面板
│   │   ├── VideoRenderer.java            # 视频渲染器
│   │   ├── FaceCardManager.java          # 人脸卡片管理
│   │   ├── SystemTrayManager.java        # 系统托盘
│   │   └── settings/ (11 files)          # 设置子面板
│   ├── service/                          # 服务层（27 个文件）
│   │   ├── lifecycle/                    # 服务生命周期（OCP）
│   │   ├── alarm/                        # 告警子系统（Handler 链）
│   │   ├── detection/                    # 人脸检测抽象（OCP）
│   │   ├── agent/                        # AI 智能体（工厂模式）
│   │   ├── audit/                        # 审计日志
│   │   ├── pipeline/                     # 检测流水线编排
│   │   ├── EarCalculator.java            # EAR 计算
│   │   ├── FatigueJudge.java             # 疲劳判定
│   │   ├── MouthFeatureCalculator.java   # MAR 哈欠检测
│   │   ├── HeadPoseEstimator.java        # 头部姿态估计
│   │   ├── IrisTracker.java              # 虹膜视线追踪
│   │   ├── FaceRecognitionService.java   # ArcFace 人脸识别
│   │   └── ... (15 more)
│   ├── model/ (6 files)                  # 数据模型
│   ├── db/ (4 files)                     # 数据库层
│   ├── config/ (3 files)                 # 配置管理
│   ├── exception/ (2 files)              # 异常体系
│   ├── util/ (5 files)                   # 工具类
│   └── tools/ (1 file)                   # 声音生成
├── src/main/resources/
│   ├── fxml/main.fxml                    # FXML 布局
│   ├── css/ (10 themes)                  # 主题样式
│   ├── audio/ (4 wav)                    # 报警音效
│   ├── sql/schema.sql                    # 建表脚本
│   └── logback.xml                       # 日志配置
├── src/test/java/com/fatigue/            # 单元测试（12 类，254+ 用例）
├── models/                               # ONNX 模型文件
├── docs/                                 # 项目文档（17 个 md，含合规审计/诊断报告）
├── config.json                           # 运行时配置（首次运行自动生成，已 gitignore）
├── pom.xml                               # Maven 依赖
└── README.md
```

## 项目文档

| 文档 | 说明 |
|------|------|
| [docs/spec.md](docs/spec.md) | 技术规范 v3 |
| [docs/PLAN.md](docs/PLAN.md) | 迭代计划 + 团队分工 + 贡献指南 |
| [docs/task.md](docs/task.md) | 任务清单与进度追踪 |
| [docs/CHANGELOG.md](docs/CHANGELOG.md) | 变更日志 |
| [docs/系统设计说明书_疲劳监测系统.md](docs/系统设计说明书_疲劳监测系统.md) | 系统设计说明书 |
| [docs/软件需求规格说明书_简版.md](docs/软件需求规格说明书_简版.md) | 需求规格说明书 |
| [docs/软件项目计划_简版.md](docs/软件项目计划_简版.md) | 项目计划 |
| [docs/项目立项报告.md](docs/项目立项报告.md) | 立项分析报告 |
| [docs/UI设计规范_疲劳监测系统.md](docs/UI设计规范_疲劳监测系统.md) | UI 设计规范 |
| [docs/用户手册_疲劳监测系统.md](docs/用户手册_疲劳监测系统.md) | 用户操作手册 |
| [docs/答辩准备材料_疲劳监测系统.md](docs/答辩准备材料_疲劳监测系统.md) | 答辩材料 |
| [docs/bug.md](docs/bug.md) | Bug 追踪记录 |

## 许可证

本项目仅用于课程学习，不作商业用途。
