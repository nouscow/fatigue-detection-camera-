package com.fatigue.exception;

/**
 * 业务异常基类 — 携带结构化错误码
 *
 * <p>
 * 所有业务模块抛出的异常应使用此类（或继承此类）， 便于上层统一按 ErrorCode 分类处理和展示用户友好提示。
 * </p>
 *
 * <p>
 * 使用示例：
 * 
 * <pre>
 * throw new BusinessException(ErrorCode.CAMERA_OPEN_FAILED, e);
 * throw new BusinessException(ErrorCode.CONFIG_PARSE_ERROR, "config.json 格式错误", e);
 * </pre>
 * </p>
 *
 * <p>
 * 【樊】捕获时可根据 errorCode 决定降级策略或用户提示内容。
 * </p>
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getDescription());
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, Throwable cause) {
        super(errorCode.getDescription(), cause);
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    /**
     * 获取结构化错误码。
     */
    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
