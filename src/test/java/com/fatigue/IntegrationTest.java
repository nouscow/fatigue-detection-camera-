package com.fatigue;

import com.fatigue.db.AppConfigRepository;
import com.fatigue.db.DatabaseManager;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.db.entity.Record;
import com.fatigue.db.entity.Session;
import com.fatigue.model.FatigueState;
import org.junit.jupiter.api.*;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 端到端集成测试 — 模拟完整的监测流程： 创建人员 → 开始会话 → 缓冲记录 → flush → 结束会话 → 查询统计 → Agent 配置
 */
@DisplayName("端到端集成测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IntegrationTest {

    private static DatabaseManager dbManager;
    private static FaceDataRepository faceRepo;
    private static AppConfigRepository configRepo;

    @BeforeAll
    static void setUp() throws Exception {
        dbManager = TestDbHelper.createTestDatabaseManager();
        faceRepo = new FaceDataRepository(dbManager);
        configRepo = new AppConfigRepository(dbManager);
    }

    @AfterAll
    static void tearDown() {
        faceRepo.shutdown();
        TestDbHelper.shutdown(dbManager);
    }

    // ========== 完整监测流程 ==========

    @Nested
    @DisplayName("完整监测流程")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class FullMonitoringFlow {

        private static long personId;
        private static long sessionId;

        @Test
        @Order(1)
        @DisplayName("步骤1：注册人员")
        void registerPerson() {
            Person person = new Person("集成测试用户", "INT001", "质量部");
            personId = faceRepo.insertPerson(person);
            assertTrue(personId > 0);

            Person found = faceRepo.getPersonById(personId);
            assertNotNull(found);
            assertEquals("集成测试用户", found.getName());
        }

        @Test
        @Order(2)
        @DisplayName("步骤2：开始监测会话")
        void startSession() {
            Session session = new Session();
            session.setPersonId(personId);
            sessionId = faceRepo.insertSession(session);
            assertTrue(sessionId > 0);
        }

        @Test
        @Order(3)
        @DisplayName("步骤3：模拟 100 帧检测数据（缓冲写入）")
        void bufferDetectionRecords() {
            for (int i = 0; i < 100; i++) {
                double ear = 0.25 + Math.sin(i * 0.1) * 0.05;
                double fatigue = Math.min(100.0, i * 0.5);
                FatigueState state = FatigueState.fromIndex(fatigue, 30.0, 60.0);

                Record r = new Record(sessionId, 1, ear, true, fatigue, state.name(), "HIGH", 0.95);
                faceRepo.bufferRecord(r);
            }

            assertEquals(100, faceRepo.getBufferedCount());
            assertEquals(0, faceRepo.getRecordCount(sessionId)); // 还没 flush
        }

        @Test
        @Order(4)
        @DisplayName("步骤4：flush 缓冲数据到数据库")
        void flushToDatabase() {
            int flushed = faceRepo.flushRecords();
            assertEquals(100, flushed);
            assertEquals(0, faceRepo.getBufferedCount());
            assertEquals(100, faceRepo.getRecordCount(sessionId));
        }

        @Test
        @Order(5)
        @DisplayName("步骤5：结束会话并更新统计")
        void endSessionWithStats() {
            Session session = faceRepo.getSessionById(sessionId);
            assertNotNull(session);

            session.setAvgFatigueIndex(25.0);
            session.setMaxFatigueIndex(55.0);
            session.setTotalBlinkCount(20);
            session.setDurationSeconds(120L);
            session.setRedDurationSeconds(5L);
            session.setYellowDurationSeconds(30L);
            session.setNormalDurationSeconds(85L);
            session.setTotalFaceDetections(100L);
            session.setNoFaceFrameCount(0L);

            assertTrue(faceRepo.endSession(session));

            // 验证持久化
            Session updated = faceRepo.getSessionById(sessionId);
            assertEquals(25.0, updated.getAvgFatigueIndex());
            assertEquals(55.0, updated.getMaxFatigueIndex());
            assertEquals(20, updated.getTotalBlinkCount());
            assertEquals(120L, updated.getDurationSeconds());
        }

        @Test
        @Order(6)
        @DisplayName("步骤6：查询会话记录验证数据完整性")
        void verifyRecordIntegrity() {
            List<Record> records = faceRepo.getRecordsBySession(sessionId);
            assertEquals(100, records.size());

            // 验证第一条记录
            Record first = records.get(0);
            assertEquals(sessionId, first.getSessionId());
            assertEquals(1, first.getFaceCount());
            assertTrue(first.getEarValid());
            assertEquals("HIGH", first.getQuality());

            // 验证疲劳指数递增
            for (int i = 1; i < records.size(); i++) {
                assertTrue(records.get(i).getFatigueIndex() >= records.get(i - 1).getFatigueIndex(), "疲劳指数应单调递增");
            }
        }

        @Test
        @Order(7)
        @DisplayName("步骤7：按人员查询会话历史")
        void querySessionHistory() {
            List<Session> sessions = faceRepo.getSessionsByPerson(personId);
            assertTrue(sessions.size() >= 1);

            Session latest = sessions.get(0);
            assertEquals(sessionId, latest.getId());
            assertEquals(120L, latest.getDurationSeconds());
        }
    }

    // ========== 多人多会话场景 ==========

    @Nested
    @DisplayName("多人多会话场景")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class MultiPersonScenario {

        @Test
        @Order(1)
        @DisplayName("多个人员各自有独立会话")
        void independentSessions() {
            Person p1 = new Person("人员A", "A001", "A部门");
            Person p2 = new Person("人员B", "B001", "B部门");
            faceRepo.insertPerson(p1);
            faceRepo.insertPerson(p2);

            Session s1 = new Session();
            s1.setPersonId(p1.getId());
            s1.setFinalState("NORMAL");
            faceRepo.insertSession(s1);

            Session s2 = new Session();
            s2.setPersonId(p2.getId());
            s2.setFinalState("RED");
            faceRepo.insertSession(s2);

            Session s3 = new Session();
            s3.setPersonId(p1.getId());
            s3.setFinalState("YELLOW");
            faceRepo.insertSession(s3);

            // 人员A有2个会话
            List<Session> p1Sessions = faceRepo.getSessionsByPerson(p1.getId());
            assertEquals(2, p1Sessions.size());

            // 人员B有1个会话
            List<Session> p2Sessions = faceRepo.getSessionsByPerson(p2.getId());
            assertEquals(1, p2Sessions.size());
            assertEquals("RED", p2Sessions.get(0).getFinalState());
        }
    }

    // ========== 配置与数据联动 ==========

    @Nested
    @DisplayName("配置与数据联动")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class ConfigDataIntegration {

        @Test
        @Order(1)
        @DisplayName("保存 Agent 配置后能正确加载")
        void agentConfigRoundTrip() {
            configRepo.saveAgentConfig("https://api.test.com/v1", "sk-test-key-abcdef", "gpt-4-turbo");

            Map<String, String> config = configRepo.loadAgentConfig();
            assertEquals("https://api.test.com/v1", config.get("endpoint"));
            assertEquals("sk-test-key-abcdef", config.get("apiKey"));
            assertEquals("gpt-4-turbo", config.get("model"));
        }

        @Test
        @Order(2)
        @DisplayName("API Key 脱敏与配置存储一致")
        void apiKeyMaskConsistency() {
            String apiKey = "sk-test-key-abcdef";
            configRepo.save("agent.apiKey", apiKey, true);

            String loaded = configRepo.load("agent.apiKey", "");
            assertEquals(apiKey, loaded);

            // 脱敏格式验证
            String masked = AppConfigRepository.maskApiKey(loaded);
            assertEquals("sk-****cdef", masked);
        }

        @Test
        @Order(3)
        @DisplayName("FatigueState.fromIndex 与数据库状态值一致")
        void fatigueStateConsistency() {
            // 验证枚举名称与数据库 CHECK 约束匹配
            assertEquals("NORMAL", FatigueState.fromIndex(10, 30, 60).name());
            assertEquals("YELLOW", FatigueState.fromIndex(40, 30, 60).name());
            assertEquals("RED", FatigueState.fromIndex(70, 30, 60).name());

            // 写入数据库验证不违反 CHECK 约束
            Person p = new Person("状态测试");
            faceRepo.insertPerson(p);

            Session s = new Session();
            s.setPersonId(p.getId());
            s.setFinalState(FatigueState.fromIndex(70, 30, 60).name());
            faceRepo.insertSession(s);

            Session found = faceRepo.getSessionById(s.getId());
            assertEquals("RED", found.getFinalState());
        }
    }

    // ========== DatabaseManager 状态 ==========

    @Nested
    @DisplayName("DatabaseManager 状态")
    class DatabaseManagerState {

        @Test
        @DisplayName("测试环境使用 H2 降级模式")
        void usingH2Fallback() {
            assertTrue(dbManager.isInitialized());
            assertTrue(dbManager.isUsingFallback());
        }

        @Test
        @DisplayName("getConnection 返回有效连接")
        void getConnectionWorks() throws Exception {
            try (var conn = dbManager.getConnection()) {
                assertNotNull(conn);
                assertFalse(conn.isClosed());
            }
        }
    }
}
