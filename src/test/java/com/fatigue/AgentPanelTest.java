package com.fatigue;

import com.fatigue.controller.settings.AgentPanel;
import com.fatigue.controller.settings.SettingsPanel;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AgentPanel 测试类
 *
 * <p>
 * 覆盖类结构验证和接口契约。
 * 构造器需要 JavaFX Toolkit（创建 GridPane/CheckBox/TextField 等控件），不直接测试实例方法。
 * </p>
 */
@DisplayName("云端智能体面板测试")
@TestMethodOrder(OrderAnnotation.class)
public class AgentPanelTest {

    @Nested
    @DisplayName("类结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class StructureTest {

        @Test
        @Order(1)
        @DisplayName("实现 SettingsPanel 接口")
        void testImplementsSettingsPanel() {
            assertTrue(SettingsPanel.class.isAssignableFrom(AgentPanel.class));
        }

        @Test
        @Order(2)
        @DisplayName("构造器接受 SettingsContext 参数")
        void testConstructor() throws Exception {
            Constructor<AgentPanel> c = AgentPanel.class.getDeclaredConstructor(
                    com.fatigue.controller.settings.SettingsContext.class);
            assertNotNull(c);
        }

        @Test
        @Order(3)
        @DisplayName("getCategoryName 方法存在")
        void testGetCategoryName() throws Exception {
            Method m = AgentPanel.class.getDeclaredMethod("getCategoryName");
            assertTrue(Modifier.isPublic(m.getModifiers()));
            assertEquals(String.class, m.getReturnType());
        }

        @Test
        @Order(4)
        @DisplayName("saveToConfig 返回 PanelSaveResult")
        void testSaveToConfigReturn() throws Exception {
            Method m = AgentPanel.class.getDeclaredMethod("saveToConfig");
            assertEquals(com.fatigue.controller.settings.PanelSaveResult.class, m.getReturnType());
        }

        @Test
        @Order(5)
        @DisplayName("testConnection 私有方法存在")
        void testTestConnectionMethod() throws Exception {
            Method m = AgentPanel.class.getDeclaredMethod("testConnection");
            assertTrue(Modifier.isPrivate(m.getModifiers()));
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
                    AgentPanel.class.getMethod(ifaceMethod.getName(), ifaceMethod.getParameterTypes());
                } catch (NoSuchMethodException e) {
                    fail("AgentPanel 缺少接口方法: " + ifaceMethod.getName());
                }
            }
        }
    }
}
