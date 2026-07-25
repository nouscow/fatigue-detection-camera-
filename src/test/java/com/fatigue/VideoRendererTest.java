package com.fatigue;

import com.fatigue.controller.VideoRenderer;
import com.fatigue.controller.VideoRenderer.DrawStyle;
import com.fatigue.model.FaceLandmarks;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * VideoRenderer 测试类
 *
 * <p>
 * 覆盖 DrawStyle 接口/DEFAULT_STYLE、私有计算方法（normalizePoints、
 * computePointSpreadX、computeContourCenterY、validateEyeBasic、
 * isFaceAtFrameEdge）、drawEyeLandmarks 空安全、updateOcclusionHintUI 空安全。
 * </p>
 */
@DisplayName("视频渲染器测试")
@TestMethodOrder(OrderAnnotation.class)
public class VideoRendererTest {

    private VideoRenderer createRenderer() {
        return new VideoRenderer(null, null, null, null);
    }

    /**
     * 构建测试用人脸关键点。
     * leftEyeCX/leftEyeCY/rightEyeCX/rightEyeCY 为像素坐标。
     */
    private FaceLandmarks createTestFace(double leftEyeCX, double leftEyeCY,
            double rightEyeCX, double rightEyeCY, int imgW, int imgH) {
        List<FaceLandmarks.Point> points = new ArrayList<>();
        for (int i = 0; i < 478; i++) {
            points.add(new FaceLandmarks.Point(0.5 * imgW, 0.5 * imgH, 0));
        }
        int[] leftEye = FaceLandmarks.LEFT_EYE_INDICES;
        for (int i = 0; i < leftEye.length; i++) {
            double angle = 2 * Math.PI * i / leftEye.length;
            points.set(leftEye[i], new FaceLandmarks.Point(
                    (leftEyeCX + 15 * Math.cos(angle)) / imgW,
                    (leftEyeCY + 10 * Math.sin(angle)) / imgH, 0));
        }
        int[] rightEye = FaceLandmarks.RIGHT_EYE_INDICES;
        for (int i = 0; i < rightEye.length; i++) {
            double angle = 2 * Math.PI * i / rightEye.length;
            points.set(rightEye[i], new FaceLandmarks.Point(
                    (rightEyeCX + 15 * Math.cos(angle)) / imgW,
                    (rightEyeCY + 10 * Math.sin(angle)) / imgH, 0));
        }
        return new FaceLandmarks(points, imgW, imgH);
    }

    @Nested
    @DisplayName("DrawStyle 默认风格")
    @TestMethodOrder(OrderAnnotation.class)
    class DefaultStyleTest {

        @Test
        @Order(1)
        @DisplayName("默认风格主色为薄荷绿 #A8E6CF")
        void testPrimaryColor() {
            VideoRenderer renderer = createRenderer();
            DrawStyle style = renderer.getDrawStyle();
            assertEquals("#A8E6CF", style.getPrimaryColor());
        }

        @Test
        @Order(2)
        @DisplayName("默认风格副色为浅琥珀 #FFD3B6")
        void testSecondaryColor() {
            VideoRenderer renderer = createRenderer();
            DrawStyle style = renderer.getDrawStyle();
            assertEquals("#FFD3B6", style.getSecondaryColor());
        }

        @Test
        @Order(3)
        @DisplayName("可靠时线宽 1.5")
        void testLineWidthReliable() {
            VideoRenderer renderer = createRenderer();
            assertEquals(1.5, renderer.getDrawStyle().getLineWidth(true));
        }

        @Test
        @Order(4)
        @DisplayName("不可靠时线宽 0.8")
        void testLineWidthUnreliable() {
            VideoRenderer renderer = createRenderer();
            assertEquals(0.8, renderer.getDrawStyle().getLineWidth(false));
        }

        @Test
        @Order(5)
        @DisplayName("可靠时不透明度 0.8")
        void testOpacityReliable() {
            VideoRenderer renderer = createRenderer();
            assertEquals(0.8, renderer.getDrawStyle().getOpacity(true), 1e-10);
        }

        @Test
        @Order(6)
        @DisplayName("不可靠时不透明度 0.3")
        void testOpacityUnreliable() {
            VideoRenderer renderer = createRenderer();
            assertEquals(0.3, renderer.getDrawStyle().getOpacity(false), 1e-10);
        }
    }

    @Nested
    @DisplayName("DrawStyle 替换")
    @TestMethodOrder(OrderAnnotation.class)
    class StyleReplaceTest {

        @Test
        @Order(1)
        @DisplayName("setDrawStyle 替换为自定义风格")
        void testCustomStyle() {
            VideoRenderer renderer = createRenderer();
            DrawStyle custom = new DrawStyle() {
                @Override public String getPrimaryColor() { return "#FF0000"; }
                @Override public String getSecondaryColor() { return "#00FF00"; }
                @Override public double getLineWidth(boolean reliable) { return 2.0; }
                @Override public double getOpacity(boolean reliable) { return 1.0; }
            };
            renderer.setDrawStyle(custom);
            assertSame(custom, renderer.getDrawStyle());
            assertEquals("#FF0000", renderer.getDrawStyle().getPrimaryColor());
        }

        @Test
        @Order(2)
        @DisplayName("setDrawStyle(null) 回退到默认风格")
        void testNullStyleFallsBack() {
            VideoRenderer renderer = createRenderer();
            DrawStyle original = renderer.getDrawStyle();
            renderer.setDrawStyle(null);
            assertSame(original, renderer.getDrawStyle());
        }

        @Test
        @Order(3)
        @DisplayName("setDrawStyle 后再设 null 恢复默认")
        void testSetCustomThenNull() {
            VideoRenderer renderer = createRenderer();
            DrawStyle defaultStyle = renderer.getDrawStyle();
            DrawStyle custom = new DrawStyle() {
                @Override public String getPrimaryColor() { return "#111"; }
                @Override public String getSecondaryColor() { return "#222"; }
                @Override public double getLineWidth(boolean r) { return 1.0; }
                @Override public double getOpacity(boolean r) { return 0.5; }
            };
            renderer.setDrawStyle(custom);
            assertSame(custom, renderer.getDrawStyle());
            renderer.setDrawStyle(null);
            assertSame(defaultStyle, renderer.getDrawStyle());
        }
    }

    @Nested
    @DisplayName("normalizePoints 私有方法")
    @TestMethodOrder(OrderAnnotation.class)
    class NormalizePointsTest {

        private FaceLandmarks.Point[] invokeNormalize(VideoRenderer renderer,
                FaceLandmarks.Point[] points, int imgW, int imgH) throws Exception {
            Method m = VideoRenderer.class.getDeclaredMethod("normalizePoints",
                    FaceLandmarks.Point[].class, int.class, int.class);
            m.setAccessible(true);
            return (FaceLandmarks.Point[]) m.invoke(renderer, points, imgW, imgH);
        }

        @Test
        @Order(1)
        @DisplayName("归一化 - 像素坐标除以图像尺寸")
        void testNormalize() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(200, 100, 0.5),
                new FaceLandmarks.Point(400, 300, -0.1)
            };
            FaceLandmarks.Point[] result = invokeNormalize(renderer, pts, 800, 600);
            assertEquals(2, result.length);
            assertEquals(0.25, result[0].x(), 1e-10);
            assertEquals(100.0 / 600, result[0].y(), 1e-10);
            assertEquals(0.5, result[0].z(), 1e-10);
            assertEquals(0.5, result[1].x(), 1e-10);
            assertEquals(0.5, result[1].y(), 1e-10);
        }

        @Test
        @Order(2)
        @DisplayName("归一化 - 空数组返回空")
        void testNormalizeEmpty() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = new FaceLandmarks.Point[0];
            FaceLandmarks.Point[] result = invokeNormalize(renderer, pts, 800, 600);
            assertEquals(0, result.length);
        }
    }

    @Nested
    @DisplayName("computePointSpreadX 私有方法")
    @TestMethodOrder(OrderAnnotation.class)
    class SpreadXTest {

        private double invokeSpreadX(VideoRenderer renderer, FaceLandmarks.Point[] points) throws Exception {
            Method m = VideoRenderer.class.getDeclaredMethod("computePointSpreadX",
                    FaceLandmarks.Point[].class);
            m.setAccessible(true);
            return (double) m.invoke(renderer, (Object) points);
        }

        @Test
        @Order(1)
        @DisplayName("展开度 - 正常多点")
        void testNormalSpread() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(10, 20, 0),
                new FaceLandmarks.Point(50, 30, 0),
                new FaceLandmarks.Point(30, 10, 0)
            };
            assertEquals(40.0, invokeSpreadX(renderer, pts), 1e-10);
        }

        @Test
        @Order(2)
        @DisplayName("展开度 - 单点为 0")
        void testSinglePoint() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = { new FaceLandmarks.Point(25, 25, 0) };
            assertEquals(0.0, invokeSpreadX(renderer, pts), 1e-10);
        }

        @Test
        @Order(3)
        @DisplayName("展开度 - null 返回 0")
        void testNull() throws Exception {
            VideoRenderer renderer = createRenderer();
            assertEquals(0.0, invokeSpreadX(renderer, null), 1e-10);
        }

        @Test
        @Order(4)
        @DisplayName("展开度 - 空数组返回 0")
        void testEmpty() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = new FaceLandmarks.Point[0];
            assertEquals(0.0, invokeSpreadX(renderer, pts), 1e-10);
        }

        @Test
        @Order(5)
        @DisplayName("展开度 - 两点")
        void testTwoPoints() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(5, 0, 0),
                new FaceLandmarks.Point(15, 0, 0)
            };
            assertEquals(10.0, invokeSpreadX(renderer, pts), 1e-10);
        }
    }

    @Nested
    @DisplayName("computeContourCenterY 私有方法")
    @TestMethodOrder(OrderAnnotation.class)
    class CenterYTest {

        private double invokeCenterY(VideoRenderer renderer, FaceLandmarks.Point[] points) throws Exception {
            Method m = VideoRenderer.class.getDeclaredMethod("computeContourCenterY",
                    FaceLandmarks.Point[].class);
            m.setAccessible(true);
            return (double) m.invoke(renderer, (Object) points);
        }

        @Test
        @Order(1)
        @DisplayName("中心 Y - 多点平均值")
        void testAverage() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(0, 100, 0),
                new FaceLandmarks.Point(0, 200, 0),
                new FaceLandmarks.Point(0, 300, 0)
            };
            assertEquals(200.0, invokeCenterY(renderer, pts), 1e-10);
        }

        @Test
        @Order(2)
        @DisplayName("中心 Y - 单点")
        void testSingle() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = { new FaceLandmarks.Point(50, 150, 0) };
            assertEquals(150.0, invokeCenterY(renderer, pts), 1e-10);
        }

        @Test
        @Order(3)
        @DisplayName("中心 Y - null 返回 0")
        void testNull() throws Exception {
            VideoRenderer renderer = createRenderer();
            assertEquals(0.0, invokeCenterY(renderer, null), 1e-10);
        }

        @Test
        @Order(4)
        @DisplayName("中心 Y - 空数组返回 0")
        void testEmpty() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = new FaceLandmarks.Point[0];
            assertEquals(0.0, invokeCenterY(renderer, pts), 1e-10);
        }
    }

    @Nested
    @DisplayName("validateEyeBasic 私有方法")
    @TestMethodOrder(OrderAnnotation.class)
    class ValidateEyeBasicTest {

        private boolean invokeValidate(VideoRenderer renderer, FaceLandmarks.Point[] points) throws Exception {
            Method m = VideoRenderer.class.getDeclaredMethod("validateEyeBasic",
                    FaceLandmarks.Point[].class);
            m.setAccessible(true);
            return (boolean) m.invoke(renderer, (Object) points);
        }

        @Test
        @Order(1)
        @DisplayName("null 返回 false")
        void testNull() throws Exception {
            VideoRenderer renderer = createRenderer();
            assertFalse(invokeValidate(renderer, null));
        }

        @Test
        @Order(2)
        @DisplayName("少于 3 点返回 false")
        void testTooFew() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(0.1, 0.2, 0),
                new FaceLandmarks.Point(0.3, 0.4, 0)
            };
            assertFalse(invokeValidate(renderer, pts));
        }

        @Test
        @Order(3)
        @DisplayName("正常眼部 - 返回 true")
        void testValid() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(0.10, 0.20, 0),
                new FaceLandmarks.Point(0.15, 0.22, 0),
                new FaceLandmarks.Point(0.20, 0.18, 0),
                new FaceLandmarks.Point(0.12, 0.25, 0)
            };
            assertTrue(invokeValidate(renderer, pts));
        }

        @Test
        @Order(4)
        @DisplayName("坐标超出范围 - 返回 false")
        void testOutOfRange() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(-0.10, 0.20, 0),
                new FaceLandmarks.Point(0.15, 0.22, 0),
                new FaceLandmarks.Point(0.20, 0.18, 0)
            };
            assertFalse(invokeValidate(renderer, pts));
        }

        @Test
        @Order(5)
        @DisplayName("X 展开度不足 - 返回 false")
        void testInsufficientSpreadX() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(0.100, 0.20, 0),
                new FaceLandmarks.Point(0.101, 0.22, 0),
                new FaceLandmarks.Point(0.102, 0.18, 0)
            };
            assertFalse(invokeValidate(renderer, pts));
        }

        @Test
        @Order(6)
        @DisplayName("Y 展开度不足 - 返回 false")
        void testInsufficientSpreadY() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(0.10, 0.200, 0),
                new FaceLandmarks.Point(0.20, 0.201, 0),
                new FaceLandmarks.Point(0.30, 0.202, 0)
            };
            assertFalse(invokeValidate(renderer, pts));
        }

        @Test
        @Order(7)
        @DisplayName("刚好满足最小展开度 - 返回 true")
        void testExactMinSpread() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks.Point[] pts = {
                new FaceLandmarks.Point(0.10, 0.20, 0),
                new FaceLandmarks.Point(0.10 + 0.003, 0.20, 0),
                new FaceLandmarks.Point(0.10, 0.20 + 0.003, 0)
            };
            assertTrue(invokeValidate(renderer, pts));
        }
    }

    @Nested
    @DisplayName("isFaceAtFrameEdge 私有方法")
    @TestMethodOrder(OrderAnnotation.class)
    class FaceAtFrameEdgeTest {

        private boolean invokeIsFaceAtFrameEdge(VideoRenderer renderer, FaceLandmarks face) throws Exception {
            Method m = VideoRenderer.class.getDeclaredMethod("isFaceAtFrameEdge", FaceLandmarks.class);
            m.setAccessible(true);
            return (boolean) m.invoke(renderer, face);
        }

        @Test
        @Order(1)
        @DisplayName("双眼居中 - 不在边缘")
        void testCenterFace() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks face = createTestFace(
                    0.38 * 640, 0.42 * 480,
                    0.62 * 640, 0.42 * 480,
                    640, 480);
            assertFalse(invokeIsFaceAtFrameEdge(renderer, face));
        }

        @Test
        @Order(2)
        @DisplayName("左眼靠近左边缘 - 返回 true")
        void testLeftEdge() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks face = createTestFace(
                    0.01 * 640, 0.42 * 480,
                    0.25 * 640, 0.42 * 480,
                    640, 480);
            assertTrue(invokeIsFaceAtFrameEdge(renderer, face));
        }

        @Test
        @Order(3)
        @DisplayName("双眼靠近上边缘 - 返回 true")
        void testTopEdge() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks face = createTestFace(
                    0.38 * 640, 0.01 * 480,
                    0.62 * 640, 0.01 * 480,
                    640, 480);
            assertTrue(invokeIsFaceAtFrameEdge(renderer, face));
        }

        @Test
        @Order(4)
        @DisplayName("双眼靠近下边缘 - 返回 true")
        void testBottomEdge() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks face = createTestFace(
                    0.38 * 640, 0.99 * 480,
                    0.62 * 640, 0.99 * 480,
                    640, 480);
            assertTrue(invokeIsFaceAtFrameEdge(renderer, face));
        }

        @Test
        @Order(5)
        @DisplayName("右眼靠近右边缘 - 返回 true")
        void testRightEdge() throws Exception {
            VideoRenderer renderer = createRenderer();
            FaceLandmarks face = createTestFace(
                    0.38 * 640, 0.42 * 480,
                    0.99 * 640, 0.42 * 480,
                    640, 480);
            assertTrue(invokeIsFaceAtFrameEdge(renderer, face));
        }
    }

    @Nested
    @DisplayName("drawEyeLandmarks 空安全")
    @TestMethodOrder(OrderAnnotation.class)
    class DrawEyeLandmarksNullTest {

        @Test
        @Order(1)
        @DisplayName("null faces + null result - landmarkCanvas 为 null 时不抛异常")
        void testNullFacesNullResult() {
            VideoRenderer renderer = createRenderer();
            assertDoesNotThrow(() -> renderer.drawEyeLandmarks(null, null));
        }

        @Test
        @Order(2)
        @DisplayName("空 faces + null result - landmarkCanvas 为 null 时不抛异常")
        void testEmptyFacesNullResult() {
            VideoRenderer renderer = createRenderer();
            assertDoesNotThrow(() -> renderer.drawEyeLandmarks(Collections.emptyList(), null));
        }
    }

    @Nested
    @DisplayName("updateOcclusionHintUI 空安全")
    @TestMethodOrder(OrderAnnotation.class)
    class UpdateOcclusionHintUITest {

        @Test
        @Order(1)
        @DisplayName("occlusionHintLabel 为 null 时不抛异常")
        void testNullLabel() {
            VideoRenderer renderer = createRenderer();
            assertDoesNotThrow(() -> renderer.updateOcclusionHintUI());
        }
    }
}
