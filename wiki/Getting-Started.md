# 快速开始

## 环境要求

| 依赖 | 版本要求 | 说明 |
|------|----------|------|
| JDK | 17 (LTS) | 推荐 Adoptium Temurin 17 |
| Maven | 3.8+（可选） | 项目已内置 Wrapper |
| 操作系统 | Windows 10/11（主要测试） | 理论支持 Linux / macOS |
| 摄像头 | USB / 内置 | 或使用离线演示模式 |
| 内存 | ≥ 4 GB | ONNX Runtime 推理较占 CPU |
| 数据库（可选） | PostgreSQL 16 | 不安装时自动降级为 H2 |

## 下载模型文件

从 `models/README.md` 获取下载地址，将以下文件放入 `models/` 目录：

| 文件 | 说明 | 大小 |
|------|------|------|
| `face_mesh.onnx` | MediaPipe Face Mesh（478 关键点） | ~5MB |
| `arcface.onnx` | ArcFace 人脸识别（512 维 embedding） | ~130MB |
| `haarcascade_frontalface_default.xml` | Haar 级联（多人脸检测） | ~100KB |

> 缺模型时应用仍可启动，但检测功能受限。

## 构建与运行

项目内置 Maven Wrapper，无需单独安装 Maven：

```bash
# 编译打包
./mvnw clean package        # Linux/Mac
mvnw.cmd clean package      # Windows

# 运行
./mvnw javafx:run           # Linux/Mac
mvnw.cmd javafx:run         # Windows

# 运行测试（254+ 用例）
./mvnw test
```

## 离线演示模式

无摄像头时可使用视频文件演示：

1. 启动应用后点击右上角齿轮按钮
2. 在「演示」分类中选择视频源
3. 浏览选择本地视频文件
4. 可选开启循环播放

也支持将视频文件直接拖放到窗口快速切换。

## 数据库配置（可选）

### PostgreSQL

```bash
# Docker 快速启动
docker run -d --name fatigue-postgres \
  -e POSTGRES_DB=fatigue \
  -e POSTGRES_USER=fatigue_app \
  -e POSTGRES_PASSWORD=changeme \
  -p 5432:5432 \
  postgres:16
```

### H2 降级

不安装 PostgreSQL 时，系统自动降级为 H2 内存数据库（`MODE=PostgreSQL`），数据不持久化。
