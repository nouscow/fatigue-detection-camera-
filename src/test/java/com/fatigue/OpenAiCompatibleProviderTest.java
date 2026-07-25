package com.fatigue;

import com.fatigue.service.AgentException;
import com.fatigue.service.OpenAiCompatibleProvider;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OpenAiCompatibleProvider 单元测试
 *
 * <p>
 * 覆盖构造、getName、空 API Key 异常等可测试逻辑。
 * HTTP 相关方法因需要网络连接，仅测试异常路径。
 * </p>
 */
@DisplayName("OpenAiCompatibleProvider 测试")
@TestMethodOrder(OrderAnnotation.class)
class OpenAiCompatibleProviderTest {

    // ========== 构造与 getName ==========

    @Nested
    @DisplayName("构造与名称测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ConstructionTest {

        @Test
        @Order(1)
        @DisplayName("getName：返回包含模型名称的字符串")
        void getName_shouldReturnModelInfo() {
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(
                    "https://api.openai.com/v1/chat/completions", "sk-test", "gpt-4");
            String name = provider.getName();
            assertTrue(name.contains("gpt-4"), "名称应包含模型名");
            assertTrue(name.contains("OpenAI"), "名称应包含 OpenAI");
        }

        @Test
        @Order(2)
        @DisplayName("构造：null endpoint 使用默认值")
        void constructor_nullEndpoint_shouldUseDefault() {
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(null, "sk-test", "gpt-3.5-turbo");
            String name = provider.getName();
            assertTrue(name.contains("gpt-3.5-turbo"));
        }

        @Test
        @Order(3)
        @DisplayName("构造：null model 使用默认值")
        void constructor_nullModel_shouldUseDefault() {
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(
                    "https://api.openai.com/v1/chat/completions", "sk-test", null);
            String name = provider.getName();
            assertTrue(name.contains("gpt-3.5-turbo"), "默认模型应为 gpt-3.5-turbo");
        }

        @Test
        @Order(4)
        @DisplayName("构造：自定义 endpoint 和 model")
        void constructor_customValues_shouldWork() {
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(
                    "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
                    "sk-ali", "qwen-turbo");
            assertTrue(provider.getName().contains("qwen-turbo"));
        }
    }

    // ========== getAdvice 异常路径 ==========

    @Nested
    @DisplayName("getAdvice 异常路径测试")
    @TestMethodOrder(OrderAnnotation.class)
    class GetAdviceExceptionTest {

        @Test
        @Order(1)
        @DisplayName("getAdvice：null API Key 抛出 AgentException")
        void getAdvice_nullApiKey_shouldThrow() {
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(
                    "https://api.openai.com/v1/chat/completions", null, "gpt-4");
            AgentException ex = assertThrows(AgentException.class, () -> provider.getAdvice("test"));
            assertTrue(ex.getMessage().contains("API Key"));
        }

        @Test
        @Order(2)
        @DisplayName("getAdvice：空 API Key 抛出 AgentException")
        void getAdvice_emptyApiKey_shouldThrow() {
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(
                    "https://api.openai.com/v1/chat/completions", "", "gpt-4");
            AgentException ex = assertThrows(AgentException.class, () -> provider.getAdvice("test"));
            assertTrue(ex.getMessage().contains("API Key"));
        }

        @Test
        @Order(3)
        @DisplayName("getAdvice：无效 endpoint 重试后抛出 AgentException")
        void getAdvice_invalidEndpoint_shouldThrowAfterRetries() {
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(
                    "https://invalid-host-that-does-not-exist.example.com/api", "sk-test", "gpt-4");
            // 由于重试 2 次，每次 sleep 1 秒，总共约 3 秒
            assertThrows(AgentException.class, () -> provider.getAdvice("test context"));
        }
    }

    // ========== testConnection ==========

    @Nested
    @DisplayName("testConnection 测试")
    @TestMethodOrder(OrderAnnotation.class)
    class TestConnectionTest {

        @Test
        @Order(1)
        @DisplayName("testConnection：无效连接返回 false")
        void testConnection_invalidConnection_shouldReturnFalse() {
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(
                    "https://invalid-host-that-does-not-exist.example.com/api", "sk-test", "gpt-4");
            assertFalse(provider.testConnection());
        }

        @Test
        @Order(2)
        @DisplayName("testConnection：null API Key 返回 false")
        void testConnection_nullApiKey_shouldReturnFalse() {
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(
                    "https://api.openai.com/v1/chat/completions", null, "gpt-4");
            assertFalse(provider.testConnection());
        }
    }
}
