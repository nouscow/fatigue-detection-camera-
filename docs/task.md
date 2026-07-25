# 任务清单 · 人物疲劳监测系统

> ✅ 已完成 | 🔄 进行中 | ⏳ 待完成
>
> 最后更新：2026-07-24（v3）
> 最后更新：2026-07-24（v3 计划制定）

---

## 零、v3 版本任务（07-24 ~ 07-27）

> **目标**：模型升级 + 人物档案优化 + 部署优化 + 检测识别性能提升
>
> **参考文档**：[优化方案_检测与人脸识别.md](优化方案_检测与人脸识别.md)

### 1. 模型更换（✅ 已完成）

- [x] ✅ **[P0]** SCRFD 深度学习人脸检测器（`SCRFDModel.java`，~380行）（coder 李）
- [x] ✅ **[P0]** MobileFaceNet 轻量模型支持（128维 embedding，自动检测维度）（coder 李）
- [x] ✅ **[P1]** ONNX Runtime 优化配置（ALL_OPT + intraOpNumThreads）（coder 李）
- [x] ✅ **[P1]** 双模型策略：SCRFD 优先 → Haar 回退；MobileFaceNet 优先 → ArcFace 回退（coder 李）

### 2. 人脸绑定优化（⏳ 待完成）

- [ ] ⏳ **[P0]** 人脸绑定优化（解决序号绑定问题）（coder 李）
  - 使用 embedding hash 作为人脸唯一标识
  - 修改 `facePersonMap` 使用 hash 而非 faceNum 作为 key
  - 修改 `faceEarHistories` 和 `faceFatigueIndices` 使用 hash 作为 key
  - 每帧重新匹配人员并更新疲劳数据
  - **预计工作量**：1 天

- [ ] ⏳ **[P0]** 多角度 embedding 存储（coder 李）
  - `person_embeddings` 子表：每人可存 3~5 个角度的 embedding
  - 注册流程增强：引导用户转动头部采集多角度样本
  - 识别逻辑优化：取所有 embedding 的最高相似度
  - **预计工作量**：2 天

- [ ] ⏳ **[P0]** 人脸注册交互改造（designer 樊）
  - 左键点击人脸卡片直接新建档案（无需进入设置面板）
  - 注册时自动缓存当前帧 embedding
  - 工号/姓名查重机制（硬拦截+软确认）
  - **预计工作量**：1 天

- [ ] ⏳ **[P1]** 档案管理 UI 增强（ppter 沈）
  - 人员列表显示人脸数量和质量评分
  - 支持删除单个角度的 embedding
  - 批量导入/导出人脸数据
  - **预计工作量**：1 天

### 3. 历史会话优化（⏳ 待完成）

- [ ] ⏳ **[P0]** 多人会话关联（解决只关联最后一人问题）（coder 李）
  - Session 添加 `personIds` 字段（List<Long>）
  - 每次识别到新人员时，添加到 `personIds` 列表
  - 会话结束时，记录所有识别到的人员
  - 支持按人员筛选会话记录
  - **预计工作量**：1 天

- [ ] ⏳ **[P0]** 会话统计增强（designer 樊）
  - 历史会话详情图表（疲劳指数曲线、眨眼次数、哈欠次数）
  - 会话对比功能（不同时间段的疲劳趋势）
  - 统计数据导出（CSV/JSON）
  - **预计工作量**：1.5 天

- [ ] ⏳ **[P1]** 数据导出优化（coder 李）
  - 支持按日期范围筛选导出
  - 支持按人员批量导出
  - 导出文件自动命名（含日期+人员信息）
  - **预计工作量**：0.5 天

- [ ] ⏳ **[P1]** 数据库性能优化（coder 李）
  - 历史记录分页查询（避免一次性加载全部数据）
  - 索引优化（person_id, session_id, timestamp）
  - 定期清理过期数据（可配置保留天数）
  - **预计工作量**：1 天

### 4. 部署优化（⏳ 待完成）

- [ ] ⏳ **[P0]** Docker 镜像优化（coder 李）
  - PostgreSQL 镜像改为 `postgres:16-alpine`（~80MB → ~380MB）
  - 新增 healthcheck 和资源限制
  - 性能参数调优（shared_buffers, work_mem 等）
  - **预计工作量**：0.5 天

- [ ] ⏳ **[P1]** 打包改进（designer 樊）
  - Fat Jar 瘦身（排除非当前平台原生库）
  - MSI 安装包集成最新优化
  - 自动更新检查机制
  - **预计工作量**：1 天

- [ ] ⏳ **[P1]** 配置管理优化（designer 樊）
  - 配置文件版本管理（兼容旧版本配置）
  - 首次启动向导（引导用户完成初始配置）
  - 配置项分组和说明文档
  - **预计工作量**：1 天

### 5. 检测与识别性能（✅ 已完成）

- [x] ✅ **[P1]** Pipeline 异步化（ArcFace 识别放入独立线程）（coder 李）
- [x] ✅ **[P1]** 视线估计头部姿态补偿（k=0.4）（coder 李）
- [x] ✅ **[P1]** 哈欠检测自适应 MAR 基线（coder 李）
- [x] ✅ **[P1]** EAR 阈值机制简化（删除冗余代码~80行）（coder 李）
- [x] ✅ **[P1]** 质量评估阈值放宽（有效帧率+10~15%）（coder 李）
- [x] ✅ **[P1]** 识别频率自适应调度（未识别3帧/次，稳定后30帧/次）（coder 李）
- [x] ✅ **[P1]** 匹配早停（相似度>0.90时立即返回）（coder 李）
- [x] ✅ **[P1]** 人脸对齐预处理（仿射变换到ArcFace标准模板）（coder 李）

### v3 任务统计

| 状态 | 数量 | 说明 |
|------|------|------|
| ✅ 已完成 | 12 项 | 模型更换 + 检测识别性能优化 |
| ⏳ 待完成 | 11 项 | 人脸绑定优化 + 人物档案 + 历史会话 + 部署优化 |
| **合计** | **23 项** | — |

### v3 里程碑

| 里程碑 | 日期 | 目标 | 负责人 |
|--------|------|------|--------|
| M1 | 07-25 | 模型更换完成，检测识别性能优化完成，人脸绑定优化完成 | coder 李 |
| M2 | 07-26 | 人物档案优化完成，历史会话优化完成，多人会话关联完成 | 全员 |
| M3 | 07-27 | 部署优化完成，集成测试通过，v3 发布 | 全员 |

---

## 一、v1 已完成任务（D1–D4：07-08~07-11）

### 核心功能
- [x] Maven 项目骨架搭建
- [x] JavaFX 窗口骨架（BorderPane + ImageView + 仪表盘）
- [x] FXML + CSS 暖色调/薰衣草主题
- [x] 摄像头采集线程（CameraService）
- [x] ONNX Runtime 人脸检测（478 关键点）
- [x] EAR 计算算法 + 4 个单元测试
- [x] FatigueJudge 滑窗算法
- [x] FrameConverter 双缓冲
- [x] processFrame 全链路管线
- [x] 多人脸检测与编号标注
- [x] 多脸监测列表面板

### UI 功能
- [x] 眼部关键点叠加层（薄荷/海雾紫轮廓）
- [x] 齿轮设置面板（SettingsDialog）
- [x] 系统托盘后台运行（SystemTrayManager）
- [x] 运行时长底部状态栏
- [x] 异常状态提示（无人脸时）

### 打包与配置
- [x] Fat Jar 打包验证
- [x] config.json 配置格式
- [x] AppConfig 热加载
- [x] 应用图标设置

---

## 二、第一阶段：稳定性打磨（D5–D7）

### D5（07-12）✅ 已完成

- [x] ✅ **[P1]** 遮挡提示优化：摄像头前有遮挡物时显示"请勿遮挡人脸"（designer 樊）
- [x] ✅ **[P1]** 离线演示模式：FrameSource 抽象 + VideoFileService + 设置面板切换（designer 樊）
- [x] ✅ **[P1]** 修复半手遮脸眼部置信度过滤（coder 李）
- [x] ✅ **[P1]** 修复抬头/低头 Z 值/索引验证（coder 李）
- [x] ✅ **[P2]** 默认启用自动曝光（coder 李）
- [x] ✅ 真机体验（ppter 沈）

### D6（07-13）✅ 已完成

- [x] ✅ D7 编译修复 + 音频截取优化 + 视频切换修复（designer 樊 + coder 李）

### D7（07-14）✅ 已完成

- [x] ✅ 回归测试：光照/角度/遮挡场景全面复测（designer 樊）
- [x] ✅ 拓展功能技术方案设计（designer 樊）
- [x] ✅ 重新启用 D6 眼部位置校验（designer 樊）
- [x] ✅ 部署问题检测与记录（designer 樊）
- [x] ✅ 个人档案名称显示修复（designer 樊）
- [x] ✅ 软件单体式重构（coder 李）
- [x] ✅ config 首次启动生成（coder 李）
- [x] ✅ Fat Jar 瘦身（coder 李）
- [x] ✅ JavaFX 警告 Bug 修复（coder 李）
- [x] ✅ D6 交互问题修复 #1/#2/#3（coder 李）
- [x] ✅ **[P1]** 修复 config.json 默认生成缺少关键配置段（designer 樊）
- [x] ✅ **[P1]** 修复 models 文件夹不存在时人脸识别功能失效（designer 樊）
- [x] ✅ 整理用户手册反馈（ppter 沈）

---

## 三、第二阶段：拓展功能开发（D8–D14）

### D8–D10：拓展一 — 云端智能体 API（✅ 已完成）

- [x] ✅ AgentClient 抽象层设计（AgentProvider + OpenAiCompatibleProvider）
- [x] ✅ API Key 安全存储（secrets.properties）
- [x] ✅ 异步调用（CompletableFuture + 单线程池）
- [x] ✅ 设置面板新增云端智能体配置
- [x] ✅ 界面展示智能体回复（底部 adviceBar）
- [x] ✅ 超时/重试机制完善（OpenAiCompatibleProvider: MAX_RETRIES=2, TIMEOUT=30s）
- [x] ✅ 用户手册补充 API 配置说明（ppter 沈，D10/07-17）

### D8–D10：拓展三 — 数据库存储（✅ 已完成）

- [x] ✅ PostgreSQL 选型与依赖（designer 樊，D8/07-15）
- [x] ✅ docker-compose 配置（designer 樊，D8/07-15）
- [x] ✅ H2 文件数据库降级方案（designer 樊，D8/07-15）
- [x] ✅ PostgreSQL 容器启动验证（designer 樊，D8/07-15）
- [x] ✅ 表结构设计 persons/sessions/records（coder 李，D8/07-15）
- [x] ✅ FaceDataRepository DAO（coder 李，D9/07-16）
- [x] ✅ 核心集成：Session/Record 持久化 + 人脸识别激活 + 人脸库管理 UI（designer 樊，D9/07-16）
- [x] ✅ 批量写入优化（每30帧定期flush + shutdown时flush剩余）
- [x] ✅ 数据隐私与导出说明文档（ppter 沈，D10/07-17）

### D8–D9：拓展二 — 人脸识别（✅ 已完成）

- [x] ✅ FaceNet/ArcFace ONNX 选型 + embedding 提取（designer 樊，D8/07-15）
- [x] ✅ FaceRecognitionService + PersonRegistry（designer 樊，D8/07-15）
- [x] ✅ detectAndRecognize() + 余弦相似度比对（designer 樊，D9/07-16）
- [x] ✅ NHWC/NCHW 输入格式修复（designer 樊，D9/07-16）
- [x] ✅ ArcFace 模型文件下载（`models/arcface.onnx`，~130MB）
- [x] ✅ 监测卡片「人名」替代 #N + 个人档案名称联动（designer 樊，D9/07-16）
- [x] ✅ 设置面板人脸库管理 UI（人员列表显示人脸状态，支持从照片注册/删除人脸）
- [x] ✅ 用户手册人脸识别章节（ppter 沈，D9/07-16）

### D10：核心单元测试 + 项目进度报告（✅ 已完成）

- [x] ✅ **[P1]** 核心单元测试补充：100 tests 全部通过（coder 李）
  - FatigueJudgeTest（13 tests）+ LandmarkValidatorTest（28 tests）+ EarCalculatorTest（27 tests）+ DetectionPipelineTest（6 tests）+ D6EyeLockingTest（26 tests）

### D11：OCP 开闭原则重构（✅ 已完成）

- [x] ✅ **[P1]** OCP 开闭原则重构：消除 God Class + 可插拔扩展点（designer 樊）
  - 新增 12 个文件：lifecycle/（Lifecycle, Resettable, ServiceRegistry）+ alarm/（AlarmHandler, SoundAlarmHandler, AlarmService）+ detection/（FaceDetectionModel, MediaPipeFaceMeshModel）+ agent/（AgentProviderFactory, OpenAiProviderFactory, PromptBuilder, DefaultPromptBuilder）
  - 修改 5 个文件：FatigueState, FaceDetectorService, AgentClient, MainController, module-info
  - 删除 1 个文件：旧 AlarmService.java
- [x] ✅ 配合重构（coder 李）：AlarmService/FaceDetectorService/AgentClient 重构配合

### D12 工业级改造 + 收尾（07-19）✅ 已完成

- [x] ✅ **[P1] 日志系统改造**（designer 樊，QoderWork 辅助）
  - 引入 SLF4J + Logback，替换所有 `System.out.println` / `System.err.println`
  - 创建 `logback.xml` 配置（控制台 + 文件归档，保留 30 天，上限 100MB）
  - 涉及 32 个文件，编译通过，100 测试全部通过
- [x] ✅ **[P1] 全局异常处理**（designer 樊，QoderWork 辅助）
  - 新增 `ErrorCode` 错误码枚举（18 个错误码覆盖 8 个模块）
  - 新增 `BusinessException` 业务异常基类（4 种构造方式）
  - MainController processFrame try-finally 帧释放，shutdown safeCleanup 模式
  - DetectionPipeline processFrame 异常安全降级（PipelineResult.empty()）
  - 涉及 4 个文件，编译通过，100 测试全部通过
- [x] ✅ **[P2] 审计日志**（designer 樊，opencode 辅助）
  - 实现 `AuditLogger`，记录用户操作、配置变更、会话启动、人脸注册等
  - 新增 `AuditEvent` 枚举（20 种事件类型）+ `AuditLogger` 单例核心类
  - 植入 10 个关键文件，日志输出到独立 `logs/audit.log`
- [x] ✅ 端到端回归测试（designer 樊）— 38项测试，74%通过率，10项待后续修复
- [x] ✅ 三拓展 Bug 修复（coder 李）
- [x] ✅ **[P1] 测试覆盖率提升**（coder 李）
  - 补充单元测试：FaceDetectorServiceTest, FaceRecognitionServiceTest, PersonRegistryTest, AppConfigTest, DatabaseManagerTest, FaceDataRepositoryTest 等
  - 补充集成测试：DetectionPipelineIntegrationTest（端到端）
  - 目标：核心业务逻辑覆盖率 > 80%
- [x] ✅ **[P2] 代码质量工具**（coder 李）
  - 接入 SpotBugs + PMD 静态分析（pom.xml plugin）
  - 接入 Spotless 代码格式化（Eclipse JDT）
  - 执行 `mvnw spotless:apply` 格式化现有代码
- [x] ✅ **[P2] docs 全面更新**（ppter 沈，opencode 辅助）
  - 补充项目架构说明、模块职责
  - 补充快速启动指南（环境要求、构建命令、运行方式）
  - 补充开发指南（目录结构、编码规范、测试方法）
- [x] ✅ 整理用户手册反馈+补充截图+更新全部文档（ppter 沈）
- [x] ✅ **UI 切换功能实现**（coder 李）
  - SettingsDialog 新增主题切换下拉框/开关
  - MainController 读取选择后动态切换 CSS
  - 支持 9 套主题实时切换
  - config.json 新增 `ui.theme` 字段持久化
- [x] ✅ **UI 切换配色设计**（ppter 沈）
  - 设计 9 套主题配色方案（色板、状态色、背景色、文字色）
  - 输出配色文档（色值表 + 效果预览）
  - 确保与现有薄荷/浅琥珀/珊瑚粉三态兼容
- [x] ✅ **赛博霓虹风格 Bug 修复**（coder 李）
  - 修复 theme-cyber.css 暗色主题下 UI 渲染问题
  - 修复发光效果 box-shadow 不生效
  - 修复霓虹青文字对比度不足问题
  - 修复状态色（荧光绿/金色/激光红）在暗底上辨识度低的问题

### D13 拓展功能实现（07-20）✅ 已完成

- [x] ✅ FaceLandmarks 新增 MAR/眉毛/虹膜/姿态参考点索引常量
- [x] ✅ MouthFeatureCalculator: MAR + 哈欠检测
- [x] ✅ HeadPoseEstimator: 比值法 yaw/pitch/roll
- [x] ✅ IrisTracker: 虹膜中心 + 视线方向
- [x] ✅ PipelineResult + DetectionPipeline 编排新计算器
- [x] ✅ Z 深度一致性校验（仅日志不拦截）
- [x] ✅ 眉-眼间距 getter
- [x] ✅ **辅助信号增强眼眶绘制**：
  - [x] ✅ VideoRenderer 入参改为 PipelineResult
  - [x] ✅ Yaw/眉距辅助校验
  - [x] ✅ 俯仰感知回退绘制（|headPitch|>15° 宽松验证）
  - [x] ✅ pitchJump 方向一致性（抖动不拦截）
  - [x] ✅ Z 深度方差阈值放宽（0.01→日志）
- [x] ✅ **FatigueJudge 哈欠集成**: notifyYawn() +15点/5秒衰减
- [x] ✅ **帧间 pitchRatio 抖动修复**: 0.38↔0.48 方向交替不判 INVALID

#### D13 补丁（07-20 后续）

- [x] ✅ **多脸 pitch 污染修复**:
  - [x] ✅ 边缘裁剪脸跳过 pitchJump 时序检查
  - [x] ✅ 辅助信号（yaw/眉距/俯仰）仅应用于主脸
- [x] ✅ **亮度滑块配置污染修复**:
  - [x] ✅ AppConfig 新增 getManualBrightness() 返回原始手动值
  - [x] ✅ DetectionPanel.loadFromConfig() 使用 getManualBrightness()
- [x] ✅ **个人档案 UI 修复**:
  - [x] ✅ ProfilePanel sessionHintLabel 添加到 UI
  - [x] ✅ ProfilePanel 导出 CSV 未选中人员警告 Alert
  - [x] ✅ ProfilePanel 创建人员弹窗补齐 CSS 类
  - [x] ✅ SessionDetailDialog 弹窗补齐 CSS 类

### D14（07-21）✅ v2 发布完成

- [x] ✅ **v2 发布完成**（designer 樊）：fat jar 已重新打包、配置完整性检查通过、docs 全面更新

---

## 四、第三阶段：答辩冲刺（D17–D20）✅ 已完成

- [x] ✅ 答辩话术整理（designer 樊）
- [x] ✅ 关键代码加注释（coder 李）
- [x] ✅ 制作最终版 PPT（ppter 沈）
- [x] ✅ 预演答辩 + 模拟 Q&A（designer 樊）
- [x] ✅ 最终回归测试（coder 李）
- [x] ✅ 排练演讲，控制 8 分钟内（ppter 沈）
- [x] ✅ 打印用户手册（ppter 沈）
- [x] ✅ 设备检查，备用方案确认（designer 樊）
- [x] ✅ 检查打包产物完整性（coder 李）
- [x] ✅ 终验答辩（全员）

---

## 五、团队分工

> 详细的贡献指南、编码规范、分支策略见 [PLAN.md · 第九节](PLAN.md#九贡献指南)。

| 角色 | 代号 | 负责任务 |
|------|------|----------|
| 架构师/开发者 | designer 樊 | 项目规划、UI 实现、模块集成、打包部署、技术文档（spec/task/plan）、OCP 重构、D13 拓展特征、日志/异常/审计系统、回归测试 |
| 核心开发者 | coder 李 | 摄像头采集、人脸检测、EAR 计算、疲劳算法、帧处理管线、单元测试、测试覆盖率提升、代码质量工具、UI 切换功能、赛博霓虹 Bug 修复 |
| 答辩主讲 | ppter 沈 | **上台答辩**、与班级文档交互、PPT 制作、演示视频、用户手册、其他文档更新、UI 配色设计 |

---

## 六、文档清单

| 文档 | 说明 | 负责人 |
|------|------|--------|
| [README.md](../README.md) | 项目说明（纯介绍） | 樊 |
| [PLAN.md](PLAN.md) | 迭代计划 + 团队分工 + 贡献指南 | 樊 |
| [spec.md](spec.md) | 技术规范 v3 | 樊 |
| [CHANGELOG.md](CHANGELOG.md) | 变更日志 | 全员 |
| [用户手册_疲劳监测系统.md](用户手册_疲劳监测系统.md) | 用户使用说明 + 数据隐私 | 沈 |
| [UI设计规范_疲劳监测系统.md](UI设计规范_疲劳监测系统.md) | UI 设计规范 | 沈 |
| [系统设计说明书_疲劳监测系统.md](系统设计说明书_疲劳监测系统.md) | 系统设计说明书 | 樊 |
| [软件需求规格说明书_简版.md](软件需求规格说明书_简版.md) | 需求规格说明书 | 沈 |
| [软件项目计划_简版.md](软件项目计划_简版.md) | 项目计划 | 沈 |
| [项目立项报告.md](项目立项报告.md) | 立项分析报告 | 沈 |
| [答辩准备材料_疲劳监测系统.md](答辩准备材料_疲劳监测系统.md) | 答辩 PPT 大纲与话术 | 沈 |
| [bug.md](bug.md) | Bug 追踪与回归测试记录 | 樊 |

---

## 七、项目当前状态总览

### 代码统计

| 指标 | 数量 |
|------|------|
| Java 源文件（main） | 70+ 个（含 v3 新增的 SCRFDModel + service/ 子包文件） |
| Java 测试文件 | 5 个（EarCalculatorTest + D6EyeLockingTest + FatigueJudgeTest + LandmarkValidatorTest + DetectionPipelineTest） |
| 当前分支 | `develop` |
| 测试总数 | 249 tests（全部通过） |

### 功能完成度

| 模块 | 状态 | 说明 |
|------|------|------|
| 核心监测管线 | ✅ 已完成 | 摄像头→ONNX检测→EAR计算→疲劳判定→UI更新 |
| 多人脸检测 | ✅ 已完成 | SCRFD 500M 主区域检测 + MediaPipe 逐脸 478 关键点（SCRFD 回退 Haar 级联）+ 编号标注 + 卡片列表 |
| 人脸识别 | ✅ 已完成 | ArcFace ONNX+PersonRegistry+姓名联动 |
| 云端智能体 | ✅ 已完成 | AgentClient+OpenAiCompatibleProvider+异步调用 |
| 数据库存储 | ✅ 已完成 | PostgreSQL+H2降级+DAO+批量写入+person_embeddings子表 |
| 离线演示模式 | ✅ 已完成 | FrameSource+VideoFileService+设置面板切换 |
| 遮挡提示 | ✅ 已完成 | OcclusionHint枚举+5帧防抖 |
| 眼部位置校验 | ✅ 已完成 | D6三项位置校验已重新启用 |
| MAR+哈欠检测 | ✅ 已完成 | MouthFeatureCalculator: 自适应MAR基线+比例判定 |
| 头部姿态估计 | ✅ 已完成 | HeadPoseEstimator: 比值法 yaw/pitch/roll ±90°/±60°/±45° |
| 虹膜视线追踪 | ✅ 已完成 | IrisTracker: gazeX/gazeY ∈ [-1,1]+头部姿态补偿(k=0.4) |
| 眉-眼间距 | ✅ 已完成 | FaceLandmarks getter: browEyeDist 归一化值 |
| Z 深度一致性 | ✅ 已完成 | 方差>0.05 仅日志不拦截 |
| 哈欠疲劳增强 | ✅ 已完成 | FatigueJudge.notifyYawn(): +15点/5秒衰减 |
| 辅助信号增强绘制 | ✅ 已完成 | yaw/眉距/俯仰感知回退/方向一致性 |
| 多脸 pitch 污染修复 | ✅ 已完成 | 边缘裁剪脸跳过 pitchJump 时序检查；辅助校验仅用于主脸 |
| 亮度配置污染修复 | ✅ 已完成 | `getManualBrightness()` 分离原始手动值；设置面板使用它 |
| 配置完整性 | ✅ 已完成 | generateDefaultConfig() 已补充所有缺失配置段 |
| 模型路径兼容 | ✅ 已完成 | resolveProjectFile() 已修复 |
| OCP 重构 | ✅ 已完成 | 12 个新文件 + 5 个修改文件，追加新功能无需修改源代码 |
| 单元测试 | ✅ 已完成 | 249 tests，核心模块全覆盖 |
| 日志系统 | ✅ 已完成 | SLF4J+Logback，32 文件替换，控制台+文件归档 |
| 全局异常处理 | ✅ 已完成 | ErrorCode+BusinessException，try-finally帧释放，safeCleanup关闭 |
| UI 切换功能 | ✅ 已完成 | 9 套主题实时切换，config.json 持久化 |
| 审计日志 | ✅ 已完成 | AuditLogger 记录 20 种事件，输出到 logs/audit.log |
| 代码质量工具 | ✅ 已完成 | SpotBugs + PMD + Spotless |
| 数据导出 | ✅ 已完成 | CSV 格式，支持按人员筛选 |
| 会话管理 | ✅ 已完成 | SessionService 自动关联人员，汇总统计 |
| 系统托盘 | ✅ 已完成 | AWT SystemTray + Swing JPopupMenu |
| Pipeline异步化 | ✅ 已完成 | ArcFace识别放入独立线程，检测+识别并行 |
| ONNX Runtime优化 | ✅ 已完成 | ALL_OPT优化级别+intraOpNumThreads |
| 识别频率自适应 | ✅ 已完成 | 未识别3帧/次，稳定后30帧/次，bbox突变立即触发 |
| 人脸对齐预处理 | ✅ 已完成 | 仿射变换到ArcFace标准模板，识别准确率+0.05~0.15 |

### v3 新增功能（进行中）

| 模块 | 状态 | 说明 |
|------|------|------|
| SCRFD人脸检测 | ✅ 已完成 | 深度学习检测器，检出率+15~25% |
| MobileFaceNet | ✅ 已完成 | 轻量模型，推理提速5x |
| 多角度embedding | ⏳ 待完成 | 每人3~5个角度，大角度识别+30~50% |
| 卡片点击注册 | ⏳ 待完成 | 左键点击直接新建档案 |
| 会话统计增强 | ⏳ 待完成 | 详细图表+对比+导出 |
| Docker优化 | ⏳ 待完成 | Alpine镜像+healthcheck+性能参数 |
| 配置管理优化 | ⏳ 待完成 | 版本管理+首次启动向导 |

---

**编制人**：designer 樊  
**最后更新**：2026-07-24（v3 计划制定）
