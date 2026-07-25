package com.fatigue;

import com.fatigue.util.FrameConverter;
import org.bytedeco.javacv.Frame;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FrameConverter 单元测试 — 覆盖帧转换器的可测试逻辑。
 *
 * <p>
 * 注意：由于 FrameConverter 深度依赖 JavaFX Toolkit 和 OpenCV 原生库，
 * 部分测试需要初始化 JavaFX 环境。本测试类覆盖不依赖 JavaFX 的路径。
 * </p>
 */
@DisplayName("FrameConverter 测试")
@TestMethodOrder(OrderAnnotation.class)
class FrameConverterTest {

    private FrameConverter converter;

    @BeforeEach
    void setUp() {
        converter = new FrameConverter();
    }

    @AfterEach
    void tearDown() {
        converter.release();
    }

    // ========== convert 空值/边界测试 ==========

    @Nested
    @DisplayName("convert 帧转换")
    @TestMethodOrder(OrderAnnotation.class)
    class ConvertTests {

        @Test
        @Order(1)
        @DisplayName("null 帧返回 null")
        void nullFrame() {
            assertNull(converter.convert(null));
        }

        @Test
        @Order(2)
        @DisplayName("帧的 image 为 null 时返回 null")
        void nullImage() {
            Frame frame = new Frame();
            frame.image = null;
            assertNull(converter.convert(frame));
        }
    }

    // ========== release 测试 ==========

    @Nested
    @DisplayName("release 资源释放")
    @TestMethodOrder(OrderAnnotation.class)
    class ReleaseTests {

        @Test
        @Order(1)
        @DisplayName("release 不抛异常")
        void releaseNoException() {
            assertDoesNotThrow(() -> converter.release());
        }

        @Test
        @Order(2)
        @DisplayName("多次 release 不抛异常")
        void multipleRelease() {
            assertDoesNotThrow(() -> {
                converter.release();
                converter.release();
            });
        }

        @Test
        @Order(3)
        @DisplayName("release 后 convert null 仍正常")
        void convertAfterRelease() {
            converter.release();
            assertNull(converter.convert(null));
        }
    }

    // ========== 内部状态测试 ==========

    @Nested
    @DisplayName("内部状态")
    @TestMethodOrder(OrderAnnotation.class)
    class InternalStateTests {

        @Test
        @Order(1)
        @DisplayName("构造器正确初始化 writeIndex 为 0")
        void initialWriteIndex() throws Exception {
            var field = FrameConverter.class.getDeclaredField("writeIndex");
            field.setAccessible(true);
            assertEquals(0, field.get(converter));
        }

        @Test
        @Order(2)
        @DisplayName("构造器正确初始化 buffers 数组长度为 2")
        void initialBuffersSize() throws Exception {
            var field = FrameConverter.class.getDeclaredField("buffers");
            field.setAccessible(true);
            var buffers = (Object[]) field.get(converter);
            assertEquals(2, buffers.length);
        }

        @Test
        @Order(3)
        @DisplayName("release 后 buffers 被清空")
        void buffersClearedAfterRelease() throws Exception {
            converter.release();
            var field = FrameConverter.class.getDeclaredField("buffers");
            field.setAccessible(true);
            var buffers = (Object[]) field.get(converter);
            assertNull(buffers[0]);
            assertNull(buffers[1]);
        }

        @Test
        @Order(4)
        @DisplayName("release 后 pixelBuffer 被清空")
        void pixelBufferClearedAfterRelease() throws Exception {
            converter.release();
            var field = FrameConverter.class.getDeclaredField("pixelBuffer");
            field.setAccessible(true);
            assertNull(field.get(converter));
        }

        @Test
        @Order(5)
        @DisplayName("release 后 rgbMat 被清空")
        void rgbMatClearedAfterRelease() throws Exception {
            converter.release();
            var field = FrameConverter.class.getDeclaredField("rgbMat");
            field.setAccessible(true);
            assertNull(field.get(converter));
        }
    }
}
