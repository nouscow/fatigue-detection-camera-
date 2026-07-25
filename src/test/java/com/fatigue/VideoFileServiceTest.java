package com.fatigue;

import com.fatigue.service.CameraService;
import com.fatigue.service.VideoFileService;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;
import org.junit.jupiter.api.*;
import org.mockito.*;

import java.io.File;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * VideoFileService 单元测试
 */
@DisplayName("VideoFileService 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class VideoFileServiceTest {

    private VideoFileService service;

    @BeforeEach
    void setUp() {
        service = new VideoFileService();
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
        @DisplayName("默认循环播放为 true")
        void defaultLoopIsTrue() {
            assertTrue(service.isLoop());
        }

        @Test
        @Order(3)
        @DisplayName("setLoop 修改循环设置")
        void setLoop() {
            service.setLoop(false);
            assertFalse(service.isLoop());
            service.setLoop(true);
            assertTrue(service.isLoop());
        }

        @Test
        @Order(4)
        @DisplayName("未加载文件时 getCurrentFile 返回 null")
        void currentFileInitiallyNull() {
            assertNull(service.getCurrentFile());
        }

        @Test
        @Order(5)
        @DisplayName("setFrameCallback 不抛异常")
        void setFrameCallback() {
            assertDoesNotThrow(() -> service.setFrameCallback(frame -> {}));
        }
    }

    // ========== start 前置条件 ==========

    @Nested
    @DisplayName("start 前置条件")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class StartPreconditions {

        @Test
        @Order(1)
        @DisplayName("未加载文件时 start 抛 IllegalStateException")
        void startWithoutLoadFile() {
            Exception ex = assertThrows(Exception.class, () -> service.start());
            assertTrue(ex instanceof IllegalStateException, "应抛 IllegalStateException");
        }
    }

    // ========== loadFile 异常 ==========

    @Nested
    @DisplayName("loadFile 异常处理")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class LoadFileExceptions {

        @Test
        @Order(1)
        @DisplayName("文件不存在时抛 FileNotFoundException")
        void fileNotFound() {
            File nonExistent = new File("/nonexistent/video.mp4");
            assertThrows(Exception.class, () -> service.loadFile(nonExistent));
        }
    }

    // ========== loadFile + start + stop (使用 MockedConstruction) ==========

    @Nested
    @DisplayName("loadFile / start / stop 完整流程")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class FullLifecycle {

        @Test
        @Order(1)
        @DisplayName("loadFile 成功设置 currentFile")
        void loadFileSetsCurrentFile() throws Exception {
            File tempFile = File.createTempFile("test_video", ".mp4");
            tempFile.deleteOnExit();

            try (MockedConstruction<FFmpegFrameGrabber> mocked = mockConstruction(FFmpegFrameGrabber.class,
                    (mock, context) -> {
                        when(mock.getFrameRate()).thenReturn(25.0);
                        when(mock.getImageWidth()).thenReturn(640);
                        when(mock.getImageHeight()).thenReturn(480);
                    })) {

                service.loadFile(tempFile);
                assertEquals(tempFile, service.getCurrentFile());
            }
        }

        @Test
        @Order(2)
        @DisplayName("loadFile 调用 grabber.start()")
        void loadFileStartsGrabber() throws Exception {
            File tempFile = File.createTempFile("test_video", ".mp4");
            tempFile.deleteOnExit();

            try (MockedConstruction<FFmpegFrameGrabber> mocked = mockConstruction(FFmpegFrameGrabber.class,
                    (mock, context) -> {
                        when(mock.getFrameRate()).thenReturn(25.0);
                    })) {

                service.loadFile(tempFile);

                FFmpegFrameGrabber grabber = mocked.constructed().get(0);
                verify(grabber).setImageWidth(640);
                verify(grabber).setImageHeight(480);
                verify(grabber).start();
            }
        }

        @Test
        @Order(3)
        @DisplayName("start 后 isRunning 为 true")
        void startSetsRunning() throws Exception {
            File tempFile = File.createTempFile("test_video", ".mp4");
            tempFile.deleteOnExit();

            try (MockedConstruction<FFmpegFrameGrabber> mocked = mockConstruction(FFmpegFrameGrabber.class,
                    (mock, context) -> {
                        when(mock.getFrameRate()).thenReturn(25.0);
                        when(mock.grab()).thenReturn(null); // 立即结束
                    })) {

                service.loadFile(tempFile);
                service.setLoop(false); // 不循环，播放完就停
                service.start();
                assertTrue(service.isRunning());

                // 等待播放线程结束
                Thread.sleep(200);
            }
        }

        @Test
        @Order(4)
        @DisplayName("stop 后 isRunning 为 false")
        void stopClearsRunning() throws Exception {
            File tempFile = File.createTempFile("test_video", ".mp4");
            tempFile.deleteOnExit();

            try (MockedConstruction<FFmpegFrameGrabber> mocked = mockConstruction(FFmpegFrameGrabber.class,
                    (mock, context) -> {
                        when(mock.getFrameRate()).thenReturn(25.0);
                        // grab 返回持续非空帧以保持运行
                        Frame frame = new Frame();
                        frame.image = null; // 非图像帧会被跳过
                        when(mock.grab()).thenReturn(frame);
                    })) {

                service.loadFile(tempFile);
                service.start();
                assertTrue(service.isRunning());

                service.stop();
                assertFalse(service.isRunning());
            }
        }

        @Test
        @Order(5)
        @DisplayName("重复 start 不抛异常")
        void doubleStart() throws Exception {
            File tempFile = File.createTempFile("test_video", ".mp4");
            tempFile.deleteOnExit();

            try (MockedConstruction<FFmpegFrameGrabber> mocked = mockConstruction(FFmpegFrameGrabber.class,
                    (mock, context) -> {
                        when(mock.getFrameRate()).thenReturn(25.0);
                        when(mock.grab()).thenReturn(null);
                    })) {

                service.loadFile(tempFile);
                service.setLoop(false);
                service.start();
                assertDoesNotThrow(() -> service.start()); // 第二次 start 应直接返回

                Thread.sleep(200);
            }
        }

        @Test
        @Order(6)
        @DisplayName("stop 在未 start 时不抛异常")
        void stopWithoutStart() {
            assertDoesNotThrow(() -> service.stop());
        }

        @Test
        @Order(7)
        @DisplayName("loadFile 在 running 时先 stop")
        void loadFileWhileRunning() throws Exception {
            File tempFile1 = File.createTempFile("test_video1", ".mp4");
            File tempFile2 = File.createTempFile("test_video2", ".mp4");
            tempFile1.deleteOnExit();
            tempFile2.deleteOnExit();

            try (MockedConstruction<FFmpegFrameGrabber> mocked = mockConstruction(FFmpegFrameGrabber.class,
                    (mock, context) -> {
                        when(mock.getFrameRate()).thenReturn(25.0);
                        Frame frame = new Frame();
                        frame.image = null;
                        when(mock.grab()).thenReturn(frame);
                    })) {

                service.loadFile(tempFile1);
                service.start();
                assertTrue(service.isRunning());

                // 加载新文件应先停止当前播放
                service.loadFile(tempFile2);
                assertEquals(tempFile2, service.getCurrentFile());
            }
        }

        @Test
        @Order(8)
        @DisplayName("帧回调在播放时被调用")
        void frameCallbackInvoked() throws Exception {
            File tempFile = File.createTempFile("test_video", ".mp4");
            tempFile.deleteOnExit();

            try (MockedConstruction<FFmpegFrameGrabber> mocked = mockConstruction(FFmpegFrameGrabber.class,
                    (mock, context) -> {
                        when(mock.getFrameRate()).thenReturn(30.0);
                        // 返回有图像内容的帧
                        Frame imageFrame = new Frame(640, 480, org.bytedeco.javacv.Frame.DEPTH_UBYTE, 3);
                        // 第一次返回图像帧，后续返回 null 结束
                        when(mock.grab()).thenReturn(imageFrame).thenReturn(null);
                    })) {

                CameraService.FrameCallback callback = mock(CameraService.FrameCallback.class);
                service.setFrameCallback(callback);
                service.loadFile(tempFile);
                service.setLoop(false);
                service.start();

                // 等待播放线程处理
                Thread.sleep(300);

                verify(callback, atLeastOnce()).onFrame(any(Frame.class));
            }
        }
    }
}
