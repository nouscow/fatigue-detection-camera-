package com.fatigue.config;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/**
 * 应用配置管理器
 *
 * <p>从项目根目录的 config.properties 读取运行时参数，
 * 支持配置热加载（调用 {@link #reload()} 即可重新读取文件）。</p>
 *
 * <p>配置文件字段说明：
 * <pre>
 * camera.index      — 摄像头编号（默认 0）
 * ear.threshold     — EAR 闭眼阈值（默认 0.2）
 * ear.closed.frames — 连续闭眼帧数判定（默认 8）
 * window.size       — 疲劳指数滑窗大小（默认 90 帧）
 * fatigue.yellow    — 轻度疲劳阈值（默认 30）
 * fatigue.red       — 重度疲劳阈值（默认 60）
 * </pre>
 *
 * <p>【樊】在 App 启动时调用 {@link #load()}，在"设置"面板中调用 {@link #reload()}。</p>
 * <p>【李】各 Service 通过 {@link #getInstance()} 获取配置值。</p>
 */
public class AppConfig {

    private static final String CONFIG_FILE = "config.properties";
    private static AppConfig instance;

    private final Properties props = new Properties();

    // ========== 默认值 ==========

    private static final int DEFAULT_CAMERA_INDEX = 0;
    private static final double DEFAULT_EAR_THRESHOLD = 0.2;
    private static final int DEFAULT_EAR_CLOSED_FRAMES = 8;
    private static final int DEFAULT_WINDOW_SIZE = 90;
    private static final double DEFAULT_FATIGUE_YELLOW = 30.0;
    private static final double DEFAULT_FATIGUE_RED = 60.0;
    private static final int DEFAULT_FACE_LOST_TIMEOUT = 180; // ~12秒 at 15fps

    private AppConfig() {}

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
     * 从 config.properties 文件加载配置。
     * 如果文件不存在，使用默认值，并自动生成一份默认配置文件。
     */
    public void load() {
        Path configPath = Path.of(CONFIG_FILE);
        if (Files.exists(configPath)) {
            try (InputStream in = Files.newInputStream(configPath)) {
                props.load(in);
                System.out.println("[AppConfig] 配置已加载: " + configPath.toAbsolutePath());
            } catch (IOException e) {
                System.err.println("[AppConfig] 读取配置文件失败，使用默认值: " + e.getMessage());
            }
        } else {
            System.out.println("[AppConfig] 未找到配置文件，使用默认值，正在生成默认配置...");
            generateDefaultConfig(configPath);
        }
    }

    /**
     * 热加载：重新从文件读取配置（运行时修改 config.properties 后调用）。
     */
    public void reload() {
        props.clear();
        load();
    }

    // ========== 配置项 getter ==========

    /** 摄像头编号 */
    public int getCameraIndex() {
        return getInt("camera.index", DEFAULT_CAMERA_INDEX);
    }

    /** EAR 闭眼阈值 */
    public double getEarThreshold() {
        return getDouble("ear.threshold", DEFAULT_EAR_THRESHOLD);
    }

    /** 连续闭眼帧数（达到此值才算一次闭眼事件） */
    public int getEarClosedFrames() {
        return getInt("ear.closed.frames", DEFAULT_EAR_CLOSED_FRAMES);
    }

    /** 滑窗大小（帧数） */
    public int getWindowSize() {
        return getInt("window.size", DEFAULT_WINDOW_SIZE);
    }

    /** 轻度疲劳阈值 */
    public double getFatigueYellow() {
        return getDouble("fatigue.yellow", DEFAULT_FATIGUE_YELLOW);
    }

    /** 重度疲劳阈值 */
    public double getFatigueRed() {
        return getDouble("fatigue.red", DEFAULT_FATIGUE_RED);
    }

    /** 人脸丢失超时帧数（超过此帧数未检测到人脸则重置疲劳状态） */
    public int getFaceLostTimeout() {
        return getInt("face.lost.timeout", DEFAULT_FACE_LOST_TIMEOUT);
    }

    // ========== 内部工具方法 ==========

    private int getInt(String key, int defaultValue) {
        String val = props.getProperty(key);
        if (val == null) return defaultValue;
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private double getDouble(String key, double defaultValue) {
        String val = props.getProperty(key);
        if (val == null) return defaultValue;
        try {
            return Double.parseDouble(val.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /**
     * 生成默认配置文件，方便首次运行时自动创建。
     */
    private void generateDefaultConfig(Path path) {
        String defaultContent = """
                # 摄像头编号（默认 0，即系统默认摄像头）
                camera.index=0
                
                # EAR 闭眼阈值（低于此值视为闭眼）
                ear.threshold=0.2
                
                # 闭眼持续帧数（连续多少帧判定为闭眼事件）
                ear.closed.frames=8
                
                # 滑窗大小（帧数，用于计算疲劳指数）
                window.size=90
                
                # 轻度疲劳阈值（疲劳指数 >= 此值 → 黄色预警）
                fatigue.yellow=30
                
                # 重度疲劳阈值（疲劳指数 >= 此值 → 红色报警）
                fatigue.red=60
                
                # 人脸丢失超时帧数（超过此帧数未检测到人脸则重置疲劳状态，默认 180 ≈ 12秒）
                face.lost.timeout=180
                """;
        try {
            Files.writeString(path, defaultContent);
            System.out.println("[AppConfig] 已生成默认配置: " + path.toAbsolutePath());
        } catch (IOException e) {
            System.err.println("[AppConfig] 生成默认配置失败: " + e.getMessage());
        }
    }
}
