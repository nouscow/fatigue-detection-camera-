package com.fatigue.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.fatigue.service.audit.AuditEvent;
import com.fatigue.service.audit.AuditLogger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/**
 * 应用配置管理器
 *
 * <p>
 * 从项目根目录的 config.json 读取运行时参数， 支持配置热加载（调用 {@link #reload()} 即可重新读取文件）。
 * </p>
 *
 * <p>
 * 配置文件字段说明（JSON 嵌套结构）：
 * 
 * <pre>
 * camera.index      — 摄像头编号（默认 0）
 * model.path        — 人脸关键点模型文件路径（默认 models/face_mesh.onnx）
 * ear.threshold     — EAR 闭眼阈值（默认 0.2）
 * ear.closedFrames  — 连续闭眼帧数判定（默认 8）
 * window.size       — 疲劳指数滑窗大小（默认 90 帧）
 * fatigue.yellow    — 轻度疲劳阈值（默认 30）
 * fatigue.red       — 重度疲劳阈值（默认 60）
 * face.lostTimeout  — 人脸丢失超时帧数（默认 180）
 * </pre>
 *
 * <p>
 * 【樊】在 App 启动时调用 {@link #load()}，在"设置"面板中调用 {@link #reload()}。
 * </p>
 * <p>
 * 【李】各 Service 通过 {@link #getInstance()} 获取配置值。
 * </p>
 */
public class AppConfig {

    private static final Logger logger = LoggerFactory.getLogger(AppConfig.class);

    private static final String CONFIG_FILE = "config.json";
    private static AppConfig instance;

    /** 配置数据 — volatile 保证多线程可见性（读线程可能在 load/reload 期间读取） */
    private volatile JsonObject config;

    // ========== 默认值（public 供 SettingsDialog 恢复默认使用） ==========

    public static final int DEFAULT_CAMERA_INDEX = 0;
    public static final String DEFAULT_MODEL_PATH = "models/face_mesh.onnx";
    public static final double DEFAULT_EAR_THRESHOLD = 0.2;
    public static final int DEFAULT_EAR_CLOSED_FRAMES = 5;
    public static final int DEFAULT_WINDOW_SIZE = 45;
    public static final double DEFAULT_FATIGUE_YELLOW = 30.0;
    public static final double DEFAULT_FATIGUE_RED = 60.0;
    public static final int DEFAULT_FACE_LOST_TIMEOUT = 180; // ~12秒 at 15fps
    public static final String DEFAULT_ALARM_SOUND = "audio/beep.wav";

    /** 自动曝光运行时调整值（不持久化，由 AutoExposureService 每帧更新） */
    private volatile int autoExposureAdjustment = 0;

    private AppConfig() {
    }

    /**
     * 获取单例实例。
     */
    public static synchronized AppConfig getInstance() {
        if (instance == null) {
            instance = new AppConfig();
        }
        return instance;
    }

    /**
     * 从 config.json 文件加载配置。 如果文件不存在，使用默认值，并自动生成一份默认配置文件。
     */
    public void load() {
        Path configPath = Path.of(CONFIG_FILE);
        if (Files.exists(configPath)) {
            try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                config = JsonParser.parseReader(reader).getAsJsonObject();
                logger.info("配置已加载: {}", configPath.toAbsolutePath());
                AuditLogger.getInstance().log(AuditEvent.CONFIG_RELOAD, "path=" + configPath.toAbsolutePath());
            } catch (Exception e) {
                logger.error("读取配置文件失败，使用默认值", e);
                config = new JsonObject();
            }
        } else {
            logger.info("未找到配置文件，使用默认值，正在生成默认配置...");
            config = new JsonObject();
            generateDefaultConfig(configPath);
        }
    }

    /**
     * 热加载：重新从文件读取配置（运行时修改 config.json 后调用）。
     */
    public void reload() {
        config = null;
        load();
    }

    // ========== 配置项 getter ==========

    /** 摄像头编号 */
    public int getCameraIndex() {
        return getInt("camera", "index", DEFAULT_CAMERA_INDEX);
    }

    /** 摄像头亮度补偿（-100 ~ 100，0 为不调整）。自动曝光开启时叠加自动调整值 */
    public int getCameraBrightness() {
        int manual = getManualBrightness();
        int total = manual + autoExposureAdjustment;
        return Math.max(-100, Math.min(100, total));
    }

    /** 原始手动亮度值（不含自动曝光调整），用于设置面板显示 */
    public int getManualBrightness() {
        return getInt("camera", "brightness", 0);
    }

    /** 人脸关键点模型文件路径 */
    public String getModelPath() {
        return getString("model", "path", DEFAULT_MODEL_PATH);
    }

    /** EAR 闭眼阈值 */
    public double getEarThreshold() {
        return getDouble("ear", "threshold", DEFAULT_EAR_THRESHOLD);
    }

    /** 连续闭眼帧数（达到此值才算一次闭眼事件） */
    public int getEarClosedFrames() {
        return getInt("ear", "closedFrames", DEFAULT_EAR_CLOSED_FRAMES);
    }

    /** 滑窗大小（帧数） */
    public int getWindowSize() {
        return getInt("window", "size", DEFAULT_WINDOW_SIZE);
    }

    /** 轻度疲劳阈值 */
    public double getFatigueYellow() {
        return getDouble("fatigue", "yellow", DEFAULT_FATIGUE_YELLOW);
    }

    /** 重度疲劳阈值 */
    public double getFatigueRed() {
        return getDouble("fatigue", "red", DEFAULT_FATIGUE_RED);
    }

    /** 人脸丢失超时帧数（超过此帧数未检测到人脸则重置疲劳状态） */
    public int getFaceLostTimeout() {
        return getInt("face", "lostTimeout", DEFAULT_FACE_LOST_TIMEOUT);
    }

    /** 报警音效文件路径 */
    public String getAlarmSoundPath() {
        return getString("alarm", "sound", DEFAULT_ALARM_SOUND);
    }

    /** 报警音效截取开始时间（秒），-1 表示不截取 */
    public double getAlarmTrimStart() {
        return getDouble("alarm", "trimStart", -1.0);
    }

    /** 报警音效截取结束时间（秒），-1 表示不截取 */
    public double getAlarmTrimEnd() {
        return getDouble("alarm", "trimEnd", -1.0);
    }

    /**
     * 获取内置报警音效列表。 返回 Map，key 为显示名称，value 为 classpath 资源路径。
     */
    public static java.util.Map<String, String> getBuiltInAlarmSounds() {
        java.util.LinkedHashMap<String, String> sounds = new java.util.LinkedHashMap<>();
        sounds.put("短促蜂鸣（默认）", "audio/beep.wav");
        sounds.put("清脆铃声", "audio/chime.wav");
        sounds.put("紧急警报", "audio/alert.wav");
        sounds.put("温和叮声", "audio/ding.wav");
        return sounds;
    }

    // ========== 配置项 setter（供设置对话框使用） ==========

    /** 设置摄像头编号 */
    public void setCameraIndex(int val) {
        ensureGroup("camera").addProperty("index", val);
    }

    /** 设置摄像头亮度补偿（-100 ~ 100） */
    public void setCameraBrightness(int val) {
        ensureGroup("camera").addProperty("brightness", val);
    }

    /** 是否启用自动曝光 */
    public boolean isAutoExposureEnabled() {
        return getBoolean("camera", "autoExposure", true);
    }

    /** 设置是否启用自动曝光 */
    public void setAutoExposureEnabled(boolean val) {
        ensureGroup("camera").addProperty("autoExposure", val);
    }

    /** 设置自动曝光运行时调整值（由 AutoExposureService 每帧调用，不持久化） */
    public void setAutoExposureAdjustment(int val) {
        this.autoExposureAdjustment = val;
    }

    /** 获取自动曝光运行时调整值（供诊断日志使用） */
    public int getAutoExposureAdjustment() {
        return this.autoExposureAdjustment;
    }

    /** 设置人脸关键点模型文件路径 */
    public void setModelPath(String val) {
        ensureGroup("model").addProperty("path", val);
    }

    /** 设置 EAR 闭眼阈值 */
    public void setEarThreshold(double val) {
        ensureGroup("ear").addProperty("threshold", val);
    }

    /** 设置连续闭眼帧数 */
    public void setEarClosedFrames(int val) {
        ensureGroup("ear").addProperty("closedFrames", val);
    }

    /** 设置滑窗大小 */
    public void setWindowSize(int val) {
        ensureGroup("window").addProperty("size", val);
    }

    /** 设置轻度疲劳阈值 */
    public void setFatigueYellow(double val) {
        ensureGroup("fatigue").addProperty("yellow", val);
    }

    /** 设置重度疲劳阈值 */
    public void setFatigueRed(double val) {
        ensureGroup("fatigue").addProperty("red", val);
    }

    /** 设置人脸丢失超时帧数 */
    public void setFaceLostTimeout(int val) {
        ensureGroup("face").addProperty("lostTimeout", val);
    }

    /** 设置报警音效文件路径 */
    public void setAlarmSoundPath(String val) {
        ensureGroup("alarm").addProperty("sound", val);
    }

    /** 设置报警音效截取开始时间（秒） */
    public void setAlarmTrimStart(double val) {
        ensureGroup("alarm").addProperty("trimStart", val);
    }

    /** 设置报警音效截取结束时间（秒） */
    public void setAlarmTrimEnd(double val) {
        ensureGroup("alarm").addProperty("trimEnd", val);
    }

    /** 是否启用右下角弹窗通知 */
    public boolean isNotificationEnabled() {
        return getBoolean("notification", "enabled", true);
    }

    /** 设置是否启用右下角弹窗通知 */
    public void setNotificationEnabled(boolean val) {
        ensureGroup("notification").addProperty("enabled", val);
    }

    /**
     * 获取点击关闭按钮(×)时的行为。
     * 
     * @return "minimize_to_tray"=最小化到托盘, "exit"=直接退出, "ask"=每次询问
     */
    public String getCloseBehavior() {
        return getString("window", "closeBehavior", "ask");
    }

    /** 设置点击关闭按钮(×)时的行为 */
    public void setCloseBehavior(String val) {
        ensureGroup("window").addProperty("closeBehavior", val);
    }

    // ========== 视频文件配置 ==========

    /** 获取当前数据源："camera" 或 "video" */
    public String getCameraSource() {
        return getString("camera", "source", "camera");
    }

    /** 设置当前数据源 */
    public void setCameraSource(String val) {
        ensureGroup("camera").addProperty("source", val);
    }

    /** 获取视频文件路径 */
    public String getVideoPath() {
        return getString("camera", "videoPath", "");
    }

    /** 设置视频文件路径 */
    public void setVideoPath(String val) {
        ensureGroup("camera").addProperty("videoPath", val);
    }

    /** 是否循环播放视频 */
    public boolean isVideoLoop() {
        return getBoolean("camera", "videoLoop", true);
    }

    /** 设置是否循环播放视频 */
    public void setVideoLoop(boolean val) {
        ensureGroup("camera").addProperty("videoLoop", val);
    }

    // ========== UI 主题 ==========

    /** 获取当前主题名称 */
    public String getTheme() {
        return getString("ui", "theme", "DEFAULT");
    }

    /** 设置当前主题名称 */
    public void setTheme(String val) {
        ensureGroup("ui").addProperty("theme", val);
    }

    // ========== 云端智能体配置 ==========

    /** 是否启用云端智能体 */
    public boolean isAgentEnabled() {
        return getBoolean("agent", "enabled", false);
    }

    /** 设置是否启用云端智能体 */
    public void setAgentEnabled(boolean val) {
        ensureGroup("agent").addProperty("enabled", val);
    }

    /** 获取智能体 API Endpoint */
    public String getAgentEndpoint() {
        String val = getString("agent", "endpoint", "https://api.openai.com/v1/chat/completions");
        return val.isEmpty() ? "https://api.openai.com/v1/chat/completions" : val;
    }

    /** 设置智能体 API Endpoint */
    public void setAgentEndpoint(String val) {
        ensureGroup("agent").addProperty("endpoint", val);
    }

    /** 获取智能体 API Key（从 secrets.properties 读取） */
    public String getAgentApiKey() {
        // 优先从 secrets.properties 读取
        String secret = getSecret("agent.apiKey");
        if (secret != null && !secret.isEmpty()) {
            return secret;
        }
        // 回退到 config.json（不推荐，仅作兼容）
        return getString("agent", "apiKey", "");
    }

    /** 设置智能体 API Key（写入 secrets.properties） */
    public void setAgentApiKey(String val) {
        setSecret("agent.apiKey", val);
    }

    /** 获取智能体模型名称 */
    public String getAgentModel() {
        String val = getString("agent", "model", "gpt-3.5-turbo");
        return val.isEmpty() ? "gpt-3.5-turbo" : val;
    }

    /** 设置智能体模型名称 */
    public void setAgentModel(String val) {
        ensureGroup("agent").addProperty("model", val);
    }

    /** 获取智能体自定义提示词（追加到系统提示词末尾） */
    public String getAgentCustomPrompt() {
        return getString("agent", "customPrompt", "");
    }

    /** 设置智能体自定义提示词 */
    public void setAgentCustomPrompt(String val) {
        ensureGroup("agent").addProperty("customPrompt", val != null ? val : "");
    }

    /** 获取智能体请求 max_tokens */
    public int getAgentMaxTokens() {
        return getInt("agent", "maxTokens", 150);
    }

    /** 设置智能体请求 max_tokens */
    public void setAgentMaxTokens(int val) {
        ensureGroup("agent").addProperty("maxTokens", val);
    }

    /** 获取智能体请求 temperature */
    public double getAgentTemperature() {
        return getDouble("agent", "temperature", 0.5);
    }

    /** 设置智能体请求 temperature */
    public void setAgentTemperature(double val) {
        ensureGroup("agent").addProperty("temperature", val);
    }

    // ========== 管线配置（多人脸优化 v3） ==========

    /** 是否启用稳定 faceId 跨帧跟踪 */
    public boolean isStableFaceIdEnabled() {
        return getBoolean("pipeline", "stableFaceId", false);
    }

    public void setStableFaceIdEnabled(boolean val) {
        ensureGroup("pipeline").addProperty("stableFaceId", val);
    }

    /**
     * 是否启用逐脸 EAR 信号处理。
     * 强制依赖 stableFaceId：faceId=faceIndex（位置索引）时逐脸处理器 key 每帧错位，信号处理被污染。
     */
    public boolean isPerFaceEarEnabled() {
        return getBoolean("pipeline", "perFaceEar", false) && isStableFaceIdEnabled();
    }

    public void setPerFaceEarEnabled(boolean val) {
        ensureGroup("pipeline").addProperty("perFaceEar", val);
    }

    // ========== 数据库配置 ==========

    /** 是否启用数据库 */
    public boolean isDatabaseEnabled() {
        return getBoolean("database", "enabled", true);
    }

    /** 数据库 JDBC URL */
    public String getDatabaseUrl() {
        return getString("database", "url", "jdbc:postgresql://localhost:5432/fatigue");
    }

    /** 数据库用户名 */
    public String getDatabaseUser() {
        return getString("database", "user", "fatigue");
    }

    /** 数据库密码 */
    public String getDatabasePassword() {
        return getString("database", "password", "fatigue123");
    }

    /** 数据库连接池最大连接数 */
    public int getDatabaseMaxPoolSize() {
        return getInt("database", "maxPoolSize", 5);
    }

    /** 降级数据库 URL（H2 文件数据库，数据持久化） */
    public String getDatabaseFallbackUrl() {
        return getString("database", "fallbackUrl", "jdbc:h2:file:./data/fatigue;MODE=PostgreSQL");
    }

    /**
     * 将当前内存中的配置写入 config.json 文件。 setter 只修改内存，调用 save() 后才持久化到磁盘。
     */
    public void save() {
        if (config == null) {
            config = new JsonObject();
        }
        Path configPath = Path.of(CONFIG_FILE);
        try {
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(configPath, gson.toJson(config), StandardCharsets.UTF_8);
            logger.info("配置已保存: {}", configPath.toAbsolutePath());
            AuditLogger.getInstance().log(AuditEvent.CONFIG_SAVE, "path=" + configPath.toAbsolutePath());
        } catch (IOException e) {
            logger.error("保存配置失败", e);
        }
    }

    // ========== 内部工具方法 ==========

    private int getInt(String group, String key, int defaultValue) {
        try {
            if (config != null && config.has(group)) {
                JsonObject groupObj = config.getAsJsonObject(group);
                if (groupObj.has(key)) {
                    return groupObj.get(key).getAsInt();
                }
            }
        } catch (Exception e) {
            logger.warn("读取配置 {}.{} 失败，使用默认值: {}", group, key, defaultValue);
        }
        return defaultValue;
    }

    private double getDouble(String group, String key, double defaultValue) {
        try {
            if (config != null && config.has(group)) {
                JsonObject groupObj = config.getAsJsonObject(group);
                if (groupObj.has(key)) {
                    return groupObj.get(key).getAsDouble();
                }
            }
        } catch (Exception e) {
            logger.warn("读取配置 {}.{} 失败，使用默认值: {}", group, key, defaultValue);
        }
        return defaultValue;
    }

    private String getString(String group, String key, String defaultValue) {
        try {
            if (config != null && config.has(group)) {
                JsonObject groupObj = config.getAsJsonObject(group);
                if (groupObj.has(key)) {
                    return groupObj.get(key).getAsString();
                }
            }
        } catch (Exception e) {
            logger.warn("读取配置 {}.{} 失败，使用默认值: {}", group, key, defaultValue);
        }
        return defaultValue;
    }

    private boolean getBoolean(String group, String key, boolean defaultValue) {
        try {
            if (config != null && config.has(group)) {
                JsonObject groupObj = config.getAsJsonObject(group);
                if (groupObj.has(key)) {
                    return groupObj.get(key).getAsBoolean();
                }
            }
        } catch (Exception e) {
            logger.warn("读取配置 {}.{} 失败，使用默认值: {}", group, key, defaultValue);
        }
        return defaultValue;
    }

    /**
     * 确保指定分组存在，不存在则创建。
     */
    private JsonObject ensureGroup(String group) {
        if (config == null) {
            config = new JsonObject();
        }
        if (!config.has(group)) {
            config.add(group, new JsonObject());
        }
        return config.getAsJsonObject(group);
    }

    /**
     * 生成默认配置文件，方便首次运行时自动创建。
     */
    private void generateDefaultConfig(Path path) {
        JsonObject root = new JsonObject();

        // camera
        JsonObject camera = new JsonObject();
        camera.addProperty("index", DEFAULT_CAMERA_INDEX);
        camera.addProperty("brightness", 0);
        camera.addProperty("autoExposure", true);
        camera.addProperty("source", "camera");
        camera.addProperty("videoPath", "");
        camera.addProperty("videoLoop", true);
        root.add("camera", camera);

        // model
        JsonObject model = new JsonObject();
        model.addProperty("path", DEFAULT_MODEL_PATH);
        root.add("model", model);

        // ear
        JsonObject ear = new JsonObject();
        ear.addProperty("threshold", DEFAULT_EAR_THRESHOLD);
        ear.addProperty("closedFrames", DEFAULT_EAR_CLOSED_FRAMES);
        root.add("ear", ear);

        // window
        JsonObject window = new JsonObject();
        window.addProperty("size", DEFAULT_WINDOW_SIZE);
        window.addProperty("closeBehavior", "ask");
        root.add("window", window);

        // fatigue
        JsonObject fatigue = new JsonObject();
        fatigue.addProperty("yellow", DEFAULT_FATIGUE_YELLOW);
        fatigue.addProperty("red", DEFAULT_FATIGUE_RED);
        root.add("fatigue", fatigue);

        // face
        JsonObject face = new JsonObject();
        face.addProperty("lostTimeout", DEFAULT_FACE_LOST_TIMEOUT);
        root.add("face", face);

        // alarm
        JsonObject alarm = new JsonObject();
        alarm.addProperty("sound", DEFAULT_ALARM_SOUND);
        alarm.addProperty("trimStart", -1.0);
        alarm.addProperty("trimEnd", -1.0);
        root.add("alarm", alarm);

        // notification
        JsonObject notification = new JsonObject();
        notification.addProperty("enabled", true);
        root.add("notification", notification);

        // agent（默认关闭，配置留空不预填凭据）
        JsonObject agent = new JsonObject();
        agent.addProperty("enabled", false);
        agent.addProperty("endpoint", "");
        agent.addProperty("model", "");
        agent.addProperty("customPrompt", "");
        root.add("agent", agent);

        // ui（界面外观）
        JsonObject ui = new JsonObject();
        ui.addProperty("theme", "DEFAULT");
        root.add("ui", ui);

        // pipeline（检测管线特性开关，默认关闭以保持兼容）
        JsonObject pipeline = new JsonObject();
        pipeline.addProperty("stableFaceId", false);
        pipeline.addProperty("perFaceEar", false);
        root.add("pipeline", pipeline);

        // database（默认启用 PostgreSQL + H2 降级）
        // 密码与 docker-compose.yml 中 POSTGRES_PASSWORD 保持一致
        JsonObject database = new JsonObject();
        database.addProperty("enabled", true);
        database.addProperty("url", "jdbc:postgresql://localhost:5432/fatigue");
        database.addProperty("user", "fatigue");
        database.addProperty("password", "fatigue123");
        database.addProperty("maxPoolSize", 5);
        database.addProperty("fallbackUrl", "jdbc:h2:file:./data/fatigue;MODE=PostgreSQL");
        root.add("database", database);

        config = root;

        try {
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(path, gson.toJson(root), StandardCharsets.UTF_8);
            logger.info("已生成默认配置: {}", path.toAbsolutePath());
        } catch (IOException e) {
            logger.error("生成默认配置失败", e);
        }
    }

    // ========== secrets.properties 读写 ==========

    private static final String SECRETS_FILE = "secrets.properties";

    /**
     * 从 secrets.properties 读取指定键的值。
     */
    private String getSecret(String key) {
        Path secretsPath = Path.of(SECRETS_FILE);
        if (!Files.exists(secretsPath)) {
            return null;
        }
        try {
            java.util.Properties props = new java.util.Properties();
            try (java.io.Reader reader = Files.newBufferedReader(secretsPath, StandardCharsets.UTF_8)) {
                props.load(reader);
            }
            return props.getProperty(key);
        } catch (Exception e) {
            logger.error("读取 secrets.properties 失败", e);
            return null;
        }
    }

    /**
     * 向 secrets.properties 写入指定键的值。
     */
    private void setSecret(String key, String value) {
        Path secretsPath = Path.of(SECRETS_FILE);
        java.util.Properties props = new java.util.Properties();

        // 读取现有内容
        if (Files.exists(secretsPath)) {
            try (java.io.Reader reader = Files.newBufferedReader(secretsPath, StandardCharsets.UTF_8)) {
                props.load(reader);
            } catch (Exception e) {
                logger.error("读取 secrets.properties 失败", e);
            }
        }

        // 更新值
        if (value == null || value.isEmpty()) {
            props.remove(key);
        } else {
            props.setProperty(key, value);
        }

        // 写回文件
        try (java.io.Writer writer = Files.newBufferedWriter(secretsPath, StandardCharsets.UTF_8)) {
            props.store(writer, "云端智能体 API 配置（敏感信息，请勿提交到版本库）");
        } catch (Exception e) {
            logger.error("写入 secrets.properties 失败", e);
        }
    }
}
