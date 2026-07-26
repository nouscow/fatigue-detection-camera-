package com.fatigue;

import com.fatigue.db.entity.Person;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.service.pipeline.PipelineResult;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link PipelineResult}.
 */
@DisplayName("PipelineResult Tests")
class PipelineResultTest {

    // ========== Helper methods ==========

    /**
     * Create a minimal FaceLandmarks instance with the given quality.
     */
    private static FaceLandmarks faceWithQuality(FaceQuality quality) {
        List<FaceLandmarks.Point> points = new ArrayList<>();
        for (int i = 0; i < 478; i++) {
            points.add(new FaceLandmarks.Point(0.5, 0.5, 0.0));
        }
        FaceLandmarks face = new FaceLandmarks(points, 640, 480);
        face.setQuality(quality);
        return face;
    }

    /**
     * Build a standard PipelineResult using the full 11-arg constructor.
     */
    private static PipelineResult fullResult(List<FaceLandmarks> faces, double avgEar, boolean valid,
            FaceQuality quality, double fatigueIdx, FatigueState state, double threshold, double conf,
            double smoothedEar, Person person, Map<Integer, Person> faceIdentities) {
        return new PipelineResult(faces, avgEar, valid, quality, fatigueIdx, state, threshold, conf, smoothedEar,
                person, faceIdentities);
    }

    // ==================================================================
    // 1. noFace() factory
    // ==================================================================
    @Nested
    @DisplayName("noFace() factory method")
    class NoFaceFactory {

        @Test
        @DisplayName("noFace() returns empty detected faces list")
        void noFaceHasEmptyFacesList() {
            PipelineResult result = PipelineResult.noFace();
            assertNotNull(result.getDetectedFaces());
            assertTrue(result.getDetectedFaces().isEmpty());
        }

        @Test
        @DisplayName("noFace() sets averageEar to -1")
        void noFaceHasNegativeOneEar() {
            PipelineResult result = PipelineResult.noFace();
            assertEquals(-1.0, result.getAverageEar(), 1e-9);
        }

        @Test
        @DisplayName("noFace() sets earValid to false")
        void noFaceHasEarValidFalse() {
            PipelineResult result = PipelineResult.noFace();
            assertFalse(result.isEarValid());
        }

        @Test
        @DisplayName("noFace() sets quality to INVALID")
        void noFaceHasInvalidQuality() {
            PipelineResult result = PipelineResult.noFace();
            assertEquals(FaceQuality.INVALID, result.getBestFaceQuality());
        }

        @Test
        @DisplayName("noFace() sets noFace flag to true")
        void noFaceFlagIsTrue() {
            PipelineResult result = PipelineResult.noFace();
            assertTrue(result.isNoFace());
        }

        @Test
        @DisplayName("noFace() returns null for getBestFace()")
        void noFaceBestFaceIsNull() {
            PipelineResult result = PipelineResult.noFace();
            assertNull(result.getBestFace());
        }

        @Test
        @DisplayName("noFace() sets fatigueIndex to 0")
        void noFaceFatigueIndexIsZero() {
            PipelineResult result = PipelineResult.noFace();
            assertEquals(0.0, result.getFatigueIndex(), 1e-9);
        }

        @Test
        @DisplayName("noFace() sets state to NORMAL")
        void noFaceStateIsNormal() {
            PipelineResult result = PipelineResult.noFace();
            assertEquals(FatigueState.NORMAL, result.getFatigueState());
            assertTrue(result.isNormalState());
        }

        @Test
        @DisplayName("noFace() sets smoothedEar to 0")
        void noFaceSmoothedEarIsZero() {
            PipelineResult result = PipelineResult.noFace();
            assertEquals(0.0, result.getSmoothedEar(), 1e-9);
        }

        @Test
        @DisplayName("noFace() sets identifiedPerson to null")
        void noFaceIdentifiedPersonIsNull() {
            PipelineResult result = PipelineResult.noFace();
            assertNull(result.getIdentifiedPerson());
        }

        @Test
        @DisplayName("noFace() sets faceIdentities to empty map")
        void noFaceIdentitiesIsEmpty() {
            PipelineResult result = PipelineResult.noFace();
            assertNotNull(result.getFaceIdentities());
            assertTrue(result.getFaceIdentities().isEmpty());
        }
    }

    // ==================================================================
    // 2. 8-arg constructor (no person, no faceIdentities)
    // ==================================================================
    @Nested
    @DisplayName("8-arg constructor (legacy, no person)")
    class EightArgConstructor {

        @Test
        @DisplayName("smoothedEar defaults to 0.0")
        void smoothedEarDefaultsToZero() {
            List<FaceLandmarks> faces = List.of(faceWithQuality(FaceQuality.HIGH));
            PipelineResult result = new PipelineResult(faces, 0.25, true, FaceQuality.HIGH, 42.0, FatigueState.YELLOW,
                    0.2, 0.9);
            assertEquals(0.0, result.getSmoothedEar(), 1e-9);
        }

        @Test
        @DisplayName("identifiedPerson is null")
        void identifiedPersonIsNull() {
            List<FaceLandmarks> faces = List.of(faceWithQuality(FaceQuality.HIGH));
            PipelineResult result = new PipelineResult(faces, 0.25, true, FaceQuality.HIGH, 42.0, FatigueState.YELLOW,
                    0.2, 0.9);
            assertNull(result.getIdentifiedPerson());
        }

        @Test
        @DisplayName("faceIdentities is empty")
        void faceIdentitiesIsEmpty() {
            List<FaceLandmarks> faces = List.of(faceWithQuality(FaceQuality.HIGH));
            PipelineResult result = new PipelineResult(faces, 0.25, true, FaceQuality.HIGH, 42.0, FatigueState.YELLOW,
                    0.2, 0.9);
            assertTrue(result.getFaceIdentities().isEmpty());
        }

        @Test
        @DisplayName("all basic fields are set correctly")
        void basicFieldsAreCorrect() {
            List<FaceLandmarks> faces = List.of(faceWithQuality(FaceQuality.MEDIUM));
            PipelineResult result = new PipelineResult(faces, 0.22, true, FaceQuality.MEDIUM, 55.5, FatigueState.RED,
                    0.19, 0.85);

            assertEquals(1, result.getDetectedFaces().size());
            assertEquals(0.22, result.getAverageEar(), 1e-9);
            assertTrue(result.isEarValid());
            assertEquals(FaceQuality.MEDIUM, result.getBestFaceQuality());
            assertEquals(55.5, result.getFatigueIndex(), 1e-9);
            assertEquals(FatigueState.RED, result.getFatigueState());
            assertEquals(0.19, result.getUsedThreshold(), 1e-9);
            assertEquals(0.85, result.getConfidence(), 1e-9);
            assertFalse(result.isNoFace());
        }
    }

    // ==================================================================
    // 3. 9-arg constructor (with person, no faceIdentities)
    // ==================================================================
    @Nested
    @DisplayName("9-arg constructor (with person)")
    class NineArgConstructor {

        @Test
        @DisplayName("identifiedPerson returns the provided person")
        void identifiedPersonReturnsProvidedPerson() {
            Person person = new Person("Alice");
            List<FaceLandmarks> faces = List.of(faceWithQuality(FaceQuality.HIGH));
            PipelineResult result = new PipelineResult(faces, 0.25, true, FaceQuality.HIGH, 30.0, FatigueState.NORMAL,
                    0.2, 0.9, person);

            assertEquals(person, result.getIdentifiedPerson());
        }

        @Test
        @DisplayName("faceIdentities is empty in 9-arg constructor")
        void faceIdentitiesIsEmpty() {
            Person person = new Person("Bob");
            List<FaceLandmarks> faces = List.of(faceWithQuality(FaceQuality.HIGH));
            PipelineResult result = new PipelineResult(faces, 0.25, true, FaceQuality.HIGH, 30.0, FatigueState.NORMAL,
                    0.2, 0.9, person);

            assertTrue(result.getFaceIdentities().isEmpty());
        }

        @Test
        @DisplayName("smoothedEar defaults to 0.0 in 9-arg constructor")
        void smoothedEarDefaultsToZero() {
            Person person = new Person("Charlie");
            List<FaceLandmarks> faces = List.of(faceWithQuality(FaceQuality.HIGH));
            PipelineResult result = new PipelineResult(faces, 0.25, true, FaceQuality.HIGH, 30.0, FatigueState.NORMAL,
                    0.2, 0.9, person);

            assertEquals(0.0, result.getSmoothedEar(), 1e-9);
        }
    }

    // ==================================================================
    // 4. 11-arg constructor (full constructor)
    // ==================================================================
    @Nested
    @DisplayName("11-arg constructor (full)")
    class ElevenArgConstructor {

        @Test
        @DisplayName("all fields are set correctly")
        void allFieldsSetCorrectly() {
            FaceLandmarks face1 = faceWithQuality(FaceQuality.HIGH);
            FaceLandmarks face2 = faceWithQuality(FaceQuality.LOW);
            List<FaceLandmarks> faces = List.of(face1, face2);

            Person person0 = new Person("Driver");
            Person person1 = new Person("Passenger");
            Map<Integer, Person> identities = new HashMap<>();
            identities.put(0, person0);
            identities.put(1, person1);

            PipelineResult result = fullResult(faces, 0.21, true, FaceQuality.HIGH, 67.8, FatigueState.RED, 0.18, 0.92,
                    0.19, person0, identities);

            assertEquals(2, result.getDetectedFaces().size());
            assertEquals(0.21, result.getAverageEar(), 1e-9);
            assertTrue(result.isEarValid());
            assertEquals(FaceQuality.HIGH, result.getBestFaceQuality());
            assertEquals(67.8, result.getFatigueIndex(), 1e-9);
            assertEquals(FatigueState.RED, result.getFatigueState());
            assertEquals(0.18, result.getUsedThreshold(), 1e-9);
            assertEquals(0.92, result.getConfidence(), 1e-9);
            assertEquals(0.19, result.getSmoothedEar(), 1e-9);
            assertFalse(result.isNoFace());
            assertEquals(person0, result.getIdentifiedPerson());
            assertEquals(2, result.getFaceIdentities().size());
        }

        @Test
        @DisplayName("faceIdentities map is preserved correctly")
        void faceIdentitiesPreserved() {
            Person p0 = new Person("A");
            Person p1 = new Person("B");
            Map<Integer, Person> identities = Map.of(0, p0, 1, p1);

            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    10.0, FatigueState.NORMAL, 0.2, 0.8, 0.18, p0, identities);

            assertEquals(p0, result.getIdentifiedPersonFor(0));
            assertEquals(p1, result.getIdentifiedPersonFor(1));
            assertNull(result.getIdentifiedPersonFor(2));
        }
    }

    // ==================================================================
    // 5. Null faces handling
    // ==================================================================
    @Nested
    @DisplayName("Null faces handling")
    class NullFacesHandling {

        @Test
        @DisplayName("null faces sets noFace to true")
        void nullFacesMeansNoFace() {
            PipelineResult result = fullResult(null, 0.0, false, FaceQuality.INVALID, 0.0, FatigueState.NORMAL, 0.0,
                    0.0, 0.0, null, null);
            assertTrue(result.isNoFace());
        }

        @Test
        @DisplayName("null faces returns empty list from getDetectedFaces (not null)")
        void nullFacesReturnsEmptyList() {
            PipelineResult result = fullResult(null, 0.0, false, FaceQuality.INVALID, 0.0, FatigueState.NORMAL, 0.0,
                    0.0, 0.0, null, null);
            assertNotNull(result.getDetectedFaces());
            assertTrue(result.getDetectedFaces().isEmpty());
        }

        @Test
        @DisplayName("empty faces list sets noFace to true")
        void emptyFacesMeansNoFace() {
            PipelineResult result = fullResult(Collections.emptyList(), 0.0, false, FaceQuality.INVALID, 0.0,
                    FatigueState.NORMAL, 0.0, 0.0, 0.0, null, null);
            assertTrue(result.isNoFace());
        }
    }

    // ==================================================================
    // 6. Null quality defaults
    // ==================================================================
    @Nested
    @DisplayName("Null quality and state defaults")
    class NullDefaults {

        @Test
        @DisplayName("null quality defaults to FaceQuality.INVALID")
        void nullQualityDefaultsToInvalid() {
            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, null, 10.0,
                    FatigueState.NORMAL, 0.2, 0.8, 0.0, null, null);
            assertEquals(FaceQuality.INVALID, result.getBestFaceQuality());
        }

        @Test
        @DisplayName("null state defaults to FatigueState.NORMAL")
        void nullStateDefaultsToNormal() {
            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    10.0, null, 0.2, 0.8, 0.0, null, null);
            assertEquals(FatigueState.NORMAL, result.getFatigueState());
        }
    }

    // ==================================================================
    // 7. getIdentifiedPerson() priority logic
    // ==================================================================
    @Nested
    @DisplayName("getIdentifiedPerson() priority")
    class IdentifiedPersonPriority {

        @Test
        @DisplayName("faceIdentities[0] takes priority over identifiedPerson field")
        void faceIdentitiesZeroTakesPriority() {
            Person fieldPerson = new Person("FieldPerson");
            Person mapPerson = new Person("MapPerson");
            Map<Integer, Person> identities = Map.of(0, mapPerson);

            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    10.0, FatigueState.NORMAL, 0.2, 0.8, 0.0, fieldPerson, identities);

            assertEquals(mapPerson, result.getIdentifiedPerson());
        }

        @Test
        @DisplayName("falls back to identifiedPerson field when faceIdentities has no key 0")
        void fallsBackToFieldPerson() {
            Person fieldPerson = new Person("FieldPerson");
            Person otherPerson = new Person("OtherPerson");
            Map<Integer, Person> identities = Map.of(1, otherPerson);

            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    10.0, FatigueState.NORMAL, 0.2, 0.8, 0.0, fieldPerson, identities);

            assertEquals(fieldPerson, result.getIdentifiedPerson());
        }

        @Test
        @DisplayName("returns null when both field and map have no person")
        void returnsNullWhenBothEmpty() {
            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    10.0, FatigueState.NORMAL, 0.2, 0.8, 0.0, null, null);

            assertNull(result.getIdentifiedPerson());
        }
    }

    // ==================================================================
    // 8. getBestFace() selection logic
    // ==================================================================
    @Nested
    @DisplayName("getBestFace() selection")
    class BestFaceSelection {

        @Test
        @DisplayName("selects face with HIGH quality over LOW quality")
        void selectsHighOverLow() {
            FaceLandmarks lowFace = faceWithQuality(FaceQuality.LOW);
            FaceLandmarks highFace = faceWithQuality(FaceQuality.HIGH);
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(lowFace);
            faces.add(highFace);

            PipelineResult result = fullResult(faces, 0.2, true, FaceQuality.HIGH, 10.0, FatigueState.NORMAL, 0.2, 0.8,
                    0.0, null, null);

            assertSame(highFace, result.getBestFace());
        }

        @Test
        @DisplayName("selects face with MEDIUM quality over INVALID quality")
        void selectsMediumOverInvalid() {
            FaceLandmarks invalidFace = faceWithQuality(FaceQuality.INVALID);
            FaceLandmarks mediumFace = faceWithQuality(FaceQuality.MEDIUM);
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(invalidFace);
            faces.add(mediumFace);

            PipelineResult result = fullResult(faces, 0.2, true, FaceQuality.MEDIUM, 10.0, FatigueState.NORMAL, 0.2,
                    0.8, 0.0, null, null);

            assertSame(mediumFace, result.getBestFace());
        }

        @Test
        @DisplayName("returns first face when all have same quality")
        void returnsFirstWhenSameQuality() {
            FaceLandmarks face1 = faceWithQuality(FaceQuality.MEDIUM);
            FaceLandmarks face2 = faceWithQuality(FaceQuality.MEDIUM);
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(face1);
            faces.add(face2);

            PipelineResult result = fullResult(faces, 0.2, true, FaceQuality.MEDIUM, 10.0, FatigueState.NORMAL, 0.2,
                    0.8, 0.0, null, null);

            // When ordinals are equal, max() returns the first encountered
            assertSame(face1, result.getBestFace());
        }

        @Test
        @DisplayName("returns null when no faces detected")
        void returnsNullWhenNoFaces() {
            PipelineResult result = fullResult(Collections.emptyList(), -1.0, false, FaceQuality.INVALID, 0.0,
                    FatigueState.NORMAL, 0.0, 0.0, 0.0, null, null);

            assertNull(result.getBestFace());
        }

        @Test
        @DisplayName("selects HIGH quality from a mix of all quality levels")
        void selectsHighFromAllLevels() {
            FaceLandmarks invalidFace = faceWithQuality(FaceQuality.INVALID);
            FaceLandmarks highFace = faceWithQuality(FaceQuality.HIGH);
            FaceLandmarks lowFace = faceWithQuality(FaceQuality.LOW);
            FaceLandmarks mediumFace = faceWithQuality(FaceQuality.MEDIUM);
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(invalidFace);
            faces.add(lowFace);
            faces.add(highFace);
            faces.add(mediumFace);

            PipelineResult result = fullResult(faces, 0.2, true, FaceQuality.HIGH, 10.0, FatigueState.NORMAL, 0.2, 0.8,
                    0.0, null, null);

            assertSame(highFace, result.getBestFace());
        }
    }

    // ==================================================================
    // 9. State check methods
    // ==================================================================
    @Nested
    @DisplayName("State check methods")
    class StateChecks {

        @Test
        @DisplayName("isRedState returns true for RED state")
        void isRedStateTrue() {
            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.15, true, FaceQuality.HIGH,
                    75.0, FatigueState.RED, 0.2, 0.9, 0.14, null, null);

            assertTrue(result.isRedState());
            assertFalse(result.isYellowState());
            assertFalse(result.isNormalState());
        }

        @Test
        @DisplayName("isYellowState returns true for YELLOW state")
        void isYellowStateTrue() {
            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    45.0, FatigueState.YELLOW, 0.2, 0.9, 0.18, null, null);

            assertFalse(result.isRedState());
            assertTrue(result.isYellowState());
            assertFalse(result.isNormalState());
        }

        @Test
        @DisplayName("isNormalState returns true for NORMAL state")
        void isNormalStateTrue() {
            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.25, true, FaceQuality.HIGH,
                    10.0, FatigueState.NORMAL, 0.2, 0.9, 0.23, null, null);

            assertFalse(result.isRedState());
            assertFalse(result.isYellowState());
            assertTrue(result.isNormalState());
        }
    }

    // ==================================================================
    // 10. Immutability of returned collections
    // ==================================================================
    @Nested
    @DisplayName("Immutability of returned collections")
    class Immutability {

        @Test
        @DisplayName("getDetectedFaces() returns an unmodifiable list")
        void detectedFacesUnmodifiable() {
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(faceWithQuality(FaceQuality.HIGH));
            PipelineResult result = fullResult(faces, 0.2, true, FaceQuality.HIGH, 10.0, FatigueState.NORMAL, 0.2, 0.8,
                    0.0, null, null);

            List<FaceLandmarks> returned = result.getDetectedFaces();
            assertThrows(UnsupportedOperationException.class, () -> returned.add(faceWithQuality(FaceQuality.LOW)));
        }

        @Test
        @DisplayName("getFaceIdentities() returns an unmodifiable map")
        void faceIdentitiesUnmodifiable() {
            Person person = new Person("Test");
            Map<Integer, Person> identities = new HashMap<>();
            identities.put(0, person);

            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    10.0, FatigueState.NORMAL, 0.2, 0.8, 0.0, person, identities);

            Map<Integer, Person> returned = result.getFaceIdentities();
            assertThrows(UnsupportedOperationException.class, () -> returned.put(1, new Person("Intruder")));
        }

        @Test
        @DisplayName("modifying original list after construction does not affect PipelineResult")
        void originalListModificationDoesNotAffectResult() {
            List<FaceLandmarks> faces = new ArrayList<>();
            faces.add(faceWithQuality(FaceQuality.HIGH));
            PipelineResult result = fullResult(faces, 0.2, true, FaceQuality.HIGH, 10.0, FatigueState.NORMAL, 0.2, 0.8,
                    0.0, null, null);

            // Modify the original list
            faces.add(faceWithQuality(FaceQuality.LOW));

            // PipelineResult should still have only 1 face (unmodifiable copy)
            assertEquals(1, result.getDetectedFaces().size());
        }

        @Test
        @DisplayName("modifying original map after construction does not affect PipelineResult")
        void originalMapModificationDoesNotAffectResult() {
            Person person = new Person("Original");
            Map<Integer, Person> identities = new HashMap<>();
            identities.put(0, person);

            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    10.0, FatigueState.NORMAL, 0.2, 0.8, 0.0, person, identities);

            // Modify the original map
            identities.put(1, new Person("Added"));

            // PipelineResult should still have only 1 entry
            assertEquals(1, result.getFaceIdentities().size());
        }
    }

    // ==================================================================
    // 11. toString()
    // ==================================================================
    @Nested
    @DisplayName("toString() output")
    class ToStringTests {

        @Test
        @DisplayName("toString contains face count")
        void toStringContainsFaceCount() {
            PipelineResult result = fullResult(
                    List.of(faceWithQuality(FaceQuality.HIGH), faceWithQuality(FaceQuality.LOW)), 0.2, true,
                    FaceQuality.HIGH, 42.0, FatigueState.YELLOW, 0.2, 0.8, 0.18, null, null);

            String str = result.toString();
            assertTrue(str.contains("faces=2"), "toString should contain face count");
        }

        @Test
        @DisplayName("toString contains quality info")
        void toStringContainsQuality() {
            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    42.0, FatigueState.YELLOW, 0.2, 0.8, 0.18, null, null);

            String str = result.toString();
            assertTrue(str.contains("HIGH"), "toString should contain quality name");
        }

        @Test
        @DisplayName("toString contains state label")
        void toStringContainsStateLabel() {
            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    42.0, FatigueState.YELLOW, 0.2, 0.8, 0.18, null, null);

            String str = result.toString();
            // FatigueState.YELLOW.getLabel() = "轻度疲劳"
            assertTrue(str.contains("轻度疲劳"), "toString should contain state label");
        }

        @Test
        @DisplayName("toString contains PipelineResult prefix")
        void toStringContainsClassName() {
            PipelineResult result = PipelineResult.noFace();
            String str = result.toString();
            assertTrue(str.startsWith("PipelineResult{"), "toString should start with class name");
        }
    }

    // ==================================================================
    // 12. getIdentifiedPersonFor()
    // ==================================================================
    @Nested
    @DisplayName("getIdentifiedPersonFor()")
    class IdentifiedPersonForIndex {

        @Test
        @DisplayName("returns correct person for valid index")
        void returnsCorrectPerson() {
            Person p0 = new Person("Driver");
            Person p1 = new Person("Passenger");
            Map<Integer, Person> identities = Map.of(0, p0, 1, p1);

            PipelineResult result = fullResult(
                    List.of(faceWithQuality(FaceQuality.HIGH), faceWithQuality(FaceQuality.MEDIUM)), 0.2, true,
                    FaceQuality.HIGH, 10.0, FatigueState.NORMAL, 0.2, 0.8, 0.0, p0, identities);

            assertEquals(p0, result.getIdentifiedPersonFor(0));
            assertEquals(p1, result.getIdentifiedPersonFor(1));
        }

        @Test
        @DisplayName("returns null for unknown index")
        void returnsNullForUnknownIndex() {
            Person p0 = new Person("Driver");
            Map<Integer, Person> identities = Map.of(0, p0);

            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    10.0, FatigueState.NORMAL, 0.2, 0.8, 0.0, p0, identities);

            assertNull(result.getIdentifiedPersonFor(5));
        }

        @Test
        @DisplayName("returns null when faceIdentities is empty")
        void returnsNullWhenIdentitiesEmpty() {
            PipelineResult result = fullResult(List.of(faceWithQuality(FaceQuality.HIGH)), 0.2, true, FaceQuality.HIGH,
                    10.0, FatigueState.NORMAL, 0.2, 0.8, 0.0, null, null);

            assertNull(result.getIdentifiedPersonFor(0));
        }
    }

    // ==================================================================
    // 13. empty() factory method
    // ==================================================================
    @Nested
    @DisplayName("empty() 空结果工厂")
    class EmptyFactoryTests {

        @Test
        @DisplayName("empty() 返回安全的空结果")
        void emptyFactoryReturnsDefaults() {
            PipelineResult r = PipelineResult.empty();
            assertNotNull(r);
            assertTrue(r.isNoFace());
            assertEquals(-1.0, r.getAverageEar());
            assertFalse(r.isEarValid());
            assertEquals(FaceQuality.INVALID, r.getBestFaceQuality());
            assertEquals(0.0, r.getFatigueIndex());
            assertEquals(FatigueState.NORMAL, r.getFatigueState());
            assertEquals(-1.0, r.getMar());
            assertEquals(0, r.getYawnCount());
            assertFalse(r.isYawning());
            assertNull(r.getHeadPose());
            assertNull(r.getGaze());
        }
    }

    // ==================================================================
    // 14. 17-arg constructor & new feature getters
    // ==================================================================
    @Nested
    @DisplayName("17-arg 完整构造 & 新增特征")
    class FullConstructorAndNewFeatures {

        private PipelineResult createFull(double[] headPose, double[] gaze) {
            return new PipelineResult(
                    List.of(faceWithQuality(FaceQuality.HIGH)),
                    0.25, true, FaceQuality.HIGH,
                    15.0, FatigueState.YELLOW, 0.22, 0.7,
                    0.23, null, null,
                    0.35, 3, true,
                    headPose, gaze,
                    0.12, 0.15);
        }

        @Test
        @DisplayName("MAR / yawnCount / isYawning getters")
        void marAndYawnGetters() {
            PipelineResult r = createFull(new double[]{10, -5, 2}, new double[]{0.3, -0.1});
            assertEquals(0.35, r.getMar(), 1e-10);
            assertEquals(3, r.getYawnCount());
            assertTrue(r.isYawning());
        }

        @Test
        @DisplayName("headPose 非空: getYaw/Pitch/Roll 返回正确值")
        void headPoseNonNull() {
            PipelineResult r = createFull(new double[]{15.0, -10.0, 5.0}, null);
            assertNotNull(r.getHeadPose());
            assertEquals(15.0, r.getHeadYaw(), 1e-10);
            assertEquals(-10.0, r.getHeadPitch(), 1e-10);
            assertEquals(5.0, r.getHeadRoll(), 1e-10);
        }

        @Test
        @DisplayName("headPose 为 null: getYaw/Pitch/Roll 返回 0")
        void headPoseNull() {
            PipelineResult r = createFull(null, null);
            assertNull(r.getHeadPose());
            assertEquals(0.0, r.getHeadYaw());
            assertEquals(0.0, r.getHeadPitch());
            assertEquals(0.0, r.getHeadRoll());
        }

        @Test
        @DisplayName("gaze 非空: getGazeX/Y 返回正确值")
        void gazeNonNull() {
            PipelineResult r = createFull(null, new double[]{0.5, -0.3});
            assertNotNull(r.getGaze());
            assertEquals(0.5, r.getGazeX(), 1e-10);
            assertEquals(-0.3, r.getGazeY(), 1e-10);
        }

        @Test
        @DisplayName("gaze 为 null: getGazeX/Y 返回 0")
        void gazeNull() {
            PipelineResult r = createFull(null, null);
            assertNull(r.getGaze());
            assertEquals(0.0, r.getGazeX());
            assertEquals(0.0, r.getGazeY());
        }

        @Test
        @DisplayName("browEyeDist getters")
        void browEyeDist() {
            PipelineResult r = createFull(null, null);
            assertEquals(0.12, r.getLeftBrowEyeDist(), 1e-10);
            assertEquals(0.15, r.getRightBrowEyeDist(), 1e-10);
        }

        @Test
        @DisplayName("isHeadTilted: headPose 为 null → false")
        void isHeadTiltedNull() {
            PipelineResult r = createFull(null, null);
            assertFalse(r.isHeadTilted(20.0, 15.0));
        }

        @Test
        @DisplayName("isHeadTilted: yaw 超过阈值 → true")
        void isHeadTiltedYawExceeds() {
            PipelineResult r = createFull(new double[]{25.0, 0.0, 0.0}, null);
            assertTrue(r.isHeadTilted(20.0, 15.0));
        }

        @Test
        @DisplayName("isHeadTilted: pitch 超过阈值 → true")
        void isHeadTiltedPitchExceeds() {
            PipelineResult r = createFull(new double[]{0.0, -20.0, 0.0}, null);
            assertTrue(r.isHeadTilted(20.0, 15.0));
        }

        @Test
        @DisplayName("isHeadTilted: 均未超阈值 → false")
        void isHeadTiltedWithinLimits() {
            PipelineResult r = createFull(new double[]{10.0, 5.0, 0.0}, null);
            assertFalse(r.isHeadTilted(20.0, 15.0));
        }

        @Test
        @DisplayName("toString 包含 pose 信息")
        void toStringWithPose() {
            PipelineResult r = createFull(new double[]{10.0, -5.0, 2.0}, null);
            String str = r.toString();
            assertTrue(str.contains("yaw=10.0"));
            assertTrue(str.contains("pitch=-5.0"));
            assertTrue(str.contains("mar="));
        }
    }
}
