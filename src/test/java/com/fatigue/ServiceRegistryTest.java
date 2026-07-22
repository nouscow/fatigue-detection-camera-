package com.fatigue;

import com.fatigue.service.lifecycle.Lifecycle;
import com.fatigue.service.lifecycle.Resettable;
import com.fatigue.service.lifecycle.ServiceRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ServiceRegistry 单元测试 — 覆盖注册、检索、批量生命周期、异常隔离。
 */
@DisplayName("ServiceRegistry 测试")
class ServiceRegistryTest {

    private ServiceRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new ServiceRegistry();
    }

    // ========== 辅助类 ==========

    private static class MockLifecycle implements Lifecycle {

        final List<String> events = new ArrayList<>();
        boolean startThrow = false;
        boolean stopThrow = false;

        @Override
        public void start() {
            if (startThrow)
                throw new RuntimeException("启动失败");
            events.add("started");
        }

        @Override
        public void stop() {
            if (stopThrow)
                throw new RuntimeException("停止失败");
            events.add("stopped");
        }

        @Override
        public void shutdown() {
            events.add("shutdown");
        }
    }

    private static class MockResettable implements Resettable {

        boolean resetCalled = false;
        boolean throwOnReset = false;

        @Override
        public void reset() {
            if (throwOnReset)
                throw new RuntimeException("重置失败");
            resetCalled = true;
        }
    }

    private static class MockLifecycleResettable implements Lifecycle, Resettable {

        final List<String> events = new ArrayList<>();
        boolean resetCalled = false;

        @Override
        public void start() {
            events.add("started");
        }
        @Override
        public void stop() {
            events.add("stopped");
        }
        @Override
        public void shutdown() {
            events.add("shutdown");
        }
        @Override
        public void reset() {
            resetCalled = true;
            events.add("reset");
        }
    }

    private static class PlainService {

        // 非 Lifecycle、非 Resettable 的普通对象
        final String name;
        PlainService(String name) {
            this.name = name;
        }
    }

    // ========== 注册与检索 ==========

    @Nested
    @DisplayName("注册与检索")
    class RegisterAndGet {

        @Test
        @DisplayName("register + get(name, type) 类型安全检索")
        void registerAndGet() {
            MockLifecycle svc = new MockLifecycle();
            registry.register("svc1", svc);

            MockLifecycle result = registry.get("svc1", MockLifecycle.class);
            assertSame(svc, result);
        }

        @Test
        @DisplayName("get(name) 返回原始对象")
        void getByName() {
            PlainService svc = new PlainService("test");
            registry.register("plain", svc);

            Object result = registry.get("plain");
            assertSame(svc, result);
        }

        @Test
        @DisplayName("get(name, type) 类型不匹配返回 null")
        void getTypeMismatch() {
            registry.register("svc", new PlainService("test"));
            MockLifecycle result = registry.get("svc", MockLifecycle.class);
            assertNull(result);
        }

        @Test
        @DisplayName("get 不存在的名称返回 null")
        void getNonExistent() {
            assertNull(registry.get("nonexistent"));
            assertNull(registry.get("nonexistent", MockLifecycle.class));
        }

        @Test
        @DisplayName("register null 服务被忽略")
        void registerNull() {
            registry.register("null", null);
            assertFalse(registry.contains("null"));
            assertEquals(0, registry.size());
        }

        @Test
        @DisplayName("contains 检查服务是否已注册")
        void containsCheck() {
            assertFalse(registry.contains("svc"));
            registry.register("svc", new PlainService("test"));
            assertTrue(registry.contains("svc"));
        }

        @Test
        @DisplayName("size 返回已注册服务数量")
        void sizeCheck() {
            assertEquals(0, registry.size());
            registry.register("a", new PlainService("a"));
            registry.register("b", new PlainService("b"));
            assertEquals(2, registry.size());
        }

        @Test
        @DisplayName("getNames 按注册顺序返回名称列表")
        void getNamesOrder() {
            registry.register("c", new PlainService("c"));
            registry.register("a", new PlainService("a"));
            registry.register("b", new PlainService("b"));

            List<String> names = registry.getNames();
            assertEquals(List.of("c", "a", "b"), names);
        }

        @Test
        @DisplayName("同名注册覆盖旧服务")
        void registerOverwrite() {
            PlainService old = new PlainService("old");
            PlainService replacement = new PlainService("new");
            registry.register("svc", old);
            registry.register("svc", replacement);

            assertSame(replacement, registry.get("svc"));
            assertEquals(1, registry.size());
        }
    }

    // ========== 批量生命周期 ==========

    @Nested
    @DisplayName("批量生命周期")
    class BatchLifecycle {

        @Test
        @DisplayName("startAll 按注册顺序启动 Lifecycle 服务")
        void startAllInOrder() {
            MockLifecycle svc1 = new MockLifecycle();
            MockLifecycle svc2 = new MockLifecycle();
            registry.register("first", svc1);
            registry.register("second", svc2);

            registry.startAll();

            assertEquals(List.of("started"), svc1.events);
            assertEquals(List.of("started"), svc2.events);
        }

        @Test
        @DisplayName("startAll 跳过非 Lifecycle 服务")
        void startAllSkipsNonLifecycle() {
            registry.register("plain", new PlainService("test"));
            assertDoesNotThrow(() -> registry.startAll());
        }

        @Test
        @DisplayName("stopAll 按逆序停止 Lifecycle 服务")
        void stopAllInReverseOrder() {
            List<String> stopOrder = new ArrayList<>();

            MockLifecycle svc1 = new MockLifecycle() {

                @Override
                public void stop() {
                    stopOrder.add("svc1");
                }
            };
            MockLifecycle svc2 = new MockLifecycle() {

                @Override
                public void stop() {
                    stopOrder.add("svc2");
                }
            };
            registry.register("first", svc1);
            registry.register("second", svc2);

            registry.stopAll();
            assertEquals(List.of("svc2", "svc1"), stopOrder);
        }

        @Test
        @DisplayName("shutdownAll 按逆序释放 Lifecycle 服务")
        void shutdownAllInReverseOrder() {
            List<String> shutdownOrder = new ArrayList<>();

            MockLifecycle svc1 = new MockLifecycle() {

                @Override
                public void shutdown() {
                    shutdownOrder.add("svc1");
                }
            };
            MockLifecycle svc2 = new MockLifecycle() {

                @Override
                public void shutdown() {
                    shutdownOrder.add("svc2");
                }
            };
            registry.register("first", svc1);
            registry.register("second", svc2);

            registry.shutdownAll();
            assertEquals(List.of("svc2", "svc1"), shutdownOrder);
        }

        @Test
        @DisplayName("resetAll 调用所有 Resettable 服务的 reset()")
        void resetAllCallsReset() {
            MockResettable r1 = new MockResettable();
            MockResettable r2 = new MockResettable();
            registry.register("r1", r1);
            registry.register("r2", r2);

            registry.resetAll();

            assertTrue(r1.resetCalled);
            assertTrue(r2.resetCalled);
        }

        @Test
        @DisplayName("resetAll 跳过非 Resettable 服务")
        void resetAllSkipsNonResettable() {
            registry.register("plain", new PlainService("test"));
            assertDoesNotThrow(() -> registry.resetAll());
        }

        @Test
        @DisplayName("同时实现 Lifecycle+Resettable 的服务两种操作都响应")
        void dualInterfaceService() {
            MockLifecycleResettable svc = new MockLifecycleResettable();
            registry.register("dual", svc);

            registry.startAll();
            assertTrue(svc.events.contains("started"));

            registry.resetAll();
            assertTrue(svc.resetCalled);

            registry.stopAll();
            assertTrue(svc.events.contains("stopped"));

            registry.shutdownAll();
            assertTrue(svc.events.contains("shutdown"));
        }
    }

    // ========== 异常隔离 ==========

    @Nested
    @DisplayName("异常隔离")
    class ErrorIsolation {

        @Test
        @DisplayName("startAll 单个服务启动失败不影响其他服务")
        void startAllErrorIsolation() {
            MockLifecycle bad = new MockLifecycle();
            bad.startThrow = true;
            MockLifecycle good = new MockLifecycle();

            registry.register("bad", bad);
            registry.register("good", good);

            assertDoesNotThrow(() -> registry.startAll());
            assertEquals(List.of("started"), good.events);
        }

        @Test
        @DisplayName("stopAll 单个服务停止失败不影响其他服务")
        void stopAllErrorIsolation() {
            MockLifecycle bad = new MockLifecycle();
            bad.stopThrow = true;
            MockLifecycle good = new MockLifecycle();

            registry.register("bad", bad);
            registry.register("good", good);

            assertDoesNotThrow(() -> registry.stopAll());
            assertEquals(List.of("stopped"), good.events);
        }

        @Test
        @DisplayName("resetAll 单个服务重置失败不影响其他服务")
        void resetAllErrorIsolation() {
            MockResettable bad = new MockResettable();
            bad.throwOnReset = true;
            MockResettable good = new MockResettable();

            registry.register("bad", bad);
            registry.register("good", good);

            assertDoesNotThrow(() -> registry.resetAll());
            assertTrue(good.resetCalled);
        }
    }

    // ========== 空操作 ==========

    @Nested
    @DisplayName("空操作")
    class EmptyOperations {

        @Test
        @DisplayName("空 registry 调用 startAll/stopAll/shutdownAll/resetAll 不抛异常")
        void emptyLifecycleOps() {
            assertDoesNotThrow(registry::startAll);
            assertDoesNotThrow(registry::stopAll);
            assertDoesNotThrow(registry::shutdownAll);
            assertDoesNotThrow(registry::resetAll);
        }

        @Test
        @DisplayName("空 registry 的 size=0, getNames 为空")
        void emptyRegistryInfo() {
            assertEquals(0, registry.size());
            assertTrue(registry.getNames().isEmpty());
        }
    }
}
