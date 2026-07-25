package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.db.AppConfigRepository;
import com.fatigue.service.AgentClient;
import com.fatigue.service.AgentException;
import com.fatigue.service.AgentProvider;
import com.fatigue.service.AgentRequest;
import com.fatigue.service.agent.AgentProviderFactory;
import com.fatigue.service.agent.PromptBuilder;
import com.fatigue.util.NetworkUtils;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * AgentClient 单元测试
 *
 * <p>
 * 覆盖工厂注册、初始化优先级、异步建议获取、连接测试、关闭、
 * 请求取消、Token 用量追踪、熔断器等核心逻辑。
 * </p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("AgentClient 测试")
@TestMethodOrder(OrderAnnotation.class)
class AgentClientTest {

    @Mock
    private AppConfigRepository appConfigRepo;

    @Mock
    private AgentProviderFactory mockFactory;

    @Mock
    private AgentProvider mockProvider;

    @Mock
    private PromptBuilder mockPromptBuilder;

    private MockedStatic<NetworkUtils> networkMock;

    private AgentClient client;

    @BeforeEach
    void setUp() {
        // 确保 AppConfig 单例存在
        AppConfig cfg = AppConfig.getInstance();
        // 默认禁用 agent，各测试按需开启
        cfg.setAgentEnabled(false);
        client = new AgentClient(appConfigRepo);
        // 默认模拟网络可用
        networkMock = mockStatic(NetworkUtils.class);
        networkMock.when(NetworkUtils::isNetworkAvailable).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        client.shutdown();
        if (networkMock != null) {
            networkMock.close();
        }
    }

    // ========== 工厂注册 ==========

    @Nested
    @DisplayName("工厂注册测试")
    @TestMethodOrder(OrderAnnotation.class)
    class FactoryRegistrationTest {

        @Test
        @Order(1)
        @DisplayName("addFactory：注册非空工厂成功")
        void addFactory_validFactory_shouldRegister() {
            when(mockFactory.getName()).thenReturn("MockFactory");
            client.addFactory(mockFactory);
            // 不抛异常即为成功
        }

        @Test
        @Order(2)
        @DisplayName("addFactory：null 工厂不注册")
        void addFactory_null_shouldIgnore() {
            client.addFactory(null);
            // 不抛异常即为成功
        }

        @Test
        @Order(3)
        @DisplayName("addFactory：重复工厂不重复注册")
        void addFactory_duplicate_shouldIgnore() {
            when(mockFactory.getName()).thenReturn("MockFactory");
            client.addFactory(mockFactory);
            client.addFactory(mockFactory);
            // 不抛异常即为成功
        }
    }

    // ========== 提示词构建器 ==========

    @Nested
    @DisplayName("提示词构建器测试")
    @TestMethodOrder(OrderAnnotation.class)
    class PromptBuilderTest {

        @Test
        @Order(1)
        @DisplayName("默认提示词构建器为 DefaultPromptBuilder")
        void defaultPromptBuilder_shouldBeDefault() {
            assertNotNull(client.getPromptBuilder());
        }

        @Test
        @Order(2)
        @DisplayName("setPromptBuilder：设置自定义构建器")
        void setPromptBuilder_validBuilder_shouldReplace() {
            when(mockPromptBuilder.getSystemPrompt()).thenReturn("custom prompt");
            client.setPromptBuilder(mockPromptBuilder);
            assertEquals("custom prompt", client.getSystemPrompt());
        }

        @Test
        @Order(3)
        @DisplayName("setPromptBuilder：null 不替换")
        void setPromptBuilder_null_shouldIgnore() {
            PromptBuilder original = client.getPromptBuilder();
            client.setPromptBuilder(null);
            assertSame(original, client.getPromptBuilder());
        }

        @Test
        @Order(4)
        @DisplayName("buildContext：委托给 PromptBuilder")
        void buildContext_shouldDelegate() {
            when(mockPromptBuilder.buildContext(0.3, 50.0, "NORMAL", new double[]{0.3}, 10.0))
                    .thenReturn("context text");
            client.setPromptBuilder(mockPromptBuilder);
            String result = client.buildContext(0.3, 50.0, "NORMAL", new double[]{0.3}, 10.0);
            assertEquals("context text", result);
        }

        @Test
        @Order(5)
        @DisplayName("buildContext(4参数)：sessionMinutes 传 -1")
        void buildContext_fourArgs_shouldPassNegativeOne() {
            when(mockPromptBuilder.buildContext(0.3, 50.0, "NORMAL", new double[]{0.3}, -1))
                    .thenReturn("context4");
            client.setPromptBuilder(mockPromptBuilder);
            String result = client.buildContext(0.3, 50.0, "NORMAL", new double[]{0.3});
            assertEquals("context4", result);
        }

        @Test
        @Order(6)
        @DisplayName("getSystemPrompt(severity)：委托给 DefaultPromptBuilder")
        void getSystemPrompt_severity_shouldDelegateToDefault() {
            // 默认 promptBuilder 是 DefaultPromptBuilder
            String normalPrompt = client.getSystemPrompt("NORMAL");
            String redPrompt = client.getSystemPrompt("RED");
            assertNotNull(normalPrompt);
            assertNotNull(redPrompt);
            // NORMAL 应比 RED 短（精简版 vs 完整版）
            assertTrue(normalPrompt.length() < redPrompt.length(),
                    "NORMAL 提示词应比 RED 短");
        }

        @Test
        @Order(7)
        @DisplayName("getSystemPrompt(severity)：非 DefaultPromptBuilder 回退到 getSystemPrompt()")
        void getSystemPrompt_severity_nonDefault_shouldFallback() {
            when(mockPromptBuilder.getSystemPrompt()).thenReturn("fallback prompt");
            client.setPromptBuilder(mockPromptBuilder);
            String result = client.getSystemPrompt("RED");
            assertEquals("fallback prompt", result);
        }

        @Test
        @Order(8)
        @DisplayName("buildContext(6参数含severity)：委托给 PromptBuilder")
        void buildContext_withSeverity_shouldDelegate() {
            when(mockPromptBuilder.buildContext(0.3, 50.0, "YELLOW", new double[]{0.3}, 10.0))
                    .thenReturn("context with severity");
            client.setPromptBuilder(mockPromptBuilder);
            String result = client.buildContext(0.3, 50.0, "YELLOW", new double[]{0.3}, 10.0, "YELLOW");
            assertEquals("context with severity", result);
        }
    }

    // ========== 初始化 ==========

    @Nested
    @DisplayName("初始化测试")
    @TestMethodOrder(OrderAnnotation.class)
    class InitializationTest {

        @Test
        @Order(1)
        @DisplayName("initialize：agent 未启用时 enabled=false")
        void initialize_agentDisabled_shouldBeDisabled() {
            AppConfig.getInstance().setAgentEnabled(false);
            client.initialize();
            assertFalse(client.isEnabled());
            assertEquals("未启用", client.getConfigSource());
        }

        @Test
        @Order(2)
        @DisplayName("initialize：API Key 未配置时 enabled=false")
        void initialize_noApiKey_shouldBeDisabled() throws Exception {
            AppConfig.getInstance().setAgentEnabled(true);
            when(appConfigRepo.loadAgentConfig()).thenReturn(Map.of());
            // getAgentApiKey 返回空
            AppConfig.getInstance().setAgentApiKey("");
            client.initialize();
            assertFalse(client.isEnabled());
        }

        @Test
        @Order(3)
        @DisplayName("initialize：数据库配置优先")
        void initialize_dbConfig_shouldUseDb() throws Exception {
            AppConfig.getInstance().setAgentEnabled(true);
            when(appConfigRepo.loadAgentConfig()).thenReturn(Map.of(
                    "apiKey", "sk-test-key",
                    "endpoint", "http://custom-test/api",
                    "model", "gpt-4"));
            when(mockFactory.supports(anyString(), anyString())).thenReturn(true);
            when(mockFactory.create(anyString(), anyString(), anyString(), anyString())).thenReturn(mockProvider);
            when(mockFactory.getName()).thenReturn("MockFactory");
            when(mockProvider.getName()).thenReturn("MockProvider");

            client.addFactory(mockFactory);
            client.initialize();

            assertTrue(client.isEnabled());
            assertEquals("数据库", client.getConfigSource());
        }

        @Test
        @Order(4)
        @DisplayName("initialize：数据库异常时降级到 secrets.properties")
        void initialize_dbException_shouldFallback() throws Exception {
            AppConfig.getInstance().setAgentEnabled(true);
            when(appConfigRepo.loadAgentConfig()).thenThrow(new RuntimeException("DB error"));
            // secrets.properties / config.json 中的 apiKey
            AppConfig.getInstance().setAgentApiKey("sk-secret");
            AppConfig.getInstance().setAgentEndpoint("http://custom-test/api");
            AppConfig.getInstance().setAgentModel("gpt-3.5-turbo");

            when(mockFactory.supports(anyString(), anyString())).thenReturn(true);
            when(mockFactory.create(anyString(), anyString(), anyString(), anyString())).thenReturn(mockProvider);
            when(mockFactory.getName()).thenReturn("MockFactory");
            when(mockProvider.getName()).thenReturn("MockProvider");

            client.addFactory(mockFactory);
            client.initialize();

            assertTrue(client.isEnabled());
            assertEquals("secrets.properties", client.getConfigSource());
        }

        @Test
        @Order(5)
        @DisplayName("initialize：所有工厂不匹配时兜底使用最后一个工厂")
        void initialize_noMatchingFactory_shouldFallbackToLast() throws Exception {
            AppConfig.getInstance().setAgentEnabled(true);
            when(appConfigRepo.loadAgentConfig()).thenReturn(Map.of("apiKey", "sk-test"));
            // 使用自定义 endpoint，确保默认的 OpenAiProviderFactory 不匹配
            AppConfig.getInstance().setAgentEndpoint("http://custom-test/api");
            when(mockFactory.supports(anyString(), anyString())).thenReturn(false);
            when(mockFactory.create(anyString(), anyString(), anyString(), anyString())).thenReturn(mockProvider);
            when(mockFactory.getName()).thenReturn("FallbackFactory");
            when(mockProvider.getName()).thenReturn("FallbackProvider");

            // 添加 mock 工厂（OpenAiProviderFactory 不匹配自定义 endpoint，兜底到 mockFactory）
            client.addFactory(mockFactory);
            client.initialize();

            assertTrue(client.isEnabled());
        }
    }

    // ========== isEnabled ==========

    @Nested
    @DisplayName("isEnabled 测试")
    @TestMethodOrder(OrderAnnotation.class)
    class IsEnabledTest {

        @Test
        @Order(1)
        @DisplayName("初始状态 isEnabled=false")
        void initialState_shouldBeDisabled() {
            assertFalse(client.isEnabled());
        }
    }

    // ========== 异步建议 ==========

    @Nested
    @DisplayName("异步建议测试")
    @TestMethodOrder(OrderAnnotation.class)
    class AsyncAdviceTest {

        @Test
        @Order(1)
        @DisplayName("getAdviceAsync：未启用时不抛异常")
        void getAdviceAsync_disabled_shouldNotThrow() {
            assertDoesNotThrow(() -> client.getAdviceAsync("test context"));
        }

        @Test
        @Order(2)
        @DisplayName("getAdviceAsync：未启用时返回 null")
        void getAdviceAsync_disabled_shouldReturnNull() {
            AgentRequest request = client.getAdviceAsync("test context");
            assertNull(request);
        }

        @Test
        @Order(3)
        @DisplayName("getAdviceAsync：成功时触发 onAdviceReceived 回调")
        void getAdviceAsync_success_shouldCallOnAdviceReceived() throws Exception {
            setupEnabledClient();
            assertTrue(client.isEnabled(), "客户端应已成功初始化");
            when(mockProvider.getAdvice("context")).thenReturn("advice text");

            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<String> received = new AtomicReference<>();
            client.setOnAdviceReceived(msg -> {
                received.set(msg);
                latch.countDown();
            });

            AgentRequest request = client.getAdviceAsync("context");
            assertNotNull(request, "应返回 AgentRequest 句柄");
            assertTrue(latch.await(5, TimeUnit.SECONDS), "回调应在5秒内触发");
            assertEquals("advice text", received.get());
        }

        @Test
        @Order(4)
        @DisplayName("getAdviceAsync：失败时触发 onError 回调")
        void getAdviceAsync_failure_shouldCallOnError() throws Exception {
            setupEnabledClient();
            assertTrue(client.isEnabled(), "客户端应已成功初始化");
            when(mockProvider.getAdvice("context")).thenThrow(new AgentException("network error"));

            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<String> error = new AtomicReference<>();
            client.setOnError(msg -> {
                error.set(msg);
                latch.countDown();
            });

            client.getAdviceAsync("context");
            assertTrue(latch.await(5, TimeUnit.SECONDS), "onError 回调应在5秒内触发");
        }

        @Test
        @Order(5)
        @DisplayName("getAdviceAsync：返回的 AgentRequest 可取消")
        void getAdviceAsync_shouldReturnCancellableRequest() throws Exception {
            setupEnabledClient();
            when(mockProvider.getAdvice("context")).thenReturn("advice");

            AgentRequest request = client.getAdviceAsync("context");
            assertNotNull(request);
            // cancel 可能成功也可能已完成，不强制要求返回值
            request.cancel();
        }
    }

    // ========== 连接测试 ==========

    @Nested
    @DisplayName("连接测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ConnectionTest {

        @Test
        @Order(1)
        @DisplayName("testConnection：未启用时返回 false")
        void testConnection_disabled_shouldReturnFalse() {
            assertFalse(client.testConnection());
        }

        @Test
        @Order(2)
        @DisplayName("testConnection：启用时委托给 provider")
        void testConnection_enabled_shouldDelegate() throws Exception {
            setupEnabledClient();
            when(mockProvider.testConnection()).thenReturn(true);
            assertTrue(client.testConnection());
        }
    }

    // ========== 关闭 ==========

    @Nested
    @DisplayName("关闭测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ShutdownTest {

        @Test
        @Order(1)
        @DisplayName("shutdown：关闭后 isEnabled=false")
        void shutdown_shouldDisable() throws Exception {
            setupEnabledClient();
            assertTrue(client.isEnabled());
            client.shutdown();
            assertFalse(client.isEnabled());
        }

        @Test
        @Order(2)
        @DisplayName("shutdown：多次调用不抛异常")
        void shutdown_multipleCalls_shouldNotThrow() {
            client.shutdown();
            client.shutdown();
        }
    }

    // ========== reload ==========

    @Nested
    @DisplayName("reload 测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ReloadTest {

        @Test
        @Order(1)
        @DisplayName("reload：重新初始化")
        void reload_shouldReinitialize() {
            AppConfig.getInstance().setAgentEnabled(false);
            client.reload();
            assertFalse(client.isEnabled());
        }
    }

    // ========== Token 用量追踪 ==========

    @Nested
    @DisplayName("Token 用量追踪测试")
    @TestMethodOrder(OrderAnnotation.class)
    class TokenUsageTest {

        @Test
        @Order(1)
        @DisplayName("getTokenUsage：初始值为全零")
        void getTokenUsage_initial_shouldBeZero() {
            long[] usage = client.getTokenUsage();
            assertNotNull(usage);
            assertEquals(3, usage.length);
            assertEquals(0, usage[0]);
            assertEquals(0, usage[1]);
            assertEquals(0, usage[2]);
        }

        @Test
        @Order(2)
        @DisplayName("getTokenUsage：成功请求后累计 token")
        void getTokenUsage_afterSuccess_shouldTrackTokens() throws Exception {
            setupEnabledClient();
            when(mockProvider.getAdvice("context")).thenReturn("advice");
            when(mockProvider.getTokenUsage()).thenReturn(new long[]{10, 20, 30});

            CountDownLatch latch = new CountDownLatch(1);
            client.setOnAdviceReceived(msg -> latch.countDown());

            client.getAdviceAsync("context");
            assertTrue(latch.await(5, TimeUnit.SECONDS));

            long[] usage = client.getTokenUsage();
            assertEquals(10, usage[0]);
            assertEquals(20, usage[1]);
            assertEquals(30, usage[2]);
        }

        @Test
        @Order(3)
        @DisplayName("resetTokenUsage：重置为零")
        void resetTokenUsage_shouldClear() throws Exception {
            setupEnabledClient();
            when(mockProvider.getAdvice("context")).thenReturn("advice");
            when(mockProvider.getTokenUsage()).thenReturn(new long[]{10, 20, 30});

            CountDownLatch latch = new CountDownLatch(1);
            client.setOnAdviceReceived(msg -> latch.countDown());
            client.getAdviceAsync("context");
            assertTrue(latch.await(5, TimeUnit.SECONDS));

            client.resetTokenUsage();
            long[] usage = client.getTokenUsage();
            assertEquals(0, usage[0]);
            assertEquals(0, usage[1]);
            assertEquals(0, usage[2]);
        }
    }

    // ========== 熔断器 ==========

    @Nested
    @DisplayName("熔断器测试")
    @TestMethodOrder(OrderAnnotation.class)
    class CircuitBreakerTest {

        @Test
        @Order(1)
        @DisplayName("初始状态：熔断器关闭")
        void initialState_circuitBreakerClosed() {
            assertFalse(client.isCircuitBreakerOpen());
            assertEquals(0, client.getConsecutiveFailures());
        }

        @Test
        @Order(2)
        @DisplayName("连续失败达到阈值后熔断器开启")
        void consecutiveFailures_shouldOpenCircuit() throws Exception {
            setupEnabledClient();
            when(mockProvider.getAdvice(anyString())).thenThrow(new AgentException("error"));

            // 连续失败 5 次
            for (int i = 0; i < 5; i++) {
                CountDownLatch latch = new CountDownLatch(1);
                client.setOnError(msg -> latch.countDown());
                client.getAdviceAsync("context");
                assertTrue(latch.await(5, TimeUnit.SECONDS), "第 " + (i + 1) + " 次失败应触发 onError");
                // 等待一下确保 whenComplete 完成
                Thread.sleep(50);
            }

            assertTrue(client.isCircuitBreakerOpen(), "连续失败5次后熔断器应开启");
        }

        @Test
        @Order(3)
        @DisplayName("熔断器开启后请求被拦截")
        void circuitOpen_shouldBlockRequests() throws Exception {
            setupEnabledClient();
            when(mockProvider.getAdvice(anyString())).thenThrow(new AgentException("error"));

            // 触发熔断器
            for (int i = 0; i < 5; i++) {
                CountDownLatch latch = new CountDownLatch(1);
                client.setOnError(msg -> latch.countDown());
                client.getAdviceAsync("context");
                assertTrue(latch.await(5, TimeUnit.SECONDS));
                Thread.sleep(50);
            }
            assertTrue(client.isCircuitBreakerOpen());

            // 再次请求应被熔断器拦截，返回 null
            AtomicReference<String> errorMsg = new AtomicReference<>();
            client.setOnError(errorMsg::set);
            AgentRequest request = client.getAdviceAsync("context");
            assertNull(request, "熔断器开启时 getAdviceAsync 应返回 null");
            assertTrue(errorMsg.get().contains("暂时不可用"), "应返回熔断器错误消息");
        }

        @Test
        @Order(4)
        @DisplayName("成功请求重置连续失败计数")
        void success_shouldResetFailureCount() throws Exception {
            setupEnabledClient();

            // 先失败 3 次
            when(mockProvider.getAdvice("fail")).thenThrow(new AgentException("error"));
            for (int i = 0; i < 3; i++) {
                CountDownLatch latch = new CountDownLatch(1);
                client.setOnError(msg -> latch.countDown());
                client.getAdviceAsync("fail");
                assertTrue(latch.await(5, TimeUnit.SECONDS));
                Thread.sleep(50);
            }
            assertEquals(3, client.getConsecutiveFailures());

            // 成功 1 次
            when(mockProvider.getAdvice("ok")).thenReturn("ok");
            CountDownLatch latch = new CountDownLatch(1);
            client.setOnAdviceReceived(msg -> latch.countDown());
            client.getAdviceAsync("ok");
            assertTrue(latch.await(5, TimeUnit.SECONDS));
            Thread.sleep(50);

            assertEquals(0, client.getConsecutiveFailures(), "成功后应重置失败计数");
        }
    }

    // ========== 辅助方法 ==========

    private void setupEnabledClient() throws Exception {
        AppConfig.getInstance().setAgentEnabled(true);
        // 使用自定义 endpoint，避免默认的 OpenAiProviderFactory 优先匹配
        when(appConfigRepo.loadAgentConfig()).thenReturn(Map.of(
                "apiKey", "sk-test",
                "endpoint", "http://custom-test/api"));
        when(mockFactory.supports(anyString(), anyString())).thenReturn(true);
        when(mockFactory.create(anyString(), anyString(), anyString(), anyString())).thenReturn(mockProvider);
        when(mockFactory.getName()).thenReturn("MockFactory");
        when(mockProvider.getName()).thenReturn("MockProvider");

        client.addFactory(mockFactory);
        client.initialize();
    }
}
