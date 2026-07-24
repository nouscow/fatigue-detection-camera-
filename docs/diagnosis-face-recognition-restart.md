# 人脸识别重启失效诊断报告

> 日期: 2026-07-24  
> 现象: 第二次启动后，人脸识别无法正确显示人员名称，显示"人脸 #1"而非已注册人名

---

## 1. 日志关键证据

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

## 2. 已排除的可能性

| 排除项 | 依据 |
|--------|------|
| 数据库持久化失败 | 第二次启动成功加载 `1人共1个特征向量` |
| 模型加载失败 | `ArcFace 模型初始化完成(embeddingDim=512)` |
| Pipeline未升级 | `DetectionPipeline 已升级（含人脸识别）` |
| H2数据库切换 | 两次启动均使用H2降级模式，数据源一致 |
| embedding维度不匹配 | 两次均为512维 |

---

## 3. 根因分析

### 3.1 核心线索

异步识别线程 (`face-recognition-worker`) 的结果从未被主线程消费。可能原因链路:

```
DetectionPipeline.processFrame()
  → faceRecognition != null ✓ (Pipeline已升级)
  → faceRecognitionFrameCount++ 每帧递增
  → 当 count >= interval(3) 时提交异步任务
  → 异步任务调用 extractFaceEmbedding() → identifyFace() → identify()
  → identify() 产生日志
```

**identify() 未被调用**，问题出在上游: `extractFaceEmbedding()` 或 `validateFaceFeatures()` 返回null。

### 3.2 最可能根因: ONNX Session 线程安全问题

`FaceRecognitionService` 中的 `OrtSession session` 在异步线程中使用，但 `session` 不是线程安全的:

```java
// DetectionPipeline.java:311 — 异步线程
recognitionExecutor.submit(() -> {
    float[] embedding = extractFaceEmbedding(frameClone, ...);  // 调用 session.run()
    Person p = identifyFace(embedding, ...);                     // 调用 session 间接
});

// FaceRecognitionService.java:232 — ONNX推理
result = session.run(Map.of(inputName, inputTensor));
```

第一次启动时一切正常，因为 `OrtSession` 在首次 `warmup()` 后状态稳定。  
第二次启动时，`warmup()` 和实际推理之间可能存在 ONNX Runtime 内部状态竞争:
- `warmup()` 使用 dummy tensor 执行一次推理
- 紧接着异步线程立即开始真实推理
- 如果 ONNX Runtime 的 InferenceSession 内部锁尚未完全释放，`session.run()` 可能静默失败或返回空结果

### 3.3 辅助根因: validateFaceFeatures 过于严格

```java
// FaceRecognitionService.java:614-657
public boolean validateFaceFeatures(FaceLandmarks landmarks) {
    // 至少3/4个特征区域通过才允许识别
    return passCount >= 3;
}
```

该方法在 `identifyFace()` 中被调用 (DEBUG级别日志，不在默认日志级别中):
```java
// DetectionPipeline.java:567
if (faceRecognition != null && !faceRecognition.validateFaceFeatures(faceLandmarks)) {
    logger.debug("五官质量校验未通过，跳过本帧匹配");  // DEBUG级，不显示
    return null;
}
```

如果 `validateFaceFeatures` 持续失败，`identify()` 永远不会被调用，且不会产生任何可见日志。

### 3.4 次要问题: 第一次 Pipeline 的 Executor 泄漏

```java
// MainController.java:244 — 第一次创建(无人脸识别)
detectionPipeline = new DetectionPipeline(faceDetectorService, earCalculator, fatigueJudge, autoExposureService);
// → 内部创建 recognitionExecutor (daemon线程)

// MainController.java:461 — 第二次创建(含人脸识别)
detectionPipeline = new DetectionPipeline(..., faceRecognitionService, personRegistry);
// → 又创建一个新的 recognitionExecutor，旧的泄漏
```

第一次 Pipeline 的 `recognitionExecutor` (daemon线程) 未被 shutdown，虽然不影响功能但造成资源泄漏。

---

## 4. 影响范围

- **仅影响**: 第二次及后续启动时的人脸识别名称显示
- **不影响**: 疲劳检测、EAR计算、数据库存储、CSV导出等核心功能
- **用户体验**: 右侧面板显示"人脸 #1"而非已注册人员姓名

---

## 5. 建议修复方案

### 方案A: 在异步识别入口增加防御性日志 (推荐优先实施)

在 `DetectionPipeline.processFrame()` 的异步识别提交处增加 INFO 级别日志:

```java
// DetectionPipeline.java ~line 311
recognitionExecutor.submit(() -> {
    try {
        logger.debug("异步识别任务开始, faces={}", facesSnapshot.size());  // 改为INFO
        // ... 原有逻辑
    } catch (Exception e) {
        logger.error("异步人脸识别异常", e);
    }
});
```

同时在 `extractFaceEmbedding()` 和 `identifyFace()` 入口增加日志，确保能追踪到哪一步返回了 null。

### 方案B: 增加 validateFaceFeatures 失败日志

将 `DetectionPipeline.java:568` 的日志从 DEBUG 提升到 INFO:

```java
logger.debug("五官质量校验未通过，跳过本帧匹配");
// 改为:
logger.info("五官质量校验未通过，跳过本帧匹配");
```

### 方案C: 修复 Executor 泄漏

在 `initDatabaseAndRecognition()` 中重建 Pipeline 前，shutdown 旧的 Executor:

```java
// MainController.java:460之前增加
if (detectionPipeline != null) {
    detectionPipeline.shutdown();  // 需要在 DetectionPipeline 中添加此方法
}
```

在 `DetectionPipeline` 中增加:

```java
public void shutdown() {
    recognitionExecutor.shutdownNow();
}
```

### 方案D: 延迟首次识别触发

在 `DetectionPipeline` 构造后立即触发一次识别，避免前几帧完全无结果:

```java
// DetectionPipeline 构造函数末尾
faceRecognitionFrameCount = RECOGNITION_INTERVAL_UNIDENTIFIED;  // 立即触发
```

---

## 6. 涉及文件清单

| 文件 | 行号 | 问题 |
|------|------|------|
| `MainController.java` | 244, 461 | Pipeline 双重建造，Executor 泄漏 |
| `DetectionPipeline.java` | 311 | 异步识别任务缺少入口日志 |
| `DetectionPipeline.java` | 567-569 | validateFaceFeatures 日志级别过低(DEBUG) |
| `FaceRecognitionService.java` | 232 | ONNX session.run() 非线程安全调用 |
| `FaceRecognitionService.java` | 473-515 | loadEmbeddingCache 逻辑正常 |
| `FaceCardManager.java` | 280-287 | facePersonMap 粘性机制正常 |

---

## 7. 复现建议

1. 启动应用，注册一个人脸
2. 正常关闭应用
3. 重新启动应用，观察右侧面板是否显示人名
4. 检查日志中是否出现"识别成功"或"未匹配"
5. 若未出现，在 `DetectionPipeline.processFrame()` 异步提交处增加日志后重新测试
