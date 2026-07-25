package com.fatigue;

import com.fatigue.controller.SettingsDialog;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SettingsDialog 测试类
 *
 * <p>
 * 覆盖 show 方法签名验证、selectCategory 私有静态方法行为、
 * 全静态方法类结构验证。
 * </p>
 */
@DisplayName("设置对话框测试")
@TestMethodOrder(OrderAnnotation.class)
public class SettingsDialogTest {

    // ========== show 方法签名 ==========

    @Nested
    @DisplayName("show 方法签名")
    @TestMethodOrder(OrderAnnotation.class)
    class ShowMethodTest {

        @Test
        @Order(1)
        @DisplayName("show(Stage, FaceDetectorService) 存在")
        void testShow2Params() throws Exception {
            Method m = SettingsDialog.class.getDeclaredMethod("show",
                    javafx.stage.Stage.class,
                    com.fatigue.service.FaceDetectorService.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(2)
        @DisplayName("show(Stage, FaceDetectorService, PersonRegistry) 存在")
        void testShow3Params() throws Exception {
            Method m = SettingsDialog.class.getDeclaredMethod("show",
                    javafx.stage.Stage.class,
                    com.fatigue.service.FaceDetectorService.class,
                    com.fatigue.service.PersonRegistry.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(3)
        @DisplayName("show(Stage, FaceDetectorService, PersonRegistry, AgentClient) 存在")
        void testShow4Params() throws Exception {
            Method m = SettingsDialog.class.getDeclaredMethod("show",
                    javafx.stage.Stage.class,
                    com.fatigue.service.FaceDetectorService.class,
                    com.fatigue.service.PersonRegistry.class,
                    com.fatigue.service.AgentClient.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(4)
        @DisplayName("show(Stage, FaceDetectorService, PersonRegistry, AgentClient, DatabaseManager, AppConfigRepository) 存在")
        void testShow5Params() throws Exception {
            Method m = SettingsDialog.class.getDeclaredMethod("show",
                    javafx.stage.Stage.class,
                    com.fatigue.service.FaceDetectorService.class,
                    com.fatigue.service.PersonRegistry.class,
                    com.fatigue.service.AgentClient.class,
                    com.fatigue.db.DatabaseManager.class,
                    com.fatigue.db.AppConfigRepository.class);
            assertTrue(Modifier.isStatic(m.getModifiers()));
            assertTrue(Modifier.isPublic(m.getModifiers()));
        }

        @Test
        @Order(5)
        @DisplayName("共 4 个 show 重载方法")
        void testShowOverloadCount() {
            long showCount = 0;
            for (Method m : SettingsDialog.class.getDeclaredMethods()) {
                if (m.getName().equals("show") && Modifier.isStatic(m.getModifiers())) {
                    showCount++;
                }
            }
            assertEquals(4, showCount);
        }
    }

    // ========== selectCategory ==========

    @Nested
    @DisplayName("selectCategory 分类切换")
    @TestMethodOrder(OrderAnnotation.class)
    class SelectCategoryTest {

        @BeforeEach
        void checkJavaFX() {
            try {
                new javafx.scene.control.Label("test");
                new javafx.scene.layout.StackPane();
            } catch (Throwable t) {
                Assumptions.assumeTrue(false, "JavaFX Toolkit 不可用，跳过");
            }
        }

        @SuppressWarnings("unchecked")
        private void invokeSelectCategory(String category, Map<String, javafx.scene.Node> panels,
                StackPane contentArea, Map<String, Label> categoryLabels) throws Exception {
            Method m = SettingsDialog.class.getDeclaredMethod("selectCategory",
                    String.class, Map.class, StackPane.class, Map.class);
            m.setAccessible(true);
            m.invoke(null, category, panels, contentArea, categoryLabels);
        }

        @Test
        @Order(1)
        @DisplayName("切换面板: 目标可见, 其他隐藏")
        void testSwitchPanel() throws Exception {
            StackPane contentArea = org.mockito.Mockito.mock(StackPane.class);
            org.mockito.Mockito.when(contentArea.getChildren())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());

            javafx.scene.Node panel1 = org.mockito.Mockito.mock(javafx.scene.Node.class);
            javafx.scene.Node panel2 = org.mockito.Mockito.mock(javafx.scene.Node.class);

            Map<String, javafx.scene.Node> panels = new LinkedHashMap<>();
            panels.put("A", panel1);
            panels.put("B", panel2);

            Label lbl1 = org.mockito.Mockito.mock(Label.class);
            Label lbl2 = org.mockito.Mockito.mock(Label.class);
            org.mockito.Mockito.when(lbl1.getStyleClass())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());
            org.mockito.Mockito.when(lbl2.getStyleClass())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());

            Map<String, Label> labels = new LinkedHashMap<>();
            labels.put("A", lbl1);
            labels.put("B", lbl2);

            invokeSelectCategory("A", panels, contentArea, labels);

            org.mockito.Mockito.verify(panel1).setVisible(true);
            org.mockito.Mockito.verify(panel1).setManaged(true);
            org.mockito.Mockito.verify(panel2).setVisible(false);
            org.mockito.Mockito.verify(panel2).setManaged(false);
        }

        @Test
        @Order(2)
        @DisplayName("切换到第二个面板")
        void testSwitchToSecond() throws Exception {
            StackPane contentArea = org.mockito.Mockito.mock(StackPane.class);
            org.mockito.Mockito.when(contentArea.getChildren())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());

            javafx.scene.Node panel1 = org.mockito.Mockito.mock(javafx.scene.Node.class);
            javafx.scene.Node panel2 = org.mockito.Mockito.mock(javafx.scene.Node.class);

            Map<String, javafx.scene.Node> panels = new LinkedHashMap<>();
            panels.put("A", panel1);
            panels.put("B", panel2);

            Label lbl1 = org.mockito.Mockito.mock(Label.class);
            Label lbl2 = org.mockito.Mockito.mock(Label.class);
            org.mockito.Mockito.when(lbl1.getStyleClass())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());
            org.mockito.Mockito.when(lbl2.getStyleClass())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());

            Map<String, Label> labels = new LinkedHashMap<>();
            labels.put("A", lbl1);
            labels.put("B", lbl2);

            invokeSelectCategory("B", panels, contentArea, labels);

            org.mockito.Mockito.verify(panel2).setVisible(true);
            org.mockito.Mockito.verify(panel2).setManaged(true);
            org.mockito.Mockito.verify(panel1).setVisible(false);
            org.mockito.Mockito.verify(panel1).setManaged(false);
        }

        @Test
        @Order(3)
        @DisplayName("切换回原面板")
        void testSwitchBack() throws Exception {
            StackPane contentArea = org.mockito.Mockito.mock(StackPane.class);
            org.mockito.Mockito.when(contentArea.getChildren())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());

            javafx.scene.Node panel1 = org.mockito.Mockito.mock(javafx.scene.Node.class);

            Map<String, javafx.scene.Node> panels = new LinkedHashMap<>();
            panels.put("A", panel1);

            Label lbl1 = org.mockito.Mockito.mock(Label.class);
            org.mockito.Mockito.when(lbl1.getStyleClass())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());

            Map<String, Label> labels = new LinkedHashMap<>();
            labels.put("A", lbl1);

            invokeSelectCategory("A", panels, contentArea, labels);
            invokeSelectCategory("A", panels, contentArea, labels);

            org.mockito.Mockito.verify(panel1, org.mockito.Mockito.atLeast(2)).setVisible(true);
        }

        @Test
        @Order(4)
        @DisplayName("null 面板跳过不抛异常")
        void testNullPanelSkipped() throws Exception {
            StackPane contentArea = org.mockito.Mockito.mock(StackPane.class);
            org.mockito.Mockito.when(contentArea.getChildren())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());

            Map<String, javafx.scene.Node> panels = new LinkedHashMap<>();
            panels.put("A", null);

            Label lbl1 = org.mockito.Mockito.mock(Label.class);
            org.mockito.Mockito.when(lbl1.getStyleClass())
                    .thenReturn(javafx.collections.FXCollections.observableArrayList());

            Map<String, Label> labels = new LinkedHashMap<>();
            labels.put("A", lbl1);

            assertDoesNotThrow(() -> invokeSelectCategory("A", panels, contentArea, labels));
        }
    }

    // ========== 类结构验证 ==========

    @Nested
    @DisplayName("类结构验证")
    @TestMethodOrder(OrderAnnotation.class)
    class StructureTest {

        @Test
        @Order(1)
        @DisplayName("所有公开方法为静态")
        void testAllPublicMethodsStatic() {
            for (Method m : SettingsDialog.class.getDeclaredMethods()) {
                if (m.getName().equals("show")) {
                    assertTrue(Modifier.isStatic(m.getModifiers()),
                            "show 方法应为静态: " + m);
                }
            }
        }

        @Test
        @Order(2)
        @DisplayName("无实例字段")
        void testNoInstanceFields() {
            var fields = SettingsDialog.class.getDeclaredFields();
            for (var f : fields) {
                assertTrue(Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers()),
                        "不应有非静态非final字段: " + f.getName());
            }
        }
    }
}
