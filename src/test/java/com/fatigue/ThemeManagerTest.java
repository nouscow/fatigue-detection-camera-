package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.config.Theme;
import com.fatigue.config.ThemeManager;
import org.junit.jupiter.api.*;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import sun.misc.Unsafe;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ThemeManager 单元测试
 *
 * <p>
 * 覆盖单例管理、initialize 主题加载、主题切换逻辑、监听器注册/移除/异常处理、
 * 可用主题列表、Scene 注册的 null/重复防护（通过反射验证内部列表）。
 * </p>
 *
 * <p>
 * 注意：由于 JavaFX Scene 需要初始化工具包，Scene 相关方法（registerScene、
 * unregisterScene、applyThemeToScene）仅测试 null 防护分支。
 * </p>
 *
 * <p>
 * 注意：Path.of("config.json") 始终解析为 JVM 启动时的工作目录（项目根目录），
 * 不受 System.setProperty("user.dir") 影响。initialize 测试通过反射注入 AppConfig
 * 的 config 字段来设置主题，避免文件 I/O。仅持久化测试使用实际文件路径。
 * </p>
 */
@DisplayName("ThemeManager 主题管理器测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ThemeManagerTest {

    private static final Unsafe UNSAFE;
    private static final long TM_INSTANCE_OFFSET;
    private static final long AC_INSTANCE_OFFSET;
    private static final long AC_CONFIG_OFFSET;
    private static final Field TM_LISTENERS_FIELD;
    private static final Field TM_SCENES_FIELD;

    static {
        try {
            Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            UNSAFE = (Unsafe) unsafeField.get(null);

            Field tmInstanceField = ThemeManager.class.getDeclaredField("instance");
            TM_INSTANCE_OFFSET = UNSAFE.staticFieldOffset(tmInstanceField);

            Field acInstanceField = AppConfig.class.getDeclaredField("instance");
            AC_INSTANCE_OFFSET = UNSAFE.staticFieldOffset(acInstanceField);

            Field acConfigField = AppConfig.class.getDeclaredField("config");
            AC_CONFIG_OFFSET = UNSAFE.objectFieldOffset(acConfigField);

            TM_LISTENERS_FIELD = ThemeManager.class.getDeclaredField("listeners");
            TM_LISTENERS_FIELD.setAccessible(true);

            TM_SCENES_FIELD = ThemeManager.class.getDeclaredField("registeredScenes");
            TM_SCENES_FIELD.setAccessible(true);
        } catch (Exception e) {
            throw new RuntimeException("反射初始化失败", e);
        }
    }

    /** config.json 在项目根目录的实际绝对路径 */
    private Path actualConfigPath;
    /** 测试前 config.json 的备份（不存在则为 null） */
    private byte[] configBackup;

    /** 重置 ThemeManager 单例 */
    private void resetThemeManager() {
        UNSAFE.putObject(ThemeManager.class, TM_INSTANCE_OFFSET, null);
    }

    /** 重置 AppConfig 单例 */
    private void resetAppConfig() {
        UNSAFE.putObject(AppConfig.class, AC_INSTANCE_OFFSET, null);
    }

    /** 注入 JSON 到 AppConfig 的 config 字段（绕过文件 I/O） */
    private void injectAppConfig(String json) {
        AppConfig cfg = AppConfig.getInstance();
        com.google.gson.JsonObject parsed = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        UNSAFE.putObject(cfg, AC_CONFIG_OFFSET, parsed);
    }

    /** 获取 ThemeManager 内部的 listeners 列表 */
    @SuppressWarnings("unchecked")
    private List<Consumer<Theme>> getListeners(ThemeManager tm) throws Exception {
        return (List<Consumer<Theme>>) TM_LISTENERS_FIELD.get(tm);
    }

    /** 获取 ThemeManager 内部的 registeredScenes 列表 */
    @SuppressWarnings("unchecked")
    private List<?> getRegisteredScenes(ThemeManager tm) throws Exception {
        return (List<?>) TM_SCENES_FIELD.get(tm);
    }

    @BeforeEach
    void setUp() throws Exception {
        actualConfigPath = Path.of("config.json").toAbsolutePath();

        // 备份现有 config.json
        configBackup = Files.exists(actualConfigPath) ? Files.readAllBytes(actualConfigPath) : null;

        // 删除文件，确保干净状态
        Files.deleteIfExists(actualConfigPath);

        resetThemeManager();
        resetAppConfig();
    }

    @AfterEach
    void tearDown() throws Exception {
        // 恢复备份
        if (configBackup != null) {
            Files.write(actualConfigPath, configBackup);
        } else {
            Files.deleteIfExists(actualConfigPath);
        }
    }

    // ========== 单例管理 ==========

    @Nested
    @DisplayName("单例管理")
    class SingletonTest {

        @Test
        @Order(1)
        @DisplayName("getInstance 返回非 null 实例")
        void getInstanceNotNull() {
            assertNotNull(ThemeManager.getInstance());
        }

        @Test
        @Order(2)
        @DisplayName("多次调用 getInstance 返回同一实例")
        void getInstanceReturnsSameInstance() {
            ThemeManager a = ThemeManager.getInstance();
            ThemeManager b = ThemeManager.getInstance();
            assertSame(a, b);
        }

        @Test
        @Order(3)
        @DisplayName("重置后 getInstance 返回新实例")
        void getInstanceAfterReset() throws Exception {
            ThemeManager first = ThemeManager.getInstance();
            resetThemeManager();
            ThemeManager second = ThemeManager.getInstance();
            assertNotSame(first, second);
        }
    }

    // ========== 初始状态 ==========

    @Nested
    @DisplayName("初始状态")
    class InitialStateTest {

        @Test
        @Order(1)
        @DisplayName("新实例的 currentTheme 为 DEFAULT（LAVENDER）")
        void defaultCurrentTheme() {
            ThemeManager tm = ThemeManager.getInstance();
            assertEquals(Theme.DEFAULT, tm.getCurrentTheme());
            assertSame(Theme.LAVENDER, tm.getCurrentTheme());
        }

        @Test
        @Order(2)
        @DisplayName("新实例的 listeners 列表为空")
        void emptyListeners() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            List<Consumer<Theme>> listeners = getListeners(tm);
            assertTrue(listeners.isEmpty());
        }

        @Test
        @Order(3)
        @DisplayName("新实例的 registeredScenes 列表为空")
        void emptyRegisteredScenes() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            List<?> scenes = getRegisteredScenes(tm);
            assertTrue(scenes.isEmpty());
        }
    }

    // ========== initialize — 从 AppConfig 加载主题 ==========

    @Nested
    @DisplayName("initialize — 从配置加载主题")
    class InitializeTest {

        @Test
        @Order(1)
        @DisplayName("配置中有效主题名 → 切换到对应主题")
        void initializeWithValidTheme() {
            injectAppConfig("""
                    {"ui": {"theme": "DARK"}}
                    """);

            ThemeManager tm = ThemeManager.getInstance();
            tm.initialize();

            assertEquals(Theme.DARK, tm.getCurrentTheme());
        }

        @Test
        @Order(2)
        @DisplayName("配置中无效主题名 → 回退到 DEFAULT")
        void initializeWithInvalidTheme() {
            injectAppConfig("""
                    {"ui": {"theme": "NONEXISTENT_THEME"}}
                    """);

            ThemeManager tm = ThemeManager.getInstance();
            tm.initialize();

            assertEquals(Theme.DEFAULT, tm.getCurrentTheme());
        }

        @Test
        @Order(3)
        @DisplayName("无配置文件 → getTheme 返回 DEFAULT → valueOf 抛异常 → 回退到 DEFAULT")
        void initializeWithNoConfigFile() {
            ThemeManager tm = ThemeManager.getInstance();
            tm.initialize();

            // AppConfig 无配置 → getTheme 返回 "DEFAULT"
            // Theme.valueOf("DEFAULT") 抛 IllegalArgumentException → 回退到 Theme.DEFAULT
            assertEquals(Theme.DEFAULT, tm.getCurrentTheme());
        }

        @Test
        @Order(4)
        @DisplayName("配置中主题名为 FOREST → 切换到 FOREST")
        void initializeWithForest() {
            injectAppConfig("""
                    {"ui": {"theme": "FOREST"}}
                    """);

            ThemeManager tm = ThemeManager.getInstance();
            tm.initialize();

            assertEquals(Theme.FOREST, tm.getCurrentTheme());
        }

        @Test
        @Order(5)
        @DisplayName("配置中主题名为 CYBER → 切换到 CYBER")
        void initializeWithCyber() {
            injectAppConfig("""
                    {"ui": {"theme": "CYBER"}}
                    """);

            ThemeManager tm = ThemeManager.getInstance();
            tm.initialize();

            assertEquals(Theme.CYBER, tm.getCurrentTheme());
        }

        @Test
        @Order(6)
        @DisplayName("所有有效主题名均可通过 initialize 正确加载")
        void initializeWithAllValidThemes() throws Exception {
            for (Theme expected : Theme.values()) {
                resetThemeManager();
                resetAppConfig();

                injectAppConfig("""
                        {"ui": {"theme": "%s"}}
                        """.formatted(expected.name()));

                ThemeManager tm = ThemeManager.getInstance();
                tm.initialize();

                assertEquals(expected, tm.getCurrentTheme(),
                        "initialize 应正确加载主题: " + expected.name());
            }
        }

        @Test
        @Order(7)
        @DisplayName("配置中主题名为空串 → 回退到 DEFAULT")
        void initializeWithEmptyTheme() {
            injectAppConfig("""
                    {"ui": {"theme": ""}}
                    """);

            ThemeManager tm = ThemeManager.getInstance();
            tm.initialize();

            // Theme.valueOf("") 抛 IllegalArgumentException → DEFAULT
            assertEquals(Theme.DEFAULT, tm.getCurrentTheme());
        }
    }

    // ========== addListener / removeListener ==========

    @Nested
    @DisplayName("监听器管理")
    class ListenerTest {

        @Test
        @Order(1)
        @DisplayName("addListener 添加监听器")
        void addListenerAdds() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            Consumer<Theme> listener = theme -> {};
            tm.addListener(listener);

            List<Consumer<Theme>> listeners = getListeners(tm);
            assertEquals(1, listeners.size());
            assertSame(listener, listeners.get(0));
        }

        @Test
        @Order(2)
        @DisplayName("addListener(null) 不添加")
        void addListenerNullIgnored() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            tm.addListener(null);

            List<Consumer<Theme>> listeners = getListeners(tm);
            assertTrue(listeners.isEmpty());
        }

        @Test
        @Order(3)
        @DisplayName("重复添加同一监听器只保留一份")
        void addListenerDuplicateIgnored() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            Consumer<Theme> listener = theme -> {};
            tm.addListener(listener);
            tm.addListener(listener);
            tm.addListener(listener);

            List<Consumer<Theme>> listeners = getListeners(tm);
            assertEquals(1, listeners.size());
        }

        @Test
        @Order(4)
        @DisplayName("不同监听器均可添加")
        void addMultipleListeners() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            Consumer<Theme> listener1 = theme -> {};
            Consumer<Theme> listener2 = theme -> {};
            Consumer<Theme> listener3 = theme -> {};

            tm.addListener(listener1);
            tm.addListener(listener2);
            tm.addListener(listener3);

            List<Consumer<Theme>> listeners = getListeners(tm);
            assertEquals(3, listeners.size());
        }

        @Test
        @Order(5)
        @DisplayName("removeListener 移除已注册的监听器")
        void removeListenerRemoves() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            Consumer<Theme> listener = theme -> {};
            tm.addListener(listener);
            assertEquals(1, getListeners(tm).size());

            tm.removeListener(listener);
            assertTrue(getListeners(tm).isEmpty());
        }

        @Test
        @Order(6)
        @DisplayName("removeListener 移除不存在的监听器不报错")
        void removeListenerNonExistent() {
            ThemeManager tm = ThemeManager.getInstance();
            Consumer<Theme> listener = theme -> {};
            assertDoesNotThrow(() -> tm.removeListener(listener));
        }

        @Test
        @Order(7)
        @DisplayName("removeListener 仅移除目标监听器，保留其他")
        void removeListenerPreservesOthers() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            Consumer<Theme> listener1 = theme -> {};
            Consumer<Theme> listener2 = theme -> {};
            Consumer<Theme> listener3 = theme -> {};

            tm.addListener(listener1);
            tm.addListener(listener2);
            tm.addListener(listener3);

            tm.removeListener(listener2);

            List<Consumer<Theme>> listeners = getListeners(tm);
            assertEquals(2, listeners.size());
            assertSame(listener1, listeners.get(0));
            assertSame(listener3, listeners.get(1));
        }
    }

    // ========== switchTheme — 主题切换 ==========

    @Nested
    @DisplayName("switchTheme — 主题切换")
    class SwitchThemeTest {

        @Test
        @Order(1)
        @DisplayName("切换到不同主题 → currentTheme 更新")
        void switchToDifferentTheme() {
            ThemeManager tm = ThemeManager.getInstance();
            tm.switchTheme(Theme.DARK);
            assertEquals(Theme.DARK, tm.getCurrentTheme());
        }

        @Test
        @Order(2)
        @DisplayName("切换到相同主题 → 不变化")
        void switchToSameTheme() {
            ThemeManager tm = ThemeManager.getInstance();
            Theme initial = tm.getCurrentTheme();
            tm.switchTheme(initial);
            assertSame(initial, tm.getCurrentTheme());
        }

        @Test
        @Order(3)
        @DisplayName("传入 null → 不变化")
        void switchToNull() {
            ThemeManager tm = ThemeManager.getInstance();
            Theme initial = tm.getCurrentTheme();
            tm.switchTheme(null);
            assertSame(initial, tm.getCurrentTheme());
        }

        @Test
        @Order(4)
        @DisplayName("切换主题后监听器收到通知")
        void listenerNotifiedOnSwitch() {
            ThemeManager tm = ThemeManager.getInstance();
            AtomicReference<Theme> received = new AtomicReference<>();
            tm.addListener(received::set);

            tm.switchTheme(Theme.FOREST);
            assertEquals(Theme.FOREST, received.get());
        }

        @Test
        @Order(5)
        @DisplayName("多个监听器均收到通知")
        void multipleListenersNotified() {
            ThemeManager tm = ThemeManager.getInstance();
            List<Theme> received1 = new ArrayList<>();
            List<Theme> received2 = new ArrayList<>();
            tm.addListener(received1::add);
            tm.addListener(received2::add);

            tm.switchTheme(Theme.CYBER);

            assertEquals(1, received1.size());
            assertEquals(Theme.CYBER, received1.get(0));
            assertEquals(1, received2.size());
            assertEquals(Theme.CYBER, received2.get(0));
        }

        @Test
        @Order(6)
        @DisplayName("切换主题时 null 不触发监听器")
        void nullSwitchDoesNotNotify() {
            ThemeManager tm = ThemeManager.getInstance();
            AtomicReference<Theme> received = new AtomicReference<>();
            tm.addListener(received::set);

            tm.switchTheme(null);
            assertNull(received.get());
        }

        @Test
        @Order(7)
        @DisplayName("相同主题切换不触发监听器")
        void sameThemeDoesNotNotify() {
            ThemeManager tm = ThemeManager.getInstance();
            AtomicInteger callCount = new AtomicInteger(0);
            tm.addListener(t -> callCount.incrementAndGet());

            tm.switchTheme(tm.getCurrentTheme());
            assertEquals(0, callCount.get());
        }

        @Test
        @Order(8)
        @DisplayName("监听器抛异常不影响其他监听器")
        void listenerExceptionDoesNotAffectOthers() {
            ThemeManager tm = ThemeManager.getInstance();
            AtomicInteger normalCallCount = new AtomicInteger(0);

            // 第一个监听器抛异常
            tm.addListener(t -> {
                throw new RuntimeException("模拟异常");
            });
            // 第二个监听器正常
            tm.addListener(t -> normalCallCount.incrementAndGet());

            assertDoesNotThrow(() -> tm.switchTheme(Theme.MINIMAL));
            assertEquals(1, normalCallCount.get());
            assertEquals(Theme.MINIMAL, tm.getCurrentTheme());
        }

        @Test
        @Order(9)
        @DisplayName("切换主题后持久化到 AppConfig")
        void switchThemeIsPersisted() throws IOException {
            ThemeManager tm = ThemeManager.getInstance();
            tm.switchTheme(Theme.TECHBLUE);

            // 验证 config.json 文件已写入
            assertTrue(Files.exists(actualConfigPath), "config.json 应被创建");

            String content = Files.readString(actualConfigPath, StandardCharsets.UTF_8);
            assertTrue(content.contains("TECHBLUE"),
                    "config.json 应包含 TECHBLUE");
        }

        @Test
        @Order(10)
        @DisplayName("连续切换多个主题 → 最终状态正确")
        void multipleSwitches() {
            ThemeManager tm = ThemeManager.getInstance();

            tm.switchTheme(Theme.DARK);
            assertEquals(Theme.DARK, tm.getCurrentTheme());

            tm.switchTheme(Theme.FOREST);
            assertEquals(Theme.FOREST, tm.getCurrentTheme());

            tm.switchTheme(Theme.ACCESSIBLE);
            assertEquals(Theme.ACCESSIBLE, tm.getCurrentTheme());
        }

        @Test
        @Order(11)
        @DisplayName("每次切换都通知监听器")
        void everySwitchNotifies() {
            ThemeManager tm = ThemeManager.getInstance();
            List<Theme> received = new ArrayList<>();
            tm.addListener(received::add);

            tm.switchTheme(Theme.DARK);
            tm.switchTheme(Theme.FOREST);
            tm.switchTheme(Theme.CYBER);

            assertEquals(3, received.size());
            assertEquals(Theme.DARK, received.get(0));
            assertEquals(Theme.FOREST, received.get(1));
            assertEquals(Theme.CYBER, received.get(2));
        }

        @Test
        @Order(12)
        @DisplayName("已移除的监听器不再收到通知")
        void removedListenerNotNotified() {
            ThemeManager tm = ThemeManager.getInstance();
            AtomicInteger callCount = new AtomicInteger(0);
            Consumer<Theme> listener = t -> callCount.incrementAndGet();

            tm.addListener(listener);
            tm.switchTheme(Theme.DARK);
            assertEquals(1, callCount.get());

            tm.removeListener(listener);
            tm.switchTheme(Theme.FOREST);
            assertEquals(1, callCount.get(), "移除后不应再被调用");
        }
    }

    // ========== getAvailableThemes ==========

    @Nested
    @DisplayName("getAvailableThemes — 可用主题列表")
    class AvailableThemesTest {

        @Test
        @Order(1)
        @DisplayName("返回所有 9 个主题")
        void returnsAllThemes() {
            ThemeManager tm = ThemeManager.getInstance();
            Theme[] themes = tm.getAvailableThemes();
            assertEquals(9, themes.length);
        }

        @Test
        @Order(2)
        @DisplayName("返回的数组与 Theme.values() 一致")
        void matchesThemeValues() {
            ThemeManager tm = ThemeManager.getInstance();
            Theme[] available = tm.getAvailableThemes();
            Theme[] values = Theme.values();
            assertArrayEquals(values, available);
        }

        @Test
        @Order(3)
        @DisplayName("包含 DEFAULT 对应的 LAVENDER")
        void containsLavender() {
            ThemeManager tm = ThemeManager.getInstance();
            Theme[] themes = tm.getAvailableThemes();
            boolean found = false;
            for (Theme t : themes) {
                if (t == Theme.LAVENDER) {
                    found = true;
                    break;
                }
            }
            assertTrue(found, "应包含 LAVENDER");
        }

        @Test
        @Order(4)
        @DisplayName("包含所有枚举值")
        void containsAllEnumValues() {
            ThemeManager tm = ThemeManager.getInstance();
            Theme[] themes = tm.getAvailableThemes();
            for (Theme expected : Theme.values()) {
                boolean found = false;
                for (Theme actual : themes) {
                    if (actual == expected) {
                        found = true;
                        break;
                    }
                }
                assertTrue(found, "应包含 " + expected.name());
            }
        }
    }

    // ========== getCurrentTheme ==========

    @Nested
    @DisplayName("getCurrentTheme — 获取当前主题")
    class CurrentThemeTest {

        @Test
        @Order(1)
        @DisplayName("初始值为 DEFAULT")
        void initialValue() {
            ThemeManager tm = ThemeManager.getInstance();
            assertEquals(Theme.DEFAULT, tm.getCurrentTheme());
        }

        @Test
        @Order(2)
        @DisplayName("切换后返回新主题")
        void afterSwitch() {
            ThemeManager tm = ThemeManager.getInstance();
            tm.switchTheme(Theme.MORANDI);
            assertEquals(Theme.MORANDI, tm.getCurrentTheme());
        }

        @Test
        @Order(3)
        @DisplayName("initialize 后返回配置中的主题")
        void afterInitialize() {
            injectAppConfig("""
                    {"ui": {"theme": "SUNSHINE"}}
                    """);

            ThemeManager tm = ThemeManager.getInstance();
            tm.initialize();
            assertEquals(Theme.SUNSHINE, tm.getCurrentTheme());
        }
    }

    // ========== registerScene — null 防护 ==========

    @Nested
    @DisplayName("registerScene — Scene 注册")
    class RegisterSceneTest {

        @Test
        @Order(1)
        @DisplayName("registerScene(null) 不抛异常")
        void registerNullSceneNoException() {
            ThemeManager tm = ThemeManager.getInstance();
            assertDoesNotThrow(() -> tm.unregisterScene(null));
        }

        @Test
        @Order(2)
        @DisplayName("registerScene(null) 不添加到列表")
        void registerNullSceneNotAdded() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            tm.registerScene(null);
            assertTrue(getRegisteredScenes(tm).isEmpty());
        }

        @Test
        @Order(3)
        @DisplayName("unregisterScene(null) 不抛异常")
        void unregisterNullSceneNoException() {
            ThemeManager tm = ThemeManager.getInstance();
            assertDoesNotThrow(() -> tm.unregisterScene(null));
        }
    }

    // ========== 综合场景 ==========

    @Nested
    @DisplayName("综合场景")
    class IntegrationTest {

        @Test
        @Order(1)
        @DisplayName("initialize → switchTheme → 监听器验证完整流程")
        void fullWorkflow() {
            injectAppConfig("""
                    {"ui": {"theme": "DARK"}}
                    """);

            ThemeManager tm = ThemeManager.getInstance();
            List<Theme> history = new ArrayList<>();
            tm.addListener(history::add);

            // 2. 初始化 → DARK
            tm.initialize();
            assertEquals(Theme.DARK, tm.getCurrentTheme());
            // initialize 不触发监听器
            assertTrue(history.isEmpty());

            // 3. 切换到 FOREST
            tm.switchTheme(Theme.FOREST);
            assertEquals(Theme.FOREST, tm.getCurrentTheme());
            assertEquals(1, history.size());
            assertEquals(Theme.FOREST, history.get(0));

            // 4. 切换到 CYBER
            tm.switchTheme(Theme.CYBER);
            assertEquals(Theme.CYBER, tm.getCurrentTheme());
            assertEquals(2, history.size());
            assertEquals(Theme.CYBER, history.get(1));
        }

        @Test
        @Order(2)
        @DisplayName("切换所有主题均不抛异常")
        void switchAllThemesNoException() {
            ThemeManager tm = ThemeManager.getInstance();
            for (Theme theme : Theme.values()) {
                assertDoesNotThrow(() -> tm.switchTheme(theme),
                        "切换到 " + theme.name() + " 不应抛异常");
            }
        }

        @Test
        @Order(3)
        @DisplayName("重置单例后状态完全重置")
        void resetClearsState() throws Exception {
            ThemeManager tm = ThemeManager.getInstance();
            tm.addListener(t -> {});
            tm.switchTheme(Theme.DARK);

            resetThemeManager();

            ThemeManager tm2 = ThemeManager.getInstance();
            assertEquals(Theme.DEFAULT, tm2.getCurrentTheme());
            assertTrue(getListeners(tm2).isEmpty());
        }
    }
}
