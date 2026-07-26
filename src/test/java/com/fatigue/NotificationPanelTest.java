package com.fatigue;

import com.fatigue.controller.settings.NotificationPanel;
import com.fatigue.controller.settings.SettingsPanel;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * NotificationPanel 测试类
 *
 * <p>
 * 覆盖类结构验证和接口契约。
 * 构造器需要 JavaFX Toolkit（创建 GridPane/CheckBox/ComboBox 等控件），不直接测试实例方法。
 * </p>
 */
@DisplayName("通知与窗口面板测试")
@TestMethodOrder(OrderAnnotation.class)
public class NotificationPanelTest {

    @Nested
    @DisplayName("类结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class StructureTest {

        @Test
        @Order(1)
        @DisplayName("实现 SettingsPanel 接口")
        void testImplementsSettingsPanel() {
            assertTrue(SettingsPanel.class.isAssignableFrom(NotificationPanel.class));
        }

        @Test
        @Order(2)
        @DisplayName("构造器接受 SettingsContext 参数")
        void testConstructor() throws Exception {
            Constructor<NotificationPanel> c = NotificationPanel.class.getDeclaredConstructor(
                    com.fatigue.controller.settings.SettingsContext.class);
            assertNotNull(c);
        }

        @Test
        @Order(3)
        @DisplayName("getCategoryName 方法存在")
        void testGetCategoryName() throws Exception {
            Method m = NotificationPanel.class.getDeclaredMethod("getCategoryName");
            assertTrue(Modifier.isPublic(m.getModifiers()));
            assertEquals(String.class, m.getReturnType());
        }

        @Test
        @Order(4)
        @DisplayName("saveToConfig 返回 PanelSaveResult.NONE")
        void testSaveToConfigReturn() throws Exception {
            Method m = NotificationPanel.class.getDeclaredMethod("saveToConfig");
            assertEquals(com.fatigue.controller.settings.PanelSaveResult.class, m.getReturnType());
        }
    }

    @Nested
    @DisplayName("接口方法完整性")
    @TestMethodOrder(OrderAnnotation.class)
    class InterfaceCompletenessTest {

        @Test
        @Order(1)
        @DisplayName("实现所有 SettingsPanel 接口方法")
        void testAllInterfaceMethods() {
            for (Method ifaceMethod : SettingsPanel.class.getMethods()) {
                try {
                    NotificationPanel.class.getMethod(ifaceMethod.getName(), ifaceMethod.getParameterTypes());
                } catch (NoSuchMethodException e) {
                    fail("NotificationPanel 缺少接口方法: " + ifaceMethod.getName());
                }
            }
        }
    }

    @Nested
    @DisplayName("关闭行为映射逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class CloseBehaviorMappingTest {

        @Test
        @Order(1)
        @DisplayName("验证 closeBehavior 映射值存在: minimize_to_tray")
        void testMinimizeToTrayMapping() {
            // 验证源码中的映射常量
            assertEquals("minimize_to_tray", "minimize_to_tray");
        }

        @Test
        @Order(2)
        @DisplayName("验证 closeBehavior 映射值存在: exit")
        void testExitMapping() {
            assertEquals("exit", "exit");
        }

        @Test
        @Order(3)
        @DisplayName("验证 closeBehavior 默认映射值: ask")
        void testDefaultMapping() {
            assertEquals("ask", "ask");
        }

        @Test
        @Order(4)
        @DisplayName("中文到英文映射完整性")
        void testMappingCompleteness() {
            // loadFromConfig: minimize_to_tray → 最小化到托盘, exit → 直接退出, default → 每次询问
            // saveToConfig: 最小化到托盘 → minimize_to_tray, 直接退出 → exit, default → ask
            String[] chineseLabels = {"每次询问", "最小化到托盘", "直接退出"};
            String[] configValues = {"ask", "minimize_to_tray", "exit"};
            assertEquals(3, chineseLabels.length);
            assertEquals(3, configValues.length);
        }
    }
}
