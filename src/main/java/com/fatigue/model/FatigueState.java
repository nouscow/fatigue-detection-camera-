package com.fatigue.model;

/**
 * 疲劳状态枚举
 *
 * <p>根据疲劳指数（fatigueIndex）划分为三个等级，
 * 对应不同的 UI 表现（颜色、预警行为）。</p>
 *
 * <p>阈值可在 config.json 中调整：
 * <ul>
 *   <li>fatigue.yellow — NORMAL → YELLOW 的分界值（默认 30）</li>
 *   <li>fatigue.red    — YELLOW → RED 的分界值（默认 60）</li>
 * </ul>
 *
 * <p>【樊】在 MainController 中根据此枚举切换仪表盘颜色和预警动画。</p>
 * <p>【李】在 FatigueJudge 中根据阈值返回对应的枚举值。</p>
 */
public enum FatigueState {

    /** 正常状态 — 薄荷 (#A8E6CF) */
    NORMAL("正常", "#A8E6CF"),

    /** 轻度疲劳 — 浅琥珀 (#FFD3B6) */
    YELLOW("轻度疲劳", "#FFD3B6"),

    /** 重度疲劳 — 珊瑚粉 (#FF8B94) */
    RED("重度疲劳", "#FF8B94");

    private final String label;
    private final String color;

    FatigueState(String label, String color) {
        this.label = label;
        this.color = color;
    }

    /** 中文标签，用于 UI 显示 */
    public String getLabel() {
        return label;
    }

    /** CSS 颜色值，用于仪表盘 / 指示灯着色 */
    public String getColor() {
        return color;
    }

    /**
     * 根据疲劳指数返回对应的 FatigueState。
     *
     * @param fatigueIndex 0–100 的疲劳指数
     * @param yellowThreshold 轻度疲劳阈值（config: fatigue.yellow）
     * @param redThreshold    重度疲劳阈值（config: fatigue.red）
     * @return 对应的疲劳状态
     */
    public static FatigueState fromIndex(double fatigueIndex, double yellowThreshold, double redThreshold) {
        if (fatigueIndex >= redThreshold) {
            return RED;
        } else if (fatigueIndex >= yellowThreshold) {
            return YELLOW;
        } else {
            return NORMAL;
        }
    }
}
