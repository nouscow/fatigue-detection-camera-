package com.fatigue;

import com.fatigue.exception.ErrorCode;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ErrorCode 测试类
 */
@DisplayName("错误码枚举测试")
@TestMethodOrder(OrderAnnotation.class)
public class ErrorCodeTest {

    @Nested
    @DisplayName("枚举值数量与遍历测试")
    @TestMethodOrder(OrderAnnotation.class)
    class EnumValuesTest {

        @Test
        @Order(1)
        @DisplayName("枚举值数量 - 应该有20个")
        void testEnumCount() {
            assertEquals(20, ErrorCode.values().length);
        }

        @Test
        @Order(2)
        @DisplayName("valueOf - 所有枚举值可通过名称获取")
        void testValueOfAll() {
            for (ErrorCode code : ErrorCode.values()) {
                assertEquals(code, ErrorCode.valueOf(code.name()));
            }
        }
    }

    @Nested
    @DisplayName("摄像头模块错误码")
    @TestMethodOrder(OrderAnnotation.class)
    class CameraModuleTest {

        @Test
        @Order(1)
        @DisplayName("CAMERA_OPEN_FAILED - 描述正确")
        void testCameraOpenFailed() {
            assertEquals("摄像头启动失败", ErrorCode.CAMERA_OPEN_FAILED.getDescription());
        }

        @Test
        @Order(2)
        @DisplayName("CAMERA_FRAME_ERROR - 描述正确")
        void testCameraFrameError() {
            assertEquals("摄像头帧处理异常", ErrorCode.CAMERA_FRAME_ERROR.getDescription());
        }

        @Test
        @Order(3)
        @DisplayName("CAMERA_NOT_AVAILABLE - 描述正确")
        void testCameraNotAvailable() {
            assertEquals("摄像头不可用", ErrorCode.CAMERA_NOT_AVAILABLE.getDescription());
        }
    }

    @Nested
    @DisplayName("模型模块错误码")
    @TestMethodOrder(OrderAnnotation.class)
    class ModelModuleTest {

        @Test
        @Order(1)
        @DisplayName("MODEL_LOAD_FAILED - 描述正确")
        void testModelLoadFailed() {
            assertEquals("模型加载失败", ErrorCode.MODEL_LOAD_FAILED.getDescription());
        }

        @Test
        @Order(2)
        @DisplayName("MODEL_INFERENCE_ERROR - 描述正确")
        void testModelInferenceError() {
            assertEquals("模型推理异常", ErrorCode.MODEL_INFERENCE_ERROR.getDescription());
        }
    }

    @Nested
    @DisplayName("检测管线错误码")
    @TestMethodOrder(OrderAnnotation.class)
    class DetectionPipelineTest {

        @Test
        @Order(1)
        @DisplayName("DETECTION_PIPELINE_ERROR - 描述正确")
        void testDetectionPipelineError() {
            assertEquals("检测管线异常", ErrorCode.DETECTION_PIPELINE_ERROR.getDescription());
        }

        @Test
        @Order(2)
        @DisplayName("EAR_CALCULATION_ERROR - 描述正确")
        void testEarCalculationError() {
            assertEquals("EAR计算异常", ErrorCode.EAR_CALCULATION_ERROR.getDescription());
        }
    }

    @Nested
    @DisplayName("人脸识别错误码")
    @TestMethodOrder(OrderAnnotation.class)
    class RecognitionTest {

        @Test
        @Order(1)
        @DisplayName("RECOGNITION_EXTRACT_ERROR - 描述正确")
        void testRecognitionExtractError() {
            assertEquals("特征提取失败", ErrorCode.RECOGNITION_EXTRACT_ERROR.getDescription());
        }

        @Test
        @Order(2)
        @DisplayName("RECOGNITION_IDENTIFY_ERROR - 描述正确")
        void testRecognitionIdentifyError() {
            assertEquals("人脸比对失败", ErrorCode.RECOGNITION_IDENTIFY_ERROR.getDescription());
        }
    }

    @Nested
    @DisplayName("数据库错误码")
    @TestMethodOrder(OrderAnnotation.class)
    class DatabaseTest {

        @Test
        @Order(1)
        @DisplayName("DATABASE_CONNECT_FAILED - 描述正确")
        void testDatabaseConnectFailed() {
            assertEquals("数据库连接失败", ErrorCode.DATABASE_CONNECT_FAILED.getDescription());
        }

        @Test
        @Order(2)
        @DisplayName("DATABASE_QUERY_ERROR - 描述正确")
        void testDatabaseQueryError() {
            assertEquals("数据库查询异常", ErrorCode.DATABASE_QUERY_ERROR.getDescription());
        }

        @Test
        @Order(3)
        @DisplayName("DATABASE_SAVE_ERROR - 描述正确")
        void testDatabaseSaveError() {
            assertEquals("数据库保存异常", ErrorCode.DATABASE_SAVE_ERROR.getDescription());
        }
    }

    @Nested
    @DisplayName("配置模块错误码")
    @TestMethodOrder(OrderAnnotation.class)
    class ConfigModuleTest {

        @Test
        @Order(1)
        @DisplayName("CONFIG_LOAD_FAILED - 描述正确")
        void testConfigLoadFailed() {
            assertEquals("配置加载失败", ErrorCode.CONFIG_LOAD_FAILED.getDescription());
        }

        @Test
        @Order(2)
        @DisplayName("CONFIG_PARSE_ERROR - 描述正确")
        void testConfigParseError() {
            assertEquals("配置解析异常", ErrorCode.CONFIG_PARSE_ERROR.getDescription());
        }

        @Test
        @Order(3)
        @DisplayName("CONFIG_SAVE_ERROR - 描述正确")
        void testConfigSaveError() {
            assertEquals("配置保存失败", ErrorCode.CONFIG_SAVE_ERROR.getDescription());
        }
    }

    @Nested
    @DisplayName("智能体模块错误码")
    @TestMethodOrder(OrderAnnotation.class)
    class AgentModuleTest {

        @Test
        @Order(1)
        @DisplayName("AGENT_API_ERROR - 描述正确")
        void testAgentApiError() {
            assertEquals("智能体API调用失败", ErrorCode.AGENT_API_ERROR.getDescription());
        }

        @Test
        @Order(2)
        @DisplayName("AGENT_TIMEOUT - 描述正确")
        void testAgentTimeout() {
            assertEquals("智能体请求超时", ErrorCode.AGENT_TIMEOUT.getDescription());
        }
    }

    @Nested
    @DisplayName("视频文件错误码")
    @TestMethodOrder(OrderAnnotation.class)
    class VideoModuleTest {

        @Test
        @Order(1)
        @DisplayName("VIDEO_LOAD_FAILED - 描述正确")
        void testVideoLoadFailed() {
            assertEquals("视频文件加载失败", ErrorCode.VIDEO_LOAD_FAILED.getDescription());
        }

        @Test
        @Order(2)
        @DisplayName("VIDEO_PLAYBACK_ERROR - 描述正确")
        void testVideoPlaybackError() {
            assertEquals("视频播放异常", ErrorCode.VIDEO_PLAYBACK_ERROR.getDescription());
        }
    }

    @Nested
    @DisplayName("通用错误码")
    @TestMethodOrder(OrderAnnotation.class)
    class GenericTest {

        @Test
        @Order(1)
        @DisplayName("UNKNOWN_ERROR - 描述正确")
        void testUnknownError() {
            assertEquals("未知错误", ErrorCode.UNKNOWN_ERROR.getDescription());
        }
    }

    @Nested
    @DisplayName("错误码通用属性测试")
    @TestMethodOrder(OrderAnnotation.class)
    class GeneralPropertiesTest {

        @Test
        @Order(1)
        @DisplayName("所有错误码的描述不为null")
        void testAllDescriptionsNotNull() {
            for (ErrorCode code : ErrorCode.values()) {
                assertNotNull(code.getDescription(),
                        code.name() + " 的描述不应为null");
            }
        }

        @Test
        @Order(2)
        @DisplayName("所有错误码的描述不为空字符串")
        void testAllDescriptionsNotEmpty() {
            for (ErrorCode code : ErrorCode.values()) {
                assertFalse(code.getDescription().isEmpty(),
                        code.name() + " 的描述不应为空");
            }
        }

        @Test
        @Order(3)
        @DisplayName("所有错误码的描述都是中文")
        void testAllDescriptionsContainChinese() {
            for (ErrorCode code : ErrorCode.values()) {
                String desc = code.getDescription();
                // 简单检查：至少包含一个中文字符
                boolean hasChinese = desc.chars()
                        .anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN);
                assertTrue(hasChinese,
                        code.name() + " 的描述应包含中文: " + desc);
            }
        }
    }
}
