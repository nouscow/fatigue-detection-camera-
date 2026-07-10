kii# 迭代计划（20 天）

> ✅ = 已完成 &nbsp;&nbsp; 📋 = 待完成 &nbsp;&nbsp; 🟡 = 部分完成
>
> 最后更新：2026-07-10（项目第 3 天 · 动态重排 · 实际进度超前：D9 设置面板 + 系统托盘已提前完成 · 新增后续拓展计划）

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

## 📋 待完成工作

### 第一阶段：核心骨架（第 1–7 天）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| D3 | — | — | 🔴 在真机上体验原型，记录交互问题和改进建议 |
| D7 | — | — | 🔴 录制第一阶段演示视频，整理阶段成果截图 |

### 第二阶段：稳定性与打磨（第 8–14 天）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| D8 | — | — | 🔴 按测试清单逐项验收功能，记录 Bug 和体验问题 |
| D9 | — | ✅ 齿轮设置面板实现（SettingsDialog.java，运行时调参，读写 config.json）<br>✅ 后台运行（SystemTrayManager.java，系统托盘最小化，后台持续监测） | ✅ 设计设置面板布局方案（已合并到最终 UI） |
| D10 | — | — | 🔴 编写操作说明文档（图文版） |
| D11 | — | — | 🔴 制作答辩 PPT 初稿 |
| D12 | 🔴 端到端测试：不同光照、不同人脸、不同角度 | 🔴 根据测试结果微调阈值和滑窗参数 | 🔴 录制演示视频（启动→监测→闭眼→预警→恢复正常） |
| D13 | — | 🔴 准备离线演示方案：若摄像头不可用，使用预录视频文件 | 🔴 剪辑演示视频，加字幕和分镜标注 |
| D14 | 🔴 阶段审查：完整功能 + 稳定性测试，确认可以答辩 | 🔴 最终 Bug 修复 | 🔴 PPT 终稿，排练演讲 |

### 第三阶段：答辩准备（第 15–20 天）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| D15 | 🔴 预演答辩：模拟评委提问，准备应答话术 | 🔴 准备演示环境（测试摄像头、光照条件） | 🔴 排练演讲，控制时间 8 分钟内 |
| D16 | 🔴 整理答辩话术：重点讲疲劳检测原理、EAR 算法、阈值确定依据 | 🔴 关键代码加注释，确保可读性 | 🔴 制作最终版 PPT |
| D17 | 🔴 准备 Q&A 应答材料（ONNX Runtime 原理、JavaFX 线程模型、性能优化） | 🔴 最终回归测试 | 🔴 录制备用演示视频 |
| D18 | 🔴 打印纸质材料 | 🔴 检查打包产物完整性 | 🔴 打印用户手册 |
| D19 | 🔴 设备检查，备用方案确认 | 🔴 准备两台电脑（主力 + 备用） | 🔴 确认 PPT、视频、文档齐全 |
| D20 | 🔴 **终验答辩** | 🔴 现场演示 + 回答技术问题 | 🔴 配合操作 PPT |

---

## ⚠️ 阻塞项

| 优先级 | 任务 | 负责人 | 说明 |
|--------|------|--------|------|
| ~~P1~~ | ~~报警音效文件放置~~ | ~~全员~~ | ✅ 已完成：`src/main/resources/audio/` 已有 alert.wav / beep.wav / chime.wav / ding.wav |
| ~~P2~~ | ~~用户手册与实际项目对齐~~ | ~~樊~~ | ✅ 已完成：jar 包名已更正、haarcascade 说明已补充、config.json 格式已更新、设置面板和系统托盘使用说明已添加 |
| P1 | 端到端实测验证 | 沈 | 在真机上体验原型，记录交互问题和改进建议（原 D3 任务尚未执行） |
| P2 | 录制第一阶段演示视频 | 沈 | 整理阶段成果截图，录制演示视频（原 D7 任务） |
| P2 | 离线演示模式 | 樊 | 准备预录视频文件，答辩时摄像头不可用作为备选 |

---

## 🚀 后续拓展计划（Post-MVP）

> 以下三项为 MVP（第一优先级六项核心能力）交付后的智能化拓展，预计在原始 20 天迭代之外推进。
> 三者可并行，但「**人脸识别**」强依赖「**数据库存储**」（embedding 需落库），建议先落地拓展三再推进拓展二；拓展一（云端智能体）相对独立，可随时启动。
> 任务编号 `E1/E2…` 表示拓展阶段的天次，非原 20 天排期。

### 拓展一：兼容云端智能体 API

**目标**：疲劳预警触发时，调用云端智能体（OpenAI / 通义 / 文心 等兼容 API）获取干预建议并展示，本地预警不受影响。

| 天次 | 负责人 | 任务 |
|------|--------|------|
| E1 | 李 | 设计 `AgentClient` 抽象层（HTTP/REST，兼容 OpenAI 风格 / 自定义 endpoint），定义 `sendText()` / `getAdvice()` 接口 |
| E1 | 李 | API Key 安全存储（写入 `secrets.properties`，已在 `.gitignore`；禁止硬编码/提交），支持环境变量覆盖 |
| E2 | 李 | 异步调用 + 超时/重试 + 流式响应解析；调用失败优雅降级（不影响本地预警） |
| E2 | 樊 | `MainController` 在疲劳预警触发时调用 `AgentClient`，把最近 N 帧 EAR/状态摘要作为上下文发送 |
| E3 | 樊 | 设置面板新增「云端智能体」配置组（endpoint / apiKey / model / 开关）；界面展示智能体回复（对话框/提示条） |
| E3 | 沈 | 用户手册补充 API 配置说明 + FAQ（Key 安全、计费、网络失败降级） |

**关键技术点**
- 抽象 `AgentProvider` 接口，便于替换不同厂商；默认实现 `OpenAiCompatibleProvider`。
- 上下文裁剪：仅发送 EAR/状态摘要，**不上传原始视频帧**，兼顾隐私与 token 成本。

### 拓展二：人脸识别功能

**目标**：对画面每张脸做身份识别，监测卡片显示人名而非 `#N`，支持注册 / 管理已知人脸。

| 天次 | 负责人 | 任务 |
|------|--------|------|
| E1 | 李 | 选型：FaceNet / ArcFace ONNX，或基于 Face Mesh 关键点向量化（轻量）；实现 embedding 提取 |
| E2 | 李 | `detectAndRecognize()`：对每张脸取 embedding，与已知人脸库做余弦相似度比对（阈值判定已知/未知） |
| E2 | 李 | `PersonRegistry`：首次出现未知脸时提示命名并保存 embedding（依赖拓展三数据库） |
| E3 | 樊 | 监测卡片用「人名」替代 `#N`；识别失败回退到 `#N` 编号 |
| E3 | 樊 | 设置面板「人脸库管理」：注册 / 删除 / 重命名已知人脸 |
| E4 | 沈 | 用户手册人脸识别章节 + 隐私说明（本地识别、数据不上云） |

**关键技术点**
- embedding 比对阈值需实测标定（建议余弦相似度 0.6–0.8）。
- 与现有 `FaceDetector.detectAll()` 串联：先检测人脸 → 再识别身份。

### 拓展三：数据库存储人脸数据（分个体记录）

**目标**：用 PostgreSQL 持久化人脸档案与每次监测的疲劳时序数据，支持按个体查询历史记录。

| 天次 | 负责人 | 任务 |
|------|--------|------|
| E1 | 李 | 选型 PostgreSQL；引入 JDBC 依赖（`org.postgresql:postgresql`），`config.json` 新增 `database` 配置组（host/port/db/user/password） |
| E2 | 李 | 设计表结构：`persons(id, name, embedding, created_at)`、`sessions(id, person_id, start, end)`、`records(id, session_id, ts, ear, fatigue_index, state)` |
| E2 | 李 | 实现 `FaceDataRepository`（DAO）：`savePerson` / `queryPersonByEmbedding` / `insertRecord` / `queryHistory(personId)` |
| E3 | 樊 | 新增「个人档案 / 历史记录」面板，按人展示疲劳趋势（折线图） |
| E3 | 樊 | 与拓展二联动：识别到的人 → 自动关联其历史记录 |
| E4 | 沈 | 数据隐私与导出说明文档（本地库位置、如何备份 / 清除） |

**关键技术点**
- 多人脸各自独立落库，`records` 经 `session_id → person_id` 关联。
- 写入放到采集线程之外（定时批量 insert 或异步队列），避免拖慢 15fps 实时管线。
- embedding 用 `bytea` 存储（或用 `jsonb` / `real[]` 向量）；可选用 `pgvector` 扩展做余弦相似度检索，替代应用层比对
- PostgreSQL 为服务端数据库，需在本地或容器（如 Docker）运行实例；首次启动自动建表（Flyway / 手动 SQL）
- 敏感数据不出本机，用户手册说明库位置与一键清除方式

### ⚠️ 拓展风险与合规

| 风险 | 对策 |
|------|------|
| 人脸数据隐私合规 | PostgreSQL 本地/容器部署，数据不出本机；用户手册明确告知，提供一键清除 |
| API Key 泄露 | 仅存 `secrets.properties`（已 gitignore），支持环境变量；禁止提交/硬编码 |
| 实时性能下降（推理 + DB 写入） | 识别/落库异步化，DB 批量写入，embedding 比对限制频次 |
| 识别误判 | 阈值可配置 + 人工命名确认，未知脸回退 `#N` |
