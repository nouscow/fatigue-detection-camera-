package com.fatigue.service;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * OpenAI 兼容 API 提供者
 *
 * <p>
 * 支持 OpenAI / 通义千问 / 文心一言等兼容 OpenAI 接口风格的 API。
 * </p>
 * <p>
 * 特性：
 * <ul>
 * <li>指数退避重试（仅对可重试错误：5xx、超时、连接失败）</li>
 * <li>不可重试错误（401/400/403）立即失败</li>
 * <li>共享 HttpClient 连接池</li>
 * <li>连接测试（GET /models 验证 API Key，不消耗 token）</li>
 * <li>Token 用量累计追踪</li>
 * <li>Debug 级别请求/响应日志</li>
 * </ul>
 * </p>
 */
public class OpenAiCompatibleProvider implements AgentProvider {

    private static final Logger logger = LoggerFactory.getLogger(OpenAiCompatibleProvider.class);

    /** 共享 HttpClient 实例（线程安全，复用连接池） */
    private static volatile HttpClient sharedHttpClient;
    private static final Object HTTP_CLIENT_LOCK = new Object();

    /** 请求超时时间（秒） */
    private static final int TIMEOUT_SECONDS = 30;

    /** 最大重试次数 */
    private static final int DEFAULT_MAX_RETRIES = 2;

    /** 基础重试延迟（毫秒） */
    private static final long BASE_RETRY_DELAY_MS = 1000;

    /** 连接测试超时（毫秒） */
    private static final int CONNECT_TEST_TIMEOUT_MS = 5000;

    private final String endpoint;
    private final String apiKey;
    private final String model;
    private final String systemPrompt;
    private final int maxRetries;

    /** 最大输出 Token 数（可配置） */
    private volatile int maxTokens = 150;

    /** 生成温度（0.0~1.0，越低越确定性） */
    private volatile double temperature = 0.5;

    /** 累计 token 用量：[0]=promptTokens, [1]=completionTokens, [2]=totalTokens */
    private final AtomicLong promptTokens = new AtomicLong(0);
    private final AtomicLong completionTokens = new AtomicLong(0);
    private final AtomicLong totalTokens = new AtomicLong(0);

    /**
     * 构造 OpenAI 兼容提供者。
     *
     * @param endpoint
     *            API 端点 URL，null 时使用默认 OpenAI 端点
     * @param apiKey
     *            API 密钥
     * @param model
     *            模型名称，null 时使用默认模型
     * @param systemPrompt
     *            系统提示词，null 时使用内置默认提示词
     */
    public OpenAiCompatibleProvider(String endpoint, String apiKey, String model, String systemPrompt) {
        this.endpoint = normalizeEndpoint(endpoint);
        this.apiKey = apiKey;
        this.model = model != null ? model : "gpt-3.5-turbo";
        this.systemPrompt = systemPrompt != null ? systemPrompt : "";
        this.maxRetries = DEFAULT_MAX_RETRIES;
    }

    /**
     * 向后兼容构造器（无系统提示词参数，使用内置默认）。
     */
    public OpenAiCompatibleProvider(String endpoint, String apiKey, String model) {
        this(endpoint, apiKey, model, null);
    }

    /**
     * 完整参数构造器（含 maxTokens 和 temperature）。
     *
     * @param endpoint
     *            API 端点 URL
     * @param apiKey
     *            API 密钥
     * @param model
     *            模型名称
     * @param systemPrompt
     *            系统提示词
     * @param maxTokens
     *            最大输出 Token 数
     * @param temperature
     *            生成温度 (0.0~1.0)
     */
    public OpenAiCompatibleProvider(String endpoint, String apiKey, String model, String systemPrompt,
            int maxTokens, double temperature) {
        this(endpoint, apiKey, model, systemPrompt);
        this.maxTokens = maxTokens;
        this.temperature = temperature;
    }

    /**
     * 设置最大输出 Token 数。
     */
    public void setMaxTokens(int maxTokens) {
        this.maxTokens = maxTokens;
    }

    /**
     * 设置生成温度 (0.0~1.0)。
     */
    public void setTemperature(double temperature) {
        this.temperature = temperature;
    }

    @Override
    public String getAdvice(String context) throws AgentException {
        if (apiKey == null || apiKey.isEmpty()) {
            throw new AgentException("API Key 未配置");
        }

        String requestJson = buildRequestBody(context);
        Exception lastException = null;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                if (attempt > 0) {
                    long delay = calculateBackoff(attempt);
                    logger.info("重试 {}/{} (延迟 {}ms)", attempt, maxRetries, delay);
                    sleep(delay);
                }

                long startTime = System.currentTimeMillis();
                logger.debug("发送请求: model={}, 尝试={}/{}", model, attempt + 1, maxRetries + 1);

                String responseBody = sendRequest(requestJson);

                long elapsed = System.currentTimeMillis() - startTime;
                logger.debug("收到响应: 耗时={}ms, 状态码=200", elapsed);

                String advice = parseResponse(responseBody);
                return validateAdvice(advice);

            } catch (NonRetryableException e) {
                // 不可重试错误（4xx 客户端错误），立即失败
                logger.warn("不可重试错误: HTTP {} - {}", e.statusCode, e.getMessage());
                throw new AgentException("API 错误: HTTP " + e.statusCode + " - " + e.getMessage(), e);

            } catch (Exception e) {
                lastException = e;
                if (attempt < maxRetries) {
                    logger.debug("可重试错误 (尝试 {}/{}): {}", attempt + 1, maxRetries + 1, e.getMessage());
                }
            }
        }

        throw new AgentException(
                "请求失败（重试 " + maxRetries + " 次后）: "
                        + (lastException != null ? lastException.getMessage() : "未知错误"),
                lastException);
    }

    /**
     * 发送 HTTP 请求。
     *
     * @return 响应体字符串
     * @throws NonRetryableException
     *             不可重试的客户端错误
     * @throws Exception
     *             可重试的服务端/网络错误
     */
    private String sendRequest(String requestJson) throws Exception {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(endpoint))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(requestJson)).timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .build();

        HttpResponse<String> response = getSharedHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        int statusCode = response.statusCode();

        if (statusCode == 200) {
            return response.body();
        }

        // 4xx 客户端错误 → 不可重试
        if (statusCode >= 400 && statusCode < 500) {
            String detail = extractErrorDetail(response.body());
            throw new NonRetryableException(statusCode, detail);
        }

        // 5xx 服务端错误 → 可重试
        String detail = extractErrorDetail(response.body());
        throw new RuntimeException("API 错误: HTTP " + statusCode + (detail != null ? " - " + detail : ""));
    }

    /**
     * 解析 API 响应，提取回复内容和 token 用量。
     */
    private String parseResponse(String responseBody) throws AgentException {
        Gson gson = new Gson();
        JsonObject responseJson = gson.fromJson(responseBody, JsonObject.class);

        // 解析 token 用量
        if (responseJson.has("usage") && !responseJson.get("usage").isJsonNull()) {
            JsonObject usage = responseJson.getAsJsonObject("usage");
            long pt = getJsonLong(usage, "prompt_tokens");
            long ct = getJsonLong(usage, "completion_tokens");
            long tt = getJsonLong(usage, "total_tokens");
            promptTokens.addAndGet(pt);
            completionTokens.addAndGet(ct);
            totalTokens.addAndGet(tt);
            logger.debug("Token 用量: prompt={}, completion={}, total={} | 累计: total={}", pt, ct, tt,
                    totalTokens.get());
        }

        // 解析回复内容
        JsonArray choices = responseJson.getAsJsonArray("choices");
        if (choices == null || choices.size() == 0) {
            throw new AgentException("API 返回空结果");
        }

        JsonObject firstChoice = choices.get(0).getAsJsonObject();
        JsonObject message = firstChoice.getAsJsonObject("message");
        if (message == null) {
            throw new AgentException("API 返回格式错误: 缺少 message 字段");
        }

        com.google.gson.JsonElement contentElement = message.get("content");
        if (contentElement == null || contentElement.isJsonNull()) {
            throw new AgentException("API 返回 content 为空");
        }
        return contentElement.getAsString();
    }

    /**
     * 构建请求 JSON。
     */
    private String buildRequestBody(String context) {
        JsonObject requestBody = new JsonObject();
        requestBody.addProperty("model", model);
        requestBody.addProperty("max_tokens", maxTokens);
        requestBody.addProperty("temperature", temperature);

        JsonArray messages = new JsonArray();

        JsonObject systemMsg = new JsonObject();
        systemMsg.addProperty("role", "system");
        systemMsg.addProperty("content", systemPrompt);
        messages.add(systemMsg);

        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", context);
        messages.add(userMsg);

        requestBody.add("messages", messages);

        return new Gson().toJson(requestBody);
    }

    /**
     * 计算指数退避延迟（含随机抖动）。
     *
     * @param attempt
     *            当前重试次数（从 1 开始）
     * @return 延迟毫秒数
     */
    private long calculateBackoff(int attempt) {
        long exponentialDelay = BASE_RETRY_DELAY_MS * (1L << (attempt - 1)); // 1s, 2s, 4s
        long jitter = ThreadLocalRandom.current().nextLong(0, exponentialDelay / 2 + 1);
        return exponentialDelay + jitter;
    }

    /**
     * 从错误响应体中提取错误详情。
     */
    private String extractErrorDetail(String body) {
        if (body == null || body.isEmpty()) {
            return null;
        }
        try {
            JsonObject json = new Gson().fromJson(body, JsonObject.class);
            if (json != null && json.has("error")) {
                JsonObject error = json.getAsJsonObject("error");
                if (error.has("message")) {
                    return error.get("message").getAsString();
                }
            }
        } catch (Exception ignored) {
            // JSON 解析失败，使用原始文本
        }
        return body.length() > 200 ? body.substring(0, 200) : body;
    }

    @Override
    public boolean testConnection() {
        if (apiKey == null || apiKey.isEmpty()) {
            logger.debug("testConnection: API Key 未配置");
            return false;
        }

        try {
            // 发送轻量级认证请求（GET /models），真正验证 API Key 有效性，不消耗 token
            String modelsUrl = deriveModelsUrl(endpoint);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(modelsUrl))
                    .header("Authorization", "Bearer " + apiKey)
                    .GET()
                    .timeout(Duration.ofMillis(CONNECT_TEST_TIMEOUT_MS))
                    .build();

            HttpResponse<String> response = getSharedHttpClient()
                    .send(request, HttpResponse.BodyHandlers.ofString());
            int statusCode = response.statusCode();

            if (statusCode == 200) {
                logger.debug("testConnection: API Key 验证成功");
                return true;
            }

            String detail = extractErrorDetail(response.body());
            if (statusCode == 401 || statusCode == 403) {
                logger.warn("testConnection: API Key 无效 (HTTP {}): {}", statusCode, detail);
            } else {
                logger.warn("testConnection: 服务异常 (HTTP {}): {}", statusCode, detail);
            }
            return false;

        } catch (IOException e) {
            logger.debug("testConnection: 连接失败: {}", e.getMessage());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.debug("testConnection: 被中断");
            return false;
        }
    }

    /**
     * 规范化 API 端点 URL，自动补全用户可能省略的部分。
     *
     * <p>
     * 处理规则：
     * <ul>
     * <li>null/空 → 返回 OpenAI 默认端点</li>
     * <li>缺少协议头 → 补 {@code https://}</li>
     * <li>已包含 {@code /chat/completions} → 原样返回</li>
     * <li>路径以 {@code /v1} 结尾 → 追加 {@code /chat/completions}</li>
     * <li>其他 → 追加 {@code /v1/chat/completions}（OpenAI 兼容标准路径）</li>
     * </ul>
     * </p>
     *
     * @param raw
     *            用户输入的端点（可能不完整）
     * @return 规范化后的完整端点 URL
     */
    static String normalizeEndpoint(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "https://api.openai.com/v1/chat/completions";
        }

        String ep = raw.trim();

        // 补协议头
        if (!ep.startsWith("http://") && !ep.startsWith("https://")) {
            ep = "https://" + ep;
        }

        // 去掉末尾斜杠
        while (ep.endsWith("/")) {
            ep = ep.substring(0, ep.length() - 1);
        }

        // 已经包含完整路径
        if (ep.contains("/chat/completions")) {
            return ep;
        }

        // 以 /v1 结尾 → 追加 /chat/completions
        if (ep.endsWith("/v1")) {
            return ep + "/chat/completions";
        }

        // 其他情况 → 追加标准路径
        return ep + "/v1/chat/completions";
    }

    /**
     * 从 chat completions 端点推导 models 列表端点（不消耗 token）。
     * <p>
     * 例如：{@code https://host/v1/chat/completions} → {@code https://host/v1/models}
     * </p>
     */
    private static String deriveModelsUrl(String chatEndpoint) {
        if (chatEndpoint.contains("/chat/completions")) {
            return chatEndpoint.replace("/chat/completions", "/models");
        }
        // 回退：去掉最后一段路径，拼接 /models
        int lastSlash = chatEndpoint.lastIndexOf('/');
        if (lastSlash > "https://".length()) {
            return chatEndpoint.substring(0, lastSlash) + "/models";
        }
        return chatEndpoint + "/models";
    }

    @Override
    public String getName() {
        return "OpenAI Compatible (" + model + ")";
    }

    @Override
    public long[] getTokenUsage() {
        return new long[]{promptTokens.get(), completionTokens.get(), totalTokens.get()};
    }

    // ========== 静态共享 HttpClient ==========

    /**
     * 获取共享的 HttpClient 实例（懒初始化，线程安全）。
     */
    static HttpClient getSharedHttpClient() {
        if (sharedHttpClient == null) {
            synchronized (HTTP_CLIENT_LOCK) {
                if (sharedHttpClient == null) {
                    sharedHttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
                }
            }
        }
        return sharedHttpClient;
    }

    /**
     * 关闭共享 HttpClient（应用退出时调用）。
     */
    public static void closeSharedClient() {
        synchronized (HTTP_CLIENT_LOCK) {
            sharedHttpClient = null;
        }
    }

    // ========== 辅助 ==========

    private static long getJsonLong(JsonObject obj, String key) {
        if (obj.has(key) && !obj.get(key).isJsonNull()) {
            return obj.get(key).getAsLong();
        }
        return 0;
    }

    private static void sleep(long millis) {
        try {
            TimeUnit.MILLISECONDS.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    // systemPrompt 由 PromptBuilder 负责构建，Provider 不再内置兜底提示词

    /**
     * 校验智能体回复格式，格式异常时返回降级提示。
     *
     * <p>
     * 期望格式包含"状态""风险""建议"三个关键词（不区分大小写）。
     * 若 AI 返回不符合三行格式的内容，自动降级为通用安全提示，避免 UI 显示乱码或空白。
     * </p>
     *
     * @param advice
     *            原始回复文本
     * @return 校验通过的回复，或降级后的安全提示
     */
    public String validateAdvice(String advice) {
        if (advice == null || advice.isBlank()) {
            logger.warn("智能体返回空内容，使用降级提示");
            return "状态：注意\n风险：未获取到有效建议\n建议：请保持注意力集中";
        }

        String trimmed = advice.trim();

        // 检查是否包含预期的格式关键词（至少包含"状态"或"建议"之一）
        boolean hasState = trimmed.contains("状态");
        boolean hasAdvice = trimmed.contains("建议");

        if (!hasState && !hasAdvice) {
            logger.warn("智能体回复格式异常（缺少状态/建议关键词），使用降级提示: {}",
                    trimmed.length() > 80 ? trimmed.substring(0, 80) + "..." : trimmed);
            return "状态：注意\n风险：智能体回复格式异常\n建议：请注意休息，适时停车休息";
        }

        // 长度保护：超过 200 字截断（防止 AI 输出过长内容）
        if (trimmed.length() > 200) {
            logger.warn("智能体回复过长（{}字），截断为200字", trimmed.length());
            trimmed = trimmed.substring(0, 200);
        }

        return trimmed;
    }

    /**
     * 不可重试的异常（4xx 客户端错误）。
     */
    private static class NonRetryableException extends Exception {
        final int statusCode;

        NonRetryableException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }
    }
}
