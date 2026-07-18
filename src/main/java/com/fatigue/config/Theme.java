package com.fatigue.config;

/**
 * UI 主题定义 — 预留风格切换模块
 *
 * <p>每个主题定义一组 CSS 样式表路径和主题元数据。
 * 主题切换通过 {@link ThemeManager} 管理，Controller 层消费。</p>
 *
 * <p>扩展方式：
 * <ul>
 *   <li>新增主题：在此枚举中添加新值，配套创建对应 CSS 文件</li>
 *   <li>动态主题：可扩展为从数据库/配置文件加载（未来迭代）</li>
 * </ul>
 */
public enum Theme {

    /** 默认主题（当前使用的深色薄荷风格） */
    DEFAULT("默认", "/css/style.css"),

    /** 暗色主题（深色背景，低对比度，护眼模式） */
    DARK("暗色护眼", "/css/theme-dark.css"),

    /** 浅色主题（明亮背景，适合白天使用） */
    LIGHT("浅色明亮", "/css/theme-light.css");

    /** 主题显示名称（用于设置面板下拉框） */
    private final String displayName;

    /** CSS 样式表 classpath 路径 */
    private final String stylesheetPath;

    Theme(String displayName, String stylesheetPath) {
        this.displayName = displayName;
        this.stylesheetPath = stylesheetPath;
    }

    /** 获取主题显示名称 */
    public String getDisplayName() {
        return displayName;
    }

    /** 获取 CSS 样式表路径 */
    public String getStylesheetPath() {
        return stylesheetPath;
    }

    /**
     * 获取主题的完整 CSS URL（用于 JavaFX Scene.getStylesheets()）。
     *
     * @return CSS 文件的 classpath URL 字符串；文件不存在时返回 null
     */
    public String getStylesheetUrl() {
        java.net.URL resource = getClass().getResource(stylesheetPath);
        return resource != null ? resource.toExternalForm() : null;
    }
}
