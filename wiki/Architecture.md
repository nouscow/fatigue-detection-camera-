# 系统架构

## 总体架构

系统采用分层架构设计：

```
┌──────────────────────────────────────────────────────────────┐
│                      JavaFX 客户端                             │
│  ┌────────────┐  ┌──────────┐  ┌────────┐  ┌──────────────┐  │
│  │ 实时视频面板 │  │ 疲劳仪表盘│  │ 预警弹窗│  │ 人脸库管理   │  │
│  └──────┬─────┘  └────┬─────┘  └────┬───┘  └──────┬───────┘  │
│         └──────────────┴─────────────┴─────────────┘          │
│                       Controller 层                            │
│     MainController │ VideoRenderer │ FaceCardManager           │
│     SettingsDialog │ AgentAdvisor  │ NetworkMonitor            │
│     SystemTrayManager │ NotificationPopup │ SessionDetailDialog│
│     settings/ (Detection│Alarm│Profile│Agent│Demo│Notification)│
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

## 核心处理流水线

```
摄像头采集 → 预处理 → 人脸检测 → 特征点提取 → 多维疲劳判断 → 告警/记录
                                        ↓
                                   人脸识别匹配
                                        ↓
                                  人脸注册/管理
```

`DetectionPipeline.processFrame()` 编排 9 个步骤：

1. 帧预处理（亮度/对比度）
2. Haar 级联多人脸检测
3. 逐脸 ONNX 推理提取 478 关键点
4. 人脸质量评估（HIGH/MEDIUM/LOW/INVALID）
5. EAR 计算 + 自适应基线校准
6. MAR 哈欠检测
7. 头部姿态估计
8. 虹膜视线追踪
9. 人脸识别匹配 + 疲劳综合判定

## OCP 扩展点

采用开闭原则设计，新增功能无需修改现有代码：

| 扩展点 | 接口 | 说明 |
|--------|------|------|
| 告警渠道 | `AlarmHandler` | 新增短信/振动/推送只需实现接口并注册 |
| 人脸检测模型 | `FaceDetectionModel` | 换用 YOLO-Face 只需实现接口并注入 |
| AI 提供者 | `AgentProviderFactory` | 新增本地 LLM 只需实现工厂接口 |
| 提示词策略 | `PromptBuilder` | 定制提示词只需实现构建器接口 |
| 帧源 | `FrameSource` | 新增 RTSP 流只需实现帧源接口 |
| 设置面板 | `SettingsPanel` | 新增设置页只需实现面板接口 |

## 包结构

```
com.fatigue/
├── controller/          # 控制器层（UI 交互、事件分发）
│   └── settings/        # 设置子面板
├── service/             # 服务层（核心业务逻辑）
│   ├── lifecycle/       # 服务生命周期管理
│   ├── alarm/           # 告警子系统（Handler 链）
│   ├── detection/       # 人脸检测抽象层
│   ├── agent/           # AI 智能体（工厂模式）
│   ├── audit/           # 审计日志
│   └── pipeline/        # 检测流水线编排
├── model/               # 数据模型
├── db/                  # 数据库层
│   └── entity/          # 实体类
├── config/              # 配置管理
├── exception/           # 异常体系
├── util/                # 工具类
└── tools/               # 辅助工具
```
