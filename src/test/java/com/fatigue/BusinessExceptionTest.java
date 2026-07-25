package com.fatigue;

import com.fatigue.exception.BusinessException;
import com.fatigue.exception.ErrorCode;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BusinessException 测试类
 */
@DisplayName("业务异常测试")
@TestMethodOrder(OrderAnnotation.class)
public class BusinessExceptionTest {

    @Nested
    @DisplayName("构造器测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ConstructorTest {

        @Test
        @Order(1)
        @DisplayName("单参数构造器 - 仅errorCode")
        void testSingleArgConstructor() {
            BusinessException ex = new BusinessException(ErrorCode.CAMERA_OPEN_FAILED);
            assertEquals(ErrorCode.CAMERA_OPEN_FAILED, ex.getErrorCode());
            assertEquals("摄像头启动失败", ex.getMessage());
            assertNull(ex.getCause());
        }

        @Test
        @Order(2)
        @DisplayName("双参数构造器 - errorCode + message")
        void testErrorCodeAndMessageConstructor() {
            BusinessException ex = new BusinessException(ErrorCode.CONFIG_PARSE_ERROR, "config.json 格式错误");
            assertEquals(ErrorCode.CONFIG_PARSE_ERROR, ex.getErrorCode());
            assertEquals("config.json 格式错误", ex.getMessage());
            assertNull(ex.getCause());
        }

        @Test
        @Order(3)
        @DisplayName("双参数构造器 - errorCode + cause")
        void testErrorCodeAndCauseConstructor() {
            Throwable cause = new RuntimeException("IO异常");
            BusinessException ex = new BusinessException(ErrorCode.CAMERA_FRAME_ERROR, cause);
            assertEquals(ErrorCode.CAMERA_FRAME_ERROR, ex.getErrorCode());
            assertEquals("摄像头帧处理异常", ex.getMessage());
            assertSame(cause, ex.getCause());
        }

        @Test
        @Order(4)
        @DisplayName("三参数构造器 - errorCode + message + cause")
        void testFullConstructor() {
            Throwable cause = new RuntimeException("底层异常");
            BusinessException ex = new BusinessException(
                    ErrorCode.DATABASE_SAVE_ERROR, "保存记录失败", cause);
            assertEquals(ErrorCode.DATABASE_SAVE_ERROR, ex.getErrorCode());
            assertEquals("保存记录失败", ex.getMessage());
            assertSame(cause, ex.getCause());
        }

        @Test
        @Order(5)
        @DisplayName("三参数构造器 - message和cause都可为null")
        void testNullMessageAndCause() {
            BusinessException ex = new BusinessException(ErrorCode.UNKNOWN_ERROR, null, null);
            assertEquals(ErrorCode.UNKNOWN_ERROR, ex.getErrorCode());
            assertNull(ex.getMessage());
            assertNull(ex.getCause());
        }

        @Test
        @Order(6)
        @DisplayName("双参数构造器 - cause为null")
        void testErrorCodeWithNullCause() {
            BusinessException ex = new BusinessException(ErrorCode.MODEL_LOAD_FAILED, (Throwable) null);
            assertEquals(ErrorCode.MODEL_LOAD_FAILED, ex.getErrorCode());
            assertNull(ex.getCause());
        }
    }

    @Nested
    @DisplayName("异常特性测试")
    @TestMethodOrder(OrderAnnotation.class)
    class ExceptionPropertiesTest {

        @Test
        @Order(1)
        @DisplayName("BusinessException是RuntimeException的子类")
        void testIsRuntimeException() {
            BusinessException ex = new BusinessException(ErrorCode.UNKNOWN_ERROR);
            assertInstanceOf(RuntimeException.class, ex);
        }

        @Test
        @Order(2)
        @DisplayName("getErrorCode返回正确的错误码")
        void testGetErrorCode() {
            for (ErrorCode code : ErrorCode.values()) {
                BusinessException ex = new BusinessException(code);
                assertEquals(code, ex.getErrorCode());
            }
        }

        @Test
        @Order(3)
        @DisplayName("可以正常抛出和捕获")
        void testThrowAndCatch() {
            assertThrows(BusinessException.class, () -> {
                throw new BusinessException(ErrorCode.AGENT_API_ERROR, "智能体调用失败");
            });
        }

        @Test
        @Order(4)
        @DisplayName("cause链正确传递")
        void testCauseChain() {
            Exception rootCause = new IllegalArgumentException("参数非法");
            BusinessException bizEx = new BusinessException(
                    ErrorCode.EAR_CALCULATION_ERROR, "EAR计算出错", rootCause);

            assertEquals(ErrorCode.EAR_CALCULATION_ERROR, bizEx.getErrorCode());
            assertSame(rootCause, bizEx.getCause());
            assertEquals("参数非法", bizEx.getCause().getMessage());
        }

        @Test
        @Order(5)
        @DisplayName("不同错误码的异常消息不同")
        void testDifferentErrorCodesDifferentMessages() {
            BusinessException ex1 = new BusinessException(ErrorCode.CAMERA_OPEN_FAILED);
            BusinessException ex2 = new BusinessException(ErrorCode.MODEL_LOAD_FAILED);
            assertNotEquals(ex1.getMessage(), ex2.getMessage());
        }
    }
}
