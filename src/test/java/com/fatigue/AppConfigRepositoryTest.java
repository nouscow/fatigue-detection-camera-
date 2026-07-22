package com.fatigue;

import com.fatigue.db.AppConfigRepository;
import com.fatigue.db.DatabaseManager;
import org.junit.jupiter.api.*;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AppConfigRepository 集成测试 — 使用 H2 内存数据库验证配置 CRUD、加密、脱敏。
 */
@DisplayName("AppConfigRepository 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AppConfigRepositoryTest {

    private static DatabaseManager dbManager;
    private static AppConfigRepository repo;

    @BeforeAll
    static void setUpDb() throws Exception {
        dbManager = TestDbHelper.createTestDatabaseManager();
        repo = new AppConfigRepository(dbManager);
    }

    @AfterAll
    static void tearDown() {
        TestDbHelper.shutdown(dbManager);
    }

    // ========== 基本 CRUD ==========

    @Nested
    @DisplayName("配置 CRUD")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class ConfigCrud {

        @Test
        @Order(1)
        @DisplayName("save + load 明文配置")
        void saveAndLoadPlain() {
            repo.save("test.plainKey", "hello", false);
            String value = repo.load("test.plainKey", "default");
            assertEquals("hello", value);
        }

        @Test
        @Order(2)
        @DisplayName("save + load 加密配置 — 读取时自动解密")
        void saveAndLoadEncrypted() {
            repo.save("test.secretKey", "my-api-key-12345", true);
            String value = repo.load("test.secretKey", "default");
            assertEquals("my-api-key-12345", value);
        }

        @Test
        @Order(3)
        @DisplayName("load 不存在的 key 返回默认值")
        void loadNonExistent() {
            assertEquals("fallback", repo.load("nonexistent.key", "fallback"));
        }

        @Test
        @Order(4)
        @DisplayName("save 覆盖已有配置（MERGE 语义）")
        void saveOverwrite() {
            repo.save("test.overwrite", "v1", false);
            assertEquals("v1", repo.load("test.overwrite", ""));

            repo.save("test.overwrite", "v2", false);
            assertEquals("v2", repo.load("test.overwrite", ""));
        }

        @Test
        @Order(5)
        @DisplayName("delete 删除配置项")
        void deleteConfig() {
            repo.save("test.deleteme", "bye", false);
            assertEquals("bye", repo.load("test.deleteme", ""));

            repo.delete("test.deleteme");
            assertEquals("default", repo.load("test.deleteme", "default"));
        }

        @Test
        @Order(6)
        @DisplayName("加密存储空字符串不报错")
        void encryptEmpty() {
            repo.save("test.empty", "", true);
            String value = repo.load("test.empty", "fallback");
            assertEquals("", value);
        }

        @Test
        @Order(7)
        @DisplayName("加密存储 null 值不报错")
        void encryptNull() {
            repo.save("test.null", null, true);
            // null → encrypt 返回 ""
            String value = repo.load("test.null", "fallback");
            assertEquals("", value);
        }
    }

    // ========== Agent 配置 ==========

    @Nested
    @DisplayName("Agent 配置")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class AgentConfig {

        @Test
        @Order(1)
        @DisplayName("saveAgentConfig 批量保存 endpoint/apiKey/model")
        void saveAgentConfig() {
            repo.saveAgentConfig("https://api.example.com", "sk-verylongapikey1234", "gpt-4");

            assertEquals("https://api.example.com", repo.load("agent.endpoint", ""));
            assertEquals("sk-verylongapikey1234", repo.load("agent.apiKey", ""));
            assertEquals("gpt-4", repo.load("agent.model", ""));
        }

        @Test
        @Order(2)
        @DisplayName("loadAgentConfig 加载所有 agent.* 配置（去掉前缀）")
        void loadAgentConfig() {
            Map<String, String> agentConfig = repo.loadAgentConfig();
            assertTrue(agentConfig.containsKey("endpoint"));
            assertTrue(agentConfig.containsKey("apiKey"));
            assertTrue(agentConfig.containsKey("model"));
            assertEquals("https://api.example.com", agentConfig.get("endpoint"));
            assertEquals("sk-verylongapikey1234", agentConfig.get("apiKey"));
            assertEquals("gpt-4", agentConfig.get("model"));
        }

        @Test
        @Order(3)
        @DisplayName("loadAgentConfig 不包含非 agent.* 的配置")
        void loadAgentConfigFiltersPrefix() {
            repo.save("other.key", "value", false);
            Map<String, String> agentConfig = repo.loadAgentConfig();
            assertFalse(agentConfig.containsKey("other.key"));
            assertFalse(agentConfig.containsKey("key")); // 不含 "other." 前缀的也不应出现
        }
    }

    // ========== maskApiKey 静态方法 ==========

    @Nested
    @DisplayName("maskApiKey 脱敏")
    class MaskApiKey {

        @Test
        @DisplayName("正常长度 key：显示前 3 位和后 4 位")
        void normalMask() {
            assertEquals("sk-****1234", AppConfigRepository.maskApiKey("sk-verylongapikey1234"));
        }

        @Test
        @DisplayName("短 key（≤7 字符）：全部掩码")
        void shortKey() {
            assertEquals("***", AppConfigRepository.maskApiKey("short"));
        }

        @Test
        @DisplayName("null 输入：返回 ***")
        void nullKey() {
            assertEquals("***", AppConfigRepository.maskApiKey(null));
        }

        @Test
        @DisplayName("空字符串：返回 ***")
        void emptyKey() {
            assertEquals("***", AppConfigRepository.maskApiKey(""));
        }

        @Test
        @DisplayName("恰好 8 字符：显示前 3 + **** + 后 4")
        void exactEightChars() {
            assertEquals("123****5678", AppConfigRepository.maskApiKey("12345678"));
        }
    }

    // ========== 加密/解密往返一致性 ==========

    @Nested
    @DisplayName("加密往返一致性")
    class EncryptionRoundTrip {

        @Test
        @DisplayName("中文内容加密后能正确解密")
        void chineseContent() {
            repo.save("test.chinese", "你好世界", true);
            assertEquals("你好世界", repo.load("test.chinese", ""));
        }

        @Test
        @DisplayName("特殊字符加密后能正确解密")
        void specialChars() {
            String special = "sk-!@#$%^&*()_+-=[]{}|;':\",./<>?`~";
            repo.save("test.special", special, true);
            assertEquals(special, repo.load("test.special", ""));
        }

        @Test
        @DisplayName("长文本加密后能正确解密")
        void longText() {
            String longText = "A".repeat(1000);
            repo.save("test.long", longText, true);
            assertEquals(longText, repo.load("test.long", ""));
        }
    }
}
