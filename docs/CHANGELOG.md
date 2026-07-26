# 团队协作日志（CHANGELOG）

> 本文件记录项目的重要变更、团队决策和技术踩坑，供三人协作时参考。
> 每次提交代码前请在此追加一条记录。

---
## 2026-07-24 · v3 方案拟定

## 2026-07-24 · 阶段四 Part C：config 包单元测试补全（AppConfigTest + ThemeManagerTest）

**参与人**：coder 李（QoderWork 辅助）

### 变更概述

补全 `com.fatigue.config` 包的单元测试，新增 AppConfigTest（101 测试）和 ThemeManagerTest（59 测试），加上此前已完成的 ThemeTest（71 测试），config 包共 232 测试全部通过。

### 核心改动

| 文件 | 改动说明 |
|------|---------|
| `AppConfigTest.java` | 新增：单例管理、默认值常量（9 项）、config=null 默认值（30 项）、Setter/Getter 配对（23 项）、load/reload 生命周期（8 项）、save 持久化（4 项）、secrets.properties 读写（7 项）、亮度钳位（8 项）、Agent 回退逻辑（5 项）、内置音效（8 项）、ensureGroup（3 项）、边界场景（8 项） |
| `ThemeManagerTest.java` | 新增：单例管理（3 项）、初始状态（3 项）、initialize 主题加载（7 项）、监听器管理（7 项）、主题切换（12 项）、可用主题列表（4 项）、当前主题（3 项）、Scene 注册 null 防护（3 项）、综合场景（3 项） |

### 技术要点

- **Path.of() 路径陷阱**：`System.setProperty("user.dir", tempDir)` 不影响 `Path.of()` 的路径解析（JVM 启动时缓存工作目录）。解决方案：文件 I/O 测试使用 `Path.of("config.json").toAbsolutePath()` 获取实际路径 + 备份/还原机制；非文件 I/O 测试通过 `sun.misc.Unsafe` 直接注入 JsonObject，绕过文件系统。
- **Unsafe 反射**：AppConfig/ThemeManager 的 `private static instance` 字段通过 `Unsafe.staticFieldOffset()` + `putObject()` 重置；AppConfig 的 `volatile JsonObject config` 通过 `Unsafe.objectFieldOffset()` 注入。
- **Surefire argLine**：需配置 `--add-reads com.fatigue=jdk.unsupported` 和 `--add-opens jdk.unsupported/sun.misc=com.fatigue` 以允许测试代码使用 Unsafe。

---

## 2026-07-19 · V2 MSI 安装包 + 模型自动搜索/链接（2026-07-19-v2-msi 分支）
## 2026-07-25 — refactor: 移除 SCRFD 500M，统一使用 Haar 级联检测

### 背景

SCRFD 500M 模型文件（2.5MB）与代码的输出格式解析不匹配。`session.run()` 成功但 `decodeOutputs()` 始终返回空候选（9 个输出张量名称为数字如 443/468/493，与代码预期的 cls/reg/kps 通道数分类逻辑不符）。经多轮调试（归一化方式调整、阈值降低、诊断日志注入）确认模型/代码不匹配无法短期修复，作为课程项目决定移除 SCRFD，区域检测统一使用已稳定工作的 Haar 级联。

### 改动

- **删除 `SCRFDModel.java`**（~530 行）：SCRFD 500M 人脸检测实现
- **重构 `FaceDetectorService.java`**：移除 `detectionModel` 字段及所有 SCRFD 相关逻辑，Haar 级联从"后备"升级为唯一区域检测器，构造函数/`init()`/`detectAll()`/`release()`/`reloadModel()` 全面简化
- **删除 `reloadDetectionModelIfNeeded()`**：SCRFD 热重载机制不再需要
- **清理 `MainController.java`**：删除 SCRFD 下载完成回调注册
- **清理 `ModelFileManager.java`**：删除 `SCRFD_URL_PRIMARY`/`SCRFD_URL_ZOO` 常量和 `scrfd_500m.onnx` 模型条目
- **更新 `Launcher.java`**：注释中移除 SCRFD 描述
- **更新 `config.json`**：`model.path` 从 `scrfd_500m.onnx` 改为 `face_mesh.onnx`
- **更新 `.gitignore`**：移除 `models/scrfd_500m.onnx` 行
- **同步 README.md**：所有 SCRFD 描述替换为 Haar 级联

### 保留

- `models/scrfd_500m.onnx` 物理文件保留（可能将来修复），仅从代码中移除引用
- `FaceDetectionModel.java` 接口保留（`MediaPipeFaceMeshModel` 仍实现它）

---

## 2026-07-25 — fix: 人脸识别身份绑定修复与多人脸优化

分支：`fix/face-recognition-binding`

### 问题 1：人脸识别结果与人脸对象不绑定

**根因**：异步识别使用 `Map<Integer, Person>` 按列表索引映射身份，但前后帧人脸进出或顺序变化时索引错位，导致卡片显示错误人名。`FaceLandmarks` 没有身份字段，身份完全依赖外部索引映射。

**修复**：
- `FaceLandmarks` 新增 `identifiedPerson` 字段（Person 引用），身份与几何数据绑定
- `DetectionPipeline` 异步识别后直接调用 `setIdentifiedPerson()` 写入快照对象
- 主线程通过 bbox 中心空间匹配（阈值 `SPATIAL_MATCH_THRESHOLD=0.15`）跨帧传递身份
- `FaceCardManager` 优先从 `face.getIdentifiedPerson()` 读取，回退到 map 和缓存

### 问题 2：身份缓存粘滞

**根因**：注册人脸后 `facePersonMap` 缓存永久保留，即使识别返回 null（新面孔未建档），仍回退到旧缓存显示注册者名字。

**修复**：识别已运行但返回 null 时清除该位置缓存，不再回退到旧身份。仅当识别未运行（首帧或服务未启用）时保留手动注册的缓存。

### 优化：多人脸识别独立调度与性能优化

**性能优化**：单次异步识别最多处理 3 张人脸（`MAX_FACES_TO_RECOGNIZE`），按质量排序优先识别最佳人脸，超出部分延迟或跳过。

**独立调度**：新增 `FaceRecognitionState` 内部类，每张人脸独立追踪识别状态（帧计数器、连续相同识别次数、bbox 追踪、动态间隔）。通过空间匹配跨帧继承状态，稳定识别的人脸降低频率（30帧），新面孔或变化大的人脸提高频率（3帧）。

**匹配精度**：空间匹配使用固定阈值 0.15（归一化坐标），移除基于脸宽的动态阈值。

**删除全局调度字段**：`faceRecognitionFrameCount`、`consecutiveSameIdentity`、`lastBBoxArea`、`lastBBoxCenter`、`currentRecognitionInterval` 改为 per-face 独立管理。

### 编译验证

249 个测试全部通过。

---

## 2026-07-25 — fix: P0 三缺陷修复（智能体配置/反馈/会话关联）

分支：`fix/p0-agent-session-bugs`

### Bug 7：AI 模型切换功能实际无效

**根因**：`AgentPanel.saveToConfig()` 只写入 config.json + secrets.properties，但 `AgentClient.initialize()` 优先读数据库（DB > secrets > config.json）。设置面板从未调用 `AppConfigRepository.saveAgentConfig()` 持久化到数据库，用户修改被静默忽略。

**修复**：
- `SettingsContext` 新增 `AppConfigRepository` 字段
- `SettingsDialog.show()` 自动从 `dbManager` 创建 `AppConfigRepository` 传入 context
- `AgentPanel.saveToConfig()` 在配置变更时同步调用 `saveAgentConfig()` 写入数据库

### Bug 8：云端智能体接入无用户提示

**根因**：5 个子问题——无连接状态指示、无"正在思考"反馈、adviceBar 易被忽略、错误信息 10 秒消失无重试、正常模式下 `currentFaces` 始终为空列表导致智能体永不触发。

**修复**：
- `AgentAdvisor` 新增 `showThinking()` 方法（ProgressIndicator 旋转动画）+ 淡入动画 + 错误持久显示（需手动关闭）
- `AgentClient` 新增 `onRequestStarted` 回调，异步请求开始前通知 UI
- `MainController` 新增 `latestFaces` 字段，processFrame 中实时更新，`setOnRedTrigger` 回调使用它替代 `Collections.emptyList()`
- `main.fxml` 新增 ProgressIndicator + 关闭按钮
- `style.css` 新增 `.agent-close-btn` 样式

### Bug 10：人员档案的历史会话功能无效

**根因**：`startNewSession()` 创建会话时 `lastIdentifiedPerson` 总是 null，会话初始 `person_id = NULL`。`updateIdentifiedPerson()` 仅在人员变化时触发更新，同一人持续被识别时新会话无法关联。

**修复**：
- `updateIdentifiedPerson()` 解耦人员变化追踪与会话 person_id 更新，只要 session 的 person_id 与当前识别人不一致就修补
- `endCurrentSession()` 在结束前做最终 person_id 修补

### 改动文件

| 文件 | 改动 |
|------|------|
| `SettingsContext.java` | 新增 `AppConfigRepository` 字段 |
| `SettingsDialog.java` | 自动创建 `AppConfigRepository`，新增重载参数 |
| `AgentPanel.java` | `saveToConfig()` 同步写入数据库 |
| `AgentAdvisor.java` | 新增 `showThinking()`、淡入动画、错误持久化、关闭按钮 |
| `AgentClient.java` | 新增 `onRequestStarted` 回调 |
| `MainController.java` | `latestFaces` 字段、智能体控件连接、回调注册 |
| `main.fxml` | 新增 ProgressIndicator + 关闭按钮 |
| `style.css` | 新增 `.agent-close-btn` 样式 |
| `SessionService.java` | 放宽 `updateIdentifiedPerson()` 条件 + `endCurrentSession()` 最终修补 |

### 验证

- 编译通过，249 个测试全部通过（BUILD SUCCESS）

---

## 2026-07-24 — fix(detector): SCRFD 检测框尺寸过滤修复人脸检测失效

分支：`fix/face-recognition-restart`

### 问题背景

SCRFD 500M 模型检测到的区域全部是 6-10px 的垃圾框（远小于真实人脸），导致：
- `processSingleFace()` 中 `w < 40 || h < 40` 判断全部丢弃
- 由于 SCRFD 返回非空结果，Haar 级联回退不被触发
- 结果：无论有无人脸，系统都报告"未检测到人脸"

### 修复方案

在 `SCRFDModel.detectRegions()` 中添加最小尺寸过滤（`MIN_FACE_SIZE = 30`）：
- 过滤明显过小的检测框
- 让 SCRFD 返回空列表，触发 Haar 级联回退
- Haar 成功检测人脸 → MediaPipe 提取 478 关键点 → 识别正常

### 修复效果

| 指标 | 修复前 | 修复后 |
|------|--------|--------|
| 人脸识别 | 每帧失败 | 相似度 0.85-0.86（稳定） |
| 疲劳检测 | 每帧失败 | 最高 97.7，平均 47.4（正常工作） |
| 检测路径 | SCRFD 垃圾框阻塞 | Haar 接管成功 |

### 改动文件

| 文件 | 改动 |
|------|------|
| `SCRFDModel.java` | `detectRegions()` 添加 `MIN_FACE_SIZE = 30` 过滤 |
| `FaceDetectorService.java` | `detectAll()` 添加 `faceCascade` null 检查 |
| `MediaPipeFaceMeshModel.java` | `load()` 使用 `AppConfig` + fallback |

---

## 2026-07-24 — fix(detector): Settings 保存后 MediaPipe 推理崩溃修复（模型路径混淆）

分支：`fix/face-recognition-restart`

### 问题背景

打开 SettingsDialog 点击"保存"后，`reloadModel()` 触发 `MediaPipeFaceMeshModel.load()`，该方法原本调用 `AppConfig.getModelPath()` 获取模型路径。`config.json` 中 `model.path` 指向 SCRFD 模型（绝对路径），导致：
- OnnxRuntime 加载 SCRFD 模型（输入 3×640×640）到 MediaPipe 位（期望 3×256×256）
- 推理时维度不匹配 → `ORT_INVALID_ARGUMENT` 崩溃
- 478 关键点全部丢失，疲劳检测停止

### 修复方案

`MediaPipeFaceMeshModel.load()` 改为始终使用内部常量 `MODEL_PATH = "models/face_mesh.onnx"`，不再读取 `config.json` 的 `model.path`。

### 修复效果

| 指标 | 修复前 | 修复后 |
|------|--------|--------|
| Settings 保存后 | 立即崩溃，0 关键点 | 478 关键点，正常工作 |
| 模型加载路径 | `config.json` → SCRFD 路径 | 固定 `models/face_mesh.onnx` |
| reloadModel() 行为 | 加载错误模型 | 正确加载 FaceMesh 模型 |

### 改动文件

| 文件 | 改动 |
|------|------|
| `MediaPipeFaceMeshModel.java` | `load()` 使用固定 `MODEL_PATH`，不再读取 `AppConfig` |

> ⚠️ 旧注册 embedding 在错误模型下生成，修复后需重新注册人脸。

---

## 2026-07-24 — feat(detector): SCRFD 下载完成后热重载免重启

分支：`fix/face-recognition-restart`（待提交）

### 变更项

| # | 问题 | 改动文件 | 说明 |
|---|------|----------|------|
| 1 | 首次启动 SCRFD 尚未下载完时回退 Haar，需重启才用上主检测器 | `FaceDetectorService`,`ModelFileManager`,`MainController`,`Launcher` | 新增 `ModelFileManager.addInitializationCompleteCallback()`；`FaceDetectorService.reloadDetectionModelIfNeeded()` 在 SCRFD 下载完成后原子热重载为主区域检测器（`detectAll` 加 `synchronized` 防 use-after-release）；`MainController` 注册回调；`Launcher` 注释补 SCRFD |

---

## 2026-07-24 — fix(recognition): 人脸识别二次启动失效根因核实与修复落地

分支：`fix/face-recognition-restart`（已提交）

### 修复项

| # | 问题 | 改动文件 | 说明 |
|---|------|----------|------|
| 1 | 异步识别结果"静默跳过"无法排查 | `DetectionPipeline` | 异步提交 / `identifyFace` 的 embedding==null 与 `validateFaceFeatures` 拒绝改 INFO 日志（原仅 DEBUG） |
| 2 | 仰视/俯视姿态识别被整体静默拒绝（P1 直接原因候选） | `FaceRecognitionService` | `validateFaceFeatures` 由 3/4 放宽为 2/4 + 至少一眼通过 D6 位置校验，与 EAR 门禁对齐；新增 `eyePositionValid` |
| 3 | 停止再开残留旧人名 | `DetectionPipeline` | `reset()` 清除 `asyncFaceIdentities`/`asyncEmbeddings` |
| 4 | 首次无识别 Pipeline 的 Executor 泄漏 | `DetectionPipeline`,`MainController` | 新增 `shutdown()`，重建前回收 |
| 5 | H2 `AUTO_SERVER` 二次启动锁/子进程残留风险 | `DatabaseManager`,`AppConfig`,`config.json` | 去除 `AUTO_SERVER=TRUE`（单用户桌面无需跨进程）；修正文档误写"内存数据库"→"文件数据库" |

> 说明：初版诊断报告的"异步未消费 / OrtSession 并发"假设经源码核实不成立；真实根因是识别路径静默跳过（日志缺失）。详见 `docs/diagnosis-face-recognition-restart.md`。

---

## 2026-07-23 — Bug 修复：注册显示、数据持久化、历史会话、查重

分支：`feature/optimization-detection-recognition`

### 修复项

| # | 问题 | 改动文件 | 说明 |
|---|------|----------|------|
| 1 | 注册人脸后卡片仍显示"人脸 #1" | `FaceCardManager` | `updateFaceList()` 每帧无条件覆盖 `facePersonMap`，注册后下一帧被空结果冲掉。改为仅识别返回非 null Person 时覆盖，否则保留已有映射 |
| 2 | 重启应用后所有数据丢失 | `DatabaseManager`, `AppConfig`, `config.json` | H2 降级使用 `jdbc:h2:mem:`（内存模式），改为 `jdbc:h2:file:./data/fatigue;AUTO_SERVER=TRUE` 持久化到本地文件 |
| 3 | 历史会话统计数据全为 0 | `SessionService` | `endCurrentSession()` 从未计算 max/avg 疲劳指数、眨眼次数、各状态时长。改为在 `bufferCurrentRecord()` 中逐帧累加，结束时写入 Session |
| 4 | 会话详情图表加载失败无提示 | `SessionDetailDialog` | 后台线程无 try/catch，异常静默死亡。加异常处理 + Canvas 错误提示 |
| 5 | 注册人脸无查重机制 | `FaceCardManager`, `FaceDataRepository` | 新增工号查重（硬拦截）+ 姓名查重（软确认弹窗），防止重复创建档案 |
| 6 | 异步识别读已释放的 Frame 内存 | `DetectionPipeline` | 异步任务使用主线程已 close 的 Frame，改为 `frame.clone()` 深拷贝后传入异步任务 |
| 7 | `bufferCurrentRecord` 异常静默吞没 | `SessionService` | 空 catch 改为 `logger.warn()` |

### 统计

- 修改文件：8 个（`DetectionPipeline`, `FaceCardManager`, `FaceDataRepository`, `DatabaseManager`, `AppConfig`, `config.json`, `SessionService`, `SessionDetailDialog`）
- 编译通过，249 个测试全部通过

---

## 2026-07-23 — 检测与人脸识别模块 12 项优化

分支：`feature/optimization-detection-recognition`

### 检测模块

| # | 优化项 | 改动文件 | 说明 |
|---|--------|----------|------|
| 1 | ONNX Runtime 推理配置升级 | `MediaPipeFaceMeshModel`, `FaceRecognitionService` | `BASIC_OPT` → `ALL_OPT`，启用 `intraOpNumThreads` |
| 3 | 视线估计头部姿态补偿 | `DetectionPipeline` | gaze 叠加 yaw/pitch 补偿（k=0.4） |
| 5 | 自适应 MAR 打哈欠阈值 | `MouthFeatureCalculator` | 基线校准 + `max(0.35, baseline*3.0)`，比例判定 |
| 6 | EAR 阈值机制精简 | `EarCalculator`, `EarCalculatorTest` | 删除 `earRangeHistory`/`updateEarRange`/`getAdaptiveThreshold`，仅保留 baseline 策略 |
| 7 | 自适应质量评估阈值 | `FaceDetectorService` | sharpness 自适应参考，symmetry/pitch 放宽 |
| 10 | SCRFD 替换 Haar | `SCRFDModel`(新), `FaceDetectionModel`, `FaceDetectorService` | 新建 SCRFDModel 实现 OCP 接口，detectAll 优先用深度检测，Haar 后备 |

### 识别模块

| # | 优化项 | 改动文件 | 说明 |
|---|--------|----------|------|
| 2 | 余弦相似度早停 | `FaceRecognitionService` | 相似度 > 0.90 时立即返回 |
| 4 | 自适应识别频率调度 | `DetectionPipeline` | 未识别 3帧/次，稳定后 30帧/次，bbox 突变立即触发 |
| 8 | Pipeline 异步化 | `DetectionPipeline` | ArcFace 识别放入 ExecutorService，主线程不阻塞 |
| 9 | 多角度特征注册 | `schema.sql`, `FaceDataRepository`, `FaceRecognitionService`, `PersonRegistry` | 新增 `person_embeddings` 子表，每人可存多角度 embedding |
| 11 | 轻量模型支持 | `FaceRecognitionService` | 优先加载 MobileFaceNet（128维），回退 ArcFace（512维），自动检测维度 |

### 统计

- 新增文件：`SCRFDModel.java`（~380行）
- 修改文件：14 个
- 新增代码：+752 行，删除：-319 行
- 编译通过，249 个测试全部通过

### 注意事项

- SCRFD 500M 已接入为主区域检测器：`models/scrfd_500m.onnx` 由 `ModelFileManager` 在启动时自动下载（主源 yakhyo release，备 OpenCV Zoo）；加载失败时自动回退到 MediaPipe + Haar 组合，系统始终可用
- 关键点仍由 MediaPipe Face Mesh（478 点）提供，EAR 计算依赖该引擎
- MobileFaceNet 需要下载 `models/mobilefacenet.onnx`，否则自动回退 ArcFace
- 切换模型后需重新注册人脸（embedding 维度不兼容）
- `person_embeddings` 子表在数据库初始化时自动创建，无需手动 migration

---

## 2026-07-19 · V2 MSI 安装包 + 模型自动搜索/链接（2026-07-19-v2-msi 分支）

### 内容

拟定 v3 版本方案。

---

## 2026-07-23 · Bug 修复：注册显示、数据持久化、历史会话、查重

**参与人**：coder 李

分支：`feature/optimization-detection-recognition`

### 修复项

| # | 问题 | 改动文件 | 说明 |
|---|------|----------|------|
| 1 | 注册人脸后卡片仍显示"人脸 #1" | `FaceCardManager` | `updateFaceList()` 每帧无条件覆盖 `facePersonMap`，注册后下一帧被空结果冲掉。改为仅识别返回非 null Person 时覆盖，否则保留已有映射 |
| 2 | 重启应用后所有数据丢失 | `DatabaseManager`, `AppConfig`, `config.json` | H2 降级使用 `jdbc:h2:mem:`（内存模式），改为 `jdbc:h2:file:./data/fatigue;AUTO_SERVER=TRUE` 持久化到本地文件 |
| 3 | 历史会话统计数据全为 0 | `SessionService` | `endCurrentSession()` 从未计算 max/avg 疲劳指数、眨眼次数、各状态时长。改为在 `bufferCurrentRecord()` 中逐帧累加，结束时写入 Session |
| 4 | 会话详情图表加载失败无提示 | `SessionDetailDialog` | 后台线程无 try/catch，异常静默死亡。加异常处理 + Canvas 错误提示 |
| 5 | 注册人脸无查重机制 | `FaceCardManager`, `FaceDataRepository` | 新增工号查重（硬拦截）+ 姓名查重（软确认弹窗），防止重复创建档案 |
| 6 | 异步识别读已释放的 Frame 内存 | `DetectionPipeline` | 异步任务使用主线程已 close 的 Frame，改为 `frame.clone()` 深拷贝后传入异步任务 |
| 7 | `bufferCurrentRecord` 异常静默吞没 | `SessionService` | 空 catch 改为 `logger.warn()` |

### 统计

- 修改文件：8 个（`DetectionPipeline`, `FaceCardManager`, `FaceDataRepository`, `DatabaseManager`, `AppConfig`, `config.json`, `SessionService`, `SessionDetailDialog`）
- 编译通过，249 个测试全部通过

---

## 2026-07-23 · 检测与人脸识别模块 12 项优化

**参与人**：coder 李

分支：`feature/optimization-detection-recognition`

### 检测模块

| # | 优化项 | 改动文件 | 说明 |
|---|--------|----------|------|
| 1 | ONNX Runtime 推理配置升级 | `MediaPipeFaceMeshModel`, `FaceRecognitionService` | `BASIC_OPT` → `ALL_OPT`，启用 `intraOpNumThreads` |
| 3 | 视线估计头部姿态补偿 | `DetectionPipeline` | gaze 叠加 yaw/pitch 补偿（k=0.4） |
| 5 | 自适应 MAR 打哈欠阈值 | `MouthFeatureCalculator` | 基线校准 + `max(0.35, baseline*3.0)`，比例判定 |
| 6 | EAR 阈值机制精简 | `EarCalculator`, `EarCalculatorTest` | 删除 `earRangeHistory`/`updateEarRange`/`getAdaptiveThreshold`，仅保留 baseline 策略 |
| 7 | 自适应质量评估阈值 | `FaceDetectorService` | sharpness 自适应参考，symmetry/pitch 放宽 |
| 10 | SCRFD 替换 Haar | `SCRFDModel`(新), `FaceDetectionModel`, `FaceDetectorService` | 新建 SCRFDModel 实现 OCP 接口，detectAll 优先用深度检测，Haar 后备 |

### 识别模块

| # | 优化项 | 改动文件 | 说明 |
|---|--------|----------|------|
| 2 | 余弦相似度早停 | `FaceRecognitionService` | 相似度 > 0.90 时立即返回 |
| 4 | 自适应识别频率调度 | `DetectionPipeline` | 未识别 3帧/次，稳定后 30帧/次，bbox 突变立即触发 |
| 8 | Pipeline 异步化 | `DetectionPipeline` | ArcFace 识别放入 ExecutorService，主线程不阻塞 |
| 9 | 多角度特征注册 | `schema.sql`, `FaceDataRepository`, `FaceRecognitionService`, `PersonRegistry` | 新增 `person_embeddings` 子表，每人可存多角度 embedding |
| 11 | 轻量模型支持 | `FaceRecognitionService` | 优先加载 MobileFaceNet（128维），回退 ArcFace（512维），自动检测维度 |

### 统计

- 新增文件：`SCRFDModel.java`（~380行）
- 修改文件：14 个
- 新增代码：+752 行，删除：-319 行
- 编译通过，249 个测试全部通过

### 注意事项

- SCRFD 需要下载 `models/scrfd_500m.onnx` 才能启用，否则自动回退 Haar
- MobileFaceNet 需要下载 `models/mobilefacenet.onnx`，否则自动回退 ArcFace
- 切换模型后需重新注册人脸（embedding 维度不兼容）
- `person_embeddings` 子表在数据库初始化时自动创建，无需手动 migration

---

## 2026-07-21 · 答辩冲刺 — docs 全面同步 v2 + 话术定版 + 代码注释 90%+

**参与人**：designer 樊（opencode 辅助），coder 李。

- 功能冻结，不再新增业务功能
- doc 全部 14 个文件同步至 v2 状态（spec/系统设计/用户手册/答辩PPT/计划/报告等）
- 答辩话术定版，Q&A 预案扩充（全 7 条）
- 任务重排：D14 重新打包测试 / 配置检查 / 代码注释
- 代码注释覆盖率目标 90%+

---

## 2026-07-20 · 拓展功能实现：MAR/头部姿态/虹膜追踪 + 辅助信号增强眼眶绘制（designer-fan-bug-fix 分支）

**参与人**：designer 樊（opencode 辅助）

### 背景

code review 发现项目仅使用了 MediaPipe 478 点中约 5% 的特征点（仅 EAR 相关）。本次实现全部未使用的疲劳相关特征，并以 OCP 开闭原则新增 3 个可插拔计算器，同时利用新增信号增强眼眶绘制稳定性。

### 新增功能

#### 1. MouthFeatureCalculator（新增文件）
| 文件 | 说明 |
|------|------|
| `service/MouthFeatureCalculator.java` | MAR（Mouth Aspect Ratio）= 唇高/唇宽，阈值 0.40 持续 15 帧触发哈欠判定，90 帧冷却防重复 |

#### 2. HeadPoseEstimator（新增文件）
| 文件 | 说明 |
|------|------|
| `service/HeadPoseEstimator.java` | 基于 6 个标准面部参考点（鼻尖/下巴/眼角/嘴角）的比值估计 yaw/pitch/roll，避免 solvePnP 相机标定依赖：yaw = 鼻尖水平偏移映射 ±90°，pitch = pitchRatio 映射 ±60°，roll = 眼角连线角度 |

#### 3. IrisTracker（新增文件）
| 文件 | 说明 |
|------|------|
| `service/IrisTracker.java` | 利用 MediaPipe 虹膜关键点（468-477）计算虹膜中心相对眼角的偏移 → gazeX/gazeY ∈ [-1,1]，闭眼时返回 null |

#### 4. FaceLandmarks 扩展
| 常量/方法 | 说明 |
|-----------|------|
| `MOUTH_MAR_INDICES` (13,14,61,291) | 嘴部关键点索引 |
| `LEFT_BROW_INDICES` / `RIGHT_BROW_INDICES` | 眉部关键点索引（左 70,105,66 / 右 300,334,296） |
| `LEFT_IRIS_INDICES` / `RIGHT_IRIS_INDICES` | 虹膜关键点索引（468-472 / 473-477） |
| `NOSE_TIP_INDEX` / `CHIN_INDEX` / 眼角/嘴角 | 头部姿态参考点索引 |
| `computeLeftBrowEyeDistance()` / `computeRightBrowEyeDistance()` | 眉心-眼心 Y 差值（归一化） |
| `getIrisCenter()` | 虹膜质心计算 |

#### 5. PipelineResult + DetectionPipeline 编排
- `PipelineResult` 新增 `mar` / `yawnCount` / `isYawning` / `headPose[]` / `gaze[]` / `leftBrowEyeDist` / `rightBrowEyeDist` 字段及 getter
- `DetectionPipeline.processFrame()` 编排 9b-9e 步骤：MAR→姿态→视线→眉距
- `isHeadTilted(yawThreshold, pitchThreshold)` 便捷谓词

### 辅助信号增强眼眶绘制

#### 问题
低头/抬头时 `isValidEyePoints()` 的 `eyeNoseDist` 严格约束（-0.11~-0.30）误拦正常眼眶，导致眼眶不绘制。同时帧间 pitchRatio 抖动（0.38↔0.48 交替）被 `pitchJump > 0.09` 误判为跟踪异常。

#### 修复
| 修复 | 说明 |
|------|------|
| **VideoRenderer 入参改为 PipelineResult** | 获取头部姿态和眉距做辅助校验 |
| **Yaw 校验** | `|yaw| > 45°` 时远侧眼眶透视收缩 → 跳过轮廓绘制 |
| **眉距校验** | `browEyeDist < 0.015` 时轮廓可能跳到眉毛 → 跳过轮廓 |
| **俯仰感知回退** | `|headPitch| > 15°` 时执行宽松验证（仅检查范围+展开度），恢复绘制 |
| **pitchJump 方向一致性** | 方向交替的抖动（帧间预测微抖）不拦截，仅同方向持续突变判为 INVALID |
| **Z 深度方差** | MediaPipe 眼部关键点围绕眼球曲面，正常方差 > 0.01，改为仅日志不拦截 |

#### FatigueJudge 哈欠增强
- `notifyYawn(boolean isYawning)`：检测到哈欠时对疲劳指数施加临时提升（+15 点，5 秒线性衰减）
- 叠加在 EAR 基线上但不污染闭眼滑动窗口

### Fix: 多脸 pitch 污染 + 亮度滑块配置污染（补丁）

#### 1. 多脸 pitchJump 互相污染
- **问题**：`prevPitchRatio`/`prevPitchDirection` 是类级字段，多脸场景下非主脸的边缘脸 pitchRatio 持续突变，污染主脸的时序状态 → 主脸被误判为 INVALID
- **修复**：`FaceDetectorService.assessQuality()` — 边缘裁剪脸（`isEdgeClipped`）跳过 pitchJump 检查及状态更新；`VideoRenderer.drawEyeLandmarks()` — yaw/眉距/俯仰辅助校验仅应用于 `fi==0`（主脸）

#### 2. 亮度滑块 config 污染
- **问题**：`AppConfig.getCameraBrightness()` 返回 `manual + autoExposureAdjustment`（合并值），设置面板滑块读取后展示合并值，用户一保存就用合并值覆盖手动亮度
- **修复**：新增 `getManualBrightness()` 返回 JSON 原始手动值；`DetectionPanel.loadFromConfig()` 使用该方法读取

### 提交记录

| Hash | 说明 |
|------|------|
| `6630495` | 镜像+二次 profile 级联检测右侧脸；单眼 spread < 0.005 返回 MEDIUM |
| `4a158af` | PitchRatio 取代眼-鼻距离启发式（0.50/0.20 阈值 → MEDIUM） |
| `2136978` | pitchJump 阈值 0.15 → 0.09 |
| `dca5083` | MAR/头部姿态/虹膜追踪/Z深度/眉毛间距完整新增功能 |
| `3f8a0b8` | 哈欠信号接入 FatigueJudge（5 秒衰减 + 15 点提升） |
| `e14ae57` | 辅助信号（yaw/眉距）接入眼眶绘制校验 |
| `f1d5f96` | Z 深度方差阈值过严导致眼眶绘制全部被阻断 |
| `08975cd` | 俯仰感知回退绘制 — 低头/抬头时眼眶不绘制 |
| `5f93d8b` | 帧间 pitchRatio 抖动误判为跟踪异常导致质量 INVALID |
| `e6efc19` | 边缘脸跳过 pitchJump 时序检查防止多脸互相污染 + 辅助信号仅用于主脸 |
| `bddd544` | 设置面板亮度滑块使用原始手动值，避免自动曝光调整值污染保存 |

### 文件变更统计

| 类型 | 数量 | 文件 |
|------|------|------|
| 新增 | 3 个 | HeadPoseEstimator, MouthFeatureCalculator, IrisTracker |
| 修改 | 9 个 | FaceLandmarks, DetectionPipeline, PipelineResult, VideoRenderer, MainController, FatigueJudge, FaceDetectorService, AppConfig, DetectionPanel |

### 编译验证

```
mvnw compile → BUILD SUCCESS (0 errors)
mvnw test      → 254 tests PASSED (All tests passed)
```

---

## 2026-07-20 · 个人档案 UI 修复

**参与人**：designer 樊

### 修复内容

| # | 问题 | 修复 | 文件 |
|---|------|------|------|
| 1 | `sessionHintLabel` 创建后未添加到 UI，导致会话列表提示不可见 | 添加到 `sessionsTabContent` 容器 | `ProfilePanel.java:209` |
| 2 | 导出 CSV 时未选中人员静默返回，无用户提示 | 添加 WARNING Alert 提示用户先选中人员 | `ProfilePanel.java:514-519` |
| 3 | 创建人员弹窗未应用 `settings-dialog` CSS 类，与设置面板风格不一致 | 添加 `settings-dialog` CSS 类 | `ProfilePanel.java:326` |
| 4 | 会话详情弹窗未应用 `settings-dialog` CSS 类 | 添加 `settings-dialog` CSS 类 | `SessionDetailDialog.java:34` |

### 验证

```
254 tests PASSED, BUILD SUCCESS
```

---

## 2026-07-19 · V2 MSI 安装包 + 模型自动搜索/链接（2026-07-19-v2-msi 分支）

**参与人**：coder 李（QoderWork 辅助）

### 功能概述

创建 V2 版本 MSI 安装包（`FatigueDetection-2.0.0.msi`），支持在目标电脑上自动搜索已有模型文件并创建 .lnk 快捷方式链接，避免重复下载。

### 核心改动

| 文件 | 改动说明 |
|------|---------|
| `ModelFileManager.java` | 新增系统级模型搜索（`searchSystemForModels()`）、.lnk 快捷方式创建（PowerShell WScript.Shell COM）、模型链接注册表（`model-links.properties`） |
| `FileResolver.java` | 新增第 3 步链接注册表查找：`models/` 前缀路径先查 `model-links.properties` 解析实际位置 |
| `build-v2-msi.bat` | jpackage MSI 构建脚本 |

### 模型搜索策略

- 搜索范围：`user.dir`、`user.home`、AppData、Downloads、Documents、Desktop、各盘符常见子目录
- 递归深度限制 4 层，跳过 `target/node_modules/.git/$RECYCLE.BIN/Windows` 等无关目录
- 找到模型后在 `models/` 目录创建 .lnk 快捷方式，并将路径写入 `model-links.properties`
- 搜索无结果时回退到网络下载（原有逻辑不变）

### 文件解析链

直接路径 → 项目根目录 → **模型链接注册表（新增）** → classpath 提取

### 构建产物

- `dist/v2-msi/FatigueDetection-2.0.0.msi`（252 MB）
- 使用 jpackage + WiX 3.14 生成，含开始菜单快捷方式、桌面快捷方式、自定义安装路径

---

## 2026-07-19 · 审计日志系统：AuditLogger + 20 种事件类型

**参与人**：designer 樊（opencode 辅助）

### 背景

项目需要记录用户操作、配置变更、会话启动等关键事件，用于安全审计和问题追溯。本次实现专用审计日志系统，输出到独立的 `audit.log` 文件。

### 新增文件（2 个）

| 文件 | 说明 |
|------|------|
| `src/main/java/com/fatigue/service/audit/AuditEvent.java` | 审计事件枚举（20 种事件类型：APP/SESSION/CONFIG/CAMERA/FACE/THEME/SERVICE/DATA） |
| `src/main/java/com/fatigue/service/audit/AuditLogger.java` | 单例审计日志核心类，提供 `log()`/`logChange()`/`logError()` API |

### 修改文件（10 个）

| 文件 | 改动 |
|------|------|
| `logback.xml` | 新增 `AUDIT` appender → `logs/audit.log`，独立归档（90 天/500MB） |
| `module-info.java` | 新增 `opens com.fatigue.service.audit` |
| `App.java` | 植入 `APP_START` / `APP_SHUTDOWN` 审计 |
| `SessionService.java` | 植入 `SESSION_START` / `SESSION_END` 审计 |
| `AppConfig.java` | 植入 `CONFIG_SAVE` / `CONFIG_RELOAD` 审计 |
| `CameraService.java` | 植入 `CAMERA_START` / `CAMERA_STOP` 审计 |
| `FaceRecognitionService.java` | 植入 `FACE_REGISTERED` / `FACE_REMOVED` 审计 |
| `ThemeManager.java` | 植入 `THEME_CHANGE` 审计（含旧值→新值） |
| `ServiceRegistry.java` | 植入 `SERVICE_START` / `SERVICE_STOP` 审计 |
| `DataExportService.java` | 植入 `DATA_EXPORT` 审计 |

### 审计事件清单

| 事件代码 | 事件类型 | 触发位置 |
|----------|----------|----------|
| APP-001 | 应用启动 | `App.start()` |
| APP-002 | 应用关闭 | `App.stop()` |
| SESSION-001 | 监测会话启动 | `SessionService.startNewSession()` |
| SESSION-002 | 监测会话结束 | `SessionService.endCurrentSession()` |
| CONFIG-001 | 配置变更 | （预留） |
| CONFIG-002 | 配置保存 | `AppConfig.save()` |
| CONFIG-003 | 配置重载 | `AppConfig.load()` |
| CAMERA-001 | 摄像头启动 | `CameraService.start()` |
| CAMERA-002 | 摄像头停止 | `CameraService.stop()` |
| FACE-001 | 人脸注册 | `FaceRecognitionService.registerFace()` |
| FACE-002 | 人脸特征删除 | `FaceRecognitionService.removeFace()` |
| THEME-001 | 主题切换 | `ThemeManager.switchTheme()` |
| SERVICE-001 | 服务启动 | `ServiceRegistry.startAll()` |
| SERVICE-002 | 服务停止 | `ServiceRegistry.stopAll()` |
| DATA-001 | 数据导出 | `DataExportService.exportSessionsCsv()` |

### 日志输出格式

```
2026-07-19 20:00:00.000 [main] INFO  AuditLogger - [SESSION-001] 监测会话启动 | sessionId=123
2026-07-19 20:00:05.000 [main] INFO  AuditLogger - [CONFIG-001] 配置变更 | theme: 默认 -> 暗黑
```

### 编译验证

```
mvnw compile → BUILD SUCCESS (0 errors)
```

---

## 2026-07-19 · 代码质量工具接入：SpotBugs + PMD + Spotless（2026-07-19-quality 分支）

**参与人**：coder 李（QoderWork 辅助）

### 新增 Maven 插件

| 工具 | 版本 | 用途 | 命令 |
|------|------|------|------|
| SpotBugs | 4.8.5.0 | 字节码静态分析，检测 Bug 模式 | `mvn spotbugs:check` |
| PMD | 3.23.0 (PMD 7.0.0) | 源码级静态分析，检测代码问题 | `mvn pmd:check` |
| Spotless | 2.43.0 | 代码格式化检查 | `mvn spotless:check` / `mvn spotless:apply` |

### 配置文件

- `config/pmd/pmd-ruleset.xml` — PMD 自定义规则集（errorprone + bestpractices + performance，排除噪音规则）
- `config/spotless/eclipse-java-formatter.xml` — Eclipse 格式化配置（4 空格缩进，120 字符行宽，K&R 花括号）

### 代码格式化

- Spotless 对 90 个 Java 文件执行了统一格式化
- 254 个测试全部通过，编译无错误

### 注意事项

- PMD 设置 `failOnViolation=false`，首次接入不阻塞构建，后续逐步修复违规项
- 三个工具均绑定到 Maven 插件但不绑定构建生命周期，需手动执行对应 goal

---

## 2026-07-19 · 端到端回归测试验证

**参与人**：designer 樊（测试执行）

### 测试背景

对 bug.md 中记录的 4 个 Bug 修复进行端到端回归验证，覆盖光照/角度/遮挡/D6专项共 40+ 测试项。

### 验证结果汇总

| 分类 | 测试项数 | 通过 | 未通过 | 通过率 |
|------|---------|------|--------|--------|
| Bug 1（仰视/俯视关键点误跳） | 4 | 4 | 0 | 100% |
| Bug 2（半脸出画+仰视轮廓脱离） | 5 | 2 | 3 | 40% |
| Bug 3（鼻孔误检为第二只眼） | 3 | 3 | 0 | 100% |
| Bug 4（15°俯仰角检测框跳变） | 14 | 9 | 5 | 64% |
| 光照场景 | 5 | 5 | 0 | 100% |
| 遮挡场景 | 4 | 2 | 2 | 50% |
| D6 修复专项 | 3 | 3 | 0 | 100% |
| **合计** | **38** | **28** | **10** | **74%** |

### 通过的测试项

- **Bug 1**：A4、A5、E1、E2（仰视/俯视15°场景全部通过）
- **Bug 2**：E3（轮廓一致性）、E11（仰视眼睛框位置）
- **Bug 3**：O6（半眼遮挡）、E9（单眼遮挡回退）、E10（正面眼睛框）
- **Bug 4**：A1-A5（正面+15°偏转+俯仰）、E4-E8（对称性/垂直关系/转头/跳变抑制）
- **光照**：L1-L5 全部通过
- **遮挡**：O1（刘海）、O2（眼镜）
- **D6**：D1-D3 全部通过

### 未通过的测试项（需后续修复）

| Bug | 测试项 | 现象 | 建议 |
|-----|--------|------|------|
| Bug 2 | O5（半边脸移出窗口） | 直接不显示 | 需增加半脸检测降级逻辑 |
| Bug 2 | E12（俯视眼睛框位置） | 触发单眼模式 | 俯视时需保持双眼模式 |
| Bug 2 | E13（半脸出画时框行为） | 全部眼眶消失 | 可见眼框应保持显示 |
| Bug 4 | A6-A9（30°大角度） | 直接消失 | 需增加大角度提示或降级 |
| 遮挡 | O3（手掌遮挡） | 手掌遮挡无效 | 需增强遮挡检测 |
| 遮挡 | O4（口罩遮鼻子） | 仅不遮鼻子时有效 | 口罩场景需专项优化 |

### 文档更新

- `docs/bug.md`：完成全部测试项填写，测试结论标记为"不通过"，眼睛锁定评估为"存在误检"

---

## 2026-07-19 · D16 Bug 修复 + UI 优化（newbug 分支）

**参与人**：designer 樊（PM/开发），coder 李（核心开发）

### 修复范围

5 项修复 + 1 项 UI 优化，覆盖眼部关键点、进度条颜色、主题菜单、人脸卡片重复。

### 修复详情

| # | 问题 | 修复方案 | 文件 |
|---|------|---------|------|
| 1 | 仰视时 EAR 关键点跳出轮廓框被误拒 | `isEyeContourConsistent()` 改为双重验证（bbox 包含 + 质心距离 ≤0.10），OR 逻辑 | `FaceLandmarks.java` |
| 2 | 俯视关键点跳额头阈值过松 | eyeNoseDist 阈值 -0.25→-0.22 收紧 | `FaceLandmarks.java` |
| 3 | 基线乘数导致单眼闭合检测不灵敏 | 基线乘数 0.75→0.80 | `EarCalculator.java` |
| 4 | 进度条颜色不随疲劳状态变化 | FaceCardManager 动态切换 `metric-bar` / `metric-bar-mild` / `metric-bar-severe` CSS 类 | `FaceCardManager.java` |
| 5 | 人脸数量减少时卡片重复显示 | `removeIf` 时同步从 `faceListPane.getChildren()` 移除 card 节点 | `FaceCardManager.java` |

### UI 优化

| 项目 | 说明 | 文件 |
|------|------|------|
| 主题切换菜单 | 每个主题前添加圆形色块提示（6px），字体改为隶书 13px | `MainController.java`、`Theme.java` |

### 验证

- 254 个测试全部通过，BUILD SUCCESS

---

## 2026-07-18 · 全局异常处理：ErrorCode + BusinessException + try-finally 帧释放

**参与人**：designer 樊（QoderWork 辅助）

### 背景

项目存在多处异常处理缺陷：`DetectionPipeline.processFrame()` 无 try-catch，异常直接向上传播；`MainController.processFrame()` 中 `frame.close()` 不在 finally 块中，异常时 ~920KB/帧原生内存泄漏；`MainController.shutdown()` 仅数据库关闭有 try-catch，其他资源释放无保护。本次引入结构化异常体系并修复关键内存泄漏。

### 新增文件（2 个）

| 文件 | 说明 |
|------|------|
| `src/main/java/com/fatigue/exception/ErrorCode.java` | 错误码枚举：18 个错误码覆盖 8 个模块（摄像头/模型/管线/识别/数据库/配置/智能体/视频 + 通用） |
| `src/main/java/com/fatigue/exception/BusinessException.java` | 业务异常基类：携带 ErrorCode，支持 4 种构造方式（ErrorCode / +message / +cause / +message+cause） |

### 修改文件（4 个）

| 文件 | 改动 |
|------|------|
| `MainController.java` | **关键修复**：`processFrame()` 添加 try-catch-finally，确保 `frame.close()` 始终执行，消除 ~920KB/帧原生内存泄漏；`shutdown()` 重构为 `safeCleanup()` 模式，9 项资源各自独立 try-catch |
| `DetectionPipeline.java` | `processFrame()` 外层 try-catch，异常时返回 `PipelineResult.empty()` 安全降级，保证管线不中断 |
| `PipelineResult.java` | 新增 `static PipelineResult empty()` 工厂方法，用于异常恢复的安全降级结果 |
| `module-info.java` | 添加 `opens com.fatigue.exception;` |

### 关键修复

**原生内存泄漏（严重）**：`MainController.processFrame()` 中 `frame.close()` 位于方法末尾，如果帧处理过程中任何步骤抛出异常，该行不会执行。`Frame.clone()` 分配的 ~920KB 原生内存不会被释放，30fps 下数分钟即可耗尽 RAM。修复方式：将方法体包裹在 try-finally 中，`frame.close()` 移入 finally 块。

### 验证结果

- 编译通过（78 个源文件）
- 100 个单元测试全部通过

---

## 2026-07-18 · 日志系统改造：引入 SLF4J + Logback 替换所有 System.out/err

**参与人**：designer 樊（QoderWork 辅助）

### 背景

项目此前全部使用 `System.out.println` / `System.err.println` 输出日志，无日志级别控制、无文件归档、无结构化格式。spec.md 9.8.4 明确将"使用 System.out.println 替代日志"列为 AI 禁止事项。本次改造引入工业级日志框架，为 v2 发布做准备。

### 新增文件（4 个）

| 文件 | 说明 |
|------|------|
| `src/main/resources/logback.xml` | 主日志配置：控制台彩色输出 + 文件归档（logs/app.log，按日期+大小切分，30 天保留，100MB 总容量上限） |
| `src/test/resources/logback-test.xml` | 测试日志配置：WARN 级别，减少测试噪音 |
| `pom.xml` 新增依赖 | SLF4J 2.0.13（日志门面）+ Logback 1.5.6（实现） |
| `module-info.java` 新增 requires | `requires org.slf4j;` |

### 修改文件（32 个）

所有含 `System.out.println` / `System.err.println` 的 Java 源文件均已替换：

- **入口层**：Launcher, App
- **配置层**：AppConfig, ThemeManager
- **控制器层**：MainController, SettingsDialog, SystemTrayManager, AlarmPanel, ProfilePanel
- **服务层**：CameraService, VideoFileService, FaceDetectorService, EarCalculator, FatigueJudge, FaceRecognitionService, PersonRegistry, SessionService, AutoExposureService, FrameProcessingService, DataExportService, AgentClient, DetectionPipeline, ServiceRegistry, AlarmService, SoundAlarmHandler, MediaPipeFaceMeshModel
- **数据库层**：DatabaseManager, FaceDataRepository, AppConfigRepository
- **工具/模型**：ModelFileManager, GenSounds, FaceLandmarks

### 改造规范

| 项目 | 规范 |
|------|------|
| Logger 声明 | `private static final Logger logger = LoggerFactory.getLogger(ClassName.class);` |
| 日志级别 | ERROR（异常捕获）、WARN（降级/警告）、INFO（关键事件）、DEBUG（高频/调试） |
| 异常格式 | `logger.error("message", e)` — 输出完整堆栈，非 `e.getMessage()` |
| 手动标签 | 移除 `[ClassName]` 前缀，Logger 自动附加类名 |
| 高频模块 | EarCalculator / AutoExposureService / FrameProcessingService 使用 DEBUG 级别 |
| 包级别 | `org.bytedeco` / `com.microsoft.onnxruntime` 设为 WARN，压制第三方库日志 |

### 验证结果

- 编译通过（76 个源文件）
- 100 个单元测试全部通过
- 零残留 `System.out.println` / `System.err.println`

---

## 2026-07-18 · OCP 开闭原则重构：消除 God Class + 可插拔扩展点

**参与人**：designer 樊（opencode 辅助）

### 背景

项目审计发现 MainController 是 God Class（1/5 OCP 评分），FaceDetectorService、AlarmService、AgentClient 等核心模块硬编码严重，新增功能必须修改现有代码。本次重构目标：**追加新功能时不需要修改源代码**。

### 新增文件（12 个）

| 文件 | 包 | 职责 |
|------|-----|------|
| `Lifecycle.java` | `service.lifecycle` | 服务生命周期接口（start/stop/shutdown） |
| `Resettable.java` | `service.lifecycle` | 可重置服务接口（reset） |
| `ServiceRegistry.java` | `service.lifecycle` | 服务注册表，统一管理 startAll/stopAll/shutdownAll/resetAll |
| `AlarmHandler.java` | `service.alarm` | 告警处理器接口（OCP 扩展点） |
| `SoundAlarmHandler.java` | `service.alarm` | 声音告警实现（从旧 AlarmService 提取） |
| `AlarmService.java` | `service.alarm` | 告警调度器（遍历所有 Handler 分发状态变化） |
| `FaceDetectionModel.java` | `service.detection` | 人脸检测模型接口（OCP 扩展点） |
| `MediaPipeFaceMeshModel.java` | `service.detection` | MediaPipe FaceMesh ONNX 实现（从旧 FaceDetectorService 提取） |
| `AgentProviderFactory.java` | `service.agent` | AI 提供者工厂接口（OCP 扩展点） |
| `OpenAiProviderFactory.java` | `service.agent` | OpenAI 兼容工厂实现 |
| `PromptBuilder.java` | `service.agent` | 提示词构建器接口（OCP 扩展点） |
| `DefaultPromptBuilder.java` | `service.agent` | 默认提示词实现（从旧 AgentClient 提取） |

### 修改文件

| 文件 | 变更 |
|------|------|
| `FatigueState.java` | 新增 `triggersAlarm()` / `getAgentStateLabel()` 方法，行为内聚到枚举常量 |
| `FaceDetectorService.java` | 注入 `FaceDetectionModel` 接口，协调器模式，ONNX 推理下沉到模型实现 |
| `AgentClient.java` | 使用 `AgentProviderFactory` + `PromptBuilder` 接口，不再硬编码 Provider |
| `MainController.java` | 使用 `ServiceRegistry` 管理生命周期，`AlarmService` 改用 Handler 链模式 |
| `module-info.java` | 新增 lifecycle/alarm/detection/agent 包的 opens 和 exports |

### 删除文件

| 文件 | 原因 |
|------|------|
| `service/AlarmService.java` | 已迁移至 `service/alarm/AlarmService.java`（Handler 链模式） |

### OCP 扩展场景（重构后）

| 新增功能 | 操作 | 需修改现有代码 |
|---------|------|--------------|
| 新增告警渠道（短信/振动/推送） | 创建 `XxxAlarmHandler implements AlarmHandler`，注册 | **无** |
| 换用 YOLO-Face 检测器 | 创建 `YoloFaceModel implements FaceDetectionModel`，注入 | **无** |
| 新增 AI 提供者（本地 LLM） | 创建 `XxxProviderFactory implements AgentProviderFactory`，注册 | **无** |
| 定制提示词策略 | 创建 `XxxPromptBuilder implements PromptBuilder`，注入 | **无** |
| 新增疲劳算法（多信号融合） | 创建 `XxxFatigueJudge`，注入到 Pipeline | **无** |
| 新增帧源（RTSP 流） | 创建 `RtspService implements FrameSource` | **无** |
| 新增设置面板页 | 创建 `XxxPanel implements SettingsPanel`，注册 | **无** |

### 编译验证

```
mvnw compile → BUILD SUCCESS (0 errors)
mvnw test    → ALL PASS
```

---

## 2026-07-17 · 阶段四 Part B：核心单元测试补充

**参与人**：coder 李（QoderWork 辅助）

### 背景

架构重构阶段四 Part B，为核心模块补充单元测试，确保重构后行为正确。

### 完成内容

**新增测试依赖**：Mockito 5.11.0（用于 mock FaceDetectorService、AutoExposureService 等具体类）

**新增 / 扩展测试文件**（共 100 个测试全部通过）：

| 测试文件 | 测试数 | 覆盖内容 |
|----------|--------|----------|
| FatigueJudgeTest | 13 | 滑窗加权计算、状态转换、置信度权重下限 0.5、无人脸衰减、重置 |
| LandmarkValidatorTest | 28 | 7 个 @Nested 类：isValidEyePoints/isValidEyeContour/spread/z 方差/hasFace/faceSpread |
| EarCalculatorTest | 27 | 5 个 @Nested 类：6/8 点 EAR 计算、平滑、FatigueState 阈值、基线校准、自适应阈值 |
| DetectionPipelineTest | 6 | 依赖注入、无人脸/有人脸/多脸选择、重置传播（Mockito mock + 真实对象集成测试） |
| D6EyeLockingTest | 26 | （已有，未修改）D6 眼部锁定稳定性 |

**关键发现**：
- FatigueJudge 窗口初始为空，N 帧闭眼 → N/N = 100%（非 N/windowSize）
- EarCalculator.calculateEar 的 `h < 1e-6` 检查使用欧氏距离，非纯水平分量

### 状态

✅ 完成 — 100 tests, 0 failures, 0 errors

---

## 2026-07-16 · 部署问题检测与记录

**参与人**：designer 樊

### 背景

在从 jar 包运行应用时，发现两个影响功能可用性的部署问题，需 coder 李 修复，改为designer樊修复。

### 问题 1：config.json 默认生成缺少关键配置段

**位置**：`AppConfig.java:482` → `generateDefaultConfig()`

当从 jar 运行且工作目录没有 config.json 时，自动生成的默认配置缺少以下关键配置段：

| 缺失段 | 影响 |
|--------|------|
| `database` | `isDatabaseEnabled()` 默认 false，数据库被跳过，人员档案全部失效 |
| `notification` | 通知弹窗配置缺失 |
| `agent` | 智能体配置缺失 |
| `camera.source/videoPath/videoLoop` | 视频源配置缺失 |
| `window.closeBehavior` | 关闭行为配置缺失 |
| `alarm.trimStart/trimEnd` | 报警截取配置缺失 |

### 问题 2：models 文件夹不存在

**位置**：`FaceRecognitionService.java:457` → `resolveProjectFile()`

- 模型路径 `models/arcface.onnx` 相对于项目根目录
- 从 jar 运行时，`resolveProjectFile()` 向上查找 `pom.xml` 来定位项目根目录
- Maven 仓库目录没有 `pom.xml`，所以找不到 models 文件夹
- 如果 classpath 也没有模型文件，`init()` 直接返回 false，人脸注册/识别功能全部不可用

### 修复建议

1. **问题 1**：在 `generateDefaultConfig()` 中补充所有缺失的配置段，确保默认配置完整
2. **问题 2**：改为从 classpath 加载模型文件，或提供配置项让用户指定模型路径

### 状态

⏳ 待 coder 李 修复（已分配至 PLAN.md D7 阻塞项）

---

## 2026-07-16 · 个人档案名称显示在摄像头识别结果列表（feat）

**参与人**：designer 樊（QoderWork 辅助）

### 背景

人脸识别模块已能将 bestFace 识别为 Person，但多脸监测卡片始终显示「人脸 #N」编号，个人档案（Person）的名称未呈现出来。本次打通「识别结果 → UI 卡片」的最后一公里。

### 完成内容

| 模块 | 文件 | 变更 |
|------|------|------|
| 流水线结果 | `PipelineResult.java` | 新增 `Map<Integer,Person> faceIdentities`（faceIndex→识别到的 Person）+ getter；`getIdentifiedPerson()` 向后兼容优先取 index 0 |
| 检测流水线 | `DetectionPipeline.java` | Step 9 由仅识别 bestFace 改为遍历所有脸执行 `identifyFace()`，结果写入 map |
| 监测卡片 | `MainController.java` | `updateFaceList(faces, faceIdentities)` 签名更新；卡片头部已识别只显示姓名（去编号），未识别保持「人脸 #N」 |

### 显示效果

| 场景 | 旧 | 新 |
|------|----|----|
| 已识别主脸 | 人脸 #1 | 樊志远 |
| 已识别次脸 | 人脸 #2 | 李明 |
| 未识别 | 人脸 #3 | 人脸 #3 |

### 提交记录

- `a8b2220` feat: 摄像头识别结果列表显示个人档案名称

### 说明

- `getIdentifiedPerson()` 仍返回 bestFace 结果，供 Session 关联逻辑使用，向后兼容
- 演示模式调用处传 `null`，不影响
- 逐帧记录（Record / records 表）暂未存 person_id，历史记录按人关联为后续工作

---

## 2026-07-16 · 重新启用 D6 眼部位置校验缓解关键点跳变 + Fat Jar 排除移动端

**参与人**：designer 樊（QoderWork 辅助）

### 背景

D6 阶段曾在 `EarCalculator` 加入三项位置校验（`checkEyeNoseRelationship` / `isInNoseRegion` / `checkLeftRightEyePosition`）缓解仰视跳鼻孔、俯视跳额头、鼻孔误检，但后续被「已移除重复 D6 位置校验」注释去除，导致 P1 问题回潮。本次将其重新启用，并与展开度检查**并联**。

### 完成内容

| 模块 | 文件 | 变更 |
|------|------|------|
| EAR 校验 | `EarCalculator.java` | `calculateAverageEar()` 恢复三项 D6 位置校验，与展开度检查串联：`leftUsable = leftD6Pass && leftSpread > 0.005`（俯仰 / 鼻部 / 左右眼配对约束） |
| 单元测试 | `D6EyeLockingTest.java` | 放宽鼻孔/鼻部区域判定阈值（眼鼻距 0.03→0.05、水平距 0.025→0.035），与实际收紧的拦截逻辑对齐 |
| Fat Jar | `pom.xml` | shade 插件 `<filters>` 排除 `android-*` / `native-image` / `module-info.class`，缩减打包体积（P2） |

### 提交记录

- `e64594b` fix: 重新启用 D6 眼部位置校验缓解关键点跳变 + Fat Jar 排除移动端

### 待办

- [ ] 真机回归：仰视/俯视/半脸/遮挡场景复测，确认 D6 校验实际拦截率（见 `docs/regression-test-checklist.md`）

---

## 2026-07-16 · 核心集成：Session/Record 持久化 + 人脸识别激活 + 人脸库管理 UI

**参与人**：designer樊+QoderWork 辅助

### 背景

项目三大拓展模块的核心代码已就绪，但 MainController 与各服务之间缺少串联——DetectionPipeline 创建时传 null（人脸识别未激活）、Session/Record 未被写入数据库、设置面板无法管理人脸。本次会话完成全部集成工作。

### 完成内容

| 模块 | 文件 | 变更 |
|------|------|------|
| 数据库+人脸识别初始化 | `MainController.java` | 新增 `initDatabaseAndRecognition()` 方法：初始化 DatabaseManager → FaceDataRepository → FaceRecognitionService → PersonRegistry，重建 DetectionPipeline 注入识别服务 |
| Session 生命周期 | `MainController.java` | `startNewSession()`/`endCurrentSession()` 方法：监测开始创建会话、停止时汇总统计并写入数据库 |
| Record 批量缓冲 | `MainController.java` | `bufferCurrentRecord()` 方法：每帧缓冲检测记录，每 30 帧定期 flush，shutdown 时 flush 剩余 |
| D13 联动 | `MainController.java` | `processFrame()` 中处理 `PipelineResult.getIdentifiedPerson()`，自动将 Session 关联到识别到的人员 |
| 资源清理 | `MainController.java` | `shutdown()` 新增：结束会话 → 释放人脸识别 → 关闭数据库连接池 |
| 人脸库管理 UI | `SettingsDialog.java` | `show()` 方法新增 PersonRegistry 参数（兼容旧调用）；人员列表 cell 显示人脸状态（✅/❌）；新增"注册人脸"按钮（从照片文件提取 embedding）和"删除人脸"按钮 |
| PersonRegistry 增强 | `PersonRegistry.java` | 新增 `getRecognitionService()` getter，供 UI 层直接调用特征提取 |

### 技术要点

- **数据库/人脸识别为可选模块**：`initDatabaseAndRecognition()` 用 try-catch 包裹，初始化失败不影响核心监测功能
- **Session 自动关联**：首次识别到人员时，自动将当前 Session 的 personId 更新为该人员
- **人脸注册流程**：FileChooser 选择照片 → OpenCV imread → 中心正方形裁剪 → ArcFace 提取 512 维 embedding → PersonRegistry.registerFace() 写入数据库

---

## 2026-07-16 · 修复闭眼检测失效 — 伪闭眼 EAR 注入 + 遮挡提示优先级修正

**参与人**：coder 李（QoderWork 辅助）

### 背景

多轮参数调优后闭眼检测仍然失效：完全闭眼时系统无法识别，疲劳值不上升。经排查发现根因是 `assessQuality()` 在双眼完全闭合时返回 `FaceQuality.INVALID`（眼部关键点坍塌导致 eyeSpread < 0.005），引发两个连锁故障。

### 根因分析

| # | 故障链 | 说明 |
|---|--------|------|
| 1 | EAR 历史"保持不动"等于"假装睁眼" | EAR 无效时保持历史不变，但历史中全是睁眼的高 EAR 值（0.2+），最小值滤波器输出仍为高值 → FatigueJudge 误判为睁眼 |
| 2 | 遮挡提示被 INVALID 拦截 | 判定顺序为 `INVALID → NO_FACE`，闭眼时人脸质量被标记 INVALID，直接显示"未检测到人脸"，`!earValid` 检查永远轮不到 |

### 修复内容

| # | 文件 | 修复 |
|---|------|------|
| 1 | MainController.java | EAR 无效时注入伪闭眼 EAR（0.005）替代保持历史不变，最小值滤波器立刻捕获极低 EAR → FatigueJudge 正确识别闭眼 |
| 2 | MainController.java | 遮挡提示判定中 `!earValid` 检查移到 `INVALID quality` 之前，闭眼时正确显示"眼部遮挡"而非"未检测到人脸" |
| 3 | EarCalculator.java | EAR 范围下限从 0.03 降到 0.01，允许极低 EAR 值通过验证 |

### 前序修复（同一会话早些时候）

| 修复 | 说明 |
|------|------|
| 废除陈旧 EAR 回放 | 闭眼时不再回放 lastValidEar（睁眼值），改为保持历史不变（后续再改为注入伪闭眼 EAR） |
| 最小值平滑滤波 | 从均值滤波改为最小值滤波，防止 1 帧低 EAR 被 4 帧高 EAR 稀释 |
| 无人脸帧注入伪睁眼 EAR | 无人脸时注入 EAR=1.0 使疲劳指数自然衰减 |

### 编译验证

```
mvnw compile → 0 errors
mvnw compile    → BUILD SUCCESS (41 source files)
```

---

## 2026-07-16 · 下载 ArcFace 模型 + 修复 NHWC/NCHW 输入格式不匹配

**参与人**：QoderWork 辅助

### 完成内容

| 项目 | 说明 |
|------|------|
| 模型下载 | `models/arcface.onnx`（~130MB），来源 HuggingFace garavv/arcface-onnx（hf-mirror.com 镜像） |
| 模型验证 | Python onnx 库验证输入 `[0, 112, 112, 3]` NHWC，输出 `[0, 512]`，符合预期 |
| Bug 修复 | `FaceRecognitionService.java` 原代码使用 NCHW `[1, 3, 112, 112]` 输入，但模型实际期望 NHWC `[1, 112, 112, 3]` |

### NHWC/NCHW 修复详情

| 文件 | 变更 |
|------|------|
| `FaceRecognitionService.java` | `matToCHW()` → `matToNHWC()`：数据布局从通道优先改为逐像素 RGB 交错；tensor shape 从 `{1,3,112,112}` 改为 `{1,112,112,3}` |
| `FaceRecognitionService.java` | `warmup()` 中 dummy tensor shape 同步修正为 NHWC |
| `models/README.md` | arcface.onnx 输入格式从 NCHW 修正为 NHWC，文件大小从 ~63MB 修正为 ~130MB |

### 编译验证

```
mvnw compile → 0 errors
```

---

## 2026-07-15 · 实现人脸识别核心模块（D11-D13）

**参与人**：designer 樊

### 背景

按迭代计划推进拓展二（人脸识别），完成 D11-D13 的核心代码开发。

### 完成内容

| 模块 | 文件 | 说明 |
|------|------|------|
| FaceRecognitionService | `service/FaceRecognitionService.java` | ArcFace ONNX 模型加载、512维 embedding 提取、余弦相似度比对、L2 归一化 |
| PersonRegistry | `service/PersonRegistry.java` | 人脸注册管理、未知脸跟踪、注册流程、缓存管理 |
| Person 实体 | `db/entity/Person.java` | 新增 `embedding` 字段（byte[]） |
| FaceDataRepository | `db/FaceDataRepository.java` | 新增 `updateEmbedding()`、`getAllPersonsWithEmbedding()` |
| PipelineResult | `service/pipeline/PipelineResult.java` | 新增 `identifiedPerson` 字段 |
| DetectionPipeline | `service/pipeline/DetectionPipeline.java` | 集成人脸识别：提取人脸裁剪 → embedding → 识别 |
| schema.sql | `resources/sql/schema.sql` | persons 表新增 `embedding BLOB` 列 |

### 技术方案

- **模型**：ArcFace ResNet100 (int8 量化)，输入 112×112 RGB，输出 512 维 L2 归一化向量
- **比对**：余弦相似度（L2 归一化后等价于点积），默认阈值 0.6
- **存储**：float32 数组序列化为 byte[]，存储在 PostgreSQL BLOB 列
- **流程**：FaceDetectorService 检测人脸 → 裁剪区域 → ArcFace 提取 embedding → 与数据库比对

### 提交记录

- `52ecf4b` feat: 实现人脸识别核心模块（D11-D13）

### 待完成

- [x] ✅ 下载 ArcFace 模型文件（`models/arcface.onnx`）
- [ ] 设置面板「人脸库管理」UI（D14）
- [ ] 识别到的人 → 自动关联历史记录（D13 联动）

---

## 2026-07-15 · 团队分工调整：答辩核心明确

**参与人**：designer 樊

### 背景

明确答辩阶段的分工，确定 ppter 沈为答辩核心上台人，重新划分文档职责。

### 分工调整

| 角色 | 调整前 | 调整后 |
|------|--------|--------|
| designer 樊 | 项目规划、UI 实现、模块集成、打包部署、答辩主讲 | 项目规划、UI 实现、模块集成、打包部署、**技术文档（task/spec/plan）** |
| ppter 沈 | UI 设计方案、答辩 PPT、演示视频、用户手册、测试验收 | **上台答辩**、与班级文档交互、PPT 制作、演示视频、用户手册、其他文档更新 |

### 文档职责划分

| 文档类型 | 负责人 |
|----------|--------|
| 技术文档（task/spec/plan） | designer 樊 |
| 班级下发文档 | ppter 沈 |
| 其他文档（UI设计/用户手册/PPT/竞品/配色/数据隐私） | ppter 沈 |
| CHANGELOG | 全员 |

### 答辩冲刺阶段（D17-D20）调整

- D20 终验：沈作为上台答辩人，樊负责技术问题解答，李负责现场演示

---

## 2026-07-15 · 数据库基础设施检测与验证

**参与人**：designer 樊

### 背景

对项目数据库配置进行全面检测，验证 PostgreSQL 容器化部署是否就绪。

### 检测结果

| 层面 | 状态 | 说明 |
|------|------|------|
| Maven 依赖 | ✅ 已声明 | PostgreSQL JDBC 42.7.3、HikariCP 5.1.0、H2 2.2.224 |
| 配置文件 | ✅ 已就绪 | config.json 中 database 配置完整 |
| Docker 部署 | ✅ 已验证 | docker-compose.yml 配置正确 |
| 容器启动 | ✅ 成功 | fatigue-postgres 容器运行正常，端口 5432:5432 |
| Java 代码 | ❌ 未实现 | 无 JDBC 连接、无 DAO 层、无 SQL 操作 |

### 数据库配置详情

| 配置项 | 值 |
|--------|-----|
| 数据库类型 | PostgreSQL 16 |
| 连接地址 | jdbc:postgresql://localhost:5432/fatigue |
| 用户名/密码 | fatigue / fatigue123 |
| 最大连接池 | 5 |
| 降级方案 | H2 内存数据库 (MODE=PostgreSQL) |

### 状态总结

数据库属于项目"拓展三"阶段（D10-D13），当前状态：
- ✅ 依赖声明完成
- ✅ 配置文件就绪
- ✅ Docker 容器已启动并验证
- ❌ Java 数据库访问层（DAO/Repository）尚未实现
- ❌ AppConfig.java 中无数据库配置的 getter/setter
- ❌ 无 SQL 语句（建表/增删改查）

### 文档更新

| 文档 | 更新内容 |
|------|----------|
| PLAN.md | D10 数据库基础设施标记已完成（含容器启动验证） |
| task.md | 新增"PostgreSQL 容器启动验证"任务标记为已完成 |

---

## 2026-07-14 · D7 回归测试：发现问题与修复建议

**参与人**：designer 樊

### 回归测试概况

在 `regression-test/D6-fix-lighting-angle-occlusion` 分支执行光照/角度/遮挡场景全面复测。

| 场景 | 测试项数 | 通过 | 未通过 |
|------|---------|------|--------|
| 光照场景 | 5 | 待测 | 0 |
| 角度场景 | 5 | 待测 | 3（A4俯视、A5仰视） |
| 遮挡场景 | 6 | 待测 | 2（O5半边脸、O6半眼遮挡） |
| D6 专项 | 3 | 待测 | 0 |

### 发现的问题

| # | 问题 | 现象 | 优先级 |
|---|------|------|--------|
| 1 | 仰视关键点误跳 | 眼睛检测跳到鼻孔 | P1 |
| 2 | 俯视关键点误跳 | 眼睛检测跳到脑门 | P1 |
| 3 | 眼睛轮廓脱离 | 半边脸移出窗口 + 仰视时，眼睛关键点与轮廓拟合脱离 | P2 |
| 4 | 鼻孔误检为眼睛 | 半只眼睛被遮挡时，鼻孔被误认为第二只眼睛 | P1 |

### 修复建议

| 问题 | 修复方案 |
|------|----------|
| 仰视/俯视误跳 | 增加 Z 轴深度约束；利用眼睛轮廓椭圆长短轴比例过滤；增加俯仰角检测 |
| 眼睛轮廓脱离 | 人脸部分遮挡时切换轮廓优先模式；增加眼睛关键点与轮廓中心距离约束；人脸置信度低时暂停轮廓显示 |
| 鼻孔误检 | 增加左右眼配对约束（对称性、水平线）；排除鼻孔区域；增加眼睛区域大小约束；单眼模式 |

### 文档更新

| 文档 | 变更 |
|------|------|
| docs/regression-test-checklist.md | 新建，含完整测试清单与修复建议 |
| docs/task.md | D7 回归测试状态更新为进行中 |
| docs/PLAN.md | D7 designer 樊任务状态更新为进行中 |

---

## 2026-07-14 · JavaFX 警告 Bug 修复完成

**参与人**：coder 李

### Bug 修复

| Bug | 状态 | 说明 |
|-----|------|------|
| JavaFX "Unsupported JavaFX configuration" 警告 | ✅ 已修复 | 启动时控制台警告已消除 |

### 修复说明

该警告为 P2 级别问题，不影响功能但影响部署专业度。coder 李 已完成修复，启动时不再输出模块加载警告。

---

## 2026-07-14 · D7 任务进展更新

**参与人**：designer 樊

### 任务变更

| 任务 | 负责人 | 状态 | 说明 |
|------|--------|------|------|
| 软件单体式重构 | coder 李 | ✅ 已完成 | D7 核心重构任务完成 |
| 第一阶段录制视频 | ppter 沈 | 🔄 调整 | 改为提交进度报告（非演示视频） |

### 调整说明

1. **coder 李 单例重构完成**：完成了 D7 计划中的软件单体式重构任务，提升了代码结构的可维护性。
2. **ppter 沈 工作内容调整**：根据项目实际进展，将 D6 计划中的"录制第一阶段演示视频"调整为"提交进度报告"，更符合当前阶段需求。

---

## 2026-07-14 · D6 交互问题修复验证（designer 樊 逐项确认）

**参与人**：designer 樊

### 验证结果

D5 端到端测试发现的 5 个交互问题已由 coder 李（#1/#2/#3）和 designer 樊（#4/#5）完成修复，designer 樊 逐项回归验证通过。

| # | 问题 | 修复人 | 验证结论 |
|---|------|--------|----------|
| 1 | 自动曝光默认未启用 | 李 | ✅ config.json / AppConfig getter / 默认生成三层一致为 true |
| 2 | 半手遮脸错误猜测眼部位置 | 李 | ✅ FaceDetector 空间验证 + EarCalculator EAR 范围过滤，多层防御 |
| 3 | 抬头/低头关键点误跳 | 李 | ✅ 眼鼻距离空间检测 + EAR 跳变时序检测，双重机制 |
| 4 | 摄像头前遮挡物无提示 | 樊 | ✅ OcclusionHint 枚举 + 5帧防抖 + UI浮层显示"请勿遮挡人脸" |
| 5 | 无摄像头无法演示 | 樊 | ✅ FrameSource 抽象 + VideoFileService + 演示模式 + 设置面板UI |

---

## 2026-07-14 · D6 任务调整：PostgreSQL 转交 + 新增 coder 李 任务

**参与人**：designer 樊

### 任务变更

| 变更 | 说明 |
|------|------|
| PostgreSQL 选型；JDBC 依赖 | 负责人由 coder 李 → designer 樊（D10） |
| 新增：软件单体式重构 | coder 李（D7） |
| 新增：config 首次启动生成 | coder 李（D7） |

---

## 2026-07-14 · D6 眼部关键点误跳 Bug 修复

**参与人**：coder 李

### 背景

D5 端到端测试发现两个 P1 级 Bug：半手遮脸时模型错误猜测眼部位置产生错误 EAR，以及抬头/低头时关键点跳到鼻孔/额头。coder 李 在 D6 完成了修复。

### Bug 修复

| # | 严重性 | 问题 | 修复方式 |
|---|--------|------|----------|
| 1 | P1 | 半手遮脸时模型错误猜测眼部位置（产生错误 EAR） | 增加眼部关键点置信度过滤 |
| 2 | P1 | 抬头关键点跳到鼻孔，低头跳到额头 | 增加 Z 值/关键点索引验证 |

### 编译验证

```
mvn clean compile    → BUILD SUCCESS
mvn test             → 通过
```

---

## 2026-07-13 · D7 编译修复 + 音频截取优化 + 视频切换修复

**参与人**：coder 李、designer 樊（opencode 辅助）

### 背景

D6 提交后发现 MainController.java 存在多处代码拼接错误导致编译失败，同时 coder 李 完成了音频截取功能优化和视频切换修复。

### Bug 修复

| # | 严重性 | 文件 | 问题 | 修复 |
|---|--------|------|------|------|
| 1 | CRITICAL | MainController.java | `drawWaves()` 方法中 for 循环体被替换为演示模式 UI 更新代码，导致方法未正确闭合，`generateDemoFace()` 和 `drawEyeLandmarks()` 编译报错 `';' expected` | 删除损坏的旧 `initWaveAnimation()` + `drawWaves()` 方法，波纹绘制已在底部新版 `initWaveAnimation()` 中实现 |
| 2 | CRITICAL | MainController.java | `processDemoFrame()` 末尾被误插入 shutdown 资源清理代码，缺少 `Platform.runLater` UI 更新 | 移除误插入的 shutdown 代码，恢复演示模式 UI 更新逻辑 |
| 3 | HIGH | MainController.java | `drawEyeLandmarks()` 中混入了 `updateFaceList()` 的卡片构建代码（VBox/HBox/ProgressBar 等），引用不存在的变量 `stateStyleClass`、`faceFatigueIndex` | 移除误插入的卡片 UI 代码 |
| 4 | HIGH | MainController.java | `drawEyeContour()` 中存在旧版边界框计算代码重复，引用不存在的 `xPoints`/`yPoints` 变量 | 移除旧版重复代码 |
| 5 | MED | VideoFileService.java | 视频切换摄像头后无法正常切换 | 修复视频源切换逻辑 |

### 功能优化

| 文件 | 变更 |
|------|------|
| SettingsDialog.java | 音频截取功能优化 |
| OcclusionHint.java | 遮挡提示文案优化 |
| FrameSource.java | 帧源接口优化 |
| VideoFileService.java | 视频文件服务优化 |
| config.json | 配置项更新 |

### 代码清理

| 变更 | 说明 |
|------|------|
| 清理备份文件 | 移除非项目必要文件 |
| 启用摄像头自动曝光 | AutoExposureService 默认启用 |
| 修正目录结构 | 规范化项目目录 |

### 编译验证

```
mvn clean compile    → BUILD SUCCESS
mvn test             → 通过
```

---

## 2026-07-12 · D6 遮挡提示优化 + 离线演示模式

**参与人**：designer 樊（opencode 辅助）

### 背景

D5 代码审查发现摄像头前有遮挡物时无任何提示（仅显示"暂无检测到人脸"），且答辩时摄像头可能不可用需离线演示模式。本次实现两项 P2/P1 功能。

### 新增文件

| 文件 | 说明 |
|------|------|
| `OcclusionHint.java` | 遮挡提示枚举（NONE / NO_FACE / EYES_OCCLUDED / LOW_QUALITY），附带中文消息 |
| `FrameSource.java` | 帧源抽象接口（setFrameCallback / start / stop / isRunning），摄像头和视频文件统一抽象 |
| `VideoFileService.java` | 视频文件帧源，FFmpegFrameGrabber 逐帧读取，支持循环播放，按原始帧率播放 |

### 重大修改

| 文件 | 变更 |
|------|------|
| `CameraService.java` | 实现 `FrameSource` 接口，所有方法添加 `@Override` |
| `AppConfig.java` | 新增 `getCameraSource/setCameraSource`、`getVideoPath/setVideoPath`、`getVideoLoop/setVideoLoop` |
| `config.json` | 新增 `"source": "camera"`、`"videoPath": ""`、`"videoLoop": true` |
| `MainController.java` | `CameraService` → `FrameSource activeSource` 多态切换；新增遮挡检测逻辑（5 帧防抖）；新增 `onSelectVideoFile()`、`updateSourceModeLabel()`、`updateOcclusionHintUI()`、`getEmptyStateMessage()` |
| `SettingsDialog.java` | 新增"演示"分类：视频源下拉框、视频文件浏览、循环播放复选框 |
| `main.fxml` | 工具栏新增 `videoFileButton`；视频区新增 `occlusionHintLabel`（StackPane 覆盖层）；状态栏新增 `sourceModeLabel` |
| `style.css` | 新增 `.occlusion-hint`（琥珀色背景半透明浮层）、`.btn-video-file`（薰衣草风格按钮） |

### Bug 修复

| 问题 | 修复 |
|------|------|
| FXML 中 Button 不支持 `toolTipText` 属性（编译警告 + 无效果） | 移除 FXML 属性，改用 `Tooltip.install(button, new Tooltip(...))` 在 `initialize()` 中程序化设置 |

### 遮挡检测算法

```
FaceQuality=INVALID && !earValid && staleEarFrameCount >= 5 → EYES_OCCLUDED ("请勿遮挡摄像头")
FaceQuality=INVALID && !earValid && staleEarFrameCount <  5 → NO_FACE      ("未检测到人脸")
FaceQuality=LOW    && !earValid                              → LOW_QUALITY  ("画面质量较差")
```

### 编译验证

```
mvn clean compile    → 21 source files, 0 errors
mvn test             → 4 tests, 0 failures
mvn javafx:run       → BUILD SUCCESS，遮挡提示和视频文件切换正常工作
```

---

## 2026-07-11 · D5 端到端测试准备：代码审查 + 功能梳理

**参与人**：designer 樊（opencode 辅助）

### 背景

项目自 D4 发布 v1 后，coder 李 在此前会话中继续推进了多项功能，包括自适应 EAR、人脸质量评估、自动曝光、通知弹窗、云端智能体集成等。但这些变更未记录到 CHANGELOG 中。

### D5 代码审查发现的潜在问题

| # | 严重性 | 文件 | 问题 | 建议 |
|---|--------|------|------|------|
| 1 | MED | AutoExposureService.java:100 | `measureBrightness()` 每帧创建新的 `OpenCVFrameConverter.ToMat()`，浪费资源 | 复用 FaceDetector 的 converter 或使用共享实例 |
| 2 | MED | FaceDetector.java:626-633 | `detectAll()` 排序使用 `imageWidth × imageHeight`（全图尺寸），所有脸相同，面积排序无效 | 应使用 face ROI 的宽×高 |
| 3 | LOW | MainController.java:1080,1087 | 网络监测线程非 daemon，可能阻止应用退出 | 设置 `t.setDaemon(true)` |
| 4 | LOW | AgentClient.java:170-174 | `shutdown()` 后立即 `reload()`，旧 executor 可能未完全停止 | 添加 `awaitTermination` 或使用原子引用 |
| 5 | LOW | FaceDetector.java:538,543,638-643 | `frontalFaces.close()` / `profileFaces.close()` 在 try 和 finally 中双重调用 | 仅在 finally 中关闭 |

### 近期新增功能梳理（D4 后）

| 功能 | 文件 | 说明 |
|------|------|------|
| 自适应 EAR 基线校准 | EarCalculator.java | 自动校准用户睁眼 EAR 基线，60 帧采样 + EMA 更新 |
| 自适应 EAR 阈值 | EarCalculator.java | 基于 60 帧 EAR 范围自动计算闭眼阈值 |
| 陈旧 EAR 回退 | MainController.java | 眼睛短暂不可见时回退到最近有效 EAR，30 帧超时 |
| 置信度加权疲劳判定 | FatigueJudge.java | 低质量 EAR 帧（回退）权重 0.3，避免退化数据影响 |
| 人脸质量评估 | FaceQuality.java + FaceDetector.java | HIGH/MEDIUM/LOW/INVALID 四级质量评估 |
| 侧脸检测 | FaceDetector.java | Haar 侧面级联 + 正脸级联并行检测 + NMS 去重 |
| 自动曝光 | AutoExposureService.java | P 控制器 + EMA 平滑，自动调节画面亮度 |
| 右下角通知弹窗 | NotificationPopup.java | 严重疲劳时自动弹出通知，淡入淡出 |
| 云端智能体集成 | AgentClient.java + OpenAiCompatibleProvider.java | OpenAI 兼容 API，异步调用，疲劳预警时触发 |
| 网络状态监测 | MainController.java | 每 10 秒检测网络连通性，底部状态栏显示 |
| 关闭行为配置 | AppConfig.java + App.java | 支持"每次询问/最小化到托盘/直接退出"三种模式 |
| 报警音效截取 | SettingsDialog.java | 超过 7.5 秒的音频可截取片段使用 |
| 多音效选择 | AppConfig.java + SettingsDialog.java | 内置 4 种音效 + 自定义文件 |

### 编译验证

```
mvn clean compile    → 21 source files, 0 errors
mvn test             → 4 tests, 0 failures
```

---

## 2026-07-10 · 全量文档同步：暖色调/薰衣草主题 + 设置面板 + 系统托盘

**参与人**：designer 樊（QoderWork 辅助）

### 背景

coder 李 在此前会话中独立完成了以下重大改动：
- CSS 主题从 浅色/靛蓝 → 暖色调/薰衣草（#FDF6F0 暖白霜 + #C3AED6 薰衣草紫 + 薄荷/浅琥珀/珊瑚粉三态）
- 新增 SettingsDialog.java（齿轮设置面板，运行时调参，读写 config.json）
- 新增 SystemTrayManager.java（系统托盘后台运行，AWT + Swing JPopupMenu）
- 配置格式从 config.properties → config.json（Gson 序列化）
- 新增 4 个 WAV 音效文件（alert.wav / beep.wav / chime.wav / ding.wav）
- App.java 集成 SystemTrayManager

但 MD 文档仍停留在旧版（浅色/靛蓝主题 + config.properties），导致文档与代码严重脱节。

### 文档更新清单

| 文档 | 主要更新 |
|------|----------|
| UI设计方案 | 全量重写：暖色调/薰衣草主题色板、实际 FXML 骨架、实际 CSS 类名、设置面板文档、系统托盘交互 |
| 用户手册 | 配色改为薄荷/浅琥珀/珊瑚粉、config.json 格式、设置面板使用说明、系统托盘使用说明、FAQ 更新 |
| 答辩PPT大纲 | 视觉风格改为暖色调/薰衣草、新增设置面板和系统托盘为已完成功能、多脸独立追踪标记为已完成 |
| README.md | 目录结构新增 SettingsDialog/SystemTrayManager/config.json/audio、Maven 依赖新增 Gson、疲劳指数表配色更新、TODO 标记齿轮设置和后台运行为已完成 |
| PLAN.md | 已完成工作配色描述更新、TODO 标记齿轮设置和后台运行为已完成 |
| 配色方案 | 验证与 CSS 一致（薄荷/浅琥珀/珊瑚粉色值准确） |
| 竞品参考 | 配色方案列更新 |

### 代码修复

| 文件 | 变更 |
|------|------|
| FatigueState.java | 枚举颜色从 #3A7BD5/#7B5CB8/#D44060 → #A8E6CF/#FFD3B6/#FF8B94，Javadoc config.properties → config.json |
| main.fxml | 注释从"浅色/靛蓝主题"改为"暖色调/薰衣草主题" |

---

## 2026-07-09 · 任务分配：齿轮设置面板 + 后台运行 → coder 李

**参与人**：designer 樊（QoderWork 辅助）

### 1. 齿轮设置面板（P1）

- 工具栏添加齿轮图标按钮，点击弹出设置面板
- 设置面板支持运行时修改参数：EAR 阈值、滑窗大小、疲劳黄色/红色阈值、人脸丢失超时等
- 修改后实时写入 config.json，AppConfig 热加载生效
- 负责人：coder 李

### 2. 后台运行（P2）

- 窗口最小化时缩至系统托盘（SystemTray），摄像头继续采集
- 托盘右键菜单：恢复窗口 / 暂停监测 / 退出
- JavaFX Stage 配合 AWT SystemTray 实现（JavaFX 原生不支持托盘）
- 负责人：coder 李

### 3. 文档同步更新

- `PLAN.md`：当前阻塞项新增两条任务行；D9 行 coder 李列添加齿轮设置和后台运行标记
- `README.md`：TODO P2 列表新增两条待办

---

## 2026-07-09 · UI 改版：浅色/靛蓝主题 + 卡片式多脸监测

**参与人**：designer 樊（QoderWork 辅助）

### 1. UI 改版：运行时长移至底部状态栏

- timeLabel 从右侧仪表盘 "③ 状态·枫钟" 区域移至底部状态栏右侧
- 底部状态栏布局：`[⚗ 观测已启] [画境] [模型在线] [--- 弹性间距 ---] [⏳ 运行时长: mm:ss] [|] [水仙十字结社·司巡察]`

### 2. 多人脸编号标注

- drawEyeContour() 新增 faceNumber 参数，标签格式从 "EAR: x.xxx" 改为 "#N EAR: x.xxx"
- N 为人脸编号（按面积降序，#1 = 最大脸/主脸）
- 矩形框左上角标签背景宽度从 70px 增加到 95px 以容纳编号

### 3. 多脸监测列表（④ 区域）

- 右侧仪表盘新增 "④ 多脸监测" 区块，含 ScrollPane + VBox(faceListPane)
- updateFaceList() 方法：每帧动态构建人脸行，每行显示编号(#N)、EAR 值、疲劳状态
- 疲劳状态颜色跟随三态：柔翡翠(≥0.25)/金琥珀(0.2-0.25)/珊瑚红(<0.2)
- 无人脸时显示 "未检测到人脸" 提示

### 4. style.css 新增多脸列表样式

- `.face-list-scroll`: 透明背景 + 隐藏滚动条
- `.face-list-pane`: 透明容器
- `.face-item`: 浅海青底卡片 + 柔金边框 + hover 波光蓝高亮
- `.face-id`: 柔金色编号
- `.face-ear`: 米白暖光 EAR 值
- `.face-state`: 三态色状态文字

### 5. FaceDetector 原生内存修复

| 严重性 | 问题 | 修复 |
|--------|------|------|
| CRITICAL | detectAll() 中 RectVector.get() 返回内部数组指针，RectVector 被 GC 后指针悬挂导致 JVM EXCEPTION_ACCESS_VIOLATION 崩溃 | 改用 `List<int[]>` 立即提取 Rect 原始值(x,y,w,h)，随后 faces.close() |
| HIGH | RectVector 和 Size 对象从未释放（原生内存泄漏） | 添加 finally 块，所有 native 对象(gray/faces/minSize/maxSize/resized/inputSize)统一 close()/release() |

### 6. 编译验证

```
mvn compile → 11 source files, 0 errors
mvn javafx:run → BUILD SUCCESS，多人脸编号正常显示，列表实时更新
```

---

## 2026-07-09 · 眼部轮廓不可见 Bug 修复 + 多人脸检测 + 波纹动画

**参与人**：designer 樊（QoderWork 辅助）

### 严重 Bug 修复：眼部轮廓始终不可见

**根因**：`isValidEye()` 的阈值基于归一化坐标 (0-1) 设计（`spreadX < 0.005`、`p.x() > 1.1`），但 `drawEyeLandmarks()` 传入的是 `FaceLandmarks.getLeftEyeContourPoints()` 的**像素坐标**。

**影响**：对于 640×480 的摄像头，眼睛像素坐标 spreadX ≈ 30px，远超阈值 1.1 → **所有眼睛被判定为不可见，一帧都不画**。

**修复**：
| 文件 | 变更 |
|------|------|
| MainController.java | 新增 `normalizePoints()` 辅助方法，将像素坐标除以 imageWidth/imageHeight 归一化到 0-1 后再传给 `isValidEye()`；复用已获取的 `leftContour`/`rightContour` 变量避免重复调用 |

### preserveRatio 修复：Canvas 坐标与视频画面不对齐

**根因**：FXML 中 ImageView 的 `preserveRatio="true"` 在摄像头宽高比非精确 4:3 时（如 16:9），图像会在 640×480 的 ImageView 内 letterbox，但 Canvas 始终以满幅 640×480 坐标绘制，导致轮廓线和实际眼睛位置错位。

**修复**：
| 文件 | 变更 |
|------|------|
| main.fxml | ImageView `preserveRatio="true"` → `preserveRatio="false"`，确保图像始终拉满 640×480 与 Canvas 坐标系一致 |

### landmarkCanvas 层级加固

**修复**：在 `initialize()` 中添加 `landmarkCanvas.toFront()`，显式确保 Canvas 在硬件加速渲染的 ImageView 之上。

### .gitignore 更新

添加 `!models/*.onnx` 和 `!models/*.xml` 反向规则，确保 face_mesh.onnx 和 haarcascade XML 不被意外忽略。

### 多人脸检测（detectAll）— 前次会话实现

**流程**：Haar cascade 检测人脸区域 → 按面积降序 → 逐脸裁剪 expand 30% → resize 256×256 → ONNX 推理 → 坐标映射回原图。主脸柔翡翠色 #68C3A0，其他脸海雾紫 #7B6E9E。

### 水下波纹动画（initWaveAnimation）— 前次会话实现

Canvas(640×480) + Timeline(50ms) 驱动 3 层正弦波光纹：柔金(0.5α)、柔翡翠(0.35α)、沧澜蓝(0.25α)，mouseTransparent + managed=false 插入 videoPane 最底层。

### 编译验证

```
mvn compile        → 11 source files, 0 errors
mvn javafx:run     → BUILD SUCCESS，眼部轮廓正常叠加在视频之上
```

---

## 2026-07-09 · 璃月星夜 → 枫丹潮汐 UI 主题迁移

**参与人**：designer 樊（QoderWork 辅助实现）

### 背景

基于 `UI设计方案_疲劳监测系统.md` 枫丹潮汐设计方案，将原璃月星夜主题全量迁移至枫丹潮汐主题。涉及 5 个源文件的全局配色替换、文字标签更新和注释同步。

### 设计差异

| 元素 | 旧（璃月星夜） | 新（枫丹潮汐） |
|------|--------------|--------------|
| 背景 | `#0B1A2E` 渊海蓝 | `#0C1828` 深海青 |
| 金色 | `#D4AF37` 琥珀金 | `#C9B78A` 柔金 |
| 正常色 | `#7BE0AD` 翠青 | `#68C3A0` 柔翡翠 |
| 轻度色 | `#F5D742` 明黄 | `#CEA85E` 金琥珀 |
| 重度色 | `#FF6B35` 焰红 | `#D5634A` 珊瑚红 |
| 主文字 | `#F5E6C8` 琉璃白 | `#E4D7C3` 米白暖光 |
| 次文字 | `#908A70` | `#A09780` 灰褐 |

### 文件变更

| 文件 | 主要变更 |
|------|----------|
| `FatigueState.java` | 三态颜色值更新：NORMAL `#68C3A0`（柔翡翠）、YELLOW `#CEA85E`（金琥珀）、RED `#D5634A`（珊瑚红）；注释从翠青/明黄/焰红改为柔翡翠/金琥珀/珊瑚红，元素对应从风/岩/火改为水/金/火 |
| `style.css` | 全量重写为枫丹潮汐主题：新增 CSS 变量声明（`.root` 下）；背景渐变 `#0C1828→#112236→#1A2D46`；工具栏渐变 `#0F1E32→#1C3255→#0F1E32`；金色装饰 `#C9B78A`；进度条轨道改为 `rgba(255,255,255,0.1)` 半透亮；fatigue-ring 添加 `dropshadow` 辉光效果；按钮 hover 背景 `rgba(201,183,138,0.2)`；所有注释从"璃月"改为"枫丹潮汐" |
| `main.fxml` | 工具栏标题添加副标题"枫丹·水仙庭 \| 潮汐"；区块标题改为 ①水文·实时EAR、②潮汐·疲劳指数、③状态·「枫钟」；底部状态栏："⚗ 观测已启"、"模型在线"、"水仙十字结社·司巡察"；字体改为 Noto Sans CJK SC |
| `MainController.java` | 硬编码颜色替换：`#908A70`→`#A09780`（2处状态指示灯）、`#7BE0AD`→`#68C3A0`（轮廓绘制色）、`#F5D742`→`#CEA85E`（EAR虚线色）；注释同步：翠青→柔翡翠、璃月→枫丹、明黄→金琥珀；恢复丢失的 `drawEyeLandmarks`/`drawEyeContour`/`drawEARPoints` 三个眼部绘制方法 |
| `App.java` | 窗口标题："人物疲劳监测摄像头 · 璃月星夜" → "人物疲劳监测摄像头 · 枫丹潮汐" |

### 文档同步更新

| 文档 | 变更 |
|------|------|
| README.md | 风险表 5 项标记 ✅；删除 6 条重复旧 TODO；OpenCV DNN → ONNX Runtime；config 参数 6→7 |
| 用户手册 | 新增 `face.lost.timeout=180` 配置项说明；FAQ 中 DNN 推理 → ONNX Runtime 推理 |
| 答辩PPT大纲 | 技术栈描述 OpenCV DNN → ONNX Runtime；Q&A 中 DNN 推理 → ONNX Runtime 推理 |

### 编译与运行验证

```
mvn compile        → 11 source files, 0 errors
mvn javafx:run     → BUILD SUCCESS
模型加载            → ONNX Runtime 正常，input shape [1,256,256,3]
人脸检测            → 每帧 478 关键点，Identity tensor shape [1,1,1,1434]
摄像头启动          → 正常
```

---

## 2026-07-09 · Fat Jar 打包验证 & 原生库加载修复

**参与人**：coder 李（QoderWork 辅助）

### 问题：编译错误修复

MainController.java 中存在两处编译错误：
1. `drawEyeLandmarks(landmarks)` 方法未定义（designer 樊待实现的功能）
2. `fatigueBar` 字段未声明（FXML 中尚未添加该组件）

**修复**：暂时注释掉这两处引用，添加 TODO 标记，待 designer 樊实现后启用。

### 问题：Fat Jar 打包与原生库加载

**需求**：将项目打包为可执行 fat jar，验证在 Windows 10/11 上正常运行。

**解决方案**：

| 文件 | 变更 |
|------|------|
| pom.xml | shade plugin 增加 `<filters>` 排除签名文件（`META-INF/*.SF`、`*.DSA`、`*.RSA`），避免 `SecurityException`；增加 `ServicesResourceTransformer` 合并 SPI 配置文件 |

### 验证结果

```
mvn package -DskipTests   → BUILD SUCCESS
fat jar 大小              → ~766 MB（javacv-platform 包含全平台原生库）
java -jar 运行            → 启动成功
ONNX Runtime 模型加载     → 正常（input shape [1,256,256,3]）
摄像头启动                → 正常
```

### 注意事项

- Fat jar 体积较大（766 MB），主要因为 `javacv-platform` 包含所有平台（Windows/Linux/macOS/ARM）的原生库。如需优化体积，可替换为平台特定依赖（如 `javacv` + `windows-x86_64` classifier），可将体积降至 ~200 MB。
- 运行 fat jar 时，`models/face_mesh.onnx` 和 `config.properties` 需位于工作目录下（相对路径加载）。
- JavaFX 会输出 `Unsupported JavaFX configuration` 警告，这是因为从 classpath（而非 module-path）加载 JavaFX，不影响功能。

---

## 2026-07-09 · 关键 Bug 修复（运行时稳定性）

**参与人**：designer 樊（QoderWork 辅助审查）

### 修复列表

| # | 严重性 | 文件 | 问题 | 修复方案 |
|---|--------|------|------|----------|
| 1 | CRITICAL | FaceDetector.java | `OnnxTensor` 和 `OrtSession.Result` 在 `hasFace()` 分支中被二次 `close()`，导致原生内存崩溃 | 移除 `hasFace()` 检查内的重复 `close()` 调用（已在前面释放） |
| 2 | CRITICAL | MainController.java | `CameraService.frame.clone()` 分配的 Frame 从未 `close()`，每帧泄漏 ~920KB 原生内存，数分钟内耗尽 RAM | 在 `processFrame()` 中 `convert()` + `detect()` 后立即调用 `frame.close()` |
| 3 | CRITICAL | FrameConverter.java | 摄像头线程写 `WritableImage`、JavaFX 渲染线程读同一张图，产生画面撕裂 | 改为双缓冲（`buffers[0]` / `buffers[1]` 交替写入），写后缓冲区、读前缓冲区，互不干扰 |
| 4 | CRITICAL | MainController.java | 无人脸时 `FatigueJudge.onNoFaceDetected()` 从未被调用，疲劳指数冻结在最后一次值不衰减 | 在 `!faceDetected` 分支中调用 `fatigueJudge.onNoFaceDetected()` 注入非闭眼帧 |
| 5 | HIGH | MainController.java | `face.lost.timeout=180` 配置项已定义但从未使用，人脸丢失后疲劳状态永不重置 | 新增 `noFaceFrameCount` 计数器，连续超时后调用 `fatigueJudge.reset()` |
| 6 | HIGH | MainController.java | 停止监测后 `earHistory`（5 帧平滑队列）、`frameCount`、`lastFpsTime` 未重置，重启后首几帧数据错误 | 在 `onToggleMonitor()` 停止分支中清空 `earHistory`、重置 `frameCount` / `lastFpsTime` / `noFaceFrameCount` |

### 编译验证

```
mvn clean compile    → 11 source files, 0 errors
mvn javafx:run       → BUILD SUCCESS，模型加载正常，应用正常启动
```

---

## 2026-07-09 · 璃月星夜 UI 全面重构 & 眼部关键点叠加层

**参与人**：designer 樊（QoderWork 辅助实现）

### 完成事项

基于 `UI布局方案` + `配色方案` 设计文档，对全部 UI 相关文件进行璃月星夜主题重构。

| 文件 | 主要变更 |
|------|----------|
| style.css | 全面重写为璃月星夜主题：渊海蓝渐变背景、琥珀金边框/标题、翠青/明黄/焰红三态色、liyue-toolbar / dashboard / status-bar / fatigue-ring / section-title 等璃月风格 CSS 类 |
| main.fxml | 视频区 640×480 (4:3) + preserveRatio=true（摄像头原始比例不拉伸）；Canvas 叠加层 640×480；仪表盘 ProgressBar→ProgressIndicator（fatigueIndicator 环形）+ fatigueLabel 叠加；新增 timeLabel / resolutionLabel / modelLabel；底部状态栏（神机已启/画境/百闻牌在线） |
| MainController.java | fatigueBar→fatigueIndicator (ProgressIndicator)；璃月风格按钮文字（▶ 开始监测/■ 停止监测）；processFrame 更新 timeLabel (mm:ss)、resolutionLabel、Liyue 状态标签；眼部绘制增强：双层描边（黑色阴影4px+翠青2.5px）、白底圆点、明黄虚线、大圆环 EAR 点 |
| FatigueState.java | 颜色更新：NORMAL #7BE0AD（翠青）、YELLOW #F5D742（明黄）、RED #FF6B35（焰红） |
| App.java | 窗口尺寸 1000×650→1280×720；标题更新为含「璃月星夜」 |

### 眼部关键点叠加层（P1→已完成）

- Canvas 叠加在 ImageView 上方（StackPane 内），640×480 与视频区一致
- `drawEyeContour()`：16 点闭合多边形，双层描边（黑色 4px 阴影 + 翠青 2.5px），70% 不透明度
- `drawEARPoints()`：6 个 EAR 特征点，白底双层圆环（6px 外圈 + 4px 内圈），P2-P6/P3-P5 明黄虚线连接
- 配色同步璃月主题：LIME→翠青(#7BE0AD)、CYAN→琉璃白(#F5E6C8)、YELLOW→明黄(#F5D742)

### 关键修复

- **Canvas 叠加层错位**：ImageView 和 Canvas 均设为 640×480（与摄像头原始 4:3 比例一致），`preserveRatio=true` 保持画面不拉伸，Canvas 坐标与视频画面精确对齐
- **绘制效果不明显**：增加黑色阴影描边（4px, 40% 不透明度）、加大线宽至 2.5px、白底圆点、明黄虚线

### 文档变更

- 合并 `UI布局方案_疲劳监测系统.md` + `配色方案_疲劳监测系统.md` → `UI设计方案_疲劳监测系统.md`（单一设计文档）
- 更新 README.md / PLAN.md / CHANGELOG.md / 用户手册 / 竞品参考 / 答辩PPT大纲 反映当前 UI 状态

### 编译验证

```
mvn clean compile    → 11 source files, 0 errors
mvn javafx:run       → BUILD SUCCESS，璃月星夜 UI 正常显示
```

---

## 2026-07-09 · 全链路功能完善与文档更新

**参与人**：designer 樊、coder 李（QoderWork 辅助审查）

### 完成事项

本次更新不涉及代码变更，仅基于源代码实际状态更新全部 `.md` 文档，确保文档与实现一致。

| 文档 | 主要更新 |
|------|----------|
| README.md | ONNX Runtime 替代 OpenCV DNN 描述；关键点数量 468→478；新增 ONNX Runtime 依赖；风险表 5 项已解决标记 ✅；TODO 列表重排（P0 全部解决，P1 大部分完成） |
| PLAN.md | D1–D7 进度标记修正：13 项 🔴→🟢，3 项 🔴→🟡；阻塞项精简为 3 个（关键点叠加、alarm.wav、边界情况） |
| CHANGELOG.md | 新增本条目 |
| models/README.md | 关键点数量 468→478，输出 shape 说明更准确 |

### 源码实际状态总结（11 个 Java 源文件，mvn compile 0 错误）

**已实现的完整管线**：
```
摄像头采集 (CameraService)
  → Frame 转换 (FrameConverter)
  → 人脸关键点检测 (FaceDetector, ONNX Runtime, 478 点)
  → EAR 计算 (EarCalculator, 左右眼平均 + 5 帧平滑)
  → 疲劳判定 (FatigueJudge, 90 帧滑窗 + 阈值)
  → UI 更新 (MainController, Platform.runLater: 视频/EAR/疲劳指数/帧率/状态)
```

**P0 阻塞项全部解决**：
- ✅ ONNX Runtime 迁移（解决 NHWC/NCHW 兼容性）
- ✅ INPUT_SIZE 256 已更新
- ✅ 摄像头黑屏修复（frame.clone）
- ✅ 输出解析 ClassCastException 修复（flattenFloatArray）

**待完成**:
- 眼部关键点绘制叠加层（Canvas 已预留）
- alarm.wav 报警音效文件
- 边界情况处理（人脸丢失、光线变化）
- 打包验证、PPT、演示视频

---

## 2026-07-08 · ONNX Runtime 迁移 & 摄像头显示修复

**参与人**：coder 李、designer 樊（QoderWork 辅助）

### P0 问题修复：ONNX 模型加载失败

**问题**：OpenCV DNN 无法加载 face_mesh.onnx 模型，因为模型期望 NHWC `[1,256,256,3]` 输入，而 OpenCV DNN 强制以 NCHW 解读所有 tensor。

**解决方案**：从 OpenCV DNN 迁移到 ONNX Runtime Java API。

| 文件 | 变更 |
|------|------|
| pom.xml | 新增 `com.microsoft.onnxruntime:onnxruntime:1.17.0` 依赖 |
| FaceDetector.java | 完全重写：`Net faceMeshNet` → `OrtEnvironment` + `OrtSession`；`init()` 创建 OrtSession；`detect()` 使用 `OnnxTensor.createTensor()` 构建 NHWC 输入；新增 `matToNHWC()` 方法完成 BGR→RGB 转换 + /255.0 归一化；新增 `flattenFloatArray()` / `flattenRecursive()` 处理 4D 输出数组 |
| models/face_mesh.onnx | 恢复为原始 NHWC 输入状态（perm=[0,3,1,2]） |
| models/README.md | 更新推理引擎说明 |

### P0 问题修复：摄像头黑屏

**问题**：点击"开始监测"按钮后摄像头画面不显示（黑屏）。

**根因**：
1. `MainController.onToggleMonitor()` 方法体被注释掉，按钮点击无效果
2. `CameraService.captureLoop()` 中 `grabber.grab()` 复用底层 buffer，导致帧数据被覆盖

**修复**：

| 文件 | 变更 |
|------|------|
| MainController.java | 取消注释 `onToggleMonitor()` 方法体，恢复摄像头启停逻辑 |
| CameraService.java | `callback.onFrame(frame)` → `callback.onFrame(frame.clone())`，防止 buffer 复用导致黑帧 |

### P1 问题修复：OnnxTensor 输出解析 ClassCastException

**问题**：`tensor.getValue()` 返回 `float[][][][]`（4D 数组，对应 shape [1,1,1,1434]），代码错误地强制转换为 `FloatBuffer`。

**修复**：在 `FaceDetector.parseOutput()` 中新增 `flattenFloatArray()` 方法，递归展平任意维度的 float 数组为 1D `float[]`，同时兼容 `FloatBuffer` 返回。

### 验证结果

```
mvn compile             → 11 source files, 0 errors
mvn javafx:run          → BUILD SUCCESS
摄像头启动              → 正常显示画面
人脸检测                → 每帧解析 478 个关键点，无错误
应用关闭                → 资源正确释放
```

---

## 2026-07-08 · ONNX 模型调试 & NCHW/NHWC 兼容性问题

**参与人**：coder 李（QoderWork 辅助调试）

### 问题发现

**ONNX 模型已成功下载到 models/ 目录**，但 OpenCV DNN 加载时报错：

```
[ERROR] DNN/ONNX: ERROR during processing node with 1 inputs and 1 outputs:
[Transpose]:(onnx_node_output_0!input_nhwc) from domain='ai.onnx'
> error: (-215:Assertion failed) inputs.size() > 0 in function 'cv::dnn::PermuteLayerImpl::getMemoryShapes'
```

### 根因分析

1. **模型输入格式不匹配**：face_mesh.onnx 从 TensorFlow 导出，内部期望 NHWC `[1, 256, 256, 3]` 输入布局。但 OpenCV DNN 的 `blobFromImage()` 始终产出 NCHW `[1, 3, H, W]` 格式，且 OpenCV DNN 读取 blob 时**强制按 NCHW 解读**，无法更改。

2. **模型实际输入尺寸**：256×256（非最初文档中写的 192×192），代码中 `INPUT_SIZE` 常量需更新。

3. **ONNX 图修改尝试**：尝试用 Python `onnx` 库修改模型图 —— 将原输入重命名为 `input_nhwc`，插入新的 Transpose 节点（NCHW→NHWC, perm=[0,2,3,1]）。但 OpenCV DNN 的 ONNX 解析器无法正确连接新节点的输入，导致 `inputs.size() > 0` 断言失败。

### 技术踩坑记录

- OpenCV DNN 的 `readNetFromONNX()` 不支持任意 ONNX 图操作，对 Transpose 节点的输入解析有限制
- `onnx` Python 库修改图结构后，需要确保 graph.input 的 ValueInfoProto 与新节点正确关联
- JavaCV `Mat.createIndexer(true)` 的 `true` 参数表示 `physicalSize`，可用于多维索引

### 当前阻塞项（P0）

| 问题 | 说明 |
|------|------|
| ONNX 模型加载失败 | 需要修复模型图修改方案，或寻找兼容的 NCHW 模型，或换用 ONNX Runtime Java |

### 可选解决方案

1. **方案一**：修复 ONNX 图修改 — 不新增节点，而是直接修改现有第一个 Transpose 的 perm 属性和输入 shape
2. **方案二**：寻找社区已转换好的 NCHW 兼容 face_mesh.onnx
3. **方案三**：引入 ONNX Runtime Java 替代 OpenCV DNN（需额外 Maven 依赖）
4. **方案四**：改用 OpenCV Haar 级联做 68 关键点检测（放弃 468 点 Face Mesh）

### 代码变更

| 文件 | 变更 |
|------|------|
| FaceDetector.java | `createBlobNHWC()` 简化为标准 `blobFromImage()` 调用；移除未使用的 `UByteIndexer` 导入 |
| models/face_mesh.onnx | 被 Python 脚本修改过（当前状态：不可用，需恢复或重新下载） |

---

## 2026-07-08 · Launcher 修复与应用启动验证

**参与人**：designer 樊（QoderWork 辅助）

### 完成事项

- **创建 Launcher.java**：解决 JavaFX 11+ 模块系统"missing runtime components"错误。App.java 继承 Application 且有 main 方法时，JVM 会检查模块配置。Launcher.java 不继承 Application，作为入口转发调用，绕过此限制。pom.xml 中 javafx-maven-plugin 和 shade-plugin 的 mainClass 均已更新为 `com.fatigue.Launcher`。
- **添加应用图标**：将 icon.png 放入 `src/main/resources/images/`，App.java 中设置 `primaryStage.getIcons()`，标题栏和任务栏显示图标。
- **启动验证**：`mvn javafx:run` → BUILD SUCCESS，应用正常启动、显示窗口、干净关闭。日志确认 AppConfig 加载、FaceDetector 初始化（模型缺失提示正常）、资源释放均无报错。

### 编译验证

```
mvn compile     → 11 source files, 0 errors
mvn javafx:run  → 应用启动成功，关闭正常
```

---

## 2026-07-08 · 项目初始化

**参与人**：designer 樊、coder 李（QoderWork 辅助搭建）

### 完成事项

**项目骨架搭建**
- 创建 Maven 项目（groupId: com.fatigue），配置 pom.xml
- 建立包结构：controller / service / model / config / util
- 初始化 .gitignore（Java + IntelliJ + Maven + OS）
- 生成 Maven Wrapper（mvnw / mvnw.cmd），团队无需单独安装 Maven

**全部 Java 源文件编写完成（10 个）**

| 文件 | 负责人 | 状态 |
|------|--------|------|
| App.java | 樊 | ✅ 可直接使用 |
| MainController.java | 樊 | ⚠️ 需实现 onToggleMonitor、预警动画 |
| CameraService.java | 李 | ⚠️ captureLoop 需实现 |
| FaceDetector.java | 李 | ⚠️ 需下载模型并调试 DNN 推理 |
| EarCalculator.java | 李 | ✅ 算法完整，单元测试通过 |
| FatigueJudge.java | 李 | ✅ 滑窗算法完整 |
| FaceLandmarks.java | 李 | ✅ 数据类完整 |
| FatigueState.java | 李 | ✅ 枚举完整，单元测试通过 |
| AppConfig.java | 樊 | ✅ 配置加载+热加载+自动生成默认配置 |
| FrameConverter.java | 李/樊 | ✅ Frame→Image 转换，编译通过 |

**资源文件**
- main.fxml — BorderPane 布局（顶部工具栏 + 中央视频 + 右侧仪表盘）
- style.css — 暗色主题，三态颜色（绿/黄/红）
- config.properties — 6 个运行时参数
- models/README.md — ONNX 模型下载说明

**单元测试**
- EarCalculatorTest.java — 4 个测试用例全部通过

### 技术决策

1. **人脸检测方案变更**：原计划使用 bytedeco mediapipe 绑定 → 发现 Maven Central 上不存在该包 → 改用 OpenCV DNN + Face Mesh ONNX 模型（功能等价，javacv-platform 内置支持）

2. **bytedeco API 踩坑记录**（重要！后续开发时注意）：
   - `opencv_dnn.blobFromImage()` 需要 **7 个参数**（含 `ddepth=CV_32F`），不是标准 OpenCV 的 6 个
   - `Mat.createIndexer()` 返回的是通用 `Indexer`，没有 `getFloatBuffer()` 方法，需要转型为 `FloatIndexer`，用 `.get(long)` 读取数据
   - JavaFX `PixelWriter.setPixels(ByteRgb)` 需要 `ByteBuffer`，不能直接传 `byte[]`，需要用 `ByteBuffer.wrap(byte[])` 包装

3. **分工原则**：ppter 沈不参与任何代码编写，所有代码由 designer 樊和 coder 李完成

### 编译验证

```
mvn dependency:resolve  → BUILD SUCCESS
mvn compile             → 10 source files, 0 errors
mvn test                → 4 tests, 0 failures
```

### 待办事项（下一步）

| 优先级 | 任务 | 负责人 |
|--------|------|--------|
| P0 | 下载 face_mesh.onnx 模型到 models/ 目录 | 李 |
| P0 | 实现 CameraService.captureLoop 采集循环 | 李 |
| P0 | 调试 FaceDetector DNN 推理，确认输出 tensor 格式 | 李 |
| P1 | 实现 MainController.onToggleMonitor 按钮逻辑 | 樊 |
| P1 | 实现预警闪烁动画（Timeline）+ 报警音效 | 樊 |
| P1 | 实现眼部关键点绘制叠加层 | 樊 |
| P2 | 设计 UI 布局方案和配色 | 沈 |
| P2 | 制作答辩 PPT 大纲 | 沈 |

---

> **格式说明**：每次提交代码后，在此文件顶部（"---" 下方）追加新记录。
>
> 标准格式：
> ```markdown
> ---
> ## YYYY-MM-DD · 标题（分支名，可选）
>
> **参与人**：角色 姓名（辅助工具，可选）
>
> ### 背景
> ...
>
> ### 完成内容 / 核心改动 / 修复详情
> ...
>
> ### 编译验证
> ...
> ```
>
> 注意事项：
> - 每条记录之间必须用 `---` 分隔
> - 日期使用 `YYYY-MM-DD` 格式，标题使用中文间隔号 `·`
> - 同一天有多条记录时，标题需包含区分性描述
