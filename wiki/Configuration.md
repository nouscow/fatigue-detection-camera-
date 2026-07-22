# 配置参数

所有参数通过 `config.json` 配置，支持运行时热加载（设置面板修改即时生效）。

## 完整配置

```json
{
  "camera": { "index": 0 },
  "model": { "path": "models/face_mesh.onnx" },
  "ear": { "threshold": 0.2, "closedFrames": 8 },
  "window": { "size": 90 },
  "fatigue": { "yellow": 30.0, "red": 60.0 },
  "face": { "lostTimeout": 180 },
  "alarm": { "sound": "audio/alert.wav" },
  "audio": { "enabled": true, "volume": 0.7 },
  "ui": { "theme": "lavender", "animations": true },
  "source": "camera",
  "videoPath": "",
  "videoLoop": true,
  "exposure": { "enabled": true, "targetBrightness": 0.45, "kp": 0.02 },
  "mar": { "threshold": 0.40, "consecutiveFrames": 15, "coolDownFrames": 90 },
  "headpose": { "yawThreshold": 45.0, "pitchThreshold": 30.0, "rollThreshold": 45.0 },
  "iris": { "enabled": true },
  "recognition": { "enabled": true, "threshold": 0.60 },
  "database": {
    "url": "jdbc:postgresql://localhost:5432/fatigue",
    "user": "fatigue_app", "password": "changeme", "poolSize": 5
  },
  "session": { "autoSession": true },
  "agent": {
    "enabled": false, "provider": "openai", "apiKey": "",
    "model": "gpt-4o-mini", "baseUrl": "https://api.openai.com/v1",
    "prompt": "You are an AI assistant..."
  },
  "export": { "defaultPath": "./exports" },
  "debug": { "bypassOcclusion": false, "disableAutoExposure": false }
}
```

## 参数说明

### 摄像头

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `camera.index` | int | 0 | 摄像头索引 |
| `source` | string | "camera" | 帧源：`camera` 或 `video` |
| `videoPath` | string | "" | 视频文件路径（source=video 时） |
| `videoLoop` | bool | true | 视频循环播放 |

### 人脸检测

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `model.path` | string | "models/face_mesh.onnx" | Face Mesh 模型路径 |
| `face.lostTimeout` | int | 180 | 人脸丢失超时帧数 |

### EAR 参数

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `ear.threshold` | double | 0.2 | EAR 闭眼阈值（0.10–0.40） |
| `ear.closedFrames` | int | 8 | 连续闭眼帧数阈值 |
| `window.size` | int | 90 | 滑动窗口大小（帧） |

### 疲劳阈值

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `fatigue.yellow` | double | 30.0 | 轻度疲劳阈值 |
| `fatigue.red` | double | 60.0 | 重度疲劳阈值 |

### MAR 参数

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `mar.threshold` | double | 0.40 | MAR 张嘴阈值（0.30–0.80） |
| `mar.consecutiveFrames` | int | 15 | 连续张嘴帧数 |
| `mar.coolDownFrames` | int | 90 | 哈欠冷却帧数 |

### 头部姿态

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `headpose.yawThreshold` | double | 45.0 | 偏航角阈值 (°) |
| `headpose.pitchThreshold` | double | 30.0 | 俯仰角阈值 (°) |
| `headpose.rollThreshold` | double | 45.0 | 翻滚角阈值 (°) |

### 虹膜

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `iris.enabled` | bool | true | 是否启用虹膜追踪 |

### 人脸识别

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `recognition.enabled` | bool | true | 是否启用人脸识别 |
| `recognition.threshold` | double | 0.60 | 识别匹配阈值（0.30–0.90） |

### 自动曝光

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `exposure.enabled` | bool | true | 是否启用自动曝光 |
| `exposure.targetBrightness` | double | 0.45 | 目标亮度 |
| `exposure.kp` | double | 0.02 | P 控制器增益 |

### 告警

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `alarm.sound` | string | "audio/alert.wav" | 告警音效路径 |
| `audio.enabled` | bool | true | 是否启用声音 |
| `audio.volume` | double | 0.7 | 音量（0.0–1.0） |

### 数据库

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `database.url` | string | "jdbc:postgresql://..." | JDBC 连接 URL |
| `database.user` | string | "fatigue_app" | 数据库用户 |
| `database.password` | string | "changeme" | 数据库密码 |
| `database.poolSize` | int | 5 | 连接池大小 |

### AI 智能体

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `agent.enabled` | bool | false | 是否启用智能体 |
| `agent.provider` | string | "openai" | AI 提供者 |
| `agent.apiKey` | string | "" | API Key |
| `agent.model` | string | "gpt-4o-mini" | 模型名称 |
| `agent.baseUrl` | string | "https://api.openai.com/v1" | API 地址 |

### UI

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `ui.theme` | string | "lavender" | 主题名称 |
| `ui.animations` | bool | true | 是否启用动画 |

### 调试

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `debug.bypassOcclusion` | bool | false | 跳过遮挡检测 |
| `debug.disableAutoExposure` | bool | false | 禁用自动曝光 |
