package com.fatigue.service.lifecycle;

/**
 * 可重置服务接口 — 监测停止时调用 reset() 清除内部状态。
 *
 * <p>
 * 实现此接口的服务在监测切换时会被 ServiceRegistry 自动调用 reset()。
 * </p>
 */
public interface Resettable {

    /** 重置服务内部状态（停止监测时调用） */
    void reset();
}
