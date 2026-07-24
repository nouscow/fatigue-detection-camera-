package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.util.ModelFileManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.ServerSocket;
import java.io.IOException;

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
 * <li>单例检查（通过 ServerSocket 端口锁，防止多实例抢摄像头）</li>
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

    /** 单例锁端口号（仅绑定 localhost，不暴露到外网） */
    private static final int SINGLETON_PORT = 52801;

    /** 单例锁 Socket（必须保持引用，否则会被 GC 回收导致端口释放） */
    private static ServerSocket singletonLockSocket;

    /** 模型文件管理器实例（供 MainController 等待异步下载完成） */
    private static ModelFileManager modelFileManager;

    public static ModelFileManager getModelFileManager() {
        return modelFileManager;
    }

    public static void main(String[] args) {
        // 0. 单例检查：通过绑定本地端口确保同一系统只运行一个实例
        try {
            singletonLockSocket = new ServerSocket(SINGLETON_PORT, 0,
                    java.net.InetAddress.getByName("127.0.0.1"));
            // 保持引用不关闭 — 进程结束时自动释放
        } catch (IOException e) {
            logger.warn("检测到已有实例在运行（端口 {} 被占用），退出", SINGLETON_PORT);
            javax.swing.JOptionPane.showMessageDialog(null,
                    "疲劳监测系统已在运行中，请勿重复启动。",
                    "提示", javax.swing.JOptionPane.WARNING_MESSAGE);
            System.exit(0);
            return;
        }

        // 1. 加载配置（首次运行自动生成包含 database/notification/agent 等完整配置段的 config.json）
        AppConfig.getInstance().load();
        logger.info("配置加载完成");

        // 2. 初始化模型文件管理器（异步，不阻塞主线程）
        // - 创建 models/ 目录（如不存在）
        // - 检测网络连通性
        // - 网络可用时自动下载 scrfd_500m.onnx（主区域检测器）/ face_mesh.onnx / arcface.onnx / haarcascade XML
        // - 网络不可用时跳过，应用降级运行（检测功能不可用，但不崩溃）
        modelFileManager = new ModelFileManager();
        modelFileManager.initialize(() -> {
            logger.info("模型初始化完成");
        });

        // 3. 启动 JavaFX 应用
        App.main(args);
    }
}
