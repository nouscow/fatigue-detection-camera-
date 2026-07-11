package com.fatigue;

import com.fatigue.model.FatigueState;
import com.fatigue.service.EarCalculator;
import com.fatigue.model.FaceLandmarks;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * EAR 计算器单元测试
 *
 * <p>【李】这是测试模板，后续根据实际实现补充更多测试用例。</p>
 *
 * <p>运行方式：
 * <ul>
 *   <li>IDE：右键 → Run Test</li>
 *   <li>Maven：{@code mvn test}</li>
 * </ul>
 */
class EarCalculatorTest {

    private final EarCalculator calculator = new EarCalculator();

    /**
     * 测试：完全睁眼时 EAR 应该在 0.25–0.35 之间。
     * TODO【李】用真实的关键点坐标替换这些模拟值。
     */
    @Test
    void testOpenEyeEar() {
        // 模拟睁眼：6 个关键点，上下眼睑距离较大
        FaceLandmarks.Point[] eyePoints = {
            new FaceLandmarks.Point(10, 50),  // P1 左眼角
            new FaceLandmarks.Point(30, 35),  // P2 上眼睑1
            new FaceLandmarks.Point(50, 35),  // P3 上眼睑2
            new FaceLandmarks.Point(70, 50),  // P4 右眼角
            new FaceLandmarks.Point(50, 65),  // P5 下眼睑1
            new FaceLandmarks.Point(30, 65),  // P6 下眼睑2
        };

        double ear = calculator.calculateEar(eyePoints);
        assertTrue(ear > 0.2, "睁眼时 EAR 应 > 0.2，实际: " + ear);
    }

    /**
     * 测试：完全闭眼时 EAR 应该 < 0.2。
     * TODO【李】用真实的关键点坐标替换这些模拟值。
     */
    @Test
    void testClosedEyeEar() {
        // 模拟闭眼：上下眼睑几乎重合
        FaceLandmarks.Point[] eyePoints = {
            new FaceLandmarks.Point(10, 50),  // P1 左眼角
            new FaceLandmarks.Point(30, 49),  // P2 上眼睑1（接近中线）
            new FaceLandmarks.Point(50, 49),  // P3 上眼睑2
            new FaceLandmarks.Point(70, 50),  // P4 右眼角
            new FaceLandmarks.Point(50, 51),  // P5 下眼睑1（接近中线）
            new FaceLandmarks.Point(30, 51),  // P6 下眼睑2
        };

        double ear = calculator.calculateEar(eyePoints);
        assertTrue(ear < 0.1, "闭眼时 EAR 应 < 0.1，实际: " + ear);
    }

    /**
     * 测试：FatigueState 枚举的阈值判定。
     */
    @Test
    void testFatigueStateFromIndex() {
        assertEquals(FatigueState.NORMAL, FatigueState.fromIndex(10, 30, 60));
        assertEquals(FatigueState.YELLOW, FatigueState.fromIndex(45, 30, 60));
        assertEquals(FatigueState.RED, FatigueState.fromIndex(75, 30, 60));
        // 边界值
        assertEquals(FatigueState.YELLOW, FatigueState.fromIndex(30, 30, 60));
        assertEquals(FatigueState.RED, FatigueState.fromIndex(60, 30, 60));
    }

    /**
     * 测试：滑动平均平滑函数。
     */
    @Test
    void testSmoothEar() {
        double[] values = {0.3, 0.28, 0.32, 0.29, 0.31};
        double smoothed = calculator.smoothEar(values);
        assertEquals(0.3, smoothed, 0.01, "5 帧平均应接近 0.3");
    }
}
