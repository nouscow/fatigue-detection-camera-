package com.fatigue.service;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FatigueState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedList;
import java.util.Queue;

/**
 * 疲劳判定器 — 综合疲劳指数计算与预警
 *
 * <p>
 * 基于滑动窗口统计闭眼帧占比，归一化为 0–100 的疲劳指数， 并根据阈值判定预警等级。
 * </p>
 *
 * <p>
 * 【算法流程】
 * <ol>
 * <li>每帧输入当前 EAR 值</li>
 * <li>与 {@link AppConfig#getEarThreshold()} 比较，判断是否闭眼</li>
 * <li>连续闭眼帧数达到 {@link AppConfig#getEarClosedFrames()} 时， 将这些帧全部计入闭眼计数</li>
 * <li>在滑窗（{@link AppConfig#getWindowSize()} 帧）内统计闭眼帧占比</li>
 * <li>归一化为 0–100 的疲劳指数</li>
 * <li>根据阈值返回 {@link FatigueState}</li>
 * </ol>
 *
 * <p>
 * 【李】此类的核心算法已搭好框架，需要根据实际测试调优参数。
 * </p>
 * <p>
 * 【樊】在 MainController 中根据返回的 FatigueState 驱动 UI 预警效果。
 * </p>
 */
public class FatigueJudge {

    private static final Logger logger = LoggerFactory.getLogger(FatigueJudge.class);

    /**
     * 加权布尔值 — 用于滑动窗口中记录每帧的闭眼判定及其置信度。
     *
     * <p>
     * 高质量双耳 EAR 贡献 weight=1.0，低质量回退 EAR 贡献 weight=0.3， 这样退化帧不会过度影响疲劳判定。
     * </p>
     */
    private record WeightedBoolean(boolean value, double weight) {
    }

    /** 滑动窗口：记录每帧是否为闭眼帧（带置信度权重） */
    private final Queue<WeightedBoolean> window = new LinkedList<>();

    /** 连续闭眼帧计数器 */
    private int consecutiveClosedFrames = 0;

    /** 当前疲劳指数（0–100） */
    private double fatigueIndex = 0.0;

    /** 当前疲劳状态 */
    private FatigueState currentState = FatigueState.NORMAL;

    /** 哈欠最后一次触发的时间戳（毫秒），0 = 未触发 */
    private long lastYawnTimestamp = 0;

    /** 哈欠衰减周期（毫秒）：一次哈欠对疲劳指数的提升在此时间内线性衰减 */
    private static final long YAWN_DECAY_MS = 5000;

    /** 哈欠对疲劳指数的最大提升（百分点，0–100） */
    private static final double YAWN_BOOST = 15.0;

    /**
     * 输入一帧的 EAR 值，更新疲劳指数和状态。
     *
     * <p>
     * 【调用时机】MainController 每帧调用一次。
     * </p>
     *
     * @param ear
     *            当前帧的 EAR 值（建议使用平滑后的值）
     */
    public void update(double ear) {
        update(ear, AppConfig.getInstance().getEarThreshold());
    }

    /**
     * 输入一帧的 EAR 值，使用自适应校准阈值更新疲劳指数和状态。 默认置信度为 1.0（高质量数据）。
     *
     * @param ear
     *            当前帧的 EAR 值（建议使用平滑后的值）
     * @param earThreshold
     *            校准后的闭眼阈值（由 EarCalculator 自适应计算）
     */
    public void update(double ear, double earThreshold) {
        update(ear, earThreshold, 1.0);
    }

    /**
     * 输入一帧的 EAR 值，使用自适应校准阈值和置信度更新疲劳指数和状态。
     *
     * <p>
     * 置信度加权：高置信度帧（新鲜双耳 EAR）贡献 1.0， 低置信度帧（回退 EAR）贡献 0.1~0.3，降低退化数据对疲劳判定的影响。
     * </p>
     *
     * @param ear
     *            当前帧的 EAR 值
     * @param earThreshold
     *            校准后的闭眼阈值
     * @param confidence
     *            置信度（0.0~1.0），1.0 表示高质量数据
     */
    public void update(double ear, double earThreshold, double confidence) {
        AppConfig config = AppConfig.getInstance();
        int windowSize = config.getWindowSize();

        // Step 1: 判断当前帧是否闭眼
        boolean isEyeClosed = ear < earThreshold;

        // Step 2: 连续闭眼计数（保留用于调试/日志）
        if (isEyeClosed) {
            consecutiveClosedFrames++;
        } else {
            consecutiveClosedFrames = 0;
        }

        // Step 3: 将闭眼判定（带权重）注入滑窗
        // 置信度下限 0.5：即使低质量帧（戴眼镜等）也应显著影响疲劳判定
        double weight = Math.max(0.5, confidence);
        window.add(new WeightedBoolean(isEyeClosed, weight));
        while (window.size() > windowSize) {
            window.poll();
        }

        // Step 4: 计算加权疲劳指数 = 窗口内加权闭眼占比 × 100
        double weightedClosed = 0;
        double totalWeight = 0;
        for (WeightedBoolean wb : window) {
            totalWeight += wb.weight;
            if (wb.value) {
                weightedClosed += wb.weight;
            }
        }
        fatigueIndex = (totalWeight == 0) ? 0.0 : weightedClosed / totalWeight * 100.0;

        // Step 5: 判定疲劳状态
        currentState = FatigueState.fromIndex(fatigueIndex, config.getFatigueYellow(), config.getFatigueRed());
    }

    /**
     * 通知疲劳判定器当前帧是否检测到哈欠。
     *
     * <p>
     * 哈欠信号会对疲劳指数施加一个随时间线性衰减的临时提升（{@link #YAWN_BOOST}），
     * 在 {@link #YAWN_DECAY_MS} 毫秒后完全消失。此提升叠加在 EAR 基线的加权闭眼比例之上，
     * 不会污染滑动窗口中的闭眼统计数据。
     * </p>
     *
     * @param isYawning
     *            当前帧是否检测到哈欠
     */
    public void notifyYawn(boolean isYawning) {
        if (isYawning) {
            lastYawnTimestamp = System.currentTimeMillis();
        }
        long elapsed = System.currentTimeMillis() - lastYawnTimestamp;
        if (elapsed > 0 && elapsed < YAWN_DECAY_MS) {
            double boost = YAWN_BOOST * (1.0 - (double) elapsed / YAWN_DECAY_MS);
            fatigueIndex = Math.min(100.0, fatigueIndex + boost);
            currentState = FatigueState.fromIndex(fatigueIndex,
                    AppConfig.getInstance().getFatigueYellow(),
                    AppConfig.getInstance().getFatigueRed());
        }
    }

    /**
     * 获取当前疲劳指数（0–100）。
     */
    public double getFatigueIndex() {
        return fatigueIndex;
    }

    /**
     * 获取当前疲劳状态。
     */
    public FatigueState getCurrentState() {
        return currentState;
    }

    /**
     * 获取连续闭眼帧数（调试用）。
     */
    public int getConsecutiveClosedFrames() {
        return consecutiveClosedFrames;
    }

    /**
     * 重置所有状态（切换摄像头或重新校准时调用）。
     */
    public void reset() {
        window.clear();
        consecutiveClosedFrames = 0;
        fatigueIndex = 0.0;
        currentState = FatigueState.NORMAL;
        lastYawnTimestamp = 0;
        logger.info("状态已重置");
    }

    /**
     * 重置所有状态（带原因日志）。
     *
     * @param reason
     *            重置原因
     */
    public void reset(String reason) {
        window.clear();
        consecutiveClosedFrames = 0;
        fatigueIndex = 0.0;
        currentState = FatigueState.NORMAL;
        lastYawnTimestamp = 0;
        logger.info("状态已重置: {}", reason);
    }

    /**
     * 处理无人脸帧：向滑窗注入"非闭眼"帧，逐步稀释疲劳指数。
     *
     * <p>
     * 当连续多帧未检测到人脸时，调用此方法使疲劳指数自然衰减归零， 避免因历史数据残留导致误报。
     * </p>
     */
    public void onNoFaceDetected() {
        int windowSize = AppConfig.getInstance().getWindowSize();
        // 注入一个"非闭眼"帧到滑窗（权重 1.0，因为"无人脸"是确定的）
        window.add(new WeightedBoolean(false, 1.0));
        while (window.size() > windowSize) {
            window.poll();
        }
        consecutiveClosedFrames = 0;
        // 重新计算加权疲劳指数
        double weightedClosed = 0;
        double totalWeight = 0;
        for (WeightedBoolean wb : window) {
            totalWeight += wb.weight;
            if (wb.value) {
                weightedClosed += wb.weight;
            }
        }
        fatigueIndex = (totalWeight == 0) ? 0.0 : weightedClosed / totalWeight * 100.0;
        currentState = FatigueState.fromIndex(fatigueIndex, AppConfig.getInstance().getFatigueYellow(),
                AppConfig.getInstance().getFatigueRed());
    }
}
