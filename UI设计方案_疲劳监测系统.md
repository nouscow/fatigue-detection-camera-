# UI 设计方案 · 人物疲劳监测摄像头

> 给 designer 樊参考
>
> 设计语言：轻甜 · 通透 · 简洁

---

## 一、设计理念

以浅色为基底，营造清爽、通透的视觉感受。去除冗余装饰，让用户注意力聚焦在摄像头画面和核心指标上。

| 状态 | 色感 | 设计意图 |
|------|------|----------|
| 🟢 正常 | **薄荷** — 清新、平静 | 不打扰，安心感 |
| 🟡 轻度疲劳 | **浅琥珀** — 温暖、留意 | 柔和的提醒 |
| 🔴 重度疲劳 | **珊瑚粉** — 关注、但非恐慌 | 醒目但不刺眼 |

> **字体建议**：
> - 数值/指标：`JetBrains Mono` 或 `Consolas`，等宽数字
> - 标签文字：`Noto Sans CJK SC` 或 `PingFang SC`
> - 全局字体色：#4A4A6A（柔灰黑）

---

## 二、色板总览

### 2.1 三态疲劳色（核心色）

| 状态 | 疲劳指数 | 色名 | 色值 (HEX) | 用途 |
|------|----------|------|------------|------|
| 🟢 正常 | 0–29 | **薄荷** | `#A8E6CF` | ProgressBar、环形指示器、状态文字 |
| 🟡 轻度疲劳 | 30–59 | **浅琥珀** | `#FFD3B6` | ProgressBar、环形指示器、辉光 |
| 🔴 重度疲劳 | 60–100 | **珊瑚粉** | `#FF8B94` | 闪烁、报警文字、脉冲 |

### 2.2 浅色主题色板

```
            ┌─ 文字色 ───────────────────┐
            │  #4A4A6A  柔灰黑（主文字）    │
            │  #8A8AA0  淡紫灰（辅助文字）  │
            │  #B0B0C8  浅灰（占位/禁用）   │
            │  #C0C0D0  极浅灰（标签）      │
            └──────────────────────────────┘

      ┌─────────── 强调点缀 ───────────┐
      │  #A8D8EA  雾蓝（图标/装饰线条） │
      │  #C3AED6  淡紫（装饰/分隔）     │
      │  #F0D9E8  粉晕（卡片微光效）    │
      └──────────────────────────────────┘

┌─────────────── 底色 (由浅到深) ─────────────┐
│  #FFF9F5  暖白霜（最外窗口背景）              │
│  #FDF6F0  暖白（主背景）                      │
│  #FFFFFF  纯白（卡片/面板表面）               │
│  #F8F4F0  米灰（状态栏）                     │
│  #F0ECF5  雾薰衣草（hover/选中）            │
└────────────────────────────────────────────┘

      ┌─────────── 阴影 & 边框 ──────────┐
      │  #E8E8EE  浅灰（分割线）          │
      │  rgba(0,0,0,0.04)  微量阴影       │
      │  rgba(0,0,0,0.06)  卡片浮起阴影   │
      │  #EEEEF5  极淡紫（卡片边框）      │
      └──────────────────────────────────┘
```

---

## 三、总体布局

```
 ╔══════════════════════════════════════════════════════════════════╗
 ║  ┌────────────────────────────────────────────────────────────┐  ║
 ║  │  [ ▶ 开始监测 ]               帧率: 29 fps    ★ 正常     │  ║  ← ToolBar 44px
 ║  │  ─── ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─  │  ║     纯白，底部柔和阴影
 ║  └────────────────────────────────────────────────────────────┘  ║
 ║  ┌────────────────────────────────────────────────┬─────────┐  ║
 ║  │                                                │ 人物列表 │  ║
 ║  │     ┌──────────────────────────────────┐       │ ┌─────┐ │  ║
 ║  │     │  摄像头画面（4:3）                │       │ │主脸 │ │  ║
 ║  │     │  ┌─ 人脸框 ─┐                   │       │ │▓░░  │ │  ║
 ║  │     │  │ EAR:xxx  │                   │       │ │0.312│ │  ║
 ║  │     │  │ 眼部关键点                    │       │ ├─────┤ │  ║
 ║  │     │  └──────────┘                   │       │ │人脸2│ │  ║
 ║  │     │  ┌─ 人脸框2 ─┐                 │       │ │▓░░  │ │  ║
 ║  │     │  │ EAR:xxx   │                  │       │ │0.287│ │  ║
 ║  │     │  └───────────┘                  │       │ └─────┘ │  ║
 ║  │     │                                 │       │ ─────── │  ║
 ║  │     │  👤 检测到 N 人                  │       │ 运行时长 │  ║
 ║  │     └──────────────────────────────────┘       │ 02:35   │  ║
 ║  │                                                │ 预览切换 │  ║
 ║  └────────────────────────────────────────────────┴─────────┘  ║
 ║  ┌────────────────────────────────────────────────────────────┐  ║
 ║  │  观测已启  |  画境 640×480  |  模型在线  |  29 fps       │  ║  ← 24px
 ║  └────────────────────────────────────────────────────────────┘  ║
 ╚══════════════════════════════════════════════════════════════════╝
```

### 布局层级关系

```
BorderPane
  ├── top: ToolBar (44px)
  │        ├── Button "▶ 开始监测" (圆角 pill 形状)
  │        ├── Region (spacer)
  │        ├── Label "帧率: -- fps"
  │        └── Label "★ 正常" (状态色)
  │
  ├── center: StackPane (视频主区域)
  │        ├── ImageView fx:id="pauseImage"  ← 暂停占位图（默认显示）
  │        ├── ImageView fx:id="videoView"    ← 摄像头画面（监测时显示）
  │        └── Canvas fx:id="overlayCanvas"   ← 关键点叠加
  │
  ├── right: VBox (仪表盘, 240px 宽)
  │        ├── Label "人物列表" (section-title)
  │        ├── VBox fx:id="faceList" (动态人脸卡片列表, 可滚动, flex:1)
  │        │     ├── [检测到 N 人时动态插入 N 张 FaceCard]
  │        │     ├── [无人时显示 "暂未检测到人脸"]
  │        │     └── FaceCard:
  │        │           ├── HBox: Label "主脸" (状态色) + Label "正常·12"
  │        │           └── HBox: ProgressBar (mini EAR) + Label "0.312"
  │        ├── Separator (淡灰虚线)
  │        ├── Label "运行时长: 00:00"
  │        └── VBox (底部控制区, 固定高度)
  │              ├── section-title "预览切换"
  │              ├── 画面: 暂停/监测 切换
  │              └── 人数: 数字输入框
  │
  └── bottom: HBox (状态栏, 24px)
             ├── Label "观测未启" (带状态圆点)
             ├── Label "画境: --×--"
             ├── Label "模型在线"
             └── Label "-- fps"
```

### 尺寸规格

| 区域 | 尺寸 | 说明 |
|------|------|------|
| 主窗口 | 1080 × 660 | 紧凑尺寸，减少空白 |
| 视频区 | 撑满 center，维持 4:3 | 自适应 |
| 仪表盘 | 240 × 撑满 | 紧凑排列 |
| 环形指示器 | 120×120 | 小巧 |
| 工具栏 | 44px | |
| 状态栏 | 24px | |

---

## 四、暂停状态显示图片

**需求**：未开始监测时，视频区域展示一张占位图片，不显示黑屏。

**实现方式**：
- StackPane 中放置 `pauseImage`（默认 visible=true）和 `videoView`（默认 visible=false）
- 点击开始监测时切换两者的 visible
- 图片铺满 StackPane，`preserveRatio=true`，居中裁剪

**图片建议**：清新风格的插画或场景图，色调与暖白主题协调（含浅粉/薄荷/雾蓝元素）。

---

## 五、关键交互流程

### 待机态
- 显示暂停占位图，仪表盘 `--`，状态「观测未启」
- 底部状态栏圆点灰色，文字「观测未启」

### 监测态
- 暂停图隐藏，摄像头画面显示
- 按钮变为「■ 停止监测」
- 底部状态栏圆点变绿色（#A8E6CF），文字「观测已启」
- 数值实时更新

### 检测到人脸
- 478 关键点叠加
- 每张人脸眼部以**各自状态色**连线（薄荷/浅琥珀/珊瑚粉）
- 每张人脸框上方显示各自 EAR 标签
- 画面左下角显示检测人数 `👤 检测到 N 人`

### 多人脸场景 — 各自独立疲劳判定
- 每张人脸拥有**独立的** EAR 计算 + 疲劳指数 + FatigueState
- 视频画面中每张人脸的眼部轮廓颜色 = 该人脸当前状态色
- 右侧仪表盘以**动态卡片列表**展示每个人脸的实时数据：
  - **检测到几人就生成几张卡片**，无人时显示「暂未检测到人脸」
  - 每张卡片内容：
    - 人脸名称（主脸 / 人脸2 / 人脸3...）+ 状态标签，同一行
    - mini EAR 进度条 + 数值
    - 卡片边框/文字颜色 = 该人脸当前的状态色
  - 卡片列表 **可滚动**（overflow-y: auto），当人数过多时自动出现滚动条
  - 列表按人脸在画面中的面积降序排列

### 疲劳预警
- 每张人脸独立触发预警
- **任何人**达到重度疲劳 → 全局闪烁 + 报警音
- 预警时仪表盘中对应人脸的卡片边框脉冲闪烁（cardPulse 动画）
- EAR 骤降 → 进度条颜色渐变
- 重度疲劳（≥60）：仪表盘边框珊瑚粉脉冲闪烁 + 报警音

### 停止
- 恢复待机态，显示占位图

---

## 六、FXML 骨架

```xml
<BorderPane fx:controller="com.fatigue.controller.MainController"
            stylesheets="@../css/style.css"
            styleClass="root-pane">

    <top>
        <ToolBar styleClass="toolbar">
            <Button fx:id="toggleButton" styleClass="btn-monitor"
                    text="▶ 开始监测" onAction="#onToggleMonitor" />
            <Region HBox.setHgrow="ALWAYS" />
            <Label styleClass="fps-label" text="帧率: -- fps" />
            <Separator orientation="VERTICAL" />
            <Label fx:id="statusLabel" styleClass="status-badge"
                   text="★ 正常" />
        </ToolBar>
    </top>

    <center>
        <StackPane styleClass="video-container">
            <ImageView fx:id="pauseImage"
                       styleClass="pause-image"
                       preserveRatio="true" />
            <ImageView fx:id="videoView" visible="false"
                       preserveRatio="false" fitWidth="640" fitHeight="480" />
            <Canvas fx:id="overlayCanvas" width="640" height="480" />
        </StackPane>
    </center>

    <right>
        <VBox styleClass="dashboard" spacing="4">
            <Label text="人物列表" styleClass="section-title" />

            <!-- 人脸卡片列表 — 动态生成，flex:1 可滚动 -->
            <VBox fx:id="faceList" styleClass="face-list" spacing="4">
                <!-- 由 Java 代码动态添加/移除 FaceCard -->
                <!-- 无人时显示: <Label text="暂未检测到人脸" styleClass="empty-list-msg" /> -->
            </VBox>

            <Separator styleClass="dash-sep" />

            <Label fx:id="timeLabel" text="运行时长: 00:00"
                   styleClass="time-text" />
        </VBox>
    </right>

    <bottom>
        <HBox styleClass="status-bar">
            <Label fx:id="observeLabel">
                <graphic><Circle fx:id="observeDot" radius="3" fill="#B0B0C8" /></graphic>
                观测未启
            </Label>
            <Label fx:id="resolutionLabel" text="画境: --×--" />
            <Label fx:id="modelLabel" text="模型在线" />
            <Region HBox.setHgrow="ALWAYS" />
            <Label fx:id="fpsLabel" text="-- fps" />
        </HBox>
    </bottom>

</BorderPane>
```

---

## 七、CSS 样式要点

```css
/* ───── 根容器：暖白渐变底色 ───── */
.root-pane {
    -fx-background-color: linear-gradient(to bottom, #FFF9F5, #FDF6F0);
    -fx-font-family: "Noto Sans CJK SC", "PingFang SC", "Microsoft YaHei", sans-serif;
}

/* ───── 工具栏 ───── */
.toolbar {
    -fx-background-color: #FFFFFF;
    -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.04), 8, 0, 0, 2);
    -fx-padding: 6 16;
    -fx-min-height: 44;
    -fx-spacing: 10;
}

/* ───── 按钮 — pill 形状 ───── */
.btn-monitor {
    -fx-background-color: #F0ECF5;
    -fx-border-color: #E0DCE8;
    -fx-border-width: 1;
    -fx-border-radius: 20;
    -fx-background-radius: 20;
    -fx-text-fill: #5A5A7A;
    -fx-font-size: 13px;
    -fx-padding: 6 24;
    -fx-cursor: hand;
}
.btn-monitor:hover {
    -fx-background-color: #F5F0FF;
    -fx-border-color: #C3AED6;
    -fx-text-fill: #4A4A6A;
}

/* ───── 视频容器 — 圆角 + 阴影 ───── */
.video-container {
    -fx-background-color: #FFFFFF;
    -fx-background-radius: 8;
    -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.06), 10, 0, 0, 3);
    -fx-padding: 4;
}

/* ───── 仪表盘 — 纯白面板 ───── */
.dashboard {
    -fx-background-color: #FFFFFF;
    -fx-border-color: #EEEEF5;
    -fx-border-width: 0 0 0 1;
    -fx-padding: 12 14;
    -fx-spacing: 4;
}

/* ───── 分区标题 ───── */
.section-title {
    -fx-text-fill: #B0B0C8;
    -fx-font-size: 9px;
    -fx-font-weight: bold;
    -fx-letter-spacing: 1.2;
    -fx-padding: 4 0 2 0;
}

/* ───── EAR 进度条 ───── */
.ear-bar > .track {
    -fx-background-color: #F0ECF5;
    -fx-background-radius: 6;
}
.ear-bar > .bar {
    -fx-background-color: #A8E6CF;
    -fx-background-radius: 6;
}

/* ───── 指标数值 (等宽数字) ───── */
.metric-value {
    -fx-text-fill: #4A4A6A;
    -fx-font-family: "JetBrains Mono", "Consolas", monospace;
    -fx-font-size: 20;
    -fx-font-weight: bold;
}

/* ───── 环形疲劳指示器 ───── */
.fatigue-ring {
    -fx-progress-color: #A8E6CF;
}
.fatigue-ring > .indicator {
    -fx-border-color: #A8E6CF;
    -fx-border-width: 2.5;
}

/* ───── 环内数值叠层 ───── */
.fatigue-number {
    -fx-text-fill: #4A4A6A;
    -fx-font-family: "JetBrains Mono", "Consolas", monospace;
    -fx-font-size: 28;
    -fx-font-weight: bold;
}
.fatigue-status {
    -fx-text-fill: #8A8AA0;
    -fx-font-size: 12;
}

/* ───── 状态文字 ───── */
.state-text {
    -fx-font-size: 15;
    -fx-font-weight: bold;
}

/* ───── 状态徽章 ───── */
.status-badge {
    -fx-font-size: 13px;
    -fx-font-weight: bold;
    -fx-text-fill: #A8E6CF;
}

/* ───── 运行时长 ───── */
.time-text {
    -fx-text-fill: #B0B0C8;
    -fx-font-size: 11;
}

/* ───── 人脸卡片列表（可滚动） ───── */
.face-list {
    -fx-padding: 2 0;
    -fx-spacing: 4;
}

.face-card {
    -fx-background-color: #FDF9F5;
    -fx-background-radius: 6;
    -fx-border-width: 1.5;
    -fx-border-radius: 6;
    -fx-padding: 6 10;
    -fx-spacing: 2;
    -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.03), 4, 0, 0, 1);
}
.face-card.mild {
    -fx-border-color: #FFD3B6;
}
.face-card.severe {
    -fx-border-color: #FF8B94;
}

.face-name {
    -fx-font-size: 11px;
    -fx-font-weight: bold;
}

.face-ear-row {
    -fx-spacing: 6;
}

.face-ear-bar {
    -fx-pref-width: 80;
    -fx-pref-height: 4;
}
.face-ear-bar > .track {
    -fx-background-color: #F0ECF5;
    -fx-background-radius: 3;
}
.face-ear-bar > .bar {
    -fx-background-radius: 3;
}

.face-ear-value {
    -fx-font-family: "JetBrains Mono", "Consolas", monospace;
    -fx-font-size: 11px;
    -fx-font-weight: bold;
    -fx-text-fill: #4A4A6A;
}

.face-fatigue-text {
    -fx-font-size: 10px;
    -fx-text-fill: #8A8AA0;
}

.empty-list-msg {
    -fx-text-fill: #C0C0D0;
    -fx-font-size: 10px;
    -fx-text-alignment: center;
    -fx-padding: 20 0;
}

/* ───── 分隔线 ───── */
.dash-sep {
    -fx-opacity: 0.5;
}

/* ───── 底部状态栏 ───── */
.status-bar {
    -fx-background-color: #F8F4F0;
    -fx-border-color: #E8E8EE transparent transparent transparent;
    -fx-border-width: 1 0 0 0;
    -fx-text-fill: #B0B0C8;
    -fx-font-size: 11;
    -fx-padding: 2 16;
    -fx-spacing: 18;
}

/* ───── 状态标签标签 ───── */
.tag {
    -fx-padding: 2 8;
    -fx-background-radius: 10;
    -fx-font-size: 10;
    -fx-font-weight: bold;
}
.tag-normal {
    -fx-background-color: rgba(168,230,207,0.15);
    -fx-text-fill: #8CD4BA;
}
.tag-mild {
    -fx-background-color: rgba(255,211,182,0.2);
    -fx-text-fill: #E8BFA0;
}
.tag-severe {
    -fx-background-color: rgba(255,139,148,0.15);
    -fx-text-fill: #E87580;
}
```

---

## 八、视觉细节要点

### 8.1 圆角体系

| 元素 | 圆角半径 | 说明 |
|------|----------|------|
| 窗口 | 无 | 系统窗口，不留自定义圆角 |
| 视频容器 | 8px | 卡片感，与内部画面留 4px padding |
| 按钮 | 20px | pill 形状，柔和 |
| ProgressBar | 6px | 轨道和填充统一 |
| Canvas 画面 | 4px | 轻微圆角 |
| 人脸卡片 | 6px | 紧凑小卡片 |
| 人脸标签 | 8px | 半透明衬底 |

### 8.2 阴影体系

| 层级 | 阴影值 | 用途 |
|------|--------|------|
| 1 | `rgba(0,0,0,0.04) 0 2px 8px` | 工具栏轻微浮起 |
| 2 | `rgba(0,0,0,0.06) 0 3px 10px` | 视频卡片浮起 |
| 3 | `rgba(0,0,0,0.03) 0 1px 3px` | 按钮/卡片微浮起 |

### 8.3 多人脸颜色分配

每张人脸独立判定疲劳状态，眼部轮廓颜色 = 该人脸当前状态色（不固定颜色）：

| 人脸状态 | 眼部轮廓颜色 |
|----------|-------------|
| 正常 | `#A8E6CF` 薄荷 |
| 轻度疲劳 | `#FFD3B6` 浅琥珀 |
| 重度疲劳 | `#FF8B94` 珊瑚粉 |

> 多人同框时每张人脸框上方显示各自 EAR 标签（等宽小字），仪表盘列表同步显示每个人的 EAR + 疲劳值。
> 完全动态：检测出几人就显示几人，不设上限硬编码（上限20人）。仪表盘列表可滚动（auto scrollbar），底部控件自动换行。

### 8.4 状态过渡

| 切换 | 效果 |
|------|------|
| 正常→轻度 | ProgressBar 颜色 0.4s 淡入淡出 |
| 轻度→重度 | 仪表盘边框脉冲 0.3s + 环辉光增强 |
| 重度→正常 | 闪烁平复，辉光 0.8s 淡出 |
| 待机→监测 | pauseImage → videoView 交叉淡入 0.3s |

### 8.5 重度疲劳卡片脉冲动画

```css
@keyframes cardPulse {
    0%, 100% { box-shadow: 0 0 0 0 rgba(255,139,148,0); }
    50% { box-shadow: 0 0 8px 2px rgba(255,139,148,0.2); }
}
```

---

## 九、实现优先级

| 优先级 | 内容 | 说明 |
|--------|------|------|
| P0 | 浅色背景 + 圆角卡片视觉体系 | 窗口 #FFF9F5→#FDF6F0 渐变 |
| P0 | 三态颜色切换（薄荷/浅琥珀/珊瑚粉） | 见配色方案 |
| P0 | 暂停占位图片 + visible 切换 | 两个 ImageView 互斥显示 |
| P1 | 紧凑布局（窗口 1080×660，仪表盘 240px） | 最大化视频区域 |
| P1 | 动态人脸卡片列表（可滚动，flex:1） | 检测几人显示几张 |
| P1 | Pill 形状圆角按钮 | border-radius: 20 |
| P1 | 统一阴影层级 | 工具栏/视频卡片/按钮三级 |
| P1 | 多人脸各自独立状态色 | 每张人脸眼部轮廓色 = 其状态色 |
| P1 | 画面左下角检测人数 badge | `👤 检测到 N 人` |
| P2 | 待机↔监测交叉淡入动画 | Timeline 0.3s |
| P2 | 状态间平滑颜色过渡 | CSS transition 模拟 |
| P2 | 重度疲劳卡片脉冲动画 | cardPulse keyframe |
| P2 | 状态栏观测圆点切换 | 灰 ↔ 薄荷绿 |
