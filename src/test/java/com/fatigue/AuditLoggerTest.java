package com.fatigue;

import com.fatigue.service.audit.AuditEvent;
import com.fatigue.service.audit.AuditLogger;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AuditLogger 单元测试 — 覆盖单例模式、事件记录、格式化输出。
 */
@DisplayName("AuditLogger 测试")
@TestMethodOrder(OrderAnnotation.class)
class AuditLoggerTest {

    // ========== 单例模式测试 ==========

    @Nested
    @DisplayName("单例模式")
    @TestMethodOrder(OrderAnnotation.class)
    class SingletonTests {

        @Test
        @Order(1)
        @DisplayName("getInstance 返回非 null")
        void getInstanceNotNull() {
            assertNotNull(AuditLogger.getInstance());
        }

        @Test
        @Order(2)
        @DisplayName("多次 getInstance 返回同一实例")
        void sameInstance() {
            AuditLogger instance1 = AuditLogger.getInstance();
            AuditLogger instance2 = AuditLogger.getInstance();
            assertSame(instance1, instance2);
        }

        @Test
        @Order(3)
        @DisplayName("单例实例线程安全（并发获取同一实例）")
        void concurrentGetInstance() throws InterruptedException {
            final AuditLogger[] results = new AuditLogger[10];
            Thread[] threads = new Thread[10];

            for (int i = 0; i < threads.length; i++) {
                final int idx = i;
                threads[i] = new Thread(() -> results[idx] = AuditLogger.getInstance());
                threads[i].start();
            }

            for (Thread t : threads) {
                t.join();
            }

            for (int i = 1; i < results.length; i++) {
                assertSame(results[0], results[i], "所有线程应获取同一实例");
            }
        }
    }

    // ========== log 方法测试 ==========

    @Nested
    @DisplayName("log 事件记录")
    @TestMethodOrder(OrderAnnotation.class)
    class LogTests {

        @Test
        @Order(1)
        @DisplayName("log(AuditEvent) 不抛异常")
        void logEventOnly() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().log(AuditEvent.APP_START));
        }

        @Test
        @Order(2)
        @DisplayName("log(AuditEvent, String) 不抛异常")
        void logEventWithDetail() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().log(AuditEvent.SESSION_START, "sessionId=123"));
        }

        @Test
        @Order(3)
        @DisplayName("log(AuditEvent, null) 不抛异常")
        void logEventWithNullDetail() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().log(AuditEvent.CONFIG_CHANGE, (String) null));
        }

        @Test
        @Order(4)
        @DisplayName("log(AuditEvent, 空字符串) 不抛异常")
        void logEventWithEmptyDetail() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().log(AuditEvent.CONFIG_CHANGE, ""));
        }

        @Test
        @Order(5)
        @DisplayName("log(AuditEvent, key, value) 不抛异常")
        void logEventWithKeyValue() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().log(AuditEvent.CAMERA_START, "index", "0"));
        }

        @Test
        @Order(6)
        @DisplayName("log(AuditEvent, key1, value1, key2, value2) 不抛异常")
        void logEventWithTwoKeyValues() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().log(AuditEvent.CONFIG_CHANGE,
                    "camera.index", "0", "camera.index", "1"));
        }
    }

    // ========== logChange 测试 ==========

    @Nested
    @DisplayName("logChange 变更记录")
    @TestMethodOrder(OrderAnnotation.class)
    class LogChangeTests {

        @Test
        @Order(1)
        @DisplayName("logChange 不抛异常")
        void logChangeNoException() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().logChange(
                    AuditEvent.CONFIG_CHANGE, "camera.index", "0", "1"));
        }

        @Test
        @Order(2)
        @DisplayName("logChange 主题切换")
        void logThemeChange() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().logChange(
                    AuditEvent.THEME_CHANGE, "theme", "DEFAULT", "DARK"));
        }

        @Test
        @Order(3)
        @DisplayName("logChange 空值参数")
        void logChangeWithNullValues() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().logChange(
                    AuditEvent.CONFIG_CHANGE, "field", null, null));
        }
    }

    // ========== logError 测试 ==========

    @Nested
    @DisplayName("logError 错误记录")
    @TestMethodOrder(OrderAnnotation.class)
    class LogErrorTests {

        @Test
        @Order(1)
        @DisplayName("logError(AuditEvent, String) 不抛异常")
        void logErrorWithString() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().logError(
                    AuditEvent.SESSION_START, "Database connection refused"));
        }

        @Test
        @Order(2)
        @DisplayName("logError(AuditEvent, Exception) 不抛异常")
        void logErrorWithException() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().logError(
                    AuditEvent.APP_START, new RuntimeException("模拟异常")));
        }

        @Test
        @Order(3)
        @DisplayName("logError 空异常信息")
        void logErrorWithEmptyMessage() {
            assertDoesNotThrow(() -> AuditLogger.getInstance().logError(
                    AuditEvent.SERVICE_START, ""));
        }

        @Test
        @Order(4)
        @DisplayName("logError null 异常信息")
        void logErrorWithNullMessage() {
            // Exception.getMessage() 可能返回 null
            Exception ex = new Exception();
            assertDoesNotThrow(() -> AuditLogger.getInstance().logError(
                    AuditEvent.SERVICE_START, ex));
        }
    }

    // ========== now 静态方法测试 ==========

    @Nested
    @DisplayName("now 时间戳")
    @TestMethodOrder(OrderAnnotation.class)
    class NowTests {

        @Test
        @Order(1)
        @DisplayName("now 返回非空字符串")
        void nowNotNull() {
            String timestamp = AuditLogger.now();
            assertNotNull(timestamp);
            assertFalse(timestamp.isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("now 返回格式为 yyyy-MM-dd HH:mm:ss.SSS")
        void nowFormat() {
            String timestamp = AuditLogger.now();
            // 格式验证：长度应为 23 字符 (yyyy-MM-dd HH:mm:ss.SSS)
            assertEquals(23, timestamp.length(), "时间戳长度应为 23: " + timestamp);
            // 验证分隔符位置
            assertEquals('-', timestamp.charAt(4));
            assertEquals('-', timestamp.charAt(7));
            assertEquals(' ', timestamp.charAt(10));
            assertEquals(':', timestamp.charAt(13));
            assertEquals(':', timestamp.charAt(16));
            assertEquals('.', timestamp.charAt(19));
        }

        @Test
        @Order(3)
        @DisplayName("now 连续调用返回递增或相等的时间戳")
        void nowMonotonic() throws InterruptedException {
            String t1 = AuditLogger.now();
            Thread.sleep(10);
            String t2 = AuditLogger.now();
            assertTrue(t2.compareTo(t1) >= 0, "时间戳应单调递增");
        }
    }

    // ========== 所有事件类型记录测试 ==========

    @Nested
    @DisplayName("所有事件类型记录")
    @TestMethodOrder(OrderAnnotation.class)
    class AllEventTypes {

        @Test
        @Order(1)
        @DisplayName("所有 AuditEvent 枚举值均可记录")
        void logAllEventTypes() {
            AuditLogger logger = AuditLogger.getInstance();
            for (AuditEvent event : AuditEvent.values()) {
                assertDoesNotThrow(() -> logger.log(event),
                        "记录 " + event.name() + " 不应抛异常");
            }
        }

        @Test
        @Order(2)
        @DisplayName("所有事件类型均可带详情记录")
        void logAllWithDetail() {
            AuditLogger logger = AuditLogger.getInstance();
            for (AuditEvent event : AuditEvent.values()) {
                assertDoesNotThrow(() -> logger.log(event, "test detail"),
                        "记录 " + event.name() + " 带详情不应抛异常");
            }
        }
    }
}
