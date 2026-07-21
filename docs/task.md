# 任务清单 · 人物疲劳监测系统

> 最后更新：2026-07-20（D13 已完成：MAR/头部姿态/虹膜追踪+辅助信号增强眼眶绘制+多脸污染修复+亮度配置污染修复+审计日志+质量工具）
>
> ✅ 已完成 | 🔄 进行中 | ⏳ 待完成 | ⬜ 未开始

---

## 一、v1 已完成任务（D1-D4：07-08~07-11）✅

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

## 二、D5-D7 稳定性打磨（07-12~07-14）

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
- [ ] ⬜ 整理用户手册反馈（ppter 沈）

---

## 三、D8-D14 拓展功能（07-15~07-21）

### 拓展一：云端智能体 API ✅ 已完成（D8-D10：07-15~07-17）

- [x] ✅ AgentClient 抽象层设计（AgentProvider + OpenAiCompatibleProvider）
- [x] ✅ API Key 安全存储（secrets.properties）
- [x] ✅ 异步调用（CompletableFuture + 单线程池）
- [x] ✅ 设置面板新增云端智能体配置
- [x] ✅ 界面展示智能体回复（底部 adviceBar）
- [x] ✅ 超时/重试机制完善（OpenAiCompatibleProvider: MAX_RETRIES=2, TIMEOUT=30s）
- [x] ✅ 用户手册补充 API 配置说明（ppter 沈，D10/07-17）

### 拓展三：数据库存储 ✅ 已完成（D8-D10：07-15~07-17）

- [x] ✅ PostgreSQL 选型与依赖（designer 樊，D8/07-15）
- [x] ✅ docker-compose 配置（designer 樊，D8/07-15）
- [x] ✅ H2 内存数据库降级方案（designer 樊，D8/07-15）
- [x] ✅ PostgreSQL 容器启动验证（designer 樊，D8/07-15）
- [x] ✅ 表结构设计 persons/sessions/records（coder 李，D8/07-15）
- [x] ✅ FaceDataRepository DAO（coder 李，D9/07-16）
- [x] ✅ 核心集成：Session/Record 持久化 + 人脸识别激活 + 人脸库管理 UI（designer 樊，D9/07-16）
- [x] ✅ 批量写入优化（每30帧定期flush + shutdown时flush剩余）
- [x] ✅ 数据隐私与导出说明文档（ppter 沈，D10/07-17）

### 拓展二：人脸识别 ✅ 已完成（D8-D9：07-15~07-16）

- [x] ✅ FaceNet/ArcFace ONNX 选型 + embedding 提取（designer 樊，D8/07-15）
- [x] ✅ FaceRecognitionService + PersonRegistry（designer 樊，D8/07-15）
- [x] ✅ detectAndRecognize() + 余弦相似度比对（designer 樊，D9/07-16）
- [x] ✅ NHWC/NCHW 输入格式修复（designer 樊，D9/07-16）
- [x] ✅ ArcFace 模型文件下载（`models/arcface.onnx`，~130MB）
- [x] ✅ 监测卡片「人名」替代 #N + 个人档案名称联动（designer 樊，D9/07-16）
- [x] ✅ 设置面板人脸库管理 UI（人员列表显示人脸状态，支持从照片注册/删除人脸）
- [x] ✅ 用户手册人脸识别章节（ppter 沈，D9/07-16）

### D10（07-17）：核心单元测试 ✅ 已完成

- [x] ✅ **[P1]** 核心单元测试补充：100 tests 全部通过（coder 李）
  - FatigueJudgeTest（13 tests）+ LandmarkValidatorTest（28 tests）+ EarCalculatorTest（27 tests）+ DetectionPipelineTest（6 tests）+ D6EyeLockingTest（26 tests）

### D11（07-18）：OCP 开闭原则重构 ✅ 已完成

- [x] ✅ **[P1]** OCP 开闭原则重构：消除 God Class + 可插拔扩展点（designer 樊）
  - 新增 12 个文件：lifecycle/（Lifecycle, Resettable, ServiceRegistry）+ alarm/（AlarmHandler, SoundAlarmHandler, AlarmService）+ detection/（FaceDetectionModel, MediaPipeFaceMeshModel）+ agent/（AgentProviderFactory, OpenAiProviderFactory, PromptBuilder, DefaultPromptBuilder）
  - 修改 5 个文件：FatigueState, FaceDetectorService, AgentClient, MainController, module-info
  - 删除 1 个文件：旧 AlarmService.java
- [x] ✅ 配合重构（coder 李）：AlarmService/FaceDetectorService/AgentClient 重构配合

### D12-D16：收尾 + UI 切换（07-19~07-23）

- [x] ✅ 端到端回归测试（designer 樊，D12）- 38项测试，74%通过率，10项待后续修复
- [x] ✅ 三拓展 Bug 修复（coder 李，D12）
- [x] ✅ **[P2] 代码质量工具**（coder 李，D12）
- [x] ✅ **D13 拓展功能实现（designer 樊）**:
  - [x] ✅ FaceLandmarks 新增 MAR/眉毛/虹膜/姿态参考点索引常量
  - [x] ✅ MouthFeatureCalculator: MAR + 哈欠检测
  - [x] ✅ HeadPoseEstimator: 比值法 yaw/pitch/roll
  - [x] ✅ IrisTracker: 虹膜中心 + 视线方向
  - [x] ✅ PipelineResult + DetectionPipeline 编排新计算器
  - [x] ✅ Z 深度一致性校验（仅日志不拦截）
  - [x] ✅ 眉-眼间距 getter
- [x] ✅ **辅助信号增强眼眶绘制**:
  - [x] ✅ VideoRenderer 入参改为 PipelineResult
  - [x] ✅ Yaw/眉距辅助校验
  - [x] ✅ 俯仰感知回退绘制（|headPitch|>15° 宽松验证）
  - [x] ✅ pitchJump 方向一致性（抖动不拦截）
  - [x] ✅ Z 深度方差阈值放宽（0.01→日志）
- [x] ✅ **FatigueJudge 哈欠集成**: notifyYawn() +15点/5秒衰减
- [x] ✅ **帧间 pitchRatio 抖动修复**: 0.38↔0.48 方向交替不判 INVALID
- [x] ✅ **多脸 pitch 污染修复**:
  - [x] ✅ 边缘裁剪脸跳过 pitchJump 时序检查
  - [x] ✅ 辅助信号（yaw/眉距/俯仰）仅应用于主脸
- [x] ✅ **亮度滑块配置污染修复**:
  - [x] ✅ AppConfig 新增 getManualBrightness() 返回原始手动值
  - [x] ✅ DetectionPanel.loadFromConfig() 使用 getManualBrightness()
- [ ] ⬜ 录制 v2 演示视频（ppter 沈，D13）
- [ ] ⬜ 🎯 **v2 发布**（designer 樊，D14）
- [x] ✅ **[P1] UI 切换功能实现**（coder 李，D15）
  - SettingsDialog 新增主题切换下拉框/开关
  - MainController 读取选择后动态切换 CSS
  - 支持 5 套主题实时切换（薰衣草暖阳、深海静谧、森林清新、极简纯净、活力橙黄）
  - config.json 新增 `ui.theme` 字段持久化
- [x] ✅ **[P2] UI 切换配色设计**（ppter 沈，D15）
  - 设计 5 套主题配色方案（色板、状态色、背景色、文字色）
  - 输出配色文档（色值表 + 效果预览）
  - 确保与现有薄荷/浅琥珀/珊瑚粉三态兼容
- [x] ✅ **[P2] 赛博霓虹风格 Bug 修复**（coder 李）
  - 修复 theme-cyber.css 暗色主题下 UI 渲染问题
  - 修复发光效果 box-shadow 不生效
  - 修复霓虹青文字对比度不足问题
  - 修复状态色（荧光绿/金色/激光红）在暗底上辨识度低的问题

### D12-D16：工业级改造（并行推进）

> 来源：advise.md 第十四项带 Y 的改造建议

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
  - 编译通过，0 errors
- [x] ✅ **[P1] 测试覆盖率提升**（coder 李，D12）
  - 补充单元测试：FaceDetectorServiceTest, FaceRecognitionServiceTest, PersonRegistryTest, AppConfigTest, DatabaseManagerTest, FaceDataRepositoryTest 等
  - 补充集成测试：DetectionPipelineIntegrationTest（端到端）
  - 目标：核心业务逻辑覆盖率 > 80%
- [x] ✅ **[P2] 代码质量工具**（coder 李）
  - 接入 SpotBugs + PMD 静态分析（pom.xml plugin）
  - 接入 Spotless 代码格式化（Eclipse JDT）
  - 执行 `mvnw spotless:apply` 格式化现有代码
- [ ] ⬜ **[P2] README 优化**（ppter 沈）
  - 补充项目架构说明、模块职责
  - 补充快速启动指南（环境要求、构建命令、运行方式）
  - 补充开发指南（目录结构、编码规范、测试方法）

---

## 四、D17-D20 答辩冲刺（07-24~07-27）⬜

- [ ] ⬜ 答辩话术整理
- [ ] ⬜ 关键代码加注释
- [ ] ⬜ 制作最终版 PPT
- [ ] ⬜ 预演答辩 + 模拟 Q&A
- [ ] ⬜ 最终回归测试
- [ ] ⬜ 排练演讲（8 分钟内）
- [ ] ⬜ 打印用户手册
- [ ] ⬜ 设备检查，备用方案确认
- [ ] ⬜ 终验答辩

---

## 五、团队分工

| 角色 | 代号 | 负责任务 |
|------|------|----------|
| 架构师/开发者 | designer 樊 | 项目规划、UI 实现、模块集成、打包部署、技术文档（task/spec/plan） |
| 核心开发者 | coder 李 | 摄像头采集、人脸检测、EAR 计算、疲劳算法、帧处理管线 |
| 答辩主讲 | ppter 沈 | **上台答辩**、与班级文档交互、PPT 制作、演示视频、用户手册、其他文档更新 |

---

## 六、文档清单

| 文档 | 说明 | 负责人 |
|------|------|--------|
| spec.md | 技术规范 | 樊 |
| task.md | 任务清单（本文件） | 樊 |
| plan.md | 迭代计划 | 樊 |
| README.md | 项目说明 | 樊 |
| CHANGELOG.md | 变更日志 | 全员 |
| 设计方案_疲劳监测系统.md | UI设计+配色方案（已合并） | 沈 |
| 用户手册_疲劳监测系统.md | 用户使用说明+数据隐私（已合并） | 沈 |
| 答辩PPT大纲_疲劳监测系统.md | PPT 大纲 | 沈 |
| 竞品参考_疲劳检测系统对比.md | 竞品分析 | 沈 |
| 交互问题记录_樊.md | 端到端测试交互问题记录 | 樊 |
| regression-test-checklist.md | D6 修复回归测试清单 | 樊 |
| 数据隐私与导出说明_疲劳监测系统.md | 数据隐私与导出说明 | 沈 |
| 班级下发文档 | 与班级要求相关的文档交互 | 沈 |

---

## 七、项目当前状态总览

> 基于 2026-07-20 更新

### 代码统计

| 指标 | 数量 |
|------|------|
| Java 源文件（main） | 82 个（含 lifecycle/alarm/detection/agent/audit/settings/exception 包） |
| Java 测试文件 | 12 个（EarCalculatorTest + D6EyeLockingTest + FatigueJudgeTest + LandmarkValidatorTest + DetectionPipelineTest + AlarmServiceTest + ServiceRegistryTest + PipelineResultTest + FaceDataRepositoryTest + AppConfigRepositoryTest + IntegrationTest + TestDbHelper） |
| CSS 主题文件 | 10 个（style.css + 8 套主题 + components.css） |
| 当前分支 | `designer-fan-bug-fix` |
| 测试总数 | 254 tests（全部通过） |

### 功能完成度

| 模块 | 状态 | 说明 |
|------|------|------|
| 核心监测管线 | ✅ 已完成 | 摄像头→ONNX检测→EAR计算→疲劳判定→UI更新 |
| 多人脸检测 | ✅ 已完成 | Haar级联+ONNX逐脸推理+编号标注+卡片列表 |
| 人脸识别 | ✅ 已完成 | ArcFace ONNX+PersonRegistry+姓名联动 |
| 云端智能体 | ✅ 已完成 | AgentClient+OpenAiCompatibleProvider+异步调用 |
| 数据库存储 | ✅ 已完成 | PostgreSQL+H2降级+DAO+批量写入 |
| 离线演示模式 | ✅ 已完成 | FrameSource+VideoFileService+设置面板切换 |
| 遮挡提示 | ✅ 已完成 | OcclusionHint枚举+5帧防抖 |
| 眼部位置校验 | ✅ 已完成 | D6三项位置校验已重新启用 |
| MAR+哈欠检测 | ✅ 已完成 | MouthFeatureCalculator: MAR>0.40 持续15帧触发，90帧冷却 |
| 头部姿态估计 | ✅ 已完成 | HeadPoseEstimator: 比值法 yaw/pitch/roll ±90°/±60°/±45° |
| 虹膜视线追踪 | ✅ 已完成 | IrisTracker: gazeX/gazeY ∈ [-1,1] |
| 眉-眼间距 | ✅ 已完成 | FaceLandmarks getter: browEyeDist 归一化值 |
| Z 深度一致性 | ✅ 已完成 | 方差>0.05 仅日志不拦截 |
| 哈欠疲劳增强 | ✅ 已完成 | FatigueJudge.notifyYawn(): +15点/5秒衰减 |
| 辅助信号增强绘制 | ✅ 已完成 | yaw/眉距/俯仰感知回退/方向一致性 |
| 多脸 pitch 污染修复 | ✅ 已完成 | 边缘裁剪脸跳过 pitchJump 时序检查；辅助校验仅用于主脸 |
| 亮度配置污染修复 | ✅ 已完成 | `getManualBrightness()` 分离原始手动值；设置面板使用它 |
| 配置完整性 | ✅ 已完成 | generateDefaultConfig() 已补充所有缺失配置段 |
| 模型路径兼容 | ✅ 已完成 | resolveProjectFile() 已修复 |
| OCP 重构 | ✅ 已完成 | 12 个新文件 + 5 个修改文件，追加新功能无需修改源代码 |
| 单元测试 | ✅ 已完成 | 254 tests，核心模块全覆盖 |
| 日志系统 | ✅ 已完成 | SLF4J+Logback，32 文件替换，控制台+文件归档 |
| 全局异常处理 | ✅ 已完成 | ErrorCode+BusinessException，try-finally帧释放，safeCleanup关闭 |
| UI 切换功能 | ✅ 已完成 | 8 套主题实时切换，config.json 持久化 |
| 审计日志 | ✅ 已完成 | AuditLogger，20 种事件类型，输出到 audit.log |
| 代码质量工具 | ✅ 已完成 | SpotBugs + PMD + Spotless，90 文件格式化 |
| Profile Panel UI | ✅ 已完成 | sessionHintLabel 修复 + CSV 导出警告 + CSS 一致性 |

### 当前待办（按优先级）

| 优先级 | 任务 | 负责人 |
|--------|------|--------|
| P2 | 录制 v2 演示视频 | ppter 沈 |
| P2 | **README 优化** | **ppter 沈** |
| P2 | 整理用户手册反馈 | ppter 沈 |
| P2 | 端到端回归测试（光照/角度/遮挡） | 全员 |
| P2 | 关键代码加注释 | coder 李 |
