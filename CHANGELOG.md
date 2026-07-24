# CHANGELOG - 疲劳监测系统

本文件记录团队协作开发过程中的重要变更。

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

- SCRFD 需要下载 `models/scrfd_500m.onnx` 才能启用，否则自动回退 Haar
- MobileFaceNet 需要下载 `models/mobilefacenet.onnx`，否则自动回退 ArcFace
- 切换模型后需重新注册人脸（embedding 维度不兼容）
- `person_embeddings` 子表在数据库初始化时自动创建，无需手动 migration
