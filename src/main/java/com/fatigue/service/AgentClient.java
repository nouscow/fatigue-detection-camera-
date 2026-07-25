package com.fatigue.service;

import com.fatigue.config.AppConfig;
import com.fatigue.db.AppConfigRepository;
import com.fatigue.service.agent.AgentProviderFactory;
import com.fatigue.service.agent.DefaultPromptBuilder;
import com.fatigue.service.agent.OpenAiProviderFactory;
import com.fatigue.service.agent.PromptBuilder;
import com.fatigue.util.NetworkUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * 云端智能体客户端 — 门面类（重构版）
 *
 * <p>
 * OCP 保证：
 * <ul>
 * <li>新增 AI 提供者 → 创建 AgentProviderFactory 实现类，addFactory() 注册即可</li>
 * <li>更换提示词策略 → 创建 PromptBuilder 实现类，setPromptBuilder() 注入即可</li>
 * <li>AgentClient 本身无需任何修改</li>
 * </ul>
 * </p>
 */
public class AgentClient {

    private static final Logger logger = LoggerFactory.getLogger(AgentClient.class);

    private final AppConfigRepository appConfigRepo;
    private AgentProvider provider;
    private ExecutorService executor;
    private boolean enabled;

    /** 可插拔的提示词构建器 */
    private PromptBuilder promptBuilder = new DefaultPromptBuilder();

    /** 提供者工厂列表（按优先级排序） */
    private final List<AgentProviderFactory> factories = new ArrayList<>();

    /** 当前配置来源（用于日志追踪） */
    private String configSource = "未初始化";

    /** 回调：收到智能体回复 */
    private Consumer<String> onAdviceReceived;
    /** 回调：请求失败 */
    private Consumer<String> onError;
    /** 回调：异步请求开始（用于 UI 显示"正在思考"） */
    private Runnable onRequestStarted;

    public AgentClient(AppConfigRepository appConfigRepo) {
        this.appConfigRepo = appConfigRepo;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "AgentClient-Thread");
            t.setDaemon(true);
            return t;
        });
        this.enabled = false;

        // 默认注册 OpenAI 兼容工厂
        factories.add(new OpenAiProviderFactory());
    }

    // ========== OCP 扩展点 ==========

    /**
     * 注册新的 AgentProviderFactory。
     *
     * <p>
     * OCP 入口：新增 AI 提供者时调用此方法注册， AgentClient 内部自动根据 endpoint/model 匹配合适的工厂。
     * </p>
     */
    public void addFactory(AgentProviderFactory factory) {
        if (factory != null && !factories.contains(factory)) {
            factories.add(factory);
            logger.info("注册 Provider 工厂: {}", factory.getName());
        }
    }

    /**
     * 设置提示词构建器（替换默认的 DefaultPromptBuilder）。
     *
     * <p>
     * OCP 入口：定制提示词策略时调用此方法。
     * </p>
     */
    public void setPromptBuilder(PromptBuilder builder) {
        if (builder != null) {
            this.promptBuilder = builder;
        }
    }

    /**
     * 获取当前提示词构建器。
     */
    public PromptBuilder getPromptBuilder() {
        return promptBuilder;
    }

    // ========== 初始化 ==========

    /**
     * 初始化客户端（三优先级 fallback）。
     */
    public void initialize() {
        AppConfig cfg = AppConfig.getInstance();

        if (!cfg.isAgentEnabled()) {
            this.enabled = false;
            this.provider = null;
            this.configSource = "未启用";
            logger.info("云端智能体未启用（config.json -> agent.enabled=false）");
            return;
        }

        if (!NetworkUtils.isNetworkAvailable()) {
            this.enabled = false;
            this.provider = null;
            this.configSource = "离线";
            logger.info("网络不可用，云端智能体已禁用");
            return;
        }

        // 三优先级 fallback
        String endpoint = null;
        String apiKey = null;
        String model = null;
        String source = null;

        // 优先级 1：数据库
        try {
            java.util.Map<String, String> dbConfig = appConfigRepo.loadAgentConfig();
            if (dbConfig.containsKey("apiKey") && !dbConfig.get("apiKey").isEmpty()) {
                endpoint = dbConfig.getOrDefault("endpoint", cfg.getAgentEndpoint());
                apiKey = dbConfig.get("apiKey");
                model = dbConfig.getOrDefault("model", cfg.getAgentModel());
                source = "数据库";
            }
        } catch (Exception e) {
            logger.warn("数据库读取失败，降级: {}", e.getMessage());
        }

        // 优先级 2：secrets.properties → config.json（getAgentApiKey 已内置回退）
        if (apiKey == null || apiKey.isEmpty()) {
            String secretKey = cfg.getAgentApiKey();
            if (secretKey != null && !secretKey.isEmpty()) {
                endpoint = cfg.getAgentEndpoint();
                apiKey = secretKey;
                model = cfg.getAgentModel();
                source = "secrets.properties";
            }
        }

        if (apiKey == null || apiKey.isEmpty()) {
            this.enabled = false;
            this.provider = null;
            this.configSource = "未配置";
            logger.info("API Key 未配置，云端智能体已禁用");
            return;
        }

        // OCP: 通过工厂列表匹配并创建 Provider
        this.enabled = true;
        this.configSource = source;
        this.provider = createProvider(endpoint, apiKey, model);

        if (this.provider != null) {
            logger.info("已初始化: {} (来源: {}, Key: {})", provider.getName(), source,
                    AppConfigRepository.maskApiKey(apiKey));
        } else {
            logger.error("未找到匹配的 Provider 工厂: endpoint={}", endpoint);
            this.enabled = false;
        }
    }

    /**
     * 通过工厂列表创建 Provider（OCP 核心：不再硬编码 new OpenAiCompatibleProvider）。
     */
    private AgentProvider createProvider(String endpoint, String apiKey, String model) {
        for (AgentProviderFactory factory : factories) {
            if (factory.supports(endpoint, model)) {
                logger.info("使用工厂: {}", factory.getName());
                return factory.create(endpoint, apiKey, model);
            }
        }
        // 所有工厂都不匹配 → 尝试最后一个工厂（兜底）
        if (!factories.isEmpty()) {
            AgentProviderFactory fallback = factories.get(factories.size() - 1);
            logger.info("使用兜底工厂: {}", fallback.getName());
            return fallback.create(endpoint, apiKey, model);
        }
        return null;
    }

    public void reload() {
        // 先关闭旧的 executor，防止线程泄漏
        ExecutorService oldExecutor = this.executor;
        if (oldExecutor != null) {
            oldExecutor.shutdown();
            try {
                if (!oldExecutor.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS)) {
                    oldExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                oldExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        shutdownProvider();
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "AgentClient-Thread");
            t.setDaemon(true);
            return t;
        });
        initialize();
    }

    private void shutdownProvider() {
        this.enabled = false;
        this.provider = null;
    }

    public boolean isEnabled() {
        return enabled && provider != null;
    }

    public String getConfigSource() {
        return configSource;
    }

    // ========== 上下文构建（委托给 PromptBuilder） ==========

    public String buildContext(double avgEar, double fatigueIndex, String state, double[] recentEarHistory,
            double sessionMinutes) {
        return promptBuilder.buildContext(avgEar, fatigueIndex, state, recentEarHistory, sessionMinutes);
    }

    public String buildContext(double avgEar, double fatigueIndex, String state, double[] recentEarHistory) {
        return buildContext(avgEar, fatigueIndex, state, recentEarHistory, -1);
    }

    public String getSystemPrompt() {
        return promptBuilder.getSystemPrompt();
    }

    // ========== 异步调用 ==========

    public void getAdviceAsync(String context) {
        // 捕获本地引用，防止 executor 线程执行时 provider 被其他线程置 null
        AgentProvider localProvider = this.provider;
        if (!enabled || localProvider == null)
            return;

        // 通知 UI 请求已开始（显示"正在思考"状态）
        if (onRequestStarted != null) {
            onRequestStarted.run();
        }

        CompletableFuture.supplyAsync(() -> {
            try {
                return localProvider.getAdvice(context);
            } catch (AgentException e) {
                throw new RuntimeException(e);
            }
        }, executor).whenComplete((result, error) -> {
            if (error != null) {
                logger.error("请求失败", error);
                if (onError != null) {
                    onError.accept("云端智能体请求失败: " + error.getMessage());
                }
            } else {
                logger.info("收到建议");
                if (onAdviceReceived != null) {
                    onAdviceReceived.accept(result);
                }
            }
        });
    }

    // ========== 回调 ==========

    public void setOnAdviceReceived(Consumer<String> callback) {
        this.onAdviceReceived = callback;
    }

    public void setOnError(Consumer<String> callback) {
        this.onError = callback;
    }

    public void setOnRequestStarted(Runnable callback) {
        this.onRequestStarted = callback;
    }

    public boolean testConnection() {
        if (!isEnabled())
            return false;
        return provider.testConnection();
    }

    public void shutdown() {
        if (executor != null) {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(3, java.util.concurrent.TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        provider = null;
        enabled = false;
    }
}
