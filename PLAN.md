kii# 迭代计划（20 天）

> 🟢 = 已完成 &nbsp;&nbsp; 🔴 = 未完成 &nbsp;&nbsp; 🟡 = 部分完成
>
> 最后更新：2026-07-09（UI 改版：浅色/靛蓝主题 + 卡片式多脸监测 + 齿轮设置/后台运行任务分配给 coder 李）

---

## 第一阶段：核心骨架（第 1–7 天）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| D1 | 🟢 创建 Maven 项目，配置 pom.xml，建立包结构，初始化 Git 仓库；搭建 JavaFX 窗口骨架（BorderPane + ImageView + 仪表盘区域） | 🟢 搭建 JavaCV 环境（依赖已解析），编写摄像头打开/关闭 Demo，验证 FrameGrabber 能拿到帧 | 🟢 UI 布局方案已提供（界面分区、交互流程、FXML 骨架、CSS 类名），已合并至 `UI设计方案_疲劳监测系统.md` |
| D2 | 🟢 编写 FXML + CSS 美化界面（浅色/靛蓝主题），添加"开始监测"按钮和帧率显示 | 🟢 模型已迁移到 ONNX Runtime 推理，NHWC 输入兼容，摄像头画面正常显示，478 关键点检测正常 | 🟢 配色方案已提供（靛蓝/紫/玫红三态色 + 浅色/靛蓝主题色板），已合并至 `UI设计方案_疲劳监测系统.md` |
| D3 | 🟢 摄像头线程管理框架已搭建（CameraService captureLoop）；🟢 眼部关键点绘制叠加层已完成（Canvas 640×480，靛蓝矩形框+EAR标签+双层描边+紫色虚线，多人脸颜色区分）；🟢 运行时长移至底部状态栏；🟢 多人脸编号标注(#N EAR)；🟢 多脸监测列表面板 | 🟢 实现 EAR 计算（左右眼各 6 个关键点），单元测试验证数值合理性 | 🔴 在真机上体验原型，记录交互问题和改进建议 |
| D4 | 🟢 在右侧仪表盘添加 ProgressBar 显示实时 EAR 值 | 🟢 实现闭眼事件判定（EAR < 0.2 且连续 ≥ 8 帧），编写测试用例 | 🟢 答辩 PPT 大纲已提供（13 页结构 + 演讲话术 + Q&A 预案），见 `答辩PPT大纲_疲劳监测系统.md` |
| D5 | 🟢 集成疲劳指数计算，仪表盘颜色随 FatigueState 变化（靛蓝→紫→玫红） | 🟢 疲劳指数算法（滑窗累加），数据结构完整，输出 0–100 归一化数值 | 🟢 竞品参考已提供（3 类方案对比 + 差异化优势 + 演讲话术），见 `竞品参考_疲劳检测系统对比.md` |
| D6 | 🟢 集成预警系统骨架：processFrame 中根据 FatigueState 标记触发闪烁/报警逻辑，alarmClip 已加载（alarm.wav 文件缺失，注释待启用） | 🟢 processFrame 全链路实现：FrameConverter → FaceDetector → EarCalculator → FatigueJudge → UI 更新 | 🟢 用户手册已提供（安装步骤、界面说明、配置参数、FAQ），见 `用户手册_疲劳监测系统.md` |
| D7 | 🟢 **阶段审查可通过**：全链路 摄像头→关键点→EAR→疲劳指数→预警 已完整实现 | 🟢 EAR 平滑滤波（5 帧滑动平均），关键点检测 478 点验证通过 | 🔴 录制第一阶段演示视频，整理阶段成果截图 |

### 第一阶段进度小结

**樊（已完成）**：Maven 项目骨架、pom.xml 依赖配置、包结构（controller/service/model/config/util）、.gitignore、Maven Wrapper、FXML 布局（BorderPane + 工具栏 + 视频区 + 仪表盘）、**浅色/靛蓝 CSS 主题**（#E8EEF6 浅色背景、#5B6FB5 靛蓝主色、靛蓝/紫/玫红三态）、AppConfig 配置加载与热加载、Launcher 启动类修复、应用图标设置、编译与启动验证通过、MainController.onToggleMonitor 摄像头启停逻辑恢复、processFrame 完整帧处理管线、**卡片式多脸监测面板**（每脸 ProgressIndicator 仪表环 + EAR/疲劳进度条）、预警系统骨架（FatigueState 驱动 UI 效果）、**眼部关键点绘制叠加层**（Canvas 640×480，靛蓝矩形框+EAR标签+多人脸检测+水下波纹动画）、**Canvas/ImageView 坐标对齐**（640×480，preserveRatio=false 防 letterbox 错位）、运行时长移至底部状态栏、多人脸编号标注、FaceDetector 原生内存修复。**已修复**：isValidEye 像素坐标 bug（轮廓不可见）、preserveRatio letterbox 错位。**待完成**：放置 alarm.wav 音频文件；修正手册中 jar 包名为实际构建产物名；在手册中补充 haarcascade_frontalface_default.xml 模型文件说明；在 FAQ 中添加 face_mesh.onnx 模型下载链接。

**李（已完成）**：JavaCV 依赖解析、FaceDetector ONNX Runtime 代码（NHWC 输入 + 4D 输出展平）、EarCalculator 完整算法 + 4个单元测试、FatigueJudge 滑窗算法、FaceLandmarks 数据类、FatigueState 枚举、FrameConverter（ByteBuffer + PixelWriter）、CameraService 采集循环（captureLoop + frame.clone 防黑帧）、ONNX 模型 NHWC 恢复、摄像头画面正常显示、每帧 478 关键点检测验证通过、边界情况处理（hasFace 人脸有效性验证、亮度估算、人脸丢失超时重置、渐进式疲劳衰减、摄像头自动重启）、**Fat Jar 打包验证**（shade plugin 签名排除 + ServicesResourceTransformer，Windows 启动成功）。⚠️ 实际产物名 `fatigue-detection-camera-1.0-SNAPSHOT.jar`，需统一命名。

**沈（已完成）**：UI 布局方案 + 配色方案（已合并为 `UI设计方案_疲劳监测系统.md`，浅色/靛蓝主题色板 + FXML 骨架 + CSS 类名 + 交互流程）、答辩 PPT 大纲（`答辩PPT大纲_疲劳监测系统.md`，13 页结构 + 演讲话术 + Q&A 预案 + 时间分配）、竞品参考（`竞品参考_疲劳检测系统对比.md`，3 类方案对比 + 差异化优势 + 演讲话术）、用户手册（`用户手册_疲劳监测系统.md`，安装步骤 + 界面说明 + 配置参数 + FAQ）。**待完成**：真机体验反馈、演示视频录制。

---

## 第二阶段：稳定性与打磨（第 8–14 天）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| D8 | 🟢 代码审查已完成，11 个源文件结构清晰；配置热加载已完成 | 🟢 Frame 内存泄漏已修复（frame.clone），15fps 稳定运行 | 🔴 按测试清单逐项验收功能，记录 Bug 和体验问题 |
| D9 | 🟢 config.properties 全部 7 项编写完成（含 face.lost.timeout）；setting 面板 UI 待实现 | 🟢 5 帧滑动平均 EAR 平滑滤波已实现（earHistory 队列）；🔴 **齿轮设置面板实现**（齿轮按钮→设置对话框，运行时调参）；🔴 **后台运行**（系统托盘最小化，后台持续监测） | 🔴 设计设置面板的布局方案，输出给樊实现 |
| D10 | 🟢 配置热加载（AppConfig.reload）；🟡 异常状态提示（无人脸时右侧面板显示"暂无检测到人脸"） | 🟢 无人脸场景已处理（右侧面板显示"暂无检测到人脸"，疲劳指数渐进衰减，人脸丢失超时重置） | 🔴 编写操作说明文档（图文版） |
| D11 | 🟢 打包为可执行 fat jar（mvn package shade:shade），shade plugin 签名文件排除 + ServicesResourceTransformer 配置，验证通过。⚠️ 实际构建产物为 `fatigue-detection-camera-1.0-SNAPSHOT.jar`，手册中名称 `fatigue-monitor-1.0.jar` 需同步修正 | 🟢 修复原生库加载问题（签名文件排除），fat jar 在 Windows 上启动成功，ONNX Runtime 模型加载正常 | 🔴 制作答辩 PPT 初稿 |
| D12 | 🔴 端到端测试：不同光照、不同人脸、不同角度 | 🔴 根据测试结果微调阈值和滑窗参数 | 🔴 录制演示视频（启动→监测→闭眼→预警→恢复正常） |
| D13 | 🟢 README.md 已编写（环境要求、运行方式、参数说明） | 🔴 准备离线演示方案：若摄像头不可用，使用预录视频文件 | 🔴 剪辑演示视频，加字幕和分镜标注 |
| D14 | 🔴 **阶段审查**：完整功能 + 稳定性测试，确认可以答辩 | 🔴 最终 Bug 修复 | 🔴 PPT 终稿，排练演讲 |

---

## 第三阶段：答辩准备（第 15–20 天）

| 天数 | designer 樊 | coder 李 | ppter 沈 |
|------|-------------|----------|----------|
| D15 | 🔴 预演答辩：模拟评委提问，准备应答话术 | 🔴 准备演示环境（测试摄像头、光照条件） | 🔴 排练演讲，控制时间 8 分钟内 |
| D16 | 🔴 整理答辩话术：重点讲疲劳检测原理、EAR 算法、阈值确定依据 | 🔴 关键代码加注释，确保可读性 | 🔴 制作最终版 PPT |
| D17 | 🔴 准备 Q&A 应答材料（ONNX Runtime 原理、JavaFX 线程模型、性能优化） | 🔴 最终回归测试 | 🔴 录制备用演示视频 |
| D18 | 🔴 打印纸质材料 | 🔴 检查打包产物完整性 | 🔴 打印用户手册 |
| D19 | 🔴 设备检查，备用方案确认 | 🔴 准备两台电脑（主力 + 备用） | 🔴 确认 PPT、视频、文档齐全 |
| D20 | 🔴 **终验答辩** | 🔴 现场演示 + 回答技术问题 | 🔴 配合操作 PPT |

---

## 当前阻塞项

| 优先级 | 任务 | 负责人 | 说明 |
|--------|------|--------|------|
| P1 | 报警音效文件放置 | 全员 | 下载 alarm.wav 放入 src/main/resources/audio/，取消 MainController.java 中报警音效加载的注释 |
| P1 | 齿轮设置面板实现 | coder 李 | 工具栏齿轮按钮打开设置面板，支持运行时修改 EAR 阈值、滑窗大小、疲劳阈值等参数，读取/写入 config.properties |
| P2 | 后台运行（系统托盘最小化） | coder 李 | 最小化时缩至系统托盘继续监测，托盘菜单支持恢复窗口/退出，JavaFX Stage 配合 AWT SystemTray 实现 |
| P2 | 用户手册与实际项目对齐 | 樊 | 手册中 jar 包名 `fatigue-monitor-1.0.jar` 改为实际 `fatigue-detection-camera-1.0-SNAPSHOT.jar`；手册中 models/ 目录补充 haarcascade_frontalface_default.xml 说明；FAQ 添加 face_mesh.onnx 模型下载地址 |
| ~~P1~~ | ~~处理边界情况~~ | ~~李~~ | ✅ 已解决：亮度检测、人脸丢失追踪与超时重置、摄像头自动重启 |
