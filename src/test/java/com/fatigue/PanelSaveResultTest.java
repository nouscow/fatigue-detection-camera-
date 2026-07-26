package com.fatigue;

import com.fatigue.controller.settings.PanelSaveResult;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PanelSaveResult 测试类
 *
 * <p>
 * 覆盖 record 构造、NONE 常量、merge 合并逻辑、边界情况。
 * </p>
 */
@DisplayName("面板保存结果测试")
@TestMethodOrder(OrderAnnotation.class)
public class PanelSaveResultTest {

    @Nested
    @DisplayName("构造与属性访问")
    @TestMethodOrder(OrderAnnotation.class)
    class ConstructionTest {

        @Test
        @Order(1)
        @DisplayName("构造 - 两个字段均为 false")
        void testBothFalse() {
            PanelSaveResult result = new PanelSaveResult(false, false);
            assertFalse(result.modelPathChanged());
            assertFalse(result.agentConfigChanged());
        }

        @Test
        @Order(2)
        @DisplayName("构造 - modelPathChanged 为 true")
        void testModelPathChanged() {
            PanelSaveResult result = new PanelSaveResult(true, false);
            assertTrue(result.modelPathChanged());
            assertFalse(result.agentConfigChanged());
        }

        @Test
        @Order(3)
        @DisplayName("构造 - agentConfigChanged 为 true")
        void testAgentConfigChanged() {
            PanelSaveResult result = new PanelSaveResult(false, true);
            assertFalse(result.modelPathChanged());
            assertTrue(result.agentConfigChanged());
        }

        @Test
        @Order(4)
        @DisplayName("构造 - 两个字段均为 true")
        void testBothTrue() {
            PanelSaveResult result = new PanelSaveResult(true, true);
            assertTrue(result.modelPathChanged());
            assertTrue(result.agentConfigChanged());
        }
    }

    @Nested
    @DisplayName("NONE 常量测试")
    @TestMethodOrder(OrderAnnotation.class)
    class NoneConstantTest {

        @Test
        @Order(1)
        @DisplayName("NONE 常量 - modelPathChanged 为 false")
        void testNoneModelPathChanged() {
            assertFalse(PanelSaveResult.NONE.modelPathChanged());
        }

        @Test
        @Order(2)
        @DisplayName("NONE 常量 - agentConfigChanged 为 false")
        void testNoneAgentConfigChanged() {
            assertFalse(PanelSaveResult.NONE.agentConfigChanged());
        }

        @Test
        @Order(3)
        @DisplayName("NONE 常量 - 与新构造的 (false,false) 相等")
        void testNoneEqualsNewFalseFalse() {
            PanelSaveResult none2 = new PanelSaveResult(false, false);
            assertEquals(PanelSaveResult.NONE, none2);
        }
    }

    @Nested
    @DisplayName("merge 合并方法测试")
    @TestMethodOrder(OrderAnnotation.class)
    class MergeTest {

        @Test
        @Order(1)
        @DisplayName("merge(null) - 返回自身")
        void testMergeNull() {
            PanelSaveResult result = new PanelSaveResult(true, false);
            PanelSaveResult merged = result.merge(null);
            assertSame(result, merged);
        }

        @Test
        @Order(2)
        @DisplayName("merge - 两者均无变更")
        void testMergeNoneWithNone() {
            PanelSaveResult a = PanelSaveResult.NONE;
            PanelSaveResult b = PanelSaveResult.NONE;
            PanelSaveResult merged = a.merge(b);
            assertFalse(merged.modelPathChanged());
            assertFalse(merged.agentConfigChanged());
        }

        @Test
        @Order(3)
        @DisplayName("merge - 仅第一个有 modelPathChanged")
        void testMergeFirstModelChanged() {
            PanelSaveResult a = new PanelSaveResult(true, false);
            PanelSaveResult b = PanelSaveResult.NONE;
            PanelSaveResult merged = a.merge(b);
            assertTrue(merged.modelPathChanged());
            assertFalse(merged.agentConfigChanged());
        }

        @Test
        @Order(4)
        @DisplayName("merge - 仅第二个有 agentConfigChanged")
        void testMergeSecondAgentChanged() {
            PanelSaveResult a = PanelSaveResult.NONE;
            PanelSaveResult b = new PanelSaveResult(false, true);
            PanelSaveResult merged = a.merge(b);
            assertFalse(merged.modelPathChanged());
            assertTrue(merged.agentConfigChanged());
        }

        @Test
        @Order(5)
        @DisplayName("merge - 两者均有变更，合并后均为 true")
        void testMergeBothChanged() {
            PanelSaveResult a = new PanelSaveResult(true, false);
            PanelSaveResult b = new PanelSaveResult(false, true);
            PanelSaveResult merged = a.merge(b);
            assertTrue(merged.modelPathChanged());
            assertTrue(merged.agentConfigChanged());
        }

        @Test
        @Order(6)
        @DisplayName("merge - 两者均全部变更")
        void testMergeAllChanged() {
            PanelSaveResult a = new PanelSaveResult(true, true);
            PanelSaveResult b = new PanelSaveResult(true, true);
            PanelSaveResult merged = a.merge(b);
            assertTrue(merged.modelPathChanged());
            assertTrue(merged.agentConfigChanged());
        }

        @Test
        @Order(7)
        @DisplayName("merge - OR 语义：第一个 true 覆盖第二个 false")
        void testMergeOrSemanticsModel() {
            PanelSaveResult a = new PanelSaveResult(true, false);
            PanelSaveResult b = new PanelSaveResult(false, false);
            PanelSaveResult merged = a.merge(b);
            assertTrue(merged.modelPathChanged());
        }

        @Test
        @Order(8)
        @DisplayName("merge - OR 语义：第二个 true 覆盖第一个 false")
        void testMergeOrSemanticsAgent() {
            PanelSaveResult a = new PanelSaveResult(false, false);
            PanelSaveResult b = new PanelSaveResult(false, true);
            PanelSaveResult merged = a.merge(b);
            assertTrue(merged.agentConfigChanged());
        }

        @Test
        @Order(9)
        @DisplayName("merge - NONE.merge(NONE) 等于 NONE")
        void testNoneMergeNone() {
            PanelSaveResult merged = PanelSaveResult.NONE.merge(PanelSaveResult.NONE);
            assertEquals(PanelSaveResult.NONE, merged);
        }

        @Test
        @Order(10)
        @DisplayName("merge - 链式合并三个结果")
        void testChainedMerge() {
            PanelSaveResult a = new PanelSaveResult(true, false);
            PanelSaveResult b = new PanelSaveResult(false, true);
            PanelSaveResult c = new PanelSaveResult(false, false);
            PanelSaveResult merged = a.merge(b).merge(c);
            assertTrue(merged.modelPathChanged());
            assertTrue(merged.agentConfigChanged());
        }
    }

    @Nested
    @DisplayName("record 等价性与 toString")
    @TestMethodOrder(OrderAnnotation.class)
    class EqualityTest {

        @Test
        @Order(1)
        @DisplayName("equals - 相同值的两个 record 相等")
        void testEqualsSameValues() {
            PanelSaveResult a = new PanelSaveResult(true, false);
            PanelSaveResult b = new PanelSaveResult(true, false);
            assertEquals(a, b);
        }

        @Test
        @Order(2)
        @DisplayName("equals - 不同值的两个 record 不相等")
        void testNotEqualsDifferentValues() {
            PanelSaveResult a = new PanelSaveResult(true, false);
            PanelSaveResult b = new PanelSaveResult(false, true);
            assertNotEquals(a, b);
        }

        @Test
        @Order(3)
        @DisplayName("hashCode - 相同值的 hashCode 相同")
        void testHashCodeSame() {
            PanelSaveResult a = new PanelSaveResult(true, true);
            PanelSaveResult b = new PanelSaveResult(true, true);
            assertEquals(a.hashCode(), b.hashCode());
        }

        @Test
        @Order(4)
        @DisplayName("toString - 包含字段值")
        void testToString() {
            PanelSaveResult result = new PanelSaveResult(true, false);
            String str = result.toString();
            assertTrue(str.contains("true"));
            assertTrue(str.contains("false"));
        }
    }
}
