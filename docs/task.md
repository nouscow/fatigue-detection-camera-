# 任务清单 · 人物疲劳监测系统

> 最后更新：2026-07-18
>
> ✅ 已完成 | 🔄 进行中 | ⏳ 待完成 | ⬜ 未开始

---

## 一、v1 已完成任务（D1-D4）✅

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

## 二、D5-D7 稳定性打磨

### D5 ✅ 已完成

- [x] ✅ 代码审查 — 审查近期新增代码（自适应 EAR、质量评估、自动曝光、通知弹窗、云端智能体等），发现 5 个潜在问题（见 CHANGELOG）
- [x] ✅ 根据测试结果微调阈值（coder 李已完成）
- [x] ✅ 端到端实测：不同光照/不同人脸/不同角度
- [x] ✅ 真机体验记录交互问题（发现 5 个问题，详见 交互问题记录_樊.md）
- [x] ✅ **[P2]** JavaFX "Unsupported JavaFX configuration" 警告修复（coder 李）

### D6 ✅ 已完成

- [x] ✅ **[P1]** 人脸识别稳定性修复：半手遮脸时模型错误猜测眼部位置 → 需增加眼部关键点置信度过滤（coder 李）
- [x] ✅ **[P1]** 抬头/低头关键点误跳修复：抬头跳到鼻孔、低头跳到额头 → 需增加 Z 值/关键点索引验证（coder 李）
- [x] ✅ **[P1]** 离线演示模式：支持从视频文件加载（无摄像头时），设置面板增加视频文件选择（designer 樊）
- [x] ✅ **[P2]** 遮挡提示优化：摄像头前有遮挡物时显示"请勿遮挡人脸"提示，而非仅显示"暂无检测到人脸"（designer 樊）
- [x] ✅ **[P2]** 默认配置优化：自动曝光默认启用，改善不同光照下的开箱体验（coder 李）
- [ ] ⬜ ~~录制第一阶段演示视频~~ → 改为 D16 录制 v2 演示视频（ppter 沈）

### D7 全部完成 ✅

- [x] ✅ 阶段审查：确认 D6 修复的 Bug 均已验证通过
- [x] ✅ 回归测试：光照/角度/遮挡场景全面复测（发现问题：仰视/俯视误跳、半边脸脱离、鼻孔误检，见 regression-test-checklist.md）
- [x] ✅ 拓展功能技术方案设计
- [x] ✅ 软件单体式重构（coder 李）
- [x] ✅ config 首次启动生成（已验证 AppConfig.generateDefaultConfig() 自动生成完整默认配置）
- [x] ✅ **[P1]** 重新启用 D6 眼部位置校验（EarCalculator 恢复三项位置校验并联展开度检查），缓解仰视跳鼻孔/俯视跳额头/鼻孔误检
- [x] ✅ **[P2]** Fat Jar 瘦身：pom.xml shade 排除 android 等移动端平台原生库
- [x] ✅ **[feat]** 个人档案名称联动：DetectionPipeline 对所有脸识别 + PipelineResult.faceIdentities + 监测卡片已识别显示姓名（#N 改为人名）
- [x] ✅ **[feat]** 集成回归测试修复 — P0鼻孔误检/P1仰俯视跳点/P2轮廓框脱离（`a47ef91`）
- [x] ✅ **[P1]** 修复 config.json 默认生成缺少关键配置段（designer 樊）
- [x] ✅ **[P1]** 修复 models 文件夹不存在时人脸识别功能失效（designer 樊）

---

## 三、D8-D16 拓展功能

### 拓展一：云端智能体 API ✅ 已完成

- [x] ✅ AgentClient 抽象层设计（AgentProvider + OpenAiCompatibleProvider）
- [x] ✅ API Key 安全存储（secrets.properties）
- [x] ✅ 异步调用（CompletableFuture + 单线程池）
- [x] ✅ 设置面板新增云端智能体配置
- [x] ✅ 界面展示智能体回复（底部 adviceBar）
- [x] ✅ 超时/重试机制完善（OpenAiCompatibleProvider: MAX_RETRIES=2, TIMEOUT=30s）
- [x] ✅ 用户手册补充 API 配置说明（ppter 沈，D10）

### 拓展三：数据库存储 ✅ 已完成

- [x] ✅ PostgreSQL 选型与依赖（designer 樊）
- [x] ✅ docker-compose 配置（designer 樊）
- [x] ✅ H2 内存数据库降级方案（designer 樊）
- [x] ✅ PostgreSQL 容器启动验证（designer 樊，D10）
- [x] ✅ 表结构设计 persons/sessions/records（coder 李，D11）
- [x] ✅ FaceDataRepository DAO（coder 李，D12）
- [x] ✅ 个人档案/历史记录面板（designer 樊，D12）
- [x] ✅ 批量写入优化（每30帧定期flush + shutdown时flush剩余）
- [x] ✅ 数据隐私与导出说明文档（ppter 沈，D13）

### 拓展二：人脸识别 ✅ 已完成

- [x] ✅ FaceNet/ArcFace ONNX 选型（designer 樊，D11）
- [x] ✅ embedding 提取（designer 樊，D11）
- [x] ✅ detectAndRecognize() + 余弦相似度比对（designer 樊，D12）
- [x] ✅ PersonRegistry 人脸注册管理（designer 樊，D13）
- [x] ✅ ArcFace 模型文件下载（`models/arcface.onnx`，~130MB）
- [x] ✅ NHWC/NCHW 输入格式修复（模型实际期望 NHWC，原代码误用 NCHW）
- [x] ✅ 设置面板人脸库管理 UI（人员列表显示人脸状态，支持从照片注册/删除人脸）
- [x] ✅ 用户手册人脸识别章节（ppter 沈，D14）
- [x] ✅ 摄像头识别结果列表显示个人档案名称（`a8b2220`）

### D15-D16 联调收尾

- [x] ✅ **[P1]** OCP 开闭原则重构：消除 God Class + 可插拔扩展点（12 个新文件，5 个修改文件，0 个源代码修改需追加新功能）（designer 樊，07-18）
- [x] ✅ **[P1]** 核心单元测试补充：100 tests 全部通过（FatigueJudge/LandmarkValidator/EarCalculator/DetectionPipeline）（coder 李，07-17）
- [x] ✅ 闭眼检测失效修复：伪闭眼 EAR 注入 + 遮挡提示优先级修正（coder 李，07-16）
- [x] ✅ 部署问题检测与记录（designer 樊，07-16）
- [x] ✅ 个人档案名称显示修复（designer 樊，07-16）
- [ ] ⬜ v2 发布
- [ ] ⬜ 录制 v2 演示视频（ppter 沈）

### D17+：UI 切换功能（新增）

- [ ] ⏳ **[P1] UI 切换功能实现**（coder 李）
  - SettingsDialog 新增主题切换下拉框/开关
  - MainController 读取选择后动态切换 CSS
  - 支持至少 2 套主题（当前暖色调/薰衣草 + 新主题）
  - config.json 新增 `ui.theme` 字段持久化
- [ ] ⏳ **[P2] UI 切换配色设计**（ppter 沈）
  - 设计新主题配色方案（色板、状态色、背景色、文字色）
  - 输出配色文档（色值表 + 效果预览）
  - 确保与现有薄荷/浅琥珀/珊瑚粉三态兼容

---

## 四、D17-D20 答辩冲刺 ⬜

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

> 基于 2026-07-18 更新

### 代码统计

| 指标 | 数量 |
|------|------|
| Java 源文件（main） | 53 个（含 OCP 重构新增 12 个） |
| Java 测试文件 | 4 个（EarCalculatorTest + D6EyeLockingTest + FatigueJudgeTest + LandmarkValidatorTest + DetectionPipelineTest） |
| 当前分支 | `develop` |
| 测试总数 | 100 tests（全部通过） |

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
| 眼部位置校验 | ✅ 已完成 | D6三项位置校验已重新启用，缓解仰视跳鼻孔/俯视跳额头/鼻孔误检 |
| 配置完整性 | ✅ 已完成 | generateDefaultConfig() 已补充所有缺失配置段 |
| 模型路径兼容 | ✅ 已完成 | resolveProjectFile() 已修复 |
| OCP 重构 | ✅ 已完成 | 12 个新文件 + 5 个修改文件，追加新功能无需修改源代码 |
| 单元测试 | ✅ 已完成 | 100 tests，核心模块全覆盖 |
| **UI 切换功能** | ⏳ 待开始 | coder 李（实现）+ ppter 沈（配色设计） |

### 当前待办（按优先级）

| 优先级 | 任务 | 负责人 |
|--------|------|--------|
| **P1** | **UI 切换功能实现** | **coder 李** |
| P2 | **UI 切换配色设计** | **ppter 沈** |
| P2 | 录制 v2 演示视频 | ppter 沈 |
| P2 | 整理用户手册反馈 | ppter 沈 |
| P2 | 回归测试复测 | 全员 |
