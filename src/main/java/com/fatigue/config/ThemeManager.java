package com.fatigue.config;

import com.fatigue.service.audit.AuditEvent;
import com.fatigue.service.audit.AuditLogger;
import javafx.scene.Scene;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * UI 主题管理器 - 控制全局主题切换
 *
 * <p>
 * 职责：
 * <ul>
 * <li>维护当前主题状态</li>
 * <li>提供主题切换 API（切换时自动刷新所有已注册 Scene）</li>
 * <li>支持主题变更监听（供 Controller 响应式更新）</li>
 * </ul>
 *
 * <p>
 * 使用方式：
 * 
 * <pre>
 *   ThemeManager tm = ThemeManager.getInstance();
 *   tm.registerScene(scene);
 *   tm.switchTheme(Theme.DARK);
 *   tm.addListener(newTheme -&gt; { ... });
 * </pre>
 *
 * <p>
 * 当前主题持久化在 config.json 的 {@code ui.theme} 字段。
 * </p>
 */
public class ThemeManager {

    private static final Logger logger = LoggerFactory.getLogger(ThemeManager.class);

    private static ThemeManager instance;

    private Theme currentTheme = Theme.DEFAULT;

    private final List<Scene> registeredScenes = new ArrayList<>();

    private final List<Consumer<Theme>> listeners = new ArrayList<>();

    private ThemeManager() {
    }

    public static synchronized ThemeManager getInstance() {
        if (instance == null) {
            instance = new ThemeManager();
        }
        return instance;
    }

    /**
     * 初始化 - 从 AppConfig 加载上次使用的主题。 应在 App.start() 中、Scene 创建之后调用。
     */
    public void initialize() {
        String savedTheme = AppConfig.getInstance().getTheme();
        try {
            currentTheme = Theme.valueOf(savedTheme);
        } catch (IllegalArgumentException e) {
            currentTheme = Theme.DEFAULT;
        }
        logger.info("当前主题: {}", currentTheme.getDisplayName());
    }

    /**
     * 注册 Scene，切换主题时自动更新其样式表。
     */
    public void registerScene(Scene scene) {
        if (scene == null || registeredScenes.contains(scene)) {
            return;
        }
        registeredScenes.add(scene);
        applyThemeToScene(scene, currentTheme);
    }

    /**
     * 注销 Scene。
     */
    public void unregisterScene(Scene scene) {
        registeredScenes.remove(scene);
    }

    /**
     * 切换主题并通知所有监听器。
     *
     * @param newTheme
     *            目标主题
     */
    public void switchTheme(Theme newTheme) {
        if (newTheme == null || newTheme == currentTheme) {
            return;
        }
        Theme oldTheme = currentTheme;
        currentTheme = newTheme;

        // 持久化
        AppConfig.getInstance().setTheme(newTheme.name());
        AppConfig.getInstance().save();

        // 刷新所有已注册 Scene
        for (Scene scene : registeredScenes) {
            applyThemeToScene(scene, newTheme);
        }

        // 通知监听器
        for (Consumer<Theme> listener : listeners) {
            try {
                listener.accept(newTheme);
            } catch (Exception e) {
                logger.error("监听器回调异常", e);
            }
        }

        logger.info("主题切换: {} -> {}", oldTheme.getDisplayName(), newTheme.getDisplayName());
        AuditLogger.getInstance().logChange(AuditEvent.THEME_CHANGE, "theme", oldTheme.getDisplayName(), newTheme.getDisplayName());
    }

    /**
     * 添加主题变更监听器。
     */
    public void addListener(Consumer<Theme> listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    /**
     * 移除主题变更监听器。
     */
    public void removeListener(Consumer<Theme> listener) {
        listeners.remove(listener);
    }

    /**
     * 获取当前主题。
     */
    public Theme getCurrentTheme() {
        return currentTheme;
    }

    /**
     * 获取所有可用主题（供设置面板下拉框使用）。
     */
    public Theme[] getAvailableThemes() {
        return Theme.values();
    }

    /**
     * 将主题样式表应用到指定 Scene。 移除旧的主题样式表，添加新的。
     */
    private void applyThemeToScene(Scene scene, Theme theme) {
        // 移除所有旧主题样式表
        List<String> toRemove = new ArrayList<>();
        for (String sheet : scene.getStylesheets()) {
            if (sheet.contains("/css/theme-") || sheet.contains("/css/style.css")) {
                toRemove.add(sheet);
            }
        }
        scene.getStylesheets().removeAll(toRemove);

        // 添加新主题样式表
        String url = theme.getStylesheetUrl();
        if (url != null) {
            scene.getStylesheets().add(url);
        }
    }
}
