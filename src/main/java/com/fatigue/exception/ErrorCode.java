package com.fatigue.exception;

/**
 * 业务错误码枚举 — 结构化异常分类
 *
 * <p>
 * 命名规范：{@code {模块}_{错误类型}}，用于日志定位和用户提示。
 * </p>
 *
 * <p>
 * 【樊】新增错误模块时在此枚举末尾追加即可，description 为中文默认提示。
 * </p>
 */
public enum ErrorCode {

    // ========== 摄像头模块 ==========
    /** 摄像头启动失败 */
    CAMERA_OPEN_FAILED("摄像头启动失败"),
    /** 摄像头帧处理异常 */
    CAMERA_FRAME_ERROR("摄像头帧处理异常"),
    /** 摄像头不可用 */
    CAMERA_NOT_AVAILABLE("摄像头不可用"),

    // ========== 模型模块 ==========
    /** 模型加载失败 */
    MODEL_LOAD_FAILED("模型加载失败"),
    /** 模型推理异常 */
    MODEL_INFERENCE_ERROR("模型推理异常"),

    // ========== 检测管线 ==========
    /** 检测管线异常 */
    DETECTION_PIPELINE_ERROR("检测管线异常"),
    /** EAR 计算异常 */
    EAR_CALCULATION_ERROR("EAR计算异常"),

    // ========== 人脸识别 ==========
    /** 特征提取失败 */
    RECOGNITION_EXTRACT_ERROR("特征提取失败"),
    /** 人脸比对失败 */
    RECOGNITION_IDENTIFY_ERROR("人脸比对失败"),

    // ========== 数据库 ==========
    /** 数据库连接失败 */
    DATABASE_CONNECT_FAILED("数据库连接失败"),
    /** 数据库查询异常 */
    DATABASE_QUERY_ERROR("数据库查询异常"),
    /** 数据库保存异常 */
    DATABASE_SAVE_ERROR("数据库保存异常"),

    // ========== 配置 ==========
    /** 配置加载失败 */
    CONFIG_LOAD_FAILED("配置加载失败"),
    /** 配置解析异常 */
    CONFIG_PARSE_ERROR("配置解析异常"),
    /** 配置保存失败 */
    CONFIG_SAVE_ERROR("配置保存失败"),

    // ========== 智能体 ==========
    /** 智能体 API 调用失败 */
    AGENT_API_ERROR("智能体API调用失败"),
    /** 智能体请求超时 */
    AGENT_TIMEOUT("智能体请求超时"),

    // ========== 视频文件 ==========
    /** 视频文件加载失败 */
    VIDEO_LOAD_FAILED("视频文件加载失败"),
    /** 视频播放异常 */
    VIDEO_PLAYBACK_ERROR("视频播放异常"),

    // ========== 通用 ==========
    /** 未知错误 */
    UNKNOWN_ERROR("未知错误");

    private final String description;

    ErrorCode(String description) {
        this.description = description;
    }

    /**
     * 获取错误码的中文描述。
     */
    public String getDescription() {
        return description;
    }
}
