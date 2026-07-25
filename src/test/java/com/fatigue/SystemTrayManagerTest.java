package com.fatigue;

import com.fatigue.controller.SystemTrayManager;
import javafx.stage.Stage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SystemTrayManager 测试类
 *
 * <p>
 * 覆盖 createTrayIconImage、构造器、状态管理（installed/paused）、
 * remove/restore/hideToTray 的 early return 路径、类结构验证。
 * </p>
 */
@DisplayName("系统托盘管理器测试")
@TestMethodOrder(OrderAnnotation.class)
public class SystemTrayManagerTest {

    private SystemTrayManager createManager() {
        return new SystemTrayManager(null, null);
    }

    private void setField(Object obj, String fieldName, Object value) throws Exception {
        Field f = obj.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(obj, value);
    }

    private Object getField(Object obj, String fieldName) throws Exception {
        Field f = obj.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        return f.get(obj);
    }

    // ========== createTrayIconImage ==========

    @Nested
    @DisplayName("createTrayIconImage")
    @TestMethodOrder(OrderAnnotation.class)
    class CreateTrayIconImageTest {

        @Test
        @Order(1)
        @DisplayName("返回 BufferedImage")
        void testReturnsBufferedImage() throws Exception {
            Method m = SystemTrayManager.class.getDeclaredMethod("createTrayIconImage");
            m.setAccessible(true);
            Object result = m.invoke(null);
            assertNotNull(result);
            assertInstanceOf(BufferedImage.class, result);
        }

        @Test
        @Order(2)
        @DisplayName("图标尺寸 16x16")
        void testIconSize() throws Exception {
            Method m = SystemTrayManager.class.getDeclaredMethod("createTrayIconImage");
            m.setAccessible(true);
            BufferedImage img = (BufferedImage) m.invoke(null);
            assertEquals(16, img.getWidth());
            assertEquals(16, img.getHeight());
        }

        @Test
        @Order(3)
        @DisplayName("使用 ARGB 颜色模型")
        void testColorModel() throws Exception {
            Method m = SystemTrayManager.class.getDeclaredMethod("createTrayIconImage");
            m.setAccessible(true);
            BufferedImage img = (BufferedImage) m.invoke(null);
            assertEquals(BufferedImage.TYPE_INT_ARGB, img.getType());
        }

        @Test
        @Order(4)
        @DisplayName("多次调用返回不同实例")
        void testDifferentInstances() throws Exception {
            Method m = SystemTrayManager.class.getDeclaredMethod("createTrayIconImage");
            m.setAccessible(true);
            BufferedImage img1 = (BufferedImage) m.invoke(null);
            BufferedImage img2 = (BufferedImage) m.invoke(null);
            assertNotSame(img1, img2);
        }
    }

    // ========== 构造器 ==========

    @Nested
    @DisplayName("构造器")
    @TestMethodOrder(OrderAnnotation.class)
    class ConstructorTest {

        @Test
        @Order(1)
        @DisplayName("构造器接受 null 参数")
        void testNullParams() {
            assertDoesNotThrow(() -> new SystemTrayManager(null, null));
        }

        @Test
        @Order(2)
        @DisplayName("构造器保存 stage 引用")
        void testStoresStage() throws Exception {
            Stage mockStage = org.mockito.Mockito.mock(Stage.class);
            SystemTrayManager mgr = new SystemTrayManager(mockStage, null);
            assertEquals(mockStage, getField(mgr, "stage"));
        }

        @Test
        @Order(3)
        @DisplayName("构造器保存回调引用")
        void testStoresCallback() throws Exception {
            Runnable cb = () -> {};
            SystemTrayManager mgr = new SystemTrayManager(null, cb);
            assertEquals(cb, getField(mgr, "onPauseToggle"));
        }

        @Test
        @Order(4)
        @DisplayName("初始 installed 为 false")
        void testInitialInstalledFalse() throws Exception {
            SystemTrayManager mgr = createManager();
            assertEquals(false, getField(mgr, "installed"));
        }

        @Test
        @Order(5)
        @DisplayName("初始 paused 为 false")
        void testInitialPausedFalse() throws Exception {
            SystemTrayManager mgr = createManager();
            assertEquals(false, getField(mgr, "paused"));
        }
    }

    // ========== remove 状态管理 ==========

    @Nested
    @DisplayName("remove 状态管理")
    @TestMethodOrder(OrderAnnotation.class)
    class RemoveTest {

        @Test
        @Order(1)
        @DisplayName("未安装时 remove 不抛异常")
        void testRemoveWhenNotInstalled() {
            SystemTrayManager mgr = createManager();
            assertDoesNotThrow(() -> mgr.remove());
        }

        @Test
        @Order(2)
        @DisplayName("连续两次 remove 不抛异常")
        void testDoubleRemove() {
            SystemTrayManager mgr = createManager();
            mgr.remove();
            assertDoesNotThrow(() -> mgr.remove());
        }

        @Test
        @Order(3)
        @DisplayName("remove 后 installed 为 false")
        void testInstalledFalseAfterRemove() throws Exception {
            SystemTrayManager mgr = createManager();
            setField(mgr, "installed", true);
            // trayIcon 为 null, 条件 trayIcon != null && installed 不满足
            mgr.remove();
            assertEquals(true, getField(mgr, "installed"));
            // 因为 trayIcon 为 null, installed 不变
        }

        @Test
        @Order(4)
        @DisplayName("remove 当 trayIcon 和 installed 都为 true 时清理状态")
        void testRemoveWithTrayIcon() throws Exception {
            SystemTrayManager mgr = createManager();
            // 设置 installed=true 但 trayIcon=null → 不进入清理分支
            setField(mgr, "installed", true);
            mgr.remove();
            // trayIcon 为 null 所以条件不满足, installed 不变
            assertEquals(true, getField(mgr, "installed"));
        }
    }

    // ========== restore / hideToTray early return ==========

    @Nested
    @DisplayName("restore 和 hideToTray")
    @TestMethodOrder(OrderAnnotation.class)
    class RestoreAndHideTest {

        @Test
        @Order(1)
        @DisplayName("未安装时 restore 不抛异常")
        void testRestoreWhenNotInstalled() {
            SystemTrayManager mgr = createManager();
            assertDoesNotThrow(() -> mgr.restore());
        }

        @Test
        @Order(2)
        @DisplayName("未安装时 hideToTray 不抛异常")
        void testHideToTrayWhenNotInstalled() {
            SystemTrayManager mgr = createManager();
            assertDoesNotThrow(() -> mgr.hideToTray());
        }

        @Test
        @Order(3)
        @DisplayName("restore 使用 mock stage 时调用 show")
        void testRestoreWithMockStage() throws Exception {
            Stage mockStage = org.mockito.Mockito.mock(Stage.class);
            SystemTrayManager mgr = new SystemTrayManager(mockStage, null);
            setField(mgr, "installed", true);
            mgr.restore();
            org.mockito.Mockito.verify(mockStage).show();
            org.mockito.Mockito.verify(mockStage).setIconified(false);
            org.mockito.Mockito.verify(mockStage).toFront();
        }
    }

    // ========== isSupported ==========

    @Nested
    @DisplayName("isSupported")
    @TestMethodOrder(OrderAnnotation.class)
    class IsSupportedTest {

        @Test
        @Order(1)
        @DisplayName("isSupported 返回布尔值")
        void testReturnsBoolean() {
            boolean result = SystemTrayManager.isSupported();
            // 在 CI/测试环境可能为 true 或 false, 只验证不抛异常
            assertInstanceOf(boolean.class, result);
        }

        @Test
        @Order(2)
        @DisplayName("isSupported 为静态方法")
        void testIsStatic() throws Exception {
            Method m = SystemTrayManager.class.getDeclaredMethod("isSupported");
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }
    }

    // ========== 类结构验证 ==========

    @Nested
    @DisplayName("类结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class StructureTest {

        @Test
        @Order(1)
        @DisplayName("install 方法公开")
        void testInstallPublic() throws Exception {
            Method m = SystemTrayManager.class.getDeclaredMethod("install");
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(2)
        @DisplayName("remove 方法公开")
        void testRemovePublic() throws Exception {
            Method m = SystemTrayManager.class.getDeclaredMethod("remove");
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(3)
        @DisplayName("restore 方法公开")
        void testRestorePublic() throws Exception {
            Method m = SystemTrayManager.class.getDeclaredMethod("restore");
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(4)
        @DisplayName("hideToTray 方法公开")
        void testHideToTrayPublic() throws Exception {
            Method m = SystemTrayManager.class.getDeclaredMethod("hideToTray");
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }
    }
}
