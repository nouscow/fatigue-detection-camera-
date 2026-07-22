package com.fatigue.service.alarm;

import com.fatigue.model.FatigueState;

/**
 * 告警处理器接口 — 新增告警渠道（短信/振动/推送）只需新建实现类。
 *
 * <p>
 * 每个 Handler 独立决定何时触发、如何通知， AlarmService 作为调度器遍历所有 Handler 调用 onStateChange()。
 * </p>
 *
 * <p>
 * OCP 保证：新增短信告警 → 创建 SmsAlarmHandler implements AlarmHandler， 无需修改 AlarmService
 * 或 MainController。
 * </p>
 */
public interface AlarmHandler {

    /**
     * 告警状态变化回调 — 当疲劳状态发生转换时调用。
     *
     * @param previous
     *            上一次的疲劳状态
     * @param current
     *            当前疲劳状态
     * @return true 表示本次状态转换触发了告警
     */
    boolean onStateChange(FatigueState previous, FatigueState current);

    /**
     * 重新加载配置（设置面板保存后调用）。
     */
    void reload();

    /**
     * 释放资源。
     */
    void shutdown();

    /** Handler 名称（用于日志） */
    String getName();
}
