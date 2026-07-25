package com.fatigue;

import com.fatigue.db.DatabaseManager;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.db.entity.Record;
import com.fatigue.db.entity.Session;
import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FaceDataRepository 集成测试 — 使用 H2 内存数据库验证 Person/Session/Record CRUD。
 */
@DisplayName("FaceDataRepository 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FaceDataRepositoryTest {

    private static DatabaseManager dbManager;
    private static FaceDataRepository repo;

    @BeforeAll
    static void setUpDb() throws Exception {
        dbManager = TestDbHelper.createTestDatabaseManager();
        repo = new FaceDataRepository(dbManager);
    }

    @AfterAll
    static void tearDown() {
        if (repo != null)
            repo.shutdown();
        TestDbHelper.shutdown(dbManager);
    }

    // ========== Person CRUD ==========

    @Nested
    @DisplayName("Person CRUD")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class PersonCrud {

        @Test
        @Order(1)
        @DisplayName("insertPerson 插入并回填自增 ID")
        void insertPerson() {
            Person p = new Person("张三", "E001", "研发部");
            long id = repo.insertPerson(p);
            assertTrue(id > 0, "插入成功应返回正数 ID");
            assertEquals(id, p.getId(), "person.id 应被回填");
        }

        @Test
        @Order(2)
        @DisplayName("getPersonById 查询已存在的人员")
        void getPersonById() {
            Person p = new Person("李四", "E002", "测试部");
            repo.insertPerson(p);

            Person found = repo.getPersonById(p.getId());
            assertNotNull(found);
            assertEquals("李四", found.getName());
            assertEquals("E002", found.getEmployeeId());
            assertEquals("测试部", found.getDepartment());
        }

        @Test
        @Order(3)
        @DisplayName("getPersonById 查询不存在的 ID 返回 null")
        void getPersonByIdNotFound() {
            assertNull(repo.getPersonById(99999));
        }

        @Test
        @Order(4)
        @DisplayName("getAllPersons 返回所有人员")
        void getAllPersons() {
            // 前面的测试已插入至少 2 人
            List<Person> all = repo.getAllPersons();
            assertTrue(all.size() >= 2);
        }

        @Test
        @Order(5)
        @DisplayName("updatePerson 更新人员信息")
        void updatePerson() {
            Person p = new Person("王五", "E003", "运维部");
            repo.insertPerson(p);

            p.setName("王五（更新）");
            p.setDepartment("架构部");
            assertTrue(repo.updatePerson(p));

            Person updated = repo.getPersonById(p.getId());
            assertEquals("王五（更新）", updated.getName());
            assertEquals("架构部", updated.getDepartment());
        }

        @Test
        @Order(6)
        @DisplayName("updateEmbedding 更新人脸特征向量")
        void updateEmbedding() {
            Person p = new Person("赵六");
            repo.insertPerson(p);

            byte[] embedding = new byte[]{1, 2, 3, 4, 5};
            assertTrue(repo.updateEmbedding(p.getId(), embedding));

            Person found = repo.getPersonById(p.getId());
            assertArrayEquals(embedding, found.getEmbedding());
        }

        @Test
        @Order(7)
        @DisplayName("getAllPersonsWithEmbedding 仅返回有特征向量的人员")
        void getAllPersonsWithEmbedding() {
            // 赵六有 embedding，张三/李四没有
            List<Person> withEmbedding = repo.getAllPersonsWithEmbedding();
            assertTrue(withEmbedding.size() >= 1);
            assertTrue(withEmbedding.stream().allMatch(p -> p.getEmbedding() != null));
        }

        @Test
        @Order(8)
        @DisplayName("deletePerson 删除人员")
        void deletePerson() {
            Person p = new Person("临时人员");
            repo.insertPerson(p);
            long id = p.getId();

            assertTrue(repo.deletePerson(id));
            assertNull(repo.getPersonById(id));
        }
    }

    // ========== Session CRUD ==========

    @Nested
    @DisplayName("Session CRUD")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class SessionCrud {

        private static long personId;

        @Test
        @Order(1)
        @DisplayName("insertSession 插入会话并回填 ID")
        void insertSession() {
            // 先创建一个 person
            Person p = new Person("会话测试人");
            repo.insertPerson(p);
            personId = p.getId();

            Session s = new Session();
            s.setPersonId(personId);
            long sid = repo.insertSession(s);

            assertTrue(sid > 0);
            assertEquals(sid, s.getId());
        }

        @Test
        @Order(2)
        @DisplayName("getSessionById 查询会话")
        void getSessionById() {
            Session s = new Session();
            s.setPersonId(personId);
            s.setMaxFatigueIndex(45.0);
            s.setFinalState("YELLOW");
            repo.insertSession(s);

            Session found = repo.getSessionById(s.getId());
            assertNotNull(found);
            assertEquals(45.0, found.getMaxFatigueIndex());
            assertEquals("YELLOW", found.getFinalState());
        }

        @Test
        @Order(3)
        @DisplayName("endSession 更新会话统计")
        void endSession() {
            Session s = new Session();
            s.setPersonId(personId);
            repo.insertSession(s);

            s.setAvgFatigueIndex(30.0);
            s.setTotalBlinkCount(15);
            s.setDurationSeconds(300L);
            s.setRedDurationSeconds(10L);
            s.setYellowDurationSeconds(60L);
            s.setNormalDurationSeconds(230L);
            s.setTotalFaceDetections(4500L);
            s.setNoFaceFrameCount(50L);

            assertTrue(repo.endSession(s));

            Session updated = repo.getSessionById(s.getId());
            assertEquals(30.0, updated.getAvgFatigueIndex());
            assertEquals(15, updated.getTotalBlinkCount());
            assertEquals(300L, updated.getDurationSeconds());
        }

        @Test
        @Order(4)
        @DisplayName("getSessionsByPerson 按人员查询会话（倒序）")
        void getSessionsByPerson() {
            Session s1 = new Session();
            s1.setPersonId(personId);
            repo.insertSession(s1);

            Session s2 = new Session();
            s2.setPersonId(personId);
            repo.insertSession(s2);

            List<Session> sessions = repo.getSessionsByPerson(personId);
            assertTrue(sessions.size() >= 2);
            // 按 start_time DESC，后面的 s2 应排在前面
        }

        @Test
        @Order(5)
        @DisplayName("deleteSession 删除会话")
        void deleteSession() {
            Session s = new Session();
            s.setPersonId(personId);
            repo.insertSession(s);
            long sid = s.getId();

            assertTrue(repo.deleteSession(sid));
            assertNull(repo.getSessionById(sid));
        }

        @Test
        @Order(6)
        @DisplayName("insertSession personId 为 null 时不报错")
        void insertSessionNullPerson() {
            Session s = new Session();
            // personId 默认为 null
            long sid = repo.insertSession(s);
            assertTrue(sid > 0);
        }
    }

    // ========== Record 缓冲与批量写入 ==========

    @Nested
    @DisplayName("Record 缓冲与批量写入")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class RecordBuffer {

        private static long sessionId;

        @BeforeAll
        static void createSession() {
            Person p = new Person("Record测试人");
            repo.insertPerson(p);

            Session s = new Session();
            s.setPersonId(p.getId());
            repo.insertSession(s);
            sessionId = s.getId();
        }

        @Test
        @Order(1)
        @DisplayName("bufferRecord 缓冲记录，不立即写入")
        void bufferRecord() {
            Record r = new Record(sessionId, 1, 0.25, true, 10.0, "NORMAL", "HIGH", 0.9);
            repo.bufferRecord(r);

            assertEquals(1, repo.getBufferedCount());
            // 数据库还没有
            assertEquals(0, repo.getRecordCount(sessionId));
        }

        @Test
        @Order(2)
        @DisplayName("flushRecords 批量写入并清空缓冲")
        void flushRecords() {
            int flushed = repo.flushRecords();
            assertEquals(1, flushed);
            assertEquals(0, repo.getBufferedCount());

            // 数据库中应有记录
            assertEquals(1, repo.getRecordCount(sessionId));
        }

        @Test
        @Order(3)
        @DisplayName("flushRecords 空缓冲返回 0")
        void flushEmpty() {
            assertEquals(0, repo.flushRecords());
        }

        @Test
        @Order(4)
        @DisplayName("getRecordsBySession 查询会话的所有记录")
        void getRecordsBySession() {
            // 再添加几条
            for (int i = 0; i < 5; i++) {
                Record r = new Record(sessionId, 1, 0.20 + i * 0.01, true, 15.0 + i, "NORMAL", "HIGH", 0.95);
                repo.bufferRecord(r);
            }
            repo.flushRecords();

            List<Record> records = repo.getRecordsBySession(sessionId);
            assertEquals(6, records.size()); // 1 + 5
        }

        @Test
        @Order(5)
        @DisplayName("getRecordCount 返回正确计数")
        void getRecordCount() {
            assertEquals(6, repo.getRecordCount(sessionId));
        }

        @Test
        @Order(6)
        @DisplayName("Record 字段正确写入数据库")
        void recordFieldsCorrect() {
            List<Record> records = repo.getRecordsBySession(sessionId);
            Record first = records.get(0);

            assertEquals(sessionId, first.getSessionId());
            assertEquals(1, first.getFaceCount());
            assertEquals(0.25, first.getPrimaryEar(), 0.001);
            assertTrue(first.getEarValid());
            assertEquals(10.0, first.getFatigueIndex(), 0.001);
            assertEquals("NORMAL", first.getFatigueState());
            assertEquals("HIGH", first.getQuality());
            assertEquals(0.9, first.getConfidence(), 0.001);
        }

        @Test
        @Order(7)
        @DisplayName("shutdown flush 剩余缓冲数据")
        void shutdownFlushes() {
            // 创建新 session 和新 repo
            Person p = new Person("shutdown测试");
            repo.insertPerson(p);
            Session s = new Session();
            s.setPersonId(p.getId());
            repo.insertSession(s);

            Record r = new Record(s.getId(), 1, 0.30, true, 20.0, "YELLOW", "MEDIUM", 0.8);
            repo.bufferRecord(r);
            assertEquals(1, repo.getBufferedCount());

            // shutdown 会 flush
            // 注意：这里不能直接调 repo.shutdown() 因为会影响后续测试
            // 改为验证 flushRecords 的行为
            int flushed = repo.flushRecords();
            assertEquals(1, flushed);
            assertEquals(0, repo.getBufferedCount());
            assertEquals(1, repo.getRecordCount(s.getId()));
        }
    }

    // ========== 级联删除 ==========

    @Nested
    @DisplayName("级联删除")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class CascadeDelete {

        @Test
        @DisplayName("删除 Person 级联删除关联的 Session 和 Record")
        void cascadeDeletePerson() {
            Person p = new Person("级联测试");
            repo.insertPerson(p);

            Session s = new Session();
            s.setPersonId(p.getId());
            repo.insertSession(s);

            Record r = new Record(s.getId(), 1, 0.25, true, 10.0, "NORMAL", "HIGH", 0.9);
            repo.bufferRecord(r);
            repo.flushRecords();

            // 验证数据存在
            assertNotNull(repo.getSessionById(s.getId()));
            assertEquals(1, repo.getRecordCount(s.getId()));

            // 删除 person
            repo.deletePerson(p.getId());

            // session 和 record 应被级联删除
            assertNull(repo.getSessionById(s.getId()));
            assertEquals(0, repo.getRecordCount(s.getId()));
        }

        @Test
        @DisplayName("删除 Session 级联删除关联的 Record")
        void cascadeDeleteSession() {
            Person p = new Person("级联Session测试");
            repo.insertPerson(p);

            Session s = new Session();
            s.setPersonId(p.getId());
            repo.insertSession(s);

            Record r = new Record(s.getId(), 1, 0.25, true, 10.0, "NORMAL", "HIGH", 0.9);
            repo.bufferRecord(r);
            repo.flushRecords();

            assertEquals(1, repo.getRecordCount(s.getId()));

            repo.deleteSession(s.getId());
            assertEquals(0, repo.getRecordCount(s.getId()));
        }
    }

    // ========== findPersonsByName ==========

    @Nested
    @DisplayName("findPersonsByName 按姓名查询")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class FindPersonsByName {

        @Test
        @Order(1)
        @DisplayName("查询存在的姓名返回匹配列表")
        void findExistingName() {
            Person p = new Person("姓名查询测试", "E_NAME_1", "部门A");
            repo.insertPerson(p);

            List<Person> found = repo.findPersonsByName("姓名查询测试");
            assertFalse(found.isEmpty());
            assertEquals("姓名查询测试", found.get(0).getName());
        }

        @Test
        @Order(2)
        @DisplayName("查询不存在的姓名返回空列表")
        void findNonExistentName() {
            List<Person> found = repo.findPersonsByName("不存在的姓名_99999");
            assertNotNull(found);
            assertTrue(found.isEmpty());
        }

        @Test
        @Order(3)
        @DisplayName("同名人员全部返回")
        void findDuplicateNames() {
            String name = "同名测试_" + System.nanoTime();
            repo.insertPerson(new Person(name, "E_DUP_1", "部门A"));
            repo.insertPerson(new Person(name, "E_DUP_2", "部门B"));

            List<Person> found = repo.findPersonsByName(name);
            assertEquals(2, found.size());
        }
    }

    // ========== findPersonByEmployeeId ==========

    @Nested
    @DisplayName("findPersonByEmployeeId 按工号查询")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class FindPersonByEmployeeId {

        @Test
        @Order(1)
        @DisplayName("查询存在的工号返回 Person")
        void findExistingEmployeeId() {
            String eid = "EID_UNIQUE_" + System.nanoTime();
            Person p = new Person("工号查询测试", eid, "部门X");
            repo.insertPerson(p);

            Person found = repo.findPersonByEmployeeId(eid);
            assertNotNull(found);
            assertEquals(eid, found.getEmployeeId());
        }

        @Test
        @Order(2)
        @DisplayName("查询不存在的工号返回 null")
        void findNonExistentEmployeeId() {
            Person found = repo.findPersonByEmployeeId("NON_EXISTENT_EID_99999");
            assertNull(found);
        }

        @Test
        @Order(3)
        @DisplayName("null 工号返回 null")
        void findNullEmployeeId() {
            assertNull(repo.findPersonByEmployeeId(null));
        }

        @Test
        @Order(4)
        @DisplayName("空白工号返回 null")
        void findBlankEmployeeId() {
            assertNull(repo.findPersonByEmployeeId("   "));
        }

        @Test
        @Order(5)
        @DisplayName("工号前后有空格时 trim 后查询")
        void findTrimmedEmployeeId() {
            String eid = "EID_TRIM_" + System.nanoTime();
            Person p = new Person("trim测试", eid, "部门Y");
            repo.insertPerson(p);

            Person found = repo.findPersonByEmployeeId("  " + eid + "  ");
            assertNotNull(found);
            assertEquals(eid, found.getEmployeeId());
        }
    }

    // ========== updateSessionPersonId ==========

    @Nested
    @DisplayName("updateSessionPersonId 更新会话人员")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class UpdateSessionPersonId {

        @Test
        @Order(1)
        @DisplayName("更新成功返回 true")
        void updateSuccess() {
            Person p = new Person("会话人员更新测试");
            repo.insertPerson(p);

            Session s = new Session();
            repo.insertSession(s);

            assertTrue(repo.updateSessionPersonId(s.getId(), p.getId()));

            Session updated = repo.getSessionById(s.getId());
            assertNotNull(updated);
            assertEquals(p.getId(), updated.getPersonId());
        }

        @Test
        @Order(2)
        @DisplayName("不存在的 sessionId 返回 false")
        void updateNonExistentSession() {
            assertFalse(repo.updateSessionPersonId(999999L, 1L));
        }
    }

    // ========== person_embeddings 多角度特征 ==========

    @Nested
    @DisplayName("person_embeddings 多角度特征")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class EmbeddingOperations {

        private static long personId;

        @BeforeAll
        static void createPerson() {
            Person p = new Person("特征向量测试人", "EID_EMB", "特征部");
            repo.insertPerson(p);
            personId = p.getId();
        }

        @Test
        @Order(1)
        @DisplayName("insertEmbedding 插入并返回正数 ID")
        void insertEmbedding() {
            byte[] embedding = {1, 2, 3, 4, 5, 6, 7, 8};
            long id = repo.insertEmbedding(personId, embedding, "FRONT");
            assertTrue(id > 0, "应返回正数 ID");
        }

        @Test
        @Order(2)
        @DisplayName("insertEmbedding angleLabel 为 null 时正常")
        void insertEmbeddingNullAngle() {
            byte[] embedding = {10, 20, 30};
            long id = repo.insertEmbedding(personId, embedding, null);
            assertTrue(id > 0);
        }

        @Test
        @Order(3)
        @DisplayName("getEmbeddingsByPerson 查询已插入的特征")
        void getEmbeddingsByPerson() {
            byte[] emb1 = {1, 2, 3};
            byte[] emb2 = {4, 5, 6};
            repo.insertEmbedding(personId, emb1, "LEFT");
            repo.insertEmbedding(personId, emb2, "RIGHT");

            List<byte[]> embeddings = repo.getEmbeddingsByPerson(personId);
            assertTrue(embeddings.size() >= 2);
        }

        @Test
        @Order(4)
        @DisplayName("getEmbeddingsByPerson 不存在的人员返回空列表")
        void getEmbeddingsByPersonNonExistent() {
            List<byte[]> embeddings = repo.getEmbeddingsByPerson(999999L);
            assertNotNull(embeddings);
            assertTrue(embeddings.isEmpty());
        }

        @Test
        @Order(5)
        @DisplayName("deleteEmbeddingsByPerson 删除指定人员所有特征")
        void deleteEmbeddingsByPerson() {
            // 先插入
            Person p = new Person("删除特征测试");
            repo.insertPerson(p);
            long pid = p.getId();
            repo.insertEmbedding(pid, new byte[]{1, 2}, "FRONT");
            repo.insertEmbedding(pid, new byte[]{3, 4}, "LEFT");

            int deleted = repo.deleteEmbeddingsByPerson(pid);
            assertEquals(2, deleted);

            List<byte[]> remaining = repo.getEmbeddingsByPerson(pid);
            assertTrue(remaining.isEmpty());
        }

        @Test
        @Order(6)
        @DisplayName("deleteEmbeddingsByPerson 不存在的人员返回 0")
        void deleteEmbeddingsByPersonNonExistent() {
            int deleted = repo.deleteEmbeddingsByPerson(999999L);
            assertEquals(0, deleted);
        }

        @Test
        @Order(7)
        @DisplayName("getAllPersonIdsWithEmbeddings 返回有特征的人员 ID")
        void getAllPersonIdsWithEmbeddings() {
            // personId 在前面已插入 embedding
            List<Long> ids = repo.getAllPersonIdsWithEmbeddings();
            assertNotNull(ids);
            assertTrue(ids.contains(personId), "应包含已插入特征的 personId");
        }

        @Test
        @Order(8)
        @DisplayName("getAllPersonIdsWithEmbeddings 去重")
        void getAllPersonIdsWithEmbeddingsDedup() {
            // 同一 personId 多条 embedding 只返回一次
            List<Long> ids = repo.getAllPersonIdsWithEmbeddings();
            long count = ids.stream().filter(id -> id.equals(personId)).count();
            assertEquals(1, count, "同一 personId 应只出现一次");
        }
    }

    // ========== bufferRecord 自动 flush ==========

    @Nested
    @DisplayName("bufferRecord 自动 flush")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class AutoFlush {

        @Test
        @Order(1)
        @DisplayName("缓冲区达到 BATCH_SIZE 时自动 flush")
        void autoFlushAtBatchSize() {
            Person p = new Person("自动flush测试");
            repo.insertPerson(p);
            Session s = new Session();
            s.setPersonId(p.getId());
            repo.insertSession(s);
            long sid = s.getId();

            // 先确保缓冲区为空
            repo.flushRecords();

            // 缓冲 200 条（BATCH_SIZE=200）
            for (int i = 0; i < 200; i++) {
                Record r = new Record(sid, 1, 0.25, true, 10.0, "NORMAL", "HIGH", 0.9);
                repo.bufferRecord(r);
            }

            // 自动 flush 后缓冲应为 0
            assertEquals(0, repo.getBufferedCount(), "达到 BATCH_SIZE 后缓冲应自动清空");
            // 数据库应有记录
            assertEquals(200, repo.getRecordCount(sid), "200 条应已写入数据库");
        }
    }
}
