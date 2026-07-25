package com.fatigue;

import com.fatigue.model.FatigueState;
import com.fatigue.service.alarm.SoundAlarmHandler;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SoundAlarmHandler 单元测试 — 覆盖声音告警处理器的状态转换和启用/禁用逻辑。
 */
@DisplayName("SoundAlarmHandler 测试")
@TestMethodOrder(OrderAnnotation.class)
class SoundAlarmHandlerTest {

    private SoundAlarmHandler handler;

    @BeforeEach
    void setUp() {
        handler = new SoundAlarmHandler();
    }

    @AfterEach
    void tearDown() {
        handler.shutdown();
    }

    // ========== 基本属性测试 ==========

    @Nested
    @DisplayName("基本属性")
    @TestMethodOrder(OrderAnnotation.class)
    class BasicProperties {

        @Test
        @Order(1)
        @DisplayName("getName 返回 SoundAlarmHandler")
        void getName() {
            assertEquals("SoundAlarmHandler", handler.getName());
        }

        @Test
        @Order(2)
        @DisplayName("默认启用")
        void defaultEnabled() {
            assertTrue(handler.isEnabled());
        }
    }

    // ========== onStateChange 状态转换测试 ==========

    @Nested
    @DisplayName("onStateChange 状态转换")
    @TestMethodOrder(OrderAnnotation.class)
    class OnStateChangeTests {

        @Test
        @Order(1)
        @DisplayName("从 NORMAL 变为 RED 触发告警")
        void normalToRedTriggersAlarm() {
            // 由于没有加载音效文件，playAlarm 不会执行但方法应正常返回
            boolean result = handler.onStateChange(FatigueState.NORMAL, FatigueState.RED);
            assertTrue(result);
        }

        @Test
        @Order(2)
        @DisplayName("从 YELLOW 变为 RED 触发告警")
        void yellowToRedTriggersAlarm() {
            boolean result = handler.onStateChange(FatigueState.YELLOW, FatigueState.RED);
            assertTrue(result);
        }

        @Test
        @Order(3)
        @DisplayName("从 RED 变为 RED 不触发告警（避免重复）")
        void redToRedNoTrigger() {
            boolean result = handler.onStateChange(FatigueState.RED, FatigueState.RED);
            assertFalse(result);
        }

        @Test
        @Order(4)
        @DisplayName("从 NORMAL 变为 YELLOW 不触发告警")
        void normalToYellowNoTrigger() {
            boolean result = handler.onStateChange(FatigueState.NORMAL, FatigueState.YELLOW);
            assertFalse(result);
        }

        @Test
        @Order(5)
        @DisplayName("从 RED 变为 NORMAL 不触发告警")
        void redToNormalNoTrigger() {
            boolean result = handler.onStateChange(FatigueState.RED, FatigueState.NORMAL);
            assertFalse(result);
        }

        @Test
        @Order(6)
        @DisplayName("从 RED 变为 YELLOW 不触发告警")
        void redToYellowNoTrigger() {
            boolean result = handler.onStateChange(FatigueState.RED, FatigueState.YELLOW);
            assertFalse(result);
        }

        @Test
        @Order(7)
        @DisplayName("从 YELLOW 变为 NORMAL 不触发告警")
        void yellowToNormalNoTrigger() {
            boolean result = handler.onStateChange(FatigueState.YELLOW, FatigueState.NORMAL);
            assertFalse(result);
        }
    }

    // ========== 启用/禁用测试 ==========

    @Nested
    @DisplayName("启用/禁用")
    @TestMethodOrder(OrderAnnotation.class)
    class EnableDisableTests {

        @Test
        @Order(1)
        @DisplayName("禁用后状态转换不触发告警")
        void disabledNoTrigger() {
            handler.setEnabled(false);
            boolean result = handler.onStateChange(FatigueState.NORMAL, FatigueState.RED);
            assertFalse(result);
        }

        @Test
        @Order(2)
        @DisplayName("禁用后 isEnabled 返回 false")
        void isEnabledReturnsFalse() {
            handler.setEnabled(false);
            assertFalse(handler.isEnabled());
        }

        @Test
        @Order(3)
        @DisplayName("重新启用后状态转换恢复触发")
        void reEnableTriggers() {
            handler.setEnabled(false);
            assertFalse(handler.onStateChange(FatigueState.NORMAL, FatigueState.RED));

            handler.setEnabled(true);
            assertTrue(handler.onStateChange(FatigueState.NORMAL, FatigueState.RED));
        }

        @Test
        @Order(4)
        @DisplayName("禁用状态下 YELLOW 转换也不触发")
        void disabledYellowNoTrigger() {
            handler.setEnabled(false);
            assertFalse(handler.onStateChange(FatigueState.YELLOW, FatigueState.RED));
        }
    }

    // ========== reload 测试 ==========

    @Nested
    @DisplayName("reload 重载")
    @TestMethodOrder(OrderAnnotation.class)
    class ReloadTests {

        @Test
        @Order(1)
        @DisplayName("reload 不抛异常")
        void reloadNoException() {
            assertDoesNotThrow(() -> handler.reload());
        }

        @Test
        @Order(2)
        @DisplayName("多次 reload 不抛异常")
        void multipleReload() {
            assertDoesNotThrow(() -> {
                handler.reload();
                handler.reload();
            });
        }
    }

    // ========== shutdown 测试 ==========

    @Nested
    @DisplayName("shutdown 关闭")
    @TestMethodOrder(OrderAnnotation.class)
    class ShutdownTests {

        @Test
        @Order(1)
        @DisplayName("shutdown 不抛异常")
        void shutdownNoException() {
            assertDoesNotThrow(() -> handler.shutdown());
        }

        @Test
        @Order(2)
        @DisplayName("多次 shutdown 不抛异常")
        void multipleShutdown() {
            assertDoesNotThrow(() -> {
                handler.shutdown();
                handler.shutdown();
            });
        }

        @Test
        @Order(3)
        @DisplayName("shutdown 后 reload 不抛异常")
        void shutdownThenReload() {
            handler.shutdown();
            assertDoesNotThrow(() -> handler.reload());
        }
    }

    // ========== loadSound 测试 ==========

    @Nested
    @DisplayName("loadSound 音效加载")
    @TestMethodOrder(OrderAnnotation.class)
    class LoadSoundTests {

        @Test
        @Order(1)
        @DisplayName("音效文件不存在时 loadSound 不抛异常")
        void soundFileNotFound() {
            // 默认音效路径不存在，应该优雅处理
            assertDoesNotThrow(() -> handler.loadSound());
        }

        @Test
        @Order(2)
        @DisplayName("loadSound 后 alarmMedia 字段可访问")
        void mediaAccessibleAfterLoad() throws Exception {
            handler.loadSound();
            var field = SoundAlarmHandler.class.getDeclaredField("alarmMedia");
            field.setAccessible(true);
            // alarmMedia 可能为 null（音效不存在）或非 null（音效已加载）
            // 此处仅验证字段可访问且 loadSound 已正常执行
            assertDoesNotThrow(() -> field.get(handler));
        }
    }
}
