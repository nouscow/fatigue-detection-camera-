package com.fatigue;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FatigueState;
import com.fatigue.model.OcclusionHint;
import com.fatigue.service.FrameProcessingResult;
import com.fatigue.service.pipeline.PipelineResult;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FrameProcessingResult 单元测试 — 不可变结果容器的构造与 getter。
 */
@DisplayName("FrameProcessingResult 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FrameProcessingResultTest {

    // ========== 构造与 null 处理 ==========

    @Nested
    @DisplayName("构造与 null 处理")
    class ConstructionTests {

        @Test
        @Order(1)
        @DisplayName("null faces → 空列表")
        void nullFaces_emptyList() {
            FrameProcessingResult result = createResult(null, FatigueState.NORMAL, OcclusionHint.NONE);
            assertNotNull(result.getFaces());
            assertTrue(result.getFaces().isEmpty());
        }

        @Test
        @Order(2)
        @DisplayName("null fatigueState → NORMAL")
        void nullState_defaultsToNormal() {
            FrameProcessingResult result = createResult(List.of(), null, OcclusionHint.NONE);
            assertEquals(FatigueState.NORMAL, result.getFatigueState());
        }

        @Test
        @Order(3)
        @DisplayName("null occlusionHint → NONE")
        void nullHint_defaultsToNone() {
            FrameProcessingResult result = createResult(List.of(), FatigueState.NORMAL, null);
            assertEquals(OcclusionHint.NONE, result.getOcclusionHint());
        }

        @Test
        @Order(4)
        @DisplayName("faces 列表不可修改")
        void facesList_unmodifiable() {
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(createMockLandmarks());
            FrameProcessingResult result = createResult(faces, FatigueState.NORMAL, OcclusionHint.NONE);

            assertThrows(UnsupportedOperationException.class, () ->
                    result.getFaces().add(createMockLandmarks()));
        }
    }

    // ========== Getters ==========

    @Nested
    @DisplayName("Getter 返回值")
    class GetterTests {

        @Test
        @Order(1)
        @DisplayName("所有字段正确返回")
        void allFieldsReturned() {
            List<FaceLandmarks> faces = List.of(createMockLandmarks());
            FrameProcessingResult result = new FrameProcessingResult(
                    faces, 0.25, true, true, 0.22,
                    FatigueState.YELLOW, 55.0, 0.85, 0.18,
                    OcclusionHint.EYES_OCCLUDED, false, null, 42);

            assertEquals(1, result.getFaces().size());
            assertEquals(0.25, result.getRawEar(), 0.001);
            assertTrue(result.isEarValid());
            assertTrue(result.isFaceDetected());
            assertEquals(0.22, result.getSmoothedEar(), 0.001);
            assertEquals(FatigueState.YELLOW, result.getFatigueState());
            assertEquals(55.0, result.getFatigueIndex(), 0.001);
            assertEquals(0.85, result.getConfidence(), 0.001);
            assertEquals(0.18, result.getAdaptiveThreshold(), 0.001);
            assertEquals(OcclusionHint.EYES_OCCLUDED, result.getOcclusionHint());
            assertFalse(result.isCameraObstructed());
            assertNull(result.getPipelineResult());
            assertEquals(42, result.getFrameCount());
        }

        @Test
        @Order(2)
        @DisplayName("getPrimaryFace - 有人脸时返回第一个")
        void primaryFace_withFaces() {
            List<FaceLandmarks> faces = List.of(createMockLandmarks(), createMockLandmarks());
            FrameProcessingResult result = createResult(faces, FatigueState.NORMAL, OcclusionHint.NONE);
            assertNotNull(result.getPrimaryFace());
        }

        @Test
        @Order(3)
        @DisplayName("getPrimaryFace - 无人脸时返回 null")
        void primaryFace_noFaces() {
            FrameProcessingResult result = createResult(List.of(), FatigueState.NORMAL, OcclusionHint.NONE);
            assertNull(result.getPrimaryFace());
        }

        @Test
        @Order(4)
        @DisplayName("getFaceIdentities - pipelineResult 为 null 时返回空 Map")
        void faceIdentities_nullPipeline() {
            FrameProcessingResult result = createResult(List.of(), FatigueState.NORMAL, OcclusionHint.NONE);
            Map<Integer, com.fatigue.db.entity.Person> identities = result.getFaceIdentities();
            assertNotNull(identities);
            assertTrue(identities.isEmpty());
        }

        @Test
        @Order(5)
        @DisplayName("getFaceIdentities - 有 pipelineResult 时委托")
        void faceIdentities_withPipeline() {
            PipelineResult pipelineResult = PipelineResult.noFace();
            FrameProcessingResult result = new FrameProcessingResult(
                    List.of(), 0.0, false, false, 0.0,
                    FatigueState.NORMAL, 0.0, 0.0, 0.0,
                    OcclusionHint.NONE, false, pipelineResult, 0);

            Map<Integer, com.fatigue.db.entity.Person> identities = result.getFaceIdentities();
            assertNotNull(identities);
        }
    }

    // ========== 各状态组合 ==========

    @Nested
    @DisplayName("不同疲劳状态")
    class StateCombinationTests {

        @Test
        @Order(1)
        @DisplayName("NORMAL 状态")
        void normalState() {
            FrameProcessingResult result = createResult(List.of(), FatigueState.NORMAL, OcclusionHint.NONE);
            assertEquals(FatigueState.NORMAL, result.getFatigueState());
        }

        @Test
        @Order(2)
        @DisplayName("YELLOW 状态")
        void yellowState() {
            FrameProcessingResult result = createResult(List.of(), FatigueState.YELLOW, OcclusionHint.NONE);
            assertEquals(FatigueState.YELLOW, result.getFatigueState());
        }

        @Test
        @Order(3)
        @DisplayName("RED 状态")
        void redState() {
            FrameProcessingResult result = createResult(List.of(), FatigueState.RED, OcclusionHint.NONE);
            assertEquals(FatigueState.RED, result.getFatigueState());
        }

        @Test
        @Order(4)
        @DisplayName("cameraObstructed = true")
        void cameraObstructed() {
            FrameProcessingResult result = new FrameProcessingResult(
                    List.of(), 0.0, false, false, 0.0,
                    FatigueState.NORMAL, 0.0, 0.0, 0.0,
                    OcclusionHint.NONE, true, null, 0);
            assertTrue(result.isCameraObstructed());
        }
    }

    // ========== 辅助方法 ==========

    private FrameProcessingResult createResult(List<FaceLandmarks> faces, FatigueState state, OcclusionHint hint) {
        return new FrameProcessingResult(
                faces, 0.25, true, faces != null && !faces.isEmpty(), 0.22,
                state, 30.0, 0.9, 0.2,
                hint, false, null, 1);
    }

    private FaceLandmarks createMockLandmarks() {
        ArrayList<FaceLandmarks.Point> points = new ArrayList<>();
        for (int i = 0; i < 478; i++) {
            points.add(new FaceLandmarks.Point(0.5, 0.5, 0.0));
        }
        return new FaceLandmarks(points, 640, 480);
    }
}
