# 开发指南

## 开发环境

- JDK 17（推荐 Adoptium Temurin）
- IDE：IntelliJ IDEA（推荐）或 Eclipse
- Maven 3.8+（或使用内置 Wrapper）

## 开发工作流

1. 从 `develop` 分支切出特性 / 修复分支
2. 编码并补充必要的 Javadoc 与单元测试
3. 本地验证：`mvn clean compile` 与 `mvn test` 均通过
4. 若修改了接口、配置项或 UI，同步更新相关文档
5. 在 `CHANGELOG.md` 顶部追加一条变更记录
6. 提交（遵循提交信息规范）并发起 Pull Request 到 `develop`
7. 至少一名其他成员 Code Review 通过后合并

## 编码规范

| 项目 | 规范 |
|------|------|
| 语言版本 | Java 17，避免更高语法特性 |
| 源码编码 | UTF-8 |
| 包结构 | `com.fatigue.{controller, service, model, config, db, util, exception}` |
| 日志 | SLF4J + Logback，禁止 `System.out.println` |
| 类命名 | `PascalCase` |
| 方法/变量 | `camelCase` |
| 常量 | `UPPER_SNAKE_CASE` |
| 缩进 | 4 空格 |
| 行宽 | 120 字符 |
| 资源管理 | JavaCV / ONNX 原生对象必须 `close()` / `release()` |
| 线程模型 | 摄像头采集独立线程，UI 更新用 `Platform.runLater()` |
| 格式化 | Spotless 自动格式化（`mvn spotless:apply`） |

## 分支策略

| 分支 | 用途 |
|------|------|
| `main` | 稳定可发布版本，仅通过 PR 从 `develop` 合并 |
| `develop` | 集成开发分支 |
| `feature/xxx` | 新功能，从 `develop` 切出 |
| `fix/xxx` | Bug 修复，从 `develop` 切出 |
| `docs/xxx` | 文档更新 |

## 提交信息规范

```
<type>(<scope>): <subject>
```

| type | 含义 |
|------|------|
| `feat` | 新功能 |
| `fix` | Bug 修复 |
| `docs` | 文档变更 |
| `refactor` | 重构 |
| `test` | 测试 |
| `style` | 代码格式 |
| `chore` | 构建 / 依赖 / 杂项 |

示例：
```
feat(service): 新增多人脸 detectAll 推理
fix(detector): 修复 RectVector 原生指针悬挂
docs(readme): 补充安装步骤
```

## 代码质量工具

| 工具 | 命令 | 说明 |
|------|------|------|
| SpotBugs | `mvn spotbugs:check` | 字节码静态分析 |
| PMD | `mvn pmd:check` | 源码级静态分析 |
| Spotless | `mvn spotless:apply` | 代码格式化 |
| 编译 | `mvn clean compile` | 编译检查 |
| 测试 | `mvn test` | 运行全部测试 |

配置文件：
- `config/pmd/pmd-ruleset.xml` — PMD 规则集
- `config/spotless/eclipse-java-formatter.xml` — 格式化配置

## 运行测试

```bash
# 运行全部测试（254+ 用例）
./mvnw test

# 运行单个测试类
./mvnw test -Dtest=EarCalculatorTest

# 运行单个测试方法
./mvnw test -Dtest=EarCalculatorTest#testCalculateEar
```

## 构建 Fat Jar

```bash
./mvnw clean package
# 产物：target/fatigue-detection-camera-1.0-SNAPSHOT.jar
```

Shade plugin 已配置：
- 排除签名文件（META-INF/*.SF/DSA/RSA）
- 排除非 Windows 平台原生库（仅保留 windows-x86_64）
- 排除 module-info.class
- 合并 META-INF/services/ SPI 配置

## 模块说明

| 模块 | 包 | 关键类 | 职责 |
|------|-----|--------|------|
| 控制器 | `controller` | MainController, VideoRenderer | UI 交互、视频渲染、事件分发 |
| 服务 | `service` | EarCalculator, FatigueJudge | 核心业务逻辑 |
| 流水线 | `service.pipeline` | DetectionPipeline | 检测流程编排 |
| 告警 | `service.alarm` | AlarmService, SoundAlarmHandler | 告警分发 |
| 生命周期 | `service.lifecycle` | ServiceRegistry | 服务启停管理 |
| 检测模型 | `service.detection` | MediaPipeFaceMeshModel | 人脸检测实现 |
| AI 智能体 | `service.agent` | AgentClient, OpenAiProviderFactory | 云端智能体 |
| 审计 | `service.audit` | AuditLogger | 操作审计 |
| 数据模型 | `model` | FaceLandmarks, FatigueState | 数据结构 |
| 数据库 | `db` | DatabaseManager, FaceDataRepository | 数据持久化 |
| 配置 | `config` | AppConfig, ThemeManager | 配置管理 |
| 异常 | `exception` | ErrorCode, BusinessException | 异常体系 |
| 工具 | `util` | FrameConverter, LandmarkValidator | 通用工具 |
