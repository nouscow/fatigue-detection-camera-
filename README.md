# 人物疲劳监测摄像头（Fatigue Detection Camera）

基于 Java 17 + JavaFX 的桌面端实时疲劳监测系统，通过摄像头捕捉人脸关键点，多维度综合判断疲劳程度并发出预警。

> 南昌航空大学 · 软件工程2025级暑期实训项目
> 主题：Agentic 数字团队协同项目实训 —— "人作为指挥官，AI 作为数字队员"
> 项目类型：**SDD（规范驱动开发与项目交付）**
> 项目状态：**✅ 已完成**（2026-07-28 结项）

## 项目目标

开发一款桌面应用，通过摄像头实时检测人脸，多维度分析疲劳状态（EAR 闭眼检测、MAR 哈欠检测、头部姿态估计、虹膜视线追踪），判断疲劳程度并在界面中发出预警。系统面向驾驶、办公、课堂等场景，支持多人脸同时检测与人脸识别注册。

## 核心功能

### 1. 多人脸检测与识别

系统支持同时检测并识别画面中的多张人脸，为每位已注册人员独立维护疲劳状态。

- **检测层**：Haar 级联分类器（正脸+侧面+镜像）定位人脸区域，MediaPipe Face Mesh 逐脸提取 478 个关键点
- **识别层**：ArcFace ONNX 模型（512 维 embedding，余弦相似度阈值 0.6），支持多角度 embedding 存储
- **独立管线**：每张人脸拥有独立的 EAR 计算、疲劳判断、状态显示管线

### 2. 多维度疲劳检测

| 算法 | 功能 | 参数 |
|------|------|------|
| EAR 闭眼检测 | 眼纵横比，EMA 自适应基线 | 阈值 0.2，校准 30 帧 |
| MAR 哈欠检测 | 嘴纵横比 | 阈值 0.40，持续 15 帧，90 帧冷却 |
| 头部姿态估计 | yaw/pitch/roll 三轴 | 比值法，避免 solvePnP |
| 虹膜视线追踪 | gazeX/gazeY ∈ [-1,1] | 虹膜中心偏移，头部姿态补偿 k=0.4 |

疲劳综合指数 = w1×EAR + w2×MAR + w3×HeadPose + w4×Iris，四档阈值：清醒/轻度/中度/重度。

### 3. 预警系统

- 状态栏颜色变化（薄荷→浅琥珀→珊瑚粉）
- 窗口闪烁 + 报警音效
- Handler 链模式，可扩展（短信/振动/推送）

### 4. 云端 AI 智能体

当疲劳状态首次进入红色时，自动向云端 AI 发送当前 EAR、疲劳指数等上下文，AI 返回三行建议（状态/风险/建议）。支持 OpenAI 兼容 API（通义千问、文心等），异步调用不阻塞主线程。配置三级优先级：数据库 > secrets.properties > config.json。

### 5. 人脸识别与人员管理

支持从照片或实时画面注册人脸，ArcFace 512 维 embedding 余弦相似度匹配，多人脸独立调度（稳定识别降频、新面孔提频），单次最多识别 3 张人脸（按质量排序优先）。

### 6. 9 套主题切换

薰衣草暖阳、简约清爽、森林清新、极简纯净、活力橙黄、科技蓝境、莫兰迪灰粉、赛博霓虹、高对比无障碍。CSS 变量体系，实时切换，config.json 持久化。

### 7. 数据持久化

PostgreSQL 16 + H2 文件数据库降级，存储人员、会话与检测记录。自动 schema 初始化，异步批量写入（每 30 帧 flush）。

### 8. 其他功能

- **离线演示模式** — 支持从视频文件加载帧源
- **自动曝光调节** — P 控制器 + EMA 平滑
- **审计日志** — 20 种事件类型，输出到独立 audit.log
- **系统托盘** — 最小化时缩至系统托盘继续监测
- **数据导出** — CSV 格式，支持按人员筛选
- **OCP 可扩展架构** — 告警 Handler 链、检测模型接口、AI 提供者工厂、帧源抽象

## 技术架构

```
┌──────────────────────────────────────────────────────────────┐
│                      JavaFX 客户端                             │
│  ┌────────────┐  ┌──────────┐  ┌────────┐  ┌──────────────┐  │
│  │ 实时视频面板 │  │ 疲劳仪表盘│  │ 预警弹窗│  │ 人脸库管理   │  │
│  └──────┬─────┘  └────┬─────┘  └────┬───┘  └──────┬───────┘  │
│         └──────────────┴─────────────┴─────────────┘          │
│                       Controller 层                            │
│   ┌─────────────────── Service 层 ──────────────────────┐     │
│   │  帧源抽象 │ 人脸检测 │ 扩展特征(MAR/姿态/虹膜) │ 疲劳判定 │     │
│   │  人脸识别 │ 数据库(Pg/H2) │ AI智能体(工厂模式)          │     │
│   └───────────────────────────────────────────────┘          │
│   ┌──────────────── Databases ─────────────────────┐          │
│   │  PostgreSQL 16 │ H2 (fallback)                   │          │
│   └─────────────────────────────────────────────────┘         │
└──────────────────────────────────────────────────────────────┘
```

### 核心技术栈

| 类别 | 技术 | 版本 | 用途 |
|------|------|------|------|
| 开发语言 | Java | 17 (LTS) | 主语言 |
| GUI 框架 | JavaFX | 17.0.6 | 桌面界面、CSS 美化 |
| 计算机视觉 | JavaCV (OpenCV) | 1.5.10 | 摄像头采集、图像处理 |
| 模型推理 | ONNX Runtime | 1.17.0 | Face Mesh + ArcFace 推理 |
| 构建工具 | Maven | 3.8+ | 依赖管理（内置 Wrapper） |
| 日志框架 | SLF4J + Logback | 2.0.13 / 1.5.6 | 结构化日志 |
| 数据库 | PostgreSQL + H2 | 42.7.3 / 2.2.224 | 持久化 + 降级 |
| 单元测试 | JUnit 5 + Mockito | 5.10.2 / 5.11.0 | 254+ 用例 |
| 代码质量 | SpotBugs + PMD + Spotless | 4.8.5 / 3.23 / 2.43 | 静态分析 |

## 安装步骤

### 1. 环境要求

| 依赖 | 版本要求 | 说明 |
|------|----------|------|
| JDK | 17 (LTS) | 推荐 Adoptium Temurin 17 |
| Maven | 3.8+（可选） | 项目已内置 Wrapper |
| 操作系统 | Windows 10/11（主要测试） | 理论支持 Linux / macOS |
| 摄像头 | USB / 内置 | 或使用离线演示模式 |
| 内存 | ≥ 4 GB | ONNX Runtime 推理较占 CPU |
| 模型文件 | 见步骤 2 | 缺失时自动下载 |
| 数据库（可选） | PostgreSQL 16 | 不安装时自动降级为 H2 |

### 2. 安装模型文件

程序启动时 `ModelFileManager` 会自动下载缺失的模型，**通常无需手动操作**：

- `face_mesh.onnx` — MediaPipe Face Mesh（478 关键点，必需）
- `arcface.onnx` — ArcFace 人脸识别（512 维 embedding，可选）
- `haarcascade_frontalface_default.xml` — Haar 正脸级联
- `haarcascade_profileface.xml` — Haar 侧脸级联

### 3. 构建与运行

```bash
# 编译打包（内置 Maven Wrapper）
./mvnw clean package        # Linux/Mac
mvnw.cmd clean package      # Windows

# 运行
./mvnw javafx:run           # Linux/Mac
mvnw.cmd javafx:run         # Windows

# 运行测试（254+ 用例）
./mvnw test
```

### 4. 配置参数（config.json）

> `config.json` 由程序自动管理，首次运行自动生成，无需手动创建。

```json
{
  "camera": { "index": 0, "brightness": 0, "autoExposure": true, "source": "camera", "videoPath": "", "videoLoop": true },
  "model": { "path": "models/face_mesh.onnx" },
  "ear": { "threshold": 0.2, "closedFrames": 5 },
  "window": { "size": 45, "closeBehavior": "exit" },
  "fatigue": { "yellow": 30.0, "red": 60.0 },
  "face": { "lostTimeout": 180 },
  "alarm": { "sound": "audio/beep.wav", "trimStart": -1.0, "trimEnd": -1.0 },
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

> **数据库降级**：`database.fallbackUrl` 为 H2 文件库（`MODE=PostgreSQL` 兼容），已移除 `AUTO_SERVER=TRUE`。也可通过界面齿轮按钮打开设置面板，运行时修改参数即时生效。

## 使用指南

### 首次启动

1. 确认摄像头已连接（或准备演示视频文件）
2. 双击运行程序，主窗口出现
3. 点击顶部「开始监测」按钮
4. 摄像头画面出现在窗口中央，右侧人脸监测卡片列表开始显示数据

### 离线演示模式（无摄像头时）

点击工具栏「选择文件」或在设置面板→「演示」中选择视频文件（mp4/avi/mkv），系统将以视频帧替代摄像头画面进行疲劳检测。

### 预警说明

| 状态 | 区间 | 颜色 | 预警行为 |
|------|------|------|----------|
| 正常 | 0–29 | 薄荷 #A8E6CF | 无 |
| 轻度疲劳 | 30–59 | 浅琥珀 #FFD3B6 | 界面顶部提示 |
| 重度疲劳 | 60–100 | 珊瑚粉 #FF8B94 | 窗口闪烁 + 报警音 |

### 人脸注册

设置面板→「档案」→添加人员→从照片或实时画面注册人脸。工号重复硬拦截，姓名重复软确认。

### 云端智能体配置

设置面板→「智能体」→勾选启用→填写 API 地址和 API Key→保存。触发条件：疲劳指数 ≥ 30（轻度疲劳阈值）。

## 风险与对策

| 风险 | 对策 |
|------|------|
| ~~MediaPipe Java 绑定不可用~~ | ✅ ONNX Runtime Java API + Face Mesh ONNX |
| ~~摄像头 Frame → Image 卡顿~~ | ✅ FrameConverter 双缓冲 + PixelWriter |
| ~~不同光照 EAR 误判~~ | ✅ 自适应基线校准 + 滑动平均滤波 |
| ~~ONNX NCHW/NHWC 不兼容~~ | ✅ 原生支持 NHWC 输入 |
| ~~眼部关键点误跳~~ | ✅ D6 位置校验 + 辅助信号增强 |
| ~~原生内存泄漏~~ | ✅ try-finally 确保释放 |
| ~~AI 智能体配置不生效~~ | ✅ AgentPanel 同步写入数据库 |
| ~~历史会话 person_id 为 NULL~~ | ✅ updateIdentifiedPerson() 已修复 |
| 低光照检测率下降 | 已知限制（已启用自动曝光缓解） |
| 佩戴眼镜 EAR 不准确 | 已知限制 |
| 半脸出画眼眶消失 | 已知限制（检测器能力边界） |

## 目录结构

```
opencv_project/
├── src/main/java/com/fatigue/
│   ├── App.java / Launcher.java         # 应用入口
│   ├── controller/                       # 控制器层（10 个文件）
│   ├── service/                          # 服务层（27 个文件）
│   │   ├── lifecycle/                    # 服务生命周期（OCP）
│   │   ├── alarm/                        # 告警子系统（Handler 链）
│   │   ├── detection/                    # 人脸检测抽象（OCP）
│   │   ├── agent/                        # AI 智能体（工厂模式）
│   │   ├── audit/                        # 审计日志
│   │   └── pipeline/                     # 检测流水线编排
│   ├── model/ (6 files)                  # 数据模型
│   ├── db/ (4 files)                     # 数据库层
│   ├── config/ (3 files)                 # 配置管理
│   ├── exception/ (2 files)              # 异常体系
│   └── util/ (5 files)                   # 工具类
├── src/main/resources/
│   ├── fxml/main.fxml                    # FXML 布局
│   ├── css/ (9 themes)                   # 主题样式
│   ├── audio/ (4 wav)                    # 报警音效
│   └── sql/schema.sql                    # 建表脚本
├── src/test/java/com/fatigue/            # 单元测试（254+ 用例）
├── models/                               # ONNX 模型文件
├── docs/
│   ├── CHANGELOG.md                      # 变更日志 + 迭代计划
│   └── spec.md                           # 技术规范
├── config.json                           # 运行时配置（自动生成）
├── pom.xml                               # Maven 依赖
└── README.md
```

## 项目文档

| 文档 | 说明 |
|------|------|
| [docs/spec.md](docs/spec.md) | 技术规范（架构/算法/配置/UI/已知问题） |
| [docs/CHANGELOG.md](docs/CHANGELOG.md) | 变更日志 + 迭代计划 + 团队分工 |

## 常见问题

**Q1：启动后提示「Java 不是内部或外部命令」？**
请先安装 JDK 17。

**Q2：点击「开始监测」没有画面？**
检查摄像头是否被其他程序占用，或在设置面板中将摄像头编号改为 1。

**Q3：画面很卡？**
ONNX Runtime 推理较消耗 CPU。建议关闭其他程序，或降低摄像头分辨率。

**Q4：戴上眼镜后检测不准确？**
眼镜可能有反光。适当调整 `ear.threshold` 值，建议取下墨镜使用。

**Q5：提示「模型文件未找到」？**
程序会自动下载缺失模型。若网络受限，请手动将模型文件放入 `models/`。

**Q6：报警没有声音？**
确保 `audio/` 目录下有 `alert.wav`，检查系统音量。

**Q7：多人脸检测时每个人都能独立追踪吗？**
是的。每张人脸拥有独立的 EAR 计算、疲劳指数和预警判定。

**Q8：关闭窗口后程序还在运行吗？**
最小化按钮缩至系统托盘继续运行。右键托盘图标选择「退出」完全退出。

**Q9：设置面板修改参数后需要重启吗？**
不需要。保存后通过 AppConfig 热重载，参数立即生效。

**Q10：没有摄像头可以使用吗？**
可以。使用离线演示模式，选择视频文件即可。

**Q11：系统会录制视频或存储人脸数据吗？**
不会。仅在内存中实时处理视频帧，不保存视频，不存储人脸图像。

**Q12：如何配置 API Key？**
在设置面板中直接填写，或编辑 `secrets.properties` 文件。

## 许可证

本项目仅用于课程学习，不作商业用途。
