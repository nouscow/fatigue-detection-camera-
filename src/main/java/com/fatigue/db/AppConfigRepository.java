package com.fatigue.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 应用配置数据访问层 — 从数据库读写配置项（敏感信息加密存储）。
 *
 * <p>
 * 使用 {@code app_config} 表以键值对形式存储配置。 敏感字段（如 API Key）存储时做 XOR 伪加密 + Base64 编码，
 * 读取时解密还原。
 * </p>
 *
 * <p>
 * 安全要求：
 * <ul>
 * <li>API Key 不得明文写入日志或控制台</li>
 * <li>日志中显示 API Key 时使用掩码（如 {@code sk-****abcd}）</li>
 * <li>数据库未初始化时静默降级，不抛异常</li>
 * </ul>
 * </p>
 *
 * <p>
 * 【樊】此类供 AgentClient 使用，替代 secrets.properties 方案。
 * </p>
 */
public class AppConfigRepository {

    private static final Logger logger = LoggerFactory.getLogger(AppConfigRepository.class);

    /** XOR 伪加密密钥（简单混淆，防止数据库明文暴露） */
    private static final byte[] CRYPTO_KEY = "FatigueDetection2026".getBytes();

    private final DatabaseManager dbManager;

    public AppConfigRepository(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    /**
     * 保存配置项。
     *
     * @param key
     *            配置键（如 "agent.apiKey"）
     * @param value
     *            配置值
     * @param sensitive
     *            是否为敏感字段（true 时加密存储）
     */
    public void save(String key, String value, boolean sensitive) {
        if (!dbManager.isInitialized()) {
            logger.info("数据库未初始化，跳过保存: {}", key);
            return;
        }

        String sql = "MERGE INTO app_config (config_key, config_value, encrypted, updated_at) "
                + "KEY (config_key) VALUES (?, ?, ?, CURRENT_TIMESTAMP)";

        String storedValue = sensitive ? encrypt(value) : value;

        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            ps.setString(2, storedValue);
            ps.setBoolean(3, sensitive);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.error("保存配置失败 ({})", key, e);
        }
    }

    /**
     * 读取配置项。
     *
     * @param key
     *            配置键
     * @param defaultValue
     *            默认值（键不存在或数据库不可用时返回）
     * @return 配置值（敏感字段自动解密）
     */
    public String load(String key, String defaultValue) {
        if (!dbManager.isInitialized()) {
            return defaultValue;
        }

        String sql = "SELECT config_value, encrypted FROM app_config WHERE config_key = ?";

        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String value = rs.getString("config_value");
                    boolean encrypted = rs.getBoolean("encrypted");
                    return encrypted ? decrypt(value) : value;
                }
            }
        } catch (SQLException e) {
            logger.error("读取配置失败 ({})", key, e);
        }
        return defaultValue;
    }

    /**
     * 删除配置项。
     */
    public void delete(String key) {
        if (!dbManager.isInitialized())
            return;

        String sql = "DELETE FROM app_config WHERE config_key = ?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.error("删除配置失败 ({})", key, e);
        }
    }

    /**
     * 加载所有 agent 相关配置（agent.* 前缀）。
     *
     * @return 配置映射（key 不含 "agent." 前缀），值已解密
     */
    public Map<String, String> loadAgentConfig() {
        Map<String, String> result = new LinkedHashMap<>();
        if (!dbManager.isInitialized())
            return result;

        String sql = "SELECT config_key, config_value, encrypted FROM app_config WHERE config_key LIKE 'agent.%'";
        try (Connection conn = dbManager.getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                String fullKey = rs.getString("config_key");
                String value = rs.getString("config_value");
                boolean encrypted = rs.getBoolean("encrypted");
                // 去掉 "agent." 前缀
                String shortKey = fullKey.substring("agent.".length());
                result.put(shortKey, encrypted ? decrypt(value) : value);
            }
        } catch (SQLException e) {
            logger.error("加载 agent 配置失败", e);
        }
        return result;
    }

    /**
     * 保存 agent 配置（批量写入）。
     *
     * @param endpoint
     *            API Endpoint
     * @param apiKey
     *            API Key（加密存储）
     * @param model
     *            模型名称
     */
    public void saveAgentConfig(String endpoint, String apiKey, String model) {
        save("agent.endpoint", endpoint, false);
        save("agent.apiKey", apiKey, true); // 敏感字段加密
        save("agent.model", model, false);
    }

    /**
     * 将 API Key 脱敏为掩码形式（仅显示前 3 位和后 4 位）。 用于日志和 UI 显示，防止敏感信息泄露。
     *
     * @param apiKey
     *            原始 API Key
     * @return 掩码后的字符串，如 "sk-****abcd"；null 或空返回 "***"
     */
    public static String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.isEmpty()) {
            return "***";
        }
        if (apiKey.length() <= 7) {
            return "***";
        }
        return apiKey.substring(0, 3) + "****" + apiKey.substring(apiKey.length() - 4);
    }

    // ========== XOR 伪加密（简单混淆，防止数据库明文暴露） ==========

    /**
     * XOR 加密 + Base64 编码。
     */
    private static String encrypt(String plainText) {
        if (plainText == null || plainText.isEmpty())
            return "";
        byte[] data = plainText.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] encrypted = new byte[data.length];
        for (int i = 0; i < data.length; i++) {
            encrypted[i] = (byte) (data[i] ^ CRYPTO_KEY[i % CRYPTO_KEY.length]);
        }
        return java.util.Base64.getEncoder().encodeToString(encrypted);
    }

    /**
     * Base64 解码 + XOR 解密。
     */
    private static String decrypt(String cipherText) {
        if (cipherText == null || cipherText.isEmpty())
            return "";
        try {
            byte[] data = java.util.Base64.getDecoder().decode(cipherText);
            byte[] decrypted = new byte[data.length];
            for (int i = 0; i < data.length; i++) {
                decrypted[i] = (byte) (data[i] ^ CRYPTO_KEY[i % CRYPTO_KEY.length]);
            }
            return new String(decrypted, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            logger.error("解密失败", e);
            return "";
        }
    }
}
