# AI智能体调用方法说明

## 1. 概述

本文档详细说明疲劳检测系统中各AI智能体的调用方法，包括关键Java文件、方法入口、调用链路和线程模型。

系统包含4个核心AI智能体：
- **人脸检测智能体**：SCRFD + MediaPipe ONNX本地推理
- **人脸识别智能体**：ArcFace ONNX本地推理
- **云端AI顾问智能体**：阿里云通义千问API调用
- **报警智能体**：声音/视觉报警处理

---

## 2. 架构总览图

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                           JavaFX UI Layer                                   │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐    │
│  │MainController│  │ AgentAdvisor │  │NotificationP.│  │ FaceCardMgr  │    │
│  └──────┬───────┘  └──────┬───────┘  └──────┬───────┘  └──────┬───────┘    │
└─────────┼─────────────────┼─────────────────┼─────────────────┼─────────────┘
          │                 │                 │                 │
┌─────────┼─────────────────┼─────────────────┼─────────────────┼─────────────┐
│         ▼                 ▼                 ▼                 ▼             │
│                      Service Layer                                           │
│  ┌─────────────────────────────────────────────────────────────────────┐   │
│  │                      DetectionPipeline                               │   │
│  │  processFrame() → 调度所有AI智能体                                    │   │
│  └───────────┬───────────────┬───────────────┬───────────────┬─────────┘   │
└──────────────┼───────────────┼───────────────┼───────────────┼─────────────┘
               │               │               │               │
    ┌──────────┼───────────────┼───────────────┼───────────────┼──────────┐
    │          ▼               ▼               ▼               ▼          │
    │  ┌───────────────┐ ┌───────────┐ ┌───────────────┐ ┌───────────┐  │
    │  │   Face        │ │   Face    │ │  Cloud AI     │ │   Alarm   │  │
    │  │   Detection   │ │Recognition│ │   Agent       │ │  Service  │  │
    │  │   Agent       │ │  Agent    │ │   (Qwen)      │ │           │  │
    │  └───────┬───────┘ └─────┬─────┘ └───────┬───────┘ └─────┬─────┘  │
    └──────────┼───────────────┼───────────────┼───────────────┼─────────┘
               │               │               │               │
    ┌──────────┼───────────────┼───────────────┼───────────────┼─────────┐
    │          ▼               ▼               ▼               ▼         │
    │  ┌───────────────┐ ┌───────────┐ ┌───────────────┐ ┌───────────┐ │
    │  │ SCRFD +       │ │ ArcFace   │ │ OpenAI        │ │ Sound     │ │
    │  │ MediaPipe     │ │ ONNX      │ │ Compatible    │ │ Alarm     │ │
    │  │ ONNX          │ │ ONNX      │ │ Provider      │ │ Handler   │ │
    │  └───────────────┘ └───────────┘ └───────┬───────┘ └───────────┘ │
    └──────────────────────────────────────────┼───────────────────────┘
                                               │
                                    ┌──────────▼──────────┐
                                    │  阿里云通义千问API   │
                                    │  (HTTP POST)        │
                                    └─────────────────────┘
```

---

## 3. 人脸检测智能体 (Face Detection Agent)

### 3.1 用途
实时检测人脸区域 + 提取478个面部标志点，用于后续EAR、MAR、头部姿态等计算。

### 3.2 关键文件与方法

| 文件路径 | 方法名 | 行号 | 作用 |
|----------|--------|------|------|
| `controller/MainController.java` | `processFrame()` | 771 | 每帧触发入口 |
| `service/pipeline/DetectionPipeline.java` | `processFrame()` | 200 | 流水线调度 |
| `service/FaceDetectorService.java` | `detectAll()` | 198 | 协调检测+标志提取 |
| `service/FaceDetectorService.java` | `processSingleFace()` | 384 | 单人脸处理 |
| `service/FaceDetectorService.java` | `assessQuality()` | 451 | 人脸质量评估 |
| `service/detection/SCRFDModel.java` | `detectRegions()` | 124 | SCRFD ONNX推理 |
| `service/detection/MediaPipeFaceMeshModel.java` | `inferLandmarks()` | 91 | MediaPipe ONNX推理 |

### 3.3 调用链路

```
Camera回调 → MainController.processFrame()
  → FrameProcessingService.processFrame()
    → DetectionPipeline.processFrame()
      → FaceDetectorService.detectAll()
        ├─ SCRFDModel.detectRegions()  [SCRFD ONNX推理]
        │   ├─ preprocess: letterbox resize to 640x640
        │   ├─ matToNCHW() float tensor转换
        │   ├─ ONNX Runtime session.run()
        │   ├─ decodeOutputs() anchor解码
        │   └─ NMS去重
        │
        └─ MediaPipeFaceMeshModel.inferLandmarks()  [MediaPipe ONNX推理]
            ├─ resize to 256x256
            ├─ matToNHWC() float转换
            ├─ ONNX Runtime session.run()
            ├─ parseOutput() 解析478个3D坐标
            └─ LandmarkValidator.hasFace() 验证
```

### 3.4 线程模型
- 运行在摄像头回调线程（非UI线程）
- `detectAll()` 方法为 `synchronized`

---

## 4. 人脸识别智能体 (Face Recognition Agent)

### 4.1 用途
识别已注册人员身份，使用ArcFace提取512维人脸嵌入向量，通过余弦相似度匹配。

### 4.2 关键文件与方法

| 文件路径 | 方法名 | 行号 | 作用 |
|----------|--------|------|------|
| `service/pipeline/DetectionPipeline.java` | `processFrame()` Step 10 | 276 | 自适应调度入口 |
| `service/pipeline/DetectionPipeline.java` | `extractFaceEmbedding()` | 500 | 异步提取人脸嵌入 |
| `service/pipeline/DetectionPipeline.java` | `identifyFace()` | 561 | 人员识别 |
| `service/FaceRecognitionService.java` | `alignFace()` | 536 | 5点仿射对齐到112×112 |
| `service/FaceRecognitionService.java` | `extractEmbedding()` | 212 | ArcFace ONNX推理 |
| `service/FaceRecognitionService.java` | `identify()` | 262 | 余弦相似度匹配 |
| `service/FaceRecognitionService.java` | `validateFaceFeatures()` | 614 | 人脸特征验证 |
| `service/PersonRegistry.java` | `identify()` | 78 | 人员注册表查询 |

### 4.3 调用链路（异步线程）

```
DetectionPipeline.processFrame()
  ├─ Step 10: 自适应调度检查（每3-30帧）
  │   ├─ 未识别人脸：每3帧识别一次
  │   ├─ 已识别稳定：每30帧识别一次
  │   └─ 触发条件：帧间隔/质量下降/边界框变化
  │
  └─ recognitionExecutor.submit()  [异步线程]
      │
      └─ FOR EACH face:
          ├─ extractFaceEmbedding()
          │   ├─ Frame → Mat转换
          │   ├─ FaceRecognitionService.alignFace()
          │   │   ├─ 提取眼部中心+鼻尖
          │   │   ├─ 计算旋转角度
          │   │   ├─ 计算缩放比例
          │   │   └─ warpAffine() → 112x112对齐人脸
          │   │
          │   └─ FaceRecognitionService.extractEmbedding()
          │       ├─ resize to 112x112
          │       ├─ matToNHWC() BGR→RGB [-1,1]
          │       ├─ ONNX Runtime session.run()
          │       ├─ parseOutput() → float[] embedding
          │       └─ l2Normalize()
          │
          └─ identifyFace()
              ├─ FaceRecognitionService.validateFaceFeatures()
              │   ├─ 眼部间距检查
              │   ├─ 鼻尖位置检查
              │   ├─ 嘴部间距检查
              │   └─ 下巴位置检查
              │
              └─ PersonRegistry.identify()
                  └─ FaceRecognitionService.identify()
                      ├─ FOR EACH registered person
                      │   └─ FOR EACH stored embedding (多角度)
                      │       └─ cosineSimilarity(embedding, stored)
                      │           └─ 相似度 > 0.90 早停
                      └─ 返回最佳匹配人员
```

### 4.4 线程模型
- 运行在专用守护线程 `face-recognition-worker`（单线程池）
- 主线程通过 `AtomicReference` 读取异步结果，不阻塞
- 深拷贝帧数据避免内存问题

---

## 5. 云端AI顾问智能体 (Cloud AI Agent)

### 5.1 用途
疲劳状态为RED时，调用云端LLM（阿里云通义千问）获取安全驾驶建议。

### 5.2 关键文件与方法

| 文件路径 | 方法名 | 行号 | 作用 |
|----------|--------|------|------|
| `controller/MainController.java` | `setOnRedTrigger()` | 262 | RED状态回调注册 |
| `controller/MainController.java` | `setOnAdviceReceived()` | 357 | 建议接收回调 |
| `service/AgentClient.java` | `initialize()` | 109 | 初始化配置加载 |
| `service/AgentClient.java` | `buildContext()` | 242 | 构建提示词上下文 |
| `service/AgentClient.java` | `getAdviceAsync()` | 252 | 异步调用云端 |
| `service/AgentClient.java` | `createProvider()` | 183 | 工厂模式创建Provider |
| `service/DefaultPromptBuilder.java` | `buildContext()` | 28 | 格式化疲劳数据 |
| `service/OpenAiCompatibleProvider.java` | `getAdvice()` | 46 | HTTP POST到云端 |
| `service/OpenAiCompatibleProvider.java` | `sendRequest()` | 99 | 发送请求+解析响应 |
| `controller/AgentAdvisor.java` | `showAdvice()` | 46 | UI显示建议 |
| `controller/settings/AgentPanel.java` | `testConnection()` | 98 | 测试API连接 |

### 5.3 调用链路

```
FatigueState RED → AlarmService.onRedTrigger回调
  │
  └─ MainController Lambda (MainController.java:262)
      │
      ├─ NotificationPopup.show("疲劳警告！", RED)  [弹窗]
      │
      └─ IF agentClient.isEnabled():
          │
          ├─ 收集当前数据
          │   ├─ currentFaces
          │   ├─ avgEar = earCalculator.calculateAverageEar(face)
          │   └─ fatigueIndex = faceCardManager.getFaceFatigueIndex(1)
          │
          ├─ agentClient.buildContext(avgEar, fatigueIndex, "RED", null)
          │   └─ DefaultPromptBuilder.buildContext()
          │       ├─ 格式化时间戳 + EAR + fatigueIndex
          │       ├─ 状态标签映射 (RED → "危险")
          │       └─ EAR趋势（如果有）
          │
          └─ agentClient.getAdviceAsync(context)
              │
              └─ CompletableFuture.supplyAsync()
                  │  [AgentClient-Thread 守护线程]
                  │
                  └─ OpenAiCompatibleProvider.getAdvice()
                      │
                      ├─ 构建系统提示词
                      ├─ 构建JSON请求体
                      │   {
                      │     "model": "qwen-plus",
                      │     "messages": [
                      │       {"role": "system", "content": "..."},
                      │       {"role": "user", "content": context}
                      │     ],
                      │     "max_tokens": 150
                      │   }
                      │
                      └─ sendRequest(requestJson)
                          ├─ HTTP POST到阿里云Qwen
                          │   Endpoint: https://...cn-beijing.maas.aliyuncs.com/...
                          │   Authorization: Bearer sk-ws-...
                          │   Timeout: 30秒
                          │
                          ├─ 重试机制：最多2次，1秒退避
                          │
                          └─ 解析JSON响应
                              └─ choices[0].message.content → advice
                                  │
                                  └─ whenComplete() → AgentAdvisor.showAdvice()
                                      └─ Platform.runLater()
                                          ├─ adviceLabel.setText(advice)
                                          ├─ adviceBar.setVisible(true)
                                          └─ 10秒后自动隐藏
```

### 5.4 配置信息

| 配置项 | 值 | 来源 |
|--------|-----|------|
| Endpoint | `https://ws-2c39c8ox01d2s4b0.cn-beijing.maas.aliyuncs.com/compatible-mode/v1/chat/completions` | `config.json` |
| Model | `qwen-plus` | `config.json` |
| API Key | `sk-ws-H.EHXDEHP.MYJz...` | `secrets.properties` |
| Enabled | `true` | `config.json` |
| Timeout | 30秒 | `OpenAiCompatibleProvider.java:101` |
| Retry | 2次，1秒退避 | `OpenAiCompatibleProvider.java:79-93` |

### 5.5 线程模型
- 运行在 `CompletableFuture` 异步线程池
- `AgentClient-Thread` 守护线程
- UI更新通过 `Platform.runLater()` 回到JavaFX线程

---

## 6. 报警智能体 (Alarm Agent)

### 6.1 用途
疲劳状态变化时触发声音/视觉报警，使用Handler链模式支持扩展。

### 6.2 关键文件与方法

| 文件路径 | 方法名 | 行号 | 作用 |
|----------|--------|------|------|
| `service/alarm/AlarmService.java` | `update()` | 87 | 调度所有Handler |
| `service/alarm/AlarmHandler.java` | `onStateChange()` | - | Handler接口 |
| `service/alarm/SoundAlarmHandler.java` | `onStateChange()` | - | 播放报警声音 |
| `controller/NotificationPopup.java` | `show()` | 65 | 弹出警告窗口 |

### 6.3 调用链路

```
DetectionPipeline → FatigueState变化
  │
  └─ MainController.processFrame() [Platform.runLater]
      │
      └─ alarmService.update(fatigueState)
          │
          ├─ FOR EACH handler:
          │   └─ handler.onStateChange(previousState, currentState)
          │       └─ SoundAlarmHandler: 返回true表示触发
          │
          └─ IF anyTriggered AND onRedTrigger != null:
              │
              └─ onRedTrigger.run()
                  │
                  └─ MainController Lambda (line 262)
                      ├─ NotificationPopup.show()  [弹窗]
                      └─ agentClient.getAdviceAsync()  [云端AI]
```

### 6.4 线程模型
- 运行在JavaFX应用线程（`Platform.runLater`块内）
- 报警声音通过JavaFX Media播放

---

## 7. 关键类职责速查表

| 智能体 | 核心类 | 推理方式 | 线程 | 触发条件 |
|--------|--------|----------|------|----------|
| 人脸检测 | `SCRFDModel` + `MediaPipeFaceMeshModel` | ONNX Runtime本地推理 | 摄像头回调线程 | 每帧自动 |
| 人脸识别 | `FaceRecognitionService` | ONNX Runtime本地推理 | `face-recognition-worker` | 自适应（3-30帧） |
| 云端AI | `OpenAiCompatibleProvider` | HTTP POST到阿里云 | `AgentClient-Thread` | RED状态时 |
| 报警 | `SoundAlarmHandler` | JavaFX Media播放 | JavaFX线程 | 状态变化时 |

---

## 8. 一句话调用入口速查

```java
// 1. 人脸检测 - 每帧自动调用
MainController.processFrame(Frame frame)

// 2. 人脸识别 - 自适应异步调用
DetectionPipeline.extractFaceEmbedding(frame, face)

// 3. 云端AI - RED状态时异步调用
agentClient.getAdviceAsync(context)

// 4. 报警 - 状态变化时自动调用
alarmService.update(fatigueState)
```

---

## 9. 扩展指南

### 9.1 添加新的检测模型
1. 实现 `FaceDetectionModel` 接口
2. 在 `FaceDetectorService.init()` 中注册
3. 无需修改现有代码（OCP原则）

### 9.2 添加新的报警类型
1. 实现 `AlarmHandler` 接口
2. 在 `AlarmService` 中注册
3. 无需修改现有Handler链

### 9.3 添加新的AI Provider
1. 实现 `AgentProviderFactory` 接口
2. 在 `AgentClient` 构造函数中注册
3. 在 `AgentPanel` 中添加配置UI

---

## 10. 相关文档

- [系统设计说明书](系统设计说明书_疲劳监测系统.md)
- [UI设计规范](UI设计规范_疲劳监测系统.md)
- [优化方案_检测与人脸识别](优化方案_检测与人脸识别.md)
- [用户手册](用户手册_疲劳监测系统.md)
