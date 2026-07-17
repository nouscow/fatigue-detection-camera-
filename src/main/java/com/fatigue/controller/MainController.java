package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.model.OcclusionHint;
import com.fatigue.service.*;
import com.fatigue.service.pipeline.DetectionPipeline;
import com.fatigue.service.pipeline.PipelineResult;
import com.fatigue.db.DatabaseManager;
import com.fatigue.db.AppConfigRepository;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.util.FrameConverter;
import com.fatigue.util.LandmarkValidator;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.net.URL;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.ResourceBundle;

/**
 * 主控制器 — 视频帧处理、事件分发、UI 绑定
 *
 * <p>这是整个应用的"中枢"，连接 Service 层和 JavaFX UI。
 * 摄像头每一帧的数据流经过这里：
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
 * <p>【樊】此类是你负责的核心文件。所有 UI 组件的绑定和更新都在这里。</p>
 * <p>【注意】UI 更新必须通过 Platform.runLater()，因为摄像头回调在非 UI 线程。</p>
 */
public class MainController implements Initializable {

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

    // ========== 服务实例 ==========

    private final CameraService cameraService = new CameraService();
    private final VideoFileService videoFileService = new VideoFileService();
    private FrameSource activeSource;  // 当前活跃数据源
    private FaceDetectorService faceDetectorService;
    private final EarCalculator earCalculator = new EarCalculator();
    private final FatigueJudge fatigueJudge = new FatigueJudge();
    private final FrameConverter frameConverter = new FrameConverter();
    private final AutoExposureService autoExposureService = new AutoExposureService();
    private DetectionPipeline detectionPipeline;  // 重构后的检测流水线编排器
    private FrameProcessingService frameProcessingService;  // 帧处理服务（Pipeline + 后处理）
    private AlarmService alarmService;  // 告警音效服务
    private DemoService demoService;  // 演示模式服务
    private SessionService sessionService;  // 会话管理服务
    private DatabaseManager dbManager;  // 数据库管理器

    // ========== 运行时状态 ==========

    /** 人脸识别服务（可选） */
    private FaceRecognitionService faceRecognitionService;

    /** 人脸注册管理（可选） */
    private PersonRegistry personRegistry;

    // ========== 运行时状态 ==========

    /** 帧率计算 */
    private long lastFpsTime = System.currentTimeMillis();
    private int fpsFrameCount = 0;

    /** 监测开始时间（用于计算运行时长） */
    private long monitorStartTime = 0;

    /** 每张脸的 EAR 历史记录（用于计算每脸疲劳指数），key = 人脸编号(1-based) */
    private final Map<Integer, Queue<Boolean>> faceEarHistories = new HashMap<>();

    /** 每张脸的疲劳指数缓存（供 UI 列表显示），key = 人脸编号(1-based) */
    private final Map<Integer, Double> faceFatigueIndices = new HashMap<>();

    /** 人脸卡片 UI 节点缓存（复用，避免每帧重建整个列表） */
    private final Map<Integer, FaceCardHolder> faceCardHolders = new HashMap<>();

    /** 演示模式复用画布（避免每帧创建新 Canvas） */
    private Canvas demoCanvas;

    /**
     * 人脸卡片 UI 节点持有者 — 缓存每张脸的所有可更新 UI 组件引用。
     * 避免每帧 clear() + 重建整个 VBox 树导致的 JavaFX 布局重算。
     */
    private static class FaceCardHolder {
        final VBox card;
        final Label nameLabel;
        final Label stateLabel;
        final ProgressBar progressBar;
        final Label progressLabel;
        final Label earLabel;

        FaceCardHolder(VBox card, Label nameLabel, Label stateLabel,
                       ProgressBar progressBar, Label progressLabel, Label earLabel) {
            this.card = card;
            this.nameLabel = nameLabel;
            this.stateLabel = stateLabel;
            this.progressBar = progressBar;
            this.progressLabel = progressLabel;
            this.earLabel = earLabel;
        }
    }

    /** 当前帧的平滑 EAR 值（供 updateFaceList 使用） */
    private double currentSmoothedEar = 0.0;

    /** 当前帧的 EAR 是否有效（供 updateFaceList 使用） */
    private boolean currentEarValid = false;

    /** 运行时长定时器（每秒更新 timeLabel） */
    private Timeline timerTimeline;

    /** 水下波纹动画 */
    private Timeline waveTimeline;
    private Canvas waveCanvas;
    private double wavePhase = 0;

    /** 云端智能体客户端 */
    private AgentClient agentClient;

    /** 智能体建议显示标签 */
    @FXML
    private Label agentAdviceLabel;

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
        faceDetectorService.init();  // 加载 ONNX 模型和 Haar 级联

        detectionPipeline = new DetectionPipeline(
                faceDetectorService,
                earCalculator,
                fatigueJudge,
                autoExposureService
        );
        frameProcessingService = new FrameProcessingService(detectionPipeline, autoExposureService);
        System.out.println("[MainController] DetectionPipeline + FrameProcessingService 已初始化");

        // 2.2 初始化数据库 + 人脸识别（可选，不影响核心功能）
        initDatabaseAndRecognition(faceDetectorService);

        // 3. 初始化告警服务
        alarmService = new AlarmService();
        alarmService.loadSound();

        // 3.1 初始化演示服务
        demoService = new DemoService(earCalculator, fatigueJudge);

        // 4. 初始化 UI 状态
        timeLabel.setText("运行时长: 00:00");
        statusIndicator.setFill(Color.web("#B0B0C8"));
        if (faceCountBadge != null) {
            faceCountBadge.setText("0");
        }

        // 5. 关键点画布鼠标穿透（不拦截点击事件），尺寸由 FXML 的 width/height 指定
        landmarkCanvas.setMouseTransparent(true);
        // 显式确保 Canvas 在 ImageView 之上（防止高频 setImage 时硬件渲染穿透）
        landmarkCanvas.toFront();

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
                        System.err.println("[MainController] 预加载视频失败: " + e.getMessage());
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

        // 9. 初始化云端智能体客户端
        AppConfigRepository appConfigRepo = new AppConfigRepository(dbManager);
        agentClient = new AgentClient(appConfigRepo);
        agentClient.initialize();
        agentClient.setOnAdviceReceived(advice -> {
            Platform.runLater(() -> showAgentAdvice(advice));
        });
        agentClient.setOnError(error -> {
            Platform.runLater(() -> showAgentError(error));
        });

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
                System.err.println("[MainController] 自动启动摄像头失败: " + e.getMessage());
                // 【Issue #5 修复】摄像头启动失败时进入演示模式
                System.out.println("[MainController] 进入演示模式...");
                demoMode = true;
                toggleButton.setText("停止监测");
                statusIndicator.setFill(Color.web("#FFFF00")); // 黄色表示演示模式
                Alert alert = new Alert(Alert.AlertType.WARNING,
                    "摄像头启动失败，已进入演示模式\n将显示模拟的人脸检测和疲劳监测数据",
                    javafx.scene.control.ButtonType.OK);
                alert.setTitle("演示模式");
                alert.setHeaderText(null);
                alert.showAndWait();
                System.err.println("[MainController] 自动启动失败: " + e.getMessage());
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
                        System.err.println("[MainController] 摄像头启动也失败: " + e2.getMessage());
                    }
                }
            }
        });

        // 11. 启动网络状态监测（每 10 秒检测一次）
        startNetworkMonitor();

        System.out.println("[MainController] 初始化完成");
    }

    /**
     * 初始化数据库和人脸识别服务（可选模块）。
     *
     * <p>初始化失败不影响核心监测功能，仅禁用 Session/Record 持久化和人脸识别。</p>
     */
    private void initDatabaseAndRecognition(FaceDetectorService faceDetectorService) {
        try {
            // 初始化数据库管理器
            dbManager = new DatabaseManager();

            // 初始化会话服务（数据库连接 + FaceDataRepository）
            sessionService = new SessionService(dbManager);
            boolean dbReady = sessionService.initDatabase();

            if (!dbReady) {
                System.out.println("[MainController] 数据库未启用，Session/Record 持久化和人脸识别不可用");
                return;
            }

            FaceDataRepository faceDataRepository = sessionService.getRepository();

            // 初始化人脸识别服务
            faceRecognitionService = new FaceRecognitionService(faceDataRepository);
            boolean recognitionReady = faceRecognitionService.init();

            if (recognitionReady) {
                personRegistry = new PersonRegistry(faceRecognitionService, faceDataRepository);
                System.out.println("[MainController] PersonRegistry 已初始化，已注册 " +
                        personRegistry.getRegisteredCount() + " 个人脸");
            } else {
                System.out.println("[MainController] ArcFace 模型未就绪，人脸识别不可用");
                faceRecognitionService = null;
            }

            // 重建 DetectionPipeline，注入人脸识别服务
            detectionPipeline = new DetectionPipeline(
                    faceDetectorService,
                    earCalculator,
                    fatigueJudge,
                    autoExposureService,
                    faceRecognitionService,
                    personRegistry
            );
            System.out.println("[MainController] DetectionPipeline 已升级（含人脸识别）");

        } catch (Exception e) {
            System.err.println("[MainController] 数据库/人脸识别初始化失败（不影响核心功能）: " + e.getMessage());
            faceRecognitionService = null;
            personRegistry = null;
        }
    }

    /**
     * "开始监测" / "停止监测" 按钮点击事件。
     *
     * <p>在 main.fxml 中通过 onAction="#onToggleMonitor" 绑定。</p>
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
            if (alarmService != null) {
                alarmService.resetLastAlertState();
            }
            if (demoService != null) {
                demoService.reset();
            }
            faceEarHistories.clear();
            faceFatigueIndices.clear();
            fpsFrameCount = 0;
            lastFpsTime = System.currentTimeMillis();
            monitorStartTime = 0;
            timeLabel.setText("运行时长: 00:00");
            if (faceCountBadge != null) {
                faceCountBadge.setText("0");
            }
            updateOcclusionHintUI();

            // 结束数据库会话，刷新剩余记录
            if (sessionService != null) {
                sessionService.endCurrentSession(monitorStartTime, fatigueJudge.getCurrentState());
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

                // 创建新的数据库监测会话
                sessionService.startNewSession(monitorStartTime);
            } catch (Exception e) {
                System.err.println("[MainController] 自动启动摄像头失败: " + e.getMessage());
                // 【Issue #5 修复】摄像头启动失败时进入演示模式
                System.out.println("[MainController] 进入演示模式...");
                demoMode = true;
                toggleButton.setText("停止监测");
                statusIndicator.setFill(Color.web("#FFFF00")); // 黄色表示演示模式
                Alert alert = new Alert(Alert.AlertType.WARNING,
                    "摄像头启动失败，已进入演示模式\n将显示模拟的人脸检测和疲劳监测数据",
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
     * <p>停止摄像头、释放模型、停止动画定时器、清理音效播放器。</p>
     */
    public void shutdown() {
        System.out.println("[MainController] 正在清理资源...");

        // 1. 停止摄像头
        if (cameraService.isRunning()) {
            cameraService.stop();
        }

        // 2. 释放人脸检测模型
        faceDetectorService.release();

        // 3. 停止定时器
        if (timerTimeline != null) {
            timerTimeline.stop();
        }
        if (waveTimeline != null) {
            waveTimeline.stop();
        }

        // 4. 释放告警音效
        if (alarmService != null) {
            alarmService.shutdown();
        }

        // 5. 关闭智能体客户端
        if (agentClient != null) {
            agentClient.shutdown();
        }

        // 6. 结束当前监测会话，刷新剩余记录
        if (sessionService != null) {
            sessionService.endCurrentSession(monitorStartTime, fatigueJudge.getCurrentState());
        }

        // 7. 释放人脸识别服务
        if (faceRecognitionService != null) {
            faceRecognitionService.release();
        }

        // 8. 关闭数据库连接池
        try {
            if (dbManager != null) {
                dbManager.close();
            }
        } catch (Exception e) {
            // 忽略
        }

        System.out.println("[MainController] 资源清理完成");
    }

    /**
     * 齿轮设置按钮点击事件 — 打开设置对话框。
     *
     * <p>在 main.fxml 中通过 onAction="#onOpenSettings" 绑定。</p>
     */
    @FXML
    private void onOpenSettings() {
        // 获取当前窗口的 Stage 作为 Dialog 的 owner
        javafx.stage.Stage owner = null;
        if (statusIndicator != null && statusIndicator.getScene() != null) {
            owner = (javafx.stage.Stage) statusIndicator.getScene().getWindow();
        }
        boolean saved = SettingsDialog.show(owner, faceDetectorService, personRegistry, agentClient, dbManager);
        if (saved) {
            System.out.println("[MainController] 设置已保存，配置已热加载");
            // 重新加载报警音效
            alarmService.reloadSound();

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
                            System.err.println("[MainController] 切换到视频源失败: " + e.getMessage());
                            newActiveSource = cameraService;
                            AppConfig.getInstance().setCameraSource("camera");
                            AppConfig.getInstance().save();
                        }
                    } else {
                        System.err.println("[MainController] 视频文件不存在，回退到摄像头");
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
                    System.err.println("[MainController] 切换数据源后启动失败: " + e.getMessage());
                    // 如果视频源启动失败，回退到摄像头
                    if (activeSource == videoFileService) {
                        activeSource = cameraService;
                        try {
                            cameraService.start();
                        } catch (Exception e2) {
                            System.err.println("[MainController] 摄像头启动也失败: " + e2.getMessage());
                        }
                    }
                }
            }
        }
    }

    /**
     * 处理每一帧的核心逻辑 — 由 CameraService 在非 UI 线程回调。
     *
     * <p>此方法运行在摄像头线程中，所有 UI 更新必须包裹在 Platform.runLater 中。</p>
     *
     * <p>帧处理流程：FrameConverter → FaceDetectorService → EarCalculator → FatigueJudge → Platform.runLater UI 更新</p>
     *
     * @param frame 摄像头原始帧
     */
    private void processFrame(org.bytedeco.javacv.Frame frame) {
        // 【Issue #5 修复】演示模式：如果处于演示模式，则跳过摄像头帧处理，直接生成模拟数据
        if (demoMode) {
            DemoService.DemoResult demoResult = demoService.processFrame();
            List<FaceLandmarks> faces = demoResult.getFaces();
            boolean faceDetected = demoResult.isFaceDetected();
            FaceLandmarks primaryFace = demoResult.getPrimaryFace();
            FatigueState state = demoResult.getFatigueState();
            currentSmoothedEar = demoResult.getRawEar();
            currentEarValid = demoResult.isEarValid();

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

                drawEyeLandmarks(faces);
                updateFaceList(faces, null);

                if (faceCountBadge != null) {
                    faceCountBadge.setText(String.valueOf(faces.size()));
                }
                if (finalDisplayFps > 0) {
                    fpsLabel.setText(String.format("%.1f fps", finalDisplayFps));
                }
                if (detected && finalPrimaryFace != null) {
                    resolutionLabel.setText(String.format("演示: %d×%d",
                            finalPrimaryFace.getImageWidth(), finalPrimaryFace.getImageHeight()));
                } else {
                    resolutionLabel.setText("演示: 模拟数据");
                }

                // 告警逻辑（委托给 AlarmService）
                alarmService.update(finalState, () -> {
                    if (AppConfig.getInstance().isNotificationEnabled()) {
                        javafx.application.Platform.runLater(() -> {
                            NotificationPopup.show(
                                    "演示模式 - 疲劳警告！",
                                    "检测到严重疲劳状态，请立即休息！",
                                    FatigueState.RED
                            );
                        });
                    }
                });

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
        boolean faceDetected = result.isFaceDetected();
        FaceLandmarks primaryFace = result.getPrimaryFace();
        FatigueState state = result.getFatigueState();

        // 存储当前帧状态供 updateFaceList 使用
        currentSmoothedEar = result.getSmoothedEar();
        currentEarValid = result.isEarValid();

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

            // 绘制所有人脸的眼部关键点叠加层
            drawEyeLandmarks(faces);

            // 更新多脸监测卡片列表（右侧面板）
            updateFaceList(faces, pipelineResult.getFaceIdentities());

            // 更新人脸计数徽标
            if (faceCountBadge != null) {
                faceCountBadge.setText(String.valueOf(faces.size()));
            }

            // 更新帧率
            if (displayFps > 0) {
                fpsLabel.setText(String.format("%.1f fps", displayFps));
            }

            // 更新底部分辨率
            if (detected && primaryFace != null) {
                resolutionLabel.setText(String.format("画境: %d×%d",
                        primaryFace.getImageWidth(), primaryFace.getImageHeight()));
            }

            // 更新遮挡提示叠加层
            updateOcclusionHintUI();

            // 告警逻辑（委托给 AlarmService）
            alarmService.update(finalState, () -> {
                // 显示右下角通知弹窗
                if (AppConfig.getInstance().isNotificationEnabled()) {
                    javafx.application.Platform.runLater(() -> {
                        NotificationPopup.show(
                                "疲劳警告！",
                                "检测到严重疲劳状态，请立即休息！",
                                FatigueState.RED
                        );
                    });
                }

                // 调用云端智能体获取建议
                if (agentClient.isEnabled()) {
                    double avgEar = earCalculator.calculateAverageEar(faces.get(0));
                    double fatigueIndex = faceFatigueIndices.getOrDefault(1, 0.0);
                    String context = agentClient.buildContext(avgEar, fatigueIndex, "RED", null);
                    agentClient.getAdviceAsync(context);
                }
            });

            // 更新底部模型状态
            if (detected) {
                modelLabel.setText(String.format("模型: FaceMesh (%d pts)", faces.size() * 478));
            } else {
                modelLabel.setText("模型: FaceMesh (等待)");
            }

            // 更新网络状态（仅在有网络检测功能时）
            // 网络状态更新已在 startNetworkMonitor() 中处理
        });

        // 释放克隆帧的原生内存（CameraService.clone() 分配的 buffer 必须手动释放）
        // 必须在所有 frame 使用完成后才能释放（包括 frameConverter.convert）
        frame.close();
    }

    // ========== 遮挡提示 UI ==========

    /**
     * 更新遮挡提示叠加层的显示/隐藏。
     * 仅在 EYES_OCCLUDED 状态时显示提示横幅。
     */
    private void updateOcclusionHintUI() {
        if (occlusionHintLabel == null) return;

        OcclusionHint hint = frameProcessingService != null
                ? frameProcessingService.getCurrentOcclusionHint() : OcclusionHint.NONE;
        if (hint == OcclusionHint.EYES_OCCLUDED) {
            occlusionHintLabel.setText(hint.getMessage());
            occlusionHintLabel.setVisible(true);
            occlusionHintLabel.setManaged(true);
        } else {
            occlusionHintLabel.setVisible(false);
            occlusionHintLabel.setManaged(false);
        }
    }

    /**
     * 更新右侧面板空状态提示文案。
     * 在 updateFaceList 中根据遮挡状态显示不同提示。
     */
    private String getEmptyStateMessage() {
        OcclusionHint hint = frameProcessingService != null
                ? frameProcessingService.getCurrentOcclusionHint() : OcclusionHint.NONE;
        return hint.getMessage().isEmpty()
                ? "暂无检测到人脸"
                : hint.getMessage();
    }

    // ========== 离线演示模式 ==========

    /**
     * 底部状态栏数据源模式标签更新。
     */
    private void updateSourceModeLabel() {
        if (sourceModeLabel == null) return;
        if (activeSource == videoFileService) {
            sourceModeLabel.setText("离线演示");
            sourceModeLabel.setTextFill(Color.web("#C3AED6"));
        } else {
            sourceModeLabel.setText("实时");
            sourceModeLabel.setTextFill(Color.web("#B0B0C8"));
        }
    }

    /**
     * 工具栏视频文件选择按钮点击事件。
     * 弹出文件选择器，加载视频文件并切换到离线演示模式。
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
        if (selected == null) return;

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

            System.out.println("[MainController] 已切换到离线演示: " + selected.getName());
        } catch (Exception e) {
            new Alert(Alert.AlertType.ERROR, "视频加载失败: " + e.getMessage()).showAndWait();
            // 回退到摄像头
            activeSource = cameraService;
            AppConfig.getInstance().setCameraSource("camera");
            AppConfig.getInstance().save();
            updateSourceModeLabel();
        }
    }

    // ========== 关键点绘制 ==========

    /**
     * 绘制所有人脸的眼部关键点叠加层。
     *
     * <p>此方法在 UI 线程中调用，直接操作 landmarkCanvas。</p>
     */
    private void drawEyeLandmarks(List<FaceLandmarks> faces) {
        if (landmarkCanvas == null || faces == null) return;

        if (faces == null || faces.isEmpty()) {
            GraphicsContext gc = landmarkCanvas.getGraphicsContext2D();
            gc.clearRect(0, 0, landmarkCanvas.getWidth(), landmarkCanvas.getHeight());
            Label emptyLabel = new Label(getEmptyStateMessage());
            emptyLabel.getStyleClass().add("empty-state-label");
            emptyLabel.setTextFill(Color.web("#C0C0D0"));
            emptyLabel.setStyle("-fx-font-size: 12px; -fx-padding: 24 0 0 0;");
            faceListPane.getChildren().add(emptyLabel);
            faceEarHistories.clear();
            faceFatigueIndices.clear();
            return;
        }
        GraphicsContext gc = landmarkCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, landmarkCanvas.getWidth(), landmarkCanvas.getHeight());

        if (faces.isEmpty()) return;

        for (int fi = 0; fi < faces.size(); fi++) {
            FaceLandmarks face = faces.get(fi);
            int faceNumber = fi + 1;

            // 计算图像坐标到 Canvas 坐标的缩放比
            double scaleX = landmarkCanvas.getWidth() / face.getImageWidth();
            double scaleY = landmarkCanvas.getHeight() / face.getImageHeight();

            // 主脸用绿色，其他脸用橙色
            String contourColor = (fi == 0) ? "#A8E6CF" : "#FFD3B6";

            // EAR 用 8 点验证（与管线一致）
            FaceLandmarks.Point[] leftEye = face.getLeftEyePoints();
            FaceLandmarks.Point[] rightEye = face.getRightEyePoints();
            boolean leftEarValid = face.isLeftEyeValid();
            boolean rightEarValid = face.isRightEyeValid();

            // 轮廓多边形用 16 点验证（额外检查）
            FaceLandmarks.Point[] leftContour = face.getLeftEyeContourPoints();
            FaceLandmarks.Point[] rightContour = face.getRightEyeContourPoints();
            boolean leftContourOk = leftEarValid && LandmarkValidator.isValidEyeContour(
                    normalizePoints(leftContour, face.getImageWidth(), face.getImageHeight()));
            boolean rightContourOk = rightEarValid && LandmarkValidator.isValidEyeContour(
                    normalizePoints(rightContour, face.getImageWidth(), face.getImageHeight()));

            // EAR 8 点与轮廓 16 点空间一致性校验 — 三档处理
            // 距离 <= 0.05 → 可靠（正常绘制）
            // 0.05 < 距离 <= 0.10 → 不可靠（半透明绘制）
            // 距离 > 0.10 → 完全脱离（不绘制轮廓）
            double leftContourDist = face.computeEyeContourCentroidDistance(
                    FaceLandmarks.LEFT_EYE_INDICES, FaceLandmarks.LEFT_EYE_CONTOUR_INDICES);
            double rightContourDist = face.computeEyeContourCentroidDistance(
                    FaceLandmarks.RIGHT_EYE_INDICES, FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES);
            boolean leftContourReliable = leftContourDist <= 0.05;
            boolean rightContourReliable = rightContourDist <= 0.05;
            boolean leftContourVisible = leftContourDist <= 0.10;
            boolean rightContourVisible = rightContourDist <= 0.10;

            double earValue = earCalculator.smoothEar(
                    new double[]{currentSmoothedEar});

            // 绘制左眼 — 验证失败时不绘制
            if (leftEarValid) {
                String color = contourColor;
                if (leftContourOk && leftContourVisible) {
                    drawEyeContour(gc, normalizePoints(leftContour, face.getImageWidth(), face.getImageHeight()),
                                  landmarkCanvas.getWidth(), landmarkCanvas.getHeight(),
                                  color, faceNumber, earValue, leftContourReliable);
                }
                drawEARPoints(gc, leftEye, scaleX, scaleY, color);
            }

            // 绘制右眼 — 验证失败时不绘制
            if (rightEarValid) {
                String color = contourColor;
                if (rightContourOk && rightContourVisible) {
                    drawEyeContour(gc, normalizePoints(rightContour, face.getImageWidth(), face.getImageHeight()),
                                  landmarkCanvas.getWidth(), landmarkCanvas.getHeight(),
                                  color, faceNumber, earValue, rightContourReliable);
                }
                drawEARPoints(gc, rightEye, scaleX, scaleY, color);
            }

        }
    }

    // ========== 眼部关键点绘制 ==========

    /**
     * 将像素坐标归一化到 0-1 范围（供 drawEyeContour 使用）。
     */
    private FaceLandmarks.Point[] normalizePoints(FaceLandmarks.Point[] points, int imgW, int imgH) {
        FaceLandmarks.Point[] normalized = new FaceLandmarks.Point[points.length];
        for (int i = 0; i < points.length; i++) {
            normalized[i] = new FaceLandmarks.Point(
                    points[i].x() / imgW,
                    points[i].y() / imgH,
                    points[i].z()
            );
        }
        return normalized;
    }

    /**
     * 绘制眼部轮廓及 EAR 值标签。
     *
     * <p>绿色实线：完整眼部轮廓（所有 16 个点）。</p>
     * <p>黄色虚线：仅 EAR 计算用的 6 个点。</p>
     * <p>青色虚线：完整眼部轮廓（所有 16 个点）但 EAR 不可用时。</p>
     */
    private void drawEyeContour(GraphicsContext gc, FaceLandmarks.Point[] points,
                                double canvasWidth, double canvasHeight, String color,
                                int faceNumber, double earValue, boolean reliable) {
        if (points.length < 3) return;
        // EAR < 0 表示无效，不显示眼睛轮廓
        if (earValue < 0) return;

        double scaleX = canvasWidth;
        double scaleY = canvasHeight;
        double padding = 8.0; // 标签文字与矩形的间距

        // 计算边界框
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (FaceLandmarks.Point p : points) {
            double x = p.x() * scaleX;
            double y = p.y() * scaleY;
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }

        // ===== 矩形框 =====
        double rectX = minX - padding;
        double rectY = minY - padding;
        double rectW = (maxX - minX) + padding * 2;
        double rectH = (maxY - minY) + padding * 2;

        if (earValue >= 0) {
            if (reliable) {
                // 实线矩形框（轮廓可靠）
                gc.setStroke(Color.web(color, 0.8));
                gc.setLineWidth(1.5);
            } else {
                // 半透明细线（轮廓不可靠 — EAR-轮廓质心距离 > 0.05）
                gc.setStroke(Color.web(color, 0.3));
                gc.setLineWidth(0.8);
            }
            gc.strokeRect(rectX, rectY, rectW, rectH);

            // EAR 标签
            String earText = String.format("#%d EAR: %.3f%s", faceNumber, earValue,
                    reliable ? "" : " ?");
            double textX = rectX;
            double textY = rectY - 2;
            gc.setFill(Color.rgb(0, 0, 0, 0.6));
            gc.fillRoundRect(textX, textY - 13, reliable ? 95 : 108, 15, 4, 4);
            gc.setFill(Color.web("#E8E0F0"));
            gc.setFont(javafx.scene.text.Font.font("Consolas", 11));
            gc.fillText(earText, textX + 3, textY - 2);
        }
    }

    /**
     * 绘制 EAR 6 个特征点及辅助线。
     *
     * <p>紫色虚线：上眼睑→下眼睑的垂直距离辅助线。</p>
     */
    private void drawEARPoints(GraphicsContext gc, FaceLandmarks.Point[] points,
                                double scaleX, double scaleY, String color) {
        if (points.length < 6) return;

        double radius = 3.0;

        // 橙色虚线：上眼睑 → 下眼睑的垂直距离辅助线
        gc.setStroke(Color.web("#FFD3B6", 0.8));
        gc.setLineWidth(1.5);
        gc.setLineDashes(4, 4);

        if (points.length >= 8) {
            // 8 点模式：3 对垂直距离
            // P2(上1)→P8(下1), P3(上2)→P7(下2), P4(上3)→P6(下3)
            gc.strokeLine(points[1].x() * scaleX, points[1].y() * scaleY,
                           points[7].x() * scaleX, points[7].y() * scaleY);
            gc.strokeLine(points[2].x() * scaleX, points[2].y() * scaleY,
                           points[6].x() * scaleX, points[6].y() * scaleY);
            gc.strokeLine(points[3].x() * scaleX, points[3].y() * scaleY,
                           points[5].x() * scaleX, points[5].y() * scaleY);
        } else {
            // 6 点模式（兼容旧版）：2 对垂直距离
            // P2→P5, P3→P6
            gc.strokeLine(points[1].x() * scaleX, points[1].y() * scaleY,
                           points[4].x() * scaleX, points[4].y() * scaleY);
            gc.strokeLine(points[2].x() * scaleX, points[2].y() * scaleY,
                           points[5].x() * scaleX, points[5].y() * scaleY);
        }
        gc.setLineDashes(null); // 恢复实线

        // 双环圆点标记
        for (FaceLandmarks.Point p : points) {
            double px = p.x() * scaleX;
            double py = p.y() * scaleY;
            // 外环：白色底
            gc.setFill(Color.rgb(255, 255, 255, 0.9));
            gc.fillOval(px - radius - 1, py - radius - 1, (radius + 1) * 2, (radius + 1) * 2);
            // 内环：绿色/橙色
            gc.setFill(Color.web(color));
            gc.fillOval(px - radius, py - radius, radius * 2, radius * 2);
        }
    }

    // ========== 网络状态监测 ==========

    /**
     * 启动网络状态监测，每 10 秒检测一次网络连通性。
     * 通过尝试连接 DNS 服务器（114.114.114.114）判断网络是否可用。
     */
    private void startNetworkMonitor() {
        Timeline networkTimeline = new Timeline(new KeyFrame(Duration.seconds(10), e -> {
            new Thread(() -> {
                boolean online = checkNetwork();
                Platform.runLater(() -> updateNetworkStatus(online));
            }, "network-monitor").start();
        }));
        networkTimeline.setCycleCount(Animation.INDEFINITE);
        networkTimeline.play();
        // 立即检测一次
        new Thread(() -> {
            boolean online = checkNetwork();
            Platform.runLater(() -> updateNetworkStatus(online));
        }, "network-monitor-init").start();
    }

    private boolean checkNetwork() {
        return com.fatigue.util.NetworkUtils.isNetworkAvailable();
    }

    private void updateNetworkStatus(boolean online) {
        if (networkLabel == null || networkDot == null) return;
        if (online) {
            networkLabel.setText("网络: 已连接");
            networkDot.setFill(Color.web("#A8E6CF"));
        } else {
            networkLabel.setText("网络: 断开");
            networkDot.setFill(Color.web("#FF8B94"));
        }
    }

    // ========== 云端智能体建议显示 ==========

    /**
     * 显示智能体建议（在底部状态栏）。
     */
    private void showAgentAdvice(String advice) {
        if (agentAdviceLabel != null) {
            agentAdviceLabel.setText(advice);
            // 5秒后清空建议
            new Timeline(new KeyFrame(Duration.seconds(5), e -> {
                if (agentAdviceLabel != null) {
                    agentAdviceLabel.setText("");
                }
            })).play();
        }
        agentAdviceLabel.setText("💡 " + advice);
        agentAdviceLabel.setTextFill(Color.web("#4A4A6A"));
        agentAdviceBar.setVisible(true);
        agentAdviceBar.setManaged(true);

        // 10秒后自动隐藏
        javafx.animation.PauseTransition delay = new javafx.animation.PauseTransition(
            javafx.util.Duration.seconds(10));
        delay.setOnFinished(e -> {
            agentAdviceBar.setVisible(false);
            agentAdviceBar.setManaged(false);
        });
        delay.play();
    }

    /**
     * 显示智能体错误信息。
     */
    private void showAgentError(String error) {
        if (agentAdviceLabel != null) {
            agentAdviceLabel.setText("智能体错误: " + error);
            // 5秒后清空错误信息
            new Timeline(new KeyFrame(Duration.seconds(5), e -> {
                if (agentAdviceLabel != null) {
                    agentAdviceLabel.setText("");
                }
            })).play();
        }
    }

    // ========== 多脸监测卡片列表 ==========

    /** 空状态提示标签（复用，避免每帧创建新 Label） */
    private Label emptyStateLabel;

    /**
     * 更新多脸监测卡片列表（右侧面板）。
     *
     * <p>性能优化：复用 FaceCardHolder 缓存的 UI 节点，仅更新文本和进度值。
     * 不再每帧 clear() + 重建整个 VBox 树，避免 JavaFX 布局重算。</p>
     */
    private void updateFaceList(List<FaceLandmarks> faces, Map<Integer, Person> faceIdentities) {
        if (faceListPane == null) return;

        if (faces == null || faces.isEmpty()) {
            // 移除所有缓存的卡片
            faceListPane.getChildren().clear();
            faceCardHolders.clear();

            // 复用空状态标签
            if (emptyStateLabel == null) {
                emptyStateLabel = new Label();
                emptyStateLabel.getStyleClass().add("empty-state-label");
                emptyStateLabel.setTextFill(Color.web("#C0C0D0"));
                emptyStateLabel.setStyle("-fx-font-size: 12px; -fx-padding: 24 0 0 0;");
            }

            if (frameProcessingService != null && frameProcessingService.isCameraObstructed()) {
                emptyStateLabel.setText("摄像头可能被遮挡");
                emptyStateLabel.setTextFill(Color.web("#FF6B6B"));
                emptyStateLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 24 0 0 0;");
            } else {
                emptyStateLabel.setText(getEmptyStateMessage());
                emptyStateLabel.setTextFill(Color.web("#C0C0D0"));
                emptyStateLabel.setStyle("-fx-font-size: 12px; -fx-padding: 24 0 0 0;");
            }

            if (!faceListPane.getChildren().contains(emptyStateLabel)) {
                faceListPane.getChildren().add(emptyStateLabel);
            }
            faceEarHistories.clear();
            faceFatigueIndices.clear();
            return;
        }

        // 移除空状态标签
        if (emptyStateLabel != null) {
            faceListPane.getChildren().remove(emptyStateLabel);
        }

        int windowSize = AppConfig.getInstance().getWindowSize();
        int faceCount = faces.size();

        // 移除不再存在的脸的卡片（人脸数减少时）
        faceCardHolders.keySet().removeIf(k -> k > faceCount);
        faceEarHistories.keySet().removeIf(k -> k > faceCount);
        faceFatigueIndices.keySet().removeIf(k -> k > faceCount);

        // 确保 faceListPane 中的子节点与缓存一致
        // （首次或缓存被清空后需要重新添加）
        if (faceListPane.getChildren().isEmpty() && !faceCardHolders.isEmpty()) {
            // 缓存存在但面板为空（不应发生，安全恢复）
            for (int i = 1; i <= faceCount; i++) {
                FaceCardHolder h = faceCardHolders.get(i);
                if (h != null) faceListPane.getChildren().add(h.card);
            }
        }

        for (int fi = 0; fi < faceCount; fi++) {
            FaceLandmarks face = faces.get(fi);
            int faceNum = fi + 1;

            double faceFatigueIndex;
            double displayEar = -1;

            if (fi == 0) {
                faceFatigueIndex = fatigueJudge.getFatigueIndex();
                displayEar = currentSmoothedEar;
                faceEarHistories.computeIfAbsent(faceNum, k -> new LinkedList<>());
            } else {
                double avgEar = earCalculator.calculateAverageEar(face);
                displayEar = avgEar;
                boolean faceEarValid = (avgEar >= 0);

                Queue<Boolean> history = faceEarHistories.computeIfAbsent(faceNum, k -> new LinkedList<>());
                double earThreshold = earCalculator.getAdaptiveThreshold(
                        AppConfig.getInstance().getEarThreshold());
                if (faceEarValid) {
                    history.add(avgEar < earThreshold);
                    while (history.size() > windowSize) {
                        history.poll();
                    }
                }
                long closedFrames = history.stream().filter(b -> b).count();
                faceFatigueIndex = history.isEmpty() ? 0.0 :
                        (double) closedFrames / history.size() * 100.0;
            }
            faceFatigueIndices.put(faceNum, faceFatigueIndex);

            // 判定疲劳状态
            double yellowThreshold = AppConfig.getInstance().getFatigueYellow();
            double redThreshold = AppConfig.getInstance().getFatigueRed();
            FatigueState faceState;
            if (faceFatigueIndex >= redThreshold) {
                faceState = FatigueState.RED;
            } else if (faceFatigueIndex >= yellowThreshold) {
                faceState = FatigueState.YELLOW;
            } else {
                faceState = FatigueState.NORMAL;
            }

            // 获取或创建卡片
            FaceCardHolder holder = faceCardHolders.get(faceNum);
            if (holder == null) {
                holder = createFaceCard(faceNum);
                faceCardHolders.put(faceNum, holder);
                faceListPane.getChildren().add(holder.card);
            }

            // 更新卡片内容（仅修改属性，不重建节点）
            Person person = faceIdentities != null ? faceIdentities.get(fi) : null;
            holder.nameLabel.setText(person != null ? person.getName() : "人脸 #" + faceNum);
            holder.stateLabel.setText(faceState.getLabel());
            holder.progressBar.setProgress(faceFatigueIndex / 100.0);
            holder.progressLabel.setText(String.format("%.1f%%", faceFatigueIndex));
            holder.earLabel.setText(String.format("EAR: %.3f", displayEar));

            // 更新卡片样式类（状态变化时）
            String targetClass = "face-card-" + faceState.name().toLowerCase();
            if (!holder.card.getStyleClass().contains(targetClass)) {
                holder.card.getStyleClass().removeAll("face-card-normal", "face-card-mild", "face-card-severe");
                holder.card.getStyleClass().add(targetClass);
            }
        }
    }

    /**
     * 创建单个人脸监测卡片（仅在新增人脸时调用）。
     */
    private FaceCardHolder createFaceCard(int faceNum) {
        VBox card = new VBox(8);
        card.getStyleClass().addAll("face-card", "face-card-normal");

        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);

        Label nameLabel = new Label("人脸 #" + faceNum);
        nameLabel.getStyleClass().add("face-number");
        nameLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        Label stateLabel = new Label("正常");
        stateLabel.getStyleClass().add("face-state");
        stateLabel.setStyle("-fx-font-size: 12px;");

        header.getChildren().addAll(nameLabel, stateLabel);
        VBox.setMargin(header, new Insets(8, 8, 0, 8));

        HBox progressBox = new HBox(8);
        progressBox.setAlignment(Pos.CENTER_LEFT);
        progressBox.setMaxWidth(200);

        ProgressBar progressBar = new ProgressBar();
        progressBar.setProgress(0);
        progressBar.getStyleClass().addAll("metric-bar", "metric-bar");
        progressBar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progressBar, Priority.ALWAYS);
        progressBar.setPrefHeight(12);

        Label progressLabel = new Label("0.0%");
        progressLabel.setStyle("-fx-font-size: 11px;");

        progressBox.getChildren().addAll(progressBar, progressLabel);
        VBox.setMargin(progressBox, new Insets(0, 8, 0, 8));

        Label earLabel = new Label("EAR: -1.000");
        earLabel.getStyleClass().add("ear-value");
        earLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #888;");
        VBox.setMargin(earLabel, new Insets(0, 8, 8, 8));

        card.getChildren().addAll(header, progressBox, earLabel);
        return new FaceCardHolder(card, nameLabel, stateLabel, progressBar, progressLabel, earLabel);
    }

    // ========== 水下波纹动画 ==========

    private void initWaveAnimation() {
        // 创建波纹画布并添加到 videoPane
        waveCanvas = new Canvas(640, 480);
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
                        double y = waveCanvas.getHeight() / 2 +
                                  amplitude * Math.sin(x * frequency + timeOffset);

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