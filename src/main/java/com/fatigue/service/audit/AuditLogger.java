package com.fatigue.service.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 审计日志服务 — 记录用户操作、配置变更、会话启动等关键事件。
 *
 * <p>
 * 核心职责：
 * <ul>
 * <li>提供统一的审计日志记录 API</li>
 * <li>支持事件类型 + 附加信息的结构化日志</li>
 * <li>日志输出到独立的 audit.log 文件（通过 Logback 配置）</li>
 * </ul>
 * </p>
 *
 * <p>
 * 使用方式：
 * 
 * <pre>
 *   AuditLogger.getInstance().log(AuditEvent.SESSION_START, "sessionId=123");
 *   AuditLogger.getInstance().log(AuditEvent.CONFIG_CHANGE, "camera.index: 0 -> 1");
 * </pre>
 * </p>
 *
 * <p>
 * 日志格式：
 * 
 * <pre>
 *   2026-07-19 20:00:00.000 [main] INFO  AuditLogger - [SESSION-001] 监测会话启动 | sessionId=123
 * </pre>
 * </p>
 *
 * <p>
 * 【设计原则】
 * <ul>
 * <li>单例模式：全局唯一实例，避免重复创建 Logger</li>
 * <li>无状态设计：所有状态通过参数传入，线程安全</li>
 * <li>最小侵入：仅记录必要信息，不影响业务逻辑性能</li>
 * </ul>
 * </p>
 */
public class AuditLogger {

    /** 单例实例 */
    private static volatile AuditLogger instance;

    /** 专用 Logger（输出到 audit.log） */
    private static final Logger logger = LoggerFactory.getLogger(AuditLogger.class);

    /** 时间格式化器 */
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private AuditLogger() {
    }

    /**
     * 获取单例实例。
     *
     * @return AuditLogger 实例
     */
    public static AuditLogger getInstance() {
        if (instance == null) {
            synchronized (AuditLogger.class) {
                if (instance == null) {
                    instance = new AuditLogger();
                }
            }
        }
        return instance;
    }

    /**
     * 记录审计事件（无附加信息）。
     *
     * @param event
     *            审计事件类型
     */
    public void log(AuditEvent event) {
        log(event, (String) null);
    }

    /**
     * 记录审计事件（带附加信息）。
     *
     * @param event
     *            审计事件类型
     * @param detail
     *            附加信息（如 "sessionId=123"、"camera.index: 0 -> 1"）
     */
    public void log(AuditEvent event, String detail) {
        StringBuilder sb = new StringBuilder();
        sb.append(event.getLabel());
        if (detail != null && !detail.isEmpty()) {
            sb.append(" | ").append(detail);
        }
        logger.info(sb.toString());
    }

    /**
     * 记录审计事件（带结构化参数）。
     *
     * @param event
     *            审计事件类型
     * @param key
     *            参数名
     * @param value
     *            参数值
     */
    public void log(AuditEvent event, String key, String value) {
        log(event, key + "=" + value);
    }

    /**
     * 记录审计事件（带多个结构化参数）。
     *
     * @param event
     *            审计事件类型
     * @param key1
     *            参数名1
     * @param value1
     *            参数值1
     * @param key2
     *            参数名2
     * @param value2
     *            参数值2
     */
    public void log(AuditEvent event, String key1, String value1, String key2, String value2) {
        log(event, key1 + "=" + value1 + ", " + key2 + "=" + value2);
    }

    /**
     * 记录审计事件（带变更前后值）。
     *
     * <p>
     * 适用于配置变更、主题切换等场景，格式：
     * 
     * <pre>
     *   [CONFIG-001] 配置变更 | camera.index: 0 -> 1
     * </pre>
     * </p>
     *
     * @param event
     *            审计事件类型
     * @param field
     *            变更字段名
     * @param oldValue
     *            旧值
     * @param newValue
     *            新值
     */
    public void logChange(AuditEvent event, String field, String oldValue, String newValue) {
        log(event, field + ": " + oldValue + " -> " + newValue);
    }

    /**
     * 记录审计事件（带异常信息）。
     *
     * <p>
     * 适用于操作失败场景，格式：
     * 
     * <pre>
     *   [SESSION-001] 监测会话启动 | failed, error=Database connection refused
     * </pre>
     * </p>
     *
     * @param event
     *            审计事件类型
     * @param error
     *            异常信息
     */
    public void logError(AuditEvent event, String error) {
        log(event, "failed, error=" + error);
    }

    /**
     * 记录审计事件（带异常对象）。
     *
     * @param event
     *            审计事件类型
     * @param e
     *            异常对象
     */
    public void logError(AuditEvent event, Exception e) {
        logError(event, e.getMessage());
    }

    /**
     * 获取当前时间戳（格式化字符串）。
     *
     * @return 格式化的时间戳
     */
    public static String now() {
        return LocalDateTime.now().format(TIME_FMT);
    }
}
