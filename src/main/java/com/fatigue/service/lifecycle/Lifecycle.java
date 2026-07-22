package com.fatigue.service.lifecycle;

/**
 * 服务生命周期接口 — 实现此接口的服务可被 ServiceRegistry 统一管理。
 *
 * <p>
 * 新增服务时只需实现此接口并注册到 ServiceRegistry， MainController 无需任何修改即可管理其
 * start/stop/shutdown。
 * </p>
 *
 * <p>
 * 实现类应保证：
 * <ul>
 * <li>start() 可被多次调用（幂等）</li>
 * <li>stop() 可被多次调用（幂等）</li>
 * <li>shutdown() 释放所有原生资源</li>
 * </ul>
 */
public interface Lifecycle {

    /** 启动服务（可多次调用，幂等） */
    void start();

    /** 停止服务（可多次调用，幂等） */
    void stop();

    /** 释放资源（应用关闭时调用，仅一次） */
    void shutdown();
}
