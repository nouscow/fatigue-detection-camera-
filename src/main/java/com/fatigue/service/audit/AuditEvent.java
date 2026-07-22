package com.fatigue.service.audit;

/**
 * 审计事件类型枚举 — 定义所有可审计的系统事件。
 *
 * <p>
 * 每个事件类型包含：
 * <ul>
 * <li>code: 事件代码（用于日志过滤和统计）</li>
 * <li>description: 事件描述（用于日志输出）</li>
 * </ul>
 * </p>
 *
 * <p>
 * 事件分类：
 * <ul>
 * <li>APPLICATION_*: 应用生命周期事件</li>
 * <li>SESSION_*: 监测会话事件</li>
 * <li>CONFIG_*: 配置变更事件</li>
 * <li>CAMERA_*: 摄像头操作事件</li>
 * <li>FACE_*: 人脸识别/注册事件</li>
 * <li>THEME_*: 主题切换事件</li>
 * <li>SERVICE_*: 服务生命周期事件</li>
 * <li>DATA_*: 数据操作事件</li>
 * </ul>
 * </p>
 */
public enum AuditEvent {

    // ========== 应用生命周期 ==========
    APP_START("APP-001", "应用启动"),
    APP_SHUTDOWN("APP-002", "应用关闭"),

    // ========== 监测会话 ==========
    SESSION_START("SESSION-001", "监测会话启动"),
    SESSION_END("SESSION-002", "监测会话结束"),

    // ========== 配置变更 ==========
    CONFIG_CHANGE("CONFIG-001", "配置变更"),
    CONFIG_SAVE("CONFIG-002", "配置保存"),
    CONFIG_RELOAD("CONFIG-003", "配置重载"),

    // ========== 摄像头操作 ==========
    CAMERA_START("CAMERA-001", "摄像头启动"),
    CAMERA_STOP("CAMERA-002", "摄像头停止"),
    CAMERA_SWITCH("CAMERA-003", "摄像头切换"),

    // ========== 人脸识别/注册 ==========
    FACE_REGISTERED("FACE-001", "人脸注册"),
    FACE_REMOVED("FACE-002", "人脸特征删除"),
    PERSON_IDENTIFIED("FACE-003", "人员识别"),

    // ========== 主题切换 ==========
    THEME_CHANGE("THEME-001", "主题切换"),

    // ========== 服务生命周期 ==========
    SERVICE_START("SERVICE-001", "服务启动"),
    SERVICE_STOP("SERVICE-002", "服务停止"),
    SERVICE_RESET("SERVICE-003", "服务重置"),

    // ========== 数据操作 ==========
    DATA_EXPORT("DATA-001", "数据导出"),
    DATA_IMPORT("DATA-002", "数据导入"),
    DATA_DELETE("DATA-003", "数据删除");

    private final String code;
    private final String description;

    AuditEvent(String code, String description) {
        this.code = code;
        this.description = description;
    }

    /**
     * 获取事件代码。
     *
     * @return 事件代码（如 "SESSION-001"）
     */
    public String getCode() {
        return code;
    }

    /**
     * 获取事件描述。
     *
     * @return 事件描述（如 "监测会话启动"）
     */
    public String getDescription() {
        return description;
    }

    /**
     * 获取格式化的事件标识（代码 + 描述）。
     *
     * @return 格式化字符串（如 "[SESSION-001] 监测会话启动"）
     */
    public String getLabel() {
        return "[" + code + "] " + description;
    }
}
