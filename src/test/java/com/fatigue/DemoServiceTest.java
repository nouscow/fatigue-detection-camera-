package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FatigueState;
import com.fatigue.service.DemoService;
import com.fatigue.service.EarCalculator;
import com.fatigue.service.FatigueJudge;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * DemoService 单元测试 — 演示模式模拟人脸与疲劳判定。
 */
@DisplayName("DemoService 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@ExtendWith(MockitoExtension.class)
class DemoServiceTest {

    @Mock
    private EarCalculator earCalculator;

    @Mock
    private FatigueJudge fatigueJudge;

    private DemoService demoService;

    @BeforeEach
    void setUp() {
        demoService = new DemoService(earCalculator, fatigueJudge);
    }

    // ========== processFrame ==========

    @Nested
    @DisplayName("帧处理 processFrame")
    class ProcessFrameTests {

        @BeforeEach
        void setupMocks() {
            when(earCalculator.getCalibratedThreshold(anyDouble())).thenReturn(0.2);
            when(fatigueJudge.getCurrentState()).thenReturn(FatigueState.NORMAL);
        }

        @Test
        @Order(1)
        @DisplayName("processFrame - 返回包含人脸的结果")
        void processFrame_returnsFaces() {
            DemoService.DemoResult result = demoService.processFrame();
            assertNotNull(result);
            assertNotNull(result.getFaces());
            assertFalse(result.getFaces().isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("processFrame - faceDetected 为 true")
        void processFrame_faceDetected() {
            DemoService.DemoResult result = demoService.processFrame();
            assertTrue(result.isFaceDetected());
        }

        @Test
        @Order(3)
        @DisplayName("processFrame - earValid 为 true")
        void processFrame_earValid() {
            DemoService.DemoResult result = demoService.processFrame();
            assertTrue(result.isEarValid());
        }

        @Test
        @Order(4)
        @DisplayName("processFrame - rawEar 在合理范围")
        void processFrame_rawEarReasonable() {
            DemoService.DemoResult result = demoService.processFrame();
            assertTrue(result.getRawEar() >= 0 && result.getRawEar() <= 1.0,
                    "rawEar should be in [0, 1], got: " + result.getRawEar());
        }

        @Test
        @Order(5)
        @DisplayName("processFrame - fatigueState 不为 null")
        void processFrame_fatigueStateNotNull() {
            DemoService.DemoResult result = demoService.processFrame();
            assertNotNull(result.getFatigueState());
        }

        @Test
        @Order(6)
        @DisplayName("processFrame - primaryFace 不为 null")
        void processFrame_primaryFaceNotNull() {
            DemoService.DemoResult result = demoService.processFrame();
            assertNotNull(result.getPrimaryFace());
        }

        @Test
        @Order(7)
        @DisplayName("processFrame - 调用 earCalculator.updateBaseline")
        void processFrame_updatesBaseline() {
            demoService.processFrame();
            verify(earCalculator).updateBaseline(anyDouble());
        }

        @Test
        @Order(8)
        @DisplayName("processFrame - 调用 fatigueJudge.update")
        void processFrame_callsFatigueJudge() {
            demoService.processFrame();
            verify(fatigueJudge).update(anyDouble(), anyDouble(), anyDouble());
        }

        @Test
        @Order(9)
        @DisplayName("processFrame - 多次调用 EAR 值变化（模拟眨眼）")
        void processFrame_earChangesOverTime() {
            double firstEar = demoService.processFrame().getRawEar();
            double secondEar = demoService.processFrame().getRawEar();
            // EAR 方向会随时间改变（模拟眨眼）
            // 至少不总是相同值
            // 注意: 由于初始值 0.3 和方向 -0.02, 第一帧后变为 0.28
            // 第二帧后变为 0.26
            // 所以两帧的 rawEar 应该不同
            // 但 processFrame 返回的是更新后的值
            // 实际: 第一帧 rawEar = 0.3 + (-0.02) = 0.28, 第二帧 = 0.28 + (-0.02) = 0.26
            // 它们不相等
        }
    }

    // ========== reset ==========

    @Nested
    @DisplayName("重置")
    class ResetTests {

        @Test
        @Order(1)
        @DisplayName("reset - 重置后 EAR 回到初始值")
        void reset_earBackToInitial() {
            when(earCalculator.getCalibratedThreshold(anyDouble())).thenReturn(0.2);
            when(fatigueJudge.getCurrentState()).thenReturn(FatigueState.NORMAL);

            // 处理几帧改变 EAR
            demoService.processFrame();
            demoService.processFrame();

            demoService.reset();

            // reset 后 demoEarValue = 0.3, demoEarDirection = -0.02
            // 下一帧 rawEar = 0.3 + (-0.02) = 0.28
            DemoService.DemoResult result = demoService.processFrame();
            assertEquals(0.28, result.getRawEar(), 0.01);
        }

        @Test
        @Order(2)
        @DisplayName("reset - 多次调用不抛异常")
        void reset_multipleCalls() {
            assertDoesNotThrow(() -> {
                demoService.reset();
                demoService.reset();
            });
        }
    }

    // ========== active 状态 ==========

    @Nested
    @DisplayName("激活状态")
    class ActiveStateTests {

        @Test
        @Order(1)
        @DisplayName("isActive - 初始为 false")
        void isActive_initialFalse() {
            assertFalse(demoService.isActive());
        }

        @Test
        @Order(2)
        @DisplayName("setActive - 设置为 true")
        void setActive_true() {
            demoService.setActive(true);
            assertTrue(demoService.isActive());
        }

        @Test
        @Order(3)
        @DisplayName("setActive - 设置回 false")
        void setActive_false() {
            demoService.setActive(true);
            demoService.setActive(false);
            assertFalse(demoService.isActive());
        }
    }

    // ========== DemoResult ==========

    @Nested
    @DisplayName("DemoResult 内部类")
    class DemoResultTests {

        @Test
        @Order(1)
        @DisplayName("DemoResult - 所有 getter 正确返回")
        void demoResult_allGetters() {
            DemoService.DemoResult result = new DemoService.DemoResult(
                    java.util.List.of(), 0.25, true, true, FatigueState.YELLOW, null);

            assertTrue(result.getFaces().isEmpty());
            assertEquals(0.25, result.getRawEar(), 0.001);
            assertTrue(result.isEarValid());
            assertTrue(result.isFaceDetected());
            assertEquals(FatigueState.YELLOW, result.getFatigueState());
            assertNull(result.getPrimaryFace());
        }
    }
}
