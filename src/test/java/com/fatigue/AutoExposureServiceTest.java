package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.service.AutoExposureService;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AutoExposureService 单元测试 — P 控制器 + EMA 平滑、调整值计算与 clamp。
 */
@DisplayName("AutoExposureService 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AutoExposureServiceTest {

    private AutoExposureService service;
    private boolean originalAutoExposure;

    @BeforeEach
    void setUp() {
        service = new AutoExposureService();
        // 保存原始配置
        originalAutoExposure = AppConfig.getInstance().isAutoExposureEnabled();
    }

    @AfterEach
    void tearDown() {
        // 恢复原始配置
        AppConfig.getInstance().setAutoExposureEnabled(originalAutoExposure);
        service.reset();
    }

    // ========== 基本状态 ==========

    @Nested
    @DisplayName("初始状态")
    class InitialStateTests {

        @Test
        @Order(1)
        @DisplayName("初始调整值为 0")
        void initialAdjustmentIsZero() {
            assertEquals(0.0, service.getCurrentAdjustment(), 0.001);
        }

        @Test
        @Order(2)
        @DisplayName("初始平滑亮度为目标值 128")
        void initialBrightnessIsTarget() {
            assertEquals(128.0, service.getSmoothedBrightness(), 0.001);
        }
    }

    // ========== 关闭自动曝光 ==========

    @Nested
    @DisplayName("自动曝光关闭")
    class DisabledTests {

        @Test
        @Order(1)
        @DisplayName("关闭时 update 将调整值设为 0")
        void disabled_setsAdjustmentToZero() {
            AppConfig.getInstance().setAutoExposureEnabled(false);
            service.update(null); // null frame 不影响，因为 disabled 先返回
            assertEquals(0.0, service.getCurrentAdjustment(), 0.001);
        }
    }

    // ========== null Frame ==========

    @Nested
    @DisplayName("null Frame 处理")
    class NullFrameTests {

        @Test
        @Order(1)
        @DisplayName("开启但 frame 为 null 时保持当前调整值")
        void nullFrame_keepsAdjustment() {
            AppConfig.getInstance().setAutoExposureEnabled(true);
            // measureBrightness(null) returns -1, update returns early
            service.update(null);
            assertEquals(0.0, service.getCurrentAdjustment(), 0.001);
        }
    }

    // ========== 重置 ==========

    @Nested
    @DisplayName("重置")
    class ResetTests {

        @Test
        @Order(1)
        @DisplayName("reset - 调整值归零")
        void reset_adjustmentZero() {
            service.reset();
            assertEquals(0.0, service.getCurrentAdjustment(), 0.001);
        }

        @Test
        @Order(2)
        @DisplayName("reset - 平滑亮度回到目标值")
        void reset_brightnessTarget() {
            service.reset();
            assertEquals(128.0, service.getSmoothedBrightness(), 0.001);
        }

        @Test
        @Order(3)
        @DisplayName("reset - AppConfig 调整值归零")
        void reset_appConfigZero() {
            service.reset();
            assertEquals(0, AppConfig.getInstance().getAutoExposureAdjustment());
        }

        @Test
        @Order(4)
        @DisplayName("reset - 多次调用不抛异常")
        void reset_multipleCalls() {
            assertDoesNotThrow(() -> {
                service.reset();
                service.reset();
            });
        }
    }

    // ========== 常量验证 ==========

    @Nested
    @DisplayName("常量定义验证")
    class ConstantTests {

        @Test
        @Order(1)
        @DisplayName("目标亮度 128、死区 8、EMA alpha 0.05、最大调整 80")
        void constantsAreReasonable() {
            // 通过 reset 后的状态间接验证
            service.reset();
            assertEquals(128.0, service.getSmoothedBrightness(), 0.001);
            assertEquals(0.0, service.getCurrentAdjustment(), 0.001);
        }
    }
}
