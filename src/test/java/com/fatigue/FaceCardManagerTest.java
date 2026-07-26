package com.fatigue;

import com.fatigue.controller.FaceCardManager;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FaceCardManager 测试类
 *
 * <p>
 * 覆盖 setCurrentEar、getFaceFatigueIndex、reset、状态管理、
 * setRegistrationDeps、getEmptyStateMessage、updateFaceList 空安全、
 * CardFactory 接口、构造函数参数存储。
 * </p>
 */
@DisplayName("人脸卡片管理器测试")
@TestMethodOrder(OrderAnnotation.class)
public class FaceCardManagerTest {

    private FaceCardManager createManager() {
        return new FaceCardManager(null, null, null, null);
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, Double> getFatigueIndices(FaceCardManager manager) throws Exception {
        Field f = FaceCardManager.class.getDeclaredField("faceFatigueIndices");
        f.setAccessible(true);
        return (Map<Integer, Double>) f.get(manager);
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, java.util.Queue<Boolean>> getEarHistories(FaceCardManager manager) throws Exception {
        Field f = FaceCardManager.class.getDeclaredField("faceEarHistories");
        f.setAccessible(true);
        return (Map<Integer, java.util.Queue<Boolean>>) f.get(manager);
    }

    @Nested
    @DisplayName("setCurrentEar")
    @TestMethodOrder(OrderAnnotation.class)
    class SetCurrentEarTest {

        @Test
        @Order(1)
        @DisplayName("设置正常 EAR 值")
        void testNormalEar() {
            FaceCardManager mgr = createManager();
            assertDoesNotThrow(() -> mgr.setCurrentEar(0.25, true));
        }

        @Test
        @Order(2)
        @DisplayName("设置无效 EAR（-1）")
        void testInvalidEar() {
            FaceCardManager mgr = createManager();
            assertDoesNotThrow(() -> mgr.setCurrentEar(-1.0, false));
        }

        @Test
        @Order(3)
        @DisplayName("设置零 EAR")
        void testZeroEar() {
            FaceCardManager mgr = createManager();
            assertDoesNotThrow(() -> mgr.setCurrentEar(0.0, true));
        }

        @Test
        @Order(4)
        @DisplayName("多次设置不同值")
        void testMultipleSets() {
            FaceCardManager mgr = createManager();
            mgr.setCurrentEar(0.30, true);
            mgr.setCurrentEar(0.20, true);
            mgr.setCurrentEar(0.10, false);
            // 不抛异常即通过
        }
    }

    @Nested
    @DisplayName("getFaceFatigueIndex")
    @TestMethodOrder(OrderAnnotation.class)
    class FatigueIndexTest {

        @Test
        @Order(1)
        @DisplayName("未设置时返回默认 0.0")
        void testDefault() {
            FaceCardManager mgr = createManager();
            assertEquals(0.0, mgr.getFaceFatigueIndex(1), 1e-10);
        }

        @Test
        @Order(2)
        @DisplayName("不存在的 faceNum 返回 0.0")
        void testNonExistent() {
            FaceCardManager mgr = createManager();
            assertEquals(0.0, mgr.getFaceFatigueIndex(99), 1e-10);
        }

        @Test
        @Order(3)
        @DisplayName("通过反射设置后获取正确值")
        void testAfterSet() throws Exception {
            FaceCardManager mgr = createManager();
            Map<Integer, Double> indices = getFatigueIndices(mgr);
            indices.put(1, 75.5);
            assertEquals(75.5, mgr.getFaceFatigueIndex(1), 1e-10);
        }

        @Test
        @Order(4)
        @DisplayName("多张脸独立疲劳指数")
        void testMultipleFaces() throws Exception {
            FaceCardManager mgr = createManager();
            Map<Integer, Double> indices = getFatigueIndices(mgr);
            indices.put(1, 30.0);
            indices.put(2, 60.0);
            indices.put(3, 90.0);
            assertEquals(30.0, mgr.getFaceFatigueIndex(1), 1e-10);
            assertEquals(60.0, mgr.getFaceFatigueIndex(2), 1e-10);
            assertEquals(90.0, mgr.getFaceFatigueIndex(3), 1e-10);
        }

        @Test
        @Order(5)
        @DisplayName("faceNum=0 不存在时返回 0.0")
        void testFaceNumZero() {
            FaceCardManager mgr = createManager();
            assertEquals(0.0, mgr.getFaceFatigueIndex(0), 1e-10);
        }
    }

    @Nested
    @DisplayName("reset")
    @TestMethodOrder(OrderAnnotation.class)
    class ResetTest {

        @Test
        @Order(1)
        @DisplayName("reset 清空所有缓存")
        void testResetClearsAll() throws Exception {
            FaceCardManager mgr = createManager();
            Map<Integer, Double> indices = getFatigueIndices(mgr);
            indices.put(1, 50.0);
            indices.put(2, 80.0);

            Map<Integer, java.util.Queue<Boolean>> histories = getEarHistories(mgr);
            histories.put(1, new java.util.LinkedList<>());

            mgr.reset();

            assertTrue(indices.isEmpty());
            assertTrue(histories.isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("reset 后 getFaceFatigueIndex 返回 0.0")
        void testResetThenGet() throws Exception {
            FaceCardManager mgr = createManager();
            Map<Integer, Double> indices = getFatigueIndices(mgr);
            indices.put(1, 99.0);

            mgr.reset();
            assertEquals(0.0, mgr.getFaceFatigueIndex(1), 1e-10);
        }

        @Test
        @Order(3)
        @DisplayName("空状态 reset 不抛异常")
        void testEmptyReset() {
            FaceCardManager mgr = createManager();
            assertDoesNotThrow(() -> mgr.reset());
        }

        @Test
        @Order(4)
        @DisplayName("连续两次 reset 不抛异常")
        void testDoubleReset() {
            FaceCardManager mgr = createManager();
            mgr.reset();
            assertDoesNotThrow(() -> mgr.reset());
        }
    }

    @Nested
    @DisplayName("setRegistrationDeps")
    @TestMethodOrder(OrderAnnotation.class)
    class SetRegistrationDepsTest {

        @Test
        @Order(1)
        @DisplayName("传入 null 依赖不抛异常")
        void testNullDeps() {
            FaceCardManager mgr = createManager();
            assertDoesNotThrow(() -> mgr.setRegistrationDeps(null, null, null, null, null));
        }

        @Test
        @Order(2)
        @DisplayName("传入非 null 回调不抛异常")
        void testWithCallback() {
            FaceCardManager mgr = createManager();
            assertDoesNotThrow(() -> mgr.setRegistrationDeps(null, null, null, null, () -> {}));
        }
    }

    @Nested
    @DisplayName("getEmptyStateMessage 私有方法")
    @TestMethodOrder(OrderAnnotation.class)
    class GetEmptyStateMessageTest {

        @Test
        @Order(1)
        @DisplayName("frameProcessingService 为 null 时返回「暂无检测到人脸」")
        void testNullService() throws Exception {
            FaceCardManager mgr = createManager();
            Method m = FaceCardManager.class.getDeclaredMethod("getEmptyStateMessage");
            m.setAccessible(true);
            String result = (String) m.invoke(mgr);
            assertEquals("暂无检测到人脸", result);
        }
    }

    @Nested
    @DisplayName("updateFaceList 空安全")
    @TestMethodOrder(OrderAnnotation.class)
    class UpdateFaceListNullTest {

        @Test
        @Order(1)
        @DisplayName("null faces + null identities - faceListPane 为 null 时返回 0")
        void testNullFaces() {
            FaceCardManager mgr = createManager();
            int result = mgr.updateFaceList(null, null);
            assertEquals(0, result);
        }

        @Test
        @Order(2)
        @DisplayName("空列表 + null identities - faceListPane 为 null 时返回 0")
        void testEmptyFaces() {
            FaceCardManager mgr = createManager();
            int result = mgr.updateFaceList(Collections.emptyList(), null);
            assertEquals(0, result);
        }
    }

    @Nested
    @DisplayName("CardFactory 接口")
    @TestMethodOrder(OrderAnnotation.class)
    class CardFactoryTest {

        @Test
        @Order(1)
        @DisplayName("CardFactory 接口存在且包含 createCard 方法")
        void testInterfaceExists() throws Exception {
            Class<?> cardFactoryClass = null;
            for (Class<?> c : FaceCardManager.class.getDeclaredClasses()) {
                if (c.getSimpleName().equals("CardFactory")) {
                    cardFactoryClass = c;
                    break;
                }
            }
            assertNotNull(cardFactoryClass, "CardFactory 内部接口应存在");
            assertTrue(cardFactoryClass.isInterface(), "CardFactory 应为接口");

            boolean hasCreateCard = false;
            for (Method m : cardFactoryClass.getDeclaredMethods()) {
                if (m.getName().equals("createCard")) {
                    hasCreateCard = true;
                    assertEquals(2, m.getParameterCount(), "createCard 应接受 2 个参数");
                    assertEquals(int.class, m.getParameterTypes()[0], "createCard 第一个参数应为 int");
                    assertEquals(int.class, m.getParameterTypes()[1], "createCard 第二个参数应为 int");
                    break;
                }
            }
            assertTrue(hasCreateCard, "CardFactory 应声明 createCard 方法");
        }
    }

    @Nested
    @DisplayName("FaceCardManager 构造函数")
    @TestMethodOrder(OrderAnnotation.class)
    class ConstructorTest {

        @Test
        @Order(1)
        @DisplayName("构造函数存储全部 4 个参数")
        void testAllArgsStored() throws Exception {
            FaceCardManager mgr = new FaceCardManager(null, null, null, null);

            Field paneField = FaceCardManager.class.getDeclaredField("faceListPane");
            paneField.setAccessible(true);
            assertNull(paneField.get(mgr), "faceListPane 应为 null");

            Field earField = FaceCardManager.class.getDeclaredField("earCalculator");
            earField.setAccessible(true);
            assertNull(earField.get(mgr), "earCalculator 应为 null");

            Field judgeField = FaceCardManager.class.getDeclaredField("fatigueJudge");
            judgeField.setAccessible(true);
            assertNull(judgeField.get(mgr), "fatigueJudge 应为 null");

            Field serviceField = FaceCardManager.class.getDeclaredField("frameProcessingService");
            serviceField.setAccessible(true);
            assertNull(serviceField.get(mgr), "frameProcessingService 应为 null");
        }
    }
}
