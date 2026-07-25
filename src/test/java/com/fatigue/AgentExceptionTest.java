package com.fatigue;

import com.fatigue.service.AgentException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AgentException 单元测试
 */
@DisplayName("AgentException 测试")
@TestMethodOrder(OrderAnnotation.class)
class AgentExceptionTest {

    @Test
    @Order(1)
    @DisplayName("单参数构造: message")
    void messageOnly() {
        AgentException ex = new AgentException("timeout");
        assertEquals("timeout", ex.getMessage());
        assertNull(ex.getCause());
    }

    @Test
    @Order(2)
    @DisplayName("双参数构造: message + cause")
    void messageWithCause() {
        RuntimeException cause = new RuntimeException("io error");
        AgentException ex = new AgentException("request failed", cause);
        assertEquals("request failed", ex.getMessage());
        assertSame(cause, ex.getCause());
    }

    @Test
    @Order(3)
    @DisplayName("继承自 Exception")
    void isException() {
        assertTrue(Exception.class.isAssignableFrom(AgentException.class));
    }
}
