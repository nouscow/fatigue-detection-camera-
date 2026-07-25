package com.fatigue;

import com.fatigue.controller.settings.SettingsContext;
import com.fatigue.db.DatabaseManager;
import com.fatigue.service.FaceDetectorService;
import com.fatigue.service.PersonRegistry;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SettingsContext 测试类
 *
 * <p>
 * 覆盖 record 构造、属性访问、null 容忍、等价性。
 * </p>
 */
@DisplayName("设置上下文测试")
@TestMethodOrder(OrderAnnotation.class)
public class SettingsContextTest {

    @Nested
    @DisplayName("构造与属性访问")
    @TestMethodOrder(OrderAnnotation.class)
    class ConstructionTest {

        @Test
        @Order(1)
        @DisplayName("构造 - 所有参数为 null")
        void testAllNull() {
            SettingsContext ctx = new SettingsContext(null, null, null, null, null);
            assertNull(ctx.owner());
            assertNull(ctx.faceDetectorService());
            assertNull(ctx.personRegistry());
            assertNull(ctx.dbManager());
            assertNull(ctx.appConfigRepo());
        }

        @Test
        @Order(2)
        @DisplayName("构造 - 传入 mock 服务")
        void testWithMocks() {
            FaceDetectorService fds = org.mockito.Mockito.mock(FaceDetectorService.class);
            PersonRegistry pr = org.mockito.Mockito.mock(PersonRegistry.class);
            DatabaseManager db = org.mockito.Mockito.mock(DatabaseManager.class);
            SettingsContext ctx = new SettingsContext(null, fds, pr, db, null);
            assertNull(ctx.owner());
            assertSame(fds, ctx.faceDetectorService());
            assertSame(pr, ctx.personRegistry());
            assertSame(db, ctx.dbManager());
        }

        @Test
        @Order(3)
        @DisplayName("构造 - personRegistry 和 dbManager 允许为 null")
        void testOptionalNull() {
            FaceDetectorService fds = org.mockito.Mockito.mock(FaceDetectorService.class);
            SettingsContext ctx = new SettingsContext(null, fds, null, null, null);
            assertSame(fds, ctx.faceDetectorService());
            assertNull(ctx.personRegistry());
            assertNull(ctx.dbManager());
        }
    }

    @Nested
    @DisplayName("record 等价性")
    @TestMethodOrder(OrderAnnotation.class)
    class EqualityTest {

        @Test
        @Order(1)
        @DisplayName("equals - 全 null 的两个 record 相等")
        void testEqualsAllNull() {
            SettingsContext a = new SettingsContext(null, null, null, null, null);
            SettingsContext b = new SettingsContext(null, null, null, null, null);
            assertEquals(a, b);
        }

        @Test
        @Order(2)
        @DisplayName("equals - 相同 mock 引用的两个 record 相等")
        void testEqualsSameMocks() {
            FaceDetectorService fds = org.mockito.Mockito.mock(FaceDetectorService.class);
            SettingsContext a = new SettingsContext(null, fds, null, null, null);
            SettingsContext b = new SettingsContext(null, fds, null, null, null);
            assertEquals(a, b);
        }

        @Test
        @Order(3)
        @DisplayName("equals - 不同 mock 引用的两个 record 不相等")
        void testNotEqualsDifferentMocks() {
            FaceDetectorService fds1 = org.mockito.Mockito.mock(FaceDetectorService.class);
            FaceDetectorService fds2 = org.mockito.Mockito.mock(FaceDetectorService.class);
            SettingsContext a = new SettingsContext(null, fds1, null, null, null);
            SettingsContext b = new SettingsContext(null, fds2, null, null, null);
            assertNotEquals(a, b);
        }

        @Test
        @Order(4)
        @DisplayName("hashCode - 相同值的 record hashCode 相同")
        void testHashCodeSame() {
            SettingsContext a = new SettingsContext(null, null, null, null, null);
            SettingsContext b = new SettingsContext(null, null, null, null, null);
            assertEquals(a.hashCode(), b.hashCode());
        }

        @Test
        @Order(5)
        @DisplayName("toString - 包含 SettingsContext")
        void testToString() {
            SettingsContext ctx = new SettingsContext(null, null, null, null, null);
            String str = ctx.toString();
            assertTrue(str.contains("SettingsContext"));
        }
    }
}
