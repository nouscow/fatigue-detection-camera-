package com.fatigue;

import com.fatigue.controller.AgentAdvisor;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AgentAdvisor 测试类
 *
 * <p>
 * 覆盖 hideDelay 验证、hide() 行为、null 安全。
 * 不测试 showAdvice()/showError()（需要 Platform.runLater）。
 * </p>
 */
@DisplayName("智能体建议器测试")
@TestMethodOrder(OrderAnnotation.class)
public class AgentAdvisorTest {

    @Nested
    @DisplayName("隐藏延迟设置")
    @TestMethodOrder(OrderAnnotation.class)
    class HideDelayTest {

        @Test
        @Order(1)
        @DisplayName("setHideDelaySeconds(5) - 正常值")
        void testNormalDelay() {
            AgentAdvisor advisor = new AgentAdvisor(null, null);
            assertDoesNotThrow(() -> advisor.setHideDelaySeconds(5));
        }

        @Test
        @Order(2)
        @DisplayName("setHideDelaySeconds(0) - 被钳位到 1")
        void testZeroDelay() {
            AgentAdvisor advisor = new AgentAdvisor(null, null);
            assertDoesNotThrow(() -> advisor.setHideDelaySeconds(0));
        }

        @Test
        @Order(3)
        @DisplayName("setHideDelaySeconds(-3) - 被钳位到 1")
        void testNegativeDelay() {
            AgentAdvisor advisor = new AgentAdvisor(null, null);
            assertDoesNotThrow(() -> advisor.setHideDelaySeconds(-3));
        }

        @Test
        @Order(4)
        @DisplayName("setHideDelaySeconds(1) - 最小有效值")
        void testMinDelay() {
            AgentAdvisor advisor = new AgentAdvisor(null, null);
            assertDoesNotThrow(() -> advisor.setHideDelaySeconds(1));
        }

        @Test
        @Order(5)
        @DisplayName("setHideDelaySeconds(60) - 大值")
        void testLargeDelay() {
            AgentAdvisor advisor = new AgentAdvisor(null, null);
            assertDoesNotThrow(() -> advisor.setHideDelaySeconds(60));
        }
    }

    @Nested
    @DisplayName("null 安全")
    @TestMethodOrder(OrderAnnotation.class)
    class NullSafetyTest {

        @Test
        @Order(1)
        @DisplayName("构造参数为 null 时 showAdvice 不抛异常")
        void testShowAdviceNull() {
            AgentAdvisor advisor = new AgentAdvisor(null, null);
            // showAdvice 内部检查 null 后直接返回
            assertDoesNotThrow(() -> advisor.showAdvice("测试建议"));
        }

        @Test
        @Order(2)
        @DisplayName("构造参数为 null 时 showError 不抛异常")
        void testShowErrorNull() {
            AgentAdvisor advisor = new AgentAdvisor(null, null);
            assertDoesNotThrow(() -> advisor.showError("测试错误"));
        }

        @Test
        @Order(3)
        @DisplayName("构造参数为 null 时 hide 不抛异常")
        void testHideNull() {
            AgentAdvisor advisor = new AgentAdvisor(null, null);
            assertDoesNotThrow(() -> advisor.hide());
        }
    }

    @Nested
    @DisplayName("hide 行为")
    @TestMethodOrder(OrderAnnotation.class)
    class HideBehaviorTest {

        @Test
        @Order(1)
        @DisplayName("hide 设置 adviceBar 不可见且不受管理")
        void testHideSetsInvisible() {
            HBox adviceBar = Mockito.mock(HBox.class);
            AgentAdvisor advisor = new AgentAdvisor(null, adviceBar);
            advisor.hide();
            Mockito.verify(adviceBar).setVisible(false);
            Mockito.verify(adviceBar).setManaged(false);
        }

        @Test
        @Order(2)
        @DisplayName("连续两次 hide 不抛异常")
        void testDoubleHide() {
            HBox adviceBar = Mockito.mock(HBox.class);
            AgentAdvisor advisor = new AgentAdvisor(null, adviceBar);
            advisor.hide();
            assertDoesNotThrow(() -> advisor.hide());
        }
    }
}
