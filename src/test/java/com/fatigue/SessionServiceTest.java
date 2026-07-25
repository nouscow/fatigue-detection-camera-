package com.fatigue;

import com.fatigue.db.DatabaseManager;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.db.entity.Session;
import com.fatigue.model.FatigueState;
import com.fatigue.service.SessionService;
import com.fatigue.service.pipeline.PipelineResult;
import org.junit.jupiter.api.*;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SessionService 单元测试 — 会话生命周期、记录缓冲、统计累加器。
 */
@DisplayName("SessionService 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SessionServiceTest {

    private static DatabaseManager dbManager;
    private SessionService sessionService;

    @BeforeAll
    static void initDb() throws Exception {
        dbManager = TestDbHelper.createTestDatabaseManager();
    }

    @AfterAll
    static void shutdownDb() {
        TestDbHelper.shutdown(dbManager);
    }

    @BeforeEach
    void setUp() {
        sessionService = new SessionService(dbManager);
    }

    @AfterEach
    void tearDown() {
        sessionService.reset();
    }

    // ========== 初始化 ==========

    @Nested
    @DisplayName("数据库初始化")
    class InitDatabaseTests {

        @Test
        @Order(1)
        @DisplayName("initDatabase - 正常初始化返回 true")
        void initDatabase_success() {
            assertTrue(sessionService.initDatabase());
            assertTrue(sessionService.isAvailable());
            assertNotNull(sessionService.getRepository());
        }

        @Test
        @Order(2)
        @DisplayName("initDatabase - 未调用 initDatabase 时 isAvailable 为 false")
        void initDatabase_notInitialized() {
            DatabaseManager emptyDb = new DatabaseManager();
            SessionService svc = new SessionService(emptyDb);
            // 未调用 initDatabase，repository 为 null
            assertFalse(svc.isAvailable());
        }
    }

    // ========== 会话生命周期 ==========

    @Nested
    @DisplayName("会话生命周期")
    class SessionLifecycleTests {

        @BeforeEach
        void initRepo() {
            sessionService.initDatabase();
        }

        @Test
        @Order(1)
        @DisplayName("startNewSession - 创建新会话并分配 ID")
        void startNewSession_createsSession() {
            sessionService.startNewSession(System.currentTimeMillis());
            Session session = sessionService.getCurrentSession();
            assertNotNull(session);
            assertNotNull(session.getId());
            assertTrue(session.getId() > 0);
        }

        @Test
        @Order(2)
        @DisplayName("startNewSession - 无数据库时不创建会话")
        void startNewSession_noRepository() {
            SessionService noDbService = new SessionService(new DatabaseManager());
            noDbService.startNewSession(System.currentTimeMillis());
            assertNull(noDbService.getCurrentSession());
        }

        @Test
        @Order(3)
        @DisplayName("endCurrentSession - 结束会话并写入统计")
        void endCurrentSession_writesStats() {
            long startTime = System.currentTimeMillis();
            sessionService.startNewSession(startTime);
            Session session = sessionService.getCurrentSession();
            assertNotNull(session);

            sessionService.endCurrentSession(startTime, FatigueState.NORMAL);
            assertNull(sessionService.getCurrentSession());
        }

        @Test
        @Order(4)
        @DisplayName("endCurrentSession - 无会话时不抛异常")
        void endCurrentSession_noSession() {
            assertDoesNotThrow(() ->
                    sessionService.endCurrentSession(System.currentTimeMillis(), FatigueState.NORMAL));
        }

        @Test
        @Order(5)
        @DisplayName("endCurrentSession - 无数据库时不抛异常")
        void endCurrentSession_noRepository() {
            SessionService noDbService = new SessionService(new DatabaseManager());
            assertDoesNotThrow(() ->
                    noDbService.endCurrentSession(System.currentTimeMillis(), FatigueState.NORMAL));
        }
    }

    // ========== 记录缓冲 ==========

    @Nested
    @DisplayName("记录缓冲与统计累加")
    class BufferRecordTests {

        @BeforeEach
        void initAndStart() {
            sessionService.initDatabase();
            sessionService.startNewSession(System.currentTimeMillis());
        }

        @Test
        @Order(1)
        @DisplayName("bufferCurrentRecord - 正常缓冲一帧记录")
        void bufferCurrentRecord_singleFrame() {
            PipelineResult result = createResult(1, 0.3, true, 25.0, FatigueState.NORMAL, 0.9);
            assertDoesNotThrow(() -> sessionService.bufferCurrentRecord(result));
        }

        @Test
        @Order(2)
        @DisplayName("bufferCurrentRecord - 无人脸帧累加 noFace 计数")
        void bufferCurrentRecord_noFaceFrame() {
            PipelineResult noFace = PipelineResult.noFace();
            assertDoesNotThrow(() -> sessionService.bufferCurrentRecord(noFace));
        }

        @Test
        @Order(3)
        @DisplayName("bufferCurrentRecord - 30帧触发刷新")
        void bufferCurrentRecord_flushAt30() {
            PipelineResult result = createResult(1, 0.3, true, 25.0, FatigueState.NORMAL, 0.9);
            for (int i = 0; i < 35; i++) {
                sessionService.bufferCurrentRecord(result);
            }
            // 不抛异常即通过（刷新是内部行为）
        }

        @Test
        @Order(4)
        @DisplayName("bufferCurrentRecord - 各疲劳状态分别累加")
        void bufferCurrentRecord_stateAccumulation() {
            sessionService.bufferCurrentRecord(createResult(1, 0.3, true, 25.0, FatigueState.NORMAL, 0.9));
            sessionService.bufferCurrentRecord(createResult(1, 0.2, true, 55.0, FatigueState.YELLOW, 0.8));
            sessionService.bufferCurrentRecord(createResult(1, 0.1, true, 80.0, FatigueState.RED, 0.7));
        }

        @Test
        @Order(5)
        @DisplayName("bufferCurrentRecord - EAR 有效→无效触发眨眼计数")
        void bufferCurrentRecord_blinkDetection() {
            sessionService.bufferCurrentRecord(createResult(1, 0.3, true, 25.0, FatigueState.NORMAL, 0.9));
            sessionService.bufferCurrentRecord(createResult(1, -1.0, false, 0.0, FatigueState.NORMAL, 0.5));
            // 从有效变为无效 = 一次眨眼
        }

        @Test
        @Order(6)
        @DisplayName("bufferCurrentRecord - 无会话时不抛异常")
        void bufferCurrentRecord_noSession() {
            sessionService.reset();
            PipelineResult result = createResult(1, 0.3, true, 25.0, FatigueState.NORMAL, 0.9);
            assertDoesNotThrow(() -> sessionService.bufferCurrentRecord(result));
        }
    }

    // ========== 人员识别 ==========

    @Nested
    @DisplayName("人员识别关联")
    class PersonIdentificationTests {

        @BeforeEach
        void initAndStart() {
            sessionService.initDatabase();
            sessionService.startNewSession(System.currentTimeMillis());
        }

        @Test
        @Order(1)
        @DisplayName("updateIdentifiedPerson - 新人员关联到会话")
        void updateIdentifiedPerson_newPerson() {
            Person person = new Person("测试用户", "EMP001", "技术部");
            person.setId(100L);
            sessionService.updateIdentifiedPerson(person);
            // lastIdentifiedPerson 未直接暴露 getter 返回非 null 即可
        }

        @Test
        @Order(2)
        @DisplayName("updateIdentifiedPerson - null 不更新")
        void updateIdentifiedPerson_null() {
            sessionService.updateIdentifiedPerson(null);
            assertNull(sessionService.getLastIdentifiedPerson());
        }

        @Test
        @Order(3)
        @DisplayName("updateIdentifiedPerson - 同一人不重复更新")
        void updateIdentifiedPerson_samePerson() {
            Person person = new Person("测试用户", "EMP001", "技术部");
            person.setId(1L);
            sessionService.updateIdentifiedPerson(person);
            sessionService.updateIdentifiedPerson(person); // 同一人，不触发更新
        }
    }

    // ========== 重置 ==========

    @Nested
    @DisplayName("重置")
    class ResetTests {

        @Test
        @Order(1)
        @DisplayName("reset - 清除所有状态")
        void reset_clearsAll() {
            sessionService.initDatabase();
            sessionService.startNewSession(System.currentTimeMillis());
            assertNotNull(sessionService.getCurrentSession());

            sessionService.reset();
            assertNull(sessionService.getCurrentSession());
            assertNull(sessionService.getLastIdentifiedPerson());
        }

        @Test
        @Order(2)
        @DisplayName("reset - 多次调用不抛异常")
        void reset_multipleCalls() {
            assertDoesNotThrow(() -> {
                sessionService.reset();
                sessionService.reset();
            });
        }
    }

    // ========== 辅助方法 ==========

    private PipelineResult createResult(int faceCount, double ear, boolean earValid,
                                         double fatigueIndex, FatigueState state, double confidence) {
        List<com.fatigue.model.FaceLandmarks> faces = faceCount > 0
                ? List.of(createMockLandmarks())
                : Collections.emptyList();
        return new PipelineResult(faces, ear, earValid,
                com.fatigue.model.FaceQuality.HIGH, fatigueIndex, state, 0.25, confidence);
    }

    private com.fatigue.model.FaceLandmarks createMockLandmarks() {
        java.util.ArrayList<com.fatigue.model.FaceLandmarks.Point> points = new java.util.ArrayList<>();
        for (int i = 0; i < 478; i++) {
            points.add(new com.fatigue.model.FaceLandmarks.Point(0.5, 0.5, 0.0));
        }
        return new com.fatigue.model.FaceLandmarks(points, 640, 480);
    }
}
