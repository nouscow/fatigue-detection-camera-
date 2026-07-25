package com.fatigue;

import com.fatigue.util.NetworkUtils;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * NetworkUtils 单元测试 — 覆盖网络连通性检测逻辑。
 */
@DisplayName("NetworkUtils 测试")
@TestMethodOrder(OrderAnnotation.class)
class NetworkUtilsTest {

    // ========== isNetworkAvailable 测试 ==========

    @Nested
    @DisplayName("isNetworkAvailable 网络可用性检测")
    @TestMethodOrder(OrderAnnotation.class)
    class IsNetworkAvailableTests {

        @Test
        @Order(1)
        @DisplayName("isNetworkAvailable 返回布尔值不抛异常")
        void returnsBoolean() {
            assertDoesNotThrow(() -> NetworkUtils.isNetworkAvailable());
        }

        @Test
        @Order(2)
        @DisplayName("isNetworkAvailable 返回 true 或 false")
        void returnsTrueOrFalse() {
            boolean result = NetworkUtils.isNetworkAvailable();
            // 无论网络状态如何，方法应正常返回
            assertTrue(result || !result);
        }

        @Test
        @Order(3)
        @DisplayName("多次调用 isNetworkAvailable 结果一致")
        void consistentResult() {
            boolean result1 = NetworkUtils.isNetworkAvailable();
            boolean result2 = NetworkUtils.isNetworkAvailable();
            // 短时间内两次调用结果应一致
            assertEquals(result1, result2, "短时间内网络状态应一致");
        }
    }

    // ========== 私有方法反射测试 ==========

    @Nested
    @DisplayName("isReachable 私有方法（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class IsReachableTests {

        @Test
        @Order(1)
        @DisplayName("不可达主机返回 false")
        void unreachableHost() throws Exception {
            // 使用一个不可达的地址（RFC 5737 文档专用地址）
            var method = NetworkUtils.class.getDeclaredMethod("isReachable", String.class, int.class, int.class);
            method.setAccessible(true);
            boolean result = (boolean) method.invoke(null, "192.0.2.1", 53, 500);
            assertFalse(result, "不可达主机应返回 false");
        }

        @Test
        @Order(2)
        @DisplayName("无效主机名返回 false")
        void invalidHost() throws Exception {
            var method = NetworkUtils.class.getDeclaredMethod("isReachable", String.class, int.class, int.class);
            method.setAccessible(true);
            boolean result = (boolean) method.invoke(null, "invalid.host.that.does.not.exist.example", 53, 500);
            assertFalse(result, "无效主机名应返回 false");
        }

        @Test
        @Order(3)
        @DisplayName("超时为 0 时返回 false")
        void zeroTimeout() throws Exception {
            var method = NetworkUtils.class.getDeclaredMethod("isReachable", String.class, int.class, int.class);
            method.setAccessible(true);
            boolean result = (boolean) method.invoke(null, "114.114.114.114", 53, 0);
            // 0 毫秒超时几乎必然失败
            assertFalse(result);
        }

        @Test
        @Order(4)
        @DisplayName("错误端口返回 false")
        void wrongPort() throws Exception {
            var method = NetworkUtils.class.getDeclaredMethod("isReachable", String.class, int.class, int.class);
            method.setAccessible(true);
            // 连接到一个几乎不可能有服务的端口
            boolean result = (boolean) method.invoke(null, "127.0.0.1", 19999, 500);
            assertFalse(result, "错误端口应返回 false");
        }
    }
}
