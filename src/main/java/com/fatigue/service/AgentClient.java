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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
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
 *
 * <p>
 * 增强功能：
 * <ul>
 * <li>请求取消：getAdviceAsync 返回 AgentRequest，支持 cancel()</li>
 * <li>Token 用量追踪：累计统计 prompt/completion/total tokens</li>
 * <li>简单熔断：连续失败 N 次后进入冷却期，期间不再发送请求</li>
 * </ul>
 * </p>
 */
public class AgentClient {

    private static final Logger logger = LoggerFactory.getLogger(AgentClient.class);

    /** 熔断器：连续失败次数阈值 */
    private static final int CIRCUIT_BREAKER_THRESHOLD = 5;

    /** 熔断器：冷却时间（毫秒） */
    private static final long CIRCUIT_BREAKER_COOLDOWN_MS = 60_000;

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

    // ========== 熔断器状态 ==========

    /** 连续失败次数 */
    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);

    /** 熔断器触发时间戳（0 表示未触发） */
    private final AtomicLong circuitOpenTime = new AtomicLong(0);

    // ========== Token 用量累计 ==========

    /** 累计 prompt tokens */
    private final AtomicLong totalPromptTokens = new AtomicLong(0);

    /** 累计 completion tokens */
    private final AtomicLong totalCompletionTokens = new AtomicLong(0);

    /** 累计 total tokens */
    private final AtomicLong totalTokens = new AtomicLong(0);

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

        // 先设置自定义提示词，确保 createProvider 中 getSystemPrompt() 返回完整内容
        if (promptBuilder instanceof DefaultPromptBuilder) {
            ((DefaultPromptBuilder) promptBuilder).setCustomPrompt(cfg.getAgentCustomPrompt());
        }

        // OCP: 通过工厂列表匹配并创建 Provider
        this.enabled = true;
        this.configSource = source;
        this.provider = createProvider(endpoint, apiKey, model);

        if (this.provider != null) {
            // 配置 maxTokens / temperature
            if (provider instanceof OpenAiCompatibleProvider) {
                OpenAiCompatibleProvider oiProvider = (OpenAiCompatibleProvider) provider;
                oiProvider.setMaxTokens(cfg.getAgentMaxTokens());
                oiProvider.setTemperature(cfg.getAgentTemperature());
            }

            logger.info("已初始化: {} (来源: {}, Key: {})", provider.getName(), source,
                    AppConfigRepository.maskApiKey(apiKey));
            // 初始化成功，重置熔断器
            resetCircuitBreaker();
        } else {
            logger.error("未找到匹配的 Provider 工厂: endpoint={}", endpoint);
            this.enabled = false;
        }
    }

    /**
     * 通过工厂列表创建 Provider（OCP 核心：不再硬编码 new OpenAiCompatibleProvider）。
     */
    private AgentProvider createProvider(String endpoint, String apiKey, String model) {
        String sysPrompt = promptBuilder.getSystemPrompt();
        for (AgentProviderFactory factory : factories) {
            if (factory.supports(endpoint, model)) {
                logger.info("使用工厂: {}", factory.getName());
                return factory.create(endpoint, apiKey, model, sysPrompt);
            }
        }
        // 所有工厂都不匹配 → 尝试最后一个工厂（兜底）
        if (!factories.isEmpty()) {
            AgentProviderFactory fallback = factories.get(factories.size() - 1);
            logger.info("使用兜底工厂: {}", fallback.getName());
            return fallback.create(endpoint, apiKey, model, sysPrompt);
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

    /**
     * 构建上下文（含疲劳严重程度信息）。
     *
     * @param severity
     *            疲劳严重程度（NORMAL/YELLOW/RED），用于分场景提示词
     */
    public String buildContext(double avgEar, double fatigueIndex, String state, double[] recentEarHistory,
            double sessionMinutes, String severity) {
        // 基础上下文已包含状态、趋势、时段等信息（由 DefaultPromptBuilder 处理）
        return promptBuilder.buildContext(avgEar, fatigueIndex, state, recentEarHistory, sessionMinutes);
    }

    public String getSystemPrompt() {
        return promptBuilder.getSystemPrompt();
    }

    /**
     * 获取分场景系统提示词（NORMAL 精简 / WARNING/RED 完整）。
     *
     * @param severity
     *            疲劳状态名称
     * @return 对应场景的系统提示词
     */
    public String getSystemPrompt(String severity) {
        if (promptBuilder instanceof DefaultPromptBuilder) {
            return ((DefaultPromptBuilder) promptBuilder).getSystemPrompt(severity);
        }
        return promptBuilder.getSystemPrompt();
    }

    // ========== 异步调用 ==========

    /**
     * 异步获取智能体建议。
     *
     * <p>
     * 返回 {@link AgentRequest} 句柄，调用方可通过 {@link AgentRequest#cancel()} 取消请求。
     * </p>
     *
     * @param context
     *            上下文信息
     * @return 可取消的请求句柄，若客户端未启用则返回 null
     */
    public AgentRequest getAdviceAsync(String context) {
        // 熔断器检查
        if (isCircuitOpen()) {
            logger.warn("熔断器开启中，跳过请求（连续失败 {} 次）", consecutiveFailures.get());
            if (onError != null) {
                onError.accept("云端服务暂时不可用，请稍后再试");
            }
            return null;
        }

        // 捕获本地引用，防止 executor 线程执行时 provider 被其他线程置 null
        AgentProvider localProvider = this.provider;
        if (!enabled || localProvider == null)
            return null;

        // 通知 UI 请求已开始（显示"正在思考"状态）
        if (onRequestStarted != null) {
            onRequestStarted.run();
        }

        CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> {
            try {
                return localProvider.getAdvice(context);
            } catch (AgentException e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }, executor);

        future.whenComplete((result, error) -> {
            if (error != null) {
                // 请求失败 → 更新熔断器
                recordFailure();
                logger.error("请求失败 (连续失败 {}/{})", consecutiveFailures.get(), CIRCUIT_BREAKER_THRESHOLD,
                        error);
                if (onError != null) {
                    Throwable cause = error instanceof java.util.concurrent.CompletionException
                            && error.getCause() != null
                                    ? error.getCause()
                                    : error;
                    onError.accept("云端智能体请求失败: " + cause.getMessage());
                }
            } else {
                // 请求成功 → 重置熔断器 + 追踪 token 用量
                recordSuccess();
                trackTokenUsage(localProvider);
                logger.info("收到建议");
                if (onAdviceReceived != null) {
                    onAdviceReceived.accept(result);
                }
            }
        });

        return new AgentRequest(future);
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
        OpenAiCompatibleProvider.closeSharedClient();
        provider = null;
        enabled = false;
    }

    // ========== Token 用量追踪 ==========

    /**
     * 获取累计 token 用量。
     *
     * @return long[3]: [0]=promptTokens, [1]=completionTokens, [2]=totalTokens
     */
    public long[] getTokenUsage() {
        return new long[]{totalPromptTokens.get(), totalCompletionTokens.get(), totalTokens.get()};
    }

    /**
     * 重置 token 用量统计。
     */
    public void resetTokenUsage() {
        totalPromptTokens.set(0);
        totalCompletionTokens.set(0);
        totalTokens.set(0);
    }

    private void trackTokenUsage(AgentProvider provider) {
        try {
            long[] usage = provider.getTokenUsage();
            if (usage != null && usage.length >= 3) {
                long newTotal = usage[2];
                if (newTotal > 0) {
                    totalPromptTokens.set(usage[0]);
                    totalCompletionTokens.set(usage[1]);
                    totalTokens.set(newTotal);
                    logger.debug("累计 Token 用量: prompt={}, completion={}, total={}",
                            totalPromptTokens.get(), totalCompletionTokens.get(), totalTokens.get());
                }
            }
        } catch (Exception e) {
            logger.debug("Token 用量追踪失败: {}", e.getMessage());
        }
    }

    // ========== 熔断器 ==========

    /**
     * 检查熔断器是否处于开启状态。
     */
    private boolean isCircuitOpen() {
        long openTime = circuitOpenTime.get();
        if (openTime == 0) {
            return false;
        }
        // 冷却期已过 → 自动关闭熔断器（半开状态，允许一次试探请求）
        if (System.currentTimeMillis() - openTime > CIRCUIT_BREAKER_COOLDOWN_MS) {
            if (circuitOpenTime.compareAndSet(openTime, 0)) {
                logger.info("熔断器冷却期结束，恢复为半开状态");
                consecutiveFailures.set(0);
            }
            return false;
        }
        return true;
    }

    /**
     * 记录一次请求失败。
     */
    private void recordFailure() {
        int failures = consecutiveFailures.incrementAndGet();
        if (failures >= CIRCUIT_BREAKER_THRESHOLD) {
            if (circuitOpenTime.compareAndSet(0, System.currentTimeMillis())) {
                logger.warn("熔断器触发: 连续失败 {} 次，进入 {}s 冷却期", failures,
                        CIRCUIT_BREAKER_COOLDOWN_MS / 1000);
            }
        }
    }

    /**
     * 记录一次请求成功（重置熔断器）。
     */
    private void recordSuccess() {
        resetCircuitBreaker();
    }

    private void resetCircuitBreaker() {
        consecutiveFailures.set(0);
        circuitOpenTime.set(0);
    }

    /**
     * 获取当前连续失败次数（用于测试/监控）。
     */
    public int getConsecutiveFailures() {
        return consecutiveFailures.get();
    }

    /**
     * 熔断器是否处于开启状态（用于测试/监控）。
     */
    public boolean isCircuitBreakerOpen() {
        return isCircuitOpen();
    }
}
