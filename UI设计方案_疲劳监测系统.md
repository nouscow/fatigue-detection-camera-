# UI 设计方案 · 人物疲劳监测摄像头

> 原神 · 璃月星夜主题 / 给 designer 樊参考
>
> 设计语言：星辉夜幕 · 璃月金纹 · 元素回响
>
> ✅ 已于 2026-07-09 全部实现（style.css + main.fxml + MainController + FatigueState + App）

---

## 一、设计理念

本界面以**原神·璃月**地区为灵感来源，融合星夜 + 金岩基调。窗口如提瓦特夜空般深邃，控件边缘点缀琥珀金纹样，状态色对应不同的元素力：

| 状态 | 元素对应 | 设计意图 |
|------|----------|----------|
| 🟢 正常 | **风**（翠青） | 轻柔、平和的运转状态 |
| 🟡 轻度疲劳 | **岩**（明黄） | 厚重、警示开始积累 |
| 🔴 重度疲劳 | **火**（焰红） | 危急、需立即行动 |

> **字体建议**：
> - 标题/数值：思源宋体（Source Han Serif / Noto Serif CJK）
> - 正文/标签：思源黑体（Source Han Sans / Noto Sans CJK）
> - 提示文字：同正文，字号减一档

---

## 二、色板总览（璃月星夜）

### 2.1 核心元素色

| 元素 | 色名 | 色值 (HEX) | 原神意象 | 应用 |
|------|------|------------|----------|------|
| 🟤 琥珀金 | `#D4AF37` | 璃月黄金屋、岩元素 | 标题、边框、高亮文字、仪表盘辉光 |
| 🔵 夜幕蓝 | `#0B1A2E` | 璃月夜景、层岩巨渊 | 窗口背景，深邃星空底衬 |
| 🟣 霓裳紫 | `#7B5DB0` | 角色立绘、元素爆发 UI | 按钮 hover、强调色 |
| ⚪ 琉璃白 | `#F5E6C8` | 璃月建筑、宣纸 | 主文字、进度条底色 |

### 2.2 三态疲劳色（核心语义色）

| 状态 | 疲劳指数 | 元素 | 色名 | 色值 (HEX) | 用途 |
|------|----------|------|------|------------|------|
| 🟢 正常 | 0–29 | 风 | **翠青** | `#7BE0AD` | ProgressBar、状态文字、仪表盘指针 |
| 🟡 轻度疲劳 | 30–59 | 岩 | **明黄** | `#F5D742` | ProgressBar、状态文字、辉光 |
| 🔴 重度疲劳 | 60–100 | 火 | **焰红** | `#FF6B35` | 闪烁背景、报警文字、脉冲光环 |

> 对比原方案（普通绿 `#2ECC71` / 黄 `#F1C40F` / 红 `#E74C3C`）：
> - 翠青色更柔和通透，适配暗色背景
> - 明黄色带岩元素质感（偏橙金的黄）
> - 焰红色更具攻击性，预警识别度更高

### 2.3 暗色主题色板

```
                ┌─ 星芒 ──────────────────┐
                │  #F5E6C8  琉璃白（主文字） │
                │  #908A70  星尘灰（辅助文字）│
                └──────────────────────────┘

        ┌─────── 璃月金 ────────┐
        │  #D4AF37  琥珀金（标题/边框） │
        │  #F5D742  明黄（高亮/强调)    │
        └──────────────────────────┘

┌─────────────── 夜幕底色 ─────────────────┐
│  #0B1A2E  渊海蓝（最深 — 窗口背景）         │
│  #0F1D36  层岩蓝（中 — 内容区背景）         │
│  #1A2A4A  云来蓝（浅 — 卡片/面板背景）      │
│  #243655  孤云紫（微亮 — hover 底色）      │
└────────────────────────────────────────┘

        ┌─────── 元素强调色 ────────┐
        │  #7B5DB0  霓裳紫（按钮 hover）  │
        │  #4FC3F7  沧澜蓝（超链接/图标）  │
        │  #7BE0AD  翠青（正常态）        │
        └────────────────────────────┘
```

| 元素 | 色值 | 原神意象 | 说明 |
|------|------|----------|------|
| 窗口背景 | `#0B1A2E` | 渊海 — 璃月夜景 | 最底层夜空 |
| 面板/卡片背景 | `#1A2A4A` | 云来海 — 远山 | 视频区、仪表盘底衬 |
| 面板内部 | `#0F1D36` | 层岩巨渊 — 深岩 | 次级面板分隔 |
| 面板边框 | `#D4AF37` | 黄金屋 — 琥珀金 | 分割线、卡片描边 |
| 主文字 | `#F5E6C8` | 琉璃白 — 宣纸 | 标题、标签、数值 |
| 次要文字 | `#908A70` | 星尘 — 暗淡星光 | 帧率、提示信息 |
| 强调色 (Accent) | `#D4AF37` | 岩元素 — 金石 | 按钮、开关、选中态 |
| Hover 底色 | `#243655` | 孤云阁 — 暮色 | 鼠标悬停背景 |

---

## 三、总体布局（BorderPane 三层结构）

```
 ╔══════════════════════════════════════════════════════════════════════╗
 ║  ┌────────────────────────────────────────────────────────────────┐  ║
 ║  │  ◆ 设置               [ ▶ 开始监测 ]    帧率: 29fps   ★ 正常 │  ║  ← 顶部工具栏（高 50px）
 ║  │   ════════════════════════════════════════════════════════    │  ║     bg: 渐变 #0F1D36 → #1A2A4A
 ║  │  璃月·天衡 | 岩盾 | 「千岩牢固，重嶂不移」                  │  ║     gold 分隔线
 ║  └────────────────────────────────────────────────────────────────┘  ║
 ║  ┌──────────────────────────────┬─────────────────────────────────┐  ║
 ║  │                              │  ┌ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┐  │  ║
 ║  │                              │    ◆ 神之眼 · 实时 EAR          │  ║
 ║  │      璃月 · 群玉阁映像        │  │ ████████░░  0.31    [翠青]│  │  ║
 ║  │                              │    ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─    │  ║
 ║  │      ┌──────────────┐       │  │ ◆ 洞悉 · 疲劳指数           │  │  ║
 ║  │      │              │       │    ┌──────────────────────┐      │  ║
 ║  │      │  摄像头画面    │       │  │ │        ★           │      │  ║
 ║  │      │  4:3 原始比例  │       │  │ │   ┌───────┐        │      │  ║
 ║  │      │  (叠加关键点)  │       │  │ │   │  12   │        │      │  ║
 ║  │      │              │       │  │ │   │  正常  │        │      │  ║
 ║  │      └──────────────┘       │  │ │   └───────┘        │      │  ║
 ║  │                              │  │ │   ProgressIndicator │      │  ║
 ║  │                              │  │ └──────────────────────┘      │  ║
 ║  │                              │    ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─    │  ║
 ║  │                              │  │ ◆ 状态 · 「岩盾」            │  ║
 ║  │                              │    ★ 正常 (翠青)                │  ║
 ║  │                              │  │ ★ 轻度 (明黄)  预警中       │  ║
 ║  │                              │    ★ 重度 (焰红)  ⚠ 闪烁 !     │  ║
 ║  │                              │  │ 运行时长: 02:35             │  ║
 ║  │                              │    ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─    │  ║
 ║  └──────────────────────────────┴─────────────────────────────────┘  ║
 ║  ┌────────────────────────────────────────────────────────────────┐  ║
 ║  │  ⚗ 神机已启  |  画境: 640×480  |  百闻牌在线  |  29 fps      │  ║  ← 底部状态栏（高 28px）
 ║  │  璃月港 · 玉衡阁 · 刻晴司巡察                                  │  ║     bg: #0A1426, gold 文字
 ║  └────────────────────────────────────────────────────────────────┘  ║
 ╚══════════════════════════════════════════════════════════════════════╝
```

### 布局层级关系

```
BorderPane
  ├── top:    ToolBar (HBox)  ← 岩纹渐变背景，gold 分隔线
  ├── center: StackPane
  │            ├── ImageView (摄像头画面，640×480, preserveRatio=true)
  │            └── Canvas (关键点叠加层 — 翠青色眼部轮廓，640×480)
  ├── right:  VBox (仪表盘)
  │            ├── "神之眼 · EAR" 标题 (gold 小图标 ◆)
  │            ├── ProgressBar (翠青/明黄/焰红 三态)
  │            ├── "洞悉 · 疲劳指数" 标题
  │            ├── ProgressIndicator (圆形 + 外圈辉光)
  │            │    └── fatigueLabel (数值 + 状态文字叠加在环内)
  │            ├── 状态文字 (颜色跟随状态切换)
  │            └── 运行时长 (mm:ss)
  └── bottom: HBox (状态栏) ← 小号琉璃白文字，底部金线描边
```

### 尺寸规格

| 区域 | 尺寸 | 说明 |
|------|------|------|
| 主窗口 | 1280 × 720 | 常见 720p，居中启动 |
| 视频区 | 640 × 480 (4:3) | 摄像头原始比例，不拉伸 |
| 仪表盘 | 300 × 520 | 比原方案略宽，容纳辉光效果 |
| 工具栏 | 1280 × 54 | 包含分隔线 |
| 状态栏 | 1280 × 28 | 底部通栏 |

---

## 四、仪表盘配色映射

```
ProgressIndicator (圆形仪表  —  「洞悉之眼」)
  ├── 正常 0–29   →  stroke: #7BE0AD (翠青)
  │                   外圈辉光: rgba(123,224,173,0.3)
  ├── 轻度 30–59  →  stroke: #F5D742 (明黄)
  │                   外圈辉光: rgba(245,215,66,0.4)
  └── 重度 60–100 →  stroke: #FF6B35 (焰红)
                      外圈辉光: rgba(255,107,53,0.6) + 脉冲动画

ProgressBar (EAR / 指数条  —  「岩脉之轨」)
  ├── 背景轨: #1E2D4A (深岩蓝，带微弱金线纹理)
  └── 进度填充:
        ├── 正常 → #7BE0AD
        ├── 轻度 → #F5D742
        └── 重度 → #FF6B35

状态文字  —  「神之眼·告示」
  ├── "★ 正常"     →  #7BE0AD (翠青，带 ★ 前缀)
  ├── "★ 轻度疲劳"  →  #F5D742 (明黄，右侧追加 ◇ 符号)
  └── "★ 重度疲劳"  →  #FF6B35 (焰红，右侧追加 ⚠ 闪烁)
```

---

## 五、关键交互流程

### 1. 启动 ▶ 「千岩牢固，重嶂不移」

- 窗口中央显示璃月风格启动画面（可选：群玉阁剪影或岩元素徽记）
- 顶部工具栏显示 ◆ 设置 和 [ ▶ 开始监测] 按钮
- 仪表盘所有数值为 `--` 占位，状态显示「待机」

### 2. 点击 [ ▶ 开始监测] → 「神机已启」

- 按钮文字变为 [ ■ 停止监测]，颜色切换为焰红
- CameraService 启动采集线程
- FaceDetector 加载 ONNX 模型 → 状态栏显示「百闻牌在线」（模型已加载）
- ImageView 开始显示摄像头画面
- 右侧仪表盘数值开始实时更新

### 3. 检测到人脸 → 「天衡垂训」

- 画面叠加 478 个关键点（琉璃白小点）
- 眼部关键点以**翠青色** `#7BE0AD` 高亮并连线（形似风元素纹路）
- 右侧仪表盘 EAR ProgressBar 实时更新
- 疲劳指数指示器外圈出现辉光效果

### 4. 闭眼事件 → 「岩盾微损」

- EAR 值骤降 < 0.2
- ProgressBar 颜色渐变：翠青 → 明黄 → 焰红
- 仪表盘状态文字切换，颜色同步变化
- 疲劳指数指示器外圈辉光转为黄/红色

### 5. 重度疲劳 ≥ 60 → 「无留陀」⚠

- 整个 Scene 叠加半透明焰红闪烁层（500ms 间隔）
- 播放报警音（可选用璃月战斗警示音效相近的短促音）
- 状态文字「重度疲劳 ⚠」焰红加粗 + 呼吸动画
- 顶部工具栏出现浮动警告条：「检测到重度疲劳，请立即休息」

---

## 六、预警闪烁配色

| 元素 | 正常态 | 闪烁态 |
|------|--------|--------|
| 预警横幅背景 | `rgba(255,107,53,0)` → 透明 | `rgba(255,107,53,0.25)` 交替 |
| 预警横幅文字 | 隐藏 | `#FF6B35` 焰红 + 加粗 |
| 窗口外发光 | 无 | `rgba(255,107,53,0.2)` 呼吸光晕 |
| 报警图标 ⚠ | 隐藏 | `#FF6B35` 显示 + 旋转动画 |
| 仪表盘边框 | `#D4AF37` 琥珀金 | `#FF6B35` ↔ `#D4AF37` 交替 |

> 闪烁频率：**500ms** 间隔（Timeline 实现），类似原神中角色受击时的红光脉动节奏

---

## 七、FXML 骨架（原神风格 CSS 类名版）

```xml
<BorderPane fx:controller="com.fatigue.controller.MainController"
            stylesheets="@../css/style.css"
            styleClass="root-pane">
    <top>
        <ToolBar styleClass="liyue-toolbar">
            <Button styleClass="btn-settings" text="◆ 设置" />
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
                <Label text="◆" styleClass="icon-gold" />
                <Label text="神之眼 · 实时 EAR" />
            </HBox>
            <ProgressBar fx:id="earBar" styleClass="ear-bar" />

            <!-- 疲劳指数区域 -->
            <HBox styleClass="section-title">
                <Label text="◆" styleClass="icon-gold" />
                <Label text="洞悉 · 疲劳指数" />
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
                <Label text="◆" styleClass="icon-gold" />
                <Label text="状态 · 「岩盾」" />
            </HBox>
            <Label fx:id="statusLabel" text="★ 待机"
                   styleClass="status-text" />
            <Label fx:id="timeLabel" text="⏳ 运行时长: 00:00"
                   styleClass="time-text" />
        </VBox>
    </right>
    <bottom>
        <HBox styleClass="status-bar">
            <Label text="⚗ 神机已启" />
            <Label fx:id="resolutionLabel" text="画境: --×--" />
            <Label fx:id="modelLabel" text="百闻牌在线" />
            <Label fx:id="fpsLabel" text="-- fps" />
        </HBox>
    </bottom>
</BorderPane>
```

---

## 八、CSS 样式要点（style.css 核心片段）

```css
/* ── 璃月夜幕背景 ── */
.root-pane {
    -fx-background-color: linear-gradient(to bottom, #0B1A2E, #0F1D36, #121E3D);
    -fx-font-family: "Noto Sans CJK SC", "Microsoft YaHei", sans-serif;
}

/* ── 金色标题与图标 ── */
.icon-gold {
    -fx-text-fill: #D4AF37;
    -fx-font-size: 14px;
}
.section-title {
    -fx-text-fill: #D4AF37;
    -fx-font-family: "Noto Serif CJK SC", "SimSun", serif;
    -fx-font-size: 13px;
    -fx-font-weight: bold;
    -fx-border-color: transparent transparent #D4AF37 transparent;
    -fx-border-width: 0 0 1px 0;
    -fx-padding: 0 0 4px 0;
}

/* ── 工具栏 ── */
.liyue-toolbar {
    -fx-background-color: linear-gradient(to right, #0F1D36, #1A2A4A, #0F1D36);
    -fx-border-color: #D4AF37 transparent #D4AF37 transparent;
    -fx-border-width: 1px 0 1px 0;
    -fx-padding: 6px 12px;
}

/* ── 按钮 ── */
.btn-monitor {
    -fx-background-color: transparent;
    -fx-border-color: #D4AF37;
    -fx-border-width: 1px;
    -fx-border-radius: 4px;
    -fx-text-fill: #D4AF37;
    -fx-font-family: "Noto Serif CJK SC", serif;
    -fx-font-size: 14px;
    -fx-padding: 4px 20px;
}
.btn-monitor:hover {
    -fx-background-color: rgba(212, 175, 55, 0.15);
    -fx-border-color: #F5D742;
    -fx-text-fill: #F5D742;
}

/* ── EAR 进度条 ── */
.ear-bar > .track {
    -fx-background-color: #1E2D4A;
    -fx-background-radius: 6px;
}
.ear-bar > .bar {
    -fx-background-color: #7BE0AD;   /* 默认翠青 */
    -fx-background-radius: 6px;
}

/* ── 疲劳指数环形指示器 ── */
.fatigue-ring {
    -fx-progress-color: #D4AF37;
}
.fatigue-ring > .indicator {
    -fx-effect: dropshadow(gaussian, #D4AF37, 12, 0.4, 0, 0);
}

/* ── 状态栏 ── */
.status-bar {
    -fx-background-color: #0A1426;
    -fx-border-color: #D4AF37 transparent transparent transparent;
    -fx-border-width: 1px 0 0 0;
    -fx-text-fill: #908A70;
    -fx-font-size: 11px;
    -fx-padding: 2px 12px;
}

/* ── 三态颜色变量 ── */
.root {
    -color-normal: #7BE0AD;       /* 翠青 — 风 */
    -color-mild: #F5D742;         /* 明黄 — 岩 */
    -color-severe: #FF6B35;       /* 焰红 — 火 */
    -color-gold: #D4AF37;         /* 琥珀金 — 璃月金 */
    -color-bg-deep: #0B1A2E;     /* 渊海蓝 */
    -color-bg-mid: #0F1D36;      /* 层岩蓝 */
    -color-bg-surface: #1A2A4A;  /* 云来蓝 */
    -color-text-primary: #F5E6C8; /* 琉璃白 */
    -color-text-secondary: #908A70; /* 星尘灰 */
}
```

---

## 九、原神风格装饰细节建议

### 9.1 星空背景动态效果

在根布局的最底层添加一个 `Canvas`，绘制随机闪烁的星星（仿提瓦特夜空）：

```java
// 伪代码示意 — 在 MainController 中启动
Timeline starTwinkle = new Timeline(
    new KeyFrame(Duration.seconds(2), e -> {
        // 随机修改星星的透明度 0.3 ↔ 1.0
    })
);
starTwinkle.setCycleCount(Timeline.INDEFINITE);
starTwinkle.play();
```

### 9.2 岩元素纹路边框

对仪表盘面板使用 CSS 背景图片或 `-fx-border-image`，叠加璃月风格的回纹/云雷纹 SVG 图案（建议从原神 UI 解包素材中提取或手绘简化版）。

### 9.3 状态切换动画

| 状态切换 | 动画效果 |
|----------|----------|
| 正常→轻度 | ProgressBar 颜色渐变 0.5s（翠青→明黄） |
| 轻度→重度 | 仪表盘外圈出现脉冲辉光 0.3s + 颜色渐变 |
| 重度→正常 | 闪烁平息，辉光淡出 1s 过渡 |

### 9.4 角色彩蛋（可选）

在启动画面或关于页面加入璃月角色 Q 版形象及台词：

| 角色 | 台词 | 触发条件 |
|------|------|----------|
| 刻晴 | 「工作还没做完，可不能偷懒哦。」 | 首次点击开始监测 |
| 钟离 | 「契约既成，食言者当受食岩之罚。」 | 模型加载成功 |
| 胡桃 | 「哈！再盯着看，眼睛都要变成这样啦——」 | 检测到闭眼 |
| 七七 | 「椰奶……想喝……」 | 误报/无人脸（卖萌） |

> **备注**：角色彩蛋属于锦上添花，核心 UI 定稿后再考虑加入。如时间紧张，优先保证星夜背景 + 金色边框的质感的实现。

---

## 十、实现优先级

| 优先级 | 内容 | 状态 |
|--------|------|------|
| P0 | 暗色背景 + 金色边框 + 工具栏 gold 装饰 | ✅ 已完成 |
| P0 | 三态颜色切换（翠青/明黄/焰红） | ✅ 已完成 |
| P0 | ProgressIndicator 替代 ProgressBar（疲劳指数环形） | ✅ 已完成 |
| P0 | 底部状态栏（神机已启/画境/百闻牌在线） | ✅ 已完成 |
| P0 | 运行时长计时器 | ✅ 已完成 |
| P0 | 眼部关键点叠加层（翠青轮廓 + 琉璃白圆点 + 明黄虚线） | ✅ 已完成 |
| P1 | 仪表盘 ProgressIndicator 辉光效果 | 🟡 CSS 基础辉光已有 |
| P1 | 状态文字颜色动画过渡 | 🟡 颜色切换已有，动画待加 |
| P2 | 星空背景闪烁 Canvas | 🔴 未实现 |
| P2 | 回纹 SVG 边框装饰 | 🔴 未实现 |
| P3 | 角色台词彩蛋 | 🔴 未实现 |
