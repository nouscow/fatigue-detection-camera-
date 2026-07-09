# UI 设计方案 · 人物疲劳监测系统

> 浅色/靛蓝现代主题
>
> 设计语言：简洁现代 · 轻量通透 · 专业克制
>
> 色板：浅蓝灰底色，靛蓝主色，紫色过渡，玫红预警，纯白内容区
>
> 风格：清新安静、现代工具感、专注于信息呈现而非装饰
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a

---

## 一、设计理念

本界面采用**现代浅色设计语言**，以靛蓝（Indigo）为核心主色，搭配浅蓝灰底色营造轻盈通透的视觉感受。整体风格追求简洁克制，不添加多余装饰，让用户注意力集中在监测数据本身。状态色采用靛蓝 → 紫色 → 玫红的渐进色阶，既保证辨识度又不会引起视觉疲劳。

| 状态 | 色名 | 设计意图 |
|------|------|----------|
| 正常 | **靛蓝** `#3A7BD5` | 平静、正常运转，低干扰 |
| 轻度疲劳 | **紫色** `#7B5CB8` | 柔和过渡，温和提醒 |
| 重度疲劳 | **玫红** `#D44060` | 明确但不刺眼的预警 |

> **字体方案**：
> - 全局字体：`"Inter", "Segoe UI", "Microsoft YaHei", system-ui`
> - 优先使用 Inter 提供清晰的数字与英文显示
> - Microsoft YaHei 保障中文标签的可读性
> - system-ui 作为兜底确保系统级兼容

---

## 二、色板总览（浅色/靛蓝现代主题）

### 2.1 种子色（CSS 变量）

| 变量名 | 色值 (HEX) | 名称 | 应用 |
|--------|-----------|------|------|
| `--seed-bg` | `#E8EEF6` | 浅蓝灰 | 全局背景底色 |
| `--seed-fg` | `#1E2538` | 深墨 | 主要文字、视频区背景 |
| `--seed-primary` | `#5B6FB5` | 靛蓝主色 | 标题、按钮、面板强调 |
| `--state-normal` | `#3A7BD5` | 靛蓝 | 正常状态色 |
| `--state-mild` | `#7B5CB8` | 紫色 | 轻度疲劳状态色 |
| `--state-severe` | `#D44060` | 玫红 | 重度疲劳状态色 |

### 2.2 三态疲劳色（核心语义色）

| 状态 | 疲劳指数 | 色名 | 色值 (HEX) | 用途 |
|------|----------|------|-----------|------|
| 正常 | 0-29 | **靛蓝** | `#3A7BD5` | ProgressBar、状态文字、仪表环 |
| 轻度疲劳 | 30-59 | **紫色** | `#7B5CB8` | ProgressBar、状态文字、辉光 |
| 重度疲劳 | 60-100 | **玫红** | `#D44060` | 闪烁背景、报警文字、脉冲光环 |

> 设计说明：
> - 靛蓝色沉稳专业，适合长时间工作场景
> - 紫色作为过渡色，警示但不突兀，与靛蓝形成自然色阶
> - 玫红色辨识度高，足以引起注意但比纯红更柔和

### 2.3 浅色主题色板

```
                ┌─ 文字色 ──────────────────────┐
                │  #1E2538  深墨（主文字）         │
                │  #5B6FB5  靛蓝主色（标题/强调）   │
                │  #C8D0E8  浅蓝灰（辅助文字/标注） │
                └──────────────────────────────────┘

        ┌─────── 状态色 ─────────────────┐
        │  #3A7BD5  靛蓝（正常态）          │
        │  #7B5CB8  紫色（轻度疲劳）        │
        │  #D44060  玫红（重度疲劳）        │
        └──────────────────────────────────┘

┌─────────────── 背景/面板色 ─────────────────┐
│  #E8EEF6  浅蓝灰（最深 — 全局背景）           │
│  #FFFFFF  纯白（状态栏背景）                   │
│  rgba(242,245,250,0.60)  半透明白（右侧面板）  │
│  #1E2538  深墨（视频区域背景）                │
└──────────────────────────────────────────────┘
```

| 元素 | 色值 | 说明 |
|------|------|------|
| 全局背景 | `#E8EEF6` | 浅蓝灰底色，轻盈通透 |
| 右侧面板背景 | `rgba(242,245,250,0.60)` | 半透明白，毛玻璃质感 |
| 视频区背景 | `#1E2538` | 深色底衬，突出摄像头画面 |
| 状态栏背景 | `#FFFFFF` | 纯白，清晰分隔 |
| 主文字 | `#1E2538` | 深墨色，高对比度 |
| 辅助文字 | `#C8D0E8` | 浅蓝灰，用于标注和提示 |
| 主色 (Primary) | `#5B6FB5` | 靛蓝，按钮、标题、选中态 |

---

## 三、总体布局（BorderPane 结构）

```
 ╔══════════════════════════════════════════════════════════════════════╗
 ║  ┌────────────────────────────────────────────────────────────────┐  ║
 ║  │  人物疲劳监测系统                    [ 开始监测 ] | 29fps | ● 待机 │  ║  ← 顶部工具栏
 ║  │  实时视觉分析                                                  │  ║
 ║  └────────────────────────────────────────────────────────────────┘  ║
 ║  ┌──────────────────────────────┬─────────────────────────────────┐  ║
 ║  │                              │  ┌ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┐  │  ║
 ║  │                              │    [N] 多脸监测     实时追踪     │  ║
 ║  │      摄像头画面               │  │ ┌──────────────────────────┐│  │  ║
 ║  │      640 x 480               │  │ │ #1         正常         ││  │  ║
 ║  │                              │  │ │ EAR ████████░░ 0.285    ││  │  ║
 ║  │      ┌──────────────┐       │  │ │ 疲劳 ██████░░░░ 35     ││  │  ║
 ║  │      │              │       │  │ │   ┌──────────┐        ││  │  ║
 ║  │      │  ImageView   │       │  │ │   │    35    │        ││  │  ║
 ║  │      │  + Canvas    │       │  │ │   │  FATIGUE │        ││  │  ║
 ║  │      │  眼部标注叠加  │       │  │ │   └──────────┘        ││  │  ║
 ║  │      │              │       │  │ └──────────────────────────┘│  │  ║
 ║  │      └──────────────┘       │  │ ┌──────────────────────────┐│  │  ║
 ║  │                              │  │ │ #2         重度疲劳     ││  │  ║
 ║  │      ～～ 波浪动画层 ～～     │  │ │ EAR ██████░░░░ 0.198   ││  │  ║
 ║  │                              │  │ │ 疲劳 ██████████ 72     ││  │  ║
 ║  │                              │  │ │   ┌──────────┐        ││  │  ║
 ║  │                              │  │ │   │    72    │        ││  │  ║
 ║  │                              │  │ │   │  FATIGUE │        ││  │  ║
 ║  │                              │  │ │   └──────────┘        ││  │  ║
 ║  │                              │  │ └──────────────────────────┘│  │  ║
 ║  │                              │  └ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┘  │  ║
 ║  └──────────────────────────────┴─────────────────────────────────┘  ║
 ║  ┌────────────────────────────────────────────────────────────────┐  ║
 ║  │  观测已启 | 画境: --x-- | 模型在线       运行时长: 02:35 | 视觉智能实验室 │  ║  ← 底部状态栏
 ║  └────────────────────────────────────────────────────────────────┘  ║
 ╚══════════════════════════════════════════════════════════════════════╝
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a
```

### 布局层级关系

```
BorderPane
  ├── top:    HBox (工具栏)  ← 非 ToolBar 组件，使用普通 HBox
  │            ├── toolbar-title "人物疲劳监测系统"
  │            ├── toolbar-subtitle "实时视觉分析"
  │            ├── Region (弹性占位，HBox.setHgrow=ALWAYS)
  │            ├── btn-monitor "开始监测" / "停止监测"
  │            ├── separator (Vertical Separator)
  │            ├── fps label (toolbar-fps)
  │            ├── separator (Vertical Separator)
  │            ├── Circle (toolbar-status-dot, 状态指示点)
  │            └── "待机" text (toolbar-status-text)
  │
  ├── center: StackPane (video-pane, 640x480, bg: #1E2538)
  │            ├── ImageView (摄像头画面，preserveRatio=true)
  │            ├── Canvas (眼部关键点叠加层)
  │            └── Canvas (波浪动画层，位于底层)
  │
  ├── right:  VBox (face-list-panel, 340px 宽, bg: rgba(242,245,250,0.60))
  │            ├── face-list-header (HBox):
  │            │    ├── faceCountBadge "N" (face-list-num)
  │            │    ├── "多脸监测" title (face-list-title)
  │            │    ├── Region (弹性占位)
  │            │    └── "实时追踪" subtitle (face-list-sub)
  │            └── ScrollPane (face-list-scroll):
  │                 └── VBox (faceListPane / face-list-cards)
  │                      └── [face-card * N]
  │
  └── bottom: HBox (status-bar, bg: #FFFFFF)
               ├── "观测已启" (status-item)
               ├── separator
               ├── "画境: --x--" (status-item)
               ├── separator
               ├── "模型在线" (status-item)
               ├── Region (弹性占位)
               ├── "运行时长: mm:ss" (status-item)
               ├── separator
               └── "视觉智能实验室" (status-brand)
```

### 人脸卡片结构（face-card）

```
VBox (face-card / face-card-normal | face-card-mild | face-card-severe)
  ├── card-header (HBox):
  │    ├── face-id-badge "#N"
  │    ├── Region (弹性占位)
  │    └── card-state label (文字色随状态变化)
  │
  ├── metric-row EAR (HBox):
  │    ├── "EAR" (metric-label)
  │    ├── ProgressBar (metric-bar / metric-bar-mild / metric-bar-severe)
  │    └── "0.xxx" (metric-value-text)
  │
  ├── metric-row 疲劳 (HBox):
  │    ├── "疲劳" (metric-label)
  │    ├── ProgressBar (metric-bar / metric-bar-mild / metric-bar-severe)
  │    └── "NN" (metric-value-text)
  │
  └── gauge-container (StackPane 80x80):
       ├── ProgressIndicator (gauge-ring / gauge-ring-mild / gauge-ring-severe, 80x80)
       └── VBox:
            ├── gauge-value "NN"
            └── gauge-unit "FATIGUE"
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a
```

### 尺寸规格

| 区域 | 尺寸 | 说明 |
|------|------|------|
| 视频区 | 640 x 480 (4:3) | 摄像头原始比例，不拉伸 |
| 右侧面板 | 340px 宽 | 含人脸卡片列表 |
| 仪表环 | 80 x 80 | ProgressIndicator gauge-ring |

---

## 四、组件配色映射

```
ProgressIndicator (gauge-ring, 80x80)
  ├── 正常 0-29   →  stroke: #3A7BD5 (靛蓝)
  ├── 轻度 30-59  →  stroke: #7B5CB8 (紫色), styleClass: gauge-ring-mild
  └── 重度 60-100 →  stroke: #D44060 (玫红), styleClass: gauge-ring-severe

ProgressBar (metric-bar)
  ├── 背景轨: 默认系统样式
  └── 进度填充:
        ├── 正常 → 默认样式 (#3A7BD5 靛蓝)
        ├── 轻度 → styleClass: metric-bar-mild (#7B5CB8 紫色)
        └── 重度 → styleClass: metric-bar-severe (#D44060 玫红)

状态文字 (card-state)
  ├── "正常"      →  #3A7BD5 (靛蓝)
  ├── "轻度疲劳"   →  #7B5CB8 (紫色)
  └── "重度疲劳"   →  #D44060 (玫红)
```
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a

### 眼部关键点绘制配色

| 元素 | 主脸 (#1) | 其他人脸 |
|------|-----------|----------|
| 眼部轮廓线 | `#3A7BD5` 靛蓝 | `#7B5CB8` 紫色 |
| 矩形框 | `#3A7BD5` 靛蓝 | `#7B5CB8` 紫色 |
| EAR 虚线 | `#7B5CB8` 紫色 | `#7B5CB8` 紫色 |
| 关键点圆点 | 白色外圈 + 靛蓝内圈 | 白色外圈 + 紫色内圈 |
| 标注文字 | `#C8D0E8` 浅蓝灰 | `#C8D0E8` 浅蓝灰 |

### 波浪动画配色

| 图层 | 颜色 (RGB) | 透明度 |
|------|-----------|--------|
| 第 1 层 | (91, 111, 181) 靛蓝 | α=0.4 |
| 第 2 层 | (123, 92, 184) 紫色 | α=0.35 |
| 第 3 层 | (58, 123, 213) 浅蓝 | α=0.3 |

---

## 五、关键交互流程

### 1. 启动

- 窗口显示摄像头画面区域（深色背景 `#1E2538`），等待用户操作
- 顶部工具栏显示标题 "人物疲劳监测系统" 和副标题 "实时视觉分析"
- 监测按钮显示 "开始监测"，状态指示点显示 "待机"
- 右侧面板显示空状态提示（empty-state-label）
- 底部状态栏各项显示占位信息

### 2. 点击 "开始监测"

- 按钮文字变为 "停止监测"
- CameraService 启动采集线程
- FaceDetector 加载 ONNX 模型 → 状态栏显示 "模型在线"
- ImageView 开始显示摄像头画面
- 右侧人脸列表面板开始显示检测到的人脸卡片
- 底部状态栏开始计时

### 3. 检测到人脸

- 画面叠加眼部关键点标注（轮廓线 + 关键点圆点）
- 主脸使用靛蓝色 `#3A7BD5`，其他人脸使用紫色 `#7B5CB8`
- 右侧面板出现对应的人脸卡片，显示 EAR、疲劳值、仪表环
- 卡片头部显示 `#N` 编号和当前状态

### 4. 闭眼事件

- EAR 值骤降 < 0.2
- ProgressBar 和仪表环颜色切换：靛蓝 → 紫色 → 玫红
- 卡片样式类切换：face-card-normal → face-card-mild → face-card-severe
- 状态文字颜色同步变化

### 5. 重度疲劳 (>= 60)

- 仪表环切换为玫红色 `#D44060`（gauge-ring-severe）
- 状态文字 "重度疲劳" 玫红显示
- 卡片样式切换为 face-card-severe
- 状态指示点颜色变化

---

## 六、预警闪烁配色

| 元素 | 正常态 | 闪烁态 |
|------|--------|--------|
| 仪表环 | `#3A7BD5` 靛蓝 | `#D44060` 玫红 + 脉冲动画 |
| 状态文字 | 对应状态色 | `#D44060` 玫红加粗 |
| 状态指示点 | 绿色/靛蓝 | `#D44060` 玫红呼吸 |
| 卡片边框 | 无 / 对应色 | `#D44060` 玫红描边 |

> 闪烁通过 Timeline 实现，频率根据严重程度调整

---

## 七、FXML 骨架（现代风格 CSS 类名版）
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a

```xml
<BorderPane fx:controller="com.fatigue.controller.MainController"
            stylesheets="@../css/style.css"
            styleClass="root-pane">

    <top>
        <HBox styleClass="toolbar">
            <Label text="人物疲劳监测系统" styleClass="toolbar-title" />
            <Label text="实时视觉分析" styleClass="toolbar-subtitle" />
            <Region HBox.setHgrow="ALWAYS" />
            <Button fx:id="btnMonitor" styleClass="btn-monitor"
                    text="开始监测" onAction="#onToggleMonitor" />
            <Separator orientation="VERTICAL" />
            <Label fx:id="fpsLabel" text="--fps" styleClass="toolbar-fps" />
            <Separator orientation="VERTICAL" />
            <Circle fx:id="statusDot" radius="4"
                    styleClass="toolbar-status-dot" />
            <Label text="待机" styleClass="toolbar-status-text" />
        </HBox>
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a
    </top>

    <center>
        <StackPane styleClass="video-pane">
            <Canvas fx:id="waveCanvas" width="640" height="480"
                    styleClass="wave-canvas" />
            <ImageView fx:id="videoView" preserveRatio="true" />
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a
            <Canvas fx:id="overlayCanvas" width="640" height="480" />
        </StackPane>
    </center>

    <right>
        <VBox styleClass="face-list-panel">
            <HBox styleClass="face-list-header">
                <Label fx:id="faceCountBadge" text="0"
                       styleClass="face-list-num" />
                <Label text="多脸监测" styleClass="face-list-title" />
                <Region HBox.setHgrow="ALWAYS" />
                <Label text="实时追踪" styleClass="face-list-sub" />
            </HBox>
            <ScrollPane styleClass="face-list-scroll" fitToWidth="true">
                <VBox fx:id="faceListPane" styleClass="face-list-cards"
                      spacing="4" />
            </ScrollPane>
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a
        </VBox>
    </right>

    <bottom>
        <HBox styleClass="status-bar">
            <Label text="观测已启" styleClass="status-item" />
            <Separator orientation="VERTICAL" styleClass="status-divider" />
            <Label fx:id="resolutionLabel" text="画境: --x--"
                   styleClass="status-item" />
            <Separator orientation="VERTICAL" styleClass="status-divider" />
            <Label fx:id="modelLabel" text="模型在线"
                   styleClass="status-item" />
            <Region HBox.setHgrow="ALWAYS" />
            <Label fx:id="timeLabel" text="运行时长: 00:00"
                   styleClass="status-item" />
            <Separator orientation="VERTICAL" styleClass="status-divider" />
            <Label text="视觉智能实验室" styleClass="status-brand" />
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a
        </HBox>
    </bottom>

</BorderPane>
```

---

## 七、CSS 样式要点

```css
/* ── 全局背景 ── */
.root-pane {
    -fx-background-color: #E8EEF6;
    -fx-font-family: "Inter", "Segoe UI", "Microsoft YaHei", system-ui;
}

/* ── 种子色变量 ── */
.root {
    -seed-bg: #E8EEF6;
    -seed-fg: #1E2538;
    -seed-primary: #5B6FB5;
    -state-normal: #3A7BD5;
    -state-mild: #7B5CB8;
    -state-severe: #D44060;
}

/* ── 工具栏 ── */
.toolbar {
    -fx-background-color: #E8EEF6;
    -fx-padding: 8px 16px;
    -fx-spacing: 8px;
    -fx-alignment: center-left;
}
.toolbar-title {
    -fx-text-fill: #1E2538;
    -fx-font-size: 16px;
    -fx-font-weight: bold;
}
.toolbar-subtitle {
    -fx-text-fill: #5B6FB5;
    -fx-font-size: 12px;
}
.toolbar-fps {
    -fx-text-fill: #5B6FB5;
    -fx-font-size: 12px;
}
.toolbar-status-dot {
    -fx-fill: #5B6FB5;
}
.toolbar-status-text {
    -fx-text-fill: #1E2538;
    -fx-font-size: 12px;
}
.toolbar-divider {
    -fx-background-color: rgba(91, 111, 181, 0.3);
}

/* ── 按钮 ── */
.btn-monitor {
    -fx-background-color: #5B6FB5;
    -fx-text-fill: #FFFFFF;
    -fx-font-size: 13px;
    -fx-padding: 6px 16px;
    -fx-background-radius: 6px;
    -fx-cursor: hand;
}
.btn-monitor:hover {
    -fx-background-color: #4A5FA5;
}

/* ── 视频区域 ── */
.video-pane {
    -fx-background-color: #1E2538;
}

/* ── 右侧面板 ── */
.face-list-panel {
    -fx-background-color: rgba(242, 245, 250, 0.60);
    -fx-pref-width: 340px;
    -fx-padding: 8px;
}
.face-list-header {
    -fx-padding: 4px 8px;
    -fx-spacing: 6px;
    -fx-alignment: center-left;
}
.face-list-num {
    -fx-background-color: #5B6FB5;
    -fx-text-fill: #FFFFFF;
    -fx-font-weight: bold;
    -fx-font-size: 12px;
    -fx-background-radius: 10px;
    -fx-padding: 2px 8px;
}
.face-list-title {
    -fx-text-fill: #1E2538;
    -fx-font-size: 14px;
    -fx-font-weight: bold;
}
.face-list-sub {
    -fx-text-fill: #5B6FB5;
    -fx-font-size: 11px;
}

/* ── 人脸卡片 ── */
.face-card {
    -fx-background-color: #FFFFFF;
    -fx-background-radius: 8px;
    -fx-padding: 10px;
    -fx-effect: dropshadow(gaussian, rgba(0, 0, 0, 0.06), 4, 0, 0, 1);
}
.face-card-normal {
    -fx-border-color: transparent transparent transparent #3A7BD5;
    -fx-border-width: 0 0 0 3px;
}
.face-card-mild {
    -fx-border-color: transparent transparent transparent #7B5CB8;
    -fx-border-width: 0 0 0 3px;
}
.face-card-severe {
    -fx-border-color: transparent transparent transparent #D44060;
    -fx-border-width: 0 0 0 3px;
}

/* ── 卡片头部 ── */
.card-header {
    -fx-alignment: center-left;
    -fx-spacing: 4px;
}
.face-id-badge {
    -fx-background-color: #E8EEF6;
    -fx-text-fill: #5B6FB5;
    -fx-font-weight: bold;
    -fx-font-size: 11px;
    -fx-background-radius: 4px;
    -fx-padding: 2px 6px;
}
.card-state {
    -fx-font-size: 12px;
    -fx-font-weight: bold;
}

/* ── 指标行 ── */
.metric-row {
    -fx-spacing: 6px;
    -fx-alignment: center-left;
    -fx-padding: 2px 0;
}
.metric-label {
    -fx-text-fill: #5B6FB5;
    -fx-font-size: 11px;
    -fx-min-width: 30px;
}
.metric-bar > .track {
    -fx-background-color: rgba(91, 111, 181, 0.12);
    -fx-background-radius: 3px;
}
.metric-bar > .bar {
    -fx-background-color: #3A7BD5;
    -fx-background-radius: 3px;
}
.metric-bar-mild > .bar {
    -fx-background-color: #7B5CB8;
}
.metric-bar-severe > .bar {
    -fx-background-color: #D44060;
}
.metric-value-text {
    -fx-text-fill: #1E2538;
    -fx-font-size: 11px;
    -fx-font-weight: bold;
    -fx-min-width: 36px;
}

/* ── 仪表环 ── */
.gauge-container {
    -fx-alignment: center;
}
.gauge-ring {
    -fx-progress-color: #3A7BD5;
}
.gauge-ring-mild {
    -fx-progress-color: #7B5CB8;
}
.gauge-ring-severe {
    -fx-progress-color: #D44060;
}
.gauge-value {
    -fx-text-fill: #1E2538;
    -fx-font-size: 18px;
    -fx-font-weight: bold;
}
.gauge-unit {
    -fx-text-fill: #C8D0E8;
    -fx-font-size: 9px;
    -fx-letter-spacing: 1px;
}

/* ── 状态栏 ── */
.status-bar {
    -fx-background-color: #FFFFFF;
    -fx-padding: 4px 16px;
    -fx-spacing: 8px;
    -fx-alignment: center-left;
}
.status-item {
    -fx-text-fill: #5B6FB5;
    -fx-font-size: 11px;
}
.status-brand {
    -fx-text-fill: #5B6FB5;
    -fx-font-size: 11px;
    -fx-font-weight: bold;
}
.status-divider {
    -fx-background-color: rgba(91, 111, 181, 0.2);
}

/* ── 空状态 ── */
.empty-state-label {
    -fx-text-fill: #C8D0E8;
    -fx-font-size: 13px;
}

/* ── 波浪动画 ── */
.wave-canvas {
    /* 绘制在视频区域底层 */
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a
}
```

---

## 九、CSS 类名速查表

| 类名 | 元素 | 说明 |
|------|------|------|
| `.root-pane` | BorderPane 根节点 | 全局背景 `#E8EEF6` |
| `.toolbar` | 顶部 HBox 工具栏 | 标题 + 按钮 + 状态 |
| `.toolbar-title` | 主标题 Label | "人物疲劳监测系统" |
| `.toolbar-subtitle` | 副标题 Label | "实时视觉分析" |
| `.toolbar-fps` | 帧率 Label | 工具栏内 FPS 显示 |
| `.toolbar-status-dot` | Circle 状态点 | 待机/运行状态指示 |
| `.toolbar-status-text` | 状态文字 Label | "待机" 等文字 |
| `.toolbar-divider` | Separator 分隔线 | 工具栏内竖线 |
| `.btn-monitor` | Button 监测按钮 | "开始监测" / "停止监测" |
| `.video-pane` | StackPane 视频区 | 640x480 深色背景 |
| `.wave-canvas` | Canvas 波浪层 | 视频区底部动画 |
| `.face-list-panel` | VBox 右侧面板 | 340px 宽，半透明白底 |
| `.face-list-header` | HBox 面板头部 | 人数徽标 + 标题 + 副标题 |
| `.face-list-num` | Label 人数徽标 | 圆形靛蓝底，白色数字 |
| `.face-list-title` | Label 面板标题 | "多脸监测" |
| `.face-list-sub` | Label 面板副标题 | "实时追踪" |
| `.face-list-scroll` | ScrollPane 滚动区 | 人脸卡片列表容器 |
| `.face-list-cards` | VBox 卡片容器 | faceListPane 内容 |
| `.face-card` | VBox 人脸卡片 | 白色圆角卡片 |
| `.face-card-normal` | 正常态卡片修饰 | 左侧靛蓝边线 |
| `.face-card-mild` | 轻度态卡片修饰 | 左侧紫色边线 |
| `.face-card-severe` | 重度态卡片修饰 | 左侧玫红边线 |
| `.card-header` | HBox 卡片头 | 编号徽标 + 状态文字 |
| `.face-id-badge` | Label 编号徽标 | "#N" 浅蓝灰底 |
| `.card-state` | Label 状态文字 | 颜色跟随状态 |
| `.metric-row` | HBox 指标行 | EAR / 疲劳值行 |
| `.metric-label` | Label 指标名 | "EAR" / "疲劳" |
| `.metric-bar` | ProgressBar 正常 | 靛蓝填充 |
| `.metric-bar-mild` | ProgressBar 轻度 | 紫色填充 |
| `.metric-bar-severe` | ProgressBar 重度 | 玫红填充 |
| `.metric-value-text` | Label 指标值 | "0.xxx" / "NN" |
| `.gauge-container` | StackPane 仪表容器 | 80x80 |
| `.gauge-ring` | ProgressIndicator 正常 | 靛蓝环 |
| `.gauge-ring-mild` | ProgressIndicator 轻度 | 紫色环 |
| `.gauge-ring-severe` | ProgressIndicator 重度 | 玫红环 |
| `.gauge-value` | Label 仪表数值 | "NN" 大号字 |
| `.gauge-unit` | Label 仪表单位 | "FATIGUE" 小号字 |
| `.status-bar` | HBox 底部状态栏 | 白色背景 |
| `.status-item` | Label 状态项 | 靛蓝色小号字 |
| `.status-brand` | Label 品牌标识 | "视觉智能实验室" |
| `.status-divider` | Separator 分隔线 | 状态栏内竖线 |
| `.empty-state-label` | Label 空状态提示 | 浅蓝灰色文字 |
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a

---

## 九、实现优先级

| 优先级 | 内容 | 说明 |
|--------|------|------|
| P0 | 浅色背景 + 靛蓝主色 + 工具栏布局 | 核心视觉基础 |
| P0 | 三态颜色切换（靛蓝/紫色/玫红） | 核心状态语义 |
| P0 | 右侧人脸面板 + 人脸卡片结构 | 多脸监测核心功能 |
| P0 | 底部状态栏（观测已启/画境/模型在线/运行时长） | 信息展示 |
| P0 | 眼部关键点叠加层（靛蓝/紫色轮廓 + 白色圆点） | 视觉反馈 |
| P0 | 波浪动画层（三层靛蓝/紫色/浅蓝） | 空闲状态装饰 |
| P0 | 多人脸编号标注 + 卡片列表 | 多脸监测功能 |
| P1 | 仪表环 ProgressIndicator + 状态色切换 | 卡片内仪表 |
| P1 | 卡片样式类切换 (normal/mild/severe) | 状态视觉反馈 |
| P1 | 状态指示点颜色动画 | 工具栏状态反馈 |
| P2 | 半透明面板毛玻璃效果 | 视觉细节 |
| P2 | 状态切换过渡动画 | 交互细节 |
| P3 | 设置面板（未实现，后续迭代） | 功能待定 |
>>>>>>> ea7bee527e47f29b7f72a7db097c1db77192f30a
