package com.fatigue.service;

import com.fatigue.config.AppConfig;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * 云端智能体客户端 — 门面类
 *
 * <p>管理与云端智能体的交互，提供异步调用接口。</p>
 * <p>支持优雅降级：调用失败时不影响本地预警功能。</p>
 */
public class AgentClient {

    private static AgentClient instance;

    private AgentProvider provider;
    private final ExecutorService executor;
    private boolean enabled;

    /** 回调：收到智能体回复 */
    private Consumer<String> onAdviceReceived;
    /** 回调：请求失败 */
    private Consumer<String> onError;

    private AgentClient() {
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "AgentClient-Thread");
            t.setDaemon(true);
            return t;
        });
        this.enabled = false;
    }

    public static synchronized AgentClient getInstance() {
        if (instance == null) {
            instance = new AgentClient();
        }
        return instance;
    }

    /**
     * 初始化客户端（从配置加载参数）。
     */
    public void initialize() {
        AppConfig cfg = AppConfig.getInstance();
        this.enabled = cfg.isAgentEnabled();

        if (enabled) {
            String endpoint = cfg.getAgentEndpoint();
            String apiKey = cfg.getAgentApiKey();
            String model = cfg.getAgentModel();

            this.provider = new OpenAiCompatibleProvider(endpoint, apiKey, model);
            System.out.println("[AgentClient] 已初始化: " + provider.getName());
        } else {
            this.provider = null;
            System.out.println("[AgentClient] 云端智能体未启用");
        }
    }

    /**
     * 重新加载配置（设置面板保存后调用）。
     */
    public void reload() {
        shutdown();
        initialize();
    }

    /**
     * 是否已启用。
     */
    public boolean isEnabled() {
        return enabled && provider != null;
    }

    /**
     * 异步获取建议。
     *
     * @param context 上下文信息（EAR/状态摘要）
     */
    public void getAdviceAsync(String context) {
        if (!isEnabled()) {
            System.out.println("[AgentClient] 未启用，跳过云端请求");
            return;
        }

        CompletableFuture.supplyAsync(() -> {
            try {
                return provider.getAdvice(context);
            } catch (AgentException e) {
                throw new RuntimeException(e);
            }
        }, executor).whenComplete((result, error) -> {
            if (error != null) {
                System.err.println("[AgentClient] 请求失败: " + error.getMessage());
                if (onError != null) {
                    onError.accept("云端智能体请求失败: " + error.getMessage());
                }
            } else {
                System.out.println("[AgentClient] 收到建议: " + result);
                if (onAdviceReceived != null) {
                    onAdviceReceived.accept(result);
                }
            }
        });
    }

    /**
     * 构建上下文摘要（发送给智能体的内容）。
     *
     * @param avgEar 当前平均 EAR 值
     * @param fatigueIndex 疲劳指数 (0-100)
     * @param state 疲劳状态 (NORMAL/YELLOW/RED)
     * @param recentEarHistory 最近 N 帧 EAR 历史
     * @return 格式化的上下文文本
     */
    public String buildContext(double avgEar, double fatigueIndex, String state, double[] recentEarHistory) {
        StringBuilder sb = new StringBuilder();
        sb.append("驾驶员疲劳状态摘要：\n");
        sb.append(String.format("- 当前 EAR 值: %.3f\n", avgEar));
        sb.append(String.format("- 疲劳指数: %.0f/100\n", fatigueIndex));
        sb.append("- 状态: ").append(state).append("\n");

        if (recentEarHistory != null && recentEarHistory.length > 0) {
            sb.append("- 最近 ").append(recentEarHistory.length).append(" 帧 EAR 趋势: ");
            for (int i = 0; i < Math.min(5, recentEarHistory.length); i++) {
                sb.append(String.format("%.3f", recentEarHistory[i]));
                if (i < Math.min(5, recentEarHistory.length) - 1) {
                    sb.append(" → ");
                }
            }
            sb.append("\n");
        }

        sb.append("\n请根据以上数据，给出简洁的安全建议。");
        return sb.toString();
    }

    /**
     * 设置收到建议的回调。
     */
    public void setOnAdviceReceived(Consumer<String> callback) {
        this.onAdviceReceived = callback;
    }

    /**
     * 设置请求失败的回调。
     */
    public void setOnError(Consumer<String> callback) {
        this.onError = callback;
    }

    /**
     * 测试连接。
     */
    public boolean testConnection() {
        if (!isEnabled()) {
            return false;
        }
        return provider.testConnection();
    }

    /**
     * 关闭客户端。
     */
    public void shutdown() {
        executor.shutdown();
        provider = null;
        enabled = false;
    }
}
