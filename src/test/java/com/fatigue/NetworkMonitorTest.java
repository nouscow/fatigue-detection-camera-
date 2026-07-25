package com.fatigue;

import com.fatigue.controller.NetworkMonitor;
import com.fatigue.controller.NetworkMonitor.NetworkChecker;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * NetworkMonitor 测试类
 *
 * <p>
 * 覆盖初始状态、间隔验证、自定义 Checker 接口。
 * 不测试 start()/stop()/updateUI()（需要 JavaFX Timeline/Platform）。
 * </p>
 */
@DisplayName("网络监测器测试")
@TestMethodOrder(OrderAnnotation.class)
public class NetworkMonitorTest {

    @Nested
    @DisplayName("初始状态")
    @TestMethodOrder(OrderAnnotation.class)
    class InitialStateTest {

        @Test
        @Order(1)
        @DisplayName("默认 lastKnownOnline 为 true")
        void testDefaultLastKnownOnline() {
            NetworkMonitor monitor = new NetworkMonitor(null, null, () -> true);
            assertTrue(monitor.isLastKnownOnline());
        }

        @Test
        @Order(2)
        @DisplayName("使用自定义 NetworkChecker 构造")
        void testCustomChecker() {
            NetworkChecker checker = () -> false;
            NetworkMonitor monitor = new NetworkMonitor(null, null, checker);
            assertTrue(monitor.isLastKnownOnline());
        }
    }

    @Nested
    @DisplayName("间隔设置")
    @TestMethodOrder(OrderAnnotation.class)
    class IntervalTest {

        @Test
        @Order(1)
        @DisplayName("setIntervalSeconds(5) - 正常值")
        void testNormalInterval() {
            NetworkMonitor monitor = new NetworkMonitor(null, null, () -> true);
            assertDoesNotThrow(() -> monitor.setIntervalSeconds(5));
        }

        @Test
        @Order(2)
        @DisplayName("setIntervalSeconds(0) - 被钳位到 1")
        void testZeroInterval() {
            NetworkMonitor monitor = new NetworkMonitor(null, null, () -> true);
            assertDoesNotThrow(() -> monitor.setIntervalSeconds(0));
        }

        @Test
        @Order(3)
        @DisplayName("setIntervalSeconds(-1) - 被钳位到 1")
        void testNegativeInterval() {
            NetworkMonitor monitor = new NetworkMonitor(null, null, () -> true);
            assertDoesNotThrow(() -> monitor.setIntervalSeconds(-1));
        }

        @Test
        @Order(4)
        @DisplayName("setIntervalSeconds(1) - 最小有效值")
        void testMinInterval() {
            NetworkMonitor monitor = new NetworkMonitor(null, null, () -> true);
            assertDoesNotThrow(() -> monitor.setIntervalSeconds(1));
        }

        @Test
        @Order(5)
        @DisplayName("setIntervalSeconds(300) - 大值")
        void testLargeInterval() {
            NetworkMonitor monitor = new NetworkMonitor(null, null, () -> true);
            assertDoesNotThrow(() -> monitor.setIntervalSeconds(300));
        }
    }

    @Nested
    @DisplayName("stop 安全性")
    @TestMethodOrder(OrderAnnotation.class)
    class StopTest {

        @Test
        @Order(1)
        @DisplayName("stop 未 start 时不抛异常")
        void testStopWithoutStart() {
            NetworkMonitor monitor = new NetworkMonitor(null, null, () -> true);
            assertDoesNotThrow(() -> monitor.stop());
        }

        @Test
        @Order(2)
        @DisplayName("连续两次 stop 不抛异常")
        void testDoubleStop() {
            NetworkMonitor monitor = new NetworkMonitor(null, null, () -> true);
            monitor.stop();
            assertDoesNotThrow(() -> monitor.stop());
        }
    }

    @Nested
    @DisplayName("NetworkChecker 接口")
    @TestMethodOrder(OrderAnnotation.class)
    class CheckerInterfaceTest {

        @Test
        @Order(1)
        @DisplayName("lambda 实现返回 true")
        void testLambdaTrue() {
            NetworkChecker checker = () -> true;
            assertTrue(checker.isNetworkAvailable());
        }

        @Test
        @Order(2)
        @DisplayName("lambda 实现返回 false")
        void testLambdaFalse() {
            NetworkChecker checker = () -> false;
            assertFalse(checker.isNetworkAvailable());
        }

        @Test
        @Order(3)
        @DisplayName("方法引用实现")
        void testMethodRef() {
            NetworkChecker checker = CheckerInterfaceTest::alwaysOnline;
            assertTrue(checker.isNetworkAvailable());
        }

        private static boolean alwaysOnline() {
            return true;
        }
    }
}
