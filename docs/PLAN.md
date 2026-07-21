
# 迭代计划 · 人物疲劳监测系统

> ✅ 已完成 | 🔄 进行中 | ⏳ 待完成 | 🎯 里程碑
>
> 最后更新：2026-07-21（v2 已发布：8 套主题 + MAR/头部姿态/虹膜追踪 + 人脸识别 + 数据库 + 审计日志 + 254 tests）

---

## 🎯 D4 里程碑：v1 发布（✅ 已完成 07-11）

**v1 核心能力：**
- 摄像头实时画面采集与显示（640×480，15fps）
- ONNX Runtime 人脸检测（478 关键点）
- EAR 疲劳算法 + 5 帧滑动平均 + 滑窗疲劳判定（0–100）
- 多人脸监测卡片（编号、EAR、疲劳指数仪表环）
- 预警系统（颜色三级变化：薄荷→浅琥珀→珊瑚粉）
- 无人脸/人脸丢失/渐进衰减/摄像头自动重启
- 齿轮设置面板（运行时调参，读写 config.json，模型热切换）
- 系统托盘后台运行
- 暖色调薰衣草主题 UI
- Fat Jar 一键启动

---

## 🎯 D14 里程碑：v2 发布（✅ 已完成 07-21）

**v2 新增能力：**
- MAR 哈欠检测（MouthFeatureCalculator，15 帧触发 / 90 帧冷却）
- 头部姿态估计（HeadPoseEstimator，yaw/pitch/roll 比值法）
- 虹膜视线追踪（IrisTracker，gazeX/gazeY ∈ [-1,1]）
- 眉-眼间距 + Z 深度一致性辅助信号
- 哈欠疲劳增强（FatigueJudge +15 点 / 5 秒衰减）
- 人脸识别（ArcFace ONNX，512 维 embedding，余弦相似度）
- 数据库存储（PostgreSQL + H2 降级，会话/记录/人员档案）
- 审计日志（AuditLogger，20 种事件类型）
- 8 套主题切换（薰衣草/赛博霓虹/深海/森林/极简/阳光/莫兰迪/科技蓝/无障碍）
- SLF4J + Logback 日志系统
- 全局异常处理（ErrorCode + BusinessException）
- 代码质量工具（SpotBugs + PMD + Spotless）
- Profile Panel UI 修复 + CSV 导出警告

---

## 第一阶段：稳定性打磨（D5–D7）

> **目标**：修复端到端测试发现的关键问题，补齐核心体验短板。

### D5（07-12）✅ 已完成

| 角色 | 完成事项 |
|------|----------|
| designer 樊 | ✅ 遮挡提示优化（"请勿遮挡人脸"）；✅ 离线演示模式（FrameSource 抽象 + VideoFileService + 设置面板切换） |
| coder 李 | ✅ 修复半手遮脸眼部置信度过滤；✅ 修复抬头/低头 Z 值/索引验证；✅ 默认启用自动曝光 |
| ppter 沈 | ✅ 真机体验 |

**D5 发现的关键问题：**

| # | 问题 | 优先级 | 负责人 | 状态 |
|---|------|--------|--------|------|
| 1 | 半手遮脸时模型错误猜测眼部位置 | P1 | 李 | ✅ 已修复 |
| 2 | 抬头关键点跳到鼻孔，低头跳到额头 | P1 | 李 | ✅ 已修复 |
| 3 | 无摄像头时无法演示 | P1 | 樊+李 | ✅ 已完成 |
| 4 | 摄像头前有遮挡物时无提示 | P2 | 樊 | ✅ 已完成 |
| 5 | 默认配置未启用自动曝光 | P2 | 李 | ✅ 已完成 |

### D6（07-13）✅ 已完成

| 角色 | 任务 | 状态 |
|------|------|------|
| designer 樊 | D6 编译修复 + 音频截取优化 + 视频切换修复 | ✅ 已完成 |
| coder 李 | D7 编译修复配合 | ✅ 已完成 |
| ppter 沈 | — | — |

### D7（07-14）✅ 已完成

| 角色 | 任务 | 状态 |
|------|------|------|
| designer 樊 | ✅ 回归测试：光照/角度/遮挡场景全面复测；✅ 拓展功能技术方案设计；✅ 重新启用 D6 眼部位置校验；✅ 部署问题检测（config.json 缺失段 + models 路径）；✅ 个人档案名称显示修复 | ✅ 已完成 |
| coder 李 | ✅ 软件单体式重构；✅ config 首次启动生成；✅ Fat Jar 瘦身（排除移动端平台）；✅ JavaFX 警告 Bug 修复；✅ D6 交互问题修复（#1/#2/#3） | ✅ 已完成 |
| ppter 沈 | ⏳ 整理用户手册反馈，补充遗漏截图 → 移至 D12 | ✅ D12 已完成 |

**D7 代码审查发现的部署问题（已修复）：**

| # | 问题 | 负责人 | 状态 |
|---|------|--------|------|
| 1 | config.json 默认生成缺少关键配置段 | 樊 | ✅ 已修复 |
| 2 | models 文件夹不存在时人脸识别功能失效 | 樊 | ✅ 已修复 |

---

## 第二阶段：拓展功能开发（D8–D14）

> **目标**：并行推进三个拓展方向，D14 完成全部代码开发。

### D8–D10：拓展一 — 云端智能体 API（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D8**（07-15） | ✅ AgentClient 抽象层 + OpenAiCompatibleProvider + 异步调用 | ✅ 超时/重试机制 | — |
| **D9**（07-16） | ✅ 设置面板配置 + adviceBar 展示 | ✅ secrets.properties | — |
| **D10**（07-17） | ✅ 全部完成 | ✅ 全部完成 | ✅ 用户手册补充 API 配置说明 |

### D8–D10：拓展三 — 数据库存储（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D8**（07-15） | ✅ PostgreSQL 选型；✅ JDBC 依赖（HikariCP）；✅ docker-compose；✅ H2 降级；✅ 容器启动验证 | — | — |
| **D9**（07-16） | ✅ 核心集成：Session/Record 持久化 + 人脸识别激活 + 人脸库管理 UI | ✅ FaceDataRepository DAO | — |
| **D10**（07-17） | ✅ 识别到的人 → 自动关联历史记录 | ✅ 批量写入优化（每 30 帧 flush） | ✅ 数据隐私与导出说明文档 |

### D8–D9：拓展二 — 人脸识别（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D8**（07-15） | ✅ FaceNet/ArcFace ONNX 选型 + embedding 提取 + FaceRecognitionService + PersonRegistry | — | — |
| **D9**（07-16） | ✅ detectAndRecognize() + 余弦相似度比对；✅ NHWC/NCHW 修复；✅ ArcFace 模型下载；✅ 监测卡片「人名」替代 #N | — | ✅ 用户手册人脸识别章节 |

### D10：阶段四 Part B — 核心单元测试 + 项目进度报告（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D10**（07-17） | — | ✅ 核心单元测试补充（100 tests 全部通过：FatigueJudge 13 + LandmarkValidator 28 + EarCalculator 27 + DetectionPipeline 6 + D6EyeLocking 26） | ✅ **项目进度报告完成 + 线上讲解** |

### D11：OCP 开闭原则重构（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D11**（07-18） | ✅ **OCP 开闭原则重构**（12 个新文件 + 5 个修改文件，消除 God Class） | ✅ 配合重构（AlarmService/FaceDetectorService/AgentClient） | — |

**D11 OCP 重构完成记录：**

| 模块 | 新增文件 | 职责 |
|------|---------|------|
| `service.lifecycle` | Lifecycle.java, Resettable.java, ServiceRegistry.java | 服务生命周期管理 |
| `service.alarm` | AlarmHandler.java, SoundAlarmHandler.java, AlarmService.java | Handler 链模式告警分发 |
| `service.detection` | FaceDetectionModel.java, MediaPipeFaceMeshModel.java | 人脸检测模型抽象 |
| `service.agent` | AgentProviderFactory.java, OpenAiProviderFactory.java, PromptBuilder.java, DefaultPromptBuilder.java | AI 提供者工厂 + 提示词构建 |

**OCP 扩展场景（重构后）：**

| 新增功能 | 操作 | 需修改现有代码 |
|---------|------|--------------|
| 新增告警渠道（短信/振动/推送） | 创建 `XxxAlarmHandler implements AlarmHandler` | **无** |
| 换用 YOLO-Face 检测器 | 创建 `YoloFaceModel implements FaceDetectionModel` | **无** |
| 新增 AI 提供者（本地 LLM） | 创建 `XxxProviderFactory implements AgentProviderFactory` | **无** |
| 定制提示词策略 | 创建 `XxxPromptBuilder implements PromptBuilder` | **无** |

---

## D12–D16：收尾 + UI 切换（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D12**（07-19） | ✅ **日志系统改造 + 全局异常处理**；✅ 端到端回归测试（38项，74%通过率） | ✅ **测试覆盖率提升**；✅ 三拓展 Bug 修复；✅ **代码质量工具**；✅ **赛博霓虹 Bug 修复** | ✅ 整理用户手册反馈+补充截图+更新全部文档 |
| **D13**（07-20） | ✅ **拓展功能实现**：MAR/头部姿态/虹膜追踪/眉距/Z深度 5 大新特征；✅ 辅助信号增强眼眶绘制稳定性；✅ 哈欠信号接入 FatigueJudge；✅ 多脸 pitch 污染修复；✅ 亮度滑块配置污染修复；✅ **审计日志系统**；✅ **Profile Panel UI 修复** | ✅ **D16 Bug 修复**：5项修复+1项UI优化（眼部关键点/进度条颜色/主题菜单/人脸卡片） | — |
| **D14**（07-21） | ✅ **v2 发布** | — | — |
| **D15**（07-22） | — | — | — |
| **D16**（07-23） | — | — | — |

### D13 完成记录（designer-fan-bug-fix 分支）

**新增 3 个可插拔计算器（OCP 兼容）：**

| 计算器 | 功能 | 文件 |
|--------|------|------|
| MouthFeatureCalculator | MAR + 哈欠检测（MAR>0.40 持续15帧触发，90帧冷却） | `service/MouthFeatureCalculator.java` |
| HeadPoseEstimator | 比值法 yaw/pitch/roll（避免 solvePnP 相机标定依赖） | `service/HeadPoseEstimator.java` |
| IrisTracker | 虹膜中心偏移 → gazeX/gazeY ∈ [-1,1] | `service/IrisTracker.java` |

**FaceLandmarks 新增：** MAR 嘴部 / 眉毛 / 虹膜 / 姿态参考点常量 + 眉-眼间距 getter + 虹膜中心 getter

**管线编排：** PipelineResult 新增全部字段 → DetectionPipeline 9b-9e 步骤注入

**辅助信号增强眼眶绘制：**

| 信号 | 作用 |
|------|------|
| Yaw 校验 | `|yaw| > 45°` 跳过远侧轮廓（透视收缩） |
| 眉距校验 | `browEyeDist < 0.015` 跳过轮廓（眉毛跳点） |
| 俯仰感知回退 | `|headPitch| > 15°` 宽松验证恢复绘制 |
| 方向一致性 | pitchJump 方向交替不拦截，仅同方向持续突变判 INVALID |
| Z 深度 | 方差 > 0.05 仅日志不拦截（眼球曲面自然>0.01） |

**FatigueJudge 哈欠集成：** `notifyYawn()` +15 点 / 5 秒线性衰减

**修复：** 帧间 pitchRatio 抖动（0.38↔0.48）误判为跟踪异常 → quality INVALID → 置信度 0.3

### D13 补丁（07-20 后续）

#### Fix 1: 多脸 pitch 互相污染
- `prevPitchRatio`/`prevPitchDirection` 类级字段导致边缘脸突变污染主脸时序状态
- `FaceDetectorService.assessQuality()` — 边缘裁剪脸跳过 pitchJump 检查及状态更新
- `VideoRenderer.drawEyeLandmarks()` — 辅助校验仅应用于主脸

#### Fix 2: 亮度滑块配置污染
- `AppConfig.getCameraBrightness()` 返回合并值（manual + autoExposureAdjustment）
- 新增 `getManualBrightness()`；`DetectionPanel.loadFromConfig()` 使用它读取

#### Fix 3: 个人档案 UI 修复（07-20）

| 文件 | 修复内容 | 负责人 |
|------|----------|--------|
| `ProfilePanel.java:209` | `sessionHintLabel` 创建后未添加到 UI → 添加到 `sessionsTabContent` | designer 樊 |
| `ProfilePanel.java:514-519` | 导出 CSV 时未选中人员静默返回 → 添加警告 Alert | designer 樊 |
| `ProfilePanel.java:326` | 创建人员弹窗缺少 `settings-dialog` CSS 类 → 补齐 | designer 樊 |
| `SessionDetailDialog.java:34` | 会话详情弹窗缺少 `settings-dialog` CSS 类 → 补齐 | designer 樊 |

**11 commits, 3 new files, 9 modified files, 254 tests PASSED, BUILD SUCCESS**

---

**UI 切换功能分配：**

| 任务 | 负责人 | 说明 |
|------|--------|------|
| UI 切换功能实现 | **coder 李** | ✅SettingsDialog 新增主题切换；MainController 动态切换 CSS；config.json 新增 `ui.theme` 字段 |
| 赛博霓虹风格 Bug 修复 | **coder 李** |  修复 theme-cyber.css 暗色主题下的 UI 渲染问题（发光效果 box-shadow 不生效、霓虹青文字对比度不足、状态色在暗底上辨识度低等） |
| UI 切换配色设计 | **ppter 沈** | ✅设计新主题配色方案；输出配色文档（色值表 + 效果预览）；确保与薄荷/浅琥珀/珊瑚粉三态兼容 |

### D12-D16：工业级改造（并行推进）

> 

| 任务            | 负责人 | 说明                                                        | 状态 |
|---------------|--------|-----------------------------------------------------------|------|
| **日志系统改造**    | **designer 樊** | 引入 SLF4J + Logback，替换所有 `System.out.println`，按级别过滤 + 自动归档 | ✅ 已完成 |
| **全局异常处理**    | **designer 樊** | 定义统一错误码枚举 + 业务异常基类，关键入口统一捕获                               | ✅ 已完成 |
| **审计日志**      | **designer 樊** | 操作审计日志（AuditLogger），记录用户操作、配置变更、会话启动等                     | ✅ 已完成 |
| **测试覆盖率提升**   | **coder 李** | 补充 Service 层 + Repository 层 + 集成测试，目标核心业务逻辑覆盖率 > 80%      | ✅ 已完成 |
| **BUG修复**     | **coder 李** | 修复所有已经发现的bug                                              | ✅ 已完成 |
| **代码质量工具**    | **coder 李** | 接入 SpotBugs + PMD 静态分析 + Spotless 代码格式化                   | ✅ 已完成 |
| **D16 Bug 修复 + UI 优化** | **designer 樊 + coder 李** | 5项修复+1项UI优化（眼部关键点/进度条颜色/主题菜单/人脸卡片） | ✅ 已完成 |
| **Profile Panel UI 修复** | **designer 樊** | sessionHintLabel 修复 + CSV 导出警告 + CSS 一致性 | ✅ 已完成 |
| **README 优化** | **ppter 沈** | 优化项目 README，补充架构说明、快速启动、开发指南等                             | ✅ 已完成 |
| **其他文档 优化**   | **ppter 沈** | 编写API文档，给每个.java文件写javadoc注释                              | ⏳ 待完成 |
---

## 第三阶段：答辩冲刺（D17–D20）

> **目标**：打磨呈现质量，全员通过终验答辩。
>
> **答辩核心**：ppter 沈（上台答辩，负责与班级文档交互）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D17** | 答辩话术整理 | 关键代码加注释 | 制作最终版 PPT |
| **D18** | 预演答辩 + 模拟 Q&A | 最终回归测试 | 排练演讲，控制 8 分钟内 |
| **D19** | 准备 Q&A 应答材料 | 两台电脑环境准备 | 打印用户手册 |
| **D20** | 设备检查，备用方案确认 | 检查打包产物完整性 | 确认 PPT、视频、文档齐全 |
| **D20 终验** | 技术问题解答 | 现场演示 | 🎯 **上台答辩** |

---

## 📐 拓展技术要点

### 拓展一：云端智能体（已完成）
- 抽象 `AgentProvider` 接口，默认 `OpenAiCompatibleProvider`
- 上下文裁剪：仅传 EAR/状态摘要，不上传原始视频帧
- 调用失败不影响本地预警

### 拓展二：人脸识别（已完成）
- ArcFace ONNX 模型，512 维 embedding，余弦相似度比对阈值 0.6
- 与 `FaceDetector.detectAll()` 串联：先检测 → 再识别
- 监测卡片已识别人脸显示姓名，未识别显示「人脸 #N」

### 拓展三：数据库（已完成）
- PostgreSQL 16 本地/容器部署，敏感数据不出本机
- H2 内存数据库降级方案（PostgreSQL 不可用时自动切换）
- embedding 用 `bytea` 存储，首次启动自动建表
- 异步批量写入（每 30 帧 flush），不拖慢 15fps 管线

---

## 🛑 阻塞项

| 优先级 | 任务 | 负责人 | 状态 |
|--------|------|--------|------|
| P2 | 录制 v2 演示视频 | 沈 | ⏳ D15 |
| P2 | 整理用户手册反馈，补充遗漏截图 | 沈 | ✅ D12 已完成 |
| P2 | 回归测试：光照/角度/遮挡场景全面复测 | 全员 | ✅ 已完成（74%通过率，10项待后续修复） |
| P2 | 关键代码加注释 | 李 | ⏳ D15 |
| P2 | README 优化 | 沈 | ✅ D12 已完成 |

### 已解决阻塞项

| 优先级 | 任务 | 负责人 | 状态 |
|--------|------|--------|------|
| P1 | **UI 切换功能实现** | **李** | ✅ D12 已完成 |
| P2 | **UI 切换配色设计** | **沈** | ✅ D12 已完成 |
| P1 | **日志系统改造** | **樊** | ✅ D12 已完成 |
| P1 | **全局异常处理** | **樊** | ✅ D12 已完成 |
| P1 | **测试覆盖率提升** | **李** | ✅ D12 已完成 |
| P1 | 修复 config.json 默认生成缺少关键配置段 | 樊 | ✅ D7 已修复 |
| P1 | 修复 models 文件夹不存在时人脸识别功能失效 | 樊 | ✅ D7 已修复 |
| P1 | 离线演示模式（视频文件加载） | 樊+李 | ✅ D5 已完成 |
| P1 | 眼部关键点误跳修复 | 李 | ✅ D5 已修复 |
| P1 | OCP 开闭原则重构（消除 God Class） | 樊 | ✅ D11 已完成 |
| P1 | 核心单元测试补充（100 tests） | 李 | ✅ D10 已完成 |
| P2 | 遮挡提示优化 | 樊 | ✅ D5 已完成 |
| P2 | 默认启用自动曝光 | 李 | ✅ D5 已完成 |
| P2 | 用户手册补充 API 配置说明 | 沈 | ✅ D10 已完成 |
| P2 | 数据隐私与导出说明文档 | 沈 | ✅ D10 已完成 |
| P2 | 用户手册人脸识别章节 | 沈 | ✅ D9 已完成 |
| P2 | **代码质量工具接入** | **李** | ✅ D12 已完成 |
| P2 | **赛博霓虹风格 Bug 修复** | **李** | ✅ D12 已完成 |
| P3 | 拓展功能 DB 依赖 | 樊+李 | ✅ D8 基础设施已完成 |
