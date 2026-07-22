package com.fatigue.config;

/**
 * UI 主题定义 — 预留风格切换模块
 *
 * <p>
 * 每个主题定义一组 CSS 样式表路径和主题元数据。 主题切换通过 {@link ThemeManager} 管理，Controller 层消费。
 * </p>
 *
 * <p>
 * 扩展方式：
 * <ul>
 * <li>新增主题：在此枚举中添加新值，配套创建对应 CSS 文件</li>
 * <li>动态主题：可扩展为从数据库/配置文件加载（未来迭代）</li>
 * </ul>
 */
public enum Theme {

    /** 薰衣草暖阳（默认主题） — 温暖柔和 */
    LAVENDER("薰衣草暖阳", "/css/theme-lavender.css", "#C3AED6"),

    /** 简约清爽（GitHub 风格） — 亮白底色 + 蓝色强调 */
    DARK("简约清爽", "/css/theme-dark.css", "#0969DA"),

    /** 森林清新 — 自然绿色调，清新护眼 */
    FOREST("森林清新", "/css/theme-forest.css", "#66BB6A"),

    /** 极简纯净 — 黑白灰极简风格，专业严肃 */
    MINIMAL("极简纯净", "/css/theme-minimal.css", "#616161"),

    /** 活力橙黄 — 明亮活泼，年轻化风格 */
    SUNSHINE("活力橙黄", "/css/theme-sunshine.css", "#FFB74D"),

    /** 科技蓝境 — 冷色调科技风，理性专业 */
    TECHBLUE("科技蓝境", "/css/theme-techblue.css", "#2563EB"),

    /** 莫兰迪灰粉 — 低饱和莫兰迪色系，融合大地暖棕质感 */
    MORANDI("莫兰迪灰粉", "/css/theme-morandi.css", "#B4928E"),

    /** 赛博霓虹（暗色） — 深色底 + 霓虹高饱和点缀 */
    CYBER("赛博霓虹", "/css/theme-cyber.css", "#161628"),

    /** 高对比无障碍 — WCAG AAA 标准，色盲友好 */
    ACCESSIBLE("高对比无障碍", "/css/theme-accessible.css", "#0057B7");

    /** 默认主题别名（兼容旧代码） */
    public static final Theme DEFAULT = LAVENDER;

    /** 主题显示名称（用于设置面板下拉框） */
    private final String displayName;

    /** CSS 样式表 classpath 路径 */
    private final String stylesheetPath;

    /** 主题主色调（十六进制色值，用于色块提示） */
    private final String primaryColor;

    Theme(String displayName, String stylesheetPath, String primaryColor) {
        this.displayName = displayName;
        this.stylesheetPath = stylesheetPath;
        this.primaryColor = primaryColor;
    }

    /** 获取主题显示名称 */
    public String getDisplayName() {
        return displayName;
    }

    /** 获取主题主色调 */
    public String getPrimaryColor() {
        return primaryColor;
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
