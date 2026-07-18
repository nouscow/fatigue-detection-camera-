# 工业级改造建议

> 本文档针对当前项目（人物疲劳监测摄像头）提出系统性的工业化改造方案，目标是使其具备生产环境部署能力。

---

## 一、日志系统

### 现状
项目全部使用 `System.out.println` / `System.err.println` 输出日志，无法按级别过滤、无法持久化、无法远程查看。

### 改造方案

**引入 SLF4J + Logback**，替换所有 `System.out.println`。

1. 在 `pom.xml` 添加依赖：

```xml
<dependency>
    <groupId>ch.qos.logback</groupId>
    <artifactId>logback-classic</artifactId>
    <version>1.5.6</version>
</dependency>
```

2. 在 `src/main/resources/` 下创建 `logback.xml`：

```xml
<?xml version="1.0" encoding="UTF-8"?>
<configuration>
    <appender name="STDOUT" class="ch.qos.logback.core.ConsoleAppender">
        <encoder>
            <pattern>%d{HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n</pattern>
        </encoder>
    </appender>

    <appender name="FILE" class="ch.qos.logback.core.rolling.RollingFileAppender">
        <file>logs/fatigue.log</file>
        <rollingPolicy class="ch.qos.logback.core.rolling.TimeBasedRollingPolicy">
            <fileNamePattern>logs/fatigue.%d{yyyy-MM-dd}.log</fileNamePattern>
            <maxHistory>30</maxHistory>
            <totalSizeCap>100MB</totalSizeCap>
        </rollingPolicy>
        <encoder>
            <pattern>%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n</pattern>
        </encoder>
    </appender>

    <root level="INFO">
        <appender-ref ref="STDOUT" />
        <appender-ref ref="FILE" />
    </root>
</configuration>
```

3. 改造所有类，将 `System.out.println("[XxxService] ...")` 替换为：

```java
// 之前
System.out.println("[FaceDetectorService] 模型初始化完成 ✓");
System.err.println("[FaceDetectorService] 模型加载失败");

// 之后
private static final Logger log = LoggerFactory.getLogger(FaceDetectorService.class);
log.info("模型初始化完成");
log.error("模型加载失败", e);
```

### 涉及文件（共 20+ 个）
- `App.java`, `Launcher.java`
- `controller/MainController.java`, `SettingsDialog.java`, `SystemTrayManager.java`
- `service/FaceDetectorService.java`, `CameraService.java`, `FatigueJudge.java` 等
- `config/AppConfig.java`, `ThemeManager.java`
- `db/DatabaseManager.java`, `FaceDataRepository.java`, `AppConfigRepository.java`
- `util/ModelFileManager.java`

---

## 二、全局异常处理

### 现状
每个方法各自 try-catch，异常处理逻辑重复，错误信息格式不统一。

### 改造方案

1. 定义统一错误码枚举：

```java
package com.fatigue.exception;

public enum ErrorCode {
    CAMERA_NOT_FOUND("CAM_001", "摄像头未找到"),
    CAMERA_OPEN_FAILED("CAM_002", "摄像头打开失败"),
    MODEL_LOAD_FAILED("MOD_001", "模型加载失败"),
    MODEL_NOT_FOUND("MOD_002", "模型文件不存在"),
    DB_CONNECTION_FAILED("DB_001", "数据库连接失败"),
    DB_QUERY_FAILED("DB_002", "数据库查询失败"),
    CONFIG_READ_FAILED("CFG_001", "配置读取失败"),
    FACE_DETECTION_FAILED("FACE_001", "人脸检测失败"),
    EAR_CALCULATION_FAILED("EAR_001", "EAR计算失败");

    private final String code;
    private final String message;
    // constructor, getters...
}
```

2. 定义业务异常基类：

```java
package com.fatigue.exception;

public class BusinessException extends RuntimeException {
    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, Throwable cause) {
        super(errorCode.getMessage(), cause);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() { return errorCode; }
}
```

3. 在关键入口（`DetectionPipeline.processFrame()`、`MainController`）统一捕获：

```java
try {
    // 业务逻辑
} catch (BusinessException e) {
    log.warn("[{}] {} (code={})", context, e.getMessage(), e.getErrorCode().getCode());
} catch (Exception e) {
    log.error("[{}] 未知异常", context, e);
}
```

---

## 三、测试体系

### 现状
仅有 5 个测试文件：`EarCalculatorTest`、`FatigueJudgeTest`、`DetectionPipelineTest`、`LandmarkValidatorTest`、`D6EyeLockingTest`。缺少 Service 层、Repository 层、集成测试。

### 改造方案

**目标覆盖率：核心业务逻辑 > 80%**

#### 3.1 补充单元测试

| 测试类 | 覆盖目标 | 优先级 |
|--------|----------|--------|
| `FaceDetectorServiceTest` | detect/detectAll 各场景 | P0 |
| `FaceRecognitionServiceTest` | 识别/注册/匹配 | P0 |
| `PersonRegistryTest` | 注册/查询/冲突处理 | P1 |
| `AppConfigTest` | 加载/热加载/默认值/异常配置 | P1 |
| `DatabaseManagerTest` | 初始化/降级/连接池 | P1 |
| `FaceDataRepositoryTest` | CRUD + 批量写入 | P1 |
| `FrameConverterTest` | Frame→Image 转换正确性 | P2 |
| `AutoExposureServiceTest` | 曝光调节逻辑 | P2 |

#### 3.2 补充集成测试

```java
package com.fatigue.integration;

@DisplayName("端到端检测流水线集成测试")
class DetectionPipelineIntegrationTest {

    @Test
    @DisplayName("真实视频帧 → 完整流水线 → 疲劳判定")
    void fullPipeline_withRealFrame_shouldProduceResult() {
        // 使用预录视频帧，验证从 FaceDetector → EarCalculator → FatigueJudge 全链路
    }

    @Test
    @DisplayName("数据库降级：PostgreSQL不可用时自动切换H2")
    void databaseFallback_shouldWork() {
        // Mock PostgreSQL 连接失败，验证 H2 降级
    }
}
```

#### 3.3 测试工具

- 引入 **Testcontainers**（可选），用于集成测试中启动真实 PostgreSQL：

```xml
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>1.19.7</version>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>postgresql</artifactId>
    <version>1.19.7</version>
    <scope>test</scope>
</dependency>
```

---

## 四、监控与健康检查

### 现状
程序运行状态完全黑盒，无法知道当前帧率、人脸检测成功率、疲劳判定分布。

### 改造方案

#### 4.1 引入 Micrometer 指标采集

```xml
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-core</artifactId>
    <version>1.13.1</version>
</dependency>
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-registry-prometheus</artifactId>
    <version>1.13.1</version>
</dependency>
```

#### 4.2 在核心组件中埋点

```java
package com.fatigue.monitor;

import io.micrometer.core.instrument.*;

public class Metrics {
    private static final MeterRegistry registry = Metrics.globalRegistry;

    // 帧率
    public static final Counter frameCount = Counter.builder("fatigue.frame.total")
        .description("处理的总帧数")
        .register(registry);

    // 人脸检测
    public static final Counter faceDetected = Counter.builder("fatigue.face.detected")
        .description("检测到人脸的帧数")
        .register(registry);

    public static final Counter faceLost = Counter.builder("fatigue.face.lost")
        .description("人脸丢失次数")
        .register(registry);

    // 疲劳状态分布
    public static final Counter fatigueNormal = Counter.builder("fatigue.state.normal")
        .register(registry);
    public static final Counter fatigueYellow = Counter.builder("fatigue.state.yellow")
        .register(registry);
    public static final Counter fatigueRed = Counter.builder("fatigue.state.red")
        .register(registry);

    // EAR 值分布
    public static final DistributionSummary earDistribution = DistributionSummary
        .builder("fatigue.ear.value")
        .publishPercentiles(0.5, 0.95, 0.99)
        .register(registry);

    // 检测耗时
    public static final Timer detectionTimer = Timer.builder("fatigue.detection.duration")
        .publishPercentiles(0.5, 0.95)
        .register(registry);
}
```

#### 4.3 在 DetectionPipeline 中使用

```java
public PipelineResult processFrame(Frame frame) {
    long start = System.nanoTime();
    try {
        // ... 现有逻辑
        Metrics.frameCount.increment();
        if (!result.isNoFace()) Metrics.faceDetected.increment();
        Metrics.earDistribution.record(result.getAverageEar());
        return result;
    } finally {
        Metrics.detectionTimer.record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
    }
}
```

#### 4.4 暴露指标端点（可选，用于远程监控）

```java
// 如果需要远程查看指标，启动一个轻量 HTTP 服务
public class MetricsServer {
    private final HttpServer server;

    public MetricsServer(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/metrics", exchange -> {
            String metrics = new PrometheusComparator().getPrometheusResults();
            exchange.sendResponseHeaders(200, metrics.length());
            exchange.getResponseBody().write(metrics.getBytes());
            exchange.getResponseBody().close();
        });
        server.setExecutor(null);
    }

    public void start() { server.start(); }
}
```

---

## 五、配置管理增强

### 现状
配置存储在本地 `config.json`，不支持环境隔离，密码明文存储。

### 改造方案

#### 5.1 环境隔离

```
config/
  config-dev.json      # 开发环境（H2数据库，本地摄像头）
  config-staging.json  # 测试环境（PostgreSQL测试库）
  config-prod.json     # 生产环境（PostgreSQL生产库）
```

启动时通过环境变量选择：

```java
String profile = System.getProperty("app.profile", "dev");
String configFile = "config/config-" + profile + ".json";
```

#### 5.2 敏感信息加密

当前 `secrets.properties` 明文存储密码。改造方案：

```java
package com.fatigue.config;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

public class SecretEncryptor {
    private static final String ALGORITHM = "AES";
    private static final String KEY = "从环境变量或密钥管理服务获取";

    public static String encrypt(String plainText) {
        // AES 加密后 Base64 编码
    }

    public static String decrypt(String cipherText) {
        // Base64 解码后 AES 解密
    }
}
```

在 `AppConfig` 中读取密码时自动解密：

```java
public String getDatabasePassword() {
    String raw = getString("database", "password", "");
    return SecretEncryptor.decrypt(raw); // 如果是加密的则解密，否则原样返回
}
```

#### 5.3 配置校验

在 `AppConfig.load()` 后增加校验：

```java
public void validate() {
    if (getCameraIndex() < 0) throw new ConfigException("camera.index 不能为负数");
    if (getEarThreshold() <= 0 || getEarThreshold() >= 1)
        throw new ConfigException("ear.threshold 必须在 0~1 之间");
    if (getWindowSize() <= 0) throw new ConfigException("window.size 必须大于 0");
    if (getFatigueYellow() >= getFatigueRed())
        throw new ConfigException("fatigue.yellow 必须小于 fatigue.red");
    // ... 更多校验
}
```

---

## 六、安全加固

### 现状
- 无用户认证，任何人可操作
- 数据库密码明文
- API 端点无鉴权

### 改造方案（按优先级排序）

#### 6.1 输入校验（P0 — 立即做）

所有外部输入必须校验：

```java
// ModelFileManager — 已有路径穿越防护 ✓（当前已实现）

// AppConfig — 需要增加数值范围校验
public void setEarThreshold(double threshold) {
    if (threshold <= 0.0 || threshold >= 1.0) {
        throw new IllegalArgumentException("EAR 阈值必须在 0~1 之间");
    }
    // ...
}

// FaceDataRepository — 使用 PreparedStatement 已防 SQL 注入 ✓（当前已实现）
```

#### 6.2 本地用户认证（P1）

桌面应用可增加启动密码/Windows 生物识别：

```java
package com.fatigue.security;

public class LocalAuth {
    /**
     * 验证 Windows 登录密码（通过 JNA 调用 Windows API）
     */
    public static boolean authenticate(String username, String password) {
        // 调用 Windows LSA 验证
    }

    /**
     * 检查是否配置了启动密码
     */
    public static boolean isAuthRequired() {
        return AppConfig.getInstance().isAuthEnabled();
    }
}
```

#### 6.3 数据加密存储（P2）

人脸特征向量（`float[] embedding`）应加密后存库：

```java
public class EmbeddingEncryptor {
    private static final Key SECRET_KEY = loadKeyFromKeyStore();

    public static byte[] encrypt(float[] embedding) {
        // 序列化 float[] → byte[] → AES 加密
    }

    public static float[] decrypt(byte[] encrypted) {
        // AES 解密 → byte[] → 反序列化 float[]
    }
}
```

---

## 七、CI/CD 流水线

### 现状
手动 `mvnw clean package`，无自动化构建和部署。

### 改造方案

#### 7.1 GitHub Actions（推荐）

创建 `.github/workflows/ci.yml`：

```yaml
name: CI

on:
  push:
    branches: [ main, develop ]
  pull_request:
    branches: [ main ]

jobs:
  build:
    runs-on: windows-latest

    steps:
    - uses: actions/checkout@v4

    - name: Set up JDK 17
      uses: actions/setup-java@v4
      with:
        java-version: '17'
        distribution: 'temurin'

    - name: Cache Maven packages
      uses: actions/cache@v4
      with:
        path: ~/.m2/repository
        key: ${{ runner.os }}-maven-${{ hashFiles('**/pom.xml') }}

    - name: Compile
      run: mvnw.cmd compile

    - name: Test
      run: mvnw.cmd test

    - name: Package
      run: mvnw.cmd package -DskipTests

    - name: Upload artifact
      uses: actions/upload-artifact@v4
      with:
        name: fatigue-detection
        path: target/fatigue-detection-camera-*.jar
```

#### 7.2 发布流水线

```yaml
  release:
    needs: build
    runs-on: windows-latest
    if: startsWith(github.ref, 'refs/tags/v')

    steps:
    - uses: actions/download-artifact@v4

    - name: Create Release
      uses: softprops/action-gh-release@v2
      with:
        files: fatigue-detection/*.jar
```

---

## 八、API 文档化

### 现状
接口说明散落在 README 和 Javadoc 中，无统一 API 文档。

### 改造方案

由于是桌面应用而非 Web 服务，**不需要 Swagger**。但应该：

#### 8.1 完善 Javadoc

所有 `public` 类和方法必须有 Javadoc：

```java
/**
 * 检测帧中的所有人脸并提取关键点。
 *
 * <p>处理流程：</p>
 * <ol>
 *   <li>Frame → Mat 转换</li>
 *   <li>Haar 级联定位人脸区域</li>
 *   <li>ONNX 推理提取 478 关键点</li>
 *   <li>时序平滑 + NMS 去重</li>
 * </ol>
 *
 * @param frame 摄像头原始帧（BGR 格式）
 * @return 所有检测到的人脸关键点列表，未检测到时返回空列表
 * @throws IllegalStateException 如果模型未初始化
 * @since 1.0
 */
public List<FaceLandmarks> detectAll(Frame frame) { ... }
```

#### 8.2 生成 API 文档

使用 **Javadoc** 工具生成：

```bash
mvnw javadoc:javadoc
```

或使用 **Doclet** 生成更美观的 HTML 文档。

---

## 九、性能优化

### 现状
- ONNX 推理无 GPU 加速
- FrameConverter 每帧分配 ByteBuffer
- 人脸识别每帧都执行

### 改造方案

#### 9.1 ONNX Runtime GPU 加速

```xml
<dependency>
    <groupId>com.microsoft.onnxruntime</groupId>
    <artifactId>onnxruntime_gpu</artifactId>
    <version>1.17.0</version>
</dependency>
```

检测是否有 GPU：

```java
public static boolean isGpuAvailable() {
    try (OrtEnvironment env = OrtEnvironment.getEnvironment()) {
        String[] providers = env.getAvailableProviders();
        return Arrays.asList(providers).contains("CUDAExecutionProvider");
    }
}
```

#### 9.2 帧处理优化

```java
// 当前：每帧创建新 ByteBuffer
private ByteBuffer buffer = ByteBuffer.allocate(width * height * 4);

// 优化：复用 buffer
private final ByteBuffer buffer = ByteBuffer.allocateDirect(640 * 480 * 4);

// 在 FrameConverter 中重用
public Image convert(Frame frame) {
    buffer.clear();
    // ... 写入 buffer
    buffer.flip();
    return new WritableImage(pixelFormat, width, height, buffer, pixelReader);
}
```

#### 9.3 人脸识别降频（当前已实现 ✓）

`DetectionPipeline` 中 `FACE_RECOGNITION_INTERVAL = 10`，每 10 帧执行一次识别，合理。

---

## 十、日志与审计

### 现状
无操作日志，无法追溯谁在什么时候做了什么。

### 改造方案

#### 10.1 操作审计日志

```java
package com.fatigue.audit;

public class AuditLogger {
    private static final Logger auditLog = LoggerFactory.getLogger("AUDIT");

    public static void logAction(String user, String action, String detail) {
        auditLog.info("USER={} ACTION={} DETAIL={} TIME={}",
            user, action, detail, LocalDateTime.now());
    }
}

// 使用
AuditLogger.logAction("admin", "CONFIG_CHANGE", "ear.threshold: 0.2 → 0.18");
AuditLogger.logAction("admin", "SESSION_START", "camera index=0");
AuditLogger.logAction("admin", "FACE_REGISTER", "person=张三");
```

#### 10.2 日志文件归档

在 `logback.xml` 中配置日志轮转（已在第四节配置），保留 30 天，总大小不超过 100MB。

---

## 十一、错误恢复与韧性

### 现状
摄像头断开、模型崩溃等异常场景缺少自动恢复机制。

### 改造方案

#### 11.1 摄像头自动重连

```java
// CameraService.java 中增加重连逻辑
private static final int MAX_RETRY = 3;
private static final long RETRY_DELAY_MS = 2000;

public void start() throws Exception {
    int retryCount = 0;
    while (retryCount < MAX_RETRY) {
        try {
            grabber = new OpenFrameGrabber(cameraIndex);
            grabber.start();
            return; // 成功
        } catch (Exception e) {
            retryCount++;
            log.warn("摄像头启动失败，重试 {}/{}", retryCount, MAX_RETRY);
            Thread.sleep(RETRY_DELAY_MS);
        }
    }
    throw new BusinessException(ErrorCode.CAMERA_OPEN_FAILED);
}
```

#### 11.2 ONNX 模型异常恢复

```java
// FaceDetectorService 中增加模型健康检查
private boolean isModelHealthy() {
    try {
        // 用一个简单的测试输入验证模型
        float[] testInput = new float[1 * 256 * 256 * 3];
        session.run(inputTensor);
        return true;
    } catch (Exception e) {
        log.error("模型健康检查失败", e);
        return false;
    }
}

// 定期检查，失败时重新加载
private void periodicHealthCheck() {
    if (!isModelHealthy()) {
        log.warn("模型异常，尝试重新加载...");
        init(); // 重新初始化
    }
}
```

---

## 十二、代码质量工具

### 改造方案

#### 12.1 静态分析 — SpotBugs + PMD

```xml
<!-- pom.xml -->
<plugin>
    <groupId>com.github.spotbugs</groupId>
    <artifactId>spotbugs-maven-plugin</artifactId>
    <version>4.8.3.1</version>
    <executions>
        <execution>
            <goals><goal>check</goal></goals>
        </execution>
    </executions>
</plugin>

<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-pmd-plugin</artifactId>
    <version>3.21.2</version>
    <executions>
        <execution>
            <goals><goal>check</goal></goals>
        </execution>
    </executions>
</plugin>
```

#### 12.2 代码格式化 — Spotless

```xml
<plugin>
    <groupId>com.diffplug.spotless</groupId>
    <artifactId>spotless-maven-plugin</artifactId>
    <version>2.43.0</version>
    <configuration>
        <java>
            <googleJavaFormat>
                <version>1.22.0</version>
            </googleJavaFormat>
        </java>
    </configuration>
</plugin>
```

执行格式化：

```bash
mvnw spotless:apply
```

---

## 十三、改造优先级路线图

| 阶段 | 内容 | 预计工时 | 依赖 |
|------|------|----------|------|
| **Phase 1** | 日志系统（SLF4J + Logback） | 2-3 天 | 无 |
| **Phase 1** | 全局异常处理 + 错误码 | 1-2 天 | 无 |
| **Phase 1** | 输入校验加固 | 1 天 | 无 |
| **Phase 2** | 测试覆盖率提升（核心 Service） | 3-5 天 | Phase 1 |
| **Phase 2** | CI/CD 流水线（GitHub Actions） | 1-2 天 | 无 |
| **Phase 2** | 代码质量工具（SpotBugs + Spotless） | 1 天 | 无 |
| **Phase 3** | 监控指标（Micrometer） | 2-3 天 | Phase 1 |
| **Phase 3** | 配置管理增强（环境隔离 + 加密） | 2-3 天 | 无 |
| **Phase 3** | 安全加固（认证 + 加密存储） | 3-5 天 | 无 |
| **Phase 4** | 性能优化（GPU + 帧处理） | 2-3 天 | Phase 3 |
| **Phase 4** | 错误恢复（自动重连 + 模型健康检查） | 2 天 | Phase 1 |
| **Phase 4** | 审计日志 | 1 天 | Phase 1 |

**总计：约 20-30 人天**（3 人团队约 2 周）

---

## 十四、改造前后对比

| 维度 | 改造前 | 改造后 |
|------|--------|--------|
| 日志 | `System.out.println` | SLF4J + Logback，按级别过滤，自动归档 |
| 测试 | 5 个测试文件 | 15+ 测试文件，覆盖率 > 80% |
| 监控 | 黑盒运行 | Micrometer 指标，帧率/检测率/EAR 分布实时可见 |
| 配置 | 单一 config.json | 环境隔离 + 敏感信息加密 + 配置校验 |
| 安全 | 无认证，密码明文 | 本地认证 + AES 加密 + 输入校验 |
| 部署 | 手动打包 | GitHub Actions 自动构建 → 测试 → 发布 |
| 异常 | 各自 try-catch | 统一错误码 + 业务异常体系 |
| 代码质量 | 无检查 | SpotBugs + PMD + Spotless 自动检测 |
| 韧性 | 崩溃后手动重启 | 摄像头自动重连 + 模型健康检查 |
| 审计 | 无 | 操作日志全记录，可追溯 |

---

> 本文档由 AI 辅助生成，建议团队根据实际资源和时间安排，按优先级逐步实施。
