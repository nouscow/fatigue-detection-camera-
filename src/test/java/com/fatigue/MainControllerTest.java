package com.fatigue;

import com.fatigue.controller.MainController;
import javafx.scene.control.Label;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MainController 测试类
 *
 * <p>
 * 覆盖 safeCleanup 私有方法、updateSourceModeLabel 私有方法、
 * shutdown null 安全路径、类结构验证。
 * </p>
 */
@DisplayName("主控制器测试")
@TestMethodOrder(OrderAnnotation.class)
public class MainControllerTest {

    private MainController createController() {
        return new MainController();
    }

    private void invokeSafeCleanup(MainController controller, String name, Runnable cleanup) throws Exception {
        Method m = MainController.class.getDeclaredMethod("safeCleanup", String.class, Runnable.class);
        m.setAccessible(true);
        m.invoke(controller, name, cleanup);
    }

    private void invokeUpdateSourceModeLabel(MainController controller) throws Exception {
        Method m = MainController.class.getDeclaredMethod("updateSourceModeLabel");
        m.setAccessible(true);
        m.invoke(controller);
    }

    private void setField(Object obj, String fieldName, Object value) throws Exception {
        Field f = obj.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(obj, value);
    }

    // ========== safeCleanup ==========

    @Nested
    @DisplayName("safeCleanup 方法")
    @TestMethodOrder(OrderAnnotation.class)
    class SafeCleanupTest {

        @Test
        @Order(1)
        @DisplayName("正常执行不抛异常")
        void testNormalExecution() {
            MainController ctrl = new MainController();
            assertDoesNotThrow(() -> invokeSafeCleanup(ctrl, "test", () -> {}));
        }

        @Test
        @Order(2)
        @DisplayName("Runnable 抛出 RuntimeException 时被吞掉")
        void testRuntimeExceptionCaught() {
            MainController ctrl = new MainController();
            assertDoesNotThrow(() -> invokeSafeCleanup(ctrl, "test", () -> {
                throw new RuntimeException("模拟异常");
            }));
        }

        @Test
        @Order(3)
        @DisplayName("Runnable 抛出 NullPointerException 时被吞掉")
        void testNpeCaught() {
            MainController ctrl = new MainController();
            assertDoesNotThrow(() -> invokeSafeCleanup(ctrl, "null资源", () -> {
                throw new NullPointerException("null 引用");
            }));
        }

        @Test
        @Order(4)
        @DisplayName("Runnable 抛出 IllegalStateException 时被吞掉")
        void testIllegalStateCaught() {
            MainController ctrl = new MainController();
            assertDoesNotThrow(() -> invokeSafeCleanup(ctrl, "状态异常", () -> {
                throw new IllegalStateException("非法状态");
            }));
        }

        @Test
        @Order(5)
        @DisplayName("正常操作实际执行")
        void testOperationExecuted() throws Exception {
            MainController ctrl = new MainController();
            boolean[] executed = {false};
            invokeSafeCleanup(ctrl, "test", () -> executed[0] = true);
            assertTrue(executed[0]);
        }

        @Test
        @Order(6)
        @DisplayName("异常后后续操作不受影响")
        void testContinuesAfterException() throws Exception {
            MainController ctrl = new MainController();
            boolean[] secondRan = {false};
            invokeSafeCleanup(ctrl, "first", () -> { throw new RuntimeException("fail"); });
            invokeSafeCleanup(ctrl, "second", () -> secondRan[0] = true);
            assertTrue(secondRan[0]);
        }

        @Test
        @Order(7)
        @DisplayName("空名称不抛异常")
        void testEmptyName() {
            MainController ctrl = new MainController();
            assertDoesNotThrow(() -> invokeSafeCleanup(ctrl, "", () -> {
                throw new RuntimeException("error");
            }));
        }
    }

    // ========== updateSourceModeLabel ==========

    @Nested
    @DisplayName("updateSourceModeLabel 方法")
    @TestMethodOrder(OrderAnnotation.class)
    class UpdateSourceModeLabelTest {

        @Test
        @Order(1)
        @DisplayName("sourceModeLabel 为 null 时不抛异常")
        void testNullLabel() {
            MainController ctrl = new MainController();
            assertDoesNotThrow(() -> invokeUpdateSourceModeLabel(ctrl));
        }

        @Test
        @Order(2)
        @DisplayName("activeSource 为 videoFileService 时显示离线演示")
        void testVideoSource() throws Exception {
            MainController ctrl = new MainController();
            Label mockLabel = org.mockito.Mockito.mock(Label.class);
            setField(ctrl, "sourceModeLabel", mockLabel);

            Object videoService = org.mockito.Mockito.mock(
                    Class.forName("com.fatigue.service.VideoFileService"));
            setField(ctrl, "videoFileService", videoService);
            setField(ctrl, "activeSource", videoService);

            invokeUpdateSourceModeLabel(ctrl);

            org.mockito.Mockito.verify(mockLabel).setText("离线演示");
            org.mockito.Mockito.verify(mockLabel).setTextFill(org.mockito.Mockito.any(Color.class));
        }

        @Test
        @Order(3)
        @DisplayName("activeSource 为 cameraService 时显示实时")
        void testCameraSource() throws Exception {
            MainController ctrl = new MainController();
            Label mockLabel = org.mockito.Mockito.mock(Label.class);
            setField(ctrl, "sourceModeLabel", mockLabel);

            Object cameraService = org.mockito.Mockito.mock(
                    Class.forName("com.fatigue.service.CameraService"));
            setField(ctrl, "activeSource", cameraService);

            invokeUpdateSourceModeLabel(ctrl);

            org.mockito.Mockito.verify(mockLabel).setText("实时");
        }

        @Test
        @Order(4)
        @DisplayName("activeSource 既不是 video 也不是 camera 时显示实时")
        void testOtherSource() throws Exception {
            MainController ctrl = new MainController();
            Label mockLabel = org.mockito.Mockito.mock(Label.class);
            setField(ctrl, "sourceModeLabel", mockLabel);

            Object otherSource = org.mockito.Mockito.mock(
                    Class.forName("com.fatigue.service.CameraService"));
            setField(ctrl, "activeSource", otherSource);

            invokeUpdateSourceModeLabel(ctrl);

            org.mockito.Mockito.verify(mockLabel).setText("实时");
        }
    }

    // ========== shutdown ==========

    @Nested
    @DisplayName("shutdown 方法")
    @TestMethodOrder(OrderAnnotation.class)
    class ShutdownTest {

        @Test
        @Order(1)
        @DisplayName("所有服务为 null 时 shutdown 不抛异常")
        void testShutdownWithNullServices() {
            MainController ctrl = new MainController();
            assertDoesNotThrow(() -> ctrl.shutdown());
        }

        @Test
        @Order(2)
        @DisplayName("连续两次 shutdown 不抛异常")
        void testDoubleShutdown() {
            MainController ctrl = new MainController();
            ctrl.shutdown();
            assertDoesNotThrow(() -> ctrl.shutdown());
        }
    }

    // ========== 类结构验证 ==========

    @Nested
    @DisplayName("类结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class StructureTest {

        @Test
        @Order(1)
        @DisplayName("实现 Initializable 接口")
        void testImplementsInitializable() {
            assertTrue(javafx.fxml.Initializable.class.isAssignableFrom(MainController.class));
        }

        @Test
        @Order(2)
        @DisplayName("onToggleMonitor 方法公开")
        void testOnToggleMonitorPublic() throws Exception {
            Method m = MainController.class.getDeclaredMethod("onToggleMonitor");
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(3)
        @DisplayName("shutdown 方法公开")
        void testShutdownPublic() throws Exception {
            Method m = MainController.class.getDeclaredMethod("shutdown");
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(4)
        @DisplayName("safeCleanup 方法私有")
        void testSafeCleanupPrivate() throws Exception {
            Method m = MainController.class.getDeclaredMethod("safeCleanup", String.class, Runnable.class);
            assertTrue(Modifier.isPrivate(m.getModifiers()));
        }

        @Test
        @Order(5)
        @DisplayName("updateSourceModeLabel 方法私有")
        void testUpdateSourceModeLabelPrivate() throws Exception {
            Method m = MainController.class.getDeclaredMethod("updateSourceModeLabel");
            assertTrue(Modifier.isPrivate(m.getModifiers()));
        }
    }
}
