package com.fatigue.service;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.Socket;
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
 * <li>轻量级连接测试（不消耗 token）</li>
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
        this.endpoint = endpoint != null ? endpoint : "https://api.openai.com/v1/chat/completions";
        this.apiKey = apiKey;
        this.model = model != null ? model : "gpt-3.5-turbo";
        this.systemPrompt = systemPrompt != null ? systemPrompt : buildDefaultSystemPrompt();
        this.maxRetries = DEFAULT_MAX_RETRIES;
    }

    /**
     * 向后兼容构造器（无系统提示词参数，使用内置默认）。
     */
    public OpenAiCompatibleProvider(String endpoint, String apiKey, String model) {
        this(endpoint, apiKey, model, null);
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

                return parseResponse(responseBody);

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
        requestBody.addProperty("max_tokens", 150);
        requestBody.addProperty("temperature", 0.5);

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
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            int port = uri.getPort();
            if (port == -1) {
                port = "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
            }

            // 轻量级 TCP 连接测试，不消耗 API token
            try (Socket socket = new Socket()) {
                socket.connect(new java.net.InetSocketAddress(host, port), CONNECT_TEST_TIMEOUT_MS);
            }
            logger.debug("testConnection: TCP 连接成功 {}:{}", host, port);
            return true;

        } catch (IOException e) {
            logger.debug("testConnection: 连接失败: {}", e.getMessage());
            return false;
        }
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

    private static String buildDefaultSystemPrompt() {
        return "你是「疲劳驾驶预警系统」的车载 AI 安全助手。\n"
                + "根据驾驶员实时 EAR（眼睑开合度）数据和疲劳指数，给出简短、可操作的安全建议。\n"
                + "输出严格三行格式：状态/风险/建议，总字数不超过60字。禁止Markdown和emoji。";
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
