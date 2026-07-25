package com.fatigue;

import com.fatigue.controller.settings.SettingsUtils;
import javafx.scene.layout.ColumnConstraints;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SettingsUtils 测试类
 *
 * <p>
 * 覆盖 col() 方法、私有构造函数验证。
 * 不测试 createGrid/addSectionHeader/addRow/createSlider/sliderWithLabel/updateSliderStyle
 * （需要 JavaFX Toolkit 初始化）。
 * </p>
 */
@DisplayName("设置工具类测试")
@TestMethodOrder(OrderAnnotation.class)
public class SettingsUtilsTest {

    @Nested
    @DisplayName("col 方法")
    @TestMethodOrder(OrderAnnotation.class)
    class ColTest {

        @Test
        @Order(1)
        @DisplayName("col(100) - minWidth 和 prefWidth 均为 100")
        void testCol100() {
            ColumnConstraints cc = SettingsUtils.col(100);
            assertEquals(100, cc.getMinWidth(), 1e-10);
            assertEquals(100, cc.getPrefWidth(), 1e-10);
        }

        @Test
        @Order(2)
        @DisplayName("col(280) - 标准控件列宽")
        void testCol280() {
            ColumnConstraints cc = SettingsUtils.col(280);
            assertEquals(280, cc.getMinWidth(), 1e-10);
            assertEquals(280, cc.getPrefWidth(), 1e-10);
        }

        @Test
        @Order(3)
        @DisplayName("col(160) - 标准提示列宽")
        void testCol160() {
            ColumnConstraints cc = SettingsUtils.col(160);
            assertEquals(160, cc.getMinWidth(), 1e-10);
            assertEquals(160, cc.getPrefWidth(), 1e-10);
        }

        @Test
        @Order(4)
        @DisplayName("col(0) - 零宽度")
        void testColZero() {
            ColumnConstraints cc = SettingsUtils.col(0);
            assertEquals(0, cc.getMinWidth(), 1e-10);
            assertEquals(0, cc.getPrefWidth(), 1e-10);
        }

        @Test
        @Order(5)
        @DisplayName("col(50.5) - 小数宽度")
        void testColDecimal() {
            ColumnConstraints cc = SettingsUtils.col(50.5);
            assertEquals(50.5, cc.getMinWidth(), 1e-10);
            assertEquals(50.5, cc.getPrefWidth(), 1e-10);
        }

        @Test
        @Order(6)
        @DisplayName("每次调用返回独立实例")
        void testIndependentInstances() {
            ColumnConstraints a = SettingsUtils.col(100);
            ColumnConstraints b = SettingsUtils.col(100);
            assertNotSame(a, b);
        }
    }

    @Nested
    @DisplayName("私有构造函数")
    @TestMethodOrder(OrderAnnotation.class)
    class PrivateConstructorTest {

        @Test
        @Order(1)
        @DisplayName("构造函数为私有")
        void testPrivateConstructor() throws Exception {
            Constructor<SettingsUtils> c = SettingsUtils.class.getDeclaredConstructor();
            assertTrue(Modifier.isPrivate(c.getModifiers()));
        }

        @Test
        @Order(2)
        @DisplayName("通过反射可调用私有构造函数")
        void testInvokePrivateConstructor() throws Exception {
            Constructor<SettingsUtils> c = SettingsUtils.class.getDeclaredConstructor();
            c.setAccessible(true);
            SettingsUtils instance = c.newInstance();
            assertNotNull(instance);
        }
    }

    @Nested
    @DisplayName("类结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class StructureTest {

        @Test
        @Order(1)
        @DisplayName("类为 final")
        void testFinalClass() {
            assertTrue(Modifier.isFinal(SettingsUtils.class.getModifiers()));
        }

        @Test
        @Order(2)
        @DisplayName("所有公开方法为静态")
        void testStaticMethods() {
            for (var m : SettingsUtils.class.getDeclaredMethods()) {
                if (Modifier.isPublic(m.getModifiers())) {
                    assertTrue(Modifier.isStatic(m.getModifiers()),
                            "公开方法应为静态: " + m.getName());
                }
            }
        }
    }
}
