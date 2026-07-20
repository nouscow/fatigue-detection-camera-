package com.fatigue;

import com.fatigue.controller.MainController;
import com.fatigue.controller.SystemTrayManager;
import com.fatigue.service.audit.AuditEvent;
import com.fatigue.service.audit.AuditLogger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

/**
 * 应用入口 — 人物疲劳监测摄像头
 *
 * <p>
 * 启动 JavaFX 应用，加载 FXML 布局，显示主窗口。 支持最小化到系统托盘后台运行。
 * </p>
 *
 * <p>
 * 【樊】此类一般不需要修改，除非需要添加启动画面（SplashScreen）等。
 * </p>
 *
 * <p>
 * 启动方式：
 * <ul>
 * <li>IDE：直接运行此类的 main 方法</li>
 * <li>Maven：{@code mvn javafx:run}</li>
 * <li>打包后：{@code java -jar fatigue-detection-camera.jar}</li>
 * </ul>
 */
public class App extends Application {

    private static final Logger logger = LoggerFactory.getLogger(App.class);

    /** 持有 Controller 引用，用于关闭时清理资源 */
    private MainController controller;

    /** 系统托盘管理器 */
    private SystemTrayManager trayManager;

    /** 主窗口引用 */
    private Stage primaryStage;

    @Override
    public void start(Stage primaryStage) throws Exception {
        this.primaryStage = primaryStage;

        // 加载 FXML 布局（控制器会自动实例化并调用 initialize）
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main.fxml"));
        Parent root = loader.load();
        controller = loader.getController();

        // 创建场景
        Scene scene = new Scene(root, 1280, 720); // 720p 窗口
        scene.getStylesheets().add(getClass().getResource("/css/style.css").toExternalForm());

        // 配置窗口
        primaryStage.setTitle("人物疲劳监测系统");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(1000);
        primaryStage.setMinHeight(600);

        // 注册 Scene 到 ThemeManager，使主题切换生效
        com.fatigue.config.ThemeManager.getInstance().registerScene(scene);

        // 设置窗口图标
        primaryStage.getIcons().add(new Image(getClass().getResourceAsStream("/images/icon.png")));

        // 初始化系统托盘
        if (SystemTrayManager.isSupported()) {
            // 关键：禁止 JavaFX 在没有可见窗口时自动退出（否则 hideToTray 后进程直接结束）
            Platform.setImplicitExit(false);

            trayManager = new SystemTrayManager(primaryStage, () -> {
                // 托盘"暂停/继续监测"回调 → 触发控制器的切换按钮
                if (controller != null) {
                    controller.onToggleMonitor();
                }
            });
            trayManager.install();

            // 窗口关闭按钮 → 根据设置决定行为
            primaryStage.setOnCloseRequest(event -> {
                event.consume();
                handleCloseRequest();
            });
        }

        primaryStage.show();
        logger.info("应用已启动");
        AuditLogger.getInstance().log(AuditEvent.APP_START);
    }

    /**
     * 处理窗口关闭请求，根据配置决定行为。
     */
    private void handleCloseRequest() {
        String closeBehavior = com.fatigue.config.AppConfig.getInstance().getCloseBehavior();

        switch (closeBehavior) {
            case "minimize_to_tray" :
                // 最小化到托盘
                trayManager.hideToTray();
                break;

            case "exit" :
                // 直接退出
                Platform.exit();
                break;

            case "ask" :
            default :
                // 弹出对话框询问
                showCloseDialog();
                break;
        }
    }

    /**
     * 显示关闭行为选择对话框。
     */
    private void showCloseDialog() {
        javafx.scene.control.Dialog<javafx.scene.control.ButtonType> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("关闭应用");
        dialog.setHeaderText("请选择关闭行为");

        javafx.scene.control.ButtonType minimizeBtn = new javafx.scene.control.ButtonType("最小化到托盘");
        javafx.scene.control.ButtonType exitBtn = new javafx.scene.control.ButtonType("直接退出");
        javafx.scene.control.ButtonType cancelBtn = new javafx.scene.control.ButtonType("取消",
                javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);

        dialog.getDialogPane().getButtonTypes().addAll(minimizeBtn, exitBtn, cancelBtn);
        dialog.getDialogPane().getStylesheets()
                .add(getClass().getResource("/css/style.css").toExternalForm());
        String themeUrl = com.fatigue.config.ThemeManager.getInstance().getCurrentTheme().getStylesheetUrl();
        if (themeUrl != null) {
            dialog.getDialogPane().getStylesheets().add(themeUrl);
        }

        dialog.setResultConverter(btn -> {
            if (btn == minimizeBtn) {
                trayManager.hideToTray();
            } else if (btn == exitBtn) {
                Platform.exit();
            }
            return btn;
        });

        dialog.showAndWait();
    }

    @Override
    public void stop() {
        // 移除托盘图标
        if (trayManager != null) {
            trayManager.remove();
        }
        // 应用关闭时清理资源（停止摄像头、释放模型）
        if (controller != null) {
            controller.shutdown();
        }
        logger.info("应用已关闭");
        AuditLogger.getInstance().log(AuditEvent.APP_SHUTDOWN);
    }

    /**
     * main 方法 — JavaFX 启动入口。
     *
     * <p>
     * 注意：如果使用 Maven javafx:run 启动，此方法可以不写。 但保留它可以方便直接在 IDE 中右键运行。
     * </p>
     */
    public static void main(String[] args) {
        launch(args);
    }
}
