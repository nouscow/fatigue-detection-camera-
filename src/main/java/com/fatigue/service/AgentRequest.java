package com.fatigue.service;

import java.util.concurrent.CompletableFuture;

/**
 * 异步智能体请求句柄 — 支持取消操作。
 *
 * <p>
 * 由 {@link AgentClient#getAdviceAsync(String)} 返回，调用方可通过 {@link #cancel()} 取消正在进行的请求。
 * </p>
 */
public class AgentRequest {

    private final CompletableFuture<String> future;

    public AgentRequest(CompletableFuture<String> future) {
        this.future = future;
    }

    /**
     * 取消此请求。
     *
     * @return true 如果成功取消，false 如果请求已完成或已被取消
     */
    public boolean cancel() {
        return future.cancel(true);
    }

    /**
     * 请求是否已完成。
     */
    public boolean isDone() {
        return future.isDone();
    }

    /**
     * 请求是否已取消。
     */
    public boolean isCancelled() {
        return future.isCancelled();
    }

    /**
     * 获取底层 CompletableFuture。
     */
    public CompletableFuture<String> getFuture() {
        return future;
    }
}
