package com.fatigue;

import com.fatigue.controller.SessionDetailDialog;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SessionDetailDialog 测试类
 *
 * <p>
 * 覆盖 clamp 静态工具方法。
 * 不测试 show/drawFatigueChart/drawChartError/drawDashedLine（需要 Canvas/GraphicsContext/Dialog）。
 * </p>
 */
@DisplayName("会话详情对话框测试")
@TestMethodOrder(OrderAnnotation.class)
public class SessionDetailDialogTest {

    private double invokeClamp(double v) throws Exception {
        Method m = SessionDetailDialog.class.getDeclaredMethod("clamp", double.class);
        m.setAccessible(true);
        return (double) m.invoke(null, v);
    }

    @Nested
    @DisplayName("clamp 方法")
    @TestMethodOrder(OrderAnnotation.class)
    class ClampTest {

        @Test
        @Order(1)
        @DisplayName("正常范围内不变")
        void testInRange() throws Exception {
            assertEquals(50.0, invokeClamp(50.0), 1e-10);
        }

        @Test
        @Order(2)
        @DisplayName("下限 0")
        void testLowerBound() throws Exception {
            assertEquals(0.0, invokeClamp(0.0), 1e-10);
        }

        @Test
        @Order(3)
        @DisplayName("上限 100")
        void testUpperBound() throws Exception {
            assertEquals(100.0, invokeClamp(100.0), 1e-10);
        }

        @Test
        @Order(4)
        @DisplayName("负值钳位到 0")
        void testNegative() throws Exception {
            assertEquals(0.0, invokeClamp(-10.0), 1e-10);
        }

        @Test
        @Order(5)
        @DisplayName("超 100 钳位到 100")
        void testOver100() throws Exception {
            assertEquals(100.0, invokeClamp(150.0), 1e-10);
        }

        @Test
        @Order(6)
        @DisplayName("小数值")
        void testSmallValue() throws Exception {
            assertEquals(0.5, invokeClamp(0.5), 1e-10);
        }

        @Test
        @Order(7)
        @DisplayName("极大值钳位到 100")
        void testHugeValue() throws Exception {
            assertEquals(100.0, invokeClamp(Double.MAX_VALUE), 1e-10);
        }

        @Test
        @Order(8)
        @DisplayName("极小值钳位到 0")
        void testTinyValue() throws Exception {
            assertEquals(0.0, invokeClamp(-Double.MAX_VALUE), 1e-10);
        }

        @Test
        @Order(9)
        @DisplayName("NaN 行为 - clamp 不特殊处理 NaN")
        void testNaN() throws Exception {
            double result = invokeClamp(Double.NaN);
            // Math.max(0, Math.min(100, NaN)) → NaN (NaN comparisons return false)
            assertTrue(Double.isNaN(result));
        }
    }

    @Nested
    @DisplayName("类结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class StructureTest {

        @Test
        @Order(1)
        @DisplayName("show 方法存在且为静态公开")
        void testShowMethodExists() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod("show",
                    javafx.stage.Stage.class,
                    com.fatigue.db.entity.Session.class,
                    com.fatigue.db.entity.Person.class,
                    com.fatigue.db.FaceDataRepository.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(2)
        @DisplayName("TIME_FMT 字段存在")
        void testTimeFmtExists() throws Exception {
            var f = SessionDetailDialog.class.getDeclaredField("TIME_FMT");
            assertTrue(Modifier.isStatic(f.getModifiers()));
            assertTrue(Modifier.isFinal(f.getModifiers()));
        }
    }
}
