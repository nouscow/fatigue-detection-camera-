package com.fatigue;

import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.service.FaceRecognitionService;
import com.fatigue.service.PersonRegistry;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * PersonRegistry 单元测试 — 人脸注册、识别、未知脸跟踪。
 */
@DisplayName("PersonRegistry 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@ExtendWith(MockitoExtension.class)
class PersonRegistryTest {

    @Mock
    private FaceRecognitionService recognitionService;

    @Mock
    private FaceDataRepository repository;

    private PersonRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new PersonRegistry(recognitionService, repository);
    }

    // ========== 识别 ==========

    @Nested
    @DisplayName("人脸识别")
    class IdentifyTests {

        @Test
        @Order(1)
        @DisplayName("identify - 委托给 recognitionService")
        void identify_delegatesToService() {
            float[] embedding = {0.1f, 0.2f};
            Person expected = new Person("张三", "E001", "技术部");
            when(recognitionService.identify(embedding)).thenReturn(expected);

            Person result = registry.identify(embedding);
            assertEquals(expected, result);
            verify(recognitionService).identify(embedding);
        }

        @Test
        @Order(2)
        @DisplayName("identify - 未匹配返回 null")
        void identify_noMatch() {
            float[] embedding = {0.1f, 0.2f};
            when(recognitionService.identify(embedding)).thenReturn(null);

            assertNull(registry.identify(embedding));
        }
    }

    // ========== 注册 ==========

    @Nested
    @DisplayName("人脸注册")
    class RegisterTests {

        @Test
        @Order(1)
        @DisplayName("registerFace - 委托给 recognitionService")
        void registerFace_delegates() {
            float[] embedding = {0.1f, 0.2f};
            when(recognitionService.registerFace(1L, embedding)).thenReturn(true);

            assertTrue(registry.registerFace(1L, embedding));
        }

        @Test
        @Order(2)
        @DisplayName("addEmbedding - 多角度注册委托给 recognitionService")
        void addEmbedding_delegates() {
            float[] embedding = {0.1f, 0.2f};
            when(recognitionService.registerFace(1L, embedding, "LEFT")).thenReturn(true);

            assertTrue(registry.addEmbedding(1L, embedding, "LEFT"));
        }

        @Test
        @Order(3)
        @DisplayName("getEmbeddingCount - 委托给 recognitionService")
        void getEmbeddingCount_delegates() {
            when(recognitionService.getEmbeddingCount(1L)).thenReturn(3);
            assertEquals(3, registry.getEmbeddingCount(1L));
        }
    }

    // ========== 未知脸跟踪 ==========

    @Nested
    @DisplayName("未知脸跟踪")
    class UnknownFaceTrackingTests {

        @Test
        @Order(1)
        @DisplayName("trackUnknownFace - 存储 embedding")
        void trackUnknownFace_storesEmbedding() {
            float[] embedding = {0.5f, 0.6f};
            registry.trackUnknownFace("unknown_1", embedding, null);

            assertArrayEquals(embedding, registry.getPendingEmbedding("unknown_1"), 0.001f);
        }

        @Test
        @Order(2)
        @DisplayName("getPendingEmbedding - 不存在的 ID 返回 null")
        void getPendingEmbedding_notFound() {
            assertNull(registry.getPendingEmbedding("nonexistent"));
        }

        @Test
        @Order(3)
        @DisplayName("getPendingFaceCrop - 不存在返回 null")
        void getPendingFaceCrop_notFound() {
            assertNull(registry.getPendingFaceCrop("nonexistent"));
        }

        @Test
        @Order(4)
        @DisplayName("getPendingTrackingIds - 返回所有待注册 ID")
        void getPendingTrackingIds() {
            float[] emb1 = {0.1f};
            float[] emb2 = {0.2f};
            registry.trackUnknownFace("id1", emb1, null);
            registry.trackUnknownFace("id2", emb2, null);

            List<String> ids = registry.getPendingTrackingIds();
            assertEquals(2, ids.size());
            assertTrue(ids.contains("id1"));
            assertTrue(ids.contains("id2"));
        }

        @Test
        @Order(5)
        @DisplayName("getPendingCount - 返回待注册数量")
        void getPendingCount() {
            assertEquals(0, registry.getPendingCount());
            registry.trackUnknownFace("id1", new float[]{0.1f}, null);
            assertEquals(1, registry.getPendingCount());
        }
    }

    // ========== 完成注册 ==========

    @Nested
    @DisplayName("完成注册")
    class CompleteRegistrationTests {

        @Test
        @Order(1)
        @DisplayName("completeRegistration - 创建人员并注册人脸")
        void completeRegistration_success() {
            float[] embedding = {0.1f, 0.2f, 0.3f};
            registry.trackUnknownFace("unknown_1", embedding, null);

            when(repository.insertPerson(any(Person.class))).thenReturn(42L);
            when(recognitionService.registerFace(42L, embedding)).thenReturn(true);

            Person result = registry.completeRegistration("unknown_1", "张三", "E001", "技术部");
            assertNotNull(result);
            assertEquals("张三", result.getName());
            assertEquals(42L, result.getId());

            // 待注册列表已清除
            assertNull(registry.getPendingEmbedding("unknown_1"));
        }

        @Test
        @Order(2)
        @DisplayName("completeRegistration - embedding 不存在返回 null")
        void completeRegistration_noEmbedding() {
            Person result = registry.completeRegistration("nonexistent", "张三", "E001", "技术部");
            assertNull(result);
        }

        @Test
        @Order(3)
        @DisplayName("completeRegistration - 人员创建失败返回 null")
        void completeRegistration_personCreateFailed() {
            float[] embedding = {0.1f};
            registry.trackUnknownFace("unknown_1", embedding, null);

            when(repository.insertPerson(any(Person.class))).thenReturn(0L);

            Person result = registry.completeRegistration("unknown_1", "张三", "E001", "技术部");
            assertNull(result);
        }

        @Test
        @Order(4)
        @DisplayName("completeRegistration - 人脸注册失败回滚删除人员")
        void completeRegistration_faceRegisterFailed_rollback() {
            float[] embedding = {0.1f};
            registry.trackUnknownFace("unknown_1", embedding, null);

            when(repository.insertPerson(any(Person.class))).thenReturn(42L);
            when(recognitionService.registerFace(42L, embedding)).thenReturn(false);

            Person result = registry.completeRegistration("unknown_1", "张三", "E001", "技术部");
            assertNull(result);
            verify(repository).deletePerson(42L);
        }
    }

    // ========== 取消注册 ==========

    @Nested
    @DisplayName("取消注册")
    class CancelRegistrationTests {

        @Test
        @Order(1)
        @DisplayName("cancelRegistration - 清除待注册数据")
        void cancelRegistration_clearsData() {
            float[] embedding = {0.1f};
            registry.trackUnknownFace("unknown_1", embedding, null);
            assertEquals(1, registry.getPendingCount());

            registry.cancelRegistration("unknown_1");
            assertEquals(0, registry.getPendingCount());
            assertNull(registry.getPendingEmbedding("unknown_1"));
        }

        @Test
        @Order(2)
        @DisplayName("cancelRegistration - 不存在的 ID 不抛异常")
        void cancelRegistration_nonexistent() {
            assertDoesNotThrow(() -> registry.cancelRegistration("nonexistent"));
        }
    }

    // ========== 临时 ID 生成 ==========

    @Nested
    @DisplayName("临时跟踪 ID 生成")
    class TrackingIdTests {

        @Test
        @Order(1)
        @DisplayName("generateTrackingId - 格式为 unknown_N")
        void generateTrackingId_format() {
            String id = registry.generateTrackingId();
            assertTrue(id.startsWith("unknown_"));
        }

        @Test
        @Order(2)
        @DisplayName("generateTrackingId - 递增不重复")
        void generateTrackingId_incremental() {
            String id1 = registry.generateTrackingId();
            String id2 = registry.generateTrackingId();
            assertNotEquals(id1, id2);
        }
    }

    // ========== 删除人员 ==========

    @Nested
    @DisplayName("删除人员")
    class DeletePersonTests {

        @Test
        @Order(1)
        @DisplayName("deletePerson - 删除人脸特征和人员记录")
        void deletePerson_success() {
            when(recognitionService.removeFace(1L)).thenReturn(true);
            when(repository.deletePerson(1L)).thenReturn(true);

            assertTrue(registry.deletePerson(1L));
            verify(recognitionService).removeFace(1L);
            verify(repository).deletePerson(1L);
        }
    }

    // ========== 委托方法 ==========

    @Nested
    @DisplayName("委托方法")
    class DelegationTests {

        @Test
        @Order(1)
        @DisplayName("getRecognitionService - 返回内部服务")
        void getRecognitionService() {
            assertEquals(recognitionService, registry.getRecognitionService());
        }

        @Test
        @Order(2)
        @DisplayName("refreshCache - 委托给 recognitionService")
        void refreshCache() {
            registry.refreshCache();
            verify(recognitionService).refreshCache();
        }

        @Test
        @Order(3)
        @DisplayName("getRegisteredCount - 委托给 recognitionService")
        void getRegisteredCount() {
            when(recognitionService.getRegisteredCount()).thenReturn(5);
            assertEquals(5, registry.getRegisteredCount());
        }

        @Test
        @Order(4)
        @DisplayName("setThreshold / getThreshold - 委托给 recognitionService")
        void threshold() {
            registry.setThreshold(0.7f);
            verify(recognitionService).setThreshold(0.7f);

            when(recognitionService.getThreshold()).thenReturn(0.7f);
            assertEquals(0.7f, registry.getThreshold());
        }

        @Test
        @Order(5)
        @DisplayName("getAllRegisteredPersons - 委托给 repository")
        void getAllRegisteredPersons() {
            when(repository.getAllPersonsWithEmbedding()).thenReturn(List.of());
            List<Person> result = registry.getAllRegisteredPersons();
            assertNotNull(result);
            verify(repository).getAllPersonsWithEmbedding();
        }
    }
}
