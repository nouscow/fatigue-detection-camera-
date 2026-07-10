kii# 迭代计划（20 天）

> ✅ = 已完成 &nbsp;&nbsp; 📋 = 待完成 &nbsp;&nbsp; 🟡 = 部分完成
>
> 最后更新：2026-07-09（项目第 3 天 · 动态重排 · 实际进度超前：D9 设置面板 + 系统托盘已提前完成）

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
| P1 | 报警音效文件放置 | 全员 | 下载 alarm.wav 放入 `src/main/resources/audio/`，取消 MainController 中报警音效加载的注释 |
| P2 | 用户手册与实际项目对齐 | 樊 | 手册中 jar 包名 `fatigue-monitor-1.0.jar` 改为实际 `fatigue-detection-camera-1.0-SNAPSHOT.jar`；补充 haarcascade_frontalface_default.xml 说明；FAQ 添加 face_mesh.onnx 模型下载地址 |
| P3 | 端到端实测验证 | 沈 | 在真机上体验原型，记录交互问题和改进建议（原 D3 任务尚未执行） |
| P3 | 录制第一阶段演示视频 | 沈 | 整理阶段成果截图，录制演示视频（原 D7 任务） |
