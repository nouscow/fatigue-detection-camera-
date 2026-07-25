package com.fatigue.service.agent;

import com.fatigue.service.AgentProvider;
import com.fatigue.service.OpenAiCompatibleProvider;

import java.util.Arrays;
import java.util.List;

/**
 * OpenAI 兼容 API 的提供者工厂。
 *
 * <p>
 * 支持 OpenAI / 通义千问 / 文心一言等兼容 OpenAI Chat Completions API 的服务。
 * </p>
 * <p>
 * 匹配规则：
 * <ul>
 * <li>已知 provider 域名精确匹配（openai.com, dashscope, baidu 等）</li>
 * <li>URL 路径包含 chat/completions（OpenAI 标准路径）</li>
 * <li>endpoint 为 null 时作为默认兜底</li>
 * </ul>
 * </p>
 * <p>
 * 注意：此工厂对未知 endpoint 返回 false，以确保自定义工厂可被匹配到。
 * AgentClient.createProvider() 中有独立的兜底逻辑（当所有工厂都不匹配时使用最后一个工厂）。
 * </p>
 */
public class OpenAiProviderFactory implements AgentProviderFactory {

    /** 已知的 OpenAI 兼容 provider 域名关键词 */
    private static final List<String> KNOWN_DOMAINS = Arrays.asList(
            "openai.com",
            "dashscope.aliyuncs.com",
            "tongyi.aliyun.com",
            "baidu.com",
            "wenxin",
            "deepseek.com",
            "moonshot.cn",
            "zhipuai.cn",
            "glm");

    @Override
    public boolean supports(String endpoint, String model) {
        if (endpoint == null)
            return true; // endpoint 未指定时作为默认
        String lower = endpoint.toLowerCase();

        // 已知域名匹配
        for (String domain : KNOWN_DOMAINS) {
            if (lower.contains(domain)) {
                return true;
            }
        }

        // OpenAI 标准路径匹配
        if (lower.contains("chat/completions")) {
            return true;
        }

        // 未知 endpoint → 不匹配，让自定义工厂有机会处理
        return false;
    }

    @Override
    public AgentProvider create(String endpoint, String apiKey, String model, String systemPrompt) {
        return new OpenAiCompatibleProvider(endpoint, apiKey, model, systemPrompt);
    }

    @Override
    public String getName() {
        return "OpenAI-Compatible";
    }
}
