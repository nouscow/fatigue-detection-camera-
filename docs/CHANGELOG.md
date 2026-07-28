# 变更日志 · 人物疲劳监测系统

> 本文件记录项目全生命周期：团队分工、迭代计划、里程碑、任务清单与技术变更。
> 最后更新：2026-07-28（项目结项）

---

## 一、项目概述

| 项目 | 内容 |
|------|------|
| 项目名称 | 人物疲劳监测摄像头（Fatigue Detection Camera） |
| 学校/班级 | 南昌航空大学 · 软件工程2025级暑期实训 |
| 项目类型 | SDD（规范驱动开发与项目交付） |
| 项目周期 | 2026-07-07 ~ 2026-07-28（20 天） |
| 核心技术栈 | Java 17 + JavaFX + ONNX Runtime + JavaCV + PostgreSQL/H2 |
| 核心指标 | 640×480 / 12fps · 254 tests 全部通过 · 65+ Java 源文件 |
| 项目状态 | ✅ 已完成 |

### 团队分工

| 角色 | 代号 | 负责任务 |
|------|------|----------|
| 架构师/开发者 | designer 樊 | 项目规划、UI 实现、模块集成、打包部署、技术文档、OCP 重构、D13 拓展特征、日志/异常/审计系统、回归测试 |
| 核心开发者 | coder 李 | 摄像头采集、人脸检测、EAR 计算、疲劳算法、帧处理管线、单元测试、测试覆盖率提升、代码质量工具、UI 切换功能 |
| 答辩主讲 | ppter 沈 | **上台答辩**、与班级文档交互、PPT 制作、演示视频、用户手册、其他文档更新、UI 配色设计 |

---

## 二、交付件清单

| # | 交付件 | 说明 |
|---|--------|------|
| 01 | 项目立项报告 | 项目背景、团队组成、风险评估 |
| 02 | 软件项目计划（简版） | WBS 工作分解、甘特图 |
| 03 | 软件需求规格说明书（简版） | 功能需求、非功能需求、约束 |
| 04 | UI 设计规范 | 暖色调/薰衣草主题 + 9 套配色方案 |
| 05 | 系统设计说明书 | 架构、数据结构、接口、错误处理、部署 |
| 06 | 项目最终代码 | Maven 项目，fat jar 可执行包 |
| 07 | 项目介绍 PPT | 答辩 PPT（13 页结构 + 演讲话术 + Q&A 预案） |
| 08 | 用户手册 | 安装步骤、界面说明、配置参数、FAQ |
| 09 | 演示视频 | 启动→监测→预警→查看历史→生成报告 |

---

## 三、WBS 工作任务分解

### 3.1 第一阶段：核心骨架（D1–D7）

| WBS | 任务 | 负责人 | 状态 |
|-----|------|--------|------|
| 1.1 | 项目初始化（Maven+Git+Docker） | 樊 | ✅ |
| 1.2 | 开发环境搭建（JDK 17+IDE+Docker） | 全员 | ✅ |
| 2.1 | JavaFX 窗口骨架 | 樊 | ✅ |
| 2.2 | FXML + CSS 暖色调主题 | 樊 | ✅ |
| 3.1 | 摄像头采集线程（CameraService） | 李 | ✅ |
| 3.2 | ONNX Runtime 人脸检测（478 关键点） | 李 | ✅ |
| 3.3 | EAR 计算算法 + 4 个单元测试 | 李 | ✅ |
| 3.4 | FatigueJudge 滑窗算法 | 李 | ✅ |
| 4.1 | 眼部关键点叠加层 | 樊 | ✅ |
| 4.2 | 齿轮设置面板 | 李 | ✅ |
| 4.3 | 多人脸检测与编号标注 | 李 | ✅ |
| 4.4 | 多脸监测列表面板 | 樊 | ✅ |
| 5.1 | 预警系统（闪烁+声音） | 樊+李 | ✅ |
| 5.2 | 系统托盘后台运行 | 李 | ✅ |
| 5.3 | Fat Jar 打包验证 | 樊 | ✅ |

### 3.2 第二阶段：拓展功能（D8–D14）

| WBS | 任务 | 负责人 | 状态 |
|-----|------|--------|------|
| 6.1 | 云端智能体 API（AgentClient+异步调用） | 樊+李 | ✅ |
| 6.2 | 人脸识别（ArcFace+余弦相似度） | 樊 | ✅ |
| 6.3 | 数据库持久化（PostgreSQL+H2 降级） | 樊+李 | ✅ |
| 7.1 | OCP 开闭原则重构（12 个新文件） | 樊 | ✅ |
| 7.2 | 日志系统改造（SLF4J+Logback） | 樊 | ✅ |
| 7.3 | 全局异常处理（ErrorCode+BusinessException） | 樊 | ✅ |
| 7.4 | 测试覆盖率提升（249 tests） | 李 | ✅ |
| 7.5 | 代码质量工具（SpotBugs+PMD+Spotless） | 李 | ✅ |
| 8.1 | MAR/头部姿态/虹膜追踪（3 个可插拔计算器） | 樊 | ✅ |
| 8.2 | 辅助信号增强眼眶绘制 | 樊 | ✅ |
| 8.3 | 审计日志系统（20 种事件） | 樊 | ✅ |
| 9.1 | v2 发布完成 | 樊 | ✅ |

### 3.3 第三阶段：答辩冲刺（D17–D20）

| WBS | 任务 | 负责人 | 状态 |
|-----|------|--------|------|
| 10.1 | 答辩话术整理 | 樊 | ✅ |
| 10.2 | 关键代码加注释 | 李 | ✅ |
| 10.3 | 制作最终版 PPT | 沈 | ✅ |
| 10.4 | 预演答辩 + 模拟 Q&A | 樊 | ✅ |
| 10.5 | 最终回归测试 | 李 | ✅ |
| 10.6 | 终验答辩 | 全员 | ✅ |

---

## 四、里程碑

| 里程碑 | 日期 | 目标 | 状态 |
|--------|------|------|------|
| M1 | 07-11 | v1 发布（核心监测管线） | ✅ |
| M2 | 07-14 | 稳定性打磨（遮挡/演示/D6 校验） | ✅ |
| M3 | 07-17 | 三拓展完成（智能体+识别+数据库） | ✅ |
| M4 | 07-18 | OCP 重构 + 测试 + 日志 | ✅ |
| M5 | 07-21 | v2 发布 + docs 同步 | ✅ |
| M6 | 07-25 | v3 发布（模型/档案/性能优化） | ✅ |
| M7 | 07-27 | 终验答辩 | ✅ |
| M8 | 07-28 | 项目结项 | ✅ |

---

## 五、v3 版本任务（07-24 ~ 07-27）✅ 已完成

### 1. 模型更换

- [x] ✅ SCRFD 深度学习人脸检测器（`SCRFDModel.java`，~380行）
- [x] ✅ MobileFaceNet 轻量模型支持（128维 embedding，自动检测维度）
- [x] ✅ ONNX Runtime 优化配置（ALL_OPT + intraOpNumThreads）
- [x] ✅ 双模型策略：SCRFD 优先 → Haar 回退；MobileFaceNet 优先 → ArcFace 回退
- [x] ✅ SCRFD 已移除，统一使用 Haar 级联（SCRFD 与代码不匹配）

### 2. 人脸绑定优化

- [x] ✅ 人脸识别身份绑定修复 — bbox 中心空间匹配跨帧绑定身份
- [x] ✅ 多角度 embedding 存储 — `person_embeddings` 子表
- [x] ✅ 人脸注册交互 — 右键菜单直接新建档案+工号/姓名查重
- [ ] ⬜ 档案管理 UI 增强（已知限制）

### 3. 历史会话优化

- [x] ✅ 会话 person_id 修复 — Bug 10 已修复
- [x] ✅ 会话统计增强 — 疲劳指数曲线图表+统计数据
- [ ] ⬜ 多人会话关联（已知限制）
- [ ] ⬜ 数据导出优化（已知限制）
- [ ] ⬜ 数据库性能优化（已知限制）

### 4. 部署优化

- [x] ✅ Docker 镜像优化 — postgres:16-alpine + healthcheck + 性能参数
- [ ] ⬜ 打包改进（已知限制）
- [ ] ⬜ 配置管理优化（已知限制）

### 5. 检测与识别性能

- [x] ✅ Pipeline 异步化（ArcFace 识别放入独立线程）
- [x] ✅ 视线估计头部姿态补偿（k=0.4）
- [x] ✅ 哈欠检测自适应 MAR 基线
- [x] ✅ EAR 阈值机制简化（删除冗余代码~80行）
- [x] ✅ 质量评估阈值放宽（有效帧率+10~15%）
- [x] ✅ 识别频率自适应调度（未识别3帧/次，稳定后30帧/次）
- [x] ✅ 匹配早停（相似度>0.90时立即返回）
- [x] ✅ 人脸对齐预处理（仿射变换到ArcFace标准模板）

### v3 任务统计

| 状态 | 数量 |
|------|------|
| ✅ 已完成 | 16 项 |
| ⬜ 暂未实现 | 6 项（已知限制） |

---

## 六、技术变更日志

### 2026-07-28 · 项目结项

**项目状态**：✅ 已完成

最终交付物：
- Java 17 + JavaFX 桌面应用，254+ 单元测试全部通过
- 多人脸检测 + ArcFace/MobileFaceNet 人脸识别 + 多角度 embedding
- 多维度疲劳检测（EAR/MAR/头部姿态/虹膜追踪）
- 云端 AI 智能体顾问 + PostgreSQL/H2 数据库 + 9 套主题
- OCP 可扩展架构，SLF4J+Logback 日志，审计日志系统

---

### 2026-07-25 · refactor: 移除 SCRFD 500M，统一使用 Haar 级联检测

SCRFD 500M 模型文件（2.5MB）与代码的输出格式解析不匹配。`session.run()` 成功但 `decodeOutputs()` 始终返回空候选。经多轮调试确认模型/代码不匹配无法短期修复，决定移除 SCRFD。

改动：删除 `SCRFDModel.java`，重构 `FaceDetectorService.java`，清理 `ModelFileManager.java`，更新 `config.json`/`.gitignore`/`README.md`。

---

### 2026-07-25 · fix: 人脸识别身份绑定修复与多人脸优化

**问题1**：异步识别使用 `Map<Integer,Person>` 按列表索引映射身份，前后帧人脸进出时索引错位。

修复：`FaceLandmarks` 新增 `identifiedPerson` 字段；`DetectionPipeline` 异步识别后写入快照；主线程通过 bbox 中心空间匹配（阈值 0.15）跨帧传递身份。

**问题2**：注册人脸后 `facePersonMap` 缓存永久保留，识别返回 null 时仍回退到旧缓存。

修复：识别已运行但返回 null 时清除该位置缓存。

**优化**：单次异步识别最多处理 3 张人脸，按质量排序优先识别；每张人脸独立追踪识别状态（帧计数器、连续相同识别次数、bbox 追踪、动态间隔）。

249 个测试全部通过。

---

### 2026-07-25 · fix: P0 三缺陷修复（智能体配置/反馈/会话关联）

**Bug 7**：AI 模型切换功能实际无效 — `AgentPanel.saveToConfig()` 只写入 config.json，但 `AgentClient.initialize()` 优先读数据库。

修复：`AgentPanel.saveToConfig()` 同步调用 `saveAgentConfig()` 写入数据库。

**Bug 8**：云端智能体接入无用户提示 — 无连接状态指示、无"正在思考"反馈、adviceBar 易被忽略。

修复：`AgentAdvisor.showThinking()` + ProgressIndicator + 关闭按钮 + `latestFaces` 字段。

**Bug 10**：历史会话 person_id 为 NULL — `startNewSession()` 创建会话时 `lastIdentifiedPerson` 总是 null。

修复：`updateIdentifiedPerson()` 解耦人员变化追踪与 person_id 更新；`endCurrentSession()` 最终修补。

---

### 2026-07-24 · fix: SCRFD 检测框尺寸过滤修复人脸检测失效

SCRFD 返回 6-10px 垃圾框，`w < 40 || h < 40` 全部丢弃，Haar 回退不触发。

修复：`SCRFDModel.detectRegions()` 添加 `MIN_FACE_SIZE = 30` 过滤。

---

### 2026-07-24 · fix: Settings 保存后 MediaPipe 推理崩溃

`MediaPipeFaceMeshModel.load()` 读取 `config.json` 的 `model.path`（指向 SCRFD），维度不匹配导致崩溃。

修复：改为固定使用内部常量 `MODEL_PATH = "models/face_mesh.onnx"`。

---

### 2026-07-24 · fix: 人脸识别二次启动失效

根因：识别路径静默跳过（日志缺失），五官质量校验过严。

修复：5 项改动（异步结果日志升级、validateFaceFeatures 放宽、reset 清理、Executor 泄漏修复、H2 AUTO_SERVER 移除）。

---

### 2026-07-23 · 检测与人脸识别模块 12 项优化

新增文件：`SCRFDModel.java`（~380行）。修改文件：14 个。新增代码：+752 行，删除：-319 行。

检测：ONNX 推理 ALL_OPT、视线估计头部姿态补偿、自适应 MAR、EAR 阈值精简、自适应质量评估、SCRFD 替换 Haar。

识别：余弦相似度早停、自适应识别频率、Pipeline 异步化、多角度特征注册、轻量模型支持。

---

### 2026-07-23 · Bug 修复：注册显示、数据持久化、历史会话、查重

修复 7 项：注册人脸后卡片仍显示"人脸 #1"、重启后数据丢失、历史会话统计数据全为 0、会话详情图表加载失败、注册人脸无查重、异步识别读已释放 Frame 内存、bufferCurrentRecord 异常静默吞没。

修改文件：8 个，249 个测试全部通过。

---

### 2026-07-21 · 答辩冲刺 — docs 全面同步 v2 + 话术定版 + 代码注释 90%+

功能冻结，不再新增业务功能。doc 全部 14 个文件同步至 v2 状态。答辩话术定版，Q&A 预案扩充（全 7 条）。代码注释覆盖率目标 90%+。

---

### 2026-07-20 · 拓展功能实现：MAR/头部姿态/虹膜追踪

**参与人**：designer 樊（opencode 辅助）

新增3个可插拔计算器（OCP 兼容）：

| 计算器 | 功能 |
|--------|------|
| MouthFeatureCalculator | MAR + 哈欠检测（MAR>0.40 持续15帧触发，90帧冷却） |
| HeadPoseEstimator | 比值法 yaw/pitch/roll（避免 solvePnP） |
| IrisTracker | 虹膜中心偏移 → gazeX/gazeY ∈ [-1,1] |

辅助信号增强眼眶绘制：Yaw 校验、眉距校验、俯仰感知回退、方向一致性、Z 深度方差。

FatigueJudge 哈欠集成：`notifyYawn()` +15 点 / 5 秒线性衰减。

11 commits, 3 new files, 9 modified files, 254 tests PASSED。

---

### 2026-07-19 · 审计日志系统：AuditLogger + 20 种事件类型

新增 `AuditEvent.java`（20 种事件类型）+ `AuditLogger.java`（单例核心类）。植入 10 个关键文件，输出到独立 `logs/audit.log`。

---

### 2026-07-19 · 代码质量工具接入：SpotBugs + PMD + Spotless

SpotBugs 4.8.5.0 + PMD 3.23.0 + Spotless 2.43.0。格式化 90 个 Java 文件，254 测试全部通过。

---

### 2026-07-19 · 端到端回归测试验证

38 项测试，74% 通过率，10 项待后续修复。

---

### 2026-07-19 · D16 Bug 修复 + UI 优化

5 项修复 + 1 项 UI 优化（主题切换菜单圆形色块提示）。254 个测试全部通过。

---

### 2026-07-18 · 全局异常处理：ErrorCode + BusinessException

新增 `ErrorCode`（18 个错误码）+ `BusinessException`（4 种构造方式）。MainController processFrame try-finally 帧释放（消除 ~920KB/帧内存泄漏）。

---

### 2026-07-18 · 日志系统改造：引入 SLF4J + Logback

替换所有 `System.out.println` / `System.err.println`，涉及 32 个文件。控制台彩色输出 + 文件归档（30 天，100MB 上限）。

---

### 2026-07-18 · OCP 开闭原则重构

新增 12 个文件：lifecycle/ + alarm/ + detection/ + agent/。修改 5 个文件。消除 God Class，追加新功能无需修改现有代码。

---

### 2026-07-17 · 阶段四 Part B：核心单元测试补充

新增100个测试：FatigueJudgeTest(13) + LandmarkValidatorTest(28) + EarCalculatorTest(27) + DetectionPipelineTest(6) + D6EyeLockingTest(26)。

---

### 2026-07-16 · 多项修复与集成

- 重新启用 D6 眼部位置校验
- 个人档案名称显示在识别结果列表
- 核心集成：Session/Record 持久化 + 人脸识别激活 + 人脸库管理 UI
- 修复闭眼检测失效（伪闭眼 EAR 注入 + 遮挡提示优先级修正）
- 部署问题检测与修复（config.json 默认生成、models 路径）

---

### 2026-07-15 · 拓展功能启动

- 云端智能体 API（AgentClient + OpenAiCompatibleProvider + 异步调用）
- 人脸识别（ArcFace ONNX + PersonRegistry + 余弦相似度）
- 数据库（PostgreSQL + H2 降级 + docker-compose）

---

### 2026-07-12 ~ 07-14 · 稳定性打磨（D5–D7）

遮挡提示优化、离线演示模式、D6 眼部校验修复、config 首次启动生成、Fat Jar 瘦身、个人档案名称显示修复。

---

### 2026-07-08 ~ 07-11 · v1 核心开发（D1–D4）

Maven 项目骨架、JavaFX 窗口、摄像头采集、ONNX 人脸检测、EAR 算法、FatigueJudge 滑窗、多人脸检测、设置面板、系统托盘、Fat Jar 打包。

---

## 七、贡献指南

### 开发工作流

1. 从 `develop` 分支切出特性/修复分支
2. 编码并补充必要的 Javadoc 与单元测试
3. 本地验证：`mvnw compile` 与 `mvnw test` 均通过
4. 若修改了接口、配置项或 UI，同步更新相关文档
5. 在本文件顶部追加一条变更记录
6. 提交（遵循提交信息规范）并发起 Pull Request 到 `develop`
7. 至少一名其他成员 Code Review 通过后合并

### 提交信息规范

```
<type>(<scope>): <subject>
```

| type | 含义 |
|------|------|
| `feat` | 新功能 |
| `fix` | Bug 修复 |
| `docs` | 文档变更 |
| `refactor` | 重构 |
| `test` | 测试 |
| `style` | 代码格式 |
| `chore` | 构建/依赖/杂项 |

### 代码质量工具

| 工具 | 命令 |
|------|------|
| SpotBugs | `mvn spotbugs:check` |
| PMD | `mvn pmd:check` |
| Spotless | `mvn spotless:apply` |

---

**编制人**：designer 樊
**最后更新**：2026-07-28（项目结项）
