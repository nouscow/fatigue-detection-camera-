package com.fatigue;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GenSounds 单元测试 — 通过反射访问包私有方法，覆盖音效生成的纯数学逻辑。
 */
@DisplayName("GenSounds 音效生成测试")
@TestMethodOrder(OrderAnnotation.class)
class GenSoundsTest {

    private static final Class<?> CLS = com.fatigue.tools.GenSounds.class;

    private static double invokeFadeEnvelope(int sample, int total, int fade) throws Exception {
        Method m = CLS.getDeclaredMethod("fadeEnvelope", int.class, int.class, int.class);
        m.setAccessible(true);
        return (double) m.invoke(null, sample, total, fade);
    }

    private static byte[] invokeGenerateTone(double freq, double dur, double vol) throws Exception {
        Method m = CLS.getDeclaredMethod("generateTone", double.class, double.class, double.class);
        m.setAccessible(true);
        return (byte[]) m.invoke(null, freq, dur, vol);
    }

    private static byte[] invokeGenerateDualTone(double f1, double f2, double dur, double vol) throws Exception {
        Method m = CLS.getDeclaredMethod("generateDualTone", double.class, double.class, double.class, double.class);
        m.setAccessible(true);
        return (byte[]) m.invoke(null, f1, f2, dur, vol);
    }

    private static byte[] invokeGenerateAlert(double dur, double vol) throws Exception {
        Method m = CLS.getDeclaredMethod("generateAlert", double.class, double.class);
        m.setAccessible(true);
        return (byte[]) m.invoke(null, dur, vol);
    }

    private static byte[] invokeGenerateDecayTone(double freq, double dur, double vol) throws Exception {
        Method m = CLS.getDeclaredMethod("generateDecayTone", double.class, double.class, double.class);
        m.setAccessible(true);
        return (byte[]) m.invoke(null, freq, dur, vol);
    }

    // ========== fadeEnvelope ==========

    @Nested
    @DisplayName("fadeEnvelope 淡入淡出包络")
    @TestMethodOrder(OrderAnnotation.class)
    class FadeEnvelopeTests {

        @Test
        @Order(1)
        @DisplayName("淡入区域: sample < fadeSamples → 线性递增")
        void fadeIn() throws Exception {
            assertEquals(0.5, invokeFadeEnvelope(50, 1000, 100), 0.001);
        }

        @Test
        @Order(2)
        @DisplayName("淡入起点: sample = 0 → 0.0")
        void fadeInStart() throws Exception {
            assertEquals(0.0, invokeFadeEnvelope(0, 1000, 100), 0.001);
        }

        @Test
        @Order(3)
        @DisplayName("淡出区域: sample > total - fadeSamples → 线性递减")
        void fadeOut() throws Exception {
            assertEquals(0.5, invokeFadeEnvelope(950, 1000, 100), 0.001);
        }

        @Test
        @Order(4)
        @DisplayName("中间区域: 返回 1.0")
        void middle() throws Exception {
            assertEquals(1.0, invokeFadeEnvelope(500, 1000, 100), 0.001);
        }

        @Test
        @Order(5)
        @DisplayName("淡入终点: sample = fadeSamples → 1.0")
        void fadeInEnd() throws Exception {
            assertEquals(1.0, invokeFadeEnvelope(100, 1000, 100), 0.001);
        }
    }

    // ========== generateTone ==========

    @Nested
    @DisplayName("generateTone 单音生成")
    @TestMethodOrder(OrderAnnotation.class)
    class GenerateToneTests {

        @Test
        @Order(1)
        @DisplayName("生成正确长度的 PCM 数据")
        void correctLength() throws Exception {
            byte[] data = invokeGenerateTone(800, 0.3, 0.8);
            int expectedSamples = (int) (44100 * 0.3);
            assertEquals(expectedSamples * 2, data.length);
        }

        @Test
        @Order(2)
        @DisplayName("零音量 → 全零数据")
        void zeroVolume() throws Exception {
            byte[] data = invokeGenerateTone(440, 0.1, 0.0);
            for (byte b : data) {
                assertEquals(0, b);
            }
        }

        @Test
        @Order(3)
        @DisplayName("非零音量 → 存在非零数据")
        void nonZeroData() throws Exception {
            byte[] data = invokeGenerateTone(440, 0.1, 0.8);
            boolean hasNonZero = false;
            for (byte b : data) {
                if (b != 0) { hasNonZero = true; break; }
            }
            assertTrue(hasNonZero);
        }
    }

    // ========== generateDualTone ==========

    @Nested
    @DisplayName("generateDualTone 双音生成")
    @TestMethodOrder(OrderAnnotation.class)
    class GenerateDualToneTests {

        @Test
        @Order(1)
        @DisplayName("生成正确长度的 PCM 数据")
        void correctLength() throws Exception {
            byte[] data = invokeGenerateDualTone(1200, 1600, 0.5, 0.7);
            int expectedSamples = (int) (44100 * 0.5);
            assertEquals(expectedSamples * 2, data.length);
        }

        @Test
        @Order(2)
        @DisplayName("数据非空")
        void nonEmpty() throws Exception {
            byte[] data = invokeGenerateDualTone(800, 1000, 0.2, 0.5);
            assertTrue(data.length > 0);
        }
    }

    // ========== generateAlert ==========

    @Nested
    @DisplayName("generateAlert 警报生成")
    @TestMethodOrder(OrderAnnotation.class)
    class GenerateAlertTests {

        @Test
        @Order(1)
        @DisplayName("生成正确长度的 PCM 数据")
        void correctLength() throws Exception {
            byte[] data = invokeGenerateAlert(0.8, 0.9);
            int expectedSamples = (int) (44100 * 0.8);
            assertEquals(expectedSamples * 2, data.length);
        }
    }

    // ========== generateDecayTone ==========

    @Nested
    @DisplayName("generateDecayTone 衰减音生成")
    @TestMethodOrder(OrderAnnotation.class)
    class GenerateDecayToneTests {

        @Test
        @Order(1)
        @DisplayName("生成正确长度的 PCM 数据")
        void correctLength() throws Exception {
            byte[] data = invokeGenerateDecayTone(1000, 0.4, 0.7);
            int expectedSamples = (int) (44100 * 0.4);
            assertEquals(expectedSamples * 2, data.length);
        }
    }

    // ========== 方法签名验证 ==========

    @Nested
    @DisplayName("方法签名验证")
    @TestMethodOrder(OrderAnnotation.class)
    class MethodSignatureTests {

        @Test
        @Order(1)
        @DisplayName("fadeEnvelope 为静态方法")
        void fadeEnvelopeIsStatic() throws Exception {
            Method m = CLS.getDeclaredMethod("fadeEnvelope", int.class, int.class, int.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
        }

        @Test
        @Order(2)
        @DisplayName("generateTone 为静态方法")
        void generateToneIsStatic() throws Exception {
            Method m = CLS.getDeclaredMethod("generateTone", double.class, double.class, double.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
        }
    }
}
