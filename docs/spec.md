# 技术规范 · 人物疲劳监测系统

> 版本：v1.0
> 最后更新：2026-07-11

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
│    帧源抽象(FrameSource)              │       │
│    ┌────┴────┐    ┌───┴───┐          │       │
│  CameraService│  VideoFileService    │       │
│  (摄像头采集) │  (视频文件读取)        │       │
│         └────┬────┘                   │       │
│    人脸检测引擎    EAR 特征提取    疲劳判定器  │
│  (ONNX Runtime)  (关键点计算)    (滑窗+阈值) │
└─────────────────────────────────────────────┘
```

### 2.2 核心管线

```
帧源采集 (FrameSource: CameraService / VideoFileService)
  → Frame 转换 (FrameConverter, ByteBuffer + PixelWriter 双缓冲)
  → 人脸关键点检测 (FaceDetector, ONNX Runtime, 478 点)
  → 遮挡状态判断 (OcclusionHint: NONE / NO_FACE / EYES_OCCLUDED / LOW_QUALITY)
  → EAR 计算 (EarCalculator, 左右眼平均 + 5 帧滑动平均)
  → 疲劳判定 (FatigueJudge, 90 帧滑窗 + 阈值)
  → UI 更新 (MainController, Platform.runLater)
```

### 2.3 包结构

```
com.fatigue
├── controller/
│   ├── MainController.java      # 视频帧处理、事件分发、多脸监测列表、遮挡提示
│   ├── SettingsDialog.java      # 齿轮设置面板（含演示模式设置）
│   └── SystemTrayManager.java   # 系统托盘后台运行
├── service/
│   ├── FrameSource.java         # 帧源抽象接口
│   ├── CameraService.java       # 摄像头采集线程（实现 FrameSource）
│   ├── VideoFileService.java    # 视频文件帧源（实现 FrameSource，FFmpegFrameGrabber）
│   ├── FaceDetector.java        # ONNX Runtime + Face Mesh ONNX
│   ├── EarCalculator.java       # EAR 计算
│   └── FatigueJudge.java        # 疲劳指数 + 预警判定
├── model/
│   ├── FaceLandmarks.java       # 关键点数据类（支持多人脸）
│   ├── FatigueState.java        # 疲劳状态枚举
│   └── OcclusionHint.java       # 遮挡提示枚举（NONE/NO_FACE/EYES_OCCLUDED/LOW_QUALITY）
├── config/
│   └── AppConfig.java           # JSON 配置读取与热加载
└── util/
    └── FrameConverter.java      # JavaCV Frame → JavaFX Image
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

## 四、配置参数

### 4.1 config.json

```json
{
  "camera": { "index": 0 },
  "model": { "path": "models/face_mesh.onnx" },
  "ear": { "threshold": 0.2, "closedFrames": 8 },
  "window": { "size": 90 },
  "fatigue": { "yellow": 30.0, "red": 60.0 },
  "face": { "lostTimeout": 180 },
  "alarm": { "sound": "audio/alert.wav" },
  "source": "camera",
  "videoPath": "",
  "videoLoop": true
}
```

### 4.2 参数说明

| 字段 | 说明 | 默认值 |
|------|------|--------|
| `camera.index` | 摄像头编号（0 = 默认，1 = 外接） | 0 |
| `model.path` | ONNX 模型文件路径 | `models/face_mesh.onnx` |
| `ear.threshold` | EAR 闭眼阈值 | 0.2 |
| `ear.closedFrames` | 闭眼持续帧数 | 8 |
| `window.size` | 滑窗大小（帧数） | 90 |
| `fatigue.yellow` | 轻度疲劳阈值 | 30.0 |
| `fatigue.red` | 重度疲劳阈值 | 60.0 |
| `face.lostTimeout` | 人脸丢失超时帧数 | 180 |
| `alarm.sound` | 报警音效文件路径 | `audio/alert.wav` |
| `source` | 帧源类型：`"camera"` 摄像头 / `"video"` 视频文件 | `"camera"` |
| `videoPath` | 视频文件路径（source 为 video 时生效） | `""` |
| `videoLoop` | 视频播放完毕后是否循环 | `true` |

---

## 五、UI 规范

### 5.1 配色方案

| 状态 | 色名 | 色值 |
|------|------|------|
| 正常 | 薄荷 | #A8E6CF |
| 轻度疲劳 | 浅琥珀 | #FFD3B6 |
| 重度疲劳 | 珊瑚粉 | #FF8B94 |
| 主色 | 薰衣草紫 | #C3AED6 |
| 背景 | 暖白霜 | #FDF6F0 |
| 视频区 | 深紫 | #2A2540 |

### 5.2 界面布局

```
┌────────────────────────────────────────────────────┐
│  人物疲劳监测系统 | 实时视觉分析  [开始监测] ● 正常 ⚙ │
├──────────────────────────┬─────────────────────────┤
│                          │  人脸监测列表 (340px)     │
│    摄像头画面             │  ┌─────────────────────┐ │
│   (640×480)             │  │ #1         正常      │ │
│                          │  │ EAR  ████░░  0.31   │ │
│                          │  │ 疲劳 ███░░░  12     │ │
│                          │  │      ┌────┐         │ │
│                          │  │      │ 12 │ 仪表环  │ │
│                          │  │      └────┘         │ │
│                          │  └─────────────────────┘ │
├──────────────────────────┴─────────────────────────┤
│  观测已启 | 画境 | 模型在线 | 运行时长 | 视觉智能实验室 │
└────────────────────────────────────────────────────┘
```

### 5.3 尺寸规格

| 区域 | 尺寸 | 说明 |
|------|------|------|
| 视频区 | 640 x 480 | 固定尺寸，4:3 |
| 右侧面板 | 340px 宽 | 卡片式人脸列表 |
| 仪表环 | 80 x 80 | ProgressIndicator |
| 工具栏 | 50px 高 | 纯白底 + 微阴影 |
| 状态栏 | 32px 高 | 米灰底 |

---

## 六、文件结构

```
opencv_project/
├── src/main/java/com/fatigue/
│   ├── App.java
│   ├── Launcher.java
│   ├── controller/
│   ├── service/
│   ├── model/
│   ├── config/
│   └── util/
├── src/main/resources/
│   ├── fxml/main.fxml
│   ├── css/style.css
│   ├── images/icon.png
│   └── audio/*.wav
├── src/test/java/com/fatigue/
│   └── EarCalculatorTest.java
├── models/
│   ├── face_mesh.onnx
│   └── haarcascade_frontalface_default.xml
├── config.json
├── pom.xml
├── spec.md          # 技术规范（本文件）
├── task.md          # 任务清单
├── plan.md          # 迭代计划
├── README.md        # 项目说明
└── CHANGELOG.md     # 变更日志
```

---

## 七、开发规范

### 7.1 编码规范

- **语言版本**：Java 17，避免高于 17 的语法特性
- **编码格式**：UTF-8
- **缩进**：4 空格，不使用 Tab
- **命名**：类名 PascalCase，方法/变量 camelCase，常量 UPPER_SNAKE_CASE
- **注释**：公开类/方法写 Javadoc；关键算法注明负责人

### 7.2 资源管理

- JavaCV/ONNX 原生对象必须 `close()`/`release()`
- 禁止持有悬挂指针
- Frame 使用后立即释放

### 7.3 线程模型

- 摄像头采集在独立线程
- UI 更新统一通过 `Platform.runLater()`
- 双缓冲避免画面撕裂

### 7.4 Git 规范

| type | 含义 |
|------|------|
| `feat` | 新功能 |
| `fix` | Bug 修复 |
| `docs` | 文档变更 |
| `refactor` | 重构 |
| `test` | 测试 |
| `style` | 代码格式 |
| `chore` | 构建/依赖 |

---

## 八、已知问题与风险

| 问题 | 状态 | 说明 |
|------|------|------|
| ONNX 模型加载 | ✅ 已解决 | 从 OpenCV DNN 迁移至 ONNX Runtime |
| 摄像头黑屏 | ✅ 已解决 | frame.clone() 防 buffer 复用 |
| 眼部轮廓不可见 | ✅ 已解决 | normalizePoints() 坐标归一化 |
| 原生内存泄漏 | ✅ 已解决 | RectVector 及时释放 |
| 答辩时摄像头不可用 | ✅ 已解决 | VideoFileService 支持从视频文件加载，设置面板可切换帧源 |
