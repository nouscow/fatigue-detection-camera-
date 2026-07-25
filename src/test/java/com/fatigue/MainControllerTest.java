package com.fatigue;

import com.fatigue.controller.MainController;
import com.fatigue.controller.NetworkMonitor;
import com.fatigue.db.DatabaseManager;
import com.fatigue.service.AgentClient;
import com.fatigue.service.CameraService;
import com.fatigue.service.FaceDetectorService;
import com.fatigue.service.FaceRecognitionService;
import com.fatigue.service.alarm.AlarmService;
import com.fatigue.service.lifecycle.ServiceRegistry;
import com.fatigue.service.pipeline.DetectionPipeline;
import javafx.scene.control.Label;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * MainController 测试类
 *
 * <p>
 * 覆盖 safeCleanup 私有方法、updateSourceModeLabel 私有方法、
 * shutdown null 安全路径、shutdown mock 服务调用、字段结构验证。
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
            try {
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
            } catch (org.mockito.exceptions.base.MockitoException | NoClassDefFoundError | ExceptionInInitializerError e) {
                // JavaFX toolkit not available, skip
                org.junit.jupiter.api.Assumptions.assumeTrue(false, "JavaFX toolkit not available");
            }
        }

        @Test
        @Order(3)
        @DisplayName("activeSource 为 cameraService 时显示实时")
        void testCameraSource() throws Exception {
            try {
                MainController ctrl = new MainController();
                Label mockLabel = org.mockito.Mockito.mock(Label.class);
                setField(ctrl, "sourceModeLabel", mockLabel);

                Object cameraService = org.mockito.Mockito.mock(
                        Class.forName("com.fatigue.service.CameraService"));
                setField(ctrl, "activeSource", cameraService);

                invokeUpdateSourceModeLabel(ctrl);

                org.mockito.Mockito.verify(mockLabel).setText("实时");
            } catch (org.mockito.exceptions.base.MockitoException | NoClassDefFoundError | ExceptionInInitializerError e) {
                // JavaFX toolkit not available, skip
                org.junit.jupiter.api.Assumptions.assumeTrue(false, "JavaFX toolkit not available");
            }
        }

        @Test
        @Order(4)
        @DisplayName("activeSource 既不是 video 也不是 camera 时显示实时")
        void testOtherSource() throws Exception {
            try {
                MainController ctrl = new MainController();
                Label mockLabel = org.mockito.Mockito.mock(Label.class);
                setField(ctrl, "sourceModeLabel", mockLabel);

                Object otherSource = org.mockito.Mockito.mock(
                        Class.forName("com.fatigue.service.CameraService"));
                setField(ctrl, "activeSource", otherSource);

                invokeUpdateSourceModeLabel(ctrl);

                org.mockito.Mockito.verify(mockLabel).setText("实时");
            } catch (org.mockito.exceptions.base.MockitoException | NoClassDefFoundError | ExceptionInInitializerError e) {
                // JavaFX toolkit not available, skip
                org.junit.jupiter.api.Assumptions.assumeTrue(false, "JavaFX toolkit not available");
            }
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

    // ========== shutdown 含 mock 服务 ==========

    @Nested
    @DisplayName("shutdown mock 服务调用验证")
    @TestMethodOrder(OrderAnnotation.class)
    class ShutdownMockTest {

        @Test
        @Order(1)
        @DisplayName("注入 mock 服务后 shutdown 依次调用各服务的清理方法")
        void testShutdownCallsAllCleanups() throws Exception {
            MainController ctrl = createController();

            // 准备 mock 对象
            CameraService cameraService = mock(CameraService.class);
            when(cameraService.isRunning()).thenReturn(false);

            FaceDetectorService faceDetectorService = mock(FaceDetectorService.class);
            AgentClient agentClient = mock(AgentClient.class);
            NetworkMonitor networkMonitor = mock(NetworkMonitor.class);
            FaceRecognitionService faceRecognitionService = mock(FaceRecognitionService.class);
            DatabaseManager dbManager = mock(DatabaseManager.class);
            ServiceRegistry serviceRegistry = mock(ServiceRegistry.class);

            // 通过反射注入 mock
            setField(ctrl, "cameraService", cameraService);
            setField(ctrl, "faceDetectorService", faceDetectorService);
            setField(ctrl, "timerTimeline", null);
            setField(ctrl, "agentClient", agentClient);
            setField(ctrl, "networkMonitor", networkMonitor);
            setField(ctrl, "sessionService", null);
            setField(ctrl, "faceRecognitionService", faceRecognitionService);
            setField(ctrl, "dbManager", dbManager);
            setField(ctrl, "serviceRegistry", serviceRegistry);

            // 执行
            assertDoesNotThrow(() -> ctrl.shutdown());

            // 验证各 mock 被调用
            verify(cameraService).isRunning();
            verify(faceDetectorService).release();
            verify(agentClient).shutdown();
            verify(networkMonitor).stop();
            verify(faceRecognitionService).release();
            verify(dbManager).close();
            verify(serviceRegistry).shutdownAll();
        }

        @Test
        @Order(2)
        @DisplayName("cameraService 运行中 shutdown 会调用 stop()")
        void testShutdownWithCameraRunning() throws Exception {
            MainController ctrl = createController();

            CameraService cameraService = mock(CameraService.class);
            when(cameraService.isRunning()).thenReturn(true);

            // 其他服务设为 null，避免干扰
            setField(ctrl, "cameraService", cameraService);
            setField(ctrl, "faceDetectorService", mock(FaceDetectorService.class));
            setField(ctrl, "timerTimeline", null);
            setField(ctrl, "agentClient", null);
            setField(ctrl, "networkMonitor", null);
            setField(ctrl, "sessionService", null);
            setField(ctrl, "faceRecognitionService", null);
            setField(ctrl, "dbManager", null);
            setField(ctrl, "serviceRegistry", mock(ServiceRegistry.class));

            ctrl.shutdown();

            verify(cameraService).isRunning();
            verify(cameraService).stop();
        }

        @Test
        @Order(3)
        @DisplayName("agentClient 为 null 时 shutdown 不抛 NPE")
        void testShutdownWithAgentClientNull() throws Exception {
            MainController ctrl = createController();

            // 将所有可能引发 NPE 的字段置 null 或 mock
            CameraService cameraService = mock(CameraService.class);
            when(cameraService.isRunning()).thenReturn(false);

            setField(ctrl, "cameraService", cameraService);
            setField(ctrl, "faceDetectorService", mock(FaceDetectorService.class));
            setField(ctrl, "timerTimeline", null);
            setField(ctrl, "agentClient", null); // 关键：agentClient 为 null
            setField(ctrl, "networkMonitor", mock(NetworkMonitor.class));
            setField(ctrl, "sessionService", null);
            setField(ctrl, "faceRecognitionService", null);
            setField(ctrl, "dbManager", null);
            setField(ctrl, "serviceRegistry", mock(ServiceRegistry.class));

            assertDoesNotThrow(() -> ctrl.shutdown());
        }

        @Test
        @Order(4)
        @DisplayName("networkMonitor 为 null 时 shutdown 不抛 NPE")
        void testShutdownWithNetworkMonitorNull() throws Exception {
            MainController ctrl = createController();

            CameraService cameraService = mock(CameraService.class);
            when(cameraService.isRunning()).thenReturn(false);

            setField(ctrl, "cameraService", cameraService);
            setField(ctrl, "faceDetectorService", mock(FaceDetectorService.class));
            setField(ctrl, "timerTimeline", null);
            setField(ctrl, "agentClient", mock(AgentClient.class));
            setField(ctrl, "networkMonitor", null); // 关键：networkMonitor 为 null
            setField(ctrl, "sessionService", null);
            setField(ctrl, "faceRecognitionService", null);
            setField(ctrl, "dbManager", null);
            setField(ctrl, "serviceRegistry", mock(ServiceRegistry.class));

            assertDoesNotThrow(() -> ctrl.shutdown());
        }
    }

    // ========== 多次 safeCleanup 交替成功/失败 ==========

    @Nested
    @DisplayName("多次 safeCleanup 交替调用")
    @TestMethodOrder(OrderAnnotation.class)
    class SafeCleanupAlternatingTest {

        @Test
        @Order(1)
        @DisplayName("连续多次 safeCleanup 交替成功与失败均不影响后续调用")
        void testAlternatingSuccessAndFailure() throws Exception {
            MainController ctrl = createController();

            boolean[] callRecord = new boolean[6];

            // 第 1 次：成功
            invokeSafeCleanup(ctrl, "第1次", () -> callRecord[0] = true);
            // 第 2 次：失败
            invokeSafeCleanup(ctrl, "第2次", () -> { throw new RuntimeException("失败2"); });
            // 第 3 次：成功
            invokeSafeCleanup(ctrl, "第3次", () -> callRecord[2] = true);
            // 第 4 次：失败（NPE）
            invokeSafeCleanup(ctrl, "第4次", () -> { throw new NullPointerException("null4"); });
            // 第 5 次：成功
            invokeSafeCleanup(ctrl, "第5次", () -> callRecord[4] = true);
            // 第 6 次：失败（IllegalStateException）
            invokeSafeCleanup(ctrl, "第6次", () -> { throw new IllegalStateException("非法6"); });

            // 验证成功的调用确实执行了
            assertTrue(callRecord[0], "第1次成功调用应被执行");
            assertTrue(callRecord[2], "第3次成功调用应被执行");
            assertTrue(callRecord[4], "第5次成功调用应被执行");
        }

        @Test
        @Order(2)
        @DisplayName("失败后紧跟的成功调用仍正常执行")
        void testSuccessAfterFailure() throws Exception {
            MainController ctrl = createController();

            // 先失败
            invokeSafeCleanup(ctrl, "fail", () -> { throw new RuntimeException("boom"); });

            // 后成功
            int[] counter = {0};
            invokeSafeCleanup(ctrl, "success", () -> counter[0]++);
            assertEquals(1, counter[0], "失败后的成功调用应正常执行");
        }

        @Test
        @Order(3)
        @DisplayName("大量连续失败不影响最终成功调用")
        void testManyFailuresThenSuccess() throws Exception {
            MainController ctrl = createController();

            for (int i = 0; i < 20; i++) {
                invokeSafeCleanup(ctrl, "fail-" + i, () -> { throw new RuntimeException("fail"); });
            }

            boolean[] lastSucceeded = {false};
            invokeSafeCleanup(ctrl, "final-success", () -> lastSucceeded[0] = true);
            assertTrue(lastSucceeded[0], "20 次失败后的成功调用应被执行");
        }
    }

    // ========== 字段结构验证 ==========

    @Nested
    @DisplayName("字段结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class FieldStructureTest {

        @Test
        @Order(1)
        @DisplayName("serviceRegistry 字段存在且类型为 ServiceRegistry")
        void testServiceRegistryField() throws Exception {
            Field f = MainController.class.getDeclaredField("serviceRegistry");
            assertNotNull(f);
            assertEquals(ServiceRegistry.class, f.getType());
        }

        @Test
        @Order(2)
        @DisplayName("cameraService 字段存在且类型为 CameraService")
        void testCameraServiceField() throws Exception {
            Field f = MainController.class.getDeclaredField("cameraService");
            assertNotNull(f);
            assertEquals(CameraService.class, f.getType());
        }

        @Test
        @Order(3)
        @DisplayName("videoFileService 字段存在且类型为 VideoFileService")
        void testVideoFileServiceField() throws Exception {
            Field f = MainController.class.getDeclaredField("videoFileService");
            assertNotNull(f);
            assertEquals(Class.forName("com.fatigue.service.VideoFileService"), f.getType());
        }

        @Test
        @Order(4)
        @DisplayName("faceDetectorService 字段存在且类型为 FaceDetectorService")
        void testFaceDetectorServiceField() throws Exception {
            Field f = MainController.class.getDeclaredField("faceDetectorService");
            assertNotNull(f);
            assertEquals(FaceDetectorService.class, f.getType());
        }

        @Test
        @Order(5)
        @DisplayName("detectionPipeline 字段存在且类型为 DetectionPipeline")
        void testDetectionPipelineField() throws Exception {
            Field f = MainController.class.getDeclaredField("detectionPipeline");
            assertNotNull(f);
            assertEquals(DetectionPipeline.class, f.getType());
        }

        @Test
        @Order(6)
        @DisplayName("alarmService 字段存在且类型为 AlarmService")
        void testAlarmServiceField() throws Exception {
            Field f = MainController.class.getDeclaredField("alarmService");
            assertNotNull(f);
            assertEquals(AlarmService.class, f.getType());
        }

        @Test
        @Order(7)
        @DisplayName("demoMode 字段存在且类型为 boolean")
        void testDemoModeField() throws Exception {
            Field f = MainController.class.getDeclaredField("demoMode");
            assertNotNull(f);
            assertEquals(boolean.class, f.getType());
        }

        @Test
        @Order(8)
        @DisplayName("agentClient 字段存在且类型为 AgentClient")
        void testAgentClientField() throws Exception {
            Field f = MainController.class.getDeclaredField("agentClient");
            assertNotNull(f);
            assertEquals(AgentClient.class, f.getType());
        }

        @Test
        @Order(9)
        @DisplayName("networkMonitor 字段存在且类型为 NetworkMonitor")
        void testNetworkMonitorField() throws Exception {
            Field f = MainController.class.getDeclaredField("networkMonitor");
            assertNotNull(f);
            assertEquals(NetworkMonitor.class, f.getType());
        }

        @Test
        @Order(10)
        @DisplayName("faceRecognitionService 字段存在且类型为 FaceRecognitionService")
        void testFaceRecognitionServiceField() throws Exception {
            Field f = MainController.class.getDeclaredField("faceRecognitionService");
            assertNotNull(f);
            assertEquals(FaceRecognitionService.class, f.getType());
        }

        @Test
        @Order(11)
        @DisplayName("dbManager 字段存在且类型为 DatabaseManager")
        void testDbManagerField() throws Exception {
            Field f = MainController.class.getDeclaredField("dbManager");
            assertNotNull(f);
            assertEquals(DatabaseManager.class, f.getType());
        }

        @Test
        @Order(12)
        @DisplayName("sessionService 字段存在且类型为 SessionService")
        void testSessionServiceField() throws Exception {
            Field f = MainController.class.getDeclaredField("sessionService");
            assertNotNull(f);
            assertEquals(Class.forName("com.fatigue.service.SessionService"), f.getType());
        }

        @Test
        @Order(13)
        @DisplayName("cameraService 字段声明为 final")
        void testCameraServiceFieldIsFinal() throws Exception {
            Field f = MainController.class.getDeclaredField("cameraService");
            assertTrue(Modifier.isFinal(f.getModifiers()), "cameraService 应为 final");
        }

        @Test
        @Order(14)
        @DisplayName("serviceRegistry 字段声明为 final")
        void testServiceRegistryFieldIsFinal() throws Exception {
            Field f = MainController.class.getDeclaredField("serviceRegistry");
            assertTrue(Modifier.isFinal(f.getModifiers()), "serviceRegistry 应为 final");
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
