# 任务清单 · 人物疲劳监测系统

> 最后更新：2026-07-16
>
> ✅ 已完成 | 🔄 进行中 | ⏳ 待完成 | ⬜ 未开始

---

## 一、v1 已完成任务（D1-D4）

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

### D5（今天）

- [x] ✅ 代码审查 — 审查近期新增代码（自适应 EAR、质量评估、自动曝光、通知弹窗、云端智能体等），发现 5 个潜在问题（见 CHANGELOG）
- [x] ✅ 根据测试结果微调阈值（coder 李已完成）
- [x] ✅ 端到端实测：不同光照/不同人脸/不同角度
- [x] ✅ 真机体验记录交互问题（发现 5 个问题，详见 交互问题记录_樊.md）
- [x] ✅ **[P2]** JavaFX "Unsupported JavaFX configuration" 警告修复（coder 李）

### D6

- [x] ✅ **[P1]** 人脸识别稳定性修复：半手遮脸时模型错误猜测眼部位置 → 需增加眼部关键点置信度过滤（coder 李）
- [x] ✅ **[P1]** 抬头/低头关键点误跳修复：抬头跳到鼻孔、低头跳到额头 → 需增加 Z 值/关键点索引验证（coder 李）
- [x] ✅ **[P1]** 离线演示模式：支持从视频文件加载（无摄像头时），设置面板增加视频文件选择（designer 樊）
- [x] ✅ **[P2]** 遮挡提示优化：摄像头前有遮挡物时显示"请勿遮挡人脸"提示，而非仅显示"暂无检测到人脸"（designer 樊）
- [x] ✅ **[P2]** 默认配置优化：自动曝光默认启用，改善不同光照下的开箱体验（coder 李）
- [ ] 🔄 录制第一阶段演示视频（ppter 沈）

### D7

- [ ] ⬜ 阶段审查：确认 D6 修复的 Bug 均已验证通过
- [ ] 🔄 回归测试：光照/角度/遮挡场景全面复测（发现问题：仰视/俯视误跳、半边脸脱离、鼻孔误检）
- [ ] ⬜ 拓展功能技术方案设计
- [x] ✅ 软件单体式重构（coder 李）
- [x] ✅ config 首次启动生成（已验证 AppConfig.generateDefaultConfig() 自动生成完整默认配置）
- [x] ✅ **[P1]** 重新启用 D6 眼部位置校验（EarCalculator 恢复三项位置校验并联展开度检查），缓解仰视跳鼻孔/俯视跳额头/鼻孔误检（待真机复测验证）
- [x] ✅ **[P2]** Fat Jar 瘦身：pom.xml shade 排除 android 等移动端平台原生库（体积进一步缩减，待重新打包测量）
- [x] ✅ **[feat]** 个人档案名称联动：DetectionPipeline 对所有脸识别 + PipelineResult.faceIdentities + 监测卡片已识别显示姓名（#N 改为人名）
- [ ] ⬜ 整理用户手册反馈
- [ ] 🔄 **[P1]** 修复 config.json 默认生成缺少关键配置段（coder 李）— AppConfig.java:482 → generateDefaultConfig() 缺少 database/notification/agent/window.closeBehavior/alarm.trimStart/trimEnd 等配置段
- [ ] 🔄 **[P1]** 修复 models 文件夹不存在时人脸识别功能失效（coder 李）— FaceRecognitionService.java:457 → resolveProjectFile() 从 jar 运行时找不到 models 文件夹，导致人脸注册/识别功能全部不可用

---

## 三、D8-D16 拓展功能

### 拓展一：云端智能体 API

- [x] ✅ AgentClient 抽象层设计（AgentProvider + OpenAiCompatibleProvider）
- [x] ✅ API Key 安全存储（secrets.properties）
- [x] ✅ 异步调用（CompletableFuture + 单线程池）
- [x] ✅ 设置面板新增云端智能体配置
- [x] ✅ 界面展示智能体回复（底部 adviceBar）
- [x] ✅ 超时/重试机制完善（OpenAiCompatibleProvider: MAX_RETRIES=2, TIMEOUT=30s）
- [x] ✅ 用户手册补充 API 配置说明（ppter 沈，D10）

### 拓展三：数据库存储

- [x] ✅ PostgreSQL 选型与依赖（designer 樊）
- [x] ✅ docker-compose 配置（designer 樊）
- [x] ✅ H2 内存数据库降级方案（designer 樊）
- [x] ✅ PostgreSQL 容器启动验证（designer 樊，D10）
- [x] ✅ 表结构设计 persons/sessions/records（coder 李，D11）
- [x] ✅ FaceDataRepository DAO（coder 李，D12）
- [x] ✅ 个人档案/历史记录面板（designer 樊，D12）
- [x] ✅ 批量写入优化（每30帧定期flush + shutdown时flush剩余）
- [x] ✅ 数据隐私与导出说明文档（ppter 沈，D13）

### 拓展二：人脸识别

- [x] ✅ FaceNet/ArcFace ONNX 选型（designer 樊，D11）
- [x] ✅ embedding 提取（designer 樊，D11）
- [x] ✅ detectAndRecognize() + 余弦相似度比对（designer 樊，D12）
- [x] ✅ PersonRegistry 人脸注册管理（designer 樊，D13）
- [x] ✅ ArcFace 模型文件下载（`models/arcface.onnx`，~130MB）
- [x] ✅ NHWC/NCHW 输入格式修复（模型实际期望 NHWC，原代码误用 NCHW）
- [x] ✅ 设置面板人脸库管理 UI（人员列表显示人脸状态，支持从照片注册/删除人脸）
- [x] ✅ 用户手册人脸识别章节（ppter 沈，D14）

### D15-D16 联调收尾

- [ ] ⬜ 端到端回归测试
- [ ] ⬜ 三拓展 Bug 修复
- [ ] ⬜ v2 发布
- [ ] ⬜ 录制 v2 演示视频

---

## 四、D17-D20 答辩冲刺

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
| 数据隐私与导出说明_疲劳监测系统.md | 数据隐私与导出说明 | 沈 |
| 班级下发文档 | 与班级要求相关的文档交互 | 沈 |
