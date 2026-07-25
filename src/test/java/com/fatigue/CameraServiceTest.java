package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.service.CameraService;
import com.fatigue.service.audit.AuditLogger;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameGrabber;
import org.junit.jupiter.api.*;
import org.mockito.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * CameraService 单元测试
 */
@DisplayName("CameraService 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CameraServiceTest {

    private CameraService service;

    @BeforeEach
    void setUp() {
        service = new CameraService();
    }

    // ========== 基本属性 ==========

    @Nested
    @DisplayName("基本属性")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class BasicProperties {

        @Test
        @Order(1)
        @DisplayName("初始状态 isRunning 为 false")
        void initiallyNotRunning() {
            assertFalse(service.isRunning());
        }

        @Test
        @Order(2)
        @DisplayName("setFrameCallback 不抛异常")
        void setFrameCallback() {
            assertDoesNotThrow(() -> service.setFrameCallback(frame -> {}));
        }

        @Test
        @Order(3)
        @DisplayName("setFrameCallback 设为 null 不抛异常")
        void setFrameCallbackNull() {
            assertDoesNotThrow(() -> service.setFrameCallback(null));
        }
    }

    // ========== start / stop 生命周期 ==========

    @Nested
    @DisplayName("start / stop 生命周期")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class Lifecycle {

        @Test
        @Order(1)
        @DisplayName("start 成功启动摄像头")
        void startSuccess() throws Exception {
            try (MockedStatic<AppConfig> configMock = mockStatic(AppConfig.class);
                 MockedStatic<AuditLogger> auditMock = mockStatic(AuditLogger.class);
                 MockedConstruction<OpenCVFrameGrabber> grabberMock = mockConstruction(OpenCVFrameGrabber.class,
                         (mock, context) -> {
                             // start() 正常执行
                         })) {

                AppConfig mockConfig = mock(AppConfig.class);
                when(mockConfig.getCameraIndex()).thenReturn(0);
                configMock.when(AppConfig::getInstance).thenReturn(mockConfig);

                AuditLogger mockAudit = mock(AuditLogger.class);
                auditMock.when(AuditLogger::getInstance).thenReturn(mockAudit);

                service.start();

                assertTrue(service.isRunning());

                OpenCVFrameGrabber grabber = grabberMock.constructed().get(0);
                verify(grabber).setImageWidth(640);
                verify(grabber).setImageHeight(480);
                verify(grabber).start();

                service.stop();
            }
        }

        @Test
        @Order(2)
        @DisplayName("重复 start 不抛异常且保持运行")
        void doubleStart() throws Exception {
            try (MockedStatic<AppConfig> configMock = mockStatic(AppConfig.class);
                 MockedStatic<AuditLogger> auditMock = mockStatic(AuditLogger.class);
                 MockedConstruction<OpenCVFrameGrabber> grabberMock = mockConstruction(OpenCVFrameGrabber.class)) {

                AppConfig mockConfig = mock(AppConfig.class);
                when(mockConfig.getCameraIndex()).thenReturn(0);
                configMock.when(AppConfig::getInstance).thenReturn(mockConfig);

                AuditLogger mockAudit = mock(AuditLogger.class);
                auditMock.when(AuditLogger::getInstance).thenReturn(mockAudit);

                service.start();
                assertTrue(service.isRunning());

                // 第二次 start 应直接返回
                assertDoesNotThrow(() -> service.start());
                assertTrue(service.isRunning());

                // 只创建了一个 grabber
                assertEquals(1, grabberMock.constructed().size());

                service.stop();
            }
        }

        @Test
        @Order(3)
        @DisplayName("stop 后 isRunning 为 false")
        void stopClearsRunning() throws Exception {
            try (MockedStatic<AppConfig> configMock = mockStatic(AppConfig.class);
                 MockedStatic<AuditLogger> auditMock = mockStatic(AuditLogger.class);
                 MockedConstruction<OpenCVFrameGrabber> grabberMock = mockConstruction(OpenCVFrameGrabber.class)) {

                AppConfig mockConfig = mock(AppConfig.class);
                when(mockConfig.getCameraIndex()).thenReturn(0);
                configMock.when(AppConfig::getInstance).thenReturn(mockConfig);

                AuditLogger mockAudit = mock(AuditLogger.class);
                auditMock.when(AuditLogger::getInstance).thenReturn(mockAudit);

                service.start();
                assertTrue(service.isRunning());

                service.stop();
                assertFalse(service.isRunning());
            }
        }

        @Test
        @Order(4)
        @DisplayName("stop 在未 start 时不抛异常")
        void stopWithoutStart() {
            assertDoesNotThrow(() -> service.stop());
        }

        @Test
        @Order(5)
        @DisplayName("stop 释放 grabber 资源")
        void stopReleasesGrabber() throws Exception {
            try (MockedStatic<AppConfig> configMock = mockStatic(AppConfig.class);
                 MockedStatic<AuditLogger> auditMock = mockStatic(AuditLogger.class);
                 MockedConstruction<OpenCVFrameGrabber> grabberMock = mockConstruction(OpenCVFrameGrabber.class)) {

                AppConfig mockConfig = mock(AppConfig.class);
                when(mockConfig.getCameraIndex()).thenReturn(0);
                configMock.when(AppConfig::getInstance).thenReturn(mockConfig);

                AuditLogger mockAudit = mock(AuditLogger.class);
                auditMock.when(AuditLogger::getInstance).thenReturn(mockAudit);

                service.start();
                service.stop();

                OpenCVFrameGrabber grabber = grabberMock.constructed().get(0);
                verify(grabber).stop();
                verify(grabber).release();
            }
        }

        @Test
        @Order(6)
        @DisplayName("start 使用 AppConfig 中的 cameraIndex")
        void usesConfiguredCameraIndex() throws Exception {
            try (MockedStatic<AppConfig> configMock = mockStatic(AppConfig.class);
                 MockedStatic<AuditLogger> auditMock = mockStatic(AuditLogger.class);
                 MockedConstruction<OpenCVFrameGrabber> grabberMock = mockConstruction(OpenCVFrameGrabber.class)) {

                AppConfig mockConfig = mock(AppConfig.class);
                when(mockConfig.getCameraIndex()).thenReturn(2);
                configMock.when(AppConfig::getInstance).thenReturn(mockConfig);

                AuditLogger mockAudit = mock(AuditLogger.class);
                auditMock.when(AuditLogger::getInstance).thenReturn(mockAudit);

                service.start();

                // 验证构造了一个 grabber（cameraIndex=2 来自 mock 的 AppConfig）
                assertEquals(1, grabberMock.constructed().size());

                service.stop();
            }
        }
    }

    // ========== captureLoop 帧回调 ==========

    @Nested
    @DisplayName("captureLoop 帧采集")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class CaptureLoop {

        @Test
        @Order(1)
        @DisplayName("grab 返回帧时回调被调用")
        void frameCallbackInvoked() throws Exception {
            try (MockedStatic<AppConfig> configMock = mockStatic(AppConfig.class);
                 MockedStatic<AuditLogger> auditMock = mockStatic(AuditLogger.class);
                 MockedConstruction<OpenCVFrameGrabber> grabberMock = mockConstruction(OpenCVFrameGrabber.class,
                         (mock, context) -> {
                             Frame frame = new Frame(640, 480, Frame.DEPTH_UBYTE, 3);
                             // 第一次返回帧，后续返回 null
                             when(mock.grab()).thenReturn(frame).thenReturn(null).thenReturn(null);
                         })) {

                AppConfig mockConfig = mock(AppConfig.class);
                when(mockConfig.getCameraIndex()).thenReturn(0);
                configMock.when(AppConfig::getInstance).thenReturn(mockConfig);

                AuditLogger mockAudit = mock(AuditLogger.class);
                auditMock.when(AuditLogger::getInstance).thenReturn(mockAudit);

                CameraService.FrameCallback callback = mock(CameraService.FrameCallback.class);
                service.setFrameCallback(callback);

                service.start();
                // 等待采集线程处理
                Thread.sleep(300);

                verify(callback, atLeastOnce()).onFrame(any(Frame.class));

                service.stop();
            }
        }

        @Test
        @Order(2)
        @DisplayName("grab 返回 null 时不回调")
        void nullFrameNoCallback() throws Exception {
            try (MockedStatic<AppConfig> configMock = mockStatic(AppConfig.class);
                 MockedStatic<AuditLogger> auditMock = mockStatic(AuditLogger.class);
                 MockedConstruction<OpenCVFrameGrabber> grabberMock = mockConstruction(OpenCVFrameGrabber.class,
                         (mock, context) -> {
                             when(mock.grab()).thenReturn(null);
                         })) {

                AppConfig mockConfig = mock(AppConfig.class);
                when(mockConfig.getCameraIndex()).thenReturn(0);
                configMock.when(AppConfig::getInstance).thenReturn(mockConfig);

                AuditLogger mockAudit = mock(AuditLogger.class);
                auditMock.when(AuditLogger::getInstance).thenReturn(mockAudit);

                CameraService.FrameCallback callback = mock(CameraService.FrameCallback.class);
                service.setFrameCallback(callback);

                service.start();
                Thread.sleep(200);

                verify(callback, never()).onFrame(any());

                service.stop();
            }
        }

        @Test
        @Order(3)
        @DisplayName("未设置回调时 grab 成功不抛异常")
        void noCallbackNoError() throws Exception {
            try (MockedStatic<AppConfig> configMock = mockStatic(AppConfig.class);
                 MockedStatic<AuditLogger> auditMock = mockStatic(AuditLogger.class);
                 MockedConstruction<OpenCVFrameGrabber> grabberMock = mockConstruction(OpenCVFrameGrabber.class,
                         (mock, context) -> {
                             Frame frame = new Frame(640, 480, Frame.DEPTH_UBYTE, 3);
                             when(mock.grab()).thenReturn(frame);
                         })) {

                AppConfig mockConfig = mock(AppConfig.class);
                when(mockConfig.getCameraIndex()).thenReturn(0);
                configMock.when(AppConfig::getInstance).thenReturn(mockConfig);

                AuditLogger mockAudit = mock(AuditLogger.class);
                auditMock.when(AuditLogger::getInstance).thenReturn(mockAudit);

                // 不设置回调
                service.start();
                Thread.sleep(200);

                // 不抛异常即可
                service.stop();
            }
        }
    }
}
