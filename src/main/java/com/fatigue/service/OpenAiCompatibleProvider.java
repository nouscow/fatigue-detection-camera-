package com.fatigue.service;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * OpenAI 兼容 API 提供者
 *
 * <p>支持 OpenAI / 通义千问 / 文心一言等兼容 OpenAI 接口风格的 API。</p>
 * <p>请求格式遵循 OpenAI Chat Completions API 规范。</p>
 */
public class OpenAiCompatibleProvider implements AgentProvider {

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
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.gson = new Gson();
    }

    @Override
    public String getAdvice(String context) throws AgentException {
        if (apiKey == null || apiKey.isEmpty()) {
            throw new AgentException("API Key 未配置");
        }

        // 构建系统提示词
        String systemPrompt = "你是一个疲劳驾驶安全助手。根据驾驶员的疲劳监测数据，提供简洁、实用的建议。" +
                "回复控制在50字以内，语气关切但专业。";

        // 构建请求体
        JsonObject requestBody = new JsonObject();
        requestBody.addProperty("model", model);
        requestBody.addProperty("max_tokens", 100);
        requestBody.addProperty("temperature", 0.7);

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

        throw new AgentException("请求失败（重试 " + MAX_RETRIES + " 次后）: " +
                (lastException != null ? lastException.getMessage() : "未知错误"));
    }

    private String sendRequest(String requestJson) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new RuntimeException("API 返回错误状态: " + response.statusCode() + " - " + response.body());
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

        return message.get("content").getAsString();
    }

    @Override
    public boolean testConnection() {
        try {
            // 发送简单测试请求
            getAdvice("测试连接");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public String getName() {
        return "OpenAI Compatible (" + model + ")";
    }
}
