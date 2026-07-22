package com.fatigue.model;

/**
 * 人脸质量等级枚举
 *
 * <p>
 * 用于标记检测到的人脸关键点数据的可靠程度， 贯穿 FaceDetector → EarCalculator → MainController →
 * FatigueJudge 整条管线， 使下游模块能够根据质量做出不同的处理决策。
 * </p>
 */
public enum FaceQuality {
    /** 双眼可见，关键点分布正常 — 最高质量 */
    HIGH,

    /** 单眼可见或轻微遮挡 — 中等质量，EAR 仍可使用但需谨慎 */
    MEDIUM,

    /** 严重遮挡/侧脸/边缘裁剪 — 低质量，EAR 不可靠 */
    LOW,

    /** 关键点坍塌，不可用 — 应直接丢弃 */
    INVALID
}
