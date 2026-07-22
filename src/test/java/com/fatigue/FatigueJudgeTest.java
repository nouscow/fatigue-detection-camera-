package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FatigueState;
import com.fatigue.service.FatigueJudge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FatigueJudge 单元测试
 *
 * <p>
 * 覆盖核心疲劳判定逻辑：滑窗加权计算、状态转换、无人脸衰减、重置。
 * </p>
 * <p>
 * AppConfig 单例在 @BeforeEach 中通过 setter 配置，避免依赖外部 config.json。
 * </p>
 */
class FatigueJudgeTest {

    private FatigueJudge judge;

    @BeforeEach
    void setUp() {
        AppConfig config = AppConfig.getInstance();
        config.setWindowSize(20);
        config.setEarThreshold(0.2);
        config.setFatigueYellow(30.0);
        config.setFatigueRed(60.0);
        config.setEarClosedFrames(5);

        judge = new FatigueJudge();
    }

    // ========== 初始状态 ==========

    @Test
    @DisplayName("初始状态：疲劳指数=0，状态=NORMAL，连续闭眼=0")
    void initialState_shouldBeDefault() {
        assertEquals(0.0, judge.getFatigueIndex(), 1e-9);
        assertEquals(FatigueState.NORMAL, judge.getCurrentState());
        assertEquals(0, judge.getConsecutiveClosedFrames());
    }

    // ========== 睁眼/闭眼判定 ==========

    @Test
    @DisplayName("睁眼帧（EAR > threshold）：疲劳指数保持 0")
    void openEye_shouldStayNormal() {
        // EAR=0.30 > threshold=0.20 → 睁眼
        for (int i = 0; i < 20; i++) {
            judge.update(0.30, 0.20);
        }
        assertEquals(0.0, judge.getFatigueIndex(), 1e-9);
        assertEquals(FatigueState.NORMAL, judge.getCurrentState());
        assertEquals(0, judge.getConsecutiveClosedFrames());
    }

    @Test
    @DisplayName("闭眼帧（EAR < threshold）：疲劳指数逐步上升")
    void closedEye_fatigueShouldIncrease() {
        // EAR=0.10 < threshold=0.20 → 闭眼
        // 窗口初始为空，10 帧闭眼 → 窗口 10/10 = 100%
        for (int i = 0; i < 10; i++) {
            judge.update(0.10, 0.20);
        }
        assertEquals(100.0, judge.getFatigueIndex(), 1e-6);
        assertEquals(10, judge.getConsecutiveClosedFrames());
    }

    // ========== 状态转换 ==========

    @Test
    @DisplayName("7/20 闭眼帧 → fatigueIndex=35 → YELLOW（阈值30）")
    void partialClosed_shouldTriggerYellow() {
        // 7 帧闭眼 + 13 帧睁眼 → 7/20 = 35%
        for (int i = 0; i < 7; i++) {
            judge.update(0.10, 0.20); // 闭眼
        }
        for (int i = 0; i < 13; i++) {
            judge.update(0.30, 0.20); // 睁眼
        }
        assertEquals(35.0, judge.getFatigueIndex(), 1e-6);
        assertEquals(FatigueState.YELLOW, judge.getCurrentState());
    }

    @Test
    @DisplayName("全部闭眼帧 → fatigueIndex=100 → RED（阈值60）")
    void allClosed_shouldTriggerRed() {
        for (int i = 0; i < 20; i++) {
            judge.update(0.10, 0.20); // 闭眼
        }
        assertEquals(100.0, judge.getFatigueIndex(), 1e-6);
        assertEquals(FatigueState.RED, judge.getCurrentState());
    }

    @Test
    @DisplayName("滑窗溢出：早期闭眼帧被挤出后疲劳指数下降")
    void windowOverflow_oldFramesShouldDrop() {
        // 先注入 20 帧闭眼 → 100%
        for (int i = 0; i < 20; i++) {
            judge.update(0.10, 0.20);
        }
        assertEquals(100.0, judge.getFatigueIndex(), 1e-6);

        // 再注入 10 帧睁眼 → 挤出 10 帧闭眼，窗口内 10 闭眼 + 10 睁眼 = 50%
        for (int i = 0; i < 10; i++) {
            judge.update(0.30, 0.20);
        }
        assertEquals(50.0, judge.getFatigueIndex(), 1e-6);
    }

    // ========== 置信度加权 ==========

    @Test
    @DisplayName("低置信度帧权重被限制到 0.5（不低于 0.5）")
    void lowConfidence_weightCappedAt05() {
        // 10 帧低置信度闭眼 (confidence=0.1 → weight=max(0.5,0.1)=0.5)
        // + 10 帧高置信度睁眼 (confidence=1.0 → weight=1.0)
        for (int i = 0; i < 10; i++) {
            judge.update(0.10, 0.20, 0.1);
        }
        for (int i = 0; i < 10; i++) {
            judge.update(0.30, 0.20, 1.0);
        }
        // weightedClosed = 10 × 0.5 = 5.0
        // totalWeight = 10 × 0.5 + 10 × 1.0 = 15.0
        // fatigueIndex = 5.0 / 15.0 × 100 = 33.33...
        assertEquals(33.333, judge.getFatigueIndex(), 0.01);
        assertEquals(FatigueState.YELLOW, judge.getCurrentState());
    }

    // ========== 无人脸处理 ==========

    @Test
    @DisplayName("onNoFaceDetected：注入非闭眼帧，疲劳指数衰减")
    void onNoFaceDetected_shouldInjectOpenEye() {
        // 先建立疲劳：20 帧全部闭眼 → 100%
        for (int i = 0; i < 20; i++) {
            judge.update(0.10, 0.20);
        }
        assertEquals(100.0, judge.getFatigueIndex(), 1e-6);

        // 调用 20 次 onNoFaceDetected → 每次注入 false(weight=1.0)，挤出 1 帧闭眼
        for (int i = 0; i < 20; i++) {
            judge.onNoFaceDetected();
        }
        // 窗口内全部被替换为 false → 0%
        assertEquals(0.0, judge.getFatigueIndex(), 1e-6);
        assertEquals(FatigueState.NORMAL, judge.getCurrentState());
        assertEquals(0, judge.getConsecutiveClosedFrames());
    }

    @Test
    @DisplayName("onNoFaceDetected 部分替换：10 次后疲劳指数降到 50%")
    void onNoFaceDetected_partialReplacement() {
        // 20 帧闭眼 → 100%
        for (int i = 0; i < 20; i++) {
            judge.update(0.10, 0.20);
        }

        // 10 次 onNoFaceDetected → 挤出 10 帧闭眼，窗口内 10 闭眼 + 10 false
        for (int i = 0; i < 10; i++) {
            judge.onNoFaceDetected();
        }
        // weightedClosed = 10 × 1.0 (闭眼帧 weight=1.0)
        // totalWeight = 10 × 1.0 + 10 × 1.0 = 20.0
        // fatigueIndex = 10/20 × 100 = 50.0
        assertEquals(50.0, judge.getFatigueIndex(), 1e-6);
    }

    // ========== 重置 ==========

    @Test
    @DisplayName("reset()：清除所有状态")
    void reset_shouldClearAll() {
        // 建立疲劳状态
        for (int i = 0; i < 15; i++) {
            judge.update(0.10, 0.20);
        }
        assertTrue(judge.getFatigueIndex() > 0);

        judge.reset();

        assertEquals(0.0, judge.getFatigueIndex(), 1e-9);
        assertEquals(FatigueState.NORMAL, judge.getCurrentState());
        assertEquals(0, judge.getConsecutiveClosedFrames());
    }

    @Test
    @DisplayName("reset(reason)：带原因日志的重置")
    void resetWithReason_shouldClearAll() {
        for (int i = 0; i < 15; i++) {
            judge.update(0.10, 0.20);
        }
        judge.reset("测试重置");

        assertEquals(0.0, judge.getFatigueIndex(), 1e-9);
        assertEquals(FatigueState.NORMAL, judge.getCurrentState());
    }

    // ========== 边界值 ==========

    @Test
    @DisplayName("EAR 恰好等于阈值：不算闭眼（条件是 ear < threshold）")
    void earExactlyAtThreshold_notClosed() {
        judge.update(0.20, 0.20); // EAR == threshold → 不闭眼
        assertEquals(0.0, judge.getFatigueIndex(), 1e-9);
        assertEquals(0, judge.getConsecutiveClosedFrames());
    }

    @Test
    @DisplayName("单参数 update(ear)：使用 AppConfig 的阈值")
    void singleArgUpdate_usesAppConfigThreshold() {
        // AppConfig earThreshold=0.20
        judge.update(0.10); // EAR < 0.20 → 闭眼
        assertEquals(1, judge.getConsecutiveClosedFrames());

        judge.update(0.30); // EAR > 0.20 → 睁眼
        assertEquals(0, judge.getConsecutiveClosedFrames());
    }
}
