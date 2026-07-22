# 人物疲劳监测摄像头

> Fatigue Detection Camera — 基于 Java 17 + JavaFX 的桌面端实时疲劳监测系统

南昌航空大学 · 软件工程2025级暑期实训项目

---

## 简介

通过摄像头实时检测人脸，多维度分析疲劳状态（EAR 闭眼检测、MAR 哈欠检测、头部姿态估计、虹膜视线追踪），判断疲劳程度并在界面中发出预警。面向驾驶、办公、课堂等场景，支持多人脸同时检测与人脸识别注册。

**核心指标**：640×480 / 15fps · 254+ 测试全部通过 · 65+ Java 源文件

## 功能概览

| 功能 | 说明 |
|------|------|
| 摄像头实时画面 | JavaFX 嵌入摄像头画面，≥ 15fps |
| 人脸关键点检测 | ONNX Runtime + MediaPipe Face Mesh，478 关键点 |
| EAR 闭眼检测 | 眼纵横比，低于阈值持续若干帧判定闭眼 |
| MAR 哈欠检测 | 嘴部纵横比，阈值 0.40 持续 15 帧触发 |
| 头部姿态估计 | yaw/pitch/roll，基于 6 点比值法 |
| 虹膜视线追踪 | MediaPipe 虹膜关键点，gazeX/gazeY ∈ [-1,1] |
| 多维度疲劳指数 | EAR + MAR + 姿态 + 虹膜加权计算 |
| 多人脸检测 | Haar 级联 + ONNX 逐脸推理 |
| 人脸识别 | ArcFace 512 维 embedding，余弦相似度 |
| 10 套主题切换 | 薰衣草暖阳、深海静谧、森林清新等 |
| 数据持久化 | PostgreSQL + H2 降级 |
| AI 智能体顾问 | OpenAI 兼容 API，异步调用 |
| OCP 可扩展架构 | Handler 链、工厂模式、接口抽象 |

## 快速导航

- [[快速开始]] — 安装环境、下载模型、构建运行
- [[系统架构]] — 分层架构、包结构、核心流水线
- [[功能详解]] — 22 项核心功能详细说明
- [[核心算法]] — EAR / MAR / 头部姿态 / 虹膜 / 疲劳指数
- [[配置参数]] — config.json 完整参数说明
- [[开发指南]] — 贡献流程、编码规范、分支策略
- [[常见问题]] — 已知问题、FAQ
- [[更新日志]] — 版本变更记录

## 技术栈

| 类别 | 技术 | 版本 |
|------|------|------|
| 开发语言 | Java | 17 (LTS) |
| GUI 框架 | JavaFX | 17.0.6 |
| 计算机视觉 | JavaCV (OpenCV) | 1.5.10 |
| 模型推理 | ONNX Runtime | 1.17.0 |
| 构建工具 | Maven | 3.8+ |
| 日志框架 | SLF4J + Logback | 2.0.13 / 1.5.6 |
| 数据库 | PostgreSQL + H2 | 42.7.3 / 2.2.224 |
| 单元测试 | JUnit 5 + Mockito | 5.10.2 / 5.11.0 |
| 代码质量 | SpotBugs + PMD + Spotless | 4.8.5 / 3.23 / 2.43 |

## 项目文档

| 文档 | 说明 |
|------|------|
| [README](https://gitee.com/your-org/opencv_project/blob/main/README.md) | 项目说明 |
| [技术规范](https://gitee.com/your-org/opencv_project/blob/main/docs/spec.md) | 架构、算法、配置规范 |
| [迭代计划](https://gitee.com/your-org/opencv_project/blob/main/docs/PLAN.md) | 开发排期、团队分工、贡献指南 |
| [任务清单](https://gitee.com/your-org/opencv_project/blob/main/docs/task.md) | 任务进度追踪 |
| [变更日志](https://gitee.com/your-org/opencv_project/blob/main/docs/CHANGELOG.md) | 团队协作日志 |
| [用户手册](https://gitee.com/your-org/opencv_project/blob/main/docs/用户手册_疲劳监测系统.md) | 操作指南 |
