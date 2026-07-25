package com.fatigue;

import com.fatigue.service.audit.AuditEvent;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AuditEvent 枚举单元测试 — 覆盖所有事件类型的属性、标签和格式。
 */
@DisplayName("AuditEvent 枚举测试")
@TestMethodOrder(OrderAnnotation.class)
class AuditEventTest {

    // ========== getCode 测试 ==========

    @Nested
    @DisplayName("getCode 事件代码")
    @TestMethodOrder(OrderAnnotation.class)
    class GetCodeTests {

        @Test
        @Order(1)
        @DisplayName("APP_START 代码为 APP-001")
        void appStartCode() {
            assertEquals("APP-001", AuditEvent.APP_START.getCode());
        }

        @Test
        @Order(2)
        @DisplayName("SESSION_START 代码为 SESSION-001")
        void sessionStartCode() {
            assertEquals("SESSION-001", AuditEvent.SESSION_START.getCode());
        }

        @Test
        @Order(3)
        @DisplayName("CONFIG_CHANGE 代码为 CONFIG-001")
        void configChangeCode() {
            assertEquals("CONFIG-001", AuditEvent.CONFIG_CHANGE.getCode());
        }

        @Test
        @Order(4)
        @DisplayName("CAMERA_START 代码为 CAMERA-001")
        void cameraStartCode() {
            assertEquals("CAMERA-001", AuditEvent.CAMERA_START.getCode());
        }

        @Test
        @Order(5)
        @DisplayName("FACE_REGISTERED 代码为 FACE-001")
        void faceRegisteredCode() {
            assertEquals("FACE-001", AuditEvent.FACE_REGISTERED.getCode());
        }

        @Test
        @Order(6)
        @DisplayName("DATA_EXPORT 代码为 DATA-001")
        void dataExportCode() {
            assertEquals("DATA-001", AuditEvent.DATA_EXPORT.getCode());
        }
    }

    // ========== getDescription 测试 ==========

    @Nested
    @DisplayName("getDescription 事件描述")
    @TestMethodOrder(OrderAnnotation.class)
    class GetDescriptionTests {

        @Test
        @Order(1)
        @DisplayName("APP_START 描述为应用启动")
        void appStartDesc() {
            assertEquals("应用启动", AuditEvent.APP_START.getDescription());
        }

        @Test
        @Order(2)
        @DisplayName("SESSION_START 描述为监测会话启动")
        void sessionStartDesc() {
            assertEquals("监测会话启动", AuditEvent.SESSION_START.getDescription());
        }

        @Test
        @Order(3)
        @DisplayName("所有事件描述非空")
        void allDescriptionsNonEmpty() {
            for (AuditEvent event : AuditEvent.values()) {
                assertNotNull(event.getDescription(), event.name() + " 描述不应为 null");
                assertFalse(event.getDescription().isEmpty(), event.name() + " 描述不应为空");
            }
        }
    }

    // ========== getLabel 测试 ==========

    @Nested
    @DisplayName("getLabel 格式化标签")
    @TestMethodOrder(OrderAnnotation.class)
    class GetLabelTests {

        @Test
        @Order(1)
        @DisplayName("APP_START 标签格式正确")
        void appStartLabel() {
            assertEquals("[APP-001] 应用启动", AuditEvent.APP_START.getLabel());
        }

        @Test
        @Order(2)
        @DisplayName("SESSION_END 标签格式正确")
        void sessionEndLabel() {
            assertEquals("[SESSION-002] 监测会话结束", AuditEvent.SESSION_END.getLabel());
        }

        @Test
        @Order(3)
        @DisplayName("所有事件标签包含方括号格式的代码")
        void allLabelsFormatted() {
            for (AuditEvent event : AuditEvent.values()) {
                String label = event.getLabel();
                assertTrue(label.startsWith("["), event.name() + " 标签应以 [ 开头");
                assertTrue(label.contains("]"), event.name() + " 标签应包含 ]");
                assertTrue(label.contains(event.getCode()), event.name() + " 标签应包含事件代码");
            }
        }

        @Test
        @Order(4)
        @DisplayName("标签格式为 [code] description")
        void labelFormat() {
            for (AuditEvent event : AuditEvent.values()) {
                String expected = "[" + event.getCode() + "] " + event.getDescription();
                assertEquals(expected, event.getLabel(), event.name() + " 标签格式不正确");
            }
        }
    }

    // ========== 枚举完整性测试 ==========

    @Nested
    @DisplayName("枚举完整性")
    @TestMethodOrder(OrderAnnotation.class)
    class EnumCompleteness {

        @Test
        @Order(1)
        @DisplayName("所有枚举值都有非空 code")
        void allCodesNonEmpty() {
            for (AuditEvent event : AuditEvent.values()) {
                assertNotNull(event.getCode());
                assertFalse(event.getCode().isEmpty());
            }
        }

        @Test
        @Order(2)
        @DisplayName("所有 code 唯一")
        void allCodesUnique() {
            AuditEvent[] events = AuditEvent.values();
            for (int i = 0; i < events.length; i++) {
                for (int j = i + 1; j < events.length; j++) {
                    assertNotEquals(events[i].getCode(), events[j].getCode(),
                            "事件代码不应重复: " + events[i] + " 和 " + events[j]);
                }
            }
        }

        @Test
        @Order(3)
        @DisplayName("枚举值数量正确（共 20 个）")
        void enumCount() {
            assertEquals(20, AuditEvent.values().length);
        }

        @Test
        @Order(4)
        @DisplayName("valueOf 正确解析枚举名称")
        void valueOf() {
            assertEquals(AuditEvent.APP_START, AuditEvent.valueOf("APP_START"));
            assertEquals(AuditEvent.SESSION_END, AuditEvent.valueOf("SESSION_END"));
            assertEquals(AuditEvent.DATA_DELETE, AuditEvent.valueOf("DATA_DELETE"));
        }

        @Test
        @Order(5)
        @DisplayName("无效枚举名称抛异常")
        void invalidValueOf() {
            assertThrows(IllegalArgumentException.class, () -> AuditEvent.valueOf("NON_EXISTENT"));
        }
    }

    // ========== 分类覆盖测试 ==========

    @Nested
    @DisplayName("事件分类覆盖")
    @TestMethodOrder(OrderAnnotation.class)
    class CategoryCoverage {

        @Test
        @Order(1)
        @DisplayName("应用生命周期事件")
        void applicationEvents() {
            assertNotNull(AuditEvent.APP_START);
            assertNotNull(AuditEvent.APP_SHUTDOWN);
            assertTrue(AuditEvent.APP_START.getCode().startsWith("APP-"));
        }

        @Test
        @Order(2)
        @DisplayName("监测会话事件")
        void sessionEvents() {
            assertNotNull(AuditEvent.SESSION_START);
            assertNotNull(AuditEvent.SESSION_END);
            assertTrue(AuditEvent.SESSION_START.getCode().startsWith("SESSION-"));
        }

        @Test
        @Order(3)
        @DisplayName("配置变更事件")
        void configEvents() {
            assertNotNull(AuditEvent.CONFIG_CHANGE);
            assertNotNull(AuditEvent.CONFIG_SAVE);
            assertNotNull(AuditEvent.CONFIG_RELOAD);
        }

        @Test
        @Order(4)
        @DisplayName("摄像头操作事件")
        void cameraEvents() {
            assertNotNull(AuditEvent.CAMERA_START);
            assertNotNull(AuditEvent.CAMERA_STOP);
            assertNotNull(AuditEvent.CAMERA_SWITCH);
        }

        @Test
        @Order(5)
        @DisplayName("人脸识别事件")
        void faceEvents() {
            assertNotNull(AuditEvent.FACE_REGISTERED);
            assertNotNull(AuditEvent.FACE_REMOVED);
            assertNotNull(AuditEvent.PERSON_IDENTIFIED);
        }

        @Test
        @Order(6)
        @DisplayName("主题切换事件")
        void themeEvents() {
            assertNotNull(AuditEvent.THEME_CHANGE);
            assertTrue(AuditEvent.THEME_CHANGE.getCode().startsWith("THEME-"));
        }

        @Test
        @Order(7)
        @DisplayName("服务生命周期事件")
        void serviceEvents() {
            assertNotNull(AuditEvent.SERVICE_START);
            assertNotNull(AuditEvent.SERVICE_STOP);
            assertNotNull(AuditEvent.SERVICE_RESET);
        }

        @Test
        @Order(8)
        @DisplayName("数据操作事件")
        void dataEvents() {
            assertNotNull(AuditEvent.DATA_EXPORT);
            assertNotNull(AuditEvent.DATA_IMPORT);
            assertNotNull(AuditEvent.DATA_DELETE);
        }
    }
}
