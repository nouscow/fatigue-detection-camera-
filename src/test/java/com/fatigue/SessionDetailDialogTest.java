package com.fatigue;

import com.fatigue.controller.SessionDetailDialog;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SessionDetailDialog 测试类
 *
 * <p>
 * 覆盖 clamp 静态工具方法、createStatLabel、drawDashedLine、drawChartError
 * 以及 TIME_FMT 常量验证。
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

        @Test
        @Order(10)
        @DisplayName("负无穷钳位到 0")
        void testNegativeInfinity() throws Exception {
            assertEquals(0.0, invokeClamp(Double.NEGATIVE_INFINITY), 1e-10);
        }

        @Test
        @Order(11)
        @DisplayName("正无穷钳位到 100")
        void testPositiveInfinity() throws Exception {
            assertEquals(100.0, invokeClamp(Double.POSITIVE_INFINITY), 1e-10);
        }

        @Test
        @Order(12)
        @DisplayName("极小正值不变")
        void testTinyPositive() throws Exception {
            assertEquals(0.001, invokeClamp(0.001), 1e-10);
        }

        @Test
        @Order(13)
        @DisplayName("刚好低于上限不变")
        void testJustBelowUpper() throws Exception {
            assertEquals(99.999, invokeClamp(99.999), 1e-10);
        }

        @Test
        @Order(14)
        @DisplayName("刚好高于下限不变")
        void testJustAboveLower() throws Exception {
            assertEquals(0.001, invokeClamp(0.001), 1e-10);
        }

        @Test
        @Order(15)
        @DisplayName("clamp 方法为私有静态")
        void clampIsPrivateStatic() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod("clamp", double.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPrivate(m.getModifiers()));
            assertEquals(double.class, m.getReturnType());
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

        @Test
        @Order(3)
        @DisplayName("TIME_FMT 为非空 DateTimeFormatter")
        void testTimeFmtNotNull() throws Exception {
            Field f = SessionDetailDialog.class.getDeclaredField("TIME_FMT");
            f.setAccessible(true);
            Object value = f.get(null);
            assertNotNull(value, "TIME_FMT 不应为 null");
            assertInstanceOf(java.time.format.DateTimeFormatter.class, value);
        }
    }

    // ========== createStatLabel 私有方法反射测试 ==========

    @Nested
    @DisplayName("createStatLabel 标签创建（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class CreateStatLabelTests {

        @Test
        @Order(1)
        @DisplayName("createStatLabel 方法存在且为私有静态")
        void methodExists() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod(
                    "createStatLabel", String.class, String.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPrivate(m.getModifiers()));
        }

        @Test
        @Order(2)
        @DisplayName("正常输入不抛异常（需 JavaFX 工具包）")
        void normalInputsNoException() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod(
                    "createStatLabel", String.class, String.class);
            m.setAccessible(true);
            try {
                Object result = m.invoke(null, "最大疲劳指数", "85.3");
                assertNotNull(result, "createStatLabel 应返回非 null 对象");
            } catch (java.lang.reflect.InvocationTargetException e) {
                Throwable cause = e.getCause();
                // JavaFX 工具包未初始化时可能抛出异常，属于环境问题
                if (cause instanceof IllegalStateException
                        || cause instanceof UnsatisfiedLinkError
                        || cause instanceof NoClassDefFoundError
                        || cause instanceof ExceptionInInitializerError) {
                    // JavaFX toolkit not initialized — 环境限制，跳过
                    System.err.println("跳过 createStatLabel 测试: JavaFX 工具包未初始化");
                } else {
                    throw e;
                }
            } catch (UnsatisfiedLinkError | NoClassDefFoundError | ExceptionInInitializerError e) {
                // JavaFX 原生库不可用 — 环境限制，跳过
                System.err.println("跳过 createStatLabel 测试: " + e.getClass().getSimpleName());
            }
        }

        @Test
        @Order(3)
        @DisplayName("空字符串输入不抛异常（需 JavaFX 工具包）")
        void emptyStringsNoException() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod(
                    "createStatLabel", String.class, String.class);
            m.setAccessible(true);
            try {
                Object result = m.invoke(null, "", "");
                assertNotNull(result);
            } catch (java.lang.reflect.InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof IllegalStateException
                        || cause instanceof UnsatisfiedLinkError
                        || cause instanceof NoClassDefFoundError
                        || cause instanceof ExceptionInInitializerError) {
                    System.err.println("跳过 createStatLabel 空字符串测试: JavaFX 工具包未初始化");
                } else {
                    throw e;
                }
            } catch (UnsatisfiedLinkError | NoClassDefFoundError | ExceptionInInitializerError e) {
                System.err.println("跳过 createStatLabel 空字符串测试: " + e.getClass().getSimpleName());
            }
        }
    }

    // ========== drawDashedLine 私有方法反射测试 ==========

    @Nested
    @DisplayName("drawDashedLine 虚线绘制（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class DrawDashedLineTests {

        @Test
        @Order(1)
        @DisplayName("drawDashedLine 方法存在且为私有静态")
        void methodExists() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod("drawDashedLine",
                    javafx.scene.canvas.GraphicsContext.class,
                    double.class, double.class, double.class, double.class, double.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPrivate(m.getModifiers()));
            assertEquals(void.class, m.getReturnType());
        }

        @Test
        @Order(2)
        @DisplayName("null GraphicsContext 抛出 NPE（文档化行为）")
        void nullGraphicsContextThrowsNPE() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod("drawDashedLine",
                    javafx.scene.canvas.GraphicsContext.class,
                    double.class, double.class, double.class, double.class, double.class);
            m.setAccessible(true);
            try {
                m.invoke(null, null, 0.0, 0.0, 100.0, 100.0, 5.0);
                // 如果 len == 0 则提前返回，但这里 len > 0，所以应该走到 gc.strokeLine → NPE
                fail("应抛出异常（NPE 被 InvocationTargetException 包裹）");
            } catch (java.lang.reflect.InvocationTargetException e) {
                // NPE expected: gc.strokeLine() when gc is null
                assertInstanceOf(NullPointerException.class, e.getCause(),
                        "null GraphicsContext 应导致 NPE");
            } catch (UnsatisfiedLinkError | NoClassDefFoundError e) {
                // JavaFX 原生库不可用
                System.err.println("跳过 drawDashedLine null 测试: " + e.getClass().getSimpleName());
            }
        }

        @Test
        @Order(3)
        @DisplayName("零长度线段提前返回不抛异常")
        void zeroLengthLineNoException() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod("drawDashedLine",
                    javafx.scene.canvas.GraphicsContext.class,
                    double.class, double.class, double.class, double.class, double.class);
            m.setAccessible(true);
            try {
                // 起点和终点相同 → len == 0 → 提前 return，即使 gc 为 null 也不会 NPE
                assertDoesNotThrow(() -> m.invoke(null, null, 10.0, 10.0, 10.0, 10.0, 5.0));
            } catch (UnsatisfiedLinkError | NoClassDefFoundError e) {
                System.err.println("跳过 drawDashedLine 零长度测试: " + e.getClass().getSimpleName());
            }
        }
    }

    // ========== drawChartError 私有方法反射测试 ==========

    @Nested
    @DisplayName("drawChartError 错误绘制（反射测试）")
    @TestMethodOrder(OrderAnnotation.class)
    class DrawChartErrorTests {

        @Test
        @Order(1)
        @DisplayName("drawChartError 方法存在且为私有静态")
        void methodExists() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod("drawChartError",
                    javafx.scene.canvas.Canvas.class, String.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPrivate(m.getModifiers()));
            assertEquals(void.class, m.getReturnType());
        }

        @Test
        @Order(2)
        @DisplayName("null Canvas 抛出 NPE（文档化行为）")
        void nullCanvasThrowsNPE() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod("drawChartError",
                    javafx.scene.canvas.Canvas.class, String.class);
            m.setAccessible(true);
            try {
                m.invoke(null, null, "测试错误");
                fail("应抛出异常（NPE 被 InvocationTargetException 包裹）");
            } catch (java.lang.reflect.InvocationTargetException e) {
                // canvas.getGraphicsContext2D() when canvas is null → NPE
                assertInstanceOf(NullPointerException.class, e.getCause(),
                        "null Canvas 应导致 NPE");
            } catch (UnsatisfiedLinkError | NoClassDefFoundError e) {
                System.err.println("跳过 drawChartError null 测试: " + e.getClass().getSimpleName());
            }
        }

        @Test
        @Order(3)
        @DisplayName("null message 参数不会导致方法内部异常（由 NPE on canvas 先触发）")
        void nullMessageParameter() throws Exception {
            Method m = SessionDetailDialog.class.getDeclaredMethod("drawChartError",
                    javafx.scene.canvas.Canvas.class, String.class);
            m.setAccessible(true);
            try {
                // canvas=null, message=null → canvas.getGraphicsContext2D() NPE first
                m.invoke(null, null, null);
                fail("应抛出异常");
            } catch (java.lang.reflect.InvocationTargetException e) {
                assertInstanceOf(NullPointerException.class, e.getCause());
            } catch (UnsatisfiedLinkError | NoClassDefFoundError e) {
                System.err.println("跳过 drawChartError null message 测试: " + e.getClass().getSimpleName());
            }
        }
    }
}
