package com.fatigue.controller;

import com.fatigue.Launcher;
import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FatigueState;
import com.fatigue.service.*;
import com.fatigue.service.alarm.AlarmService;
import com.fatigue.service.alarm.SoundAlarmHandler;
import com.fatigue.service.lifecycle.ServiceRegistry;
import com.fatigue.service.pipeline.DetectionPipeline;
import com.fatigue.service.pipeline.PipelineResult;
import com.fatigue.db.DatabaseManager;
import com.fatigue.db.AppConfigRepository;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.util.FrameConverter;
import com.fatigue.util.ModelFileManager;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.net.URL;
import java.util.Collections;
import java.util.List;
import java.util.ResourceBundle;

/**
 * 主控制器 — 视频帧处理、事件分发、UI 绑定
 *
 * <p>
 * 这是整个应用的"中枢"，连接 Service 层和 JavaFX UI。 摄像头每一帧的数据流经过这里：
 * 
 * <pre>
 *   CameraService (Frame)
 *       ↓ onFrame 回调
 *   FrameConverter (Frame → JavaFX Image)
 *       ↓
 *   FaceDetectorService (Frame → FaceLandmarks)
 *       ↓
 *   EarCalculator (FaceLandmarks → EAR 值)
 *       ↓
 *   FatigueJudge (EAR → fatigueIndex + FatigueState)
 *       ↓
 *   UI 更新（Platform.runLater）
 * </pre>
 * </p>
 *
 * <p>
 * 【樊】此类是你负责的核心文件。所有 UI 组件的绑定和更新都在这里。
 * </p>
 * <p>
 * 【注意】UI 更新必须通过 Platform.runLater()，因为摄像头回调在非 UI 线程。
 * </p>
 */
public class MainController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(MainController.class);

    // ========== FXML 绑定的 UI 组件（与 main.fxml 中的 fx:id 对应） ==========

    /** 摄像头画面显示区域 */
    @FXML
    private ImageView videoView;

    /** 关键点绘制叠加层（在视频画面上方） */
    @FXML
    private StackPane videoPane;

    /** 关键点绘制画布（覆盖在视频画面上） */
    @FXML
    private Canvas landmarkCanvas;

    /** 主题切换按钮 */
    @FXML
    private Button themeButton;

    /** "开始监测" / "停止监测" 按钮 */
    @FXML
    private Button toggleButton;

    /** 齿轮设置按钮 */
    @FXML
    private Button settingsButton;

    /** 实时帧率显示 */
    @FXML
    private Label fpsLabel;

    /** 摄像头状态指示灯 */
    @FXML
    private Circle statusIndicator;

    /** 右侧面板人脸计数徽标 */
    @FXML
    private Label faceCountBadge;

    /** 运行时长标签 */
    @FXML
    private Label timeLabel;

    /** 底部分辨率标签 */
    @FXML
    private Label resolutionLabel;

    /** 底部模型状态标签 */
    @FXML
    private Label modelLabel;

    /** 网络状态指示灯 */
    @FXML
    private Circle networkDot;

    /** 网络状态标签 */
    @FXML
    private Label networkLabel;

    /** 多脸监测列表容器（ScrollPane 内的 VBox） */
    @FXML
    private VBox faceListPane;

    /** 智能体建议栏容器 */
    @FXML
    private HBox agentAdviceBar;

    /** 智能体建议文本标签 */
    @FXML
    private Label agentAdviceLabel;

    /** 智能体"正在思考"进度指示器 */
    @FXML
    private javafx.scene.control.ProgressIndicator agentThinkingIndicator;

    /** 智能体建议栏关闭按钮 */
    @FXML
    private javafx.scene.control.Button agentCloseBtn;

    // ========== 服务实例 ==========

    /** OCP: 服务注册表 — 统一管理所有服务的生命周期 */
    private final ServiceRegistry serviceRegistry = new ServiceRegistry();

    private final CameraService cameraService = new CameraService();
    private final VideoFileService videoFileService = new VideoFileService();
    private FrameSource activeSource;
    private FaceDetectorService faceDetectorService;
    private final EarCalculator earCalculator = new EarCalculator();
    private final FatigueJudge fatigueJudge = new FatigueJudge();
    private final FrameConverter frameConverter = new FrameConverter();
    private final AutoExposureService autoExposureService = new AutoExposureService();
    private DetectionPipeline detectionPipeline;
    private FrameProcessingService frameProcessingService;
    private AlarmService alarmService;
    private DemoService demoService;
    private SessionService sessionService;
    private DatabaseManager dbManager;

    // ========== 提取后的独立组件 ==========

    /** 视频渲染器 - 眼部关键点叠加层绘制 */
    private VideoRenderer videoRenderer;

    /** 多脸监测卡片列表管理器 */
    private FaceCardManager faceCardManager;

    /** 网络状态监测器 */
    private NetworkMonitor networkMonitor;

    /** 智能体建议显示器 */
    private AgentAdvisor agentAdvisor;

    // ========== 运行时状态 ==========

    /** 人脸识别服务（可选） */
    private FaceRecognitionService faceRecognitionService;

    /** 人脸注册管理（可选） */
    private PersonRegistry personRegistry;

    // ========== 运行时状态 ==========

    /** 帧率计算 */
    private long lastFpsTime = System.currentTimeMillis();
    private int fpsFrameCount = 0;

    /** 监测开始时间 */
    private long monitorStartTime = 0;

    /** 演示模式复用画布 */
    private Canvas demoCanvas;

    /** 运行时长定时器（每秒更新 timeLabel） */
    private Timeline timerTimeline;

    /** 最新一帧的人脸关键点数据（供智能体回调使用，避免 emptyList 导致智能体永不触发） */
    private volatile List<com.fatigue.model.FaceLandmarks> latestFaces = java.util.Collections.emptyList();

    /** 水下波纹动画 */
    private Timeline waveTimeline;
    private Canvas waveCanvas;
    private double wavePhase = 0;

    /** 云端智能体客户端 */
    private AgentClient agentClient;

    /** 【Issue #5 修复】当前是否处于演示模式（无摄像头时自动生成模拟数据） */
    private boolean demoMode = false;

    /** 遮挡提示标签（视频区域叠加层） */
    @FXML
    private Label occlusionHintLabel;

    /** 视频文件选择按钮 */
    @FXML
    private Button videoFileButton;

    /** 底部状态栏数据源模式标签 */
    @FXML
    private Label sourceModeLabel;

    /**
     * FXML 初始化回调 — 在所有 @FXML 字段注入后自动调用。
     */
    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // 初始化流程：
        // 1. 加载配置
        AppConfig.getInstance().load();

        // 2. 初始化人脸检测器
        faceDetectorService = new FaceDetectorService();
        faceDetectorService.init(); // 加载 ONNX 模型和 Haar 级联

        detectionPipeline = new DetectionPipeline(faceDetectorService, earCalculator, fatigueJudge,
                autoExposureService);
        frameProcessingService = new FrameProcessingService(detectionPipeline, autoExposureService);
        logger.info("DetectionPipeline + FrameProcessingService 已初始化");

        // 2.2 初始化数据库 + 人脸识别（可选，不影响核心功能）
        initDatabaseAndRecognition(faceDetectorService);

        // 3. 初始化告警服务（OCP: 使用新的 AlarmService + SoundAlarmHandler）
        alarmService = new AlarmService();
        alarmService.addHandler(new SoundAlarmHandler());
        alarmService.setOnRedTrigger(() -> {
            if (AppConfig.getInstance().isNotificationEnabled()) {
                NotificationPopup.show("疲劳警告！", "检测到严重疲劳状态，请立即休息！", FatigueState.RED);
            }
            // 调用云端智能体获取建议
            if (agentClient != null && agentClient.isEnabled()) {
                List<FaceLandmarks> currentFaces = demoMode
                        ? demoService.processFrame().getFaces()
                        : latestFaces;
                if (!currentFaces.isEmpty()) {
                    double avgEar = earCalculator.calculateAverageEar(currentFaces.get(0));
                    double fatigueIndex = faceCardManager.getFaceFatigueIndex(currentFaces.get(0).getFaceId());
                    String context = agentClient.buildContext(avgEar, fatigueIndex, "RED", null);
                    agentClient.getAdviceAsync(context);
                }
            }
        });
        serviceRegistry.register("alarmService", alarmService);

        // 3.1 初始化演示服务
        demoService = new DemoService(earCalculator, fatigueJudge);

        // 4. 初始化 UI 状态
        timeLabel.setText("运行时长: 00:00");
        statusIndicator.setFill(Color.web("#B0B0C8"));
        if (faceCountBadge != null) {
            faceCountBadge.setText("0");
        }

        // 5. 关键点画布鼠标穿透（不拦截点击事件），尺寸跟随父容器动态缩放
        landmarkCanvas.setMouseTransparent(true);
        // 显式确保 Canvas 在 ImageView 之上（防止高频 setImage 时硬件渲染穿透）
        landmarkCanvas.toFront();
        // 画布尺寸绑定到 videoPane，跟随窗口缩放
        videoPane.widthProperty().addListener((obs, oldVal, newVal) -> {
            landmarkCanvas.setWidth(newVal.doubleValue());
            videoView.setFitWidth(newVal.doubleValue());
            if (waveCanvas != null) waveCanvas.setWidth(newVal.doubleValue());
        });
        videoPane.heightProperty().addListener((obs, oldVal, newVal) -> {
            landmarkCanvas.setHeight(newVal.doubleValue());
            videoView.setFitHeight(newVal.doubleValue());
            if (waveCanvas != null) waveCanvas.setHeight(newVal.doubleValue());
        });

        // 5.1 设置视频文件按钮 tooltip
        if (videoFileButton != null) {
            javafx.scene.control.Tooltip tip = new javafx.scene.control.Tooltip("选择视频文件进行离线演示");
            javafx.scene.control.Tooltip.install(videoFileButton, tip);
        }

        // 6. 注册帧回调 — 这是整个数据流的入口
        cameraService.setFrameCallback(this::processFrame);
        videoFileService.setFrameCallback(this::processFrame);

        // 6.1 根据配置选择数据源
        String source = AppConfig.getInstance().getCameraSource();
        if ("video".equals(source)) {
            activeSource = videoFileService;
            videoFileService.setLoop(AppConfig.getInstance().isVideoLoop());
            String videoPath = AppConfig.getInstance().getVideoPath();
            if (videoPath != null && !videoPath.isEmpty()) {
                File videoFile = new File(videoPath);
                if (videoFile.exists()) {
                    try {
                        videoFileService.loadFile(videoFile);
                    } catch (Exception e) {
                        logger.error("预加载视频失败", e);
                        activeSource = cameraService;
                    }
                }
            }
        } else {
            activeSource = cameraService;
        }

        // 7. 运行时长定时器 — 每秒更新 timeLabel
        timerTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (monitorStartTime > 0) {
                long elapsed = (System.currentTimeMillis() - monitorStartTime) / 1000;
                long minutes = elapsed / 60;
                long seconds = elapsed % 60;
                timeLabel.setText(String.format("运行时长: %02d:%02d", minutes, seconds));
            }
        }));
        timerTimeline.setCycleCount(Animation.INDEFINITE);

        // 8. 水下波纹动画
        initWaveAnimation();

        // 9. 初始化云端智能体客户端 + 建议显示器
        AppConfigRepository appConfigRepo = new AppConfigRepository(dbManager);
        agentClient = new AgentClient(appConfigRepo);
        agentClient.initialize();
        agentAdvisor = new AgentAdvisor(agentAdviceLabel, agentAdviceBar);
        agentAdvisor.setExtraControls(agentThinkingIndicator, agentCloseBtn);
        agentClient.setOnAdviceReceived(advice -> agentAdvisor.showAdvice(advice));
        agentClient.setOnError(error -> agentAdvisor.showError(error));
        agentClient.setOnRequestStarted(() -> agentAdvisor.showThinking());

        // 10. 初始化独立组件
        videoRenderer = new VideoRenderer(landmarkCanvas, earCalculator, frameProcessingService, occlusionHintLabel);
        faceCardManager = new FaceCardManager(faceListPane, earCalculator, fatigueJudge, frameProcessingService);
        // 注入人脸注册依赖（如果人脸识别服务可用）
        if (faceRecognitionService != null && personRegistry != null && detectionPipeline != null) {
            com.fatigue.db.FaceDataRepository repo = sessionService != null ? sessionService.getRepository() : null;
            faceCardManager.setRegistrationDeps(faceRecognitionService, repo, personRegistry,
                    idx -> detectionPipeline.getCachedEmbeddings().get(idx),
                    detectionPipeline::invalidateRecognitionCache);
        }
        networkMonitor = new NetworkMonitor(networkLabel, networkDot);

        // 10. 默认自动开启监测
        Platform.runLater(() -> {
            try {
                activeSource.start();
                monitorStartTime = System.currentTimeMillis();
                timerTimeline.play();
                toggleButton.setText("停止监测");
                statusIndicator.setFill(Color.web("#A8E6CF"));
                demoMode = false; // 确保正常模式下演示模式关闭
                updateSourceModeLabel();
                sessionService.startNewSession(monitorStartTime); // 创建数据库监测会话
            } catch (Exception e) {
                logger.error("自动启动摄像头失败", e);
                // 【Issue #5 修复】摄像头启动失败时进入演示模式
                logger.info("进入演示模式...");
                demoMode = true;
                toggleButton.setText("停止监测");
                statusIndicator.setFill(Color.web("#FFFF00")); // 黄色表示演示模式
                Alert alert = new Alert(Alert.AlertType.WARNING, "摄像头启动失败，已进入演示模式\n将显示模拟的人脸检测和疲劳监测数据",
                        javafx.scene.control.ButtonType.OK);
                alert.setTitle("演示模式");
                alert.setHeaderText(null);
                alert.showAndWait();
                logger.warn("自动启动失败", e);
                // 如果视频源启动失败，回退到摄像头
                if (activeSource == videoFileService) {
                    activeSource = cameraService;
                    try {
                        cameraService.start();
                        monitorStartTime = System.currentTimeMillis();
                        timerTimeline.play();
                        toggleButton.setText("停止监测");
                        statusIndicator.setFill(Color.web("#A8E6CF"));
                        updateSourceModeLabel();
                    } catch (Exception e2) {
                        logger.error("摄像头启动也失败", e2);
                    }
                }
            }
        });

        // 11. 启动网络状态监测
        networkMonitor.start();

        // 12. 初始化主题管理器
        com.fatigue.config.ThemeManager.getInstance().initialize();

        logger.info("初始化完成");
    }

    /**
     * 初始化数据库和人脸识别服务（可选模块）。
     *
     * <p>
     * 初始化失败不影响核心监测功能，仅禁用 Session/Record 持久化和人脸识别。
     * </p>
     */
    private void initDatabaseAndRecognition(FaceDetectorService faceDetectorService) {
        try {
            // 初始化数据库管理器
            dbManager = new DatabaseManager();

            // 初始化会话服务（数据库连接 + FaceDataRepository）
            sessionService = new SessionService(dbManager);
            boolean dbReady = sessionService.initDatabase();

            if (!dbReady) {
                logger.info("数据库未启用，Session/Record 持久化和人脸识别不可用");
                return;
            }

            FaceDataRepository faceDataRepository = sessionService.getRepository();

            // 等待异步模型下载完成（最多60秒），避免 arcface.onnx 还在下载时就尝试加载
            ModelFileManager mfm = Launcher.getModelFileManager();
            if (mfm != null) {
                logger.info("等待模型下载完成...");
                boolean ready = mfm.waitForInitialization(60, java.util.concurrent.TimeUnit.SECONDS);
                if (!ready) {
                    logger.warn("模型下载超时，人脸识别可能不可用");
                }
            }

            // 初始化人脸识别服务
            faceRecognitionService = new FaceRecognitionService(faceDataRepository);
            boolean recognitionReady = faceRecognitionService.init();

            if (recognitionReady) {
                personRegistry = new PersonRegistry(faceRecognitionService, faceDataRepository);
                logger.info("PersonRegistry 已初始化，已注册 {} 个人脸", personRegistry.getRegisteredCount());
            } else {
                logger.info("ArcFace 模型未就绪，人脸识别不可用");
                faceRecognitionService = null;
            }

            // 回收首次构造（无识别）的 Pipeline 的识别线程池，避免 Executor 泄漏（方案D）
            if (detectionPipeline != null) {
                detectionPipeline.shutdown();
            }

            // 重建 DetectionPipeline，注入人脸识别服务
            detectionPipeline = new DetectionPipeline(faceDetectorService, earCalculator, fatigueJudge,
                    autoExposureService, faceRecognitionService, personRegistry);
            // 同步重建 FrameProcessingService，使其引用新 Pipeline
            frameProcessingService = new FrameProcessingService(detectionPipeline, autoExposureService);
            logger.info("DetectionPipeline 已升级（含人脸识别）");

        } catch (Exception e) {
            logger.warn("数据库/人脸识别初始化失败（不影响核心功能）", e);
            faceRecognitionService = null;
            personRegistry = null;
        }
    }

    /**
     * "开始监测" / "停止监测" 按钮点击事件。
     *
     * <p>
     * 在 main.fxml 中通过 onAction="#onToggleMonitor" 绑定。
     * </p>
     */
    @FXML
    public void onToggleMonitor() {
        if (activeSource.isRunning()) {
            activeSource.stop();
            timerTimeline.stop();
            toggleButton.setText("开始监测");
            statusIndicator.setFill(Color.web("#B0B0C8"));
            fatigueJudge.reset();
            earCalculator.resetBaseline();
            autoExposureService.reset();
            frameProcessingService.reset();
            // OCP: 通过 ServiceRegistry 重置所有可重置服务
            serviceRegistry.resetAll();
            faceCardManager.reset();
            fpsFrameCount = 0;
            lastFpsTime = System.currentTimeMillis();
            long savedMonitorStartTime = monitorStartTime; // 保存用于会话结束统计
            monitorStartTime = 0;
            timeLabel.setText("运行时长: 00:00");
            if (faceCountBadge != null) {
                faceCountBadge.setText("0");
            }
            videoRenderer.updateOcclusionHintUI();

            // 结束数据库会话，刷新剩余记录
            if (sessionService != null) {
                sessionService.endCurrentSession(savedMonitorStartTime, fatigueJudge.getCurrentState());
            }
        } else {
            try {
                activeSource.start();
                monitorStartTime = System.currentTimeMillis();
                timerTimeline.play();
                toggleButton.setText("停止监测");
                statusIndicator.setFill(Color.web("#A8E6CF"));
                demoMode = false; // 确保正常模式下演示模式关闭
                updateSourceModeLabel();

                // 创建新的数据库监测会话（仅数据库可用时）
                if (sessionService != null) {
                    sessionService.startNewSession(monitorStartTime);
                }
            } catch (Exception e) {
                logger.error("自动启动摄像头失败", e);
                // 【Issue #5 修复】摄像头启动失败时进入演示模式
                logger.info("进入演示模式...");
                demoMode = true;
                toggleButton.setText("停止监测");
                statusIndicator.setFill(Color.web("#FFFF00")); // 黄色表示演示模式
                Alert alert = new Alert(Alert.AlertType.WARNING, "摄像头启动失败，已进入演示模式\n将显示模拟的人脸检测和疲劳监测数据",
                        javafx.scene.control.ButtonType.OK);
                alert.setTitle("演示模式");
                alert.setHeaderText(null);
                alert.showAndWait();
                new Alert(Alert.AlertType.ERROR, "启动失败: " + e.getMessage()).showAndWait();
            }
        }
    }

    /**
     * 应用关闭时的资源清理 — 由 App.stop() 调用。
     *
     * <p>
     * 停止摄像头、释放模型、停止动画定时器、清理音效播放器。
     * </p>
     */
    public void shutdown() {
        logger.info("正在清理资源...");

        // 每项资源独立 try-catch，单项失败不影响其他资源释放
        safeCleanup("摄像头", () -> {
            if (cameraService.isRunning()) {
                cameraService.stop();
            }
        });

        safeCleanup("人脸检测模型", () -> faceDetectorService.release());

        safeCleanup("定时器", () -> {
            if (timerTimeline != null) {
                timerTimeline.stop();
            }
            if (waveTimeline != null) {
                waveTimeline.stop();
            }
        });

        safeCleanup("服务注册表", () -> serviceRegistry.shutdownAll());

        safeCleanup("智能体客户端", () -> {
            if (agentClient != null) {
                agentClient.shutdown();
            }
        });

        safeCleanup("网络状态监测", () -> {
            if (networkMonitor != null) {
                networkMonitor.stop();
            }
        });

        safeCleanup("监测会话", () -> {
            if (sessionService != null) {
                sessionService.endCurrentSession(monitorStartTime, fatigueJudge.getCurrentState());
            }
        });

        safeCleanup("人脸识别服务", () -> {
            if (faceRecognitionService != null) {
                faceRecognitionService.release();
            }
        });

        safeCleanup("数据库连接池", () -> {
            if (dbManager != null) {
                dbManager.close();
            }
        });

        logger.info("资源清理完成");
    }

    /**
     * 安全清理辅助方法 — 包装单项资源释放，异常不传播。
     *
     * <p>
     * 确保 shutdown() 中一个资源释放失败不会阻止其他资源的释放。
     * </p>
     *
     * @param name
     *            资源名称（用于日志）
     * @param cleanup
     *            清理操作
     */
    private void safeCleanup(String name, Runnable cleanup) {
        try {
            cleanup.run();
        } catch (Exception e) {
            logger.warn("清理 {} 失败: {}", name, e.getMessage());
        }
    }

    /**
     * 配色切换按钮点击事件 — 弹出菜单选择主题。
     *
     * <p>
     * 在 main.fxml 中通过 onAction="#onSwitchTheme" 绑定。
     * </p>
     */
    @FXML
    private void onSwitchTheme() {
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
        com.fatigue.config.Theme current = com.fatigue.config.ThemeManager.getInstance().getCurrentTheme();

        for (com.fatigue.config.Theme theme : com.fatigue.config.ThemeManager.getInstance().getAvailableThemes()) {
            // 色块 + 主题名
            javafx.scene.layout.HBox graphic = new javafx.scene.layout.HBox(8);
            graphic.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

            javafx.scene.shape.Circle colorDot = new javafx.scene.shape.Circle(6);
            colorDot.setFill(javafx.scene.paint.Color.web(theme.getPrimaryColor()));

            javafx.scene.control.Label nameLabel = new javafx.scene.control.Label(theme.getDisplayName());
            nameLabel.setStyle("-fx-font-family: '隶书'; -fx-font-size: 13px;"
                    + (theme == current ? " -fx-font-weight: bold;" : ""));

            graphic.getChildren().addAll(colorDot, nameLabel);

            javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem();
            item.setGraphic(graphic);
            item.setOnAction(e -> {
                com.fatigue.config.ThemeManager.getInstance().switchTheme(theme);
                logger.info("主题切换为: {}", theme.getDisplayName());
            });
            menu.getItems().add(item);
        }

        // 在按钮下方弹出
        menu.show(themeButton, javafx.geometry.Side.BOTTOM, 0, 0);
    }

    /**
     * 齿轮设置按钮点击事件 — 打开设置对话框。
     *
     * <p>
     * 在 main.fxml 中通过 onAction="#onOpenSettings" 绑定。
     * </p>
     */
    @FXML
    private void onOpenSettings() {
        // 获取当前窗口的 Stage 作为 Dialog 的 owner
        javafx.stage.Stage owner = null;
        if (statusIndicator != null && statusIndicator.getScene() != null) {
            owner = (javafx.stage.Stage) statusIndicator.getScene().getWindow();
        }
        boolean saved = SettingsDialog.show(owner, faceDetectorService, personRegistry, agentClient, dbManager, null);
        if (saved) {
            logger.info("设置已保存，配置已热加载");
            // 重新加载告警服务
            for (var handler : alarmService.getHandlers()) {
                handler.reload();
            }

            // 根据新配置切换数据源
            boolean wasRunning = activeSource.isRunning();
            if (wasRunning) {
                activeSource.stop();
            }

            String newSource = AppConfig.getInstance().getCameraSource();
            FrameSource newActiveSource;
            if ("video".equals(newSource)) {
                newActiveSource = videoFileService;
                String videoPath = AppConfig.getInstance().getVideoPath();
                if (videoPath != null && !videoPath.isEmpty()) {
                    File videoFile = new File(videoPath);
                    if (videoFile.exists()) {
                        try {
                            videoFileService.loadFile(videoFile);
                            videoFileService.setLoop(AppConfig.getInstance().isVideoLoop());
                        } catch (Exception e) {
                            logger.error("切换到视频源失败", e);
                            newActiveSource = cameraService;
                            AppConfig.getInstance().setCameraSource("camera");
                            AppConfig.getInstance().save();
                        }
                    } else {
                        logger.warn("视频文件不存在，回退到摄像头");
                        newActiveSource = cameraService;
                        AppConfig.getInstance().setCameraSource("camera");
                        AppConfig.getInstance().save();
                    }
                } else {
                    newActiveSource = cameraService;
                    AppConfig.getInstance().setCameraSource("camera");
                    AppConfig.getInstance().save();
                }
            } else {
                newActiveSource = cameraService;
            }

            activeSource = newActiveSource;
            updateSourceModeLabel();

            if (wasRunning) {
                try {
                    activeSource.start();
                } catch (Exception e) {
                    logger.error("切换数据源后启动失败", e);
                    // 如果视频源启动失败，回退到摄像头
                    if (activeSource == videoFileService) {
                        activeSource = cameraService;
                        try {
                            cameraService.start();
                        } catch (Exception e2) {
                            logger.error("摄像头启动也失败", e2);
                        }
                    }
                }
            }
        }
    }

    /**
     * 处理每一帧的核心逻辑 — 由 CameraService 在非 UI 线程回调。
     *
     * <p>
     * 此方法运行在摄像头线程中，所有 UI 更新必须包裹在 Platform.runLater 中。
     * </p>
     *
     * <p>
     * 帧处理流程：FrameConverter → FaceDetectorService → EarCalculator → FatigueJudge →
     * Platform.runLater UI 更新
     * </p>
     *
     * @param frame
     *            摄像头原始帧
     */
    private void processFrame(org.bytedeco.javacv.Frame frame) {
        try {
            // 【Issue #5 修复】演示模式：如果处于演示模式，则跳过摄像头帧处理，直接生成模拟数据
            if (demoMode) {
                DemoService.DemoResult demoResult = demoService.processFrame();
                List<FaceLandmarks> faces = demoResult.getFaces();
                boolean faceDetected = demoResult.isFaceDetected();
                FaceLandmarks primaryFace = demoResult.getPrimaryFace();
                FatigueState state = demoResult.getFatigueState();
                faceCardManager.setCurrentEar(demoResult.getRawEar(), demoResult.isEarValid());

                // 演示模式下的帧率计算
                fpsFrameCount++;
                long now = System.currentTimeMillis();
                double displayFps = 0;
                if (now - lastFpsTime >= 1000) {
                    displayFps = fpsFrameCount * 1000.0 / (now - lastFpsTime);
                    fpsFrameCount = 0;
                    lastFpsTime = now;
                }

                final double finalDisplayFps = displayFps;
                final boolean detected = faceDetected;
                final FaceLandmarks finalPrimaryFace = primaryFace;
                final FatigueState finalState = state;

                Platform.runLater(() -> {
                    // 演示模式画面（复用 Canvas，避免每帧创建新对象）
                    if (demoCanvas == null) {
                        demoCanvas = new javafx.scene.canvas.Canvas(640, 480);
                    }
                    javafx.scene.canvas.GraphicsContext gc = demoCanvas.getGraphicsContext2D();
                    gc.clearRect(0, 0, 640, 480);
                    gc.setFill(javafx.scene.paint.Color.BLACK);
                    gc.fillRect(0, 0, 640, 480);
                    gc.setFill(javafx.scene.paint.Color.WHITE);
                    gc.fillText("演示模式", 300, 240);
                    gc.setFill(javafx.scene.paint.Color.GRAY);
                    gc.fillText("模拟人脸检测和疲劳监测", 260, 260);
                    videoView.setImage(demoCanvas.snapshot(null, null));

                    videoRenderer.drawEyeLandmarks(faces, null);
                    int demoFaceCount = faceCardManager.updateFaceList(faces, null);

                    if (faceCountBadge != null) {
                        faceCountBadge.setText(String.valueOf(demoFaceCount));
                    }
                    if (finalDisplayFps > 0) {
                        fpsLabel.setText(String.format("%.1f fps", finalDisplayFps));
                    }
                    if (detected && finalPrimaryFace != null) {
                        resolutionLabel.setText(String.format("演示: %d×%d", finalPrimaryFace.getImageWidth(),
                                finalPrimaryFace.getImageHeight()));
                    } else {
                        resolutionLabel.setText("演示: 模拟数据");
                    }

                    // 告警逻辑（委托给 AlarmService — OCP: 状态变化自动分发给所有 Handler）
                    alarmService.update(finalState);

                    if (detected) {
                        modelLabel.setText(String.format("演示: FaceMesh (%d pts)", faces.size() * 478));
                    } else {
                        modelLabel.setText("演示: FaceMesh (模拟)");
                    }
                    statusIndicator.setFill(Color.web("#FFFF00"));
                });
                return;
            }

            // 【重构阶段二】使用 FrameProcessingService 处理帧（Pipeline + EAR平滑 + 疲劳判定 + 遮挡检测）
            FrameProcessingResult result = frameProcessingService.processFrame(frame);

            // 注意：frameConverter.convert() 仍需在 Pipeline 处理后调用，因为 Pipeline 不返回 JavaFX Image
            javafx.scene.image.Image fxImage = frameConverter.convert(frame);

            // 从 FrameProcessingResult 提取数据供后续使用
            List<FaceLandmarks> faces = result.getFaces();
            this.latestFaces = faces; // 同步更新，供智能体回调使用
            boolean faceDetected = result.isFaceDetected();
            FaceLandmarks primaryFace = result.getPrimaryFace();
            FatigueState state = result.getFatigueState();

            faceCardManager.setCurrentEar(result.getSmoothedEar(), result.isEarValid());

            // Step 5: 帧率计算
            fpsFrameCount++;
            long now = System.currentTimeMillis();
            double fps = 0;
            if (now - lastFpsTime >= 1000) {
                fps = fpsFrameCount * 1000.0 / (now - lastFpsTime);
                fpsFrameCount = 0;
                lastFpsTime = now;
            }

            // Step 5.5: 人脸识别联动 — 更新识别到的人员、关联会话
            PipelineResult pipelineResult = result.getPipelineResult();
            Person identified = pipelineResult.getIdentifiedPerson();
            if (identified != null && sessionService != null) {
                sessionService.updateIdentifiedPerson(identified);
            }

            // Step 5.6: 缓冲当前帧检测记录到数据库
            if (sessionService != null) {
                sessionService.bufferCurrentRecord(pipelineResult);
            }

            // Step 6: 在 UI 线程更新界面
            final double displayFps = fps;
            final boolean detected = faceDetected;
            final FatigueState finalState = state;
            Platform.runLater(() -> {
                // 更新视频画面
                if (fxImage != null) {
                    videoView.setImage(fxImage);
                }

                // 绘制所有人脸的眼部关键点叠加层（利用辅助信号校验轮廓可靠性）
                videoRenderer.drawEyeLandmarks(faces, pipelineResult);

                // 更新多脸监测卡片列表（右侧面板），返回实际展示的卡片数
                int displayedFaceCount = faceCardManager.updateFaceList(faces, pipelineResult.getFaceIdentities());

                // 更新人脸计数徽标
                if (faceCountBadge != null) {
                    faceCountBadge.setText(String.valueOf(displayedFaceCount));
                }

                // 更新帧率
                if (displayFps > 0) {
                    fpsLabel.setText(String.format("%.1f fps", displayFps));
                }

                // 更新底部分辨率
                if (detected && primaryFace != null) {
                    resolutionLabel.setText(
                            String.format("画境: %d×%d", primaryFace.getImageWidth(), primaryFace.getImageHeight()));
                }

                // 更新遮挡提示叠加层
                videoRenderer.updateOcclusionHintUI();

                // 告警逻辑（委托给 AlarmService — OCP: 状态变化自动分发给所有 Handler）
                alarmService.update(finalState);

                // 更新底部模型状态
                if (detected) {
                    modelLabel.setText(String.format("模型: FaceMesh (%d pts)", faces.size() * 478));
                } else {
                    modelLabel.setText("模型: FaceMesh (等待)");
                }

                // 更新网络状态（仅在有网络检测功能时）
                // 网络状态更新已在 startNetworkMonitor() 中处理
            });
        } catch (Exception e) {
            logger.error("帧处理异常（不影响后续帧）", e);
        } finally {
            // 关键：确保克隆帧的原生内存始终释放（CameraService.clone() 分配的 ~920KB buffer）
            // 即使处理过程中抛出异常，也必须释放，否则原生内存泄漏
            frame.close();
        }
    }

    // ========== 离线演示模式 ==========

    /**
     * 底部状态栏数据源模式标签更新。
     */
    private void updateSourceModeLabel() {
        if (sourceModeLabel == null)
            return;
        if (activeSource == videoFileService) {
            sourceModeLabel.setText("离线演示");
            sourceModeLabel.setTextFill(Color.web("#C3AED6"));
        } else {
            sourceModeLabel.setText("实时");
            sourceModeLabel.setTextFill(Color.web("#B0B0C8"));
        }
    }

    /**
     * 工具栏视频文件选择按钮点击事件。 弹出文件选择器，加载视频文件并切换到离线演示模式。
     */
    @FXML
    private void onSelectVideoFile() {
        FileChooser fc = new FileChooser();
        fc.setTitle("选择演示视频文件");
        fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("视频文件", "*.mp4", "*.avi", "*.mkv", "*.mov", "*.flv", "*.wmv"),
                new FileChooser.ExtensionFilter("所有文件", "*.*"));

        // 从上次选择的目录开始
        String lastPath = AppConfig.getInstance().getVideoPath();
        if (lastPath != null && !lastPath.isEmpty()) {
            File lastFile = new File(lastPath);
            if (lastFile.getParentFile() != null && lastFile.getParentFile().exists()) {
                fc.setInitialDirectory(lastFile.getParentFile());
            }
        }

        javafx.stage.Stage owner = null;
        if (statusIndicator != null && statusIndicator.getScene() != null) {
            owner = (javafx.stage.Stage) statusIndicator.getScene().getWindow();
        }
        File selected = fc.showOpenDialog(owner);
        if (selected == null)
            return;

        // 停止当前数据源
        boolean wasRunning = activeSource.isRunning();
        if (wasRunning) {
            activeSource.stop();
        }

        // 加载视频文件
        try {
            videoFileService.loadFile(selected);
            videoFileService.setLoop(AppConfig.getInstance().isVideoLoop());
            activeSource = videoFileService;

            // 持久化配置
            AppConfig.getInstance().setCameraSource("video");
            AppConfig.getInstance().setVideoPath(selected.getAbsolutePath());
            AppConfig.getInstance().save();

            updateSourceModeLabel();

            // 自动开始播放
            if (wasRunning || !activeSource.isRunning()) {
                activeSource.start();
                monitorStartTime = System.currentTimeMillis();
                timerTimeline.play();
                toggleButton.setText("停止监测");
                statusIndicator.setFill(Color.web("#A8E6CF"));
            }

            logger.info("已切换到离线演示: {}", selected.getName());
        } catch (Exception e) {
            new Alert(Alert.AlertType.ERROR, "视频加载失败: " + e.getMessage()).showAndWait();
            // 回退到摄像头
            activeSource = cameraService;
            AppConfig.getInstance().setCameraSource("camera");
            AppConfig.getInstance().save();
            updateSourceModeLabel();
        }
    }

    // ========== 水下波纹动画 ==========

    private void initWaveAnimation() {
        // 创建波纹画布并添加到 videoPane
        waveCanvas = new Canvas(1, 1);
        videoPane.getChildren().add(waveCanvas);
        StackPane.setMargin(waveCanvas, new Insets(0)); // 全屏贴合

        waveTimeline = new Timeline(new KeyFrame(Duration.millis(30), e -> {
            if (waveCanvas != null) {
                GraphicsContext gc = waveCanvas.getGraphicsContext2D();

                // 清除画布
                gc.clearRect(0, 0, waveCanvas.getWidth(), waveCanvas.getHeight());

                // 绘制波纹效果
                gc.save();
                gc.setGlobalAlpha(0.15); // 半透明

                // 多层波纹
                for (int layer = 0; layer < 3; layer++) {
                    gc.beginPath();

                    // 波纹参数随时间变化
                    double timeOffset = wavePhase + layer * 0.5;
                    double amplitude = 8.0 - layer * 2.0; // 外层振幅较小
                    double frequency = 0.02 + layer * 0.01; // 外层频率较高

                    // 绘制波浪线
                    for (int x = 0; x <= waveCanvas.getWidth(); x += 5) {
                        double y = waveCanvas.getHeight() / 2 + amplitude * Math.sin(x * frequency + timeOffset);

                        if (x == 0) {
                            gc.moveTo(x, y);
                        } else {
                            gc.lineTo(x, y);
                        }
                    }

                    // 设置波纹颜色（从深蓝到浅蓝）
                    double hue = 200 + layer * 10; // 蓝色调
                    gc.setStroke(javafx.scene.paint.Color.hsb(hue, 0.7, 0.8));
                    gc.setLineWidth(2.0);
                    gc.stroke();
                }

                gc.restore();

                // 更新相位
                wavePhase += 0.1;
            }
        }));
        waveTimeline.setCycleCount(Animation.INDEFINITE);
    }
}
