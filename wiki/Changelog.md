# 更新日志

> 完整变更记录见 [CHANGELOG.md](https://gitee.com/your-org/opencv_project/blob/main/docs/CHANGELOG.md)

## v2.0（2026-07-21）

### 新增

- MAR 哈欠检测（MouthFeatureCalculator）
- 头部姿态估计（HeadPoseEstimator）— 比值法 yaw/pitch/roll
- 虹膜视线追踪（IrisTracker）— gazeX/gazeY
- 辅助信号增强眼眶绘制（yaw/眉距/俯仰感知回退）
- FatigueJudge 哈欠集成（+15 点 / 5 秒衰减）
- 审计日志系统（AuditLogger，15+ 种事件）
- 全局异常处理（ErrorCode + BusinessException）
- SLF4J + Logback 日志框架
- OCP 可扩展架构重构（12 个新文件）
- 代码质量工具（SpotBugs + PMD + Spotless）

### 修复

- 多脸 pitch 互相污染
- 亮度滑块配置污染
- 帧间 pitchRatio 抖动误判
- 个人档案 UI 修复（ProfilePanel + SessionDetailDialog）

### 文档

- 全部 14 个文档同步至 v2
- 答辩话术定版，Q&A 预案扩充

---

## v1.1（2026-07-19）

### 新增

- 日志系统改造（SLF4J + Logback 替换所有 System.out）
- 全局异常处理（ErrorCode 18 个错误码 + try-finally 帧释放）
- 端到端回归测试（38 项，74% 通过率）
- 测试覆盖率提升（100+ 新测试）
- 代码质量工具接入（SpotBugs + PMD + Spotless）
- UI 主题切换（10 套配色方案）
- 赛博霓虹 Bug 修复

---

## v1.0（2026-07-17）

### 新增

- OCP 开闭原则重构（消除 God Class）
- 核心单元测试补充（100 tests）
- 人脸识别（ArcFace ONNX + PersonRegistry）
- 数据库存储（PostgreSQL + H2 降级）
- 云端智能体（AgentClient + OpenAI 兼容）
- 遮挡提示优化（OcclusionHint + 5 帧防抖）
- 离线演示模式（FrameSource + VideoFileService）
- 个人档案名称显示在监测卡片
- D6 眼部位置校验重新启用
- Fat Jar 排除移动端平台

---

## v1.0-beta（2026-07-14）

### 修复

- 眼部关键点误跳（仰视/俯视）
- 半手遮脸置信度过滤
- 自动曝光默认启用
- 遮挡提示优化
- 离线演示模式

---

## v1.0-alpha（2026-07-11）

### 初始发布

- 摄像头实时画面采集（640×480，15fps）
- ONNX Runtime 人脸检测（478 关键点）
- EAR 疲劳算法 + 滑窗疲劳判定
- 多人脸监测卡片
- 颜色三级预警（薄荷→浅琥珀→珊瑚粉）
- 齿轮设置面板
- 系统托盘后台运行
- 暖色调薰衣草主题
- Fat Jar 一键启动
