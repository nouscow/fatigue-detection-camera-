# 人脸识别重启失效诊断报告（代码核实版）

> 初版日期: 2026-07-24  
> 核实日期: 2026-07-24（基于源码逐行验证，非仅日志推测）  
> 现象: 第二次启动后，人脸识别无法正确显示人员名称，显示"人脸 #1"而非已注册人名

---

## 1. 日志关键证据（保留初版）

### 第一次启动 (19:19:41)

```
19:19:41.834  数据库初始化完成 (H2 降级模式)          ← PostgreSQL不可用，降级H2
19:19:42.093  加载 0 人共 0 个特征向量(dim=512)        ← 空库，正常
19:19:42.093  PersonRegistry 已初始化，已注册 0 个人脸
19:20:03.656  人脸注册成功: personId=10, name=fbh      ← 用户注册成功
19:20:53.794  连接池已关闭 / 应用已关闭                 ← 正常退出
```

### 第二次启动 (19:20:58)

```
19:21:00.512  数据库初始化完成 (H2 降级模式)          ← 同样降级H2
19:21:00.752  加载 1 人共 1 个特征向量(dim=512)        ← ✅ 数据加载正常！
19:21:00.752  ArcFace 模型初始化完成(embeddingDim=512) ← ✅ 模型加载正常！
19:21:00.752  PersonRegistry 已初始化，已注册 1 个人脸  ← ✅ 注册缓存正常！
19:21:00.753  DetectionPipeline 已升级（含人脸识别）    ← ✅ Pipeline已含识别
19:21:02.535  摄像头已启动 (index=0)
19:21:02.538  新会话已创建: sessionId=23
19:21:05.157  批量写入 30 条记录                        ← 帧处理正常运行
19:21:07.664  批量写入 30 条记录
19:21:10.201  批量写入 30 条记录
19:21:12.753  批量写入 30 条记录
19:21:14.220  应用已关闭                                ← 12秒后用户关闭
```

### 关键异常: 第二次启动运行期间没有任何识别日志

正常情况下，`FaceRecognitionService.identify()` 会输出以下任一日志 (INFO级别):
- `识别成功: {name} (相似度={similarity})`
- `未匹配 (最高相似度={similarity}, 阈值={threshold})`

**在12秒(~180帧)的运行期间，这两条日志均未出现，说明 `identify()` 从未被调用。**

---

## 2. 已排除的可能性（代码核实后确认）

| 排除项 | 依据 |
|--------|------|
| 数据库持久化失败 | 第二次启动成功加载 `1人共1个特征向量`（日志 + `FaceRecognitionService.loadEmbeddingCache` 代码核实） |
| 模型加载失败 | `ArcFace 模型初始化完成(embeddingDim=512)` |
| Pipeline未升级 | `DetectionPipeline 已升级（含人脸识别）`；`MainController` 第461行重建的 pipeline 含识别，且 `frameProcessingService` 第464行同步重建，稳态字段正确 |
| H2数据库切换/锁 | 两次启动均走 H2 文件模式且加载成功，**本事故非 H2 锁导致**（但见第6节"独立潜在风险"） |
| embedding维度不匹配 | 两次均为512维 |

> ⚠️ **初版报告的两个核心假设经代码核实不成立，见第3节。**

---

## 3. 根因分析（代码核实结论）

### 3.0 初版假设的核实结果

| 初版假设 | 核实结论 | 代码依据 |
|----------|----------|----------|
| ① 异步识别结果从未被主线程消费 | **证伪** | `DetectionPipeline.processFrame` 第336–337行每帧执行 `asyncFaceIdentities.get()` / `asyncEmbeddings.get()`，结果被主线程读取并匹配 |
| ② OrtSession 线程不安全 | **基本证伪** | `session.run()` 仅由 `recognitionExecutor` 单线程调用（提交点第311行 → `extractFaceEmbedding` → `FaceRecognitionService.extractEmbedding` 第232行），不存在多线程并发访问 |
| ④ 重复构造 Pipeline 致 Executor 泄漏 | **部分成立，但非根因** | `MainController` 第244行（无识别）与第461行（含识别）确有两处构造；首次实例的 daemon 线程池被丢弃（小泄漏），但字段最终指向含识别实例，稳态正确。属代码整洁问题，不导致本故障 |
| ③ validateFaceFeatures 过严（DEBUG日志） | **是真实缺口，且最可能是直接原因** | 见 3.1 |

### 3.1 真正缺口：`identify()` 从未被调用，且无任何日志

二次启动 180 帧内既无"识别成功/未匹配"INFO 日志，也无"异步人脸识别异常"ERROR 日志。`identify()` 位于 `FaceRecognitionService.identify()`（第262行起），其上游在 `DetectionPipeline.identifyFace()`（第560–578行）中只有两条"静默返回 null、不留 INFO/ERROR"的路径：

1. **`embedding == null`**：`extractFaceEmbedding()` 静默返回 null（其内部仅在 `session` 异常时打 ERROR，正常空结果不打日志）。
2. **`!faceRecognition.validateFaceFeatures(landmarks)`**：第567行 `return null`，仅打 **DEBUG** 级日志（第568行），默认 INFO 级别不可见。

两条路径都能解释"180帧零识别日志"。其中 **路径2（validateFaceFeatures 持续拒绝）与现象最吻合**——它与姿态/光照相关，可解释"首次能用、二次不行"：首次名字很可能来自**注册/已知脸路径**（注册流程直接调用 `extractFaceEmbedding`/`registerFace`，不经 `validateFaceFeatures`），而二次纯实时推理依赖 `validateFaceFeatures`，当测试姿态（如轻微仰/俯视、刘海、侧光）使其 `passCount < 3` 时，逐帧被静默跳过。

### 3.2 `validateFaceFeatures` 为何会持续拒绝（代码核实）

`FaceRecognitionService.validateFaceFeatures()`（第614–657行）要求：
- `getAllPoints().size() >= 300`
- 至少 3/4 个特征区域通过：眼部 spread > 0.005、鼻尖在画面内、嘴角展开 > 0.01、下巴在鼻尖下方
- 任一不满足 → `passCount < 3` → 返回 false → 识别被跳过

该函数**未覆盖 `EarCalculator` 已有的 D6 位置校验**（鼻孔区域、左右眼位置、眼-鼻垂直关系），因此即使 EAR 路径已能识别"跳点"，识别路径仍可能因同一帧的姿态而整体拒绝。此外它是**唯一**在 `identifyFace` 中拦截识别的关卡，一旦过严即全量静默失败。

### 3.3 附加隐患（非本次事故根因，但应修）

- **`DetectionPipeline.reset()`（第632–656行）未清除 `asyncFaceIdentities` / `asyncEmbeddings` 两个 AtomicReference**（第139、142行）**：停止再开始后，旧识别结果残留，首个识别周期会读到上一轮的旧人名（与本故障症状相反，但属正确性缺陷）。
- **首建 Pipeline 的 daemon Executor 泄漏**（第244 vs 461 行）：首个 `detectionPipeline`（无识别）构造时创建的 `recognitionExecutor` 未被 shutdown，功能无害但应回收。

---

## 4. 影响范围

- **仅影响**: 人脸"实时推理"阶段的名称显示（尤其当 `validateFaceFeatures` 在某些姿态下过严时）
- **不影响**: 疲劳检测、EAR计算、数据库存储、CSV导出等核心功能；注册/已知脸路径不受影响
- **用户体验**: 右侧面板显示"人脸 #1"而非已注册人员姓名（实时推理被静默跳过）

---

## 5. 建议修复方案（按优先级）

### 方案A（最高优先级）：补日志，定位到底是路径1还是路径2

将 `DetectionPipeline` 异步提交处与两个静默返回点加 INFO 日志，复现后即可确定根因：

```java
// DetectionPipeline.java ~311 异步提交
recognitionExecutor.submit(() -> {
    logger.info("异步识别任务开始, faces={}", facesSnapshot.size());
    ...
});

// DetectionPipeline.java ~560 identifyFace()
if (embedding == null) {
    logger.info("识别跳过: embedding 提取失败(null)");
    return null;
}
if (faceRecognition != null && !faceRecognition.validateFaceFeatures(faceLandmarks)) {
    logger.info("识别跳过: 五官质量校验未通过(landmarks.size={})",
            faceLandmarks.getAllPoints() != null ? faceLandmarks.getAllPoints().size() : -1);
    return null;
}
```

### 方案B：放宽 `validateFaceFeatures` 或对齐 EAR 的 D6 校验

- 将 `validateFaceFeatures` 在"仰视/俯视/半脸"等本就被 `EarCalculator` 判定为不可用的帧上放行（复用 `isInNoseRegion` / `checkLeftRightEyePosition` / `checkEyeNoseRelationship` 的同一套判定），避免识别路径比 EAR 路径更脆弱。
- 或将阈值从"3/4 通过"放宽为"2/4 通过"+ 单眼可用时仍尝试识别。

### 方案C：修复 `reset()` 未清异步缓存

```java
// DetectionPipeline.reset() 末尾补充
asyncFaceIdentities.set(new HashMap<>());
asyncEmbeddings.set(new HashMap<>());
```

### 方案D：回收首次 Pipeline 的 Executor（代码整洁）

在 `initDatabaseAndRecognition()` 重建 Pipeline 前，对旧实例调用 `shutdown()`（新增 `DetectionPipeline.shutdown(){ recognitionExecutor.shutdownNow(); }`）。

### 方案E（强烈建议，独立风险）：消除 H2 AUTO_SERVER 隐患

见第6节。与本次事故无关，但会在"进程被强杀/未走 Platform.exit()"时导致**另一类**二次启动数据库初始化失败 → 识别被静默禁用。

---

## 6. 独立潜在风险（非本事故根因，但真实存在）

初版文档将"H2 数据库切换"列为已排除项是正确的——本事故中 H2 加载成功。**但代码层面 H2 配置本身存在隐患：**

- `DatabaseManager.createH2DataSource`（第216行）与 `AppConfig`（第421/583行）使用 `jdbc:h2:file:./data/fatigue;MODE=PostgreSQL;AUTO_SERVER=TRUE`。
- 这是**文件模式 + 多进程 AUTO_SERVER**（文档多处误写为"H2 内存降级"，实为文件持久化）。
- `AUTO_SERVER=TRUE` 会派生独立 H2 Server 子进程；释放依赖 `App.stop()` → `controller.shutdown()` → `dbManager.close()`，而 `stop()` 仅在 `Platform.exit()` 路径触发（自定义退出按钮/关闭窗口）。若进程被 IDE 停止、任务管理器结束或崩溃，`stop()` 不执行 → 文件锁/子进程残留 → 下次启动获取锁/端口失败 → `sessionService.initDatabase()` 返回 false → `initDatabaseAndRecognition` 提前 return → `faceRecognitionService` 始终为 null → 流水线停留无识别版本 → 永远"人脸 #1"。

**修复**：单用户桌面应用无需跨进程访问，建议去掉 `AUTO_SERVER=TRUE`（保留 `MODE=PostgreSQL` 以兼容 SQL）；并在启动失败时给出可见告警而非静默禁用识别。

---

## 7. 涉及文件清单（核实后更新）

| 文件 | 行号 | 说明 |
|------|------|------|
| `MainController.java` | 244, 461 | 两处 Pipeline 构造（④ 部分成立，非根因） |
| `MainController.java` | 250, 432 | `initDatabaseAndRecognition`；`dbReady=false` 时提前 return 会禁用识别 |
| `MainController.java` | 307 / 368 | 帧回调引用字段（重建后指向含识别实例，稳态正确） |
| `MainController.java` | 547 / 596 | `shutdown()` → `dbManager.close()`，仅 Platform.exit 路径触发 |
| `DetectionPipeline.java` | 311 | 异步提交（仅单线程访问 session，② 不成立） |
| `DetectionPipeline.java` | 324–325, 336–337 | 异步结果写入/主线程消费（① 证伪） |
| `DetectionPipeline.java` | 560–578 | `identifyFace`：embedding==null 或 validateFaceFeatures 拒绝均**静默**返回 |
| `DetectionPipeline.java` | 567–568 | `validateFaceFeatures` 拒绝仅打 DEBUG（③ 直接原因候选） |
| `DetectionPipeline.java` | 632–656 | `reset()` 未清 `asyncFaceIdentities/asyncEmbeddings`（附加隐患） |
| `FaceRecognitionService.java` | 232 | `session.run()` 仅单线程调用 |
| `FaceRecognitionService.java` | 614–657 | `validateFaceFeatures` 过严且未复用 D6 校验 |
| `FaceRecognitionService.java` | 473–515 | `loadEmbeddingCache` 逻辑正常（日志已证实加载成功） |
| `DatabaseManager.java` | 216 | H2 文件模式 + `AUTO_SERVER=TRUE`（独立潜在风险） |
| `App.java` | 158–166 | `stop()` 调用 `shutdown()`，仅 Platform.exit 路径 |

---

## 8. 复现与确认步骤

1. 启动应用，注册一个人脸（确认名字出现，走注册/已知脸路径）。
2. 通过"退出"按钮正常关闭（确保走 `Platform.exit()`）。
3. 重新启动，观察右侧面板是否显示人名；同时开启 DEBUG 日志或应用**方案A**的 INFO 日志。
4. 若日志出现"识别跳过: 五官质量校验未通过" → 确认根因为 ③，`validateFaceFeatures` 过严，执行方案B。
5. 若日志出现"识别跳过: embedding 提取失败" → 根因为 `extractFaceEmbedding` 空结果，进一步查 `alignFace`/bbox（需确认 `session.run` 在实时帧上的输出）。
6. 若根本无任何"异步识别任务开始"日志 → 检查 `recognitionInProgress` 是否卡 true 或 `frameProcessingService` 是否指向无识别实例（虽代码分析认为稳态正确，但应以日志为准）。

---

## 9. 修复落地状态（2026-07-24）

以下修复已全部落实到源码（受环境限制未能跑 Maven 全量编译，已做静态引用核查）：

| 方案 | 文件 | 改动 |
|------|------|------|
| A（诊断日志） | `DetectionPipeline.java` | 异步任务提交处加 `异步识别任务开始` INFO；`identifyFace` 中 embedding==null 与 validateFaceFeatures 拒绝均改为 INFO（可见化静默跳过） |
| B（放宽门禁） | `FaceRecognitionService.java` | `validateFaceFeatures` 由"3/4 通过"放宽为"2/4 通过且至少一只眼通过 D6 位置校验"，新增 `eyePositionValid` 复用 EAR 同套判定 |
| C（清缓存） | `DetectionPipeline.java` | `reset()` 末尾清除 `asyncFaceIdentities`/`asyncEmbeddings`，避免停止再开残留旧人名 |
| D（回收 Executor） | `DetectionPipeline.java` + `MainController.java` | 新增 `shutdown()`；`initDatabaseAndRecognition` 重建前调用，回收首次无识别 Pipeline 的线程池 |
| E（去 AUTO_SERVER） | `DatabaseManager.java` + `AppConfig.java` + `config.json` | 三处 H2 URL 去除 `AUTO_SERVER=TRUE`（`config.json` 为运行期实际覆盖值，优先级高于代码默认值，必须改）；同步修正文档误写的"内存数据库"为"文件数据库" |

> 注：本机无 Maven 分发与依赖缓存（`~/.m2` 缺 onnxruntime 等），无法执行 `mvn compile` 全量校验；上述改动已逐处核对类型与方法签名（复用 `EarCalculator` 既有的 `isInNoseRegion`/`checkLeftRightEyePosition`/`checkEyeNoseRelationship`/`computePointSpread`）。建议团队在可编译环境跑一次 `mvn test` 回归确认。
