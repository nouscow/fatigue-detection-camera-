package com.fatigue.service;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * OpenAI 兼容 API 提供者
 *
 * <p>
 * 支持 OpenAI / 通义千问 / 文心一言等兼容 OpenAI 接口风格的 API。
 * </p>
 * <p>
 * 请求格式遵循 OpenAI Chat Completions API 规范。
 * </p>
 */
public class OpenAiCompatibleProvider implements AgentProvider {

    private static final Logger logger = LoggerFactory.getLogger(OpenAiCompatibleProvider.class);

    private final String endpoint;
    private final String apiKey;
    private final String model;
    private final HttpClient httpClient;
    private final Gson gson;

    /** 请求超时时间（秒） */
    private static final int TIMEOUT_SECONDS = 30;
    /** 最大重试次数 */
    private static final int MAX_RETRIES = 2;

    public OpenAiCompatibleProvider(String endpoint, String apiKey, String model) {
        this.endpoint = endpoint != null ? endpoint : "https://api.openai.com/v1/chat/completions";
        this.apiKey = apiKey;
        this.model = model != null ? model : "gpt-3.5-turbo";
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.gson = new Gson();
    }

    @Override
    public String getAdvice(String context) throws AgentException {
        if (apiKey == null || apiKey.isEmpty()) {
            throw new AgentException("API Key 未配置");
        }

        // 使用 AgentClient 定义的系统提示词
        String systemPrompt = "你是「疲劳驾驶预警系统」的车载 AI 安全助手。\n" + "根据驾驶员实时 EAR（眼睑开合度）数据和疲劳指数，给出简短、可操作的安全建议。\n"
                + "输出严格三行格式：状态/风险/建议，总字数不超过60字。禁止Markdown和emoji。";

        // 构建请求体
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

        String requestJson = gson.toJson(requestBody);

        // 带重试的请求
        Exception lastException = null;
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            try {
                return sendRequest(requestJson);
            } catch (Exception e) {
                lastException = e;
                if (attempt < MAX_RETRIES) {
                    try {
                        TimeUnit.SECONDS.sleep(1);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        throw new AgentException(
                "请求失败（重试 " + MAX_RETRIES + " 次后）: " + (lastException != null ? lastException.getMessage() : "未知错误"));
    }

    private String sendRequest(String requestJson) throws Exception {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(endpoint))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(requestJson)).timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            String body = response.body();
            String detail = body != null && body.length() > 200 ? body.substring(0, 200) : body;
            throw new RuntimeException(
                    "API 错误: HTTP " + response.statusCode() + (detail != null ? " - " + detail : ""));
        }

        // 解析响应
        JsonObject responseJson = gson.fromJson(response.body(), JsonObject.class);
        JsonArray choices = responseJson.getAsJsonArray("choices");
        if (choices == null || choices.size() == 0) {
            throw new RuntimeException("API 返回空结果");
        }

        JsonObject firstChoice = choices.get(0).getAsJsonObject();
        JsonObject message = firstChoice.getAsJsonObject("message");
        if (message == null) {
            throw new RuntimeException("API 返回格式错误");
        }

        com.google.gson.JsonElement contentElement = message.get("content");
        if (contentElement == null || contentElement.isJsonNull()) {
            throw new RuntimeException("API 返回 content 为空");
        }
        return contentElement.getAsString();
    }

    @Override
    public boolean testConnection() {
        try {
            // 发送简单测试请求
            getAdvice("测试连接");
            return true;
        } catch (Exception e) {
            logger.error("API 连接测试失败: endpoint={}, model={}, 错误: {}", endpoint, model, e.getMessage(), e);
            return false;
        }
    }

    @Override
    public String getName() {
        return "OpenAI Compatible (" + model + ")";
    }
}
