package com.fatigue;

import com.fatigue.controller.settings.AlarmPanel;
import com.fatigue.controller.settings.SettingsPanel;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AlarmPanel 测试类
 *
 * <p>
 * 覆盖类结构验证和接口契约。
 * 构造器需要 JavaFX Toolkit（创建 GridPane/ComboBox 等控件），不直接测试实例方法。
 * </p>
 */
@DisplayName("报警音效面板测试")
@TestMethodOrder(OrderAnnotation.class)
public class AlarmPanelTest {

    @Nested
    @DisplayName("类结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class StructureTest {

        @Test
        @Order(1)
        @DisplayName("实现 SettingsPanel 接口")
        void testImplementsSettingsPanel() {
            assertTrue(SettingsPanel.class.isAssignableFrom(AlarmPanel.class));
        }

        @Test
        @Order(2)
        @DisplayName("构造器接受 SettingsContext 参数")
        void testConstructor() throws Exception {
            Constructor<AlarmPanel> c = AlarmPanel.class.getDeclaredConstructor(
                    com.fatigue.controller.settings.SettingsContext.class);
            assertNotNull(c);
        }

        @Test
        @Order(3)
        @DisplayName("getCategoryName 方法存在")
        void testGetCategoryName() throws Exception {
            Method m = AlarmPanel.class.getDeclaredMethod("getCategoryName");
            assertTrue(Modifier.isPublic(m.getModifiers()));
            assertEquals(String.class, m.getReturnType());
        }

        @Test
        @Order(4)
        @DisplayName("getNode 方法存在")
        void testGetNode() throws Exception {
            Method m = AlarmPanel.class.getDeclaredMethod("getNode");
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(5)
        @DisplayName("loadFromConfig 方法存在")
        void testLoadFromConfig() throws Exception {
            Method m = AlarmPanel.class.getDeclaredMethod("loadFromConfig");
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(6)
        @DisplayName("saveToConfig 方法存在并返回 PanelSaveResult")
        void testSaveToConfig() throws Exception {
            Method m = AlarmPanel.class.getDeclaredMethod("saveToConfig");
            assertTrue(Modifier.isPublic(m.getModifiers()));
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
                    AlarmPanel.class.getMethod(ifaceMethod.getName(), ifaceMethod.getParameterTypes());
                } catch (NoSuchMethodException e) {
                    fail("AlarmPanel 缺少接口方法: " + ifaceMethod.getName());
                }
            }
        }
    }
}
