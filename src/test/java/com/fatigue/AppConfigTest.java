package com.fatigue;

import com.fatigue.config.AppConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.*;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import sun.misc.Unsafe;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AppConfig 单元测试
 *
 * <p>
 * 覆盖单例管理、默认值、所有 getter/setter、load/reload/save 生命周期、
 * secrets.properties 读写、cameraBrightness 钳位、agent 配置回退逻辑、边界情况。
 * </p>
 *
 * <p>
 * 注意：Path.of("config.json") 始终解析为 JVM 启动时的工作目录（项目根目录），
 * 不受 System.setProperty("user.dir") 影响。因此文件 I/O 测试直接操作项目根目录
 * 的文件，并在 setUp/tearDown 中备份/还原。非文件 I/O 测试通过 injectConfig() 直接
 * 注入 JsonObject，绕过文件系统。
 * </p>
 */
@DisplayName("AppConfig 配置管理器测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AppConfigTest {

    private static final Unsafe UNSAFE;
    private static final long INSTANCE_OFFSET;
    private static final long CONFIG_OFFSET;

    static {
        try {
            Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            UNSAFE = (Unsafe) unsafeField.get(null);

            Field instanceField = AppConfig.class.getDeclaredField("instance");
            INSTANCE_OFFSET = UNSAFE.staticFieldOffset(instanceField);

            Field configField = AppConfig.class.getDeclaredField("config");
            CONFIG_OFFSET = UNSAFE.objectFieldOffset(configField);
        } catch (Exception e) {
            throw new RuntimeException("反射初始化失败", e);
        }
    }

    /** config.json 在项目根目录的实际绝对路径 */
    private Path actualConfigPath;
    /** secrets.properties 在项目根目录的实际绝对路径 */
    private Path actualSecretsPath;
    /** 测试前 config.json 的备份（不存在则为 null） */
    private byte[] configBackup;
    /** 测试前 secrets.properties 的备份（不存在则为 null） */
    private byte[] secretsBackup;

    /** 重置 AppConfig 单例（将 instance 设为 null） */
    private void resetSingleton() {
        UNSAFE.putObject(AppConfig.class, INSTANCE_OFFSET, null);
    }

    /** 通过反射直接设置 config 字段 */
    private void setConfigField(JsonObject json) {
        AppConfig instance = AppConfig.getInstance();
        UNSAFE.putObject(instance, CONFIG_OFFSET, json);
    }

    /** 注入 JSON 字符串到 config 字段（绕过文件 I/O） */
    private void injectConfig(String json) {
        JsonObject parsed = JsonParser.parseString(json).getAsJsonObject();
        setConfigField(parsed);
    }

    /** 注入 JsonObject 到 config 字段（绕过文件 I/O） */
    private void injectConfig(JsonObject json) {
        setConfigField(json);
    }

    @BeforeEach
    void setUp() throws Exception {
        actualConfigPath = Path.of("config.json").toAbsolutePath();
        actualSecretsPath = Path.of("secrets.properties").toAbsolutePath();

        // 备份现有文件
        configBackup = Files.exists(actualConfigPath) ? Files.readAllBytes(actualConfigPath) : null;
        secretsBackup = Files.exists(actualSecretsPath) ? Files.readAllBytes(actualSecretsPath) : null;

        // 删除文件，确保干净状态
        Files.deleteIfExists(actualConfigPath);
        Files.deleteIfExists(actualSecretsPath);

        resetSingleton();
    }

    @AfterEach
    void tearDown() throws Exception {
        // 恢复备份
        if (configBackup != null) {
            Files.write(actualConfigPath, configBackup);
        } else {
            Files.deleteIfExists(actualConfigPath);
        }
        if (secretsBackup != null) {
            Files.write(actualSecretsPath, secretsBackup);
        } else {
            Files.deleteIfExists(actualSecretsPath);
        }
    }

    // ========== 默认值常量 ==========

    @Nested
    @DisplayName("默认值常量定义")
    class DefaultConstants {

        @Test
        @Order(1)
        @DisplayName("DEFAULT_CAMERA_INDEX = 0")
        void defaultCameraIndex() {
            assertEquals(0, AppConfig.DEFAULT_CAMERA_INDEX);
        }

        @Test
        @Order(2)
        @DisplayName("DEFAULT_MODEL_PATH = models/face_mesh.onnx")
        void defaultModelPath() {
            assertEquals("models/face_mesh.onnx", AppConfig.DEFAULT_MODEL_PATH);
        }

        @Test
        @Order(3)
        @DisplayName("DEFAULT_EAR_THRESHOLD = 0.2")
        void defaultEarThreshold() {
            assertEquals(0.2, AppConfig.DEFAULT_EAR_THRESHOLD, 0.001);
        }

        @Test
        @Order(4)
        @DisplayName("DEFAULT_EAR_CLOSED_FRAMES = 5")
        void defaultEarClosedFrames() {
            assertEquals(5, AppConfig.DEFAULT_EAR_CLOSED_FRAMES);
        }

        @Test
        @Order(5)
        @DisplayName("DEFAULT_WINDOW_SIZE = 45")
        void defaultWindowSize() {
            assertEquals(45, AppConfig.DEFAULT_WINDOW_SIZE);
        }

        @Test
        @Order(6)
        @DisplayName("DEFAULT_FATIGUE_YELLOW = 30.0")
        void defaultFatigueYellow() {
            assertEquals(30.0, AppConfig.DEFAULT_FATIGUE_YELLOW, 0.001);
        }

        @Test
        @Order(7)
        @DisplayName("DEFAULT_FATIGUE_RED = 60.0")
        void defaultFatigueRed() {
            assertEquals(60.0, AppConfig.DEFAULT_FATIGUE_RED, 0.001);
        }

        @Test
        @Order(8)
        @DisplayName("DEFAULT_FACE_LOST_TIMEOUT = 180")
        void defaultFaceLostTimeout() {
            assertEquals(180, AppConfig.DEFAULT_FACE_LOST_TIMEOUT);
        }

        @Test
        @Order(9)
        @DisplayName("DEFAULT_ALARM_SOUND = audio/beep.wav")
        void defaultAlarmSound() {
            assertEquals("audio/beep.wav", AppConfig.DEFAULT_ALARM_SOUND);
        }
    }

    // ========== 单例管理 ==========

    @Nested
    @DisplayName("单例管理")
    class SingletonTest {

        @Test
        @Order(1)
        @DisplayName("getInstance 返回非 null 实例")
        void getInstanceNotNull() {
            assertNotNull(AppConfig.getInstance());
        }

        @Test
        @Order(2)
        @DisplayName("多次调用 getInstance 返回同一实例")
        void getInstanceReturnsSameInstance() {
            AppConfig a = AppConfig.getInstance();
            AppConfig b = AppConfig.getInstance();
            assertSame(a, b);
        }

        @Test
        @Order(3)
        @DisplayName("重置单例后 getInstance 返回新实例")
        void getInstanceAfterReset() throws Exception {
            AppConfig first = AppConfig.getInstance();
            resetSingleton();
            AppConfig second = AppConfig.getInstance();
            assertNotSame(first, second);
        }
    }

    // ========== config 为 null 时 getter 返回默认值 ==========

    @Nested
    @DisplayName("config 为 null 时返回默认值")
    class DefaultValuesWhenConfigNull {

        @Test
        @Order(1)
        @DisplayName("getCameraIndex 返回 0")
        void cameraIndex() {
            assertEquals(0, AppConfig.getInstance().getCameraIndex());
        }

        @Test
        @Order(2)
        @DisplayName("getManualBrightness 返回 0")
        void manualBrightness() {
            assertEquals(0, AppConfig.getInstance().getManualBrightness());
        }

        @Test
        @Order(3)
        @DisplayName("getModelPath 返回默认路径")
        void modelPath() {
            assertEquals("models/face_mesh.onnx", AppConfig.getInstance().getModelPath());
        }

        @Test
        @Order(4)
        @DisplayName("getEarThreshold 返回 0.2")
        void earThreshold() {
            assertEquals(0.2, AppConfig.getInstance().getEarThreshold(), 0.001);
        }

        @Test
        @Order(5)
        @DisplayName("getEarClosedFrames 返回 5")
        void earClosedFrames() {
            assertEquals(5, AppConfig.getInstance().getEarClosedFrames());
        }

        @Test
        @Order(6)
        @DisplayName("getWindowSize 返回 45")
        void windowSize() {
            assertEquals(45, AppConfig.getInstance().getWindowSize());
        }

        @Test
        @Order(7)
        @DisplayName("getFatigueYellow 返回 30.0")
        void fatigueYellow() {
            assertEquals(30.0, AppConfig.getInstance().getFatigueYellow(), 0.001);
        }

        @Test
        @Order(8)
        @DisplayName("getFatigueRed 返回 60.0")
        void fatigueRed() {
            assertEquals(60.0, AppConfig.getInstance().getFatigueRed(), 0.001);
        }

        @Test
        @Order(9)
        @DisplayName("getFaceLostTimeout 返回 180")
        void faceLostTimeout() {
            assertEquals(180, AppConfig.getInstance().getFaceLostTimeout());
        }

        @Test
        @Order(10)
        @DisplayName("getAlarmSoundPath 返回默认音效路径")
        void alarmSoundPath() {
            assertEquals("audio/beep.wav", AppConfig.getInstance().getAlarmSoundPath());
        }

        @Test
        @Order(11)
        @DisplayName("getAlarmTrimStart 返回 -1.0")
        void alarmTrimStart() {
            assertEquals(-1.0, AppConfig.getInstance().getAlarmTrimStart(), 0.001);
        }

        @Test
        @Order(12)
        @DisplayName("getAlarmTrimEnd 返回 -1.0")
        void alarmTrimEnd() {
            assertEquals(-1.0, AppConfig.getInstance().getAlarmTrimEnd(), 0.001);
        }

        @Test
        @Order(13)
        @DisplayName("isAutoExposureEnabled 返回 true")
        void autoExposureEnabled() {
            assertTrue(AppConfig.getInstance().isAutoExposureEnabled());
        }

        @Test
        @Order(14)
        @DisplayName("isNotificationEnabled 返回 true")
        void notificationEnabled() {
            assertTrue(AppConfig.getInstance().isNotificationEnabled());
        }

        @Test
        @Order(15)
        @DisplayName("getCloseBehavior 返回 ask")
        void closeBehavior() {
            assertEquals("ask", AppConfig.getInstance().getCloseBehavior());
        }

        @Test
        @Order(16)
        @DisplayName("getCameraSource 返回 camera")
        void cameraSource() {
            assertEquals("camera", AppConfig.getInstance().getCameraSource());
        }

        @Test
        @Order(17)
        @DisplayName("getVideoPath 返回空串")
        void videoPath() {
            assertEquals("", AppConfig.getInstance().getVideoPath());
        }

        @Test
        @Order(18)
        @DisplayName("isVideoLoop 返回 true")
        void videoLoop() {
            assertTrue(AppConfig.getInstance().isVideoLoop());
        }

        @Test
        @Order(19)
        @DisplayName("getTheme 返回 DEFAULT")
        void theme() {
            assertEquals("DEFAULT", AppConfig.getInstance().getTheme());
        }

        @Test
        @Order(20)
        @DisplayName("isAgentEnabled 返回 false")
        void agentEnabled() {
            assertFalse(AppConfig.getInstance().isAgentEnabled());
        }

        @Test
        @Order(21)
        @DisplayName("getAgentEndpoint 返回 OpenAI 默认地址")
        void agentEndpoint() {
            assertEquals("https://api.openai.com/v1/chat/completions",
                    AppConfig.getInstance().getAgentEndpoint());
        }

        @Test
        @Order(22)
        @DisplayName("getAgentModel 返回 gpt-3.5-turbo")
        void agentModel() {
            assertEquals("gpt-3.5-turbo", AppConfig.getInstance().getAgentModel());
        }

        @Test
        @Order(23)
        @DisplayName("isDatabaseEnabled 返回 true")
        void databaseEnabled() {
            assertTrue(AppConfig.getInstance().isDatabaseEnabled());
        }

        @Test
        @Order(24)
        @DisplayName("getDatabaseUrl 返回 PostgreSQL 默认地址")
        void databaseUrl() {
            assertEquals("jdbc:postgresql://localhost:5432/fatigue",
                    AppConfig.getInstance().getDatabaseUrl());
        }

        @Test
        @Order(25)
        @DisplayName("getDatabaseUser 返回 fatigue")
        void databaseUser() {
            assertEquals("fatigue", AppConfig.getInstance().getDatabaseUser());
        }

        @Test
        @Order(26)
        @DisplayName("getDatabasePassword 返回 fatigue123")
        void databasePassword() {
            assertEquals("fatigue123", AppConfig.getInstance().getDatabasePassword());
        }

        @Test
        @Order(27)
        @DisplayName("getDatabaseMaxPoolSize 返回 5")
        void databaseMaxPoolSize() {
            assertEquals(5, AppConfig.getInstance().getDatabaseMaxPoolSize());
        }

        @Test
        @Order(28)
        @DisplayName("getDatabaseFallbackUrl 返回 H2 默认地址")
        void databaseFallbackUrl() {
            assertEquals("jdbc:h2:file:./data/fatigue;MODE=PostgreSQL;AUTO_SERVER=TRUE",
                    AppConfig.getInstance().getDatabaseFallbackUrl());
        }

        @Test
        @Order(29)
        @DisplayName("getAutoExposureAdjustment 返回 0")
        void autoExposureAdjustment() {
            assertEquals(0, AppConfig.getInstance().getAutoExposureAdjustment());
        }

        @Test
        @Order(30)
        @DisplayName("getAgentApiKey 在无 secrets.properties 时返回空串")
        void agentApiKey() {
            assertEquals("", AppConfig.getInstance().getAgentApiKey());
        }
    }

    // ========== Setter/Getter 配对 ==========

    @Nested
    @DisplayName("Setter/Getter 配对测试")
    class SetterGetterTest {

        @Test
        @Order(1)
        @DisplayName("setCameraIndex / getCameraIndex")
        void cameraIndex() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraIndex(3);
            assertEquals(3, cfg.getCameraIndex());
        }

        @Test
        @Order(2)
        @DisplayName("setCameraBrightness / getManualBrightness")
        void cameraBrightness() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(50);
            assertEquals(50, cfg.getManualBrightness());
        }

        @Test
        @Order(3)
        @DisplayName("setAutoExposureEnabled / isAutoExposureEnabled")
        void autoExposure() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAutoExposureEnabled(false);
            assertFalse(cfg.isAutoExposureEnabled());
        }

        @Test
        @Order(4)
        @DisplayName("setAutoExposureAdjustment / getAutoExposureAdjustment")
        void autoExposureAdjustment() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAutoExposureAdjustment(25);
            assertEquals(25, cfg.getAutoExposureAdjustment());
        }

        @Test
        @Order(5)
        @DisplayName("setModelPath / getModelPath")
        void modelPath() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setModelPath("/custom/model.onnx");
            assertEquals("/custom/model.onnx", cfg.getModelPath());
        }

        @Test
        @Order(6)
        @DisplayName("setEarThreshold / getEarThreshold")
        void earThreshold() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setEarThreshold(0.35);
            assertEquals(0.35, cfg.getEarThreshold(), 0.001);
        }

        @Test
        @Order(7)
        @DisplayName("setEarClosedFrames / getEarClosedFrames")
        void earClosedFrames() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setEarClosedFrames(10);
            assertEquals(10, cfg.getEarClosedFrames());
        }

        @Test
        @Order(8)
        @DisplayName("setWindowSize / getWindowSize")
        void windowSize() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setWindowSize(120);
            assertEquals(120, cfg.getWindowSize());
        }

        @Test
        @Order(9)
        @DisplayName("setFatigueYellow / getFatigueYellow")
        void fatigueYellow() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setFatigueYellow(25.5);
            assertEquals(25.5, cfg.getFatigueYellow(), 0.001);
        }

        @Test
        @Order(10)
        @DisplayName("setFatigueRed / getFatigueRed")
        void fatigueRed() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setFatigueRed(55.0);
            assertEquals(55.0, cfg.getFatigueRed(), 0.001);
        }

        @Test
        @Order(11)
        @DisplayName("setFaceLostTimeout / getFaceLostTimeout")
        void faceLostTimeout() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setFaceLostTimeout(300);
            assertEquals(300, cfg.getFaceLostTimeout());
        }

        @Test
        @Order(12)
        @DisplayName("setAlarmSoundPath / getAlarmSoundPath")
        void alarmSoundPath() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAlarmSoundPath("audio/custom.wav");
            assertEquals("audio/custom.wav", cfg.getAlarmSoundPath());
        }

        @Test
        @Order(13)
        @DisplayName("setAlarmTrimStart / getAlarmTrimStart")
        void alarmTrimStart() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAlarmTrimStart(1.5);
            assertEquals(1.5, cfg.getAlarmTrimStart(), 0.001);
        }

        @Test
        @Order(14)
        @DisplayName("setAlarmTrimEnd / getAlarmTrimEnd")
        void alarmTrimEnd() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAlarmTrimEnd(5.0);
            assertEquals(5.0, cfg.getAlarmTrimEnd(), 0.001);
        }

        @Test
        @Order(15)
        @DisplayName("setNotificationEnabled / isNotificationEnabled")
        void notificationEnabled() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setNotificationEnabled(false);
            assertFalse(cfg.isNotificationEnabled());
        }

        @Test
        @Order(16)
        @DisplayName("setCloseBehavior / getCloseBehavior")
        void closeBehavior() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCloseBehavior("exit");
            assertEquals("exit", cfg.getCloseBehavior());
        }

        @Test
        @Order(17)
        @DisplayName("setCameraSource / getCameraSource")
        void cameraSource() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraSource("video");
            assertEquals("video", cfg.getCameraSource());
        }

        @Test
        @Order(18)
        @DisplayName("setVideoPath / getVideoPath")
        void videoPath() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setVideoPath("/path/to/video.mp4");
            assertEquals("/path/to/video.mp4", cfg.getVideoPath());
        }

        @Test
        @Order(19)
        @DisplayName("setVideoLoop / isVideoLoop")
        void videoLoop() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setVideoLoop(false);
            assertFalse(cfg.isVideoLoop());
        }

        @Test
        @Order(20)
        @DisplayName("setTheme / getTheme")
        void theme() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setTheme("DARK");
            assertEquals("DARK", cfg.getTheme());
        }

        @Test
        @Order(21)
        @DisplayName("setAgentEnabled / isAgentEnabled")
        void agentEnabled() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAgentEnabled(true);
            assertTrue(cfg.isAgentEnabled());
        }

        @Test
        @Order(22)
        @DisplayName("setAgentEndpoint / getAgentEndpoint")
        void agentEndpoint() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAgentEndpoint("https://custom.api.com/v1");
            assertEquals("https://custom.api.com/v1", cfg.getAgentEndpoint());
        }

        @Test
        @Order(23)
        @DisplayName("setAgentModel / getAgentModel")
        void agentModel() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAgentModel("gpt-4");
            assertEquals("gpt-4", cfg.getAgentModel());
        }
    }

    // ========== load() 生命周期 ==========

    @Nested
    @DisplayName("load — 配置加载")
    class LoadTest {

        @Test
        @Order(1)
        @DisplayName("文件不存在时使用默认值并自动生成 config.json")
        void loadWhenFileNotExists() {
            // setUp 已删除 config.json，确保文件不存在
            assertFalse(Files.exists(actualConfigPath), "测试前提：config.json 不应存在");

            AppConfig cfg = AppConfig.getInstance();
            cfg.load();

            // 验证默认值
            assertEquals(0, cfg.getCameraIndex());
            assertEquals(0.2, cfg.getEarThreshold(), 0.001);
            assertEquals(5, cfg.getEarClosedFrames());
            assertEquals(45, cfg.getWindowSize());

            // 验证文件已生成
            assertTrue(Files.exists(actualConfigPath),
                    "config.json 应被自动生成");
        }

        @Test
        @Order(2)
        @DisplayName("从合法 JSON 文件加载配置")
        void loadFromValidJson() throws IOException {
            String json = """
                    {
                      "camera": {"index": 2, "brightness": 30},
                      "ear": {"threshold": 0.35, "closedFrames": 10},
                      "window": {"size": 120},
                      "fatigue": {"yellow": 25.0, "red": 55.0},
                      "face": {"lostTimeout": 300},
                      "model": {"path": "custom/model.onnx"},
                      "alarm": {"sound": "audio/chime.wav", "trimStart": 1.0, "trimEnd": 5.0},
                      "notification": {"enabled": false},
                      "ui": {"theme": "DARK"},
                      "agent": {"enabled": true, "endpoint": "https://my.api.com", "model": "gpt-4"},
                      "database": {"enabled": false, "url": "jdbc:h2:mem:test", "user": "sa", "password": "pw", "maxPoolSize": 10, "fallbackUrl": "jdbc:h2:mem:fallback"}
                    }
                    """;
            Files.writeString(actualConfigPath, json, StandardCharsets.UTF_8);

            AppConfig cfg = AppConfig.getInstance();
            cfg.load();

            assertEquals(2, cfg.getCameraIndex());
            assertEquals(30, cfg.getManualBrightness());
            assertEquals(0.35, cfg.getEarThreshold(), 0.001);
            assertEquals(10, cfg.getEarClosedFrames());
            assertEquals(120, cfg.getWindowSize());
            assertEquals(25.0, cfg.getFatigueYellow(), 0.001);
            assertEquals(55.0, cfg.getFatigueRed(), 0.001);
            assertEquals(300, cfg.getFaceLostTimeout());
            assertEquals("custom/model.onnx", cfg.getModelPath());
            assertEquals("audio/chime.wav", cfg.getAlarmSoundPath());
            assertEquals(1.0, cfg.getAlarmTrimStart(), 0.001);
            assertEquals(5.0, cfg.getAlarmTrimEnd(), 0.001);
            assertFalse(cfg.isNotificationEnabled());
            assertEquals("DARK", cfg.getTheme());
            assertTrue(cfg.isAgentEnabled());
            assertEquals("https://my.api.com", cfg.getAgentEndpoint());
            assertEquals("gpt-4", cfg.getAgentModel());
            assertFalse(cfg.isDatabaseEnabled());
            assertEquals("jdbc:h2:mem:test", cfg.getDatabaseUrl());
            assertEquals("sa", cfg.getDatabaseUser());
            assertEquals("pw", cfg.getDatabasePassword());
            assertEquals(10, cfg.getDatabaseMaxPoolSize());
            assertEquals("jdbc:h2:mem:fallback", cfg.getDatabaseFallbackUrl());
        }

        @Test
        @Order(3)
        @DisplayName("JSON 格式错误时使用默认值（config 为空 JsonObject）")
        void loadFromCorruptJson() throws IOException {
            Files.writeString(actualConfigPath, "这不是合法 JSON {{{",
                    StandardCharsets.UTF_8);

            AppConfig cfg = AppConfig.getInstance();
            cfg.load();

            // 应回退到默认值
            assertEquals(0, cfg.getCameraIndex());
            assertEquals(0.2, cfg.getEarThreshold(), 0.001);
            assertEquals(5, cfg.getEarClosedFrames());
            assertEquals(45, cfg.getWindowSize());
        }

        @Test
        @Order(4)
        @DisplayName("JSON 中存在额外字段时正常读取已知字段")
        void loadWithExtraFields() throws IOException {
            String json = """
                    {
                      "camera": {"index": 7, "extraField": "ignored"},
                      "unknownGroup": {"foo": "bar"}
                    }
                    """;
            Files.writeString(actualConfigPath, json, StandardCharsets.UTF_8);

            AppConfig cfg = AppConfig.getInstance();
            cfg.load();

            assertEquals(7, cfg.getCameraIndex());
            // 未配置的字段返回默认值
            assertEquals(0.2, cfg.getEarThreshold(), 0.001);
        }

        @Test
        @Order(5)
        @DisplayName("JSON 中分组存在但键不存在时返回默认值")
        void loadGroupExistsKeyMissing() throws IOException {
            String json = """
                    {
                      "camera": {"index": 1}
                    }
                    """;
            Files.writeString(actualConfigPath, json, StandardCharsets.UTF_8);

            AppConfig cfg = AppConfig.getInstance();
            cfg.load();

            assertEquals(1, cfg.getCameraIndex());
            // camera.brightness 不存在 → 默认 0
            assertEquals(0, cfg.getManualBrightness());
        }

        @Test
        @Order(6)
        @DisplayName("reload 重新读取文件内容")
        void reloadRefreshesConfig() throws IOException {
            String json1 = """
                    {"camera": {"index": 1}}
                    """;
            Files.writeString(actualConfigPath, json1, StandardCharsets.UTF_8);

            AppConfig cfg = AppConfig.getInstance();
            cfg.load();
            assertEquals(1, cfg.getCameraIndex());

            // 修改文件
            String json2 = """
                    {"camera": {"index": 9}}
                    """;
            Files.writeString(actualConfigPath, json2, StandardCharsets.UTF_8);

            cfg.reload();
            assertEquals(9, cfg.getCameraIndex());
        }

        @Test
        @Order(7)
        @DisplayName("reload 后旧值被替换")
        void reloadReplacesOldValues() throws IOException {
            String json1 = """
                    {"ear": {"threshold": 0.5}}
                    """;
            Files.writeString(actualConfigPath, json1, StandardCharsets.UTF_8);

            AppConfig cfg = AppConfig.getInstance();
            cfg.load();
            assertEquals(0.5, cfg.getEarThreshold(), 0.001);

            // 用完全不同的内容覆盖
            String json2 = """
                    {"ear": {"threshold": 0.1}}
                    """;
            Files.writeString(actualConfigPath, json2, StandardCharsets.UTF_8);

            cfg.reload();
            assertEquals(0.1, cfg.getEarThreshold(), 0.001);
        }

        @Test
        @Order(8)
        @DisplayName("生成的默认配置文件包含所有分组")
        void generatedDefaultConfigContainsAllGroups() {
            // setUp 已删除 config.json
            AppConfig cfg = AppConfig.getInstance();
            cfg.load(); // 文件不存在 → 自动生成

            assertTrue(Files.exists(actualConfigPath));

            // 读取生成的文件并验证分组
            try (Reader reader = Files.newBufferedReader(actualConfigPath, StandardCharsets.UTF_8)) {
                JsonObject parsed = JsonParser.parseReader(reader).getAsJsonObject();
                assertTrue(parsed.has("camera"), "应包含 camera 分组");
                assertTrue(parsed.has("model"), "应包含 model 分组");
                assertTrue(parsed.has("ear"), "应包含 ear 分组");
                assertTrue(parsed.has("window"), "应包含 window 分组");
                assertTrue(parsed.has("fatigue"), "应包含 fatigue 分组");
                assertTrue(parsed.has("face"), "应包含 face 分组");
                assertTrue(parsed.has("alarm"), "应包含 alarm 分组");
                assertTrue(parsed.has("notification"), "应包含 notification 分组");
                assertTrue(parsed.has("agent"), "应包含 agent 分组");
                assertTrue(parsed.has("database"), "应包含 database 分组");
            } catch (IOException e) {
                fail("读取生成的配置文件失败: " + e.getMessage());
            }
        }
    }

    // ========== save() 持久化 ==========

    @Nested
    @DisplayName("save — 配置保存")
    class SaveTest {

        @Test
        @Order(1)
        @DisplayName("save 将内存配置写入 config.json")
        void saveWritesToFile() throws IOException {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraIndex(5);
            cfg.setEarThreshold(0.15);
            cfg.save();

            assertTrue(Files.exists(actualConfigPath), "config.json 应被创建");

            String content = Files.readString(actualConfigPath, StandardCharsets.UTF_8);
            JsonObject saved = JsonParser.parseString(content).getAsJsonObject();
            assertEquals(5, saved.getAsJsonObject("camera").get("index").getAsInt());
            assertEquals(0.15, saved.getAsJsonObject("ear").get("threshold").getAsDouble(), 0.001);
        }

        @Test
        @Order(2)
        @DisplayName("save 后重新 load 数据一致")
        void saveAndLoadRoundTrip() throws Exception {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraIndex(7);
            cfg.setWindowSize(200);
            cfg.setFatigueYellow(40.0);
            cfg.setFatigueRed(70.0);
            cfg.setTheme("CYBER");
            cfg.save();

            // 重置单例并重新加载
            resetSingleton();
            AppConfig cfg2 = AppConfig.getInstance();
            cfg2.load();

            assertEquals(7, cfg2.getCameraIndex());
            assertEquals(200, cfg2.getWindowSize());
            assertEquals(40.0, cfg2.getFatigueYellow(), 0.001);
            assertEquals(70.0, cfg2.getFatigueRed(), 0.001);
            assertEquals("CYBER", cfg2.getTheme());
        }

        @Test
        @Order(3)
        @DisplayName("config 为 null 时 save 自动初始化空配置")
        void saveWhenConfigIsNull() throws Exception {
            AppConfig cfg = AppConfig.getInstance();
            // 确保 config 为 null（未调用 load 或 setter）
            setConfigField(null);

            cfg.save();

            assertTrue(Files.exists(actualConfigPath), "config.json 应被创建");
            String content = Files.readString(actualConfigPath, StandardCharsets.UTF_8);
            JsonObject saved = JsonParser.parseString(content).getAsJsonObject();
            // 空配置 → 空 JSON 对象
            assertEquals(0, saved.size(), "空配置应生成空 JSON 对象");
        }

        @Test
        @Order(4)
        @DisplayName("多次 save 覆盖前一次的文件内容")
        void multipleSaveOverwrites() throws IOException {
            AppConfig cfg = AppConfig.getInstance();

            cfg.setCameraIndex(1);
            cfg.save();

            cfg.setCameraIndex(99);
            cfg.save();

            String content = Files.readString(actualConfigPath, StandardCharsets.UTF_8);
            JsonObject saved = JsonParser.parseString(content).getAsJsonObject();
            assertEquals(99, saved.getAsJsonObject("camera").get("index").getAsInt());
        }
    }

    // ========== secrets.properties 读写 ==========

    @Nested
    @DisplayName("secrets.properties 读写")
    class SecretsTest {

        @Test
        @Order(1)
        @DisplayName("无 secrets.properties 时 getAgentApiKey 回退到 config.json")
        void getSecretFallsBackToConfigJson() {
            AppConfig cfg = AppConfig.getInstance();
            // 无 secrets.properties → getSecret 返回 null → 回退到 config.json
            // config.json 也不存在 → getString 返回默认空串
            assertEquals("", cfg.getAgentApiKey());
        }

        @Test
        @Order(2)
        @DisplayName("setAgentApiKey 写入 secrets.properties 并可读回")
        void setAndGetSecret() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAgentApiKey("sk-test-12345");
            assertEquals("sk-test-12345", cfg.getAgentApiKey());
        }

        @Test
        @Order(3)
        @DisplayName("secrets.properties 优先于 config.json")
        void secretsFileTakesPrecedence() throws IOException {
            AppConfig cfg = AppConfig.getInstance();

            // 在 config.json 中设置 apiKey
            String json = """
                    {"agent": {"apiKey": "from-config-json"}}
                    """;
            Files.writeString(actualConfigPath, json, StandardCharsets.UTF_8);
            cfg.load();

            // secrets.properties 不存在 → 回退到 config.json
            assertEquals("from-config-json", cfg.getAgentApiKey());

            // 写入 secrets.properties → 应优先使用
            cfg.setAgentApiKey("from-secrets");
            assertEquals("from-secrets", cfg.getAgentApiKey());
        }

        @Test
        @Order(4)
        @DisplayName("setAgentApiKey(null) 从 secrets.properties 移除键")
        void setSecretNullRemovesKey() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAgentApiKey("temp-key");
            assertEquals("temp-key", cfg.getAgentApiKey());

            // 设为 null → 移除
            cfg.setAgentApiKey(null);

            // secrets.properties 中不再有 agent.apiKey
            assertTrue(Files.exists(actualSecretsPath), "secrets.properties 应存在");

            try (Reader reader = Files.newBufferedReader(actualSecretsPath, StandardCharsets.UTF_8)) {
                java.util.Properties props = new java.util.Properties();
                props.load(reader);
                assertNull(props.getProperty("agent.apiKey"),
                        "agent.apiKey 应从 secrets.properties 中移除");
            } catch (IOException e) {
                fail("读取 secrets.properties 失败", e);
            }
        }

        @Test
        @Order(5)
        @DisplayName("setAgentApiKey(空串) 从 secrets.properties 移除键")
        void setSecretEmptyRemovesKey() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAgentApiKey("temp-key");
            cfg.setAgentApiKey("");

            try (Reader reader = Files.newBufferedReader(actualSecretsPath, StandardCharsets.UTF_8)) {
                java.util.Properties props = new java.util.Properties();
                props.load(reader);
                assertNull(props.getProperty("agent.apiKey"),
                        "空串应导致键被移除");
            } catch (IOException e) {
                fail("读取 secrets.properties 失败", e);
            }
        }

        @Test
        @Order(6)
        @DisplayName("secrets.properties 格式错误时 getSecret 返回 null")
        void corruptSecretsFileReturnsNull() throws IOException {
            // 写入无法解析为 Properties 的内容（包含无效 Unicode 转义）
            byte[] invalidBytes = new byte[]{(byte) 0xCE, (byte) 0xCE};
            Files.write(actualSecretsPath, invalidBytes);

            AppConfig cfg = AppConfig.getInstance();
            // getSecret 返回 null → 回退到 config.json → 不存在 → 返回默认空串
            assertEquals("", cfg.getAgentApiKey());
        }

        @Test
        @Order(7)
        @DisplayName("setSecret 保留 secrets.properties 中的其他键")
        void setSecretPreservesOtherKeys() throws IOException {
            // 预先写入一个键
            java.util.Properties props = new java.util.Properties();
            props.setProperty("other.key", "other-value");
            try (java.io.Writer writer = Files.newBufferedWriter(
                    actualSecretsPath, StandardCharsets.UTF_8)) {
                props.store(writer, null);
            }

            AppConfig cfg = AppConfig.getInstance();
            cfg.setAgentApiKey("my-key");

            // 验证 other.key 仍存在
            try (Reader reader = Files.newBufferedReader(
                    actualSecretsPath, StandardCharsets.UTF_8)) {
                java.util.Properties loaded = new java.util.Properties();
                loaded.load(reader);
                assertEquals("other-value", loaded.getProperty("other.key"));
                assertEquals("my-key", loaded.getProperty("agent.apiKey"));
            } catch (IOException e) {
                fail("读取 secrets.properties 失败", e);
            }
        }
    }

    // ========== getCameraBrightness 钳位逻辑 ==========

    @Nested
    @DisplayName("getCameraBrightness — 亮度钳位逻辑")
    class CameraBrightnessTest {

        @Test
        @Order(1)
        @DisplayName("手动亮度 + 自动调整正常叠加")
        void manualPlusAuto() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(30);
            cfg.setAutoExposureAdjustment(10);
            assertEquals(40, cfg.getCameraBrightness());
        }

        @Test
        @Order(2)
        @DisplayName("超过 100 时钳位到 100")
        void clampUpperBound() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(80);
            cfg.setAutoExposureAdjustment(50);
            assertEquals(100, cfg.getCameraBrightness());
        }

        @Test
        @Order(3)
        @DisplayName("低于 -100 时钳位到 -100")
        void clampLowerBound() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(-80);
            cfg.setAutoExposureAdjustment(-50);
            assertEquals(-100, cfg.getCameraBrightness());
        }

        @Test
        @Order(4)
        @DisplayName("恰好等于边界值时不变")
        void exactBoundary() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(100);
            cfg.setAutoExposureAdjustment(0);
            assertEquals(100, cfg.getCameraBrightness());

            cfg.setCameraBrightness(-100);
            cfg.setAutoExposureAdjustment(0);
            assertEquals(-100, cfg.getCameraBrightness());
        }

        @Test
        @Order(5)
        @DisplayName("手动为 0、自动为 0 时返回 0")
        void zeroValues() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(0);
            cfg.setAutoExposureAdjustment(0);
            assertEquals(0, cfg.getCameraBrightness());
        }

        @Test
        @Order(6)
        @DisplayName("负手动 + 正自动 = 正常叠加")
        void negativeManualPositiveAuto() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(-20);
            cfg.setAutoExposureAdjustment(35);
            assertEquals(15, cfg.getCameraBrightness());
        }

        @Test
        @Order(7)
        @DisplayName("超大值钳位到 100")
        void extremeHighValue() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(100);
            cfg.setAutoExposureAdjustment(200);
            assertEquals(100, cfg.getCameraBrightness());
        }

        @Test
        @Order(8)
        @DisplayName("超小值钳位到 -100")
        void extremeLowValue() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(-100);
            cfg.setAutoExposureAdjustment(-200);
            assertEquals(-100, cfg.getCameraBrightness());
        }
    }

    // ========== Agent 配置回退逻辑 ==========

    @Nested
    @DisplayName("Agent 配置回退逻辑")
    class AgentConfigTest {

        @Test
        @Order(1)
        @DisplayName("getAgentEndpoint 空串时返回默认 URL")
        void endpointEmptyStringFallback() {
            injectConfig("""
                    {"agent": {"endpoint": ""}}
                    """);
            AppConfig cfg = AppConfig.getInstance();
            assertEquals("https://api.openai.com/v1/chat/completions",
                    cfg.getAgentEndpoint());
        }

        @Test
        @Order(2)
        @DisplayName("getAgentEndpoint 非空时返回配置值")
        void endpointNonEmpty() {
            injectConfig("""
                    {"agent": {"endpoint": "https://custom.api.com"}}
                    """);
            AppConfig cfg = AppConfig.getInstance();
            assertEquals("https://custom.api.com", cfg.getAgentEndpoint());
        }

        @Test
        @Order(3)
        @DisplayName("getAgentModel 空串时返回默认模型")
        void modelEmptyStringFallback() {
            injectConfig("""
                    {"agent": {"model": ""}}
                    """);
            AppConfig cfg = AppConfig.getInstance();
            assertEquals("gpt-3.5-turbo", cfg.getAgentModel());
        }

        @Test
        @Order(4)
        @DisplayName("getAgentModel 非空时返回配置值")
        void modelNonEmpty() {
            injectConfig("""
                    {"agent": {"model": "gpt-4-turbo"}}
                    """);
            AppConfig cfg = AppConfig.getInstance();
            assertEquals("gpt-4-turbo", cfg.getAgentModel());
        }

        @Test
        @Order(5)
        @DisplayName("getAgentApiKey 无 secrets 且无 config.json 时返回空串")
        void apiKeyNoSecretsNoConfig() {
            AppConfig cfg = AppConfig.getInstance();
            assertEquals("", cfg.getAgentApiKey());
        }
    }

    // ========== getBuiltInAlarmSounds ==========

    @Nested
    @DisplayName("getBuiltInAlarmSounds — 内置报警音效")
    class BuiltInAlarmSoundsTest {

        @Test
        @Order(1)
        @DisplayName("返回 4 个内置音效")
        void returnsFourSounds() {
            Map<String, String> sounds = AppConfig.getBuiltInAlarmSounds();
            assertEquals(4, sounds.size());
        }

        @Test
        @Order(2)
        @DisplayName("包含短促蜂鸣（默认）→ audio/beep.wav")
        void containsBeep() {
            Map<String, String> sounds = AppConfig.getBuiltInAlarmSounds();
            assertEquals("audio/beep.wav", sounds.get("短促蜂鸣（默认）"));
        }

        @Test
        @Order(3)
        @DisplayName("包含清脆铃声 → audio/chime.wav")
        void containsChime() {
            Map<String, String> sounds = AppConfig.getBuiltInAlarmSounds();
            assertEquals("audio/chime.wav", sounds.get("清脆铃声"));
        }

        @Test
        @Order(4)
        @DisplayName("包含紧急警报 → audio/alert.wav")
        void containsAlert() {
            Map<String, String> sounds = AppConfig.getBuiltInAlarmSounds();
            assertEquals("audio/alert.wav", sounds.get("紧急警报"));
        }

        @Test
        @Order(5)
        @DisplayName("包含温和叮声 → audio/ding.wav")
        void containsDing() {
            Map<String, String> sounds = AppConfig.getBuiltInAlarmSounds();
            assertEquals("audio/ding.wav", sounds.get("温和叮声"));
        }

        @Test
        @Order(6)
        @DisplayName("返回的是 LinkedHashMap（保持插入顺序）")
        void returnsLinkedHashMap() {
            Map<String, String> sounds = AppConfig.getBuiltInAlarmSounds();
            assertInstanceOf(java.util.LinkedHashMap.class, sounds);
        }

        @Test
        @Order(7)
        @DisplayName("每次调用返回新的 Map 实例")
        void returnsNewInstanceEachTime() {
            Map<String, String> a = AppConfig.getBuiltInAlarmSounds();
            Map<String, String> b = AppConfig.getBuiltInAlarmSounds();
            assertNotSame(a, b);
        }

        @Test
        @Order(8)
        @DisplayName("键的顺序为：蜂鸣、铃声、警报、叮声")
        void insertionOrder() {
            Map<String, String> sounds = AppConfig.getBuiltInAlarmSounds();
            String[] keys = sounds.keySet().toArray(new String[0]);
            assertEquals("短促蜂鸣（默认）", keys[0]);
            assertEquals("清脆铃声", keys[1]);
            assertEquals("紧急警报", keys[2]);
            assertEquals("温和叮声", keys[3]);
        }
    }

    // ========== ensureGroup 行为 ==========

    @Nested
    @DisplayName("ensureGroup — 分组自动创建")
    class EnsureGroupTest {

        @Test
        @Order(1)
        @DisplayName("setter 调用时自动创建不存在的分组")
        void setterCreatesGroup() {
            AppConfig cfg = AppConfig.getInstance();
            // config 为 null → setter 通过 ensureGroup 创建 config 和分组
            cfg.setCameraIndex(5);
            assertEquals(5, cfg.getCameraIndex());
        }

        @Test
        @Order(2)
        @DisplayName("多个 setter 创建不同分组互不干扰")
        void multipleGroupsIndependent() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraIndex(1);
            cfg.setEarThreshold(0.3);
            cfg.setWindowSize(60);
            cfg.setTheme("FOREST");

            assertEquals(1, cfg.getCameraIndex());
            assertEquals(0.3, cfg.getEarThreshold(), 0.001);
            assertEquals(60, cfg.getWindowSize());
            assertEquals("FOREST", cfg.getTheme());
        }

        @Test
        @Order(3)
        @DisplayName("同一分组多次 setter 保留最新值")
        void sameGroupLastSetterWins() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraIndex(1);
            cfg.setCameraIndex(2);
            cfg.setCameraIndex(3);
            assertEquals(3, cfg.getCameraIndex());
        }
    }

    // ========== 边界与异常场景 ==========

    @Nested
    @DisplayName("边界与异常场景")
    class EdgeCaseTest {

        @Test
        @Order(1)
        @DisplayName("空 JSON 对象时所有 getter 返回默认值")
        void emptyJsonObject() {
            injectConfig("{}");
            AppConfig cfg = AppConfig.getInstance();

            assertEquals(0, cfg.getCameraIndex());
            assertEquals(0.2, cfg.getEarThreshold(), 0.001);
            assertEquals(5, cfg.getEarClosedFrames());
            assertEquals(45, cfg.getWindowSize());
            assertEquals(30.0, cfg.getFatigueYellow(), 0.001);
            assertEquals(60.0, cfg.getFatigueRed(), 0.001);
            assertEquals(180, cfg.getFaceLostTimeout());
        }

        @Test
        @Order(2)
        @DisplayName("空 JSON 文件（内容为空字符串）时回退到默认值")
        void emptyFile() throws IOException {
            Files.writeString(actualConfigPath, "", StandardCharsets.UTF_8);

            AppConfig cfg = AppConfig.getInstance();
            cfg.load();

            // JsonParser 解析空字符串会抛异常 → catch → 使用空 JsonObject
            assertEquals(0, cfg.getCameraIndex());
        }

        @Test
        @Order(3)
        @DisplayName("load 后再 set 覆盖从文件读取的值")
        void setterOverridesLoadedValue() throws IOException {
            String json = """
                    {"camera": {"index": 99}}
                    """;
            Files.writeString(actualConfigPath, json, StandardCharsets.UTF_8);

            AppConfig cfg = AppConfig.getInstance();
            cfg.load();
            assertEquals(99, cfg.getCameraIndex());

            cfg.setCameraIndex(1);
            assertEquals(1, cfg.getCameraIndex());
        }

        @Test
        @Order(4)
        @DisplayName("autoExposureAdjustment 为 volatile 运行时变量，不影响持久化")
        void autoExposureNotPersisted() throws IOException {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setCameraBrightness(20);
            cfg.setAutoExposureAdjustment(15);
            cfg.save();

            // 读取保存的文件 — 不应包含 autoExposureAdjustment
            String content = Files.readString(actualConfigPath, StandardCharsets.UTF_8);
            JsonObject saved = JsonParser.parseString(content).getAsJsonObject();
            assertFalse(saved.getAsJsonObject("camera").has("autoExposureAdjustment"),
                    "autoExposureAdjustment 不应被持久化");
        }

        @Test
        @Order(5)
        @DisplayName("closeBehavior 支持三种值")
        void closeBehaviorValues() {
            AppConfig cfg = AppConfig.getInstance();

            cfg.setCloseBehavior("minimize_to_tray");
            assertEquals("minimize_to_tray", cfg.getCloseBehavior());

            cfg.setCloseBehavior("exit");
            assertEquals("exit", cfg.getCloseBehavior());

            cfg.setCloseBehavior("ask");
            assertEquals("ask", cfg.getCloseBehavior());
        }

        @Test
        @Order(6)
        @DisplayName("cameraSource 支持 camera 和 video")
        void cameraSourceValues() {
            AppConfig cfg = AppConfig.getInstance();

            cfg.setCameraSource("camera");
            assertEquals("camera", cfg.getCameraSource());

            cfg.setCameraSource("video");
            assertEquals("video", cfg.getCameraSource());
        }

        @Test
        @Order(7)
        @DisplayName("alarm trim 值支持 -1.0（不截取）")
        void alarmTrimDefaults() {
            AppConfig cfg = AppConfig.getInstance();
            assertEquals(-1.0, cfg.getAlarmTrimStart(), 0.001);
            assertEquals(-1.0, cfg.getAlarmTrimEnd(), 0.001);
        }

        @Test
        @Order(8)
        @DisplayName("alarm trim 值支持正数（截取时间段）")
        void alarmTrimPositiveValues() {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setAlarmTrimStart(0.5);
            cfg.setAlarmTrimEnd(3.0);
            assertEquals(0.5, cfg.getAlarmTrimStart(), 0.001);
            assertEquals(3.0, cfg.getAlarmTrimEnd(), 0.001);
        }
    }
}
