package com.fatigue;

import com.fatigue.model.FatigueState;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FatigueState 枚举测试类
 */
@DisplayName("疲劳状态枚举测试")
@TestMethodOrder(OrderAnnotation.class)
public class FatigueStateTest {

    @Nested
    @DisplayName("枚举值属性测试")
    @TestMethodOrder(OrderAnnotation.class)
    class EnumPropertiesTest {

        @Test
        @Order(1)
        @DisplayName("NORMAL状态 - 验证所有属性")
        void testNormalState() {
            FatigueState state = FatigueState.NORMAL;
            assertEquals("正常", state.getLabel());
            assertEquals("#A8E6CF", state.getColor());
            assertFalse(state.triggersAlarm());
            assertEquals("正常", state.getAgentStateLabel());
        }

        @Test
        @Order(2)
        @DisplayName("YELLOW状态 - 验证所有属性")
        void testYellowState() {
            FatigueState state = FatigueState.YELLOW;
            assertEquals("轻度疲劳", state.getLabel());
            assertEquals("#FFD3B6", state.getColor());
            assertFalse(state.triggersAlarm());
            assertEquals("注意", state.getAgentStateLabel());
        }

        @Test
        @Order(3)
        @DisplayName("RED状态 - 验证所有属性")
        void testRedState() {
            FatigueState state = FatigueState.RED;
            assertEquals("重度疲劳", state.getLabel());
            assertEquals("#FF8B94", state.getColor());
            assertTrue(state.triggersAlarm());
            assertEquals("危险", state.getAgentStateLabel());
        }

        @Test
        @Order(4)
        @DisplayName("枚举值数量 - 应该有3个状态")
        void testEnumCount() {
            assertEquals(3, FatigueState.values().length);
        }

        @Test
        @Order(5)
        @DisplayName("valueOf - 字符串转枚举")
        void testValueOf() {
            assertEquals(FatigueState.NORMAL, FatigueState.valueOf("NORMAL"));
            assertEquals(FatigueState.YELLOW, FatigueState.valueOf("YELLOW"));
            assertEquals(FatigueState.RED, FatigueState.valueOf("RED"));
        }
    }

    @Nested
    @DisplayName("fromIndex方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class FromIndexTest {

        @Test
        @Order(1)
        @DisplayName("疲劳指数为0 - 返回NORMAL")
        void testZeroFatigueIndex() {
            FatigueState state = FatigueState.fromIndex(0.0, 30.0, 60.0);
            assertEquals(FatigueState.NORMAL, state);
        }

        @Test
        @Order(2)
        @DisplayName("疲劳指数低于黄色阈值 - 返回NORMAL")
        void testBelowYellowThreshold() {
            FatigueState state = FatigueState.fromIndex(29.9, 30.0, 60.0);
            assertEquals(FatigueState.NORMAL, state);
        }

        @Test
        @Order(3)
        @DisplayName("疲劳指数等于黄色阈值 - 返回YELLOW")
        void testAtYellowThreshold() {
            FatigueState state = FatigueState.fromIndex(30.0, 30.0, 60.0);
            assertEquals(FatigueState.YELLOW, state);
        }

        @Test
        @Order(4)
        @DisplayName("疲劳指数在黄色和红色阈值之间 - 返回YELLOW")
        void testBetweenThresholds() {
            FatigueState state = FatigueState.fromIndex(45.0, 30.0, 60.0);
            assertEquals(FatigueState.YELLOW, state);
        }

        @Test
        @Order(5)
        @DisplayName("疲劳指数等于红色阈值 - 返回RED")
        void testAtRedThreshold() {
            FatigueState state = FatigueState.fromIndex(60.0, 30.0, 60.0);
            assertEquals(FatigueState.RED, state);
        }

        @Test
        @Order(6)
        @DisplayName("疲劳指数超过红色阈值 - 返回RED")
        void testAboveRedThreshold() {
            FatigueState state = FatigueState.fromIndex(75.0, 30.0, 60.0);
            assertEquals(FatigueState.RED, state);
        }

        @Test
        @Order(7)
        @DisplayName("疲劳指数为100 - 返回RED")
        void testMaxFatigueIndex() {
            FatigueState state = FatigueState.fromIndex(100.0, 30.0, 60.0);
            assertEquals(FatigueState.RED, state);
        }

        @Test
        @Order(8)
        @DisplayName("自定义阈值 - 低阈值配置")
        void testCustomLowThresholds() {
            FatigueState state = FatigueState.fromIndex(25.0, 20.0, 40.0);
            assertEquals(FatigueState.YELLOW, state);
        }

        @Test
        @Order(9)
        @DisplayName("自定义阈值 - 高阈值配置")
        void testCustomHighThresholds() {
            FatigueState state = FatigueState.fromIndex(75.0, 50.0, 80.0);
            assertEquals(FatigueState.YELLOW, state);
        }

        @Test
        @Order(10)
        @DisplayName("边界情况 - 疲劳指数略低于红色阈值")
        void testJustBelowRedThreshold() {
            FatigueState state = FatigueState.fromIndex(59.9, 30.0, 60.0);
            assertEquals(FatigueState.YELLOW, state);
        }

        @Test
        @Order(11)
        @DisplayName("边界情况 - 疲劳指数略高于黄色阈值")
        void testJustAboveYellowThreshold() {
            FatigueState state = FatigueState.fromIndex(30.1, 30.0, 60.0);
            assertEquals(FatigueState.YELLOW, state);
        }

        @Test
        @Order(12)
        @DisplayName("负数疲劳指数 - 返回NORMAL")
        void testNegativeFatigueIndex() {
            FatigueState state = FatigueState.fromIndex(-5.0, 30.0, 60.0);
            assertEquals(FatigueState.NORMAL, state);
        }

        @Test
        @Order(13)
        @DisplayName("超过100的疲劳指数 - 返回RED")
        void testOver100FatigueIndex() {
            FatigueState state = FatigueState.fromIndex(150.0, 30.0, 60.0);
            assertEquals(FatigueState.RED, state);
        }
    }
}
