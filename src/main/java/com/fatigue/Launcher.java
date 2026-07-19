package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.util.ModelFileManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 应用启动器 — 解决 JavaFX 11+ "缺少 JavaFX 运行时组件" 的问题
 *
 * <p>
 * JavaFX 11+ 将 JavaFX 从 JDK 中剥离为独立模块。 当 main() 方法所在的类同时 extends Application 时，
 * JVM 会在 Application.launch() 中检查 JavaFX 模块是否在 module-path 上， 如果不在就会报 "Error:
 * JavaFX runtime components are missing"。
 * </p>
 *
 * <p>
 * 解决方案：用一个不继承 Application 的类作为入口， 间接调用 App.main() → Application.launch()。
 * </p>
 *
 * <p>
 * 启动顺序：
 * <ol>
 * <li>加载配置（config.json，不存在则自动生成完整默认配置）</li>
 * <li>初始化模型文件管理器（创建 models/ 目录，网络可用时自动下载模型）</li>
 * <li>启动 JavaFX 应用</li>
 * </ol>
 * </p>
 *
 * <p>
 * 【樊】此类不需要修改。IDE 中运行项目时选择此类作为 Main Class。
 * </p>
 */
public class Launcher {

    private static final Logger logger = LoggerFactory.getLogger(Launcher.class);

    public static void main(String[] args) {
        // 1. 加载配置（首次运行自动生成包含 database/notification/agent 等完整配置段的 config.json）
        AppConfig.getInstance().load();
        logger.info("配置加载完成");

        // 2. 初始化模型文件管理器（异步，不阻塞主线程）
        // - 创建 models/ 目录（如不存在）
        // - 检测网络连通性
        // - 网络可用时自动下载 face_mesh.onnx / arcface.onnx / haarcascade XML
        // - 网络不可用时跳过，应用降级运行（检测功能不可用，但不崩溃）
        ModelFileManager modelFileManager = new ModelFileManager();
        modelFileManager.initialize(() -> {
            logger.info("模型初始化完成");
        });

        // 3. 启动 JavaFX 应用
        App.main(args);
    }
}
