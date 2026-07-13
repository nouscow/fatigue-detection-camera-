# UI 设计方案 · 人物疲劳监测系统

> 暖色调/薰衣草主题
>
> 设计语言：温暖柔和 · 暖白底色 · 薰衣草紫强调 · 清新通透
>
> 色板：暖白霜底色，薰衣草紫主色，薄荷/浅琥珀/珊瑚粉三态，纯白内容区
>
> 风格：温暖安静、现代工具感、专注于数据呈现而非装饰

---

## 一、设计理念

本界面采用**暖色调设计语言**，以薰衣草紫（Lavender）为核心强调色，搭配暖白霜底色营造温暖、通透的视觉感受。整体风格追求柔和克制，不添加多余装饰，让用户注意力集中在监测数据本身。

三态颜色选用低饱和度的 pastel 色系，视觉柔和但区分度足够。

| 状态 | 色名 | 设计意图 |
|------|------|----------|
| 正常 | **薄荷** `#A8E6CF` | 清新、平静，不打扰，安心感 |
| 轻度疲劳 | **浅琥珀** `#FFD3B6` | 温暖、留意，柔和的提醒 |
| 重度疲劳 | **珊瑚粉** `#FF8B94` | 关注但不恐慌，醒目但不刺眼 |

> **字体方案**：
> - 全局字体：`"Noto Sans CJK SC", "PingFang SC", "Microsoft YaHei", system-ui`
> - Noto Sans CJK SC 提供中日韩全覆盖
> - Microsoft YaHei 保障 Windows 中文可读性
> - system-ui 作为兜底确保系统级兼容

---

## 二、色板总览（暖色调/薰衣草主题）

### 2.1 种子色（CSS 变量）

| 变量名 | 色值 (HEX) | 名称 | 应用 |
|--------|-----------|------|------|
| `--seed-bg` | `#F0ECF5` | 雾薰衣草 | 全局背景底色 |
| `--seed-fg` | `#4A4A6A` | 柔灰黑 | 主要文字 |
| `--seed-primary` | `#C3AED6` | 薰衣草紫 | 标题装饰、按钮边框、分隔线 |
| `--seed-accent` | `#B09EC8` | 浅薰衣草 | 辅助强调 |
| `--seed-surface` | `#FDF6F0` | 暖白霜 | 卡片/面板表面色 |
| `--state-normal` | `#A8E6CF` | 薄荷 | 正常状态色 |
| `--state-mild` | `#FFD3B6` | 浅琥珀 | 轻度疲劳状态色 |
| `--state-severe` | `#FF8B94` | 珊瑚粉 | 重度疲劳状态色 |

### 2.2 三态疲劳色（核心语义色）

| 状态 | 疲劳指数 | 色名 | 色值 (HEX) | 用途 |
|------|----------|------|-----------|------|
| 正常 | 0–29 | **薄荷** | `#A8E6CF` | ProgressBar、环形指示器、状态文字、辉光 |
| 轻度疲劳 | 30–59 | **浅琥珀** | `#FFD3B6` | ProgressBar、环形指示器、辉光 |
| 重度疲劳 | 60–100 | **珊瑚粉** | `#FF8B94` | 闪烁、报警文字、脉冲光环 |

### 2.3 浅色主题完整色板

```
                        ┌────── 文字色阶 ───────┐
                        │  #4A4A6A  柔灰黑（主文字）│
                        │  #5A5A7A  次文字          │
                        │  #8A8AA0  淡紫灰（辅助） │
                        │  #B0B0C8  浅灰紫（弱化） │
                        │  #C0C0D0  极浅（占位/标签）│
                        └──────────────────────┘

                ┌──────────── 强调点缀 ────────────┐
                │  #C3AED6  薰衣草紫（分隔/装饰/按钮）│
                │  #B09EC8  浅薰衣草（辅助强调）     │
                └──────────────────────────────────┘

     ┌─────────────── 底色阶 (由浅到深) ──────────────────┐
     │  #FDF6F0  暖白霜（主背景色 / 卡片表面色）             │
     │  #FFFFFF  纯白（右侧面板 / 工具栏）                  │
     │  #FDF9F5  暖白微霜（人脸卡片底色）                   │
     │  #F8F4F0  米灰（状态栏背景）                         │
     │  #F5F0FF  浅薰衣草白（hover 底色 / 渐变终点）        │
     │  #F0ECF5  雾薰衣草（选中底色 / 按钮默认底色）        │
     │  #E8E0F0  深薰衣草（hover/press 反馈）               │
     └──────────────────────────────────────────────────┘

     ┌─────────── 视频区域色 ───────────┐
     │  #2A2540  深紫（视频区背景）       │
     │  #1E1A30  极深紫（视频区暗角）     │
     └───────────────────────────────────┘

     ┌─────────── 阴影 & 边框 ───────────┐
     │  rgba(195,174,214,0.20)  浅紫边框  │
     │  rgba(195,174,214,0.12)  极淡分隔线│
     │  rgba(0,0,0,0.04)  级别1 阴影      │
     │  rgba(168,230,207,0.30)  薄荷边框  │
     └───────────────────────────────────┘
```

| 元素 | 色值 | 说明 |
|------|------|------|
| 全局背景渐变 | `#FDF6F0 → #F0ECF5 → #F5F0FF` | 暖白到雾薰衣草，纵向渐变 |
| 工具栏 | `#FFFFFF` | 纯白 + 底部微阴影 |
| 右侧面板 | `#FFFFFF` | 纯白 + 左侧微边框 |
| 状态栏 | `#F8F4F0` | 米灰，视觉下沉 |
| 人脸卡片 | `#FDF9F5` | 暖白微霜底 + 状态色边框 |
| 视频区 | `#2A2540` | 深紫底，突出摄像头画面 |
| 主文字 | `#4A4A6A` | 柔灰黑，比纯黑柔和 |
| 辅助文字 | `#8A8AA0` | 淡紫灰，用于帧率等次要信息 |
| 弱化文字 | `#B0B0C8` | 用于运行时长、占位文本 |
| 强调色 | `#C3AED6` | 薰衣草紫，按钮边框、装饰线条 |
| hover底色 | `#F5F0FF` | 浅薰衣草白，柔和反馈 |
| 按钮默认 | `#F0ECF5` 边框 `#E0DCE8` | 雾薰衣草底 + 灰紫边框 |
| 按钮 hover | `#F5F0FF` 边框 `#C3AED6` | 更亮薰衣草 + 薰衣草边框 |

---

## 三、总体布局（BorderPane 结构）

```
 ╔══════════════════════════════════════════════════════════════════════╗
 ║  ┌────────────────────────────────────────────────────────────────┐  ║
 ║  │  人物疲劳监测系统  | 实时视觉分析    [开始监测] │ --fps │ ● 待机  ⚙ │  ║  ← 顶部工具栏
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
 ║  │                              │  │ │ EAR ██████░░░░ 0.198   ││  │  ║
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
```

### 布局层级关系

```
BorderPane
  ├── top:    HBox (toolbar, 50px高, bg: #FFFFFF)
  │            ├── toolbar-title "人物疲劳监测系统"
  │            ├── toolbar-subtitle "实时视觉分析"
  │            ├── Pane (弹性占位，HBox.setHgrow=ALWAYS)
  │            ├── btn-monitor "开始监测" / "停止监测" (pill shape, radius 20)
  │            ├── Separator (toolbar-divider)
  │            ├── fpsLabel (toolbar-fps)
  │            ├── Separator (toolbar-divider)
  │            ├── Circle (statusIndicator, toolbar-status-dot)
  │            ├── "待机" text (toolbar-status-text)
  │            └── settingsButton "⚙" (btn-settings, 36x36)
  │
  ├── center: StackPane (videoPane, 640x480 fixed, bg: #2A2540)
  │            ├── ImageView (videoView, 640x480, preserveRatio=false)
  │            └── Canvas (landmarkCanvas, 640x480, 眼部关键点叠加层)
  │
  ├── right:  VBox (face-list-panel, 340px fixed, bg: #FFFFFF)
  │            ├── face-list-header (HBox):
  │            │    ├── faceCountBadge "N" (face-list-num, 薰衣草圆徽标)
  │            │    ├── "多脸监测" title (face-list-title)
  │            │    ├── Pane (弹性占位)
  │            │    └── "实时追踪" subtitle (face-list-sub)
  │            └── ScrollPane (face-list-scroll, 透明背景, 隐藏滚动条):
  │                 └── VBox (faceListPane / face-list-cards, spacing=8)
  │                      └── [face-card * N]
  │
  └── bottom: HBox (status-bar, 32px高, bg: #F8F4F0)
               ├── "观测已启" (status-item)
               ├── Separator (status-divider)
               ├── "画境: --x--" (resolutionLabel, status-item)
               ├── Separator (status-divider)
               ├── "模型在线" (modelLabel, status-item)
               ├── Pane (弹性占位)
               ├── "运行时长: 00:00" (timeLabel, status-item)
               ├── Separator (status-divider)
               └── "视觉智能实验室" (status-brand)
```

### 人脸卡片结构（face-card）

```
VBox (face-card / face-card-normal | face-card-mild | face-card-severe)
  ├── card-header (HBox):
  │    ├── face-id-badge "#N" (薰衣草紫底, 圆角4)
  │    ├── Pane (弹性占位)
  │    └── card-state label (文字色随状态变化)
  │
  ├── metric-row EAR (HBox):
  │    ├── "EAR" (metric-label, 淡紫灰)
  │    ├── ProgressBar (metric-bar / metric-bar-mild / metric-bar-severe, 3px高)
  │    └── "0.xxx" (metric-value-text)
  │
  ├── metric-row 疲劳 (HBox):
  │    ├── "疲劳" (metric-label, 淡紫灰)
  │    ├── ProgressBar (metric-bar / metric-bar-mild / metric-bar-severe, 3px高)
  │    └── "NN" (metric-value-text)
  │
  └── gauge-container (VBox 80px宽):
       ├── ProgressIndicator (gauge-ring / gauge-ring-mild / gauge-ring-severe, 80x80)
       └── VBox:
            ├── gauge-value "NN"
            └── gauge-unit "FATIGUE"
```

### 尺寸规格

| 区域 | 尺寸 | 说明 |
|------|------|------|
| 视频区 | 640 x 480 (4:3) | 固定尺寸（pref/min/max），preserveRatio=false |
| 右侧面板 | 340px 宽（固定） | 含人脸卡片列表 |
| 仪表环 | 80 x 80 | ProgressIndicator gauge-ring |
| 工具栏 | 50px 高 | 纯白底 + 底部微阴影 |
| 状态栏 | 32px 高 | 米灰底 |
| 人脸卡片 | spacing=10, padding=12 | 暖白微霜底 + 状态色边框 |

---

## 四、组件配色映射

```
ProgressIndicator (gauge-ring, 80x80)
  ├── 正常 0-29   →  -fx-progress-color: #A8E6CF (薄荷)
  ├── 轻度 30-59  →  -fx-progress-color: #FFD3B6 (浅琥珀), styleClass: gauge-ring-mild
  └── 重度 60-100 →  -fx-progress-color: #FF8B94 (珊瑚粉), styleClass: gauge-ring-severe

ProgressBar (metric-bar, 3px高)
  ├── 背景轨: #F0ECF5 (雾薰衣草)
  └── 进度填充:
        ├── 正常 → #A8E6CF (薄荷)
        ├── 轻度 → styleClass: metric-bar-mild (#FFD3B6 浅琥珀)
        └── 重度 → styleClass: metric-bar-severe (#FF8B94 珊瑚粉)

状态文字 (card-state)
  ├── "正常"      →  #A8E6CF (薄荷)
  ├── "轻度疲劳"   →  #FFD3B6 (浅琥珀)
  └── "重度疲劳"   →  #FF8B94 (珊瑚粉)

人脸卡片边框 (face-card)
  ├── normal → rgba(168,230,207,0.30) 薄荷边框
  ├── mild   → rgba(255,211,182,0.40) 浅琥珀边框
  └── severe → rgba(255,139,148,0.40) 珊瑚粉边框
```

### 眼部关键点绘制配色

| 元素 | 主脸 (#1) | 其他人脸 |
|------|-----------|----------|
| 眼部轮廓线 | `#A8E6CF` 薄荷 | `#7B6E9E` 海雾紫 |
| 矩形框 | `#A8E6CF` 薄荷 | `#7B6E9E` 海雾紫 |
| EAR 虚线 | `#FFD3B6` 浅琥珀 | `#7B6E9E` 海雾紫 |
| 关键点圆点 | 白色外圈 + 薄荷内圈 | 白色外圈 + 海雾紫内圈 |
| 标注文字 | `#FFFFFF` 白色 | `#FFFFFF` 白色 |

### 波浪动画配色

| 图层 | 颜色 (RGB) | 透明度 |
|------|-----------|--------|
| 第 1 层 | (195, 174, 214) 薰衣草紫 | α=0.5 |
| 第 2 层 | (168, 230, 207) 薄荷 | α=0.35 |
| 第 3 层 | (176, 158, 200) 浅薰衣草 | α=0.25 |

---

## 五、关键交互流程

### 1. 启动

- 窗口显示摄像头画面区域（深紫背景 `#2A2540`），等待用户操作
- 顶部工具栏显示标题 "人物疲劳监测系统" 和副标题 "实时视觉分析"
- 监测按钮显示 "开始监测"（pill 形状，雾薰衣草底），齿轮按钮 ⚙ 可点击
- 状态指示点显示薰衣草紫色 "待机"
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
- 主脸使用薄荷色 `#A8E6CF`，其他人脸使用海雾紫 `#7B6E9E`
- 右侧面板出现对应的人脸卡片，显示 EAR、疲劳值、仪表环
- 卡片头部显示 `#N` 编号和当前状态

### 4. 闭眼事件

- EAR 值骤降 < 0.2
- ProgressBar 和仪表环颜色切换：薄荷 → 浅琥珀 → 珊瑚粉
- 卡片样式类切换：face-card-normal → face-card-mild → face-card-severe
- 状态文字颜色同步变化

### 5. 重度疲劳 (>= 60)

- 仪表环切换为珊瑚粉色 `#FF8B94`（gauge-ring-severe）
- 状态文字 "重度疲劳" 珊瑚粉显示
- 卡片样式切换为 face-card-severe
- 状态指示点颜色变化

### 6. 设置面板

- 点击工具栏 ⚙ 齿轮按钮，弹出模态设置对话框
- 支持运行时修改：模型路径、摄像头编号、EAR 阈值、闭眼帧数、滑窗大小、疲劳阈值、人脸丢失超时、报警音效
- 保存后写入 config.json，AppConfig 热加载立即生效

### 7. 系统托盘

- 窗口最小化时缩至系统托盘图标
- 摄像头继续采集，后台持续监测
- 托盘右键菜单：恢复窗口 / 暂停监测 / 退出
- 双击托盘图标恢复窗口

---

## 六、预警闪烁配色

| 元素 | 正常态 | 闪烁态 |
|------|--------|--------|
| 仪表环 | 薄荷 `#A8E6CF` | 珊瑚粉 `#FF8B94` + 脉冲动画 |
| 状态文字 | 对应状态色 | 珊瑚粉加粗 |
| 状态指示点 | 薰衣草紫 | 珊瑚粉呼吸 |
| 卡片边框 | 状态对应色 | 珊瑚粉脉冲 keyframe 动画 |

> 闪烁通过 Timeline 实现，频率根据严重程度调整

---

## 七、FXML 骨架

```xml
<BorderPane xmlns:fx="http://javafx.com/fxml"
            fx:controller="com.fatigue.controller.MainController"
            styleClass="root-pane">

    <!-- 顶部工具栏 -->
    <top>
        <HBox styleClass="toolbar" alignment="CENTER_LEFT" spacing="12">
            <Label text="人物疲劳监测系统" styleClass="toolbar-title"/>
            <Label text="实时视觉分析" styleClass="toolbar-subtitle"/>
            <Pane HBox.hgrow="ALWAYS"/>
            <Button fx:id="toggleButton" text="开始监测" onAction="#onToggleMonitor"
                    styleClass="btn-monitor"/>
            <Button fx:id="videoFileButton" text="选择文件" onAction="#onSelectVideoFile"
                    styleClass="btn-video-file"/>
            <Separator orientation="VERTICAL" styleClass="toolbar-divider"/>
            <Label fx:id="fpsLabel" text="-- fps" styleClass="toolbar-fps"/>
            <Separator orientation="VERTICAL" styleClass="toolbar-divider"/>
            <Circle fx:id="statusIndicator" radius="4" styleClass="toolbar-status-dot"/>
            <Label fx:id="sourceModeLabel" text="📷 摄像头" styleClass="toolbar-status-text"/>
            <Button fx:id="settingsButton" text="⚙" onAction="#onOpenSettings"
                    styleClass="btn-settings" prefWidth="36" prefHeight="36"/>
        </HBox>
    </top>

    <!-- 中央视频区域 -->
    <center>
        <StackPane fx:id="videoPane" styleClass="video-pane"
                   prefWidth="640" prefHeight="480"
                   minWidth="640" minHeight="480"
                   maxWidth="640" maxHeight="480">
            <ImageView fx:id="videoView" fitWidth="640" fitHeight="480"
                       preserveRatio="false" smooth="true"/>
            <Canvas fx:id="landmarkCanvas" width="640" height="480"/>
            <Label fx:id="occlusionHintLabel" styleClass="occlusion-hint"
                   text="" visible="false" mouseTransparent="true"
                   StackPane.alignment="CENTER"/>
        </StackPane>
    </center>

    <!-- 右侧人脸卡片列表 -->
    <right>
        <VBox styleClass="face-list-panel" spacing="0">
            <HBox styleClass="face-list-header" alignment="CENTER_LEFT" spacing="8">
                <Label fx:id="faceCountBadge" text="0" styleClass="face-list-num"/>
                <Label text="多脸监测" styleClass="face-list-title"/>
                <Pane HBox.hgrow="ALWAYS"/>
                <Label text="实时追踪" styleClass="face-list-sub"/>
            </HBox>
            <ScrollPane fitToWidth="true" hbarPolicy="NEVER" vbarPolicy="AS_NEEDED"
                        styleClass="face-list-scroll" VBox.vgrow="ALWAYS">
                <VBox fx:id="faceListPane" spacing="8" styleClass="face-list-cards"/>
            </ScrollPane>
        </VBox>
    </right>

    <!-- 底部状态栏 -->
    <bottom>
        <HBox styleClass="status-bar" alignment="CENTER_LEFT" spacing="12">
            <Label text="观测已启" styleClass="status-item"/>
            <Separator orientation="VERTICAL" styleClass="status-divider"/>
            <Label fx:id="resolutionLabel" text="画境: --x--" styleClass="status-item"/>
            <Separator orientation="VERTICAL" styleClass="status-divider"/>
            <Label fx:id="modelLabel" text="模型在线" styleClass="status-item"/>
            <Pane HBox.hgrow="ALWAYS"/>
            <Label fx:id="timeLabel" text="运行时长: 00:00" styleClass="status-item"/>
            <Separator orientation="VERTICAL" styleClass="status-divider"/>
            <Label text="视觉智能实验室" styleClass="status-brand"/>
        </HBox>
    </bottom>

</BorderPane>
```

---

## 八、CSS 样式要点

```css
/* ── 全局背景 ── */
.root-pane {
    -fx-background-color: linear-gradient(to bottom, #FDF6F0, #F0ECF5, #F5F0FF);
    -fx-font-family: "Noto Sans CJK SC", "PingFang SC", "Microsoft YaHei", system-ui, sans-serif;
}

/* ── 种子色变量 ── */
.root {
    -seed-bg: #F0ECF5;
    -seed-fg: #4A4A6A;
    -seed-primary: #C3AED6;
    -seed-accent: #B09EC8;
    -seed-surface: #FDF6F0;
    -surface-elevated: #FFFFFF;
    -surface-hover: #E8E0F0;
    -surface-video: #2A2540;
    -text-muted: #5A5A7A;
    -text-dim: #B0B0C8;
    -state-normal: #A8E6CF;
    -state-mild: #FFD3B6;
    -state-severe: #FF8B94;
}

/* ── 工具栏 ── */
.toolbar {
    -fx-background-color: #FFFFFF;
    -fx-border-color: transparent transparent rgba(195,174,214,0.20) transparent;
    -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.04), 8, 0, 0, 2);
    -fx-min-height: 50;
}
.toolbar-title   { -fx-text-fill: #4A4A6A; -fx-font-size: 15px; -fx-font-weight: 500; }
.toolbar-subtitle{ -fx-text-fill: #8A8AA0; -fx-font-size: 11px; }
.toolbar-fps     { -fx-text-fill: #B0B0C8; -fx-font-size: 12px; }
.toolbar-status-dot { -fx-fill: #B0B0C8; }
.toolbar-status-text{ -fx-text-fill: #8A8AA0; -fx-font-size: 12px; }

/* ── 监测按钮 (pill) ── */
.btn-monitor {
    -fx-background-color: #F0ECF5;
    -fx-border-color: #E0DCE8; -fx-border-radius: 20; -fx-background-radius: 20;
    -fx-text-fill: #5A5A7A; -fx-font-size: 12px; -fx-padding: 6 24 6 24;
}
.btn-monitor:hover { -fx-background-color: #F5F0FF; -fx-border-color: #C3AED6; }

/* ── 视频文件选择按钮 ── */
.btn-video-file {
    -fx-background-color: #F0ECF5;
    -fx-border-color: #E0DCE8; -fx-border-radius: 20; -fx-background-radius: 20;
    -fx-text-fill: #5A5A7A; -fx-font-size: 12px; -fx-padding: 6 18 6 18;
}
.btn-video-file:hover { -fx-background-color: #F5F0FF; -fx-border-color: #C3AED6; }

/* ── 齿轮设置按钮 ── */
.btn-settings {
    -fx-background-color: transparent;
    -fx-border-color: rgba(195,174,214,0.30); -fx-border-radius: 6;
    -fx-text-fill: #C3AED6; -fx-font-size: 18px;
}

/* ── 视频区域 ── */
.video-pane { -fx-background-color: #2A2540; }

/* ── 遮挡提示浮层 ── */
.occlusion-hint {
    -fx-background-color: rgba(255,211,182,0.90);
    -fx-background-radius: 8;
    -fx-text-fill: #4A4A6A;
    -fx-font-size: 16px; -fx-font-weight: 500;
    -fx-padding: 12 32 12 32;
    -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.10), 12, 0, 0, 4);
}

/* ── 右侧面板 ── */
.face-list-panel { -fx-background-color: #FFFFFF; -fx-pref-width: 340; }

/* ── 人脸卡片 ── */
.face-card {
    -fx-background-color: #FDF9F5;
    -fx-border-color: rgba(168,230,207,0.30);
    -fx-border-width: 1.5; -fx-border-radius: 6; -fx-background-radius: 6;
    -fx-padding: 12; -fx-spacing: 10;
}
.face-card-mild   { -fx-border-color: rgba(255,211,182,0.40); }
.face-card-severe { -fx-border-color: rgba(255,139,148,0.40); }

/* ── 仪表环 ── */
.gauge-ring { -fx-progress-color: #A8E6CF; }
.gauge-ring-mild { -fx-progress-color: #FFD3B6; }
.gauge-ring-severe { -fx-progress-color: #FF8B94; }

/* ── 状态栏 ── */
.status-bar { -fx-background-color: #F8F4F0; -fx-min-height: 32; }
.status-item { -fx-text-fill: #B0B0C8; -fx-font-size: 11px; }
.status-brand { -fx-text-fill: #C0C0D0; -fx-font-size: 10px; }

/* ── 设置对话框 ── */
.settings-dialog { -fx-background-color: #FDF6F0; }
.settings-slider .thumb { -fx-background-color: #C3AED6; }
```

---

## 九、CSS 类名速查表

| 类名 | 元素 | 说明 |
|------|------|------|
| `.root-pane` | BorderPane 根节点 | 暖白渐变背景 |
| `.toolbar` | 顶部 HBox 工具栏 | 纯白底 + 底部微阴影，50px高 |
| `.toolbar-title` | 主标题 Label | "人物疲劳监测系统"，柔灰黑 |
| `.toolbar-subtitle` | 副标题 Label | "实时视觉分析"，淡紫灰 |
| `.toolbar-fps` | 帧率 Label | 弱化色 |
| `.toolbar-status-dot` | Circle 状态点 | 待机/运行状态指示 |
| `.toolbar-status-text` | 状态文字 Label | "待机" 等文字 |
| `.toolbar-divider` | Separator 分隔线 | 薰衣草淡色 |
| `.btn-monitor` | Button 监测按钮 | Pill 形状，雾薰衣草底 |
| `.btn-video-file` | Button 视频文件选择 | Pill 形状，雾薰衣草底 |
| `.btn-settings` | Button 齿轮按钮 | 透明底，薰衣草边框，18px |
| `.video-pane` | StackPane 视频区 | 640x480 深紫背景 |
| `.occlusion-hint` | Label 遮挡提示浮层 | 浅琥珀底半透明，16px 字号，居中覆盖在视频区 |
| `.face-list-panel` | VBox 右侧面板 | 340px 宽，纯白底 |
| `.face-list-header` | HBox 面板头部 | 人数徽标 + 标题 + 副标题 |
| `.face-list-num` | Label 人数徽标 | 薰衣草圆底，紫色数字 |
| `.face-list-title` | Label 面板标题 | "多脸监测" |
| `.face-list-sub` | Label 面板副标题 | "实时追踪" |
| `.face-list-scroll` | ScrollPane 滚动区 | 透明背景，隐藏滚动条 |
| `.face-list-cards` | VBox 卡片容器 | faceListPane 内容 |
| `.face-card` | VBox 人脸卡片 | 暖白微霜底 + 状态色边框 |
| `.face-card-normal` | 正常态卡片 | 薄荷边框 |
| `.face-card-mild` | 轻度态卡片 | 浅琥珀边框 |
| `.face-card-severe` | 重度态卡片 | 珊瑚粉边框 |
| `.card-header` | HBox 卡片头 | 编号徽标 + 状态文字 |
| `.face-id-badge` | Label 编号徽标 | "#N" 薰衣草底 |
| `.card-state` | Label 状态文字 | 颜色跟随状态 |
| `.metric-row` | HBox 指标行 | EAR / 疲劳值行 |
| `.metric-label` | Label 指标名 | "EAR" / "疲劳"，淡紫灰 |
| `.metric-bar` | ProgressBar 正常 | 薄荷填充，3px高 |
| `.metric-bar-mild` | ProgressBar 轻度 | 浅琥珀填充 |
| `.metric-bar-severe` | ProgressBar 重度 | 珊瑚粉填充 |
| `.metric-value-text` | Label 指标值 | "0.xxx" / "NN" |
| `.gauge-container` | VBox 仪表容器 | 80px宽 |
| `.gauge-ring` | ProgressIndicator 正常 | 薄荷环 80x80 |
| `.gauge-ring-mild` | ProgressIndicator 轻度 | 浅琥珀环 |
| `.gauge-ring-severe` | ProgressIndicator 重度 | 珊瑚粉环 |
| `.gauge-value` | Label 仪表数值 | "NN" 大号字 |
| `.gauge-unit` | Label 仪表单位 | "FATIGUE" 小号字 |
| `.status-bar` | HBox 底部状态栏 | 米灰背景，32px高 |
| `.status-item` | Label 状态项 | 弱化色小号字 |
| `.status-brand` | Label 品牌标识 | "视觉智能实验室" |
| `.status-divider` | Separator 分隔线 | 状态栏内竖线 |
| `.empty-state-label` | Label 空状态提示 | 极浅色文字 |
| `.wave-canvas` | Canvas 波浪层 | 视频区底部动画，7%透明度 |
| `.settings-dialog` | DialogPane 设置对话框 | 暖白霜底 |
| `.settings-slider` | Slider 参数滑块 | 薰衣草紫 thumb |

---

## 十、设置对话框（SettingsDialog）

设置对话框为模态 Dialog，通过工具栏齿轮按钮 ⚙ 弹出。采用 GridPane 布局，分区展示可调参数。

### 对话框结构

```
Dialog (settings-dialog, bg: #FDF6F0)
  ├── header-panel (渐变薰衣草紫底):
  │    └── "监测参数设置" (16px, 600 weight)
  │
  └── content (GridPane):
       ├── ── 模型与摄像头 ── (settings-section)
       │    ├── 模型路径: TextField + "浏览..." Button (FileChooser)
       │    └── 摄像头编号: Spinner (0-10)
       │
       ├── ── EAR 检测参数 ── (settings-section)
       │    ├── EAR 闭眼阈值: Slider (0.05-0.40) + 实时数值 Label
       │    ├── 闭眼确认帧数: Spinner (1-30)
       │    └── 滑窗大小(帧): Spinner (30-300)
       │
       ├── ── 疲劳阈值 ── (settings-section)
       │    ├── 轻度阈值: Slider (10-80) + 实时数值 Label
       │    └── 重度阈值: Slider (30-100) + 实时数值 Label
       │
        ├── ── 高级参数 ── (settings-section)
        │    ├── 人脸丢失超时: Spinner (30-600) + "帧" 单位
        │    └── 报警音效: ComboBox (内置音效) + "自定义..." Button + "试听" Button
        │
        ├── ── 演示 ── (settings-section)
        │    ├── 视频源: ComboBox (摄像头 / 视频文件)
        │    ├── 视频文件: TextField + "浏览..." Button (FileChooser)
        │    └── 循环播放: CheckBox
        │
        └── 按钮: "保存" (OK_DONE) + "取消" (CANCEL_CLOSE)
```

### 保存行为

- 写入 `config.json`（Gson 序列化）
- AppConfig 热加载 → 立即生效（无需重启）
- 支持模型热切换（FaceDetector 运行时重新加载 ONNX）

---

## 十一、实现优先级

| 优先级 | 内容 | 说明 |
|--------|------|------|
| P0 | 暖白渐变背景 + 薰衣草紫主色 + 工具栏布局 | 核心视觉基础 |
| P0 | 三态颜色切换（薄荷/浅琥珀/珊瑚粉） | 核心状态语义 |
| P0 | 右侧人脸面板 + 人脸卡片结构 | 多脸监测核心功能 |
| P0 | 底部状态栏（观测已启/画境/模型在线/运行时长） | 信息展示 |
| P0 | 眼部关键点叠加层（薄荷/海雾紫轮廓 + 白色圆点） | 视觉反馈 |
| P0 | 多人脸编号标注 + 卡片列表 | 多脸监测功能 |
| P0 | 齿轮设置面板（SettingsDialog） | 运行时调参 |
| P0 | 系统托盘后台运行（SystemTrayManager） | 后台监测 |
| P1 | 仪表环 ProgressIndicator + 状态色切换 | 卡片内仪表 |
| P1 | 卡片样式类切换 (normal/mild/severe) | 状态视觉反馈 |
| P1 | 状态指示点颜色动画 | 工具栏状态反馈 |
| P1 | 遮挡提示浮层 (occlusion-hint) | 视频区空状态提示 |
| P1 | 视频文件选择按钮 (btn-video-file) | 离线演示模式 |
| P2 | 状态切换过渡动画 | 交互细节 |
| P2 | 预警闪烁动画（珊瑚粉脉冲） | 预警视觉反馈 |
