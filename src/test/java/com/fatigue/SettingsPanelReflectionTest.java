package com.fatigue;

import com.fatigue.config.AppConfig;
import com.fatigue.controller.settings.AgentPanel;
import com.fatigue.controller.settings.AlarmPanel;
import com.fatigue.controller.settings.DemoPanel;
import com.fatigue.controller.settings.DetectionPanel;
import com.fatigue.controller.settings.NotificationPanel;
import com.fatigue.controller.settings.PanelSaveResult;
import com.fatigue.controller.settings.ProfilePanel;
import com.fatigue.controller.settings.SettingsPanel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import sun.misc.Unsafe;

import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

import java.lang.reflect.Field;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 设置面板反射测试 -- 通过 Unsafe 绕过 JavaFX 构造器，使用 Mockito 模拟控件，
 * 直接验证 loadFromConfig / saveToConfig 的核心逻辑。
 */
@DisplayName("设置面板反射测试")
@TestMethodOrder(OrderAnnotation.class)
class SettingsPanelReflectionTest {

    private static final Unsafe UNSAFE;
    private static final boolean javafxAvailable;

    static {
        try {
            Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            UNSAFE = (Unsafe) unsafeField.get(null);
        } catch (Exception e) {
            throw new RuntimeException("Unsafe 初始化失败", e);
        }
        boolean fx;
        try {
            new javafx.scene.control.Label("test");
            new javafx.scene.control.TextField();
            new javafx.scene.control.CheckBox();
            fx = true;
        } catch (Throwable t) {
            fx = false;
        }
        javafxAvailable = fx;
    }

    /** 若 JavaFX Toolkit 不可用则跳过当前测试 */
    private static void requireJavaFX() {
        Assumptions.assumeTrue(javafxAvailable, "JavaFX Toolkit 不可用，跳过");
    }

    @BeforeEach
    void ensureJavaFX() { requireJavaFX(); }

    /** 通过 Unsafe 创建实例，跳过构造器（避免 JavaFX Toolkit 依赖） */
    @SuppressWarnings("unchecked")
    private static <T> T allocateInstance(Class<T> clazz) throws Exception {
        return (T) UNSAFE.allocateInstance(clazz);
    }

    /** 通过反射设置私有字段 */
    private static void setField(Object target, String fieldName, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    /** 通过反射读取私有字段 */
    private static Object getField(Object target, String fieldName) throws Exception {
        Field f = target.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        return f.get(target);
    }

    /** 注入 JsonObject 到 AppConfig 的 config 字段 */
    private void injectAppConfig(JsonObject json) throws Exception {
        AppConfig cfg = AppConfig.getInstance();
        Field configField = AppConfig.class.getDeclaredField("config");
        configField.setAccessible(true);
        configField.set(cfg, json);
    }

    /** 构建含通知/窗口配置的 JSON */
    private JsonObject buildNotifConfig(boolean notifEnabled, String closeBehavior) {
        JsonObject root = new JsonObject();
        JsonObject notification = new JsonObject();
        notification.addProperty("enabled", notifEnabled);
        root.add("notification", notification);
        JsonObject window = new JsonObject();
        window.addProperty("closeBehavior", closeBehavior);
        root.add("window", window);
        return root;
    }

    /** 构建含演示模式配置的 JSON */
    private JsonObject buildDemoConfig(String source, String videoPath, boolean videoLoop) {
        JsonObject root = new JsonObject();
        JsonObject camera = new JsonObject();
        camera.addProperty("source", source);
        camera.addProperty("videoPath", videoPath);
        camera.addProperty("videoLoop", videoLoop);
        root.add("camera", camera);
        return root;
    }

    /** 构建含智能体配置的 JSON */
    private JsonObject buildAgentConfig(boolean enabled, String endpoint, String model) {
        JsonObject root = new JsonObject();
        JsonObject agent = new JsonObject();
        agent.addProperty("enabled", enabled);
        agent.addProperty("endpoint", endpoint);
        agent.addProperty("model", model);
        root.add("agent", agent);
        return root;
    }

    // ========== getCategoryName 测试 ==========

    @Nested
    @DisplayName("getCategoryName 分类名称")
    @TestMethodOrder(OrderAnnotation.class)
    class CategoryNameTests {

        @Test
        @Order(1)
        @DisplayName("NotificationPanel 返回「通知与窗口」")
        void notificationPanelName() throws Exception {
            NotificationPanel panel = allocateInstance(NotificationPanel.class);
            assertEquals("通知与窗口", panel.getCategoryName());
        }

        @Test
        @Order(2)
        @DisplayName("DemoPanel 返回「演示」")
        void demoPanelName() throws Exception {
            DemoPanel panel = allocateInstance(DemoPanel.class);
            assertEquals("演示", panel.getCategoryName());
        }

        @Test
        @Order(3)
        @DisplayName("AgentPanel 返回「云端智能体」")
        void agentPanelName() throws Exception {
            AgentPanel panel = allocateInstance(AgentPanel.class);
            assertEquals("云端智能体", panel.getCategoryName());
        }

        @Test
        @Order(4)
        @DisplayName("AlarmPanel 返回「报警音效」")
        void alarmPanelName() throws Exception {
            AlarmPanel panel = allocateInstance(AlarmPanel.class);
            assertEquals("报警音效", panel.getCategoryName());
        }

        @Test
        @Order(5)
        @DisplayName("DetectionPanel 返回「检测参数」")
        void detectionPanelName() throws Exception {
            DetectionPanel panel = allocateInstance(DetectionPanel.class);
            assertEquals("检测参数", panel.getCategoryName());
        }

        @Test
        @Order(6)
        @DisplayName("ProfilePanel 返回「个人档案」")
        void profilePanelName() throws Exception {
            ProfilePanel panel = allocateInstance(ProfilePanel.class);
            assertEquals("个人档案", panel.getCategoryName());
        }
    }

    // ========== NotificationPanel saveToConfig 测试 ==========

    @Nested
    @DisplayName("NotificationPanel saveToConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class NotificationSaveTests {

        @Test
        @Order(1)
        @DisplayName("保存通知启用状态与关闭行为：每次询问 -> ask")
        void saveAskBehavior() throws Exception {
            NotificationPanel panel = allocateInstance(NotificationPanel.class);

            CheckBox mockCheckBox = mock(CheckBox.class);
            when(mockCheckBox.isSelected()).thenReturn(true);
            setField(panel, "notificationEnabled", mockCheckBox);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            when(mockCombo.getValue()).thenReturn("每次询问");
            setField(panel, "closeBehaviorCombo", mockCombo);

            PanelSaveResult result = panel.saveToConfig();

            AppConfig cfg = AppConfig.getInstance();
            assertTrue(cfg.isNotificationEnabled());
            assertEquals("ask", cfg.getCloseBehavior());
            assertSame(PanelSaveResult.NONE, result);
        }

        @Test
        @Order(2)
        @DisplayName("保存关闭行为：最小化到托盘 -> minimize_to_tray")
        void saveMinimizeToTray() throws Exception {
            NotificationPanel panel = allocateInstance(NotificationPanel.class);

            CheckBox mockCheckBox = mock(CheckBox.class);
            when(mockCheckBox.isSelected()).thenReturn(false);
            setField(panel, "notificationEnabled", mockCheckBox);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            when(mockCombo.getValue()).thenReturn("最小化到托盘");
            setField(panel, "closeBehaviorCombo", mockCombo);

            panel.saveToConfig();

            AppConfig cfg = AppConfig.getInstance();
            assertFalse(cfg.isNotificationEnabled());
            assertEquals("minimize_to_tray", cfg.getCloseBehavior());
        }

        @Test
        @Order(3)
        @DisplayName("保存关闭行为：直接退出 -> exit")
        void saveExit() throws Exception {
            NotificationPanel panel = allocateInstance(NotificationPanel.class);

            CheckBox mockCheckBox = mock(CheckBox.class);
            when(mockCheckBox.isSelected()).thenReturn(true);
            setField(panel, "notificationEnabled", mockCheckBox);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            when(mockCombo.getValue()).thenReturn("直接退出");
            setField(panel, "closeBehaviorCombo", mockCombo);

            panel.saveToConfig();

            AppConfig cfg = AppConfig.getInstance();
            assertEquals("exit", cfg.getCloseBehavior());
        }
    }

    // ========== NotificationPanel loadFromConfig 测试 ==========

    @Nested
    @DisplayName("NotificationPanel loadFromConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class NotificationLoadTests {

        @Test
        @Order(1)
        @DisplayName("加载配置：ask -> 每次询问")
        void loadAskBehavior() throws Exception {
            injectAppConfig(buildNotifConfig(true, "ask"));

            NotificationPanel panel = allocateInstance(NotificationPanel.class);
            CheckBox mockCheckBox = mock(CheckBox.class);
            setField(panel, "notificationEnabled", mockCheckBox);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            setField(panel, "closeBehaviorCombo", mockCombo);

            panel.loadFromConfig();

            verify(mockCheckBox).setSelected(true);
            verify(mockCombo).setValue("每次询问");
        }

        @Test
        @Order(2)
        @DisplayName("加载配置：minimize_to_tray -> 最小化到托盘")
        void loadMinimizeToTray() throws Exception {
            injectAppConfig(buildNotifConfig(false, "minimize_to_tray"));

            NotificationPanel panel = allocateInstance(NotificationPanel.class);
            CheckBox mockCheckBox = mock(CheckBox.class);
            setField(panel, "notificationEnabled", mockCheckBox);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            setField(panel, "closeBehaviorCombo", mockCombo);

            panel.loadFromConfig();

            verify(mockCheckBox).setSelected(false);
            verify(mockCombo).setValue("最小化到托盘");
        }

        @Test
        @Order(3)
        @DisplayName("加载配置：exit -> 直接退出")
        void loadExit() throws Exception {
            injectAppConfig(buildNotifConfig(true, "exit"));

            NotificationPanel panel = allocateInstance(NotificationPanel.class);
            CheckBox mockCheckBox = mock(CheckBox.class);
            setField(panel, "notificationEnabled", mockCheckBox);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            setField(panel, "closeBehaviorCombo", mockCombo);

            panel.loadFromConfig();

            verify(mockCheckBox).setSelected(true);
            verify(mockCombo).setValue("直接退出");
        }
    }

    // ========== DemoPanel saveToConfig 测试 ==========

    @Nested
    @DisplayName("DemoPanel saveToConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class DemoSaveTests {

        @Test
        @Order(1)
        @DisplayName("保存数据源：视频文件 -> video")
        void saveVideoSource() throws Exception {
            DemoPanel panel = allocateInstance(DemoPanel.class);

            ComboBox<String> mockSourceCombo = mock(ComboBox.class);
            when(mockSourceCombo.getValue()).thenReturn("视频文件");
            setField(panel, "sourceCombo", mockSourceCombo);

            TextField mockPathField = mock(TextField.class);
            when(mockPathField.getText()).thenReturn("/tmp/test.mp4");
            setField(panel, "videoPathField", mockPathField);

            CheckBox mockLoop = mock(CheckBox.class);
            when(mockLoop.isSelected()).thenReturn(true);
            setField(panel, "videoLoop", mockLoop);

            PanelSaveResult result = panel.saveToConfig();

            AppConfig cfg = AppConfig.getInstance();
            assertEquals("video", cfg.getCameraSource());
            assertEquals("/tmp/test.mp4", cfg.getVideoPath());
            assertTrue(cfg.isVideoLoop());
            assertSame(PanelSaveResult.NONE, result);
        }

        @Test
        @Order(2)
        @DisplayName("保存数据源：摄像头（实时）-> camera")
        void saveCameraSource() throws Exception {
            DemoPanel panel = allocateInstance(DemoPanel.class);

            ComboBox<String> mockSourceCombo = mock(ComboBox.class);
            when(mockSourceCombo.getValue()).thenReturn("摄像头（实时）");
            setField(panel, "sourceCombo", mockSourceCombo);

            TextField mockPathField = mock(TextField.class);
            when(mockPathField.getText()).thenReturn("");
            setField(panel, "videoPathField", mockPathField);

            CheckBox mockLoop = mock(CheckBox.class);
            when(mockLoop.isSelected()).thenReturn(false);
            setField(panel, "videoLoop", mockLoop);

            panel.saveToConfig();

            AppConfig cfg = AppConfig.getInstance();
            assertEquals("camera", cfg.getCameraSource());
            assertFalse(cfg.isVideoLoop());
        }
    }

    // ========== DemoPanel loadFromConfig 测试 ==========

    @Nested
    @DisplayName("DemoPanel loadFromConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class DemoLoadTests {

        @Test
        @Order(1)
        @DisplayName("加载配置：camera 源 -> 摄像头（实时）")
        void loadCameraSource() throws Exception {
            injectAppConfig(buildDemoConfig("camera", "", true));

            DemoPanel panel = allocateInstance(DemoPanel.class);
            ComboBox<String> mockSourceCombo = mock(ComboBox.class);
            setField(panel, "sourceCombo", mockSourceCombo);

            TextField mockPathField = mock(TextField.class);
            setField(panel, "videoPathField", mockPathField);

            Label mockFileName = mock(Label.class);
            setField(panel, "videoFileName", mockFileName);

            CheckBox mockLoop = mock(CheckBox.class);
            setField(panel, "videoLoop", mockLoop);

            panel.loadFromConfig();

            verify(mockSourceCombo).setValue("摄像头（实时）");
            verify(mockPathField).setText("");
            verify(mockFileName).setText("未选择");
            verify(mockLoop).setSelected(true);
        }

        @Test
        @Order(2)
        @DisplayName("加载配置：video 源 -> 视频文件")
        void loadVideoSource() throws Exception {
            injectAppConfig(buildDemoConfig("video", "/data/demo.mp4", false));

            DemoPanel panel = allocateInstance(DemoPanel.class);
            ComboBox<String> mockSourceCombo = mock(ComboBox.class);
            setField(panel, "sourceCombo", mockSourceCombo);

            TextField mockPathField = mock(TextField.class);
            setField(panel, "videoPathField", mockPathField);

            Label mockFileName = mock(Label.class);
            setField(panel, "videoFileName", mockFileName);

            CheckBox mockLoop = mock(CheckBox.class);
            setField(panel, "videoLoop", mockLoop);

            panel.loadFromConfig();

            verify(mockSourceCombo).setValue("视频文件");
            verify(mockPathField).setText("/data/demo.mp4");
            verify(mockFileName).setText("demo.mp4");
            verify(mockLoop).setSelected(false);
        }
    }

    // ========== AgentPanel saveToConfig 测试 ==========

    @Nested
    @DisplayName("AgentPanel saveToConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class AgentSaveTests {

        @Test
        @Order(1)
        @DisplayName("保存智能体配置：配置变更时 agentConfigChanged = true")
        void saveWithChanges() throws Exception {
            // 先设置 AppConfig 为不同值
            injectAppConfig(buildAgentConfig(false, "https://old.api.com", "old-model"));

            AgentPanel panel = allocateInstance(AgentPanel.class);

            CheckBox mockEnabled = mock(CheckBox.class);
            when(mockEnabled.isSelected()).thenReturn(true);
            setField(panel, "agentEnabled", mockEnabled);

            TextField mockEndpoint = mock(TextField.class);
            when(mockEndpoint.getText()).thenReturn("https://new.api.com");
            setField(panel, "agentEndpoint", mockEndpoint);

            PasswordField mockApiKey = mock(PasswordField.class);
            when(mockApiKey.getText()).thenReturn("sk-new-key");
            setField(panel, "agentApiKey", mockApiKey);

            TextField mockModel = mock(TextField.class);
            when(mockModel.getText()).thenReturn("gpt-4");
            setField(panel, "agentModel", mockModel);

            PanelSaveResult result = panel.saveToConfig();

            assertFalse(result.modelPathChanged());
            assertTrue(result.agentConfigChanged());

            AppConfig cfg = AppConfig.getInstance();
            assertTrue(cfg.isAgentEnabled());
            assertEquals("https://new.api.com", cfg.getAgentEndpoint());
            assertEquals("gpt-4", cfg.getAgentModel());
        }

        @Test
        @Order(2)
        @DisplayName("保存智能体配置：配置未变更时 agentConfigChanged = false")
        void saveWithoutChanges() throws Exception {
            // 设置 AppConfig 与面板值一致
            injectAppConfig(buildAgentConfig(true, "https://api.test.com", "gpt-3.5-turbo"));

            AgentPanel panel = allocateInstance(AgentPanel.class);

            CheckBox mockEnabled = mock(CheckBox.class);
            when(mockEnabled.isSelected()).thenReturn(true);
            setField(panel, "agentEnabled", mockEnabled);

            TextField mockEndpoint = mock(TextField.class);
            when(mockEndpoint.getText()).thenReturn("https://api.test.com");
            setField(panel, "agentEndpoint", mockEndpoint);

            PasswordField mockApiKey = mock(PasswordField.class);
            when(mockApiKey.getText()).thenReturn("");
            setField(panel, "agentApiKey", mockApiKey);

            TextField mockModel = mock(TextField.class);
            when(mockModel.getText()).thenReturn("gpt-3.5-turbo");
            setField(panel, "agentModel", mockModel);

            PanelSaveResult result = panel.saveToConfig();

            assertFalse(result.modelPathChanged());
            assertFalse(result.agentConfigChanged());
        }
    }

    // ========== AgentPanel loadFromConfig 测试 ==========

    @Nested
    @DisplayName("AgentPanel loadFromConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class AgentLoadTests {

        @Test
        @Order(1)
        @DisplayName("加载配置：将 AppConfig 值写入控件")
        void loadAgentConfig() throws Exception {
            injectAppConfig(buildAgentConfig(true, "https://api.example.com", "qwen-turbo"));

            AgentPanel panel = allocateInstance(AgentPanel.class);
            CheckBox mockEnabled = mock(CheckBox.class);
            setField(panel, "agentEnabled", mockEnabled);

            TextField mockEndpoint = mock(TextField.class);
            setField(panel, "agentEndpoint", mockEndpoint);

            PasswordField mockApiKey = mock(PasswordField.class);
            setField(panel, "agentApiKey", mockApiKey);

            TextField mockModel = mock(TextField.class);
            setField(panel, "agentModel", mockModel);

            Label mockTestResult = mock(Label.class);
            setField(panel, "testConnResult", mockTestResult);

            panel.loadFromConfig();

            verify(mockEnabled).setSelected(true);
            verify(mockEndpoint).setText("https://api.example.com");
            verify(mockModel).setText("qwen-turbo");
            verify(mockTestResult).setText("");
        }
    }

    // ========== AlarmPanel saveToConfig 测试 ==========

    @Nested
    @DisplayName("AlarmPanel saveToConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class AlarmSaveTests {

        @Test
        @Order(1)
        @DisplayName("保存内置音效选择")
        void saveBuiltInSound() throws Exception {
            AlarmPanel panel = allocateInstance(AlarmPanel.class);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            when(mockCombo.getValue()).thenReturn("短促蜂鸣（默认）");
            setField(panel, "soundComboBox", mockCombo);

            TextField mockCustomField = mock(TextField.class);
            when(mockCustomField.getText()).thenReturn("");
            when(mockCustomField.getUserData()).thenReturn(null);
            setField(panel, "customAlarmField", mockCustomField);

            Map<String, String> builtInSounds = AppConfig.getBuiltInAlarmSounds();
            setField(panel, "builtInSounds", builtInSounds);

            PanelSaveResult result = panel.saveToConfig();

            AppConfig cfg = AppConfig.getInstance();
            assertEquals("audio/beep.wav", cfg.getAlarmSoundPath());
            assertEquals(-1.0, cfg.getAlarmTrimStart());
            assertEquals(-1.0, cfg.getAlarmTrimEnd());
            assertSame(PanelSaveResult.NONE, result);
        }

        @Test
        @Order(2)
        @DisplayName("保存自定义音效路径")
        void saveCustomSound() throws Exception {
            AlarmPanel panel = allocateInstance(AlarmPanel.class);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            when(mockCombo.getValue()).thenReturn("自定义...");
            setField(panel, "soundComboBox", mockCombo);

            TextField mockCustomField = mock(TextField.class);
            when(mockCustomField.getText()).thenReturn("/home/user/alarm.mp3");
            when(mockCustomField.getUserData()).thenReturn(null);
            setField(panel, "customAlarmField", mockCustomField);

            Map<String, String> builtInSounds = AppConfig.getBuiltInAlarmSounds();
            setField(panel, "builtInSounds", builtInSounds);

            panel.saveToConfig();

            AppConfig cfg = AppConfig.getInstance();
            assertEquals("/home/user/alarm.mp3", cfg.getAlarmSoundPath());
        }

        @Test
        @Order(3)
        @DisplayName("保存含截取数据的自定义音效")
        void saveCustomSoundWithTrim() throws Exception {
            AlarmPanel panel = allocateInstance(AlarmPanel.class);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            when(mockCombo.getValue()).thenReturn("自定义...");
            setField(panel, "soundComboBox", mockCombo);

            TextField mockCustomField = mock(TextField.class);
            when(mockCustomField.getText()).thenReturn("/home/user/long_alarm.mp3");
            when(mockCustomField.getUserData()).thenReturn(new double[]{1.5, 6.0});
            setField(panel, "customAlarmField", mockCustomField);

            Map<String, String> builtInSounds = AppConfig.getBuiltInAlarmSounds();
            setField(panel, "builtInSounds", builtInSounds);

            panel.saveToConfig();

            AppConfig cfg = AppConfig.getInstance();
            assertEquals("/home/user/long_alarm.mp3", cfg.getAlarmSoundPath());
            assertEquals(1.5, cfg.getAlarmTrimStart());
            assertEquals(6.0, cfg.getAlarmTrimEnd());
        }
    }

    // ========== AlarmPanel loadFromConfig 测试 ==========

    @Nested
    @DisplayName("AlarmPanel loadFromConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class AlarmLoadTests {

        @Test
        @Order(1)
        @DisplayName("加载内置音效配置")
        void loadBuiltInSound() throws Exception {
            JsonObject root = new JsonObject();
            JsonObject alarm = new JsonObject();
            alarm.addProperty("sound", "audio/beep.wav");
            root.add("alarm", alarm);
            injectAppConfig(root);

            AlarmPanel panel = allocateInstance(AlarmPanel.class);

            ComboBox<String> mockCombo = mock(ComboBox.class);
            setField(panel, "soundComboBox", mockCombo);

            TextField mockCustomField = mock(TextField.class);
            setField(panel, "customAlarmField", mockCustomField);

            Label mockCustomName = mock(Label.class);
            setField(panel, "customAlarmName", mockCustomName);

            Map<String, String> builtInSounds = AppConfig.getBuiltInAlarmSounds();
            setField(panel, "builtInSounds", builtInSounds);

            panel.loadFromConfig();

            verify(mockCombo).setValue("短促蜂鸣（默认）");
            verify(mockCustomField).setText("");
            verify(mockCustomName).setText("使用内置: 短促蜂鸣（默认）");
        }
    }

    // ========== DetectionPanel saveToConfig 测试 ==========

    @Nested
    @DisplayName("DetectionPanel saveToConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class DetectionSaveTests {

        private DetectionPanel createPanel(String modelPath, String initialPath,
                                           int camIdx, int brightness, boolean autoExp,
                                           double earThresh, int earFrames,
                                           int winSize, double yellow, double red,
                                           int faceTimeout) throws Exception {
            DetectionPanel panel = allocateInstance(DetectionPanel.class);

            TextField mockModelPath = mock(TextField.class);
            when(mockModelPath.getText()).thenReturn(modelPath);
            setField(panel, "modelPathField", mockModelPath);

            setField(panel, "initialModelPath", initialPath);

            Spinner<Integer> mockCamIdx = mock(Spinner.class);
            when(mockCamIdx.getValue()).thenReturn(camIdx);
            setField(panel, "cameraIndex", mockCamIdx);

            Slider mockBrightness = mock(Slider.class);
            when(mockBrightness.getValue()).thenReturn((double) brightness);
            setField(panel, "brightnessSlider", mockBrightness);

            CheckBox mockAutoExp = mock(CheckBox.class);
            when(mockAutoExp.isSelected()).thenReturn(autoExp);
            setField(panel, "autoExposure", mockAutoExp);

            Slider mockEarThresh = mock(Slider.class);
            when(mockEarThresh.getValue()).thenReturn(earThresh);
            setField(panel, "earThreshold", mockEarThresh);

            Spinner<Integer> mockEarFrames = mock(Spinner.class);
            when(mockEarFrames.getValue()).thenReturn(earFrames);
            setField(panel, "earClosedFrames", mockEarFrames);

            Spinner<Integer> mockWinSize = mock(Spinner.class);
            when(mockWinSize.getValue()).thenReturn(winSize);
            setField(panel, "windowSize", mockWinSize);

            Slider mockYellow = mock(Slider.class);
            when(mockYellow.getValue()).thenReturn(yellow);
            setField(panel, "fatigueYellow", mockYellow);

            Slider mockRed = mock(Slider.class);
            when(mockRed.getValue()).thenReturn(red);
            setField(panel, "fatigueRed", mockRed);

            Spinner<Integer> mockFaceTimeout = mock(Spinner.class);
            when(mockFaceTimeout.getValue()).thenReturn(faceTimeout);
            setField(panel, "faceLostTimeout", mockFaceTimeout);

            return panel;
        }

        @Test
        @Order(1)
        @DisplayName("保存检测参数：模型路径未变更")
        void saveNoModelChange() throws Exception {
            DetectionPanel panel = createPanel(
                    "models/face_mesh.onnx", "models/face_mesh.onnx",
                    0, 10, false,
                    0.25, 5, 60, 30.0, 60.0, 180);

            PanelSaveResult result = panel.saveToConfig();

            assertFalse(result.modelPathChanged());
            assertFalse(result.agentConfigChanged());

            AppConfig cfg = AppConfig.getInstance();
            assertEquals("models/face_mesh.onnx", cfg.getModelPath());
            assertEquals(0, cfg.getCameraIndex());
            assertEquals(0.25, cfg.getEarThreshold());
            assertEquals(5, cfg.getEarClosedFrames());
            assertEquals(60, cfg.getWindowSize());
            assertEquals(30.0, cfg.getFatigueYellow());
            assertEquals(60.0, cfg.getFatigueRed());
            assertEquals(180, cfg.getFaceLostTimeout());
        }

        @Test
        @Order(2)
        @DisplayName("保存检测参数：模型路径变更 -> modelPathChanged = true")
        void saveModelChanged() throws Exception {
            DetectionPanel panel = createPanel(
                    "/new/path/custom_model.onnx", "models/face_mesh.onnx",
                    1, -20, true,
                    0.30, 8, 90, 25.0, 50.0, 120);

            PanelSaveResult result = panel.saveToConfig();

            assertTrue(result.modelPathChanged());

            AppConfig cfg = AppConfig.getInstance();
            assertEquals("/new/path/custom_model.onnx", cfg.getModelPath());
            assertEquals(1, cfg.getCameraIndex());
            assertTrue(cfg.isAutoExposureEnabled());
            assertEquals(0.30, cfg.getEarThreshold());
        }

        @Test
        @Order(3)
        @DisplayName("保存检测参数：空模型路径不触发 modelChanged")
        void saveEmptyModelPath() throws Exception {
            DetectionPanel panel = createPanel(
                    "", "models/face_mesh.onnx",
                    0, 0, false,
                    0.20, 3, 45, 30.0, 60.0, 180);

            PanelSaveResult result = panel.saveToConfig();

            assertFalse(result.modelPathChanged());
        }
    }

    // ========== DetectionPanel loadFromConfig 测试 ==========

    @Nested
    @DisplayName("DetectionPanel loadFromConfig 逻辑")
    @TestMethodOrder(OrderAnnotation.class)
    class DetectionLoadTests {

        @Test
        @Order(1)
        @DisplayName("加载检测参数到控件")
        void loadDetectionConfig() throws Exception {
            JsonObject root = new JsonObject();

            JsonObject model = new JsonObject();
            model.addProperty("path", "models/face_mesh.onnx");
            root.add("model", model);

            JsonObject camera = new JsonObject();
            camera.addProperty("index", 2);
            camera.addProperty("brightness", -10);
            camera.addProperty("autoExposure", true);
            root.add("camera", camera);

            JsonObject ear = new JsonObject();
            ear.addProperty("threshold", 0.22);
            ear.addProperty("closedFrames", 4);
            root.add("ear", ear);

            JsonObject window = new JsonObject();
            window.addProperty("size", 50);
            root.add("window", window);

            JsonObject fatigue = new JsonObject();
            fatigue.addProperty("yellow", 28.0);
            fatigue.addProperty("red", 55.0);
            root.add("fatigue", fatigue);

            JsonObject face = new JsonObject();
            face.addProperty("lostTimeout", 150);
            root.add("face", face);

            injectAppConfig(root);

            DetectionPanel panel = allocateInstance(DetectionPanel.class);

            TextField mockModelPath = mock(TextField.class);
            setField(panel, "modelPathField", mockModelPath);

            Label mockModelFileName = mock(Label.class);
            setField(panel, "modelFileName", mockModelFileName);

            Spinner<Integer> mockCamIdx = mock(Spinner.class);
            setField(panel, "cameraIndex", mockCamIdx);

            Slider mockBrightness = mock(Slider.class);
            setField(panel, "brightnessSlider", mockBrightness);

            Label mockBrightnessVal = mock(Label.class);
            setField(panel, "brightnessVal", mockBrightnessVal);

            CheckBox mockAutoExp = mock(CheckBox.class);
            setField(panel, "autoExposure", mockAutoExp);

            // brightnessBox 需要是 HBox mock 或 null — 使用 mock
            javafx.scene.layout.HBox mockBrightnessBox = mock(javafx.scene.layout.HBox.class);
            setField(panel, "brightnessBox", mockBrightnessBox);

            Slider mockEarThresh = mock(Slider.class);
            setField(panel, "earThreshold", mockEarThresh);

            Label mockEarThreshVal = mock(Label.class);
            setField(panel, "earThresholdVal", mockEarThreshVal);

            Spinner<Integer> mockEarFrames = mock(Spinner.class);
            setField(panel, "earClosedFrames", mockEarFrames);

            Spinner<Integer> mockWinSize = mock(Spinner.class);
            setField(panel, "windowSize", mockWinSize);

            Slider mockYellow = mock(Slider.class);
            setField(panel, "fatigueYellow", mockYellow);

            Label mockYellowVal = mock(Label.class);
            setField(panel, "yellowVal", mockYellowVal);

            Slider mockRed = mock(Slider.class);
            setField(panel, "fatigueRed", mockRed);

            Label mockRedVal = mock(Label.class);
            setField(panel, "redVal", mockRedVal);

            Spinner<Integer> mockFaceTimeout = mock(Spinner.class);
            setField(panel, "faceLostTimeout", mockFaceTimeout);

            panel.loadFromConfig();

            // 验证 initialModelPath 被设置
            assertEquals("models/face_mesh.onnx", getField(panel, "initialModelPath"));

            verify(mockModelPath).setText("models/face_mesh.onnx");
            verify(mockModelFileName).setText("face_mesh.onnx");
            verify(mockAutoExp).setSelected(true);
            verify(mockBrightnessBox).setOpacity(0.5);
        }
    }

    // ========== ProfilePanel saveToConfig / loadFromConfig 测试 ==========

    @Nested
    @DisplayName("ProfilePanel saveToConfig/loadFromConfig 无操作")
    @TestMethodOrder(OrderAnnotation.class)
    class ProfilePanelTests {

        @Test
        @Order(1)
        @DisplayName("saveToConfig 返回 PanelSaveResult.NONE")
        void saveReturnsNone() throws Exception {
            ProfilePanel panel = allocateInstance(ProfilePanel.class);
            PanelSaveResult result = panel.saveToConfig();
            assertSame(PanelSaveResult.NONE, result);
        }

        @Test
        @Order(2)
        @DisplayName("loadFromConfig 不抛异常")
        void loadNoException() throws Exception {
            ProfilePanel panel = allocateInstance(ProfilePanel.class);
            assertDoesNotThrow(panel::loadFromConfig);
        }
    }

    // ========== SettingsPanel 接口完整性 ==========

    @Nested
    @DisplayName("所有面板均实现 SettingsPanel 接口")
    @TestMethodOrder(OrderAnnotation.class)
    class InterfaceCompleteness {

        @Test
        @Order(1)
        @DisplayName("NotificationPanel 实现 SettingsPanel")
        void notifImplements() {
            assertTrue(SettingsPanel.class.isAssignableFrom(NotificationPanel.class));
        }

        @Test
        @Order(2)
        @DisplayName("DemoPanel 实现 SettingsPanel")
        void demoImplements() {
            assertTrue(SettingsPanel.class.isAssignableFrom(DemoPanel.class));
        }

        @Test
        @Order(3)
        @DisplayName("AgentPanel 实现 SettingsPanel")
        void agentImplements() {
            assertTrue(SettingsPanel.class.isAssignableFrom(AgentPanel.class));
        }

        @Test
        @Order(4)
        @DisplayName("AlarmPanel 实现 SettingsPanel")
        void alarmImplements() {
            assertTrue(SettingsPanel.class.isAssignableFrom(AlarmPanel.class));
        }

        @Test
        @Order(5)
        @DisplayName("DetectionPanel 实现 SettingsPanel")
        void detectionImplements() {
            assertTrue(SettingsPanel.class.isAssignableFrom(DetectionPanel.class));
        }

        @Test
        @Order(6)
        @DisplayName("ProfilePanel 实现 SettingsPanel")
        void profileImplements() {
            assertTrue(SettingsPanel.class.isAssignableFrom(ProfilePanel.class));
        }
    }
}
