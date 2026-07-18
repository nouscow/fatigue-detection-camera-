

# 迭代计划 · 人物疲劳监测系统

> ✅ 已完成 | 🔄 进行中 | ⏳ 待完成 | 🎯 里程碑
>
> 最后更新：2026-07-18

---

## 🎯 D4 里程碑：v1 发布（已完成）

**v1 核心能力：**
- 摄像头实时画面采集与显示（640×480，15fps）
- ONNX Runtime 人脸检测（478 关键点）
- EAR 疲劳算法 + 5 帧滑动平均 + 滑窗疲劳判定（0–100）
- 多人脸监测卡片（编号、EAR、疲劳指数仪表环）
- 预警系统（颜色三级变化：薄荷→浅琥珀→珊瑚粉）
- 无人脸/人脸丢失/渐进衰减/摄像头自动重启
- 齿轮设置面板（运行时调参，读写 config.json，模型热切换）
- 系统托盘后台运行
- 暖色调薰衣草主题 UI
- Fat Jar 一键启动

---

## 第一阶段：稳定性打磨（D5–D7）

> **目标**：修复 D5 端到端测试发现的关键问题，补齐核心体验短板，录制演示视频。

### D5（已完成 ✅）

| 角色 | 完成事项 |
|------|----------|
| designer 樊 | ✅ 代码审查（近期 13 项功能），发现 5 个潜在问题；✅ 端到端实测，发现 5 个交互问题（详见交互问题记录） |
| coder 李 | ✅ 阈值微调（EAR/闭眼帧数/滑窗大小） |
| ppter 沈 | ✅ 真机体验 |

**D5 发现的关键问题：**

| # | 问题 | 优先级 | 负责人 | 状态 |
|---|------|--------|--------|------|
| 1 | 半手遮脸时模型错误猜测眼部位置（产生错误 EAR） | P1 | 李 | ✅ 已修复（D6） |
| 2 | 抬头关键点跳到鼻孔，低头跳到额头 | P1 | 李 | ✅ 已修复（D6） |
| 3 | 无摄像头时无法演示，需支持视频文件加载 | P1 | 樊+李 | ✅ 已完成 |
| 4 | 摄像头前有遮挡物时无提示 | P2 | 樊 | ✅ 已完成 |
| 5 | 默认配置未启用自动曝光 | P2 | 李 | ✅ 已完成 |

### D6（Bug 修复 ✅ + 演示准备 🔄）- 已完成

| 角色 | 任务 | 状态 |
|------|------|------|
| designer 樊 | 遮挡提示优化（"请勿遮挡人脸"）；离线演示模式（视频文件加载 UI） | ✅ 已完成 |
| coder 李 | ✅ 修复 #1 眼部置信度过滤；✅ 修复 #2 Z 值/索引验证；✅ 默认启用自动曝光 | ✅ 已完成 |
| ppter 沈 | ~~录制第一阶段演示视频~~ → 改为 D16 录制 v2 演示视频 | ⏳ 排期调整至 D16 |

### D7（阶段审查）- 已完成 ✅

| 角色 | 任务 | 状态 |
|------|------|------|
| designer 樊 | 回归测试：光照/角度/遮挡场景全面复测，确认 D6 修复验证通过 | ✅ 已完成（回归测试清单已创建，发现 3 个问题待修复） |
| coder 李 | ✅ 软件单体式重构；✅ config 首次启动生成；✅ 重新启用 D6 眼部位置校验；✅ 个人档案名称联动 | ✅ 已完成 |
| ppter 沈 | 整理用户手册反馈，补充遗漏截图 | ⏳ 待完成 |

**D7 代码审查发现的部署问题（2026-07-16）：**

| # | 问题 | 优先级 | 负责人 | 状态 |
|---|------|--------|--------|------|
| 1 | config.json 默认生成缺少关键配置段（database/notification/agent/window.closeBehavior/alarm.trimStart/trimEnd） | P1 | 樊 | ✅ 已修复（D7） |
| 2 | models 文件夹不存在时人脸识别功能失效（resolveProjectFile 从 jar 运行时找不到 models 文件夹） | P1 | 樊 | ✅ 已修复（D7） |

---

## 第二阶段：拓展功能开发（D8–D16）

> **目标**：并行推进三个拓展方向，D16 完成全部代码开发。

### D8–D10：拓展一 — 云端智能体 API（✅ 已完成）

> ✅ AgentClient 抽象层、OpenAiCompatibleProvider、secrets.properties、异步调用、超时/重试（MAX_RETRIES=2, 30s）、设置面板配置、adviceBar 展示均已实现。

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D8** | ✅ 已完成 | ✅ 已完成 | — |
| **D9** | ✅ 已完成 | ✅ 已完成 | — |
| **D10** | ✅ 已完成 | ✅ 已完成 | ✅ 用户手册补充 API 配置说明 |

### D10–D13：拓展三 — 数据库存储（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D10** | ✅ PostgreSQL 选型；✅ JDBC 依赖（HikariCP）；✅ docker-compose；✅ H2 降级方案；✅ PostgreSQL 容器启动验证 | — | — |
| **D11** | — | ✅ 表结构设计：persons/sessions/records | — |
| **D12** | ✅ 新增「个人档案/历史记录」面板 | ✅ FaceDataRepository（DAO） | — |
| **D13** | ✅ 识别到的人 → 自动关联历史记录（Session personId 自动更新） | ✅ 批量写入优化（每 30 帧定期 flush + shutdown 时 flush） | ✅ 数据隐私与导出说明文档 |

### D11–D14：拓展二 — 人脸识别（✅ 已完成）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D11** | ✅ FaceNet/ArcFace ONNX 选型；✅ 实现 embedding 提取 | — | — |
| **D12** | ✅ detectAndRecognize()：embedding + 余弦相似度比对；✅ NHWC/NCHW 输入格式修复 | — | — |
| **D13** | ✅ PersonRegistry：未知脸提示命名并保存 embedding；✅ 监测卡片用「人名」替代 #N；✅ 个人档案名称联动 PipelineResult | — | — |
| **D14** | ✅ 设置面板「人脸库管理」UI（人员列表 + 注册/删除人脸） | embedding 比对阈值实测标定 | ✅ 用户手册人脸识别章节 |

### D15–D16：拓展联调 + 收尾

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D15** | ✅ 端到端回归测试；✅ 三拓展 Bug 修复（闭眼检测失效、遮挡提示优先级、D6 眼部位置校验重新启用、Fat Jar 排除移动端）；✅ **OCP 开闭原则重构**（12 个新文件 + 5 个修改文件，消除 God Class）；✅ 个人档案名称显示修复；✅ 部署问题检测（config.json 缺失段 + models 路径）；✅ 核心单元测试补充（100 tests 全部通过） | ✅ OCP 重构中 AlarmService/FaceDetectorService/AgentClient 重构配合 | — |
| **D16** | 🎯 **v2 发布** | Fat Jar 打包验证 | 录制 v2 演示视频 |

**D15 完成记录（07-15 ~ 07-18）：**

| 日期 | 事项 | 负责人 |
|------|------|--------|
| 07-15 | 实现人脸识别核心模块（D11-D13）：FaceRecognitionService、PersonRegistry、schema.sql | 樊 |
| 07-16 | 下载 ArcFace 模型 + NHWC/NCHW 输入格式修复 | 辅助 |
| 07-16 | 核心集成：Session/Record 持久化 + 人脸识别激活 + 人脸库管理 UI | 樊 |
| 07-16 | 修复闭眼检测失效：伪闭眼 EAR 注入 + 遮挡提示优先级修正 | 李 |
| 07-16 | 重新启用 D6 眼部位置校验 + Fat Jar 排除移动端 | 樊 |
| 07-16 | 个人档案名称显示在摄像头识别结果列表 | 樊 |
| 07-16 | 部署问题检测与记录（config.json 缺失段、models 路径） | 樊 |
| 07-17 | 阶段四 Part B：核心单元测试补充（100 tests） | 李 |
| 07-18 | OCP 开闭原则重构：消除 God Class + 可插拔扩展点（12 个新文件） | 樊 |

### D17+：UI 切换功能（新增）

> **目标**：新增 UI 主题切换功能，用户可在运行时切换不同配色方案。

| 任务 | 负责人 | 状态 | 说明 |
|------|--------|------|------|
| UI 切换功能实现 | **coder 李** | ⏳ 待完成 | SettingsDialog 新增主题切换下拉框/开关；MainController 读取选择后动态切换 CSS；支持至少 2 套主题（当前暖色调/薰衣草 + 新主题）；config.json 新增 `ui.theme` 字段持久化 |
| UI 切换配色设计 | **ppter 沈** | ⏳ 待完成 | 设计新主题配色方案（色板、状态色、背景色、文字色）；输出配色文档（色值表 + 效果预览）；确保与现有薄荷/浅琥珀/珊瑚粉三态兼容 |

---

## 第三阶段：答辩冲刺（D17–D20）

> **目标**：打磨呈现质量，全员通过终验答辩。
>
> **答辩核心**：ppter 沈（上台答辩，负责与班级文档交互）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D17** | 答辩话术整理 | 关键代码加注释 | 制作最终版 PPT |
| **D18** | 预演答辩 + 模拟 Q&A | 最终回归测试 | 排练演讲，控制 8 分钟内 |
| **D19** | 准备 Q&A 应答材料 | 两台电脑环境准备 | 打印用户手册 |
| **D20** | 设备检查，备用方案确认 | 检查打包产物完整性 | 确认 PPT、视频、文档齐全 |
| **D20 终验** | 技术问题解答 | 现场演示 | 🎯 **上台答辩** |

---

## 📐 拓展技术要点

### 拓展一：云端智能体（已完成）
- 抽象 `AgentProvider` 接口，默认 `OpenAiCompatibleProvider`
- 上下文裁剪：仅传 EAR/状态摘要，不上传原始视频帧
- 调用失败不影响本地预警

### 拓展二：人脸识别（已完成）
- ArcFace ONNX 模型，512 维 embedding，余弦相似度比对阈值 0.6
- 与 `FaceDetector.detectAll()` 串联：先检测 → 再识别
- 监测卡片已识别人脸显示姓名，未识别显示「人脸 #N」

### 拓展三：数据库（已完成）
- PostgreSQL 16 本地/容器部署，敏感数据不出本机
- H2 内存数据库降级方案（PostgreSQL 不可用时自动切换）
- embedding 用 `bytea` 存储，首次启动自动建表
- 异步批量写入（每 30 帧 flush），不拖慢 15fps 管线

---

## 🛑 阻塞项

| 优先级 | 任务 | 负责人 | 状态 |
|--------|------|--------|------|
| P2 | 录制 v2 演示视频 | 沈 | ⏳ D16 |
| P2 | 整理用户手册反馈，补充遗漏截图 | 沈 | ⏳ 待完成 |
| P2 | 回归测试：光照/角度/遮挡场景全面复测 | 全员 | 🔄 进行中（回归测试清单已创建，部分用例待执行） |
| P1 | **UI 切换功能实现** | **李** | ⏳ 待完成 |
| P2 | **UI 切换配色设计** | **沈** | ⏳ 待完成 |

### 已解决阻塞项

| 优先级 | 任务 | 负责人 | 状态 |
|--------|------|--------|------|
| P1 | 修复 config.json 默认生成缺少关键配置段 | 樊 | ✅ 已修复 |
| P1 | 修复 models 文件夹不存在时人脸识别功能失效 | 樊 | ✅ 已修复 |
| P1 | 离线演示模式（视频文件加载） | 樊+李 | ✅ D6 已完成 |
| P1 | 眼部关键点误跳修复（遮脸猜测/抬头鼻孔/低头额头） | 李 | ✅ D6 已修复 |
| P1 | OCP 开闭原则重构（消除 God Class） | 樊 | ✅ D15 已完成 |
| P2 | 遮挡提示优化 | 樊 | ✅ D6 已完成 |
| P2 | 默认启用自动曝光 | 李 | ✅ D6 已完成 |
| P2 | 用户手册补充 API 配置说明 | 沈 | ✅ D10 已完成 |
| P2 | 数据隐私与导出说明文档 | 沈 | ✅ D13 已完成 |
| P2 | 用户手册人脸识别章节 | 沈 | ✅ D14 已完成 |
| P3 | 拓展功能 DB 依赖 | 樊+李 | ✅ D10 基础设施已完成 |

---

## 🐛 Bug 修复：JavaFX "Unsupported JavaFX configuration" 警告 ✅ 已修复

> 排期：D5（插入） | 优先级：P2（不影响功能，影响部署专业度） | 负责人：李 | 状态：✅ 已修复

### 问题现象

启动时控制台输出：
```
警告: Unsupported JavaFX configuration: classes were loaded from 'unnamed module @b8c50df'
```
程序功能不受影响，正常运行。

### 根因分析

| 项目 | 说明 |
|------|------|
| **直接原因** | JavaFX 17 的类被加载到了 JVM 的"未命名模块"（unnamed module）中 |
| **深层原因** | 项目没有 `module-info.java`，运行在传统 classpath 模式下；而 JavaFX 17 自身是 JPMS 模块（`javafx.controls` 等），两者加载方式冲突 |
| **触发位置** | `com.sun.javafx.application.PlatformImpl.startup()` 在初始化时检测到 JavaFX 模块不在 `module-path` 上 |
| **影响范围** | 仅输出一条警告，不影响 UI 渲染、摄像头、算法等全部功能 |
| **为何 Launcher 无效** | `Launcher.java` 解决的是 `Application.launch()` 从 classpath 调用时报错的问题，与模块加载警告是两个独立问题 |

### 修复方案

#### 方案 A：忽略（推荐当前阶段采用）

此警告为 **warning 级别**，不影响任何功能。当前项目处于答辩冲刺阶段，改动模块系统可能引入新风险，建议：

- 记录此问题，暂不修复
- 在答辩演示时如被问到，可解释为"JavaFX 11+ 模块化迁移的已知兼容性提示"

#### 方案 B：添加 module-info.java（彻底修复，建议 v2 后实施）

为项目引入 JPMS 模块声明，让 JavaFX 以命名模块方式加载。

**步骤：**

1. 新建 `src/main/java/module-info.java`：
```java
module fatigue.camera {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.media;
    requires onnxruntime;
    requires com.google.gson;
    requires org.bytedeco.javacv.platform;

    opens com.fatigue to javafx.fxml;
    opens com.fatigue.controller to javafx.fxml;
    opens com.fatigue.model to javafx.fxml;

    exports com.fatigue;
}
```

2. 移除 `Launcher.java`（不再需要 classpath workaround）

3. 更新 `pom.xml` 的 `javafx-maven-plugin`，将 mainClass 改回 `com.fatigue.App`

4. 重新 `mvn clean compile` 验证

**风险：** JPMS 与 JavaCV/ONNX Runtime 的模块兼容性需要逐个验证，可能需要额外的 `--add-opens` / `--add-reads` 参数。

#### 方案 C：运行时添加 JVM 参数抑制警告（中等方案）

在 `javafx-maven-plugin` 中添加：
```xml
<options>
    <option>--add-opens</option>
    <option>javafx.graphics/com.sun.javafx.application=ALL-UNNAMED</option>
</options>
```
或在 `java -jar` 启动时添加：
```
--add-opens javafx.graphics/com.sun.javafx.application=ALL-UNNAMED
```

此方案可抑制部分警告，但不一定完全消除 `PlatformImpl` 的输出。

### 推荐执行计划

| 阶段 | 行动 | 理由 |
|------|------|------|
| **当前（D5–D7）** | 采用方案 A，忽略警告 | 稳定性优先，避免模块化迁移引入新 Bug |
| **v2 发布后（D16+）** | 采用方案 B，添加 module-info.java | 有充足时间测试 JPMS 兼容性 |
| **临时** | 如演示时需要干净控制台，可采用方案 C | 零风险抑制输出 |

### 验证方法

修复后验证：
1. `mvn clean javafx:run` — 控制台无警告
2. `mvn clean package && java -jar target/fatigue-detection-camera-1.0-SNAPSHOT.jar` — 同上
3. 所有功能回归：摄像头、人脸检测、疲劳预警、托盘、音频
