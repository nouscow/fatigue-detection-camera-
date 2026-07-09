# UI 设计方案 · 人物疲劳监测摄像头

> 原神 · 枫丹潮汐主题 / 给 designer 樊参考
>
> 设计语言：潮起潮落 · 水文流转 · 古国回音
>
> 色板：海雾青+暗海蓝底，暖琥珀+柔金边，纯白水文线搭配
>
> 风格：安静放松、有图书馆般的沉静感、兼具枫丹的典雅科技

---

## 一、设计理念

本界面以**原神·枫丹**地区为灵感来源，融合海潮 + 暖金基调。窗口如枫丹水下世界般深邃沉静，控件边缘点缀柔金纹样，状态色对应不同的水文回响：

| 状态 | 元素对应 | 设计意图 |
|------|----------|----------|
| 🟢 正常 | **水**（柔翡翠） | 平静、安宁的运转状态 |
| 🟡 轻度疲劳 | **金**（金琥珀） | 温润、警示但不尖锐 |
| 🔴 重度疲劳 | **火**（珊瑚红） | 关注、需提醒休息 |

> **字体建议**：
> - 标题/数值：思源黑体（Noto Sans CJK）或 Helvetica Neue
> - 正文/标签：同标题，字号减一档
> - 提示文字：同正文，色号降一档

---

## 二、色板总览（枫丹潮汐）

### 2.1 核心元素色

| 元素 | 色名 | 色值 (HEX) | 枫丹意象 | 应用 |
|------|------|------------|----------|------|
| 🟤 柔金 | `#C9B78A` | 枫丹歌剧院金漆、水神典仪 | 标题、边框、高亮文字、仪表盘辉光 |
| 🔵 深海青 | `#0C1828` | 枫丹深海、水仙十字结社 | 窗口背景，深邃海底底衬 |
| 🟣 海雾紫 | `#7B6E9E` | 水神瞳、水文共鸣 | 按钮 hover、强调色 |
| ⚪ 米白暖光 | `#E4D7C3` | 枫丹大理石建筑、白淞镇 | 主文字、进度条底色 |

### 2.2 三态疲劳色（核心语义色）

| 状态 | 疲劳指数 | 元素 | 色名 | 色值 (HEX) | 用途 |
|------|----------|------|------|------------|------|
| 🟢 正常 | 0–29 | 水 | **柔翡翠** | `#68C3A0` | ProgressBar、状态文字、仪表盘指针 |
| 🟡 轻度疲劳 | 30–59 | 金 | **金琥珀** | `#CEA85E` | ProgressBar、状态文字、辉光 |
| 🔴 重度疲劳 | 60–100 | 火 | **珊瑚红** | `#D5634A` | 闪烁背景、报警文字、脉冲光环 |

> 对比原方案（璃月翠青 `#7BE0AD` / 明黄 `#F5D742` / 焰红 `#FF6B35`）：
> - 柔翡翠色更低沉平静，适配暗色背景且不刺眼
> - 金琥珀色带暖金质感（偏棕的金），比亮黄温和得多
> - 珊瑚红色偏柔，预警识别度足够但不引起焦虑

### 2.3 暗色主题色板

```
                ┌─ 潮汐白 ──────────────────┐
                │  #E4D7C3  米白暖光（主文字）  │
                │  #A09780  灰褐（辅助文字）    │
                └─────────────────────────────┘

        ┌─────── 枫丹金 ────────┐
        │  #C9B78A  柔金（标题/边框） │
        │  #E8D9B4  亮金（高亮/强调)    │
        └──────────────────────────────┘

┌─────────────── 海底底色 ──────────────────┐
│  #0C1828  深海青（最深 — 窗口背景）          │
│  #112236  海渊青（中 — 内容区背景）          │
│  #1A2D46  浅海青（浅 — 卡片/面板背景）       │
│  #243655  波光蓝（微亮 — hover 底色）       │
└──────────────────────────────────────────┘

        ┌─────── 元素强调色 ────────┐
        │  #7B6E9E  海雾紫（按钮 hover）   │
        │  #5BA3C9  沧澜蓝（超链接/图标）   │
        │  #68C3A0  柔翡翠（正常态）       │
        └──────────────────────────────┘
```

| 元素 | 色值 | 枫丹意象 | 说明 |
|------|------|----------|------|
| 窗口背景 | `#0C1828` | 深海 — 枫丹海底 | 最底层夜空 |
| 面板/卡片背景 | `#1A2D46` | 海露港 — 远海 | 视频区、仪表盘底衬 |
| 面板内部 | `rgba(18,30,44,0.9)` | 水仙十字结社 — 深岩 | 次级面板半透分隔 |
| 面板边框 | `#C9B78A` | 枫丹歌剧院 — 柔金 | 分割线、卡片描边 |
| 主文字 | `#E4D7C3` | 米白暖光 — 大理石 | 标题、标签、数值 |
| 次要文字 | `#A09780` | 灰褐 — 海底遗迹 | 帧率、提示信息 |
| 强调色 (Accent) | `#C9B78A` | 水元素 — 柔金 | 按钮、开关、选中态 |
| Hover 底色 | `#243655` | 波光 — 水面 | 鼠标悬停背景 |

---

## 三、总体布局（BorderPane 三层结构）

```
 ╔══════════════════════════════════════════════════════════════════════╗
 ║  ┌────────────────────────────────────────────────────────────────┐  ║
 ║  │  ① 监测系统               [ ▶ 开始监测 ]    帧率: 29fps   ★ 正常 │  ║  ← 顶部工具栏（高 50px）
 ║  │   ════════════════════════════════════════════════════════    │  ║     bg: 渐变 #0F1E32 → #1C3255
 ║  │  枫丹·水仙庭 | 潮汐 | 「潮起潮落，万物安眠」                  │  ║     gold 分隔线
 ║  └────────────────────────────────────────────────────────────────┘  ║
 ║  ┌──────────────────────────────┬─────────────────────────────────┐  ║
 ║  │                              │  ┌ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┐  │  ║
 ║  │                              │    ① 水文 · 实时 EAR            │  ║
 ║  │      枫丹 · 水仙映像         │  │ ████████░░  0.31    [柔翡翠]│  │  ║
 ║  │                              │    ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─    │  ║
 ║  │      ┌──────────────┐       │  │ ② 潮汐 · 疲劳指数           │  │  ║
 ║  │      │              │       │    ┌──────────────────────┐      │  ║
 ║  │      │  摄像头画面    │       │  │ │        ★           │      │  ║
 ║  │      │  4:3 原始比例  │       │  │ │   ┌───────┐        │      │  ║
 ║  │      │  (叠加关键点)  │       │  │ │   │  12   │        │      │  ║
 ║  │      │              │       │  │ │   │  正常  │        │      │  ║
 ║  │      └──────────────┘       │  │ │   └───────┘        │      │  ║
 ║  │                              │  │ │   ProgressIndicator │      │  ║
 ║  │                              │  │ └──────────────────────┘      │  ║
 ║  │                              │    ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─    │  ║
 ║  │                              │  │ ③ 状态 · 「枫钟」            │  ║
 ║  │                              │    ★ 正常 (柔翡翠)              │  ║
 ║  │                              │  │ ★ 轻度疲劳 (金琥珀)  提示   │  ║
 ║  │                              │    ★ 重度疲劳 (珊瑚红)  ⚠       │  ║
 ║  │                              │    ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─    │  ║
 ║  │                              │  │ ④ 多脸监测                  │  ║
 ║  │                              │    ┌──────────────────────────────┐│  ║
 ║  │                              │  │ │ #1  EAR: 0.285  正常      ││  ║
 ║  │                              │    │ #2  EAR: 0.198  重度疲劳   ││  ║
 ║  │                              │  │ └──────────────────────────────┘│  ║
 ║  │                              │    ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─    │  ║
 ║  └──────────────────────────────┴─────────────────────────────────┘  ║
 ║  ┌────────────────────────────────────────────────────────────────┐  ║
 ║  │  ⚗ 观测已启  |  画境: 640×480  |  模型在线  |  29 fps  ⏳ 02:35  │  ║  ← 底部状态栏（高 28px）
 ║  │  水仙十字结社 · 司巡察                       │  ║     bg: 深海青, gold 文字
 ║  └────────────────────────────────────────────────────────────────┘  ║
 ╚══════════════════════════════════════════════════════════════════════╝
```

### 布局层级关系

```
BorderPane
  ├── top:    ToolBar (HBox)  ← 海底渐变色背景，gold 分隔线
  ├── center: StackPane
  │            ├── ImageView (摄像头画面，640×480, preserveRatio=true)
  │            └── Canvas (关键点叠加层 — 柔翡翠色眼部轮廓，640×480)
  ├── right:  VBox (仪表盘)
  │            ├── "水文 · EAR" 标题 (柔金小图标 ①)
  │            ├── ProgressBar (柔翡翠/金琥珀/珊瑚红 三态)
  │            ├── "潮汐 · 疲劳指数" 标题
  │            ├── ProgressIndicator (圆形 + 外圈辉光)
  │            │    └── fatigueLabel (数值 + 状态文字叠加在环内)
  │            ├── 状态文字 (颜色跟随状态切换)
  │            └── "④ 多脸监测" ScrollPane + VBox (faceListPane)
  └── bottom: HBox (状态栏) ← 小号米白暖光文字，底部金线描边
               └── timeLabel (⏳ 运行时长) 位于状态栏右侧
```

### 尺寸规格

| 区域 | 尺寸 | 说明 |
|------|------|------|
| 主窗口 | 1280 × 720 | 常见 720p，居中启动 |
| 视频区 | 640 × 480 (4:3) | 摄像头原始比例，不拉伸 |
| 仪表盘 | 300 × 520 | 含辉光效果 |
| 工具栏 | 1280 × 54 | 包含分隔线 |
| 状态栏 | 1280 × 28 | 底部通栏 |

---

## 四、仪表盘配色映射

```
ProgressIndicator (圆形仪表  —  「潮汐之眼」)
  ├── 正常 0–29   →  stroke: #68C3A0 (柔翡翠)
  │                   外圈辉光: rgba(104,195,160,0.3)
  ├── 轻度 30–59  →  stroke: #CEA85E (金琥珀)
  │                   外圈辉光: rgba(206,168,94,0.4)
  └── 重度 60–100 →  stroke: #D5634A (珊瑚红)
                      外圈辉光: rgba(213,99,74,0.5) + 脉冲动画

ProgressBar (EAR / 指数条  —  「潮汐之轨」)
  ├── 背景轨: rgba(255,255,255,0.1) (半透亮)
  └── 进度填充:
        ├── 正常 → #68C3A0
        ├── 轻度 → #CEA85E
        └── 重度 → #D5634A

状态文字  —  「水神·告示」
  ├── "★ 正常"     →  #68C3A0 (柔翡翠，带 ★ 前缀)
  ├── "★ 轻度疲劳"  →  #CEA85E (金琥珀，右侧追加 ◇ 符号)
  └── "★ 重度疲劳"  →  #D5634A (珊瑚红，右侧追加 ⚠)
```

---

## 五、关键交互流程

### 1. 启动 ▶ 「潮起潮落，万物安眠」

- 窗口中央显示枫丹风格启动画面（可选：水仙十字徽记或水神瞳剪影）
- 顶部工具栏显示 ① 设置 和 [ ▶ 开始监测] 按钮
- 仪表盘所有数值为 `--` 占位，状态显示「待机」

### 2. 点击 [ ▶ 开始监测] → 「观测已启」

- 按钮文字变为 [ ■ 停止监测]，颜色切换为珊瑚红
- CameraService 启动采集线程
- FaceDetector 加载 ONNX 模型 → 状态栏显示「模型在线」（模型已加载）
- ImageView 开始显示摄像头画面
- 右侧仪表盘数值开始实时更新
- ④ 多脸监测列表开始显示检测到的人脸信息

### 3. 检测到人脸 → 「水仙垂训」

- 画面叠加 478 个关键点（米白暖光小点）
- 眼部关键点以**柔翡翠色** `#68C3A0` 高亮并连线（形似水纹路）
- 右侧仪表盘 EAR ProgressBar 实时更新
- 疲劳指数指示器外圈出现辉光效果

### 4. 闭眼事件 → 「潮汐微荡」

- EAR 值骤降 < 0.2
- ProgressBar 颜色渐变：柔翡翠 → 金琥珀 → 珊瑚红
- 仪表盘状态文字切换，颜色同步变化
- 疲劳指数指示器外圈辉光转为金/红色

### 5. 重度疲劳 ≥ 60 → 「水神警示」⚠

- 整个 Scene 叠加半透珊瑚红闪烁层（500ms 间隔）
- 播放报警音（可用枫丹风格短促水声）
- 状态文字「重度疲劳 ⚠」珊瑚红加粗 + 呼吸动画
- 顶部工具栏出现浮动警告条：「检测到重度疲劳，请立即休息」

---

## 六、预警闪烁配色

| 元素 | 正常态 | 闪烁态 |
|------|--------|--------|
| 预警横幅背景 | `rgba(213,99,74,0)` → 透明 | `rgba(213,99,74,0.25)` 交替 |
| 预警横幅文字 | 隐藏 | `#D5634A` 珊瑚红 + 加粗 |
| 窗口外发光 | 无 | `rgba(213,99,74,0.2)` 呼吸光晕 |
| 报警图标 ⚠ | 隐藏 | `#D5634A` 显示 + 旋转动画 |
| 仪表盘边框 | `#C9B78A` 柔金 | `#D5634A` ↔ `#C9B78A` 交替 |

> 闪烁频率：**500ms** 间隔（Timeline 实现），仿海底水纹脉动节奏

---

## 七、FXML 骨架（枫丹风格 CSS 类名版）

```xml
<BorderPane fx:controller="com.fatigue.controller.MainController"
            stylesheets="@../css/style.css"
            styleClass="root-pane">
    <top>
        <ToolBar styleClass="fontaine-toolbar">
            <Button styleClass="btn-settings" text="① 设置" />
            <Button styleClass="btn-monitor" text="▶ 开始监测"
                    onAction="#onToggleMonitor" />
            <Region HBox.setHgrow="ALWAYS" />
            <Label styleClass="fps-label" text="帧率: -- fps" />
            <Label styleClass="status-label" text="★ 正常" />
        </ToolBar>
    </top>
    <center>
        <StackPane styleClass="video-container">
            <ImageView fx:id="videoView" preserveRatio="true" />
            <Canvas fx:id="overlayCanvas" width="640" height="480" />
        </StackPane>
    </center>
    <right>
        <VBox styleClass="dashboard-panel" spacing="12">
            <!-- EAR 区域 -->
            <HBox styleClass="section-title">
                <Label text="①" styleClass="section-number" />
                <Label text="水文 · 实时 EAR" />
            </HBox>
            <ProgressBar fx:id="earBar" styleClass="ear-bar" />

            <!-- 疲劳指数区域 -->
            <HBox styleClass="section-title">
                <Label text="②" styleClass="section-number" />
                <Label text="潮汐 · 疲劳指数" />
            </HBox>
            <StackPane styleClass="indicator-container">
                <ProgressIndicator fx:id="fatigueIndicator"
                                   styleClass="fatigue-ring" />
                <VBox styleClass="indicator-overlay">
                    <Label fx:id="fatigueValue" text="--"
                           styleClass="fatigue-number" />
                    <Label fx:id="fatigueLabel" text="待机"
                           styleClass="fatigue-status-text" />
                </VBox>
            </StackPane>

            <!-- 状态信息 -->
            <HBox styleClass="section-title">
                <Label text="③" styleClass="section-number" />
                <Label text="状态 · 「枫钟」" />
            </HBox>
            <Label fx:id="statusLabel" text="★ 待机"
                   styleClass="status-text" />

            <!-- 多脸监测 -->
            <HBox styleClass="section-title">
                <Label text="④" styleClass="section-number" />
                <Label text="多脸监测" />
            </HBox>
            <ScrollPane styleClass="face-list-scroll" fitToWidth="true">
                <VBox fx:id="faceListPane" styleClass="face-list-pane"
                      spacing="4" />
            </ScrollPane>
        </VBox>
    </right>
    <bottom>
        <HBox styleClass="status-bar">
            <Label text="⚗ 观测已启" />
            <Label fx:id="resolutionLabel" text="画境: --×--" />
            <Label fx:id="modelLabel" text="模型在线" />
            <Label fx:id="fpsLabel" text="-- fps" />
            <Region HBox.setHgrow="ALWAYS" />
            <Label fx:id="timeLabel" text="⏳ 00:00"
                   styleClass="time-text" />
        </HBox>
    </bottom>
</BorderPane>
```

---

## 八、CSS 样式要点（style.css 核心片段）

```css
/* ── 枫丹海底背景 ── */
.root-pane {
    -fx-background-color: linear-gradient(to bottom, #0C1828, #112236, #1A2D46);
    -fx-font-family: "Noto Sans CJK SC", "PingFang SC", "Helvetica Neue", sans-serif;
}

/* ── 金色标题与图标 ── */
.section-number {
    -fx-text-fill: #C9B78A;
    -fx-font-weight: bold;
    -fx-font-size: 12px;
}
.section-title {
    -fx-text-fill: #C9B78A;
    -fx-font-weight: bold;
    -fx-font-size: 13px;
    -fx-border-color: transparent transparent rgba(201, 183, 138, 0.3) transparent;
    -fx-border-width: 0 0 1px 0;
    -fx-padding: 0 0 4px 0;
}

/* ── 工具栏 ── */
.fontaine-toolbar {
    -fx-background-color: linear-gradient(to right, #0F1E32, #1C3255, #0F1E32);
    -fx-border-color: #C9B78A transparent #C9B78A transparent;
    -fx-border-width: 1px 0 2px 0;
    -fx-padding: 6px 12px;
}

/* ── 按钮 ── */
.btn-monitor {
    -fx-background-color: rgba(201, 183, 138, 0.08);
    -fx-border-color: #C9B78A;
    -fx-border-width: 1px;
    -fx-border-radius: 6px;
    -fx-text-fill: #C9B78A;
    -fx-font-size: 14px;
    -fx-padding: 4px 20px;
    -fx-cursor: hand;
}
.btn-monitor:hover {
    -fx-background-color: rgba(201, 183, 138, 0.2);
    -fx-border-color: #E8D9B4;
    -fx-text-fill: #E8D9B4;
}

/* ── EAR 进度条 ── */
.ear-bar > .track {
    -fx-background-color: rgba(255, 255, 255, 0.1);
    -fx-background-radius: 4px;
}
.ear-bar > .bar {
    -fx-background-color: #68C3A0;   /* 默认柔翡翠 */
    -fx-background-radius: 4px;
}
.ear-bar > .bar-mild {
    -fx-background-color: #CEA85E;   /* 轻度 */
}
.ear-bar > .bar-severe {
    -fx-background-color: #D5634A;   /* 重度 */
}

/* ── 疲劳指数环形指示器 ── */
.fatigue-ring {
    -fx-progress-color: #68C3A0;
}
.fatigue-ring > .indicator {
    -fx-border-color: #68C3A0;
    -fx-border-width: 2px;
    -fx-effect: dropshadow(gaussian, rgba(104, 195, 160, 0.3), 15, 0.5, 0, 0);
}

/* ── 状态栏 ── */
.status-bar {
    -fx-background-color: rgba(12, 18, 28, 0.9);
    -fx-border-color: #C9B78A transparent transparent transparent;
    -fx-border-width: 1px 0 0 0;
    -fx-text-fill: #A09780;
    -fx-font-size: 11px;
    -fx-padding: 2px 12px;
}

/* ── 三态颜色变量 ── */
.root {
    -color-normal: #68C3A0;       /* 柔翡翠 — 水 */
    -color-mild: #CEA85E;         /* 金琥珀 — 金 */
    -color-severe: #D5634A;       /* 珊瑚红 — 火 */
    -color-gold: #C9B78A;         /* 柔金 — 枫丹金 */
    -color-bg-deep: #0C1828;     /* 深海青 */
    -color-bg-mid: #112236;      /* 海渊青 */
    -color-bg-surface: #1A2D46;  /* 浅海青 */
    -color-text-primary: #E4D7C3; /* 米白暖光 */
    -color-text-secondary: #A09780; /* 灰褐 */
}
```

---

## 九、枫丹风格装饰细节建议

### 9.1 水下波纹动态效果

在根布局的最底层添加一个 `Canvas`，绘制缓慢漂移的水下光纹（仿枫丹水下世界）：

```java
// 伪代码示意 — 在 MainController 中启动
Timeline waveAnimation = new Timeline(
    new KeyFrame(Duration.seconds(3), e -> {
        // 修改波纹位置和透明度 0.1 ↔ 0.3
    })
);
waveAnimation.setCycleCount(Timeline.INDEFINITE);
waveAnimation.play();
```

### 9.2 水仙纹路边框

对仪表盘面板使用 CSS 背景图片或 `-fx-border-image`，叠加枫丹风格的水仙纹/齿轮纹 SVG 图案。

### 9.3 状态切换动画

| 状态切换 | 动画效果 |
|----------|----------|
| 正常→轻度 | ProgressBar 颜色渐变 0.5s（柔翡翠→金琥珀） |
| 轻度→重度 | 仪表盘外圈出现脉冲辉光 0.3s + 颜色渐变 |
| 重度→正常 | 闪烁平息，辉光淡出 1s 过渡 |

### 9.4 角色彩蛋（可选）

在启动画面或关于页面加入枫丹角色 Q 版形象及台词：

| 角色 | 台词 | 触发条件 |
|------|------|----------|
| 剑鱼人二番队队长 |「审判之时，还请专注。」 | 首次点击开始监测 |
| 水神 |「舞台已经准备好了，精彩表现哦！」 | 模型加载成功 |
| 双子魔术师 |「盯着看太久的话，魔术可就要被看穿了哦～」 | 检测到闭眼 |
| 自闭潜水员 |「海底……更安静一些。」 | 误报/无人脸（卖萌） |

> **备注**：角色彩蛋属于锦上添花，核心 UI 定稿后再考虑加入。如时间紧张，优先保证水下背景 + 金色边框的质感的实现。

---

## 十、实现优先级

| 优先级 | 内容 | 状态 |
|--------|------|------|
| P0 | 暗色背景 + 金色边框 + 工具栏 gold 装饰 | ✅ 已完成 |
| P0 | 三态颜色切换（柔翡翠/金琥珀/珊瑚红） | ✅ 已完成 |
| P0 | ProgressIndicator 替代 ProgressBar（疲劳指数环形） | ✅ 已完成 |
| P0 | 底部状态栏（观测已启/画境/模型在线） | ✅ 已完成 |
| P0 | 运行时长计时器 | ✅ 已完成 |
| P0 | 眼部关键点叠加层（柔翡翠轮廓 + 米白暖光圆点 + 金琥珀虚线） | ✅ 已完成 |
| P1 | 仪表盘 ProgressIndicator 辉光效果 | 🟡 CSS 基础辉光已有 |
| P1 | 状态文字颜色动画过渡 | 🟡 颜色切换已有，动画待加 |
| P2 | 水下波纹背景 Canvas | ✅ 已完成 |
| P2 | 水仙纹 SVG 边框装饰 | 🔴 未实现 |
| P3 | 角色台词彩蛋 | 🔴 未实现 |
| P0 | 多人脸编号标注 (#N EAR: x.xxx) | ✅ 已完成 |
| P0 | 多脸监测列表面板 | ✅ 已完成 |
| P0 | 运行时长移至底部状态栏 | ✅ 已完成 |
