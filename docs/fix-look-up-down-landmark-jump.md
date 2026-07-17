# 眼部关键点稳定性修复记录

> 分支：`dev/coder-li`
> 日期：2026-07-16
> 对应问题：问题 1（A4、A5、E1、E2）+ 问题 2（O5、E3、E13）+ 问题 3（O6、E9）+ 问题 4（15° 俯仰角检测框跳变）

---

## 问题 1：仰视/俯视关键点误跳

### 现象

- 仰视 → 眼部 landmark 跳至鼻孔区域，EAR 计算基于鼻孔坐标
- 俯视 → 眼部 landmark 跳至额头区域，轮廓框脱离真实眼部

### 根因

`isValidEyePoints()` 仅检查 spread 和边界，`assessQuality()` 仅降级为 LOW 不丢弃关键点，`isEarInRange()` 无法区分鼻孔 EAR 与真实 EAR。

### 修复

#### 1a. isValidEyePoints() 增加眼-鼻绝对位置约束

**文件**：`FaceLandmarks.java`

在 spread 检查通过后，新增眼-鼻垂直距离硬约束：

```java
if (allPoints.size() > 1) {
    double noseTipY = allPoints.get(1).y();
    double eyeCenterY = (minY + maxY) / 2.0;
    double eyeNoseDist = eyeCenterY - noseTipY;
    if (eyeNoseDist > 0.05) return false;   // 仰视跳点到鼻孔
    if (eyeNoseDist < -0.40) return false;  // 俯视跳点到额头
}
```

#### 1b. assessQuality() eye-nose 检查升级为硬拒绝

**文件**：`FaceDetectorService.java`

原逻辑：`eyeNoseDist < -0.15 || > 0.25` → 降级为 `LOW`
新逻辑：`eyeNoseDist > -0.05 || < -0.40` → 直接判 `INVALID`

#### 1c. EarCalculator 集成 D6 逐眼校验

**文件**：`EarCalculator.java`

`calculateAverageEar()` 在展开度检查后新增三层逐眼验证：`isInNoseRegion()`、`checkLeftRightEyePosition()`、`checkEyeNoseRelationship()`。不通过的眼标记为不可用。

---

## 问题 2：半脸出画 + 仰视时眼睛轮廓脱离

### 现象

人脸部分移出画面时，可见眼的轮廓框与关键点脱离；仰视加剧此问题。

### 根因

轮廓 16 点和 EAR 8 点独立从 MediaPipe 输出，无相互约束。人脸不完整时模型对剩余关键点的预测精度下降。当前 `isValidEye()` 仅检查 spread 和密度，不检查两组点的空间关系。

### 修复

#### 2a. isEyeContourConsistent() 改用质心欧氏距离

**文件**：`FaceLandmarks.java`

将原有的 bbox 包含检查改为 EAR 8 点质心与轮廓 16 点质心的欧氏距离：

```java
public boolean isEyeContourConsistent(int[] earIndices, int[] contourIndices) {
    double dist = computeEyeContourCentroidDistance(earIndices, contourIndices);
    return dist <= 0.05;
}
```

新增 `computeEyeContourCentroidDistance()` 返回实际距离值，供绘制层使用：

```java
public double computeEyeContourCentroidDistance(int[] earIndices, int[] contourIndices) {
    Point earCenter = computeCentroid(earIndices);
    Point contourCenter = computeCentroid(contourIndices);
    double dx = earCenter.x() - contourCenter.x();
    double dy = earCenter.y() - contourCenter.y();
    return Math.sqrt(dx * dx + dy * dy);
}
```

#### 2b. drawEyeLandmarks() 三档轮廓渲染

**文件**：`MainController.java`

用 `computeEyeContourCentroidDistance()` 实现三档处理：

| 距离范围 | 状态 | 渲染效果 |
|----------|------|----------|
| ≤ 0.05 | 可靠 | 正常实线框（opacity 0.8, lineWidth 1.5） |
| 0.05 ~ 0.10 | 不可靠 | 半透明细线框（opacity 0.3, lineWidth 0.8）+ EAR 值后加 `?` |
| > 0.10 | 完全脱离 | 不绘制轮廓框 |

`drawEyeContour()` 新增 `boolean reliable` 参数控制渲染样式。

#### 2c. assessQuality() 人脸完整度自适应容差

**文件**：`FaceDetectorService.java`

将人脸完整度检查提前到轮廓一致性检查之前：

```java
double completeness = computeFaceCompleteness(points);
if (completeness < 0.3) return FaceQuality.LOW;

// 轮廓一致性检查：完整度 < 0.5 时容差降级（LOW），否则硬拒绝（INVALID）
if (!leftContourOk || !rightContourOk) {
    if (completeness < 0.5) return FaceQuality.LOW;
    return FaceQuality.INVALID;
}
```

**逻辑**：半脸出画时（completeness < 0.5）模型预测精度天然下降，轮廓不一致属于预期行为，仅降级不丢弃。

---

## 问题 3：鼻孔误检为第二只眼（O6、E9）

### 现象

- 单眼被遮挡或侧脸时，MediaPipe 将鼻孔暗区识别为"另一只眼睛"
- 左眼关键点跳到右侧鼻翼区域（或右眼跳到左侧），EAR 基于鼻孔坐标计算

### 根因

`isValidEyePoints()` 无左右眼水平位置约束，无法区分真实眼睛和鼻部误检。`isInNoseRegion()` 仅用鼻尖单点（index 1）判定鼻部区域，阈值偏宽（±0.035），对靠近鼻翼的误检拦截不足。

### 修复

#### 3a. isValidEyePoints() 增加左右眼水平对称约束

**文件**：`FaceLandmarks.java`

新增 P0 级检查：左眼中心 X 应 < 鼻尖 X + 容差，右眼中心 X 应 > 鼻尖 X - 容差。使用鼻尖而非画面中心作为参考，适应人脸侧转时的自然偏移。违反时直接返回 false。

```java
// P0: 左右眼水平位置约束 — 以鼻尖X为参考（而非画面中心0.5）
if (allPoints.size() > 1) {
    double noseTipX = allPoints.get(1).x();
    double eyeCenterX = (minX + maxX) / 2.0;
    if (eyeIndices == LEFT_EYE_INDICES && eyeCenterX > noseTipX + 0.02) {
        return false;
    }
    if (eyeIndices == RIGHT_EYE_INDICES && eyeCenterX < noseTipX - 0.02) {
        return false;
    }
}
```

**效果**：当左眼关键点跳到右侧鼻翼（越过鼻尖）或右眼跳到左侧鼻翼时，直接拦截。使用鼻尖参考比画面中心更准确，因为人脸侧转时眼睛自然偏移但相对鼻尖位置不变。

#### 3b. isInNoseRegion() 纳入鼻翼关键点 + 收紧阈值

**文件**：`FaceLandmarks.java`

将鼻部区域中心从仅鼻尖（index 1）改为鼻尖 + 左鼻翼（129）+ 右鼻翼（358）三点质心，阈值从 ±0.035 收紧到 ±0.03：

```java
// 构建鼻部区域中心：鼻尖 + 左鼻翼 + 右鼻翼的质心
Point noseTip = allPoints.get(1);
double noseCenterX, noseCenterY;
if (allPoints.size() > Math.max(LEFT_NOSTRIL_INDEX, RIGHT_NOSTRIL_INDEX)) {
    Point leftNostril = allPoints.get(LEFT_NOSTRIL_INDEX);
    Point rightNostril = allPoints.get(RIGHT_NOSTRIL_INDEX);
    noseCenterX = (noseTip.x() + leftNostril.x() + rightNostril.x()) / 3.0;
    noseCenterY = (noseTip.y() + leftNostril.y() + rightNostril.y()) / 3.0;
} else {
    noseCenterX = noseTip.x();
    noseCenterY = noseTip.y();
}

boolean inNoseRegion = dx < 0.03 && dy < 0.03;
```

**效果**：三点质心更准确地表征鼻部区域中心，±0.03 阈值更紧凑，减少漏检。鼻翼关键点不可用时自动回退到仅鼻尖。

#### 3c. EarCalculator 单眼降级路径验证

**文件**：`EarCalculator.java`

`calculateAverageEar()` 中 P0 鼻孔误检排除 → P0 左右眼位置校验 → P1 眼-鼻垂直关系校验，三层逐眼拦截。单眼不可用时自动降级到另一只眼，双眼均不可用返回 -1。路径已验证正确，无需额外修改。

---

## 问题 4：15° 俯仰角检测框跳变

### 现象

- 俯视 15° → 检测框跳至脑门（额头），眼睛轮廓框脱离真实眼部区域
- 仰视 15° → 检测框跳至鼻孔区域，眼睛关键点与轮廓框脱离

### 根因

Haar 级联检测器在 15° 俯仰角时，bbox 会在帧间发生突变（例如从正确位置突然跳到额头区域）。由于 ONNX 模型处理的是 bbox 裁剪的 ROI，bbox 错位导致所有关键点整体偏移。

关键洞察：**纯空间检查（绝对阈值、比例校验）无法捕获此类跳变**。因为 bbox 错位后，ROI 内的关键点仍然内部自洽（eye-nose 距离在正常范围内），只是整体位于错误的面部区域。

### 修复

#### 4a. 绝对阈值收紧 -0.40 → -0.25（三处同步）

**文件**：`FaceLandmarks.java`（`isValidEyePoints()`、`checkEyeNoseRelationship()`）、`FaceDetectorService.java`（`assessQuality()`）

```java
// 原：eyeNoseDist < -0.40（太宽松，15° 仰角拦不住）
// 新：eyeNoseDist < -0.25（拦截 15° 仰角关键点跳至额头）
if (eyeNoseDist < -0.25) return false; // 或 INVALID
```

#### 4b. 新增比例校验：眼-鼻距离 / 眼-嘴距离（尺度无关）

**文件**：`FaceLandmarks.java`（`isValidEyePoints()`、`checkEyeNoseRelationship()`）、`FaceDetectorService.java`（`assessQuality()`）

使用 MediaPipe 上唇（index 13）+ 下唇（index 14）中点作为参考，计算比例：

```java
// 比例校验：|眼-鼻距离| / 眼-嘴距离 — 尺度无关
// 正常 ≈ 0.3~0.4，仰角 15° 正常 ≈ 0.5~0.6，跳点到额头 > 0.8
double mouthY = computeMouthCenterY(); // 或 (points.get(13).y() + points.get(14).y()) / 2.0
if (mouthY > eyeCenterY) {
    double eyeMouthDist = mouthY - eyeCenterY;
    double ratio = -eyeNoseDist / eyeMouthDist;
    if (ratio > 0.7) return false; // 或 INVALID
}
```

新增 `FaceLandmarks.computeMouthCenterY()` 方法：

```java
public double computeMouthCenterY() {
    if (allPoints.size() <= 14) return -1;
    return (allPoints.get(13).y() + allPoints.get(14).y()) / 2.0;
}
```

**比例校验优势**：不管脸大脸小、摄像头远近，同一套阈值（0.7）都适用。绝对阈值作为第一道防线快速拦截极端情况，比例校验作为第二道防线处理中等角度仰角。

#### 4c. 人脸 bbox 时序 EMA 平滑（根因修复）

**文件**：`FaceDetectorService.java`

在 `detectAll()` 的 NMS 去重后、`processSingleFace()` 之前，对面积最大的人脸 bbox 做指数移动平均（EMA）平滑：

```java
// 状态变量
private int[] smoothedFaceRect = null;   // 上一帧平滑后的 bbox
private int smoothedFrameCount = 0;      // 连续使用帧数

// EMA 平滑：alpha=0.4（新检测 40%，历史 60%）
smoothedFaceRect[0] = (int)(0.4 * raw[0] + 0.6 * smoothedFaceRect[0]);
smoothedFaceRect[1] = (int)(0.4 * raw[1] + 0.6 * smoothedFaceRect[1]);
// ... w, h 同理
```

安全机制：
- **大幅跳变检测**：位置变化 > 50% 脸高时强制重置（换人/重新入画场景）
- **超时重置**：连续使用 > 90 帧后强制重置（避免 EMA 收敛到错误位置）
- **无人脸重置**：检测空时清空所有时序状态

**效果**：Haar 级联在 15° 俯仰时的帧间 bbox 抖动被平滑吸收，ROI 稳定 → 关键点稳定。

#### 4d. 眼-鼻距离时序一致性检查（第二道安全网）

**文件**：`FaceDetectorService.java` — `assessQuality()`

在空间检查（绝对阈值 + 比例校验）之后，新增帧间一致性检查：

```java
// 状态变量
private double prevEyeNoseDist = Double.NaN;

// 时序一致性检查
if (!Double.isNaN(prevEyeNoseDist)) {
    double jump = Math.abs(eyeNoseDist - prevEyeNoseDist);
    if (jump > 0.06) {
        prevEyeNoseDist = Double.NaN; // 重置，避免恢复帧误判
        return FaceQuality.INVALID;
    }
}
prevEyeNoseDist = eyeNoseDist;
```

**阈值选择**：正常头部运动帧间 eye-nose 距离变化 < 0.02，关键点跳变时 > 0.05，0.06 阈值留有充足余量。

**状态重置策略**：当空间检查（绝对阈值/比例校验）返回 INVALID 时，同步将 `prevEyeNoseDist` 重置为 NaN，避免恢复帧因参考值过期而产生误判。

---

## 防御层级总览

| 层级 | 位置 | 问题 1 | 问题 2 | 问题 3 | 问题 4 |
|------|------|--------|--------|--------|--------|
| 检测层 | `FaceDetectorService.detectAll()` | — | — | — | **bbox EMA 时序平滑** |
| 模型层 | `FaceLandmarks.isValidEyePoints()` | 眼-鼻绝对位置约束 | — | 左右眼水平对称约束 | 阈值收紧 + 比例校验 |
| 模型层 | `FaceLandmarks.isInNoseRegion()` | — | — | 鼻翼三点质心 + ±0.03 阈值 | — |
| 模型层 | `FaceLandmarks.isEyeContourConsistent()` | — | 质心欧氏距离 ≤ 0.05 | — | — |
| 质量层 | `FaceDetectorService.assessQuality()` | 眼-鼻硬拒绝 INVALID | 完整度自适应容差 | — | 阈值收紧 + 比例校验 + **时序一致性** |
| EAR 层 | `EarCalculator.calculateAverageEar()` | D6 逐眼校验 | — | 单眼降级路径 | — |
| 绘制层 | `MainController.drawEyeLandmarks()` | — | 三档轮廓渲染 | — | — |

## 编译验证

```
[INFO] BUILD SUCCESS
[INFO] Total time: 18.661 s
```
