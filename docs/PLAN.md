# 迭代计划 · 人物疲劳监测系统

> ✅ 已完成 | 🔄 进行中 | ⏳ 待完成 | 🎯 里程碑
>
> 最后更新：2026-07-24（v3）

---

## 一、项目概述

人物疲劳监测系统：基于 JavaFX + ONNX Runtime 实时摄像头采集人脸，通过 EAR/MAR/头部姿态/虹膜追踪等多维特征判定疲劳等级，提供预警与云端智能体建议。支持多人脸同屏监测、人脸识别（ArcFace）、PostgreSQL 数据库存储、UI 主题切换，采用 OCP 开闭原则架构设计。

**技术栈**：JavaFX · ONNX Runtime · ArcFace · PostgreSQL/H2 · SLF4J+Logback · SpotBugs/PMD

**核心指标**：640×480 / 15fps · 254 tests 全部通过 · 65+ Java 源文件

---

## 二、团队分工

| 角色 | 代号 | 负责任务 |
|------|------|----------|
| 架构师/开发者 | designer 樊 | 项目规划、UI 实现、模块集成、打包部署、技术文档（spec/task/plan）、OCP 重构、D13 拓展特征、日志/异常/审计系统、回归测试 |
| 核心开发者 | coder 李 | 摄像头采集、人脸检测、EAR 计算、疲劳算法、帧处理管线、单元测试、测试覆盖率提升、代码质量工具、UI 切换功能、赛博霓虹 Bug 修复 |
| 答辩主讲 | ppter 沈 | **上台答辩**、与班级文档交互、PPT 制作、演示视频、用户手册、其他文档更新、UI 配色设计 |

---

## 三、v3 版本计划（🔄 进行中）

> **目标**：模型升级 + 人物档案优化 + 部署优化 + 检测识别性能提升
>
> **预计周期**：2026-07-24 ~ 2026-07-27（4天）
>
> **参考文档**：[优化方案_检测与人脸识别.md](优化方案_检测与人脸识别.md)

### v3 核心问题分析

#### 问题 1：人物档案绑定序号而非人脸（P0 严重）

**问题描述**：
- `FaceCardManager.java` 中的 `facePersonMap` 使用 `faceNum`（序号 1,2,3...）作为 key，而不是使用人脸的唯一标识
- 当人脸位置变化时（比如有人进出画面），序号会变化，但 Person 对象不会跟随移动
- 例如：原来 A 在位置 1，B 在位置 2；后来 A 离开，B 移到位置 1，新来 C 在位置 2；此时 `facePersonMap` 中位置 1 仍然存储的是 A 的 Person 对象，但实际显示的是 B

**影响范围**：
- 人脸卡片显示错误的人员姓名
- 疲劳数据（EAR 历史、疲劳指数）错误地关联到错误的人脸
- 会话记录可能关联到错误的人员
- 注册新档案时可能绑定到错误的人脸

**相关代码**：
- `FaceCardManager.java:90` - `facePersonMap` 使用 `Integer`（faceNum）作为 key
- `FaceCardManager.java:283` - `facePersonMap.put(faceNum, person)` 绑定序号
- `FaceCardManager.java:243-260` - `faceEarHistories` 和 `faceFatigueIndices` 也使用 faceNum 作为 key

**解决方案**：
1. **短期方案（v3.0）**：使用人脸特征向量的 hash 作为唯一标识
   - 在 `FaceLandmarks` 中添加 `embeddingHash` 字段
   - 使用 `embeddingHash` 作为 `facePersonMap` 的 key
   - 每帧重新计算 embedding 并匹配已有人员
   - **优点**：改动小，能解决大部分场景
   - **缺点**：embedding 计算有开销，需要缓存机制

2. **长期方案（v3.1+）**：使用人脸跟踪 ID
   - 集成 DeepSort 或类似跟踪算法
   - 为每个人脸分配唯一的跟踪 ID
   - 使用跟踪 ID 作为 `facePersonMap` 的 key
   - **优点**：更稳定，支持跨帧跟踪
   - **缺点**：需要引入新的依赖，改动较大

**当前推荐**：采用短期方案（v3.0），先解决紧急问题

---

#### 问题 2：会话记录只关联最后识别到的人（P1 中等）

**问题描述**：
- `SessionService.java` 中的 `updateIdentifiedPerson` 方法只更新 `lastIdentifiedPerson`
- 只在会话尚未关联 personId 时才更新
- 如果多人脸同时出现，只有最后识别到的人会被关联到会话
- 如果会话已经关联了 personId，后续识别到的人不会更新会话的 personId

**影响范围**：
- 历史会话统计不准确（多人脸场景下只统计一人）
- 无法追踪每个人员的独立疲劳数据
- 人员疲劳趋势分析不准确

**相关代码**：
- `SessionService.java:247-260` - `updateIdentifiedPerson` 方法
- `MainController.java:860-862` - 调用 `sessionService.updateIdentifiedPerson(identified)`

**解决方案**：
1. **短期方案（v3.0）**：记录所有识别到的人员
   - 在 Session 中添加 `personIds` 字段（List<Long>）
   - 每次识别到新人员时，添加到 `personIds` 列表
   - 会话结束时，记录所有识别到的人员
   - **优点**：改动小，能记录多人
   - **缺点**：无法区分每个人的独立疲劳数据

2. **长期方案（v3.1+）**：多人脸独立会话
   - 为每个人脸创建独立的 Session
   - 使用 `faceNum` 或 `embeddingHash` 关联 Session 和 Record
   - 支持多人脸独立统计和趋势分析
   - **优点**：数据更准确，支持独立分析
   - **缺点**：改动大，需要重新设计数据库结构

**当前推荐**：采用短期方案（v3.0），先记录所有识别到的人员

---

#### 问题 3：疲劳数据绑定到序号（P1 中等）

**问题描述**：
- `faceEarHistories` 和 `faceFatigueIndices` 使用 `faceNum`（序号）作为 key
- 当人脸位置变化时，疲劳数据会错误地关联到错误的人脸
- 导致 UI 显示的疲劳数据不准确

**影响范围**：
- 人脸卡片显示的 EAR 值和疲劳指数不准确
- 无法正确追踪每个人的疲劳趋势
- 疲劳预警可能误报或漏报

**相关代码**：
- `FaceCardManager.java:215-216` - `faceEarHistories` 和 `faceFatigueIndices` 使用 faceNum 作为 key
- `FaceCardManager.java:243-260` - 写入疲劳数据

**解决方案**：
1. **短期方案（v3.0）**：使用 embeddingHash 作为 key
   - 与问题 1 的解决方案一致
   - 使用 `embeddingHash` 替代 `faceNum` 作为 Map 的 key
   - 每帧重新匹配人员并更新疲劳数据
   - **优点**：改动小，能解决大部分场景
   - **缺点**：需要重新设计数据结构

2. **长期方案（v3.1+）**：使用跟踪 ID
   - 与问题 1 的长期方案一致
   - 使用跟踪 ID 作为 Map 的 key
   - 支持跨帧跟踪和数据关联
   - **优点**：更稳定，支持独立分析
   - **缺点**：需要引入新的依赖

**当前推荐**：采用短期方案（v3.0），与问题 1 一起解决

---

### v3 核心目标

| 优先级 | 模块 | 目标 | 状态 |
|:---:|------|------|:---:|
| P0 | 模型更换 | SCRFD 替换 Haar + MobileFaceNet 替换 ArcFace | ✅ 已完成 |
| P0 | 人物档案优化 | 多角度 embedding 存储 + 档案管理增强 | ⏳ 待完成 |
| P0 | 历史会话优化 | 会话统计增强 + 数据导出优化 | ⏳ 待完成 |
| P1 | 部署优化 | Docker 镜像瘦身 + 配置优化 + 打包改进 | ⏳ 待完成 |
| P1 | 检测性能 | Pipeline 异步化 + ONNX Runtime 优化 | ✅ 已完成 |
| P1 | 识别性能 | 自适应调度 + 匹配早停 + 人脸对齐 | ✅ 已完成 |

### v3 任务分解

#### 1. 模型更换（✅ 已完成）

- [x] ✅ SCRFD 深度学习人脸检测器（`SCRFDModel.java`，~380行）
- [x] ✅ MobileFaceNet 轻量模型支持（128维 embedding，自动检测维度）
- [x] ✅ ONNX Runtime 优化配置（ALL_OPT + intraOpNumThreads）
- [x] ✅ 双模型策略：SCRFD 优先 → Haar 回退；MobileFaceNet 优先 → ArcFace 回退

#### 2. 人物档案优化（⏳ 待完成）

- [ ] ⏳ **[P0]** 人脸绑定优化（解决序号绑定问题）
  - 使用 embedding hash 作为人脸唯一标识
  - 修改 `facePersonMap` 使用 hash 而非 faceNum 作为 key
  - 修改 `faceEarHistories` 和 `faceFatigueIndices` 使用 hash 作为 key
  - 每帧重新匹配人员并更新疲劳数据
  - **负责人**：coder 李
  - **预计工作量**：1 天

- [ ] ⏳ **[P0]** 多角度 embedding 存储
  - `person_embeddings` 子表：每人可存 3~5 个角度的 embedding
  - 注册流程增强：引导用户转动头部采集多角度样本
  - 识别逻辑优化：取所有 embedding 的最高相似度
  - **负责人**：coder 李
  - **预计工作量**：2 天

- [ ] ⏳ **[P0]** 人脸注册交互改造
  - 左键点击人脸卡片直接新建档案（无需进入设置面板）
  - 注册时自动缓存当前帧 embedding
  - 工号/姓名查重机制（硬拦截+软确认）
  - **负责人**：designer 樊
  - **预计工作量**：1 天

- [ ] ⏳ **[P1]** 档案管理 UI 增强
  - 人员列表显示人脸数量和质量评分
  - 支持删除单个角度的 embedding
  - 批量导入/导出人脸数据
  - **负责人**：ppter 沈
  - **预计工作量**：1 天

#### 3. 历史会话优化（⏳ 待完成）

- [ ] ⏳ **[P0]** 多人会话关联（解决只关联最后一人问题）
  - Session 添加 `personIds` 字段（List<Long>）
  - 每次识别到新人员时，添加到 `personIds` 列表
  - 会话结束时，记录所有识别到的人员
  - 支持按人员筛选会话记录
  - **负责人**：coder 李
  - **预计工作量**：1 天

- [ ] ⏳ **[P0]** 会话统计增强
  - 历史会话详情图表（疲劳指数曲线、眨眼次数、哈欠次数）
  - 会话对比功能（不同时间段的疲劳趋势）
  - 统计数据导出（CSV/JSON）
  - **负责人**：designer 樊
  - **预计工作量**：1.5 天

- [ ] ⏳ **[P1]** 数据导出优化
  - 支持按日期范围筛选导出
  - 支持按人员批量导出
  - 导出文件自动命名（含日期+人员信息）
  - **负责人**：coder 李
  - **预计工作量**：0.5 天

- [ ] ⏳ **[P1]** 数据库性能优化
  - 历史记录分页查询（避免一次性加载全部数据）
  - 索引优化（person_id, session_id, timestamp）
  - 定期清理过期数据（可配置保留天数）
  - **负责人**：coder 李
  - **预计工作量**：1 天

#### 4. 部署优化（⏳ 待完成）

- [ ] ⏳ **[P0]** Docker 镜像优化
  - PostgreSQL 镜像改为 `postgres:16-alpine`（~80MB → ~380MB）
  - 新增 healthcheck 和资源限制
  - 性能参数调优（shared_buffers, work_mem 等）
  - **负责人**：coder 李
  - **预计工作量**：0.5 天

- [ ] ⏳ **[P1]** 打包改进
  - Fat Jar 瘦身（排除非当前平台原生库）
  - MSI 安装包集成最新优化
  - 自动更新检查机制
  - **负责人**：designer 樊
  - **预计工作量**：1 天

- [ ] ⏳ **[P1]** 配置管理优化
  - 配置文件版本管理（兼容旧版本配置）
  - 首次启动向导（引导用户完成初始配置）
  - 配置项分组和说明文档
  - **负责人**：designer 樊
  - **预计工作量**：1 天

#### 5. 检测与识别性能（✅ 已完成）

- [x] ✅ Pipeline 异步化（ArcFace 识别放入独立线程）
- [x] ✅ 视线估计头部姿态补偿（k=0.4）
- [x] ✅ 哈欠检测自适应 MAR 基线
- [x] ✅ EAR 阈值机制简化（删除冗余代码~80行）
- [x] ✅ 质量评估阈值放宽（有效帧率+10~15%）
- [x] ✅ 识别频率自适应调度（未识别3帧/次，稳定后30帧/次）
- [x] ✅ 匹配早停（相似度>0.90时立即返回）
- [x] ✅ 人脸对齐预处理（仿射变换到ArcFace标准模板）

### v3 里程碑

| 里程碑 | 日期 | 目标 |
|--------|------|------|
| M1 | 07-25 | 模型更换完成，检测识别性能优化完成，人脸绑定优化完成 |
| M2 | 07-26 | 人物档案优化完成，历史会话优化完成，多人会话关联完成 |
| M3 | 07-27 | 部署优化完成，集成测试通过，v3 发布 |

### v3 与 v2 的主要差异

| 特性 | v2 | v3 |
|------|----|----|
| 人脸检测 | Haar 级联（3次扫描） | SCRFD 深度学习（优先）+ Haar 回退 |
| 人脸识别 | ArcFace 512维（130MB） | MobileFaceNet 128维（优先）+ ArcFace 回退 |
| 人脸绑定 | 序号绑定（faceNum） | embedding hash 绑定（唯一标识） |
| 多角度识别 | 单角度 embedding | 3~5 角度 embedding，取最高相似度 |
| 注册方式 | 设置面板注册 | 卡片点击直接注册 |
| 会话关联 | 只关联最后一人 | 记录所有识别到的人员 |
| 会话统计 | 基础统计 | 详细图表+对比+导出 |
| Docker | postgres:16（~380MB） | postgres:16-alpine（~80MB） |
| Pipeline | 串行处理 | 异步化（检测+识别并行） |

---

## 四、D4 里程碑：v1 发布（✅ 已完成 07-11）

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

### 已完成任务清单（D1–D4：07-08~07-11）

#### 核心功能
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

#### UI 功能
- [x] 眼部关键点叠加层（薄荷/海雾紫轮廓）
- [x] 齿轮设置面板（SettingsDialog）
- [x] 系统托盘后台运行（SystemTrayManager）
- [x] 运行时长底部状态栏
- [x] 异常状态提示（无人脸时）

#### 打包与配置
- [x] Fat Jar 打包验证
- [x] config.json 配置格式
- [x] AppConfig 热加载
- [x] 应用图标设置

---

## 四、第一阶段：稳定性打磨（D5–D7）

> **目标**：修复端到端测试发现的关键问题，补齐核心体验短板。

### D5（07-12）✅ 已完成

| 角色 | 完成事项 |
|------|----------|
| designer 樊 | ✅ 遮挡提示优化（"请勿遮挡人脸"）；✅ 离线演示模式（FrameSource 抽象 + VideoFileService + 设置面板切换） |
| coder 李 | ✅ 修复半手遮脸眼部置信度过滤；✅ 修复抬头/低头 Z 值/索引验证；✅ 默认启用自动曝光 |
| ppter 沈 | ✅ 真机体验 |

**任务明细：**

- [x] ✅ **[P1]** 遮挡提示优化：摄像头前有遮挡物时显示"请勿遮挡人脸"（designer 樊）
- [x] ✅ **[P1]** 离线演示模式：FrameSource 抽象 + VideoFileService + 设置面板切换（designer 樊）
- [x] ✅ **[P1]** 修复半手遮脸眼部置信度过滤（coder 李）
- [x] ✅ **[P1]** 修复抬头/低头 Z 值/索引验证（coder 李）
- [x] ✅ **[P2]** 默认启用自动曝光（coder 李）
- [x] ✅ 真机体验（ppter 沈）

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

**任务明细：**

- [x] ✅ D7 编译修复 + 音频截取优化 + 视频切换修复（designer 樊 + coder 李）

### D7（07-14）✅ 已完成

| 角色 | 任务 | 状态 |
|------|------|------|
| designer 樊 | ✅ 回归测试：光照/角度/遮挡场景全面复测；✅ 拓展功能技术方案设计；✅ 重新启用 D6 眼部位置校验；✅ 部署问题检测（config.json 缺失段 + models 路径）；✅ 个人档案名称显示修复 | ✅ 已完成 |
| coder 李 | ✅ 软件单体式重构；✅ config 首次启动生成；✅ Fat Jar 瘦身（排除移动端平台）；✅ JavaFX 警告 Bug 修复；✅ D6 交互问题修复（#1/#2/#3） | ✅ 已完成 |
| ppter 沈 | ⏳ 整理用户手册反馈，补充遗漏截图 → 移至 D12 | ✅ D12 已完成 |

**任务明细：**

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

**D7 代码审查发现的部署问题（已修复）：**

| # | 问题 | 负责人 | 状态 |
|---|------|--------|------|
| 1 | config.json 默认生成缺少关键配置段 | 樊 | ✅ 已修复 |
| 2 | models 文件夹不存在时人脸识别功能失效 | 樊 | ✅ 已修复 |

---

## 五、第二阶段：拓展功能开发（D8–D14）

> **目标**：并行推进三个拓展方向，D14 完成全部代码开发。

### D8–D10：拓展一 — 云端智能体 API（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D8**（07-15） | ✅ AgentClient 抽象层 + OpenAiCompatibleProvider + 异步调用 | ✅ 超时/重试机制 | — |
| **D9**（07-16） | ✅ 设置面板配置 + adviceBar 展示 | ✅ secrets.properties | — |
| **D10**（07-17） | ✅ 全部完成 | ✅ 全部完成 | ✅ 用户手册补充 API 配置说明 |

**任务明细：**

- [x] ✅ AgentClient 抽象层设计（AgentProvider + OpenAiCompatibleProvider）
- [x] ✅ API Key 安全存储（secrets.properties）
- [x] ✅ 异步调用（CompletableFuture + 单线程池）
- [x] ✅ 设置面板新增云端智能体配置
- [x] ✅ 界面展示智能体回复（底部 adviceBar）
- [x] ✅ 超时/重试机制完善（OpenAiCompatibleProvider: MAX_RETRIES=2, TIMEOUT=30s）
- [x] ✅ 用户手册补充 API 配置说明（ppter 沈，D10/07-17）

### D8–D10：拓展三 — 数据库存储（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D8**（07-15） | ✅ PostgreSQL 选型；✅ JDBC 依赖（HikariCP）；✅ docker-compose；✅ H2 降级；✅ 容器启动验证 | — | — |
| **D9**（07-16） | ✅ 核心集成：Session/Record 持久化 + 人脸识别激活 + 人脸库管理 UI | ✅ FaceDataRepository DAO | — |
| **D10**（07-17） | ✅ 识别到的人 → 自动关联历史记录 | ✅ 批量写入优化（每 30 帧 flush） | ✅ 数据隐私与导出说明文档 |

**任务明细：**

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

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D8**（07-15） | ✅ FaceNet/ArcFace ONNX 选型 + embedding 提取 + FaceRecognitionService + PersonRegistry | — | — |
| **D9**（07-16） | ✅ detectAndRecognize() + 余弦相似度比对；✅ NHWC/NCHW 修复；✅ ArcFace 模型下载；✅ 监测卡片「人名」替代 #N | — | ✅ 用户手册人脸识别章节 |

**任务明细：**

- [x] ✅ FaceNet/ArcFace ONNX 选型 + embedding 提取（designer 樊，D8/07-15）
- [x] ✅ FaceRecognitionService + PersonRegistry（designer 樊，D8/07-15）
- [x] ✅ detectAndRecognize() + 余弦相似度比对（designer 樊，D9/07-16）
- [x] ✅ NHWC/NCHW 输入格式修复（designer 樊，D9/07-16）
- [x] ✅ ArcFace 模型文件下载（`models/arcface.onnx`，~130MB）
- [x] ✅ 监测卡片「人名」替代 #N + 个人档案名称联动（designer 樊，D9/07-16）
- [x] ✅ 设置面板人脸库管理 UI（人员列表显示人脸状态，支持从照片注册/删除人脸）
- [x] ✅ 用户手册人脸识别章节（ppter 沈，D9/07-16）

### D10：核心单元测试 + 项目进度报告（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D10**（07-17） | — | ✅ 核心单元测试补充（100 tests 全部通过） | ✅ **项目进度报告完成 + 线上讲解** |

**任务明细：**

- [x] ✅ **[P1]** 核心单元测试补充：100 tests 全部通过（coder 李）
  - FatigueJudgeTest（13 tests）+ LandmarkValidatorTest（28 tests）+ EarCalculatorTest（27 tests）+ DetectionPipelineTest（6 tests）+ D6EyeLockingTest（26 tests）

### D11：OCP 开闭原则重构（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D11**（07-18） | ✅ **OCP 开闭原则重构**（12 个新文件 + 5 个修改文件，消除 God Class） | ✅ 配合重构（AlarmService/FaceDetectorService/AgentClient） | — |

**任务明细：**

- [x] ✅ **[P1]** OCP 开闭原则重构：消除 God Class + 可插拔扩展点（designer 樊）
  - 新增 12 个文件：lifecycle/（Lifecycle, Resettable, ServiceRegistry）+ alarm/（AlarmHandler, SoundAlarmHandler, AlarmService）+ detection/（FaceDetectionModel, MediaPipeFaceMeshModel）+ agent/（AgentProviderFactory, OpenAiProviderFactory, PromptBuilder, DefaultPromptBuilder）
  - 修改 5 个文件：FatigueState, FaceDetectorService, AgentClient, MainController, module-info
  - 删除 1 个文件：旧 AlarmService.java
- [x] ✅ 配合重构（coder 李）：AlarmService/FaceDetectorService/AgentClient 重构配合

**D11 OCP 重构完成记录：**

| 模块 | 新增文件 | 职责 |
|------|---------|------|
| `service.lifecycle` | Lifecycle.java, Resettable.java, ServiceRegistry.java | 服务生命周期管理 |
| `service.alarm` | AlarmHandler.java, SoundAlarmHandler.java, AlarmService.java | Handler 链模式告警分发 |
| `service.detection` | FaceDetectionModel.java, MediaPipeFaceMeshModel.java, SCRFDModel.java | 人脸检测模型抽象（SCRFD 500M 为主区域检测器，MediaPipe Face Mesh 为关键点引擎） |
| `service.agent` | AgentProviderFactory.java, OpenAiProviderFactory.java, PromptBuilder.java, DefaultPromptBuilder.java | AI 提供者工厂 + 提示词构建 |

**OCP 扩展场景（重构后）：**

| 新增功能 | 操作 | 需修改现有代码 |
|---------|------|--------------|
| 新增告警渠道（短信/振动/推送） | 创建 `XxxAlarmHandler implements AlarmHandler` | **无** |
| 换用更优检测器（如 YOLO-Face） | 创建 `XxxFaceModel implements FaceDetectionModel` 注入 `FaceDetectorService`（SCRFD 500M 已作为主检测器实现，可随时替换） | **无** |
| 新增 AI 提供者（本地 LLM） | 创建 `XxxProviderFactory implements AgentProviderFactory` | **无** |
| 定制提示词策略 | 创建 `XxxPromptBuilder implements PromptBuilder` | **无** |

### D12–D16：收尾 + 工业级改造（🔄 进行中）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D12**（07-19） | ✅ **日志系统改造 + 全局异常处理**；✅ 端到端回归测试（38项/74%通过率） | ✅ **测试覆盖率提升**；✅ 三拓展 Bug 修复；✅ **代码质量工具**；✅ **赛博霓虹 Bug 修复** | ✅ 整理用户手册反馈+补充截图+更新全部文档 |
| **D13**（07-20） | ✅ **拓展功能实现**：MAR/头部姿态/虹膜追踪/眉距 Z深度 5 大新特征；✅ 辅助信号增强眼眶绘制稳定性；✅ 哈欠信号接入 FatigueJudge；✅ 多脸 pitch 污染修复；✅ 亮度滑块配置污染修复 | — | — |
| **D14**（07-21） | ✅ **v2 发布完成**（fat jar 重新打包、配置完整性检查、docs 全面更新） | — | — |

#### D12 工业级改造 + 收尾（07-19）✅ 已完成

**任务明细：**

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

#### D13 拓展功能实现（07-20）✅ 已完成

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

**任务明细：**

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

##### Fix 1: 多脸 pitch 互相污染
- `prevPitchRatio`/`prevPitchDirection` 类级字段导致边缘脸突变污染主脸时序状态
- `FaceDetectorService.assessQuality()` — 边缘裁剪脸跳过 pitchJump 检查及状态更新
- `VideoRenderer.drawEyeLandmarks()` — 辅助校验仅应用于主脸

##### Fix 2: 亮度滑块配置污染
- `AppConfig.getCameraBrightness()` 返回合并值（manual + autoExposureAdjustment）
- 新增 `getManualBrightness()`；`DetectionPanel.loadFromConfig()` 使用它读取

##### Fix 3: 个人档案 UI 修复（07-20）

| 文件 | 修复内容 | 负责人 |
|------|----------|--------|
| `ProfilePanel.java:209` | `sessionHintLabel` 创建后未添加到 UI → 添加到 `sessionsTabContent` | designer 樊 |
| `ProfilePanel.java:514-519` | 导出 CSV 时未选中人员静默返回 → 添加警告 Alert | designer 樊 |
| `ProfilePanel.java:326` | 创建人员弹窗缺少 `settings-dialog` CSS 类 → 补齐 | designer 樊 |
| `SessionDetailDialog.java:34` | 会话详情弹窗缺少 `settings-dialog` CSS 类 → 补齐 | designer 樊 |

**修复任务明细：**

- [x] ✅ **多脸 pitch 污染修复**:
  - [x] ✅ 边缘裁剪脸跳过 pitchJump 时序检查
  - [x] ✅ 辅助信号（yaw/眉距/俯仰）仅应用于主脸
- [x] ✅ **亮度滑块配置污染修复**:
  - [x] ✅ AppConfig 新增 getManualBrightness() 返回原始手动值
  - [x] ✅ DetectionPanel.loadFromConfig() 使用 getManualBrightness()

**11 commits, 3 new files, 9 modified files, 254 tests PASSED, BUILD SUCCESS**

#### D14（07-21）✅ v2 发布完成

**任务明细：**

- [x] ✅ **v2 发布完成**（designer 樊）：fat jar 已重新打包、配置完整性检查通过、docs 全面更新

---

## 六、第三阶段：答辩冲刺（D17–D20）✅ 已完成

> **目标**：打磨呈现质量，全员通过终验答辩。
>
> **答辩核心**：ppter 沈（上台答辩，负责与班级文档交互）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D17**（07-22） | ✅ 答辩话术整理 | ✅ 关键代码加注释 | ✅ 制作最终版 PPT |
| **D18**（07-23） | ✅ 预演答辩 + 模拟 Q&A | ✅ 最终回归测试 | ✅ 排练演讲，控制 8 分钟内 |
| **D19**（07-24） | ✅ 准备 Q&A 应答材料 | ✅ 两台电脑环境准备 | ✅ 打印用户手册 |
| **D20**（07-25） | ✅ 设备检查，备用方案确认 | ✅ 检查打包产物完整性 | ✅ 确认 PPT、视频、文档齐全 |
| **D20 终验** | ✅ 技术问题解答 | ✅ 现场演示 | 🎯 **上台答辩** |

**任务明细：**

- [x] ✅ 答辩话术整理
- [x] ✅ 关键代码加注释
- [x] ✅ 制作最终版 PPT
- [x] ✅ 预演答辩 + 模拟 Q&A
- [x] ✅ 最终回归测试
- [x] ✅ 排练演讲（8 分钟内）
- [x] ✅ 打印用户手册
- [x] ✅ 设备检查，备用方案确认
- [x] ✅ 终验答辩

---

## 七、拓展技术要点

### 拓展一：云端智能体（已完成）
- 抽象 `AgentProvider` 接口，默认 `OpenAiCompatibleProvider`
- 上下文裁剪：仅传 EAR/状态摘要，不上传原始视频帧
- 调用失败不影响本地预警

### 拓展二：人脸识别（已完成）
- ArcFace ONNX 模型，512 维 embedding，余弦相似度比对阈值 0.6
- 与 `DetectionPipeline` 串联：先检测 → 再识别
- 监测卡片已识别人脸显示姓名，未识别显示「人脸 #N」

### 拓展三：数据库（已完成）
- PostgreSQL 16 本地/容器部署，敏感数据不出本机
- H2 文件数据库降级方案（PostgreSQL 不可用时自动切换，数据持久化到本地文件）
- embedding 用 `bytea` 存储，首次启动自动建表
- 异步批量写入（每 30 帧 flush），不拖慢 15fps 管线

---

## 八、阻塞项

| 优先级 | 任务 | 负责人 | 状态 |
|--------|------|--------|------|
| P2 | 录制 v2 演示视频 | 沈 | ✅ 已完成 |
| P2 | 整理用户手册反馈，补充遗漏截图 | 沈 | ✅ D12 已完成 |
| P2 | 回归测试：光照/角度/遮挡场景全面复测 | 全员 | ✅ 已完成（74%通过率，10项待后续修复） |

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

---

## 九、贡献指南

### 开发工作流

1. 从 `develop` 分支切出特性 / 修复分支。
2. 编码并补充必要的 Javadoc 与单元测试。
3. 本地验证：`mvn clean compile` 与 `mvn test` 均通过。
4. 若修改了接口、配置项或 UI，同步更新相关文档（README / 用户手册 / spec.md / task.md）。
5. 在 `CHANGELOG.md` 顶部追加一条变更记录。
6. 提交（遵循提交信息规范）并发起 Pull Request 到 `develop`。
7. 至少一名其他成员 Code Review 通过后合并。

### 编码规范

- **语言与版本**：Java 17，避免使用高于 17 的语法特性；源文件统一 UTF-8 编码。
- **包结构**：严格使用 `com.fatigue.{controller, service, model, config, db, util, exception}`。
- **日志**：统一使用 SLF4J + Logback，禁止 `System.out.println`。
- **命名**：类名 `PascalCase`，方法 / 变量 `camelCase`，常量 `UPPER_SNAKE_CASE`。
- **注释与文档**：公开类 / 方法写 Javadoc；关键算法注明负责人【樊】/【李】。
- **资源管理**：JavaCV / ONNX 原生对象必须 `close()` / `release()`，禁止持有悬挂指针。
- **线程模型**：摄像头采集在独立线程，UI 更新统一通过 `Platform.runLater()`。
- **格式化**：缩进 4 空格，行宽 120 字符，Spotless 自动格式化。

### 分支策略

| 分支 | 用途 |
|------|------|
| `main` | 稳定可发布版本，仅通过 PR 从 `develop` 合并 |
| `develop` | 集成开发分支，所有特性最终汇入此处 |
| `feature/xxx` | 新功能，从 `develop` 切出 |
| `fix/xxx` | Bug 修复，从 `develop` 切出 |
| `docs/xxx` | 文档更新，纯文档变更 |

### 提交信息规范

```
<type>(<scope>): <subject>
```

| type | 含义 |
|------|------|
| `feat` | 新功能 |
| `fix` | Bug 修复 |
| `docs` | 文档变更 |
| `refactor` | 重构（不改变外部行为） |
| `test` | 新增 / 修改测试 |
| `style` | 代码格式（不影响逻辑） |
| `chore` | 构建 / 依赖 / 杂项 |

示例：

```
feat(service): 新增多人脸 detectAll 推理
fix(detector): 修复 RectVector 原生指针悬挂导致的 JVM 崩溃
docs(readme): 补充安装步骤与使用示例
```

### 代码质量工具

| 工具 | 版本 | 用途 | 命令 |
|------|------|------|------|
| SpotBugs | 4.8.5.0 | 字节码静态分析，检测 Bug 模式 | `mvn spotbugs:check` |
| PMD | 3.23.0 (PMD 7.0.0) | 源码级静态分析 | `mvn pmd:check` |
| Spotless | 2.43.0 | 代码格式化（Eclipse JDT） | `mvn spotless:apply` |

配置文件：
- `config/pmd/pmd-ruleset.xml` — PMD 自定义规则集
- `config/spotless/eclipse-java-formatter.xml` — Eclipse 格式化配置（4 空格缩进，120 字符行宽）

---

**编制人**：designer 樊  
**最后更新**：2026-07-24（v3）
