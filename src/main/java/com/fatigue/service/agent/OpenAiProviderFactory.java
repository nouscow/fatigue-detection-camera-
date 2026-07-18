package com.fatigue.service.agent;

import com.fatigue.service.AgentProvider;
import com.fatigue.service.OpenAiCompatibleProvider;

/**
 * OpenAI 兼容 API 的提供者工厂。
 *
 * <p>支持 OpenAI / 通义千问 / 文心一言等兼容 OpenAI Chat Completions API 的服务。</p>
 */
public class OpenAiProviderFactory implements AgentProviderFactory {

    @Override
    public boolean supports(String endpoint, String model) {
        if (endpoint == null) return false;
        String lower = endpoint.toLowerCase();
        return lower.contains("openai.com")
                || lower.contains("tongyi")
                || lower.contains("dashscope")
                || lower.contains("baidu")
                || lower.contains("wenxin")
                || lower.contains("chat/completions")
                || !lower.startsWith("http"); // 默认兜底
    }

    @Override
    public AgentProvider create(String endpoint, String apiKey, String model) {
        return new OpenAiCompatibleProvider(endpoint, apiKey, model);
    }

    @Override
    public String getName() {
        return "OpenAI-Compatible";
    }
}
