package com.fatigue;

import com.fatigue.controller.NotificationPopup;
import com.fatigue.model.FatigueState;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * NotificationPopup 测试类
 *
 * <p>
 * 覆盖类结构验证（所有 show 方法需要 JavaFX Stage/Scene 无法直接测试）。
 * 验证方法签名、修饰符、参数类型。
 * </p>
 */
@DisplayName("通知弹窗测试")
@TestMethodOrder(OrderAnnotation.class)
public class NotificationPopupTest {

    @Nested
    @DisplayName("类结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class StructureTest {

        @Test
        @Order(1)
        @DisplayName("show(String) 方法存在且为静态公开")
        void testShowMessage() throws Exception {
            Method m = NotificationPopup.class.getDeclaredMethod("show", String.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(2)
        @DisplayName("show(String, String, FatigueState) 方法存在")
        void testShowWithState() throws Exception {
            Method m = NotificationPopup.class.getDeclaredMethod("show",
                    String.class, String.class, FatigueState.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(3)
        @DisplayName("show(String, String, int) 方法存在")
        void testShowWithDuration() throws Exception {
            Method m = NotificationPopup.class.getDeclaredMethod("show",
                    String.class, String.class, int.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(4)
        @DisplayName("currentStage 静态字段存在")
        void testCurrentStageField() throws Exception {
            var f = NotificationPopup.class.getDeclaredField("currentStage");
            assertTrue(Modifier.isStatic(f.getModifiers()));
            assertTrue(Modifier.isPrivate(f.getModifiers()));
        }

        @Test
        @Order(5)
        @DisplayName("共 3 个 show 重载方法")
        void testShowOverloadCount() {
            long showCount = 0;
            for (Method m : NotificationPopup.class.getDeclaredMethods()) {
                if (m.getName().equals("show") && Modifier.isStatic(m.getModifiers())) {
                    showCount++;
                }
            }
            assertEquals(3, showCount);
        }
    }
}
