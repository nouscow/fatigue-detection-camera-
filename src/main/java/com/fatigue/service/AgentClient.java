package com.fatigue.service;

import com.fatigue.config.AppConfig;
import com.fatigue.db.AppConfigRepository;
import com.fatigue.util.NetworkUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * 云端智能体客户端 — 门面类
 *
 * <p>管理与云端智能体的交互，提供异步调用接口。</p>
 *
 * <h3>配置读取优先级（三优先级降级）</h3>
 * <ol>
 *   <li><b>数据库 app_config 表</b>（加密存储，用户在设置面板写入）</li>
 *   <li><b>secrets.properties</b>（本地文件，开发者手动维护）</li>
 *   <li><b>config.json agent 段</b>（明文，仅用于 endpoint/model）</li>
 * </ol>
 * <p>任何一级命中即停；全部为空则禁用智能体。</p>
 *
 * <h3>可用性规则</h3>
 * <ul>
 *   <li>网络不可用 → 直接禁用（云智能体必须联网）</li>
 *   <li>数据库不可用 → 自动降级到 secrets.properties，不阻塞</li>
 *   <li>API Key 为空 → 禁用，日志提示配置方法</li>
 * </ul>
 *
 * <p>【樊】支持优雅降级：调用失败时不影响本地预警功能。</p>
 */
public class AgentClient {

    private final AppConfigRepository appConfigRepo;
    private AgentProvider provider;
    private ExecutorService executor;
    private boolean enabled;

    /** 当前配置来源（用于日志追踪） */
    private String configSource = "未初始化";

    /** 回调：收到智能体回复 */
    private Consumer<String> onAdviceReceived;
    /** 回调：请求失败 */
    private Consumer<String> onError;

    public AgentClient(AppConfigRepository appConfigRepo) {
        this.appConfigRepo = appConfigRepo;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "AgentClient-Thread");
            t.setDaemon(true);
            return t;
        });
        this.enabled = false;
    }

    /**
     * 初始化客户端。
     *
     * <p>初始化流程（按优先级逐级降级）：
     * <ol>
     *   <li>检测网络连通性 — 离线时直接禁用，不读取任何配置</li>
     *   <li>尝试从数据库加载配置（AppConfigRepository）</li>
     *   <li>数据库无结果/不可用 → 从 secrets.properties 读取</li>
     *   <li>secrets.properties 无结果 → 从 config.json agent 段读取</li>
     *   <li>三级全部为空 → 禁用，日志提示配置方法</li>
     * </ol>
     * </p>
     */
    public void initialize() {
        AppConfig cfg = AppConfig.getInstance();

        // 0. 配置文件中 agent 未启用 → 跳过（开关在 config.json）
        if (!cfg.isAgentEnabled()) {
            this.enabled = false;
            this.provider = null;
            this.configSource = "未启用";
            System.out.println("[AgentClient] 云端智能体未启用（config.json → agent.enabled=false）");
            return;
        }

        // 1. 网络不可用 → 禁用（云智能体必须联网）
        if (!NetworkUtils.isNetworkAvailable()) {
            this.enabled = false;
            this.provider = null;
            this.configSource = "离线";
            System.out.println("[AgentClient] 网络不可用，云端智能体已禁用");
            return;
        }

        // 2. 三优先级 fallback：DB → secrets.properties → config.json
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
            System.out.println("[AgentClient] 数据库读取失败，降级到 secrets.properties: " + e.getMessage());
        }

        // 优先级 2：secrets.properties
        if (apiKey == null || apiKey.isEmpty()) {
            String secretKey = cfg.getAgentApiKey();  // 内部优先读 secrets.properties
            if (secretKey != null && !secretKey.isEmpty()) {
                endpoint = cfg.getAgentEndpoint();
                apiKey = secretKey;
                model = cfg.getAgentModel();
                source = "secrets.properties";
            }
        }

        // 优先级 3：config.json agent.apiKey（明文，兜底）
        if (apiKey == null || apiKey.isEmpty()) {
            String configKey = cfg.getAgentApiKey();
            if (configKey != null && !configKey.isEmpty()) {
                endpoint = cfg.getAgentEndpoint();
                apiKey = configKey;
                model = cfg.getAgentModel();
                source = "config.json";
            }
        }

        // 3. API Key 三级全空 → 禁用
        if (apiKey == null || apiKey.isEmpty()) {
            this.enabled = false;
            this.provider = null;
            this.configSource = "未配置";
            System.out.println("[AgentClient] API Key 未配置（DB/secrets/config.json 均为空），云端智能体已禁用");
            System.out.println("[AgentClient] 配置方法: 启动后打开「设置 → 云端智能体」填入 API Key");
            return;
        }

        // 4. 初始化提供者
        this.enabled = true;
        this.configSource = source;
        this.provider = new OpenAiCompatibleProvider(endpoint, apiKey, model);
        System.out.println("[AgentClient] 已初始化: " + provider.getName()
                + " (来源: " + source
                + ", Key: " + AppConfigRepository.maskApiKey(apiKey) + ")");
    }

    /**
     * 重新加载配置（设置面板保存后调用）。
     * 重建 ExecutorService 和 Provider，确保后续异步调用正常。
     */
    public void reload() {
        shutdownProvider();
        // 重建 executor（旧的已关闭，不可复用）
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "AgentClient-Thread");
            t.setDaemon(true);
            return t;
        });
        initialize();
    }

    /**
     * 关闭 Provider（保留 executor 供 reload 重建后使用）。
     */
    private void shutdownProvider() {
        this.enabled = false;
        this.provider = null;
    }

    /**
     * 是否已启用。
     */
    public boolean isEnabled() {
        return enabled && provider != null;
    }

    /**
     * 获取当前配置来源描述。
     */
    public String getConfigSource() {
        return configSource;
    }

    // ========== 提示词 & 上下文构建 ==========

    /**
     * 系统提示词 — 定义 AI 角色、输出格式和约束。
     */
    private static final String SYSTEM_PROMPT =
            "你是「疲劳驾驶预警系统」的车载 AI 安全助手。\n" +
            "\n" +
            "## 职责\n" +
            "根据驾驶员实时 EAR（眼睑开合度）数据和疲劳指数，给出简短、可操作的安全建议。\n" +
            "\n" +
            "## 输出要求（严格遵守）\n" +
            "1. 仅输出以下三行格式，不要额外解释：\n" +
            "   状态：[正常/注意/警告/危险]\n" +
            "   风险：[一句话风险描述]\n" +
            "   建议：[一句话行动建议]\n" +
            "2. 总字数不超过 60 字\n" +
            "3. 语气：专业、冷静、关切\n" +
            "4. 禁止输出：标点符号以外的格式标记、Markdown、emoji\n" +
            "\n" +
            "## 状态判定参考\n" +
            "- EAR > 0.25 且疲劳指数 < 30 → 正常\n" +
            "- EAR 0.20~0.25 或疲劳指数 30~60 → 注意\n" +
            "- EAR 0.15~0.20 或疲劳指数 60~80 → 警告\n" +
            "- EAR < 0.15 或疲劳指数 > 80 → 危险";

    /**
     * 构建上下文摘要（发送给智能体的用户消息）。
     *
     * @param avgEar           当前平均 EAR 值
     * @param fatigueIndex     疲劳指数 (0-100)
     * @param state            疲劳状态 (NORMAL/YELLOW/RED)
     * @param recentEarHistory 最近 N 帧 EAR 历史
     * @param sessionMinutes   本次驾驶时长（分钟），-1 表示未知
     * @return 格式化的上下文文本
     */
    public String buildContext(double avgEar, double fatigueIndex, String state,
                               double[] recentEarHistory, double sessionMinutes) {
        StringBuilder sb = new StringBuilder();

        // 时间信息
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        sb.append("[").append(time).append("] 驾驶员疲劳数据：\n");

        // 核心指标
        sb.append(String.format("EAR=%.3f 疲劳指数=%.0f/100", avgEar, fatigueIndex));

        // 驾驶时长
        if (sessionMinutes >= 0) {
            sb.append(String.format(" 已驾驶%.0f分钟", sessionMinutes));
        }
        sb.append("\n");

        // 状态映射（内部英文 → 中文）
        String stateZh;
        switch (state) {
            case "RED":     stateZh = "危险"; break;
            case "YELLOW":  stateZh = "注意"; break;
            default:        stateZh = "正常"; break;
        }
        sb.append("当前状态: ").append(stateZh).append("\n");

        // EAR 趋势（简洁箭头）
        if (recentEarHistory != null && recentEarHistory.length > 1) {
            sb.append("EAR趋势: ");
            int showCount = Math.min(6, recentEarHistory.length);
            int step = Math.max(1, recentEarHistory.length / showCount);
            for (int i = 0; i < recentEarHistory.length; i += step) {
                sb.append(String.format("%.3f", recentEarHistory[i]));
                if (i + step < recentEarHistory.length) {
                    sb.append("→");
                }
            }
            // 确保最后一帧显示
            if ((recentEarHistory.length - 1) % step != 0) {
                sb.append("→").append(String.format("%.3f", recentEarHistory[recentEarHistory.length - 1]));
            }
            sb.append("\n");
        }

        return sb.toString();
    }

    /**
     * 构建上下文摘要（简化版，兼容旧调用）。
     */
    public String buildContext(double avgEar, double fatigueIndex, String state, double[] recentEarHistory) {
        return buildContext(avgEar, fatigueIndex, state, recentEarHistory, -1);
    }

    /**
     * 获取系统提示词（供外部调试/测试使用）。
     */
    public String getSystemPrompt() {
        return SYSTEM_PROMPT;
    }

    // ========== 异步调用 ==========

    /**
     * 异步获取建议。
     *
     * @param context 上下文信息（由 buildContext 生成）
     */
    public void getAdviceAsync(String context) {
        if (!isEnabled()) {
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
                System.out.println("[AgentClient] 收到建议");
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
