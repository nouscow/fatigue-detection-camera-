/**
 * Java 模块描述符 — 使项目成为正式命名模块
 *
 * <p>
 * 解决 JavaFX "Unsupported JavaFX configuration: classes were loaded from
 * 'unnamed module'" 警告。没有此文件时，JavaFX 始终从 classpath（unnamed module）
 * 加载，PlatformImpl.startup() 会发出警告。
 * </p>
 *
 * <p>
 * 添加此文件后，JavaFX 依赖通过 module path 加载为命名模块，警告消失。
 * </p>
 *
 * <p>
 * 注意：opens 指令允许 FXML 注入和 Gson 反射序列化访问私有成员。
 * </p>
 */
module com.fatigue {

    // JavaFX 模块（通过 module path 加载，消除 unnamed module 警告）
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.media;
    requires javafx.graphics;

    // JDK 标准模块
    requires java.desktop; // AWT/Swing（系统托盘）+ javax.sound（提示音）
    requires java.net.http; // HTTP 客户端（Agent API 调用）

    // 第三方库（classpath 上的自动模块或普通 jar）
    requires com.google.gson;
    requires com.microsoft.onnxruntime;
    requires org.bytedeco.javacv;
    requires org.bytedeco.opencv;
    requires com.zaxxer.hikari;
    requires java.sql;
    requires org.postgresql.jdbc;
    requires com.h2database;

    // 日志框架（SLF4J 门面 + Logback 实现）
    requires org.slf4j;

    // App 类（JavaFX LauncherImpl 需要反射构造 Application 实例）
    exports com.fatigue to javafx.graphics, javafx.fxml;
    opens com.fatigue to javafx.graphics, javafx.fxml;

    // FXML 控制器注入需要反射访问
    opens com.fatigue.controller to javafx.fxml;

    // Gson 序列化/反序列化需要反射访问私有字段
    opens com.fatigue.config;
    opens com.fatigue.model;

    // 数据库实体类（Gson / HikariCP 反射）
    opens com.fatigue.db;
    opens com.fatigue.db.entity;

    // 服务层（可能被反射或代理访问）
    opens com.fatigue.service;
    opens com.fatigue.service.pipeline;
    opens com.fatigue.service.lifecycle;
    opens com.fatigue.service.alarm;
    opens com.fatigue.service.detection;
    opens com.fatigue.service.agent;
    opens com.fatigue.service.audit;
    opens com.fatigue.util;
    opens com.fatigue.tools;
    opens com.fatigue.exception;

    // 导出扩展点接口供外部插件使用
    exports com.fatigue.service.lifecycle;
    exports com.fatigue.service.alarm;
    exports com.fatigue.service.detection;
    exports com.fatigue.service.agent;
}
