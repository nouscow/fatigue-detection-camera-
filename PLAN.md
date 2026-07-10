# 迭代计划（D4 起重新排期）

> ✅ = 已完成 &nbsp;&nbsp; 📋 = 待完成 &nbsp;&nbsp; 🟡 = 部分完成 &nbsp;&nbsp; 🎯 = 里程碑
>
> 最后更新：2026-07-10（D4 · **v1 正式发布** · D5 起进入拓展功能迭代）

---

## ✅ 已完成工作汇总

### 樊

- Maven 项目骨架、pom.xml、包结构、.gitignore、Maven Wrapper
- JavaFX 窗口骨架（BorderPane + ImageView + 仪表盘）
- FXML + CSS 暖色调/薰衣草主题（#FDF6F0 暖白霜背景、#C3AED6 薰衣草紫主色、薄荷/浅琥珀/珊瑚粉三态）
- 摄像头线程管理框架（CameraService captureLoop）
- 眼部关键点绘制叠加层（Canvas 640×480，薄荷矩形框+EAR标签+双层描边+浅琥珀虚线，多人脸海雾紫区分）
- Canvas/ImageView 坐标对齐（640×480，preserveRatio=false 防 letterbox 错位）
- 运行时长移至底部状态栏
- 多人脸编号标注(#N EAR)
- 多脸监测列表面板（卡片式，每脸 ProgressIndicator 仪表环 + EAR/疲劳进度条）
- AppConfig 配置加载与热加载
- Launcher 启动类修复、应用图标设置
- MainController.onToggleMonitor 摄像头启停逻辑恢复
- processFrame 完整帧处理管线
- 预警系统骨架（FatigueState 驱动 UI 闪烁/报警）
- 仪表盘集成：ProgressBar 实时 EAR 值，颜色随 FatigueState 变化（薄荷→浅琥珀→珊瑚粉）
- 异常状态提示（无人脸时右侧面板显示"暂无检测到人脸"）
- 打包 fat jar（mvn package shade:shade，签名排除 + ServicesResourceTransformer）
- README.md
- 代码审查 + 配置热加载

### 李

- JavaCV 依赖解析
- FaceDetector ONNX Runtime 代码（NHWC 输入 + 4D 输出展平）
- EarCalculator 完整算法（左右眼各 6 个关键点）+ 4 个单元测试
- FatigueJudge 滑窗算法（滑窗累加，输出 0–100 归一化）
- FaceLandmarks 数据类、FatigueState 枚举
- FrameConverter（ByteBuffer + PixelWriter）
- CameraService 采集循环（captureLoop + frame.clone 防黑帧）
- 5 帧滑动平均 EAR 平滑滤波（earHistory 队列）
- processFrame 全链路：FrameConverter → FaceDetector → EarCalculator → FatigueJudge → UI 更新
- 边界情况处理：hasFace 人脸有效性验证、亮度估算、人脸丢失超时重置、渐进式疲劳衰减、摄像头自动重启
- 无人脸场景处理（右侧面板提示，疲劳指数渐进衰减）
- 内存泄漏修复（frame.clone），15fps 稳定运行
- Fat Jar 打包验证（shade plugin 签名排除 + ServicesResourceTransformer，Windows 启动成功）
- ONNX 模型 NHWC 恢复，摄像头画面正常显示，每帧 478 关键点检测验证通过
- **齿轮设置面板**（SettingsDialog.java）：运行时调参（模型路径、摄像头编号、EAR 阈值、闭眼帧数、滑窗大小、疲劳阈值、人脸丢失超时），读写 config.json，支持模型热切换
- **系统托盘后台运行**（SystemTrayManager.java）：AWT SystemTray + Swing JPopupMenu（恢复窗口/暂停监测/退出），中文正常显示，双击恢复窗口

### 沈

- UI 布局方案 + 配色方案（合并至 `UI设计方案_疲劳监测系统.md`：暖色调/薰衣草主题色板 + FXML 骨架 + CSS 类名 + 交互流程）
- 答辩 PPT 大纲（`答辩PPT大纲_疲劳监测系统.md`：13 页结构 + 演讲话术 + Q&A 预案 + 时间分配）
- 竞品参考（`竞品参考_疲劳检测系统对比.md`：3 类方案对比 + 差异化优势 + 演讲话术）
- 用户手册（`用户手册_疲劳监测系统.md`：安装步骤 + 界面说明 + 配置参数 + FAQ）

---

## 🎯 D4 里程碑：v1 发布

> **v1 包含以下核心能力：**
> - 摄像头实时画面采集与显示（640×480，15fps）
> - ONNX Runtime 人脸检测（478 关键点）
> - EAR 疲劳算法 + 5 帧滑动平均 + 滑窗疲劳判定（0–100）
> - 多人脸监测卡片（编号、EAR、疲劳指数仪表环）
> - 预警系统（UI 闪烁/颜色三级变化：薄荷→浅琥珀→珊瑚粉）
> - 无人脸/人脸丢失/渐进衰减/摄像头自动重启
> - 齿轮设置面板（运行时调参，读写 config.json，模型热切换）
> - 系统托盘后台运行
> - 暖色调薰衣草主题 UI
> - Fat Jar 一键启动

---

## 📋 D5–D20 新排期

### 第一阶段：稳定性打磨 + 答辩素材（D5–D7）

> **目标**：补齐核心体验短板，录制演示视频，为拓展功能开发扫清阻塞。

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D5** | 🔴 端到端实测：不同光照/不同人脸/不同角度，记录交互问题 | 🔴 根据测试结果微调阈值（EAR/闭眼帧数/滑窗大小）和滑窗参数 | 🔴 **真机体验**：在真机上运行 v1，记录交互问题和改进建议 |
| **D6** | 🔴 离线演示模式：准备预录视频文件，答辩时摄像头不可用作为备选 | 🔴 修复 D5 端到端测试发现的 Bug | 🔴 录制第一阶段演示视频，整理阶段成果截图 |
| **D7** | 🔴 阶段审查：确认核心功能稳定，确认拓展功能开发优先级 | 🔴 拓展功能技术方案设计（AgentClient 接口 / 人脸识别选型 / DB 选型） | 🔴 整理用户手册反馈，补充遗漏截图 |

---

### 第二阶段：拓展功能开发（D8–D16）

> **目标**：并行推进三个拓展方向，D16 完成全部代码开发。
>
> 依赖关系：🔵 拓展一（云端智能体）独立 ⇢ 🟢 拓展三（数据库）先决于 🔶 拓展二（人脸识别）

#### D8–D10：拓展一 — 云端智能体 API

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D8** | — | 🔵 `AgentClient` 抽象层（HTTP/REST，兼容 OpenAI 风格），`sendText()` / `getAdvice()` 接口 | — |
| **D9** | 🔵 MainController 在疲劳预警触发时调用 AgentClient，将最近 EAR/状态摘要作为上下文 | 🔵 API Key 安全存储（`secrets.properties`，gitignore，环境变量覆盖）<br>🔵 异步调用 + 超时/重试 + 流式响应解析；失败优雅降级 | — |
| **D10** | 🔵 设置面板新增「云端智能体」配置组（endpoint / apiKey / model / 开关）<br>🔵 界面展示智能体回复（对话框/提示条） | — | 🔵 用户手册补充 API 配置说明 + FAQ（Key 安全、计费、网络失败降级） |

#### D10–D13：拓展三 — 数据库存储

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D10** | — | 🟢 PostgreSQL 选型；JDBC 依赖，`config.json` 新增 `database` 配置组 | — |
| **D11** | — | 🟢 表结构：`persons(id, name, embedding, created_at)`、`sessions(id, person_id, start, end)`、`records(id, session_id, ts, ear, fatigue_index, state)` | — |
| **D12** | 🟢 新增「个人档案 / 历史记录」面板，按人展示疲劳趋势（折线图） | 🟢 `FaceDataRepository`（DAO）：`savePerson` / `queryPersonByEmbedding` / `insertRecord` / `queryHistory` | — |
| **D13** | 🟢 与拓展二联动：识别到的人 → 自动关联历史记录 | 🟢 批量写入优化（异步队列），避免拖慢 15fps 管线 | 🟢 数据隐私与导出说明文档 |

#### D11–D14：拓展二 — 人脸识别

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D11** | — | 🔶 选型 FaceNet / ArcFace ONNX 或 Face Mesh 向量化；实现 embedding 提取 | — |
| **D12** | — | 🔶 `detectAndRecognize()`：embedding + 余弦相似度比对（阈值判定已知/未知） | — |
| **D13** | 🔶 监测卡片用「人名」替代 `#N`；识别失败回退编号 | 🔶 `PersonRegistry`：未知脸提示命名并保存 embedding（依赖 DB） | — |
| **D14** | 🔶 设置面板「人脸库管理」：注册 / 删除 / 重命名已知人脸 | 🔶 embedding 比对阈值实测标定 | 🔶 用户手册人脸识别章节 + 隐私说明 |

#### D15–D16：拓展联调 + 收尾

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D15** | 🔴 端到端回归测试：三个拓展功能串联验证 | 🔴 三拓展 Bug 修复 + 性能调优 | 🔴 更新全部文档，确保与最新功能对齐 |
| **D16** | 🎯 **v2 发布**：含全部拓展功能 | 🎯 Fat Jar 打包验证（含新依赖） | 🎯 录制 v2 演示视频 + 截图归档 |

---

### 第三阶段：答辩冲刺（D17–D20）

> **目标**：打磨呈现质量，全员通过终验答辩。

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| **D17** | 🔴 答辩话术整理：EAR 原理、阈值确定、ONNX Runtime、JavaFX 线程模型 | 🔴 关键代码加注释，确保可读性 | 🔴 制作最终版 PPT（含拓展功能演示页） |
| **D18** | 🔴 预演答辩 + 模拟 Q&A | 🔴 最终回归测试（全部功能 + 边界） | 🔴 排练演讲，控制 8 分钟内 |
| **D19** | 🔴 准备 Q&A 应答材料 | 🔴 两台电脑环境准备（主力 + 备用） | 🔴 打印用户手册 + 纸质材料 |
| **D20** | 🔴 设备检查，备用方案确认 | 🔴 检查打包产物完整性 | 🔴 确认 PPT、视频、文档齐全 |
| **D20 终验** | 🎯 **终验答辩** | 🎯 现场演示 + 技术问题解答 | 🎯 配合操作 PPT |

---

## 🛑 阻塞项归档

| 优先级 | 任务 | 负责人 | 状态 |
|--------|------|--------|------|
| ~~P1~~ | ~~报警音效文件放置~~ | ~~全员~~ | ✅ 已完成 |
| ~~P2~~ | ~~用户手册与实际项目对齐~~ | ~~樊~~ | ✅ 已完成 |
| P1 | 端到端实测验证 | 沈 | 🔄 移至 D5 |
| P2 | 录制第一阶段演示视频 | 沈 | 🔄 移至 D6 |
| P2 | 离线演示模式 | 樊 | 🔄 移至 D6 |
| P3 | 拓展功能 DB 依赖（unlogged table / 调试） | 李 | 🆕 新增 |

---

## 📐 拓展技术要点（备忘）

### 拓展一：云端智能体
- 抽象 `AgentProvider` 接口，默认 `OpenAiCompatibleProvider`
- 上下文裁剪：仅传 EAR/状态摘要，不上传原始视频帧
- 调用失败不影响本地预警

### 拓展二：人脸识别
- embedding 比对阈值 0.6–0.8（余弦相似度）
- 与 `FaceDetector.detectAll()` 串联：先检测 → 再识别
- 强依赖拓展三数据库

### 拓展三：数据库
- PostgreSQL 本地/容器部署，敏感数据不出本机
- embedding 用 `bytea` 存储，可选 `pgvector` 扩展
- 写入异步队列，不拖慢 15fps 管线
- 首次启动自动建表（Flyway / 手动 SQL）
