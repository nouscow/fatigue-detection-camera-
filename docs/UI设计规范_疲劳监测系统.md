# UI设计规范 · 人物疲劳监测系统

> 暖色调/薰衣草主题 · 多主题切换支持
>
> 设计语言：温暖柔和 · 暖白底色 · 薰衣草紫强调 · 清新通透
>
> 色板：暖白霜底色，薰衣草紫主色，薄荷/浅琥珀/珊瑚粉三态，纯白内容区
>
> 风格：温暖安静、现代工具感、专注于数据呈现而非装饰
>
> 设计者：ppter 沈

---

**更新日志**

| 版本 | 日期 | 变更 |
|------|------|------|
| v1.0 | 2026-07-20 | 初始设计（薰衣草暖阳主题） |
| v1.1 | 2026-07-20 | 新增多主题切换方案（9 套主题） |
| v2.0 | 2026-07-21 | 合并设计方案与 UI 切换配色方案，整合为统一设计规范 |
| v2.1 | 2026-07-23 | 版本号统一更新为 v2.1 |
| v3.0 | 2026-07-24 | 版本号统一更新为 v3 |

---

## 一、设计理念

### 1.1 核心设计语言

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

### 1.2 为什么需要主题切换？

1. **个性化需求** — 不同用户有不同的审美偏好，暖色调不适合所有场景
2. **使用场景适配** — 夜间/暗光环境下暗色主题更护眼，明亮环境适合浅色主题
3. **无障碍设计** — 部分用户对特定颜色敏感，需要高对比度主题
4. **品牌扩展性** — 未来可支持企业定制主题

### 1.3 主题切换交互方式

- 设置面板新增「外观」分类，包含主题下拉选择框
- 支持实时预览（选择后立即生效，无需重启）
- config.json 新增 `ui.theme` 字段持久化

---

## 二、默认色板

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

### 三态色辅助值

```
正常(薄荷)    →  填充 #A8E6CF  |  辉光 rgba(168,230,207,0.25)  |  深 #8CD4BA
轻度(浅琥珀)  →  填充 #FFD3B6  |  辉光 rgba(255,211,182,0.30)  |  深 #E8BFA0
重度(珊瑚粉)  →  填充 #FF8B94  |  辉光 rgba(255,139,148,0.40)  |  深 #E87580
```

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
                │  #F0D9E8  粉晕（卡片微光效）       │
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

## 三、圆角 & 阴影体系

### 圆角

| 元素 | 半径 | 说明 |
|------|------|------|
| 视频容器 | 8px | 外层卡片，内部有 4px padding |
| 按钮 | 20px | Pill 形状 |
| ProgressBar | 6px | 轨道和填充统一 |
| Canvas 内画面 | 4px | 极轻微圆角 |
| 人脸卡片 | 6px | 紧凑小卡片 |
| 人脸标签底 | 8px | 半透明衬底 |
| 状态标签 | 10px | tag 圆角 |

### 阴影

| 级别 | 值 | 用途 |
|------|-----|------|
| 1 | `0 2px 8px rgba(0,0,0,0.04)` | 工具栏浮起 |
| 2 | `0 3px 10px rgba(0,0,0,0.06)` | 视频卡片浮起 |
| 3 | `0 1px 3px rgba(0,0,0,0.03)` | 按钮/卡片微浮起 |

---

## 四、总体布局（BorderPane 结构）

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

## 五、组件配色映射

### 仪表盘配色映射

```
ProgressIndicator (gauge-ring, 80x80)
  ├── 正常 0-29   →  -fx-progress-color: #A8E6CF (薄荷)
  │                   外圈辉光: rgba(168,230,207,0.25)
  │                   环粗: 2.5px
  ├── 轻度 30-59  →  -fx-progress-color: #FFD3B6 (浅琥珀), styleClass: gauge-ring-mild
  │                   外圈辉光: rgba(255,211,182,0.30)
  │                   环粗: 2.5px
  └── 重度 60-100 →  -fx-progress-color: #FF8B94 (珊瑚粉), styleClass: gauge-ring-severe
                       外圈辉光: rgba(255,139,148,0.45) + 脉冲呼吸
                       环粗: 3px (加粗强调)

ProgressBar (metric-bar, 3px高, 圆角 6px)
  ├── 背景轨: #F0ECF5 (雾薰衣草)
  └── 进度填充:
        ├── 正常 → #A8E6CF (薄荷)
        ├── 轻度 → styleClass: metric-bar-mild (#FFD3B6 浅琥珀)
        └── 重度 → styleClass: metric-bar-severe (#FF8B94 珊瑚粉)

状态文字 (card-state)
  ├── "正常"      →  #A8E6CF (薄荷)
  ├── "轻度疲劳"   →  #FFD3B6 (浅琥珀)
  └── "重度疲劳"   →  #FF8B94 (珊瑚粉, 加粗)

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

## 六、预警闪烁配色

| 元素 | 正常态 | 闪烁态 |
|------|--------|--------|
| 仪表环 | 薄荷 `#A8E6CF` | 珊瑚粉 `#FF8B94` + 脉冲动画 |
| 状态文字 | 对应状态色 | 珊瑚粉加粗 |
| 状态指示点 | 薰衣草紫 | 珊瑚粉呼吸 |
| 卡片边框 | 状态对应色 | 珊瑚粉脉冲 keyframe 动画 |
| 报警图标 ⚠ | 隐藏 | `#FF8B94` fade in/out |

> 闪烁频率：**500ms** 间隔（Timeline），节奏平缓不刺眼。
> 重度→正常恢复时，闪烁 1s 淡出（透明度递减）。

---

## 七、关键交互流程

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

## 八、FXML 骨架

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

## 九、CSS 样式要点

```css
/* ── 全局背景 ── */
.root-pane {
    -fx-background-color: linear-gradient(to bottom, #FDF6F0, #F0ECF5, #F5F0FF);
    -fx-font-family: "Noto Sans CJK SC", "PingFang SC", "Microsoft YaHei", system-ui, sans-serif;
}

/* ── 种子色变量 ── */
.root {
    /* ───── 种子色 ───── */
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

    /* ───── 三态疲劳色 ───── */
    -color-normal: #A8E6CF;
    -color-normal-deep: #8CD4BA;
    -color-mild: #FFD3B6;
    -color-mild-deep: #E8BFA0;
    -color-severe: #FF8B94;
    -color-severe-deep: #E87580;

    /* ───── 背景色阶 ───── */
    -color-bg-start: #FFF9F5;
    -color-bg-main: #FDF6F0;
    -color-surface: #FFFFFF;
    -color-bar: #F8F4F0;
    -color-hover: #F0ECF5;

    /* ───── 文字色阶 ───── */
    -color-text: #4A4A6A;
    -color-text-secondary: #8A8AA0;
    -color-text-weak: #B0B0C8;
    -color-text-disabled: #C0C0D0;

    /* ───── 边框 & 分隔 ───── */
    -color-border: #EEEEF5;
    -color-divider: #E8E8EE;
    -color-btn-border: #E0DCE8;

    /* ───── 强调点缀 ───── */
    -color-accent: #A8D8EA;
    -color-purple: #C3AED6;
    -color-blush: #F0D9E8;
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

/* ── ProgressBar 三态 ── */
.ear-bar.normal  > .bar { -fx-background-color: -color-normal; }
.ear-bar.mild    > .bar { -fx-background-color: -color-mild; }
.ear-bar.severe  > .bar { -fx-background-color: -color-severe; }

/* ── 状态标签三态 ── */
.tag-normal { -fx-background-color: rgba(168,230,207,0.15); -fx-text-fill: -color-normal-deep; }
.tag-mild   { -fx-background-color: rgba(255,211,182,0.2);  -fx-text-fill: -color-mild-deep; }
.tag-severe { -fx-background-color: rgba(255,139,148,0.15); -fx-text-fill: -color-severe-deep; }

/* ── 状态栏 ── */
.status-bar { -fx-background-color: #F8F4F0; -fx-min-height: 32; }
.status-item { -fx-text-fill: #B0B0C8; -fx-font-size: 11px; }
.status-brand { -fx-text-fill: #C0C0D0; -fx-font-size: 10px; }

/* ── 设置对话框 ── */
.settings-dialog { -fx-background-color: #FDF6F0; }
.settings-slider .thumb { -fx-background-color: #C3AED6; }
```

---

## 十、CSS 类名速查表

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

## 十一、设置对话框（SettingsDialog）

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

### 新增外观设置

设置对话框中新增「外观」分类，用于主题切换：

```
── 外观 ── (settings-section)
   ├── 主题选择: ComboBox [薰衣草暖阳 / 深海静谧 / 森林清新 / 极简纯净 / 活力橙黄 / 科技蓝境 / 莫兰迪灰粉 / 赛博霓虹 / 高对比无障碍]
   ├── 动画效果: CheckBox (开启/关闭过渡动画)
   └── 预览区域: 显示当前主题配色预览色块
```

---

## 十二、主题切换方案

### 主题一：薰衣草暖阳（默认）

> 现有主题，温暖柔和

| 变量名 | 色值 | 名称 | 说明 |
|--------|------|------|------|
| `--seed-bg` | `#F0ECF5` | 雾薰衣草 | 全局背景底色 |
| `--seed-fg` | `#4A4A6A` | 柔灰黑 | 主要文字 |
| `--seed-primary` | `#C3AED6` | 薰衣草紫 | 强调色 |
| `--seed-surface` | `#FDF6F0` | 暖白霜 | 表面色 |
| `--state-normal` | `#A8E6CF` | 薄荷 | 正常状态 |
| `--state-mild` | `#FFD3B6` | 浅琥珀 | 轻度疲劳 |
| `--state-severe` | `#FF8B94` | 珊瑚粉 | 重度疲劳 |

**CSS 文件**: `theme-lavender.css`

---

### 主题二：深海静谧（暗色主题）

> 适合夜间/低光环境，减少视觉疲劳

| 变量名 | 色值 | 名称 | 说明 |
|--------|------|------|------|
| `--seed-bg` | `#1A1B2E` | 深海蓝 | 全局背景底色 |
| `--seed-fg` | `#E8EAF6` | 月光白 | 主要文字 |
| `--seed-primary` | `#5C6BC0` | 靛蓝 | 强调色 |
| `--seed-surface` | `#252640` | 暗夜蓝 | 表面色 |
| `--state-normal` | `#66BB6A` | 翡翠绿 | 正常状态 |
| `--state-mild` | `#FFA726` | 琥珀橙 | 轻度疲劳 |
| `--state-severe` | `#EF5350` | 玫瑰红 | 重度疲劳 |

**CSS 文件**: `theme-dark.css`

**完整色板**:
```
背景色阶：#1A1B2E → #252640 → #2D2F4A → #363956
文字色阶：#E8EAF6 → #C5CAE9 → #9FA8DA → #7986CB
强调点缀：#5C6BC0 靛蓝 | #7986CB 浅靛蓝 | #3F51B5 深靛蓝
边框分隔：rgba(92,107,192,0.20) | rgba(92,107,192,0.12)
```

---

### 主题三：森林清新

> 自然绿色调，清新护眼

| 变量名 | 色值 | 名称 | 说明 |
|--------|------|------|------|
| `--seed-bg` | `#F0F7F0` | 薄荷白 | 全局背景底色 |
| `--seed-fg` | `#2E4A3A` | 森林绿 | 主要文字 |
| `--seed-primary` | `#66BB6A` | 翡翠绿 | 强调色 |
| `--seed-surface` | `#F5FBF5` | 霜绿 | 表面色 |
| `--state-normal` | `#4CAF50` | 墨绿 | 正常状态 |
| `--state-mild` | `#FFB74D` | 暖橙 | 轻度疲劳 |
| `--state-severe` | `#E57373` | 浅红 | 重度疲劳 |

**CSS 文件**: `theme-forest.css`

**完整色板**:
```
背景色阶：#F0F7F0 → #E8F5E9 → #C8E6C9 → #A5D6A7
文字色阶：#2E4A3A → #3D6B52 → #558B6E → #81C784
强调点缀：#66BB6A 翡翠绿 | #81C784 浅绿 | #43A047 深绿
边框分隔：rgba(102,187,106,0.20) | rgba(102,187,106,0.12)
```

---

### 主题四：极简纯净

> 黑白灰极简风格，专业严肃

| 变量名 | 色值 | 名称 | 说明 |
|--------|------|------|------|
| `--seed-bg` | `#FAFAFA` | 亮灰 | 全局背景底色 |
| `--seed-fg` | `#212121` | 炭黑 | 主要文字 |
| `--seed-primary` | `#616161` | 中灰 | 强调色 |
| `--seed-surface` | `#FFFFFF` | 纯白 | 表面色 |
| `--state-normal` | `#4CAF50` | 绿色 | 正常状态 |
| `--state-mild` | `#FF9800` | 橙色 | 轻度疲劳 |
| `--state-severe` | `#F44336` | 红色 | 重度疲劳 |

**CSS 文件**: `theme-minimal.css`

**完整色板**:
```
背景色阶：#FAFAFA → #F5F5F5 → #EEEEEE → #E0E0E0
文字色阶：#212121 → #424242 → #616161 → #9E9E9E
强调点缀：#616161 中灰 | #9E9E9E 浅灰 | #424242 深灰
边框分隔：rgba(0,0,0,0.12) | rgba(0,0,0,0.06)
```

---

### 主题五：活力橙黄

> 明亮活泼，年轻化风格

| 变量名 | 色值 | 名称 | 说明 |
|--------|------|------|------|
| `--seed-bg` | `#FFF8E1` | 暖黄 | 全局背景底色 |
| `--seed-fg` | `#4E342E` | 咖啡棕 | 主要文字 |
| `--seed-primary` | `#FFB74D` | 暖橙 | 强调色 |
| `--seed-surface` | `#FFFDE7` | 奶油黄 | 表面色 |
| `--state-normal` | `#66BB6A` | 绿色 | 正常状态 |
| `--state-mild` | `#FF9800` | 橙色 | 轻度疲劳 |
| `--state-severe` | `#E53935` | 红色 | 重度疲劳 |

**CSS 文件**: `theme-sunshine.css`

**完整色板**:
```
背景色阶：#FFF8E1 → #FFF3E0 → #FFE0B2 → #FFCC80
文字色阶：#4E342E → #5D4037 → #6D4C41 → #8D6E63
强调点缀：#FFB74D 暖橙 | #FFCC80 浅橙 | #FF9800 深橙
边框分隔：rgba(255,183,77,0.25) | rgba(255,183,77,0.15)
```

---

### 主题六：科技蓝境

> 冷色调科技风，理性专业，适合工程师与技术用户

| 变量名 | 色值 | 名称 | 说明 |
|--------|------|------|------|
| `--seed-bg` | `#EFF6FF` | 天际蓝白 | 全局背景底色 |
| `--seed-fg` | `#1E3A5F` | 深海军蓝 | 主要文字 |
| `--seed-primary` | `#2563EB` | 科技蓝 | 强调色 |
| `--seed-surface` | `#F8FAFC` | 冰晶白 | 表面色 |
| `--state-normal` | `#10B981` | 青碧 | 正常状态 |
| `--state-mild` | `#F59E0B` | 信号灯黄 | 轻度疲劳 |
| `--state-severe` | `#EF4444` | 告警红 | 重度疲劳 |

**CSS 文件**: `theme-techblue.css`

**完整色板**:
```
背景色阶：#EFF6FF → #DBEAFE → #BFDBFE → #93C5FD
文字色阶：#1E3A5F → #1E40AF → #2563EB → #60A5FA
强调点缀：#2563EB 科技蓝 | #3B82F6 亮蓝 | #1D4ED8 深蓝
边框分隔：rgba(37,99,235,0.18) | rgba(37,99,235,0.10)
```

---

### 主题七：莫兰迪灰粉

> 低饱和莫兰迪色系，高级灰调，温柔内敛

| 变量名 | 色值 | 名称 | 说明 |
|--------|------|------|------|
| `--seed-bg` | `#F2EDEC` | 灰粉白 | 全局背景底色 |
| `--seed-fg` | `#5B4E4E` | 暖灰棕 | 主要文字 |
| `--seed-primary` | `#C4A0A0` | 莫兰迪玫瑰 | 强调色 |
| `--seed-surface` | `#FAF5F4` | 薄雾粉 | 表面色 |
| `--state-normal` | `#A3C4BC` | 灰绿 | 正常状态 |
| `--state-mild` | `#D4B896` | 沙棕 | 轻度疲劳 |
| `--state-severe` | `#C97C7C` | 砖红 | 重度疲劳 |

**CSS 文件**: `theme-morandi.css`

**完整色板**:
```
背景色阶：#F2EDEC → #EAE3E1 → #E0D5D3 → #D6C7C5
文字色阶：#5B4E4E → #7A6B6B → #988888 → #B5A5A5
强调点缀：#C4A0A0 莫兰迪玫瑰 | #D4B4B4 浅玫瑰 | #A88080 深玫瑰
边框分隔：rgba(196,160,160,0.20) | rgba(196,160,160,0.10)
```

---

### 主题八：赛博霓虹（暗色）

> 深色底 + 霓虹高饱和点缀，电竞/科技感十足

| 变量名 | 色值 | 名称 | 说明 |
|--------|------|------|------|
| `--seed-bg` | `#0D0D1A` | 虚空黑 | 全局背景底色 |
| `--seed-fg` | `#E0E0FF` | 冷光白 | 主要文字 |
| `--seed-primary` | `#00F0FF` | 霓虹青 | 强调色 |
| `--seed-surface` | `#161628` | 暗夜紫 | 表面色 |
| `--state-normal` | `#39FF14` | 荧光绿 | 正常状态 |
| `--state-mild` | `#FFD700` | 金色 | 轻度疲劳 |
| `--state-severe` | `#FF073A` | 激光红 | 重度疲劳 |

**CSS 文件**: `theme-cyber.css`

**完整色板**:
```
背景色阶：#0D0D1A → #161628 → #1E1E36 → #282846
文字色阶：#E0E0FF → #C0C0E0 → #A0A0C0 → #8080A0
强调点缀：#00F0FF 霓虹青 | #7B61FF 电紫 | #FF073A 激光红
发光效果：box-shadow: 0 0 8px rgba(0,240,255,0.4)
边框分隔：rgba(0,240,255,0.25) | rgba(123,97,255,0.18)
```

---

### 主题九：高对比无障碍

> WCAG AAA 标准，文字对比度 ≥ 7:1，色盲友好设计

| 变量名 | 色值 | 名称 | 说明 |
|--------|------|------|------|
| `--seed-bg` | `#FFFFFF` | 纯白 | 全局背景底色 |
| `--seed-fg` | `#000000` | 纯黑 | 主要文字 |
| `--seed-primary` | `#0057B7` | 皇家蓝 | 强调色 |
| `--seed-surface` | `#F5F5F5` | 浅灰 | 表面色 |
| `--state-normal` | `#006B3C` | 深翠绿 | 正常状态 |
| `--state-mild` | `#B8860B` | 暗金 | 轻度疲劳 |
| `--state-severe` | `#C62828` | 深红 | 重度疲劳 |

**CSS 文件**: `theme-accessible.css`

**完整色板**:
```
背景色阶：#FFFFFF → #F5F5F5 → #E8E8E8 → #D0D0D0
文字色阶：#000000 → #333333 → #555555 → #777777
强调点缀：#0057B7 皇家蓝 | #1565C0 亮蓝 | #003C80 深蓝
边框分隔：#000000 (1px solid) | #666666 (1px dashed)
辅助标识：形状 + 颜色双编码（■ 正常 / ▲ 轻度 / ◆ 重度）
```

---

### 主题文件结构

```
src/main/resources/css/
├── theme-lavender.css      (薰衣草暖阳 - 默认)
├── theme-dark.css          (深海静谧)
├── theme-forest.css        (森林清新)
├── theme-minimal.css       (极简纯净)
├── theme-sunshine.css      (活力橙黄)
├── theme-techblue.css      (科技蓝境)
├── theme-morandi.css       (莫兰迪灰粉)
├── theme-cyber.css         (赛博霓虹)
├── theme-accessible.css    (高对比无障碍)
└── components.css          (通用组件样式)
```

### config.json 新增配置

```json
{
  "ui": {
    "theme": "lavender",
    "animations": true
  }
}
```

### MainController 主题切换逻辑

```java
// 主题切换方法
public void switchTheme(String themeName) {
    String cssFile = "/css/theme-" + themeName + ".css";
    Scene scene = rootPane.getScene();
    scene.getStylesheets().clear();
    scene.getStylesheets().add(getClass().getResource(cssFile).toExternalForm());
    scene.getStylesheets().add(getClass().getResource("/css/components.css").toExternalForm());
    
    // 保存到配置
    AppConfig.getInstance().setTheme(themeName);
    AppConfig.getInstance().save();
}
```

---

## 十三、三态疲劳色对比

| 主题 | 正常 | 轻度 | 重度 |
|------|------|------|------|
| 薰衣草暖阳 | `#A8E6CF` 薄荷 | `#FFD3B6` 浅琥珀 | `#FF8B94` 珊瑚粉 |
| 深海静谧 | `#66BB6A` 翡翠绿 | `#FFA726` 琥珀橙 | `#EF5350` 玫瑰红 |
| 森林清新 | `#4CAF50` 墨绿 | `#FFB74D` 暖橙 | `#E57373` 浅红 |
| 极简纯净 | `#4CAF50` 绿色 | `#FF9800` 橙色 | `#F44336` 红色 |
| 活力橙黄 | `#66BB6A` 绿色 | `#FF9800` 橙色 | `#E53935` 红色 |
| 科技蓝境 | `#10B981` 青碧 | `#F59E0B` 信号灯黄 | `#EF4444` 告警红 |
| 莫兰迪灰粉 | `#A3C4BC` 灰绿 | `#D4B896` 沙棕 | `#C97C7C` 砖红 |
| 赛博霓虹 | `#39FF14` 荧光绿 | `#FFD700` 金色 | `#FF073A` 激光红 |
| 高对比无障碍 | `#006B3C` 深翠绿 | `#B8860B` 暗金 | `#C62828` 深红 |

---

## 十四、图标设计

### 14.1 主题切换图标

设置面板「外观」分类使用以下图标：

```
主题切换：🎨 (调色板)
亮色主题：☀️ (太阳)
暗色主题：🌙 (月亮)
```

### 14.2 状态图标

| 状态 | 图标 | 用途 |
|------|------|------|
| 正常 | ✅ | 状态栏指示 |
| 轻度疲劳 | ⚠️ | 状态栏指示 |
| 重度疲劳 | 🚨 | 状态栏指示 + 闪烁 |
| 检测中 | 🔍 | 状态栏指示 |
| 待机 | ⏸️ | 状态栏指示 |

### 14.3 功能图标

| 功能 | 图标 | 用途 |
|------|------|------|
| 摄像头 | 📷 | 工具栏状态 |
| 视频文件 | 🎬 | 工具栏状态 |
| 设置 | ⚙ | 工具栏按钮 |
| 导出 | 📊 | 功能按钮 |
| 人员管理 | 👥 | 功能按钮 |

---

## 十五、实现优先级

### 基础功能（P0）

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

### 增强功能（P1）

| 优先级 | 内容 | 说明 |
|--------|------|------|
| P1 | 仪表环 ProgressIndicator + 状态色切换 | 卡片内仪表 |
| P1 | 卡片样式类切换 (normal/mild/severe) | 状态视觉反馈 |
| P1 | 状态指示点颜色动画 | 工具栏状态反馈 |
| P1 | 遮挡提示浮层 (occlusion-hint) | 视频区空状态提示 |
| P1 | 视频文件选择按钮 (btn-video-file) | 离线演示模式 |
| P1 | 深海静谧（暗色主题） | 夜间使用刚需 |
| P1 | 高对比无障碍 | 无障碍合规，色盲友好 |

### 多主题扩展（P2）

| 优先级 | 内容 | 说明 |
|--------|------|------|
| P2 | 状态切换过渡动画 | 交互细节 |
| P2 | 预警闪烁动画（珊瑚粉脉冲） | 预警视觉反馈 |
| P2 | 森林清新 | 自然风格补充 |
| P2 | 极简纯净 | 专业场景需求 |
| P2 | 活力橙黄 | 年轻化风格 |
| P2 | 科技蓝境 | 工程师/技术用户偏好 |
| P2 | 莫兰迪灰粉 | 低饱和高级感 |

### 个性化主题（P3）

| 优先级 | 内容 | 说明 |
|--------|------|------|
| P3 | 赛博霓虹 | 个性化场景，发光效果需额外开发 |
| P3 | 主题切换动画 | 增强体验 |

---

## 十六、设计思考

### 16.1 无障碍设计考量

1. **对比度保证** — 所有主题文字与背景对比度 ≥ 4.5:1（WCAG AA 标准）
2. **色盲友好** — 疲劳状态不仅靠颜色区分，配合图标和文字
3. **高对比度模式** — 已包含「高对比无障碍」主题，文字对比度 ≥ 7:1（WCAG AAA），形状 + 颜色双编码

### 16.2 场景化推荐

| 使用场景 | 推荐主题 | 原因 |
|----------|----------|------|
| 白天办公 | 薰衣草暖阳 | 温暖不刺眼 |
| 夜间驾驶 | 深海静谧 | 减少蓝光刺激 |
| 户外监控 | 极简纯净 | 高对比度清晰 |
| 教学演示 | 活力橙黄 | 吸引注意力 |
| 长时间监测 | 森林清新 | 护眼舒适 |
| 技术研发 | 科技蓝境 | 冷色理性，专注高效 |
| 女性用户 / 文艺风格 | 莫兰迪灰粉 | 低饱和高级感 |
| 电竞 / 个性化展示 | 赛博霓虹 | 霓虹科技感 |
| 视力障碍 / 色盲用户 | 高对比无障碍 | WCAG AAA + 形状编码 |

### 16.3 技术实现建议

1. **CSS 变量统一** — 所有主题使用相同变量名，只替换色值
2. **组件样式分离** — 通用组件样式（components.css）不随主题变化
3. **过渡动画** — 切换时使用 300ms 过渡，避免突兀
4. **缓存策略** — 主题 CSS 文件可缓存，切换时无需重新加载

### 16.4 扩展性思考

1. **自定义主题** — 未来可支持用户自定义颜色
2. **跟随系统** — 自动检测 OS 深色/浅色模式
3. **定时切换** — 根据时间自动切换主题（白天/夜间）
4. **企业定制** — 支持导入企业品牌色生成专属主题

---

## 十七、视觉预览

### 17.1 薰衣草暖阳（默认）

```
┌─────────────────────────────────────┐
│  工具栏: #FFFFFF                     │
│  背景: #F0ECF5 → #FDF6F0            │
│  强调: #C3AED6 薰衣草紫              │
│  正常: #A8E6CF 薄荷                  │
│  轻度: #FFD3B6 浅琥珀                │
│  重度: #FF8B94 珊瑚粉                │
└─────────────────────────────────────┘
```

### 17.2 深海静谧（暗色）

```
┌─────────────────────────────────────┐
│  工具栏: #252640                     │
│  背景: #1A1B2E → #2D2F4A            │
│  强调: #5C6BC0 靛蓝                  │
│  正常: #66BB6A 翡翠绿                │
│  轻度: #FFA726 琥珀橙                │
│  重度: #EF5350 玫瑰红                │
└─────────────────────────────────────┘
```

### 17.3 森林清新

```
┌─────────────────────────────────────┐
│  工具栏: #FFFFFF                     │
│  背景: #F0F7F0 → #E8F5E9            │
│  强调: #66BB6A 翡翠绿                │
│  正常: #4CAF50 墨绿                  │
│  轻度: #FFB74D 暖橙                  │
│  重度: #E57373 浅红                  │
└─────────────────────────────────────┘
```

### 17.4 极简纯净

```
┌─────────────────────────────────────┐
│  工具栏: #FFFFFF                     │
│  背景: #FAFAFA → #F5F5F5            │
│  强调: #616161 中灰                  │
│  正常: #4CAF50 绿色                  │
│  轻度: #FF9800 橙色                  │
│  重度: #F44336 红色                  │
└─────────────────────────────────────┘
```

### 17.5 活力橙黄

```
┌─────────────────────────────────────┐
│  工具栏: #FFFFFF                     │
│  背景: #FFF8E1 → #FFF3E0            │
│  强调: #FFB74D 暖橙                  │
│  正常: #66BB6A 绿色                  │
│  轻度: #FF9800 橙色                  │
│  重度: #E53935 红色                  │
└─────────────────────────────────────┘
```

### 17.6 科技蓝境

```
┌─────────────────────────────────────┐
│  工具栏: #F8FAFC                     │
│  背景: #EFF6FF → #DBEAFE            │
│  强调: #2563EB 科技蓝                │
│  正常: #10B981 青碧                  │
│  轻度: #F59E0B 信号灯黄              │
│  重度: #EF4444 告警红                │
└─────────────────────────────────────┘
```

### 17.7 莫兰迪灰粉

```
┌─────────────────────────────────────┐
│  工具栏: #FAF5F4                     │
│  背景: #F2EDEC → #EAE3E1            │
│  强调: #C4A0A0 莫兰迪玫瑰            │
│  正常: #A3C4BC 灰绿                  │
│  轻度: #D4B896 沙棕                  │
│  重度: #C97C7C 砖红                  │
└─────────────────────────────────────┘
```

### 17.8 赛博霓虹（暗色）

```
┌─────────────────────────────────────┐
│  工具栏: #161628                     │
│  背景: #0D0D1A → #1E1E36            │
│  强调: #00F0FF 霓虹青 ✦ 发光效果     │
│  正常: #39FF14 荧光绿                │
│  轻度: #FFD700 金色                  │
│  重度: #FF073A 激光红                │
└─────────────────────────────────────┘
```

### 17.9 高对比无障碍

```
┌─────────────────────────────────────┐
│  工具栏: #F5F5F5 (1px solid 边框)    │
│  背景: #FFFFFF → #E8E8E8            │
│  强调: #0057B7 皇家蓝                │
│  正常: #006B3C 深翠绿 ■              │
│  轻度: #B8860B 暗金 ▲                │
│  重度: #C62828 深红 ◆                │
│  辅助: 形状 + 颜色双编码             │
└─────────────────────────────────────┘
```

---

## 总结

本规范整合了设计方案与 UI 切换配色方案，涵盖 **9 套主题配色**，覆盖不同使用场景和审美偏好：

1. **薰衣草暖阳** — 默认主题，温暖柔和
2. **深海静谧** — 暗色主题，护眼专业
3. **森林清新** — 自然绿色，清新舒适
4. **极简纯净** — 黑白灰，严肃专业
5. **活力橙黄** — 明亮活泼，年轻化
6. **科技蓝境** — 冷色科技风，理性专业
7. **莫兰迪灰粉** — 低饱和高级灰，温柔内敛
8. **赛博霓虹** — 暗色 + 霓虹点缀，电竞科技感
9. **高对比无障碍** — WCAG AAA，色盲友好

建议优先实现**深海静谧**暗色主题与**高对比无障碍**主题，因为：
- 夜间/低光环境是真实使用场景
- 无障碍合规是基本责任
- 两者与现有 CSS 变量体系完全兼容

---

> 视觉智能实验室 · UI设计规范 · 人物疲劳监测系统