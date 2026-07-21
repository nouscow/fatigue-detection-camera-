package com.fatigue.model;

/**
 * 遮挡提示状态枚举
 *
 * <p>
 * 用于区分"无脸"和"有脸但被遮挡"两种场景，在 UI 层显示不同的提示文案。
 * </p>
 */
public enum OcclusionHint {

    /** 无遮挡 — 正常检测 */
    NONE(""),

    /** 完全无脸 — 人不在画面内 */
    NO_FACE("未检测到人脸，请正对摄像头"),

    /** 有脸但眼睛区域被遮挡 */
    EYES_OCCLUDED("请勿遮挡人脸"),

    /** 检测质量低（边缘裁剪/侧脸严重） */
    LOW_QUALITY("请调整面部角度"),

    /** 人脸角度过大（>25°偏转/俯仰），检测器无法稳定跟踪 */
    FACE_ANGLE_TOO_LARGE("请正面朝向摄像头");

    private final String message;

    OcclusionHint(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
