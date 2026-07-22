package com.fatigue.service.alarm;

import com.fatigue.model.FatigueState;
import com.fatigue.service.lifecycle.Lifecycle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 告警服务（重构版）— 遍历所有 AlarmHandler 分发状态变化。
 *
 * <p>
 * OCP 保证：新增告警渠道只需注册新 Handler，AlarmService 无需任何修改。
 * </p>
 *
 * <p>
 * 用法：
 * 
 * <pre>
 * AlarmService alarm = new AlarmService();
 * alarm.addHandler(new SoundAlarmHandler());
 * alarm.addHandler(new PopupAlarmHandler());
 * alarm.addHandler(new SmsAlarmHandler()); // 未来扩展
 * </pre>
 * </p>
 */
public class AlarmService implements Lifecycle {

    private static final Logger logger = LoggerFactory.getLogger(AlarmService.class);

    /** 所有注册的告警处理器 */
    private final List<AlarmHandler> handlers = new ArrayList<>();

    /** 上一次告警状态（用于检测状态变化） */
    private FatigueState lastAlertState = FatigueState.NORMAL;

    /** 告警是否启用 */
    private boolean enabled = true;

    /** 状态变化回调（外部监听） */
    private Runnable onRedTrigger;

    /**
     * 注册告警处理器。可链式调用。
     *
     * @param handler
     *            告警处理器
     * @return this（支持链式）
     */
    public AlarmService addHandler(AlarmHandler handler) {
        if (handler != null && !handlers.contains(handler)) {
            handlers.add(handler);
            logger.info("注册告警处理器: {}", handler.getName());
        }
        return this;
    }

    /**
     * 移除告警处理器。
     */
    public void removeHandler(AlarmHandler handler) {
        handlers.remove(handler);
    }

    /**
     * 获取所有已注册的处理器（供 UI 展示/管理）。
     */
    public List<AlarmHandler> getHandlers() {
        return new ArrayList<>(handlers);
    }

    /**
     * 设置进入 RED 状态时的回调。
     */
    public void setOnRedTrigger(Runnable onRedTrigger) {
        this.onRedTrigger = onRedTrigger;
    }

    /**
     * 根据疲劳状态分发给所有 Handler。
     *
     * @param currentState
     *            当前疲劳状态
     */
    public void update(FatigueState currentState) {
        if (!enabled) {
            lastAlertState = currentState;
            return;
        }

        boolean anyTriggered = false;
        for (AlarmHandler handler : handlers) {
            try {
                if (handler.onStateChange(lastAlertState, currentState)) {
                    anyTriggered = true;
                }
            } catch (Exception e) {
                logger.error("Handler {} 异常", handler.getName(), e);
            }
        }

        if (anyTriggered && onRedTrigger != null) {
            onRedTrigger.run();
        }

        lastAlertState = currentState;
    }

    // ========== Lifecycle ==========

    @Override
    public void start() {
        for (AlarmHandler handler : handlers) {
            if (handler instanceof Lifecycle lc) {
                lc.start();
            }
        }
    }

    @Override
    public void stop() {
        for (AlarmHandler handler : handlers) {
            if (handler instanceof Lifecycle lc) {
                lc.stop();
            }
        }
    }

    @Override
    public void shutdown() {
        for (AlarmHandler handler : handlers) {
            handler.shutdown();
        }
    }

    // ========== Resettable ==========

    public void resetLastAlertState() {
        this.lastAlertState = FatigueState.NORMAL;
    }

    // ========== Getters / Setters ==========

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public FatigueState getLastAlertState() {
        return lastAlertState;
    }
}
