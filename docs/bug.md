# Bug 修复与验证记录

> 分支：`dev/coder-li`
>
> 创建日期：2026-07-16
>
> 最后更新：2026-07-24（新增第八节：代码核实根因复盘）

---

## 一、Bug 1：仰视/俯视关键点误跳

### Bug 描述

- 仰视 → 眼部 landmark 跳至鼻孔区域，EAR 计算基于鼻孔坐标
- 俯视 → 眼部 landmark 跳至额头区域，轮廓框脱离真实眼部
- 对应用例：A4、A5、E1、E2

### 修复改动

1a. **FaceLandmarks.isValidEyePoints()** 新增眼-鼻绝对位置约束：眼中心 Y 与鼻尖 Y 差值在 [-0.40, 0.05] 范围内，超出则返回 false

1b. **FaceDetectorService.assessQuality()** eye-nose 检查从降级 LOW 升级为硬拒绝 INVALID

1c. **EarCalculator.calculateAverageEar()** 集成 D6 逐眼校验：`isInNoseRegion()` + `checkLeftRightEyePosition()` + `checkEyeNoseRelationship()`，不通过的眼标记不可用

### 验证结果

| 序号 | 测试项 | 预期结果 | 实际结果 | 通过 |
|:---:|--------|----------|----------|:---:|
| A4 | 俯视 15° | 正常检测，检测框不跳变 | | ☑ |
| A5 | 仰视 15° | 正常检测，检测框不跳变 | | ☑ |
| E1 | 仰视时眼部 8 点位置 | 8 个 EAR 点始终在眼眶范围内 | | ☑ |
| E2 | 俯视时眼部 8 点位置 | 8 个 EAR 点始终在眼眶范围内 | | ☑ |

---

## 二、Bug 2：半脸出画 + 仰视时眼睛轮廓脱离

### Bug 描述

- 人脸部分移出画面时，可见眼的轮廓框与关键点脱离
- 仰视加剧此问题
- 对应用例：O5、E3、E13

### 修复改动

2a. **FaceLandmarks.isEyeContourConsistent()** 改用 EAR 8 点质心与轮廓 16 点质心的欧氏距离（≤ 0.05 为可靠）

2b. **MainController.drawEyeLandmarks()** 三档轮廓渲染：≤ 0.05 正常实线 / 0.05~0.10 半透明细线+? / > 0.10 不绘制

2c. **FaceDetectorService.assessQuality()** 人脸完整度自适应容差：completeness < 0.5 时轮廓不一致仅降级 LOW，≥ 0.5 时硬拒绝 INVALID

### 验证结果

| 序号 | 测试项 | 预期结果 | 实际结果 | 通过 |
|:---:|--------|----------|----------|:---:|
| O5 | 半边脸移出窗口 | 正常检测或提示不完整 | 直接不显示 | ☐ |
| E3 | 眼睛轮廓 16 点与 EAR 8 点一致性 | 轮廓框包络 EAR 点，不脱离 | 合格 | ☑ |
| E11 | 仰视眼睛框位置 | 框跟随真实眼部或变红提示无效 | 通过 | ☑ |
| E12 | 俯视眼睛框位置 | 框跟随真实眼部或变红提示无效 | 触发单眼模式 | ☐ |
| E13 | 半脸出画时框行为 | 可见眼框正常，不可见眼框消失 | 直接全部眼眶消失 | ☐ |

---

## 三、Bug 3：鼻孔误检为第二只眼

### Bug 描述

- 单眼被遮挡或侧脸时，MediaPipe 将鼻孔暗区识别为"另一只眼睛"
- 左眼关键点跳到右侧鼻翼区域（或右眼跳到左侧），EAR 基于鼻孔坐标计算
- 对应用例：O6、E9

### 修复改动

3a. **FaceLandmarks.isValidEyePoints()** 新增左右眼水平对称约束：以鼻尖 X 为参考，左眼中心 X 应 < 鼻尖 X + 0.02，右眼应 > 鼻尖 X - 0.02

3b. **FaceLandmarks.isInNoseRegion()** 纳入鼻翼关键点（index 129、358）三点质心，阈值从 ±0.035 收紧到 ±0.03

3c. **EarCalculator** 单眼降级路径：P0 鼻孔误检排除 → P0 左右眼位置校验 → P1 眼-鼻垂直关系校验，双眼不可用返回 -1

### 验证结果

| 序号 | 测试项 | 预期结果 | 实际结果 | 通过 |
|:---:|--------|----------|----------|:---:|
| O6 | 半只眼睛被遮挡 | 正常检测或提示遮挡 | 通过 | ☑ |
| E9 | 单眼遮挡回退 | 另一只眼 EAR 正常，不锁死 | 通过 | ☑ |
| E10 | 正面眼睛框位置 | 绿框贴合眼部，EAR 标签可读 | 没问题 | ☑ |

---

## 四、Bug 4：15° 俯仰角检测框跳变

### Bug 描述

- 俯视 15° → 检测框跳至脑门（额头），眼睛轮廓框脱离真实眼部区域
- 仰视 15° → 检测框跳至鼻孔区域，眼睛关键点与轮廓框脱离
- 根因：Haar 级联检测器在 15° 俯仰角时 bbox 帧间突变，纯空间检查无法捕获

### 修复改动

4a. **绝对阈值收紧** -0.40 → -0.25（FaceLandmarks + FaceDetectorService 三处同步）

4b. **新增比例校验** |眼-鼻距离| / 眼-嘴距离，阈值 0.7（尺度无关），新增 `FaceLandmarks.computeMouthCenterY()` 方法

4c. **人脸 bbox 时序 EMA 平滑**（FaceDetectorService.detectAll()）：alpha=0.4，含大幅跳变检测（> 50% 脸高重置）、超时重置（> 90 帧）、无人脸重置

4d. **眼-鼻距离时序一致性检查**（FaceDetectorService.assessQuality()）：帧间变化 > 0.06 判 INVALID，空间检查 INVALID 时同步重置参考值

### 验证结果

| 序号 | 测试项 | 预期结果 | 实际结果 | 通过 |
|:---:|--------|----------|----------|:---:|
| A1 | 正面（0°） | 正常检测，眼睛框贴合 | 通过 | ☑ |
| A2 | 左侧偏转 15° | 正常检测 | 通过 | ☑ |
| A3 | 右侧偏转 15° | 正常检测 | 通过 | ☑ |
| A4 | 俯视 15° | 正常检测，检测框不跳变 | 通过 | ☑ |
| A5 | 仰视 15° | 正常检测，检测框不跳变 | 通过 | ☑ |
| A6 | 左侧偏转 30° | 正常检测或提示角度过大 | 直接消失 | ☐ |
| A7 | 右侧偏转 30° | 正常检测或提示角度过大 | 直接消失 | ☐ |
| A8 | 俯视 30° | 正常检测或提示角度过大 | 直接消失 | ☐ |
| A9 | 仰视 30° | 正常检测或提示角度过大 | 直接消失 | ☐ |
| E4 | 左右眼对称性 | 左右眼 spread 比值 > 0.3 | 通过 | ☑ |
| E5 | 眼部-鼻部垂直关系 | 眼部 Y < 鼻部 Y（眼睛在鼻子上方） | 通过 | ☑ |
| E6 | 正常睁眼缓慢转头 | EAR 保持 > 阈值，不触发闭眼 | 没问题 | ☑ |
| E7 | 快速仰头/低头 | EAR 不出现突变尖峰 | 没问题 | ☑ |
| E8 | EAR 跳变抑制（阈值 0.18） | 单帧 EAR 突变 > 0.18 时被丢弃 | 没问题 | ☑ |

---

## 五、光照与遮挡场景回归测试

### 光照场景

| 序号 | 测试项 | 预期结果 | 实际结果 | 通过 |
|:---:|--------|----------|----------|:---:|
| L1 | 强光直射面部 | 正常检测眼睛状态，眼睛框不脱离 | 通过 | ☑ |
| L2 | 逆光环境 | 正常检测眼睛状态 | 通过 | ☑ |
| L3 | 低光照/昏暗环境 | 正常检测眼睛状态 | 通过 | ☑ |
| L4 | 光照快速变化 | EAR 值稳定不跳变，不触发误报 | 通过 | ☑ |
| L5 | 侧光/局部阴影 | 正常检测眼睛状态 | 通过 | ☑ |

### 遮挡场景

| 序号 | 测试项 | 预期结果 | 实际结果 | 通过 |
|:---:|--------|----------|----------|:---:|
| O1 | 部分额头遮挡（刘海） | 正常检测眼睛状态 | 通过 | ☑ |
| O2 | 眼镜遮挡 | 正常检测眼睛状态 | 通过 | ☑ |
| O3 | 头发遮挡眼部 | 正常检测或提示遮挡 | 少部分遮挡有效，手掌遮挡直接检测不到 | ☐ |
| O4 | 口罩遮挡面部 | 正常检测眼睛状态 | 口罩在不遮住鼻子的情况下有效 | ☐ |

### D6 修复专项

| 序号 | 测试项 | 预期结果 | 实际结果 | 通过 |
|:---:|--------|----------|----------|:---:|
| D1 | D6 修复功能验证 | 修复生效，符合预期 | 通过 | ☑ |
| D2 | 修复后无回归问题 | 其他功能不受影响 | 通过 | ☑ |
| D3 | 性能指标 | FPS ≥ 10，响应延迟 < 200ms | 通过 | ☑ |

---

## 六、测试结论

- **测试人员**: designer樊
- **测试日期**: 2026-07-19
- **总体结论**: ☐ 通过 / ☑ 不通过
- **眼睛锁定评估**: ☐ 稳定 / ☑ 存在误检 / ☐ 严重漂移
- **备注**: Bug 2 半脸出画场景（O5/E12/E13）未通过；Bug 4 30°大角度（A6-A9）直接消失；遮挡场景手掌遮挡和口罩遮鼻子效果不佳
- **代码核实剩余根因（2026-07-24）**:
  1. **Bug 1/2/3 的"可见误检"未消除**：D6 校验只保护 EAR 数值计算，未应用到 `alignFace()`（识别对齐）和绘制层，故仰视/俯视跳点仍会在画面上显示、并影响识别对齐质量。
  2. **Bug 4 根因在检测器层级**：15° 俯仰 bbox 跳变由 `detectAll()` 的 bbox EMA 平滑缓解，但 Haar/SCRFD 在 >15~30° 时 bbox 崩溃属检测器能力边界，EMA 无法恢复，故 A6–A9（30°）直接消失——非 EAR 层可解，需检测器/多模型兜底。
  3. **半脸出画（O5/E12/E13）属几何缺失**：单眼离框后只剩另一眼 EAR，D6 校验无法"找回"缺失眼，只能触发单眼模式或隐藏；需检测器补全或被遮挡侧明确提示。
  4. 上述 1–3 均不源于 EAR 算法本身，EAR 计算在 D6 校验下已稳定；问题在"校验未向识别与可视化传播"以及"检测器大角度/遮挡能力边界"。

---

## 七、防御层级总览

| 层级 | 位置 | Bug 1 | Bug 2 | Bug 3 | Bug 4 |
|------|------|-------|-------|-------|-------|
| 检测层 | `FaceDetectorService.detectAll()` | — | — | — | bbox EMA 时序平滑 |
| 模型层 | `FaceLandmarks.isValidEyePoints()` | 眼-鼻绝对位置约束 | — | 左右眼水平对称约束 | 阈值收紧 + 比例校验 |
| 模型层 | `FaceLandmarks.isInNoseRegion()` | — | — | 鼻翼三点质心 + ±0.03 阈值 | — |
| 模型层 | `FaceLandmarks.isEyeContourConsistent()` | — | 质心欧氏距离 ≤ 0.05 | — | — |
| 质量层 | `FaceDetectorService.assessQuality()` | 眼-鼻硬拒绝 INVALID | 完整度自适应容差 | — | 阈值收紧 + 比例校验 + 时序一致性 |
| EAR 层 | `EarCalculator.calculateAverageEar()` | D6 逐眼校验 ✅(代码核实生效) | — | 单眼降级路径 ✅ | — |
| 识别层 | `FaceRecognitionService.alignFace()` | ⚠️未覆盖D6校验 | ⚠️同左 | ⚠️同左 | — |
| 绘制层 | `MainController.drawEyeLandmarks()` | 三档轮廓渲染；⚠️不应用D6故跳变点仍可见 | 三档轮廓渲染 | — | — |

> **代码核实补充（2026-07-24）**：`EarCalculator.calculateAverageEar()` 中的 D6 逐眼校验（第135–169行：`isInNoseRegion` 鼻孔排除、`checkLeftRightEyePosition` 左右位置、`checkEyeNoseRelationship` 眼-鼻垂直关系、对称性检查）**确已落地并保护 EAR 计算**。但该套校验**仅作用于 EAR 路径**，未传播到两条关键下游：
> 1. **人脸识别对齐** `alignFace()` 直接用眼部/鼻尖质心做仿射变换，无 D6 校验 → 仰视/俯视关键点跳变时对齐变形，embedding 质量下降（衔接 P1 报告中 `validateFaceFeatures` 过严导致识别被静默跳过的问题）。
> 2. **可视化绘制** `drawEyeLandmarks()` 仅按质量三档渲染，**不应用 D6 校验** → 用户仍能"看见"跳到鼻孔/额头的关键点（即文档所述"可见误检"）。EAR 算对了，但画面上的误检并未消除。

---

## 九、Bug 5：SCRFD 检测框尺寸异常导致人脸检测完全失效

### Bug 描述

- SCRFD 500M 模型检测到的区域全部是 6-10px 的垃圾框（远小于真实人脸 100-300px）
- 由于 SCRFD 返回非空结果，Haar 级联回退不被触发
- `processSingleFace()` 中 `w < 40 || h < 40` 判断将所有垃圾框丢弃
- 结果：无论有无人脸，系统都报告"未检测到人脸"
- 对应用例：所有场景

### 根因分析

SCRFD 500M 模型的坐标解码输出异常（可能是模型本身或预处理问题），但代码层面缺少对垃圾检测框的过滤机制。

### 修复改动

**SCRFDModel.detectRegions()** 添加最小尺寸过滤：
```java
final int MIN_FACE_SIZE = 30;
List<int[]> filtered = new ArrayList<>();
for (int[] box : faces) {
    int w = box[2] - box[0];
    int h = box[3] - box[1];
    if (w >= MIN_FACE_SIZE && h >= MIN_FACE_SIZE) {
        filtered.add(box);
    }
}
```

### 修复效果

| 指标 | 修复前 | 修复后 |
|------|--------|--------|
| 人脸识别 | 每帧失败 | 相似度 0.85-0.86（稳定） |
| 疲劳检测 | 每帧失败 | 最高 97.7，平均 47.4（正常工作） |
| 检测路径 | SCRFD 垃圾框阻塞 | Haar 接管成功 |

### 验证结果

| 序号 | 测试项 | 预期结果 | 实际结果 | 通过 |
|:---:|--------|----------|----------|:---:|
| B5-1 | 正常人脸检测 | 每帧检测到人脸 | 相似度 0.85+ | ☑ |
| B5-2 | 疲劳指标计算 | EAR、疲劳指数正常计算 | 最高 97.7，平均 47.4 | ☑ |
| B5-3 | 识别功能 | 识别已注册人员 | 识别成功 | ☑ |

---

## 十、Bug 6：SettingsDialog 保存后 MediaPipe 推理崩溃（模型路径混淆）

### Bug 描述

打开 SettingsDialog 点击"保存"后，终端立即报错：
```
[ERROR] 推理失败: Got invalid dimensions for input: input.1 for the following indices index: 1 Got: 256 Expected: 3
```
- 人脸关键点完全丢失（0 个关键点）
- 疲劳检测停止工作
- 对应用例：任何一次 Settings 保存操作

### 根因分析

`MediaPipeFaceMeshModel.load()` 原先调用 `AppConfig.getModelPath()` 获取模型路径，而 `config.json` 中 `model.path = "D:\...\scrfd_500m.onnx"`（绝对路径指向 SCRFD 模型）。

流程：
1. `SettingsDialog` 保存 → 触发 `FaceDetectorService.reloadModel()`
2. `reloadModel()` 调用 `MediaPipeFaceMeshModel.getInstance().load()`
3. `load()` 调用 `AppConfig.getModelPath()` → 返回 SCRFD 路径
4. `OnnxRuntime` 加载 SCRFD 模型（输入 3×640×640）到 MediaPipe 位（期望输入 3×256×256）
5. 推理时维度不匹配 → `ORT_INVALID_ARGUMENT` 崩溃

### 修复改动

**MediaPipeFaceMeshModel.java — `load()` 方法**：改为始终使用内部 `MODEL_PATH` 常量，不再读取 `config.json` 的 `model.path`：

```java
// 修复前
private String modelPath;
public synchronized void load() { modelPath = AppConfig.getModelPath(); ... }

// 修复后
private static final String MODEL_PATH = "models/face_mesh.onnx";
public synchronized void load() { this.modelPath = MODEL_PATH; ... }
```

### 修复效果

| 指标 | 修复前 | 修复后 |
|------|--------|--------|
| Settings 保存后 | 立即崩溃，0 关键点 | 478 关键点，正常工作 |
| 模型加载路径 | `config.json` → SCRFD 路径 | 固定 `models/face_mesh.onnx` |
| reloadModel() 行为 | 加载错误模型 | 正确加载 FaceMesh 模型 |

### 验证结果

| 序号 | 测试项 | 预期结果 | 实际结果 | 通过 |
|:---:|--------|----------|----------|:---:|
| B6-1 | 首次启动 | 478 关键点 | 478 关键点 | ☑ |
| B6-2 | Settings 保存后 | 478 关键点，无崩溃 | 478 关键点，无错误 | ☑ |
| B6-3 | 人脸识别 | 匹配已注册用户 | 未匹配（需重新注册）¹ |

> ¹ 已注册 embedding 是在错误模型下生成的，修复后需重新注册人脸。

---
