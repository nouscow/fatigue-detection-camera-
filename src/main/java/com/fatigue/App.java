package com.fatigue;

import com.fatigue.controller.MainController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

/**
 * 应用入口 — 人物疲劳监测摄像头
 *
 * <p>启动 JavaFX 应用，加载 FXML 布局，显示主窗口。</p>
 *
 * <p>【樊】此类一般不需要修改，除非需要添加启动画面（SplashScreen）等。</p>
 *
 * <p>启动方式：
 * <ul>
 *   <li>IDE：直接运行此类的 main 方法</li>
 *   <li>Maven：{@code mvn javafx:run}</li>
 *   <li>打包后：{@code java -jar fatigue-detection-camera.jar}</li>
 * </ul>
 */
public class App extends Application {

    /** 持有 Controller 引用，用于关闭时清理资源 */
    private MainController controller;

    @Override
    public void start(Stage primaryStage) throws Exception {
        // 加载 FXML 布局（控制器会自动实例化并调用 initialize）
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main.fxml"));
        Parent root = loader.load();
        controller = loader.getController();

        // 创建场景
        Scene scene = new Scene(root, 1280, 720); // 720p 窗口
        scene.getStylesheets().add(getClass().getResource("/css/style.css").toExternalForm());

        // 配置窗口
        primaryStage.setTitle("人物疲劳监测摄像头 · 璃月星夜");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(1000);
        primaryStage.setMinHeight(600);

        // 设置窗口图标
        primaryStage.getIcons().add(new Image(getClass().getResourceAsStream("/images/icon.png")));

        primaryStage.show();
        System.out.println("[App] 应用已启动");
    }

    @Override
    public void stop() {
        // 应用关闭时清理资源（停止摄像头、释放模型）
        if (controller != null) {
            controller.shutdown();
        }
        System.out.println("[App] 应用已关闭");
    }

    /**
     * main 方法 — JavaFX 启动入口。
     *
     * <p>注意：如果使用 Maven javafx:run 启动，此方法可以不写。
     * 但保留它可以方便直接在 IDE 中右键运行。</p>
     */
    public static void main(String[] args) {
        launch(args);
    }
}
