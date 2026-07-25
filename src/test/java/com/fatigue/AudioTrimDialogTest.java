package com.fatigue;

import com.fatigue.controller.settings.AudioTrimDialog;
import com.fatigue.controller.settings.AudioTrimDialog.TrimResult;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.io.File;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AudioTrimDialog 测试类
 *
 * <p>
 * 覆盖 TrimResult record 和 AudioTrimDialog 构造/字段。
 * 不测试 showAndWait()（需要 JavaFX Dialog/Toolkit）。
 * </p>
 */
@DisplayName("音频截取对话框测试")
@TestMethodOrder(OrderAnnotation.class)
public class AudioTrimDialogTest {

    @Nested
    @DisplayName("TrimResult record 测试")
    @TestMethodOrder(OrderAnnotation.class)
    class TrimResultTest {

        @Test
        @Order(1)
        @DisplayName("构造 - 正常起止时间")
        void testConstruction() {
            TrimResult result = new TrimResult(1.0, 5.0);
            assertEquals(1.0, result.startSeconds());
            assertEquals(5.0, result.endSeconds());
        }

        @Test
        @Order(2)
        @DisplayName("构造 - 零秒起始")
        void testZeroStart() {
            TrimResult result = new TrimResult(0.0, 3.5);
            assertEquals(0.0, result.startSeconds());
            assertEquals(3.5, result.endSeconds());
        }

        @Test
        @Order(3)
        @DisplayName("构造 - 最大 7.5 秒范围")
        void testMaxRange() {
            TrimResult result = new TrimResult(0.0, 7.5);
            assertEquals(7.5, result.endSeconds() - result.startSeconds());
        }

        @Test
        @Order(4)
        @DisplayName("构造 - 小数精度")
        void testDecimalPrecision() {
            TrimResult result = new TrimResult(1.234, 5.678);
            assertEquals(1.234, result.startSeconds(), 1e-10);
            assertEquals(5.678, result.endSeconds(), 1e-10);
        }

        @Test
        @Order(5)
        @DisplayName("equals - 相同值相等")
        void testEquals() {
            TrimResult a = new TrimResult(1.0, 5.0);
            TrimResult b = new TrimResult(1.0, 5.0);
            assertEquals(a, b);
        }

        @Test
        @Order(6)
        @DisplayName("equals - 不同值不相等")
        void testNotEquals() {
            TrimResult a = new TrimResult(1.0, 5.0);
            TrimResult b = new TrimResult(2.0, 6.0);
            assertNotEquals(a, b);
        }

        @Test
        @Order(7)
        @DisplayName("hashCode - 相同值 hashCode 相同")
        void testHashCode() {
            TrimResult a = new TrimResult(1.0, 5.0);
            TrimResult b = new TrimResult(1.0, 5.0);
            assertEquals(a.hashCode(), b.hashCode());
        }

        @Test
        @Order(8)
        @DisplayName("toString - 包含起止时间")
        void testToString() {
            TrimResult result = new TrimResult(1.5, 6.5);
            String str = result.toString();
            assertTrue(str.contains("1.5"));
            assertTrue(str.contains("6.5"));
        }
    }

    @Nested
    @DisplayName("AudioTrimDialog 构造测试")
    @TestMethodOrder(OrderAnnotation.class)
    class DialogConstructionTest {

        @Test
        @Order(1)
        @DisplayName("构造 - 正常参数")
        void testConstruction() {
            File audioFile = new File("test.mp3");
            AudioTrimDialog dialog = new AudioTrimDialog(audioFile, 10.0, null);
            assertNotNull(dialog);
        }

        @Test
        @Order(2)
        @DisplayName("构造 - 短音频")
        void testShortAudio() {
            File audioFile = new File("short.wav");
            AudioTrimDialog dialog = new AudioTrimDialog(audioFile, 3.0, null);
            assertNotNull(dialog);
        }

        @Test
        @Order(3)
        @DisplayName("构造 - 长音频")
        void testLongAudio() {
            File audioFile = new File("long.mp3");
            AudioTrimDialog dialog = new AudioTrimDialog(audioFile, 120.0, null);
            assertNotNull(dialog);
        }
    }
}
