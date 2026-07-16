package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.model.OcclusionHint;
import com.fatigue.service.*;
import com.fatigue.service.pipeline.DetectionPipeline;
import com.fatigue.db.DatabaseManager;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.db.entity.Record;
import com.fatigue.db.entity.Session;
import com.fatigue.util.FrameConverter;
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
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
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
 *   FaceDetector (Frame → FaceLandmarks)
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
    private final FaceDetector faceDetector = new FaceDetector();
    private final EarCalculator earCalculator = new EarCalculator();
    private final FatigueJudge fatigueJudge = new FatigueJudge();
    private final FrameConverter frameConverter = new FrameConverter();
    private final AutoExposureService autoExposureService = new AutoExposureService();
    private final EarBaselineManager baselineManager = new EarBaselineManager();
    private DetectionPipeline detectionPipeline;  // 重构后的检测流水线编排器

    // ========== 数据库与人脸识别 ==========

    /** 数据访问层（可选，数据库未启用时为 null） */
    private FaceDataRepository faceDataRepository;

    /** 人脸识别服务（可选） */
    private FaceRecognitionService faceRecognitionService;

    /** 人脸注册管理（可选） */
    private PersonRegistry personRegistry;

    // ========== 运行时状态 ==========

    /** 当前监测会话（数据库持久化用，可选） */
    private Session currentSession;

    /** Record 定期刷新计数器 */
    private int recordFlushCounter = 0;

    /** 每 N 帧刷新一次 Record 缓冲区 */
    private static final int RECORD_FLUSH_INTERVAL = 30;

    /** 上一次识别到的人（避免重复日志） */
    private Person lastIdentifiedPerson;

    /** EAR 平滑用的历史队列（最近 5 帧） */
    private final Queue<Double> earHistory = new LinkedList<>();
    private static final int EAR_SMOOTH_WINDOW = 5;

    /** 帧率计算 */
    private long lastFpsTime = System.currentTimeMillis();
    private int frameCount = 0;

    /** 报警音效（只在 RED 状态播放，避免重复触发） */
    private Media alarmMedia;
    private MediaPlayer alarmPlayer;
    private FatigueState lastAlertState = FatigueState.NORMAL;

    /** 监测开始时间（用于计算运行时长） */
    private long monitorStartTime = 0;

    /** 连续无人脸帧计数器（用于 face.lost.timeout 超时重置） */
    private int noFaceFrameCount = 0;

    /** 每张脸的 EAR 历史记录（用于计算每脸疲劳指数），key = 人脸编号(1-based) */
    private final Map<Integer, Queue<Boolean>> faceEarHistories = new HashMap<>();

    /** 每张脸的疲劳指数缓存（供 UI 列表显示），key = 人脸编号(1-based) */
    private final Map<Integer, Double> faceFatigueIndices = new HashMap<>();

    /** 最后有效的 EAR 值（用于眼睛短暂不可见时的回退，避免疲劳值突变） */
    private double lastValidEar = -1;

    /** 【Issue #3 修复】最后有效的原始 EAR 值（用于 EAR 跳跃检测） */
    private double lastValidRawEar = -1;

    /** 【Issue #3 修复】EAR 跳跃阈值：如果 EAR 变化超过此值，认为是关键点跳跃而非真实闭眼 */
    private static final double EAR_JUMP_THRESHOLD = 0.25;

    /** C1: 陈旧 EAR 回退帧计数器 — 超过 MAX_STALE_FRAMES 后停止回放 */
    private int staleEarFrameCount = 0;

    /** C1: 最大回退帧数（约 0.8 秒 @15fps），超过后注入"不确定"状态 */
    private static final int MAX_STALE_FRAMES = 12;

    /** C2: 当前帧是否在使用回退 EAR（用于判断是否更新自适应系统） */
    private boolean usingFallbackEar = false;

    /** 当前帧的平滑 EAR 值（供 updateFaceList 使用） */
    private double currentSmoothedEar = 0.0;

    /** 当前帧的 EAR 是否有效（供 updateFaceList 使用） */
    private boolean currentEarValid = false;

    /** 运行时长定时器（每秒更新 timeLabel） */
    private Timeline timerTimeline;

    /** 遮挡提示状态 */
    private OcclusionHint currentOcclusionHint = OcclusionHint.NONE;

    /** 遮挡提示防抖计数器（连续帧计数，避免瞬时遮挡误报） */
    private int occlusionFrameCount = 0;

    /** 遮挡提示触发所需连续帧数（约 0.3 秒 @15fps） */
    private static final int OCCLUSION_DEBOUNCE_FRAMES = 5;

    /** 水下波纹动画 */
    private Timeline waveTimeline;
    private Canvas waveCanvas;
    private double wavePhase = 0;

    /** 云端智能体客户端 */
    private AgentClient agentClient;

    /** 智能体建议显示标签 */
    @FXML
    private Label agentAdviceLabel;

    /** 【Issue #4 修复】连续暗帧无人脸计数器（用于检测摄像头遮挡） */
    private int consecutiveDarkNoFaceFrames = 0;

    /** 【Issue #4 修复】摄像头遮挡判定阈值：连续多少帧暗帧无人脸才认为遮挡 */
    private static final int CAMERA_OBSTRUCTION_THRESHOLD = 30; // 约 2 秒 @15fps

    /** 【Issue #4 修复】暗帧亮度阈值：低于此值认为是暗帧 */
    private static final double DARK_FRAME_BRIGHTNESS = 60.0;

    /** 【Issue #4 修复】当前是否检测到摄像头遮挡 */
    private boolean cameraObstructed = false;

    /** 【Issue #5 修复】当前是否处于演示模式（无摄像头时自动生成模拟数据） */
    private boolean demoMode = false;

    /** 【Issue #5 修复】演示模式下的模拟 EAR 值 */
    private double demoEarValue = 0.3;

    /** 【Issue #5 修复】演示模式下的 EAR 变化方向（用于模拟眨眼） */
    private double demoEarDirection = -0.02;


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

        // 2. 初始化人脸检测器（保留旧实例用于向后兼容）
        faceDetector.init();

        // 2.1 初始化新的 FaceDetectorService 并创建检测流水线编排器（重构核心）
        FaceDetectorService faceDetectorService = new FaceDetectorService();
        faceDetectorService.init();  // 加载 ONNX 模型和 Haar 级联
        
        detectionPipeline = new DetectionPipeline(
                faceDetectorService,
                earCalculator,
                baselineManager,
                fatigueJudge,
                autoExposureService
        );
        System.out.println("[MainController] DetectionPipeline 已初始化");

        // 2.2 初始化数据库 + 人脸识别（可选，不影响核心功能）
        initDatabaseAndRecognition(faceDetectorService);

        // 3. 加载报警音效（从配置路径加载，支持 MP3/MP4/WAV）
        loadAlarmSound();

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
        agentClient = AgentClient.getInstance();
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
                startNewSession(); // 创建数据库监测会话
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
            // 初始化数据库连接（PostgreSQL 主选，H2 降级）
            DatabaseManager dbManager = DatabaseManager.getInstance();
            dbManager.init();

            if (!dbManager.isInitialized()) {
                System.out.println("[MainController] 数据库未启用，Session/Record 持久化和人脸识别不可用");
                return;
            }

            faceDataRepository = new FaceDataRepository();
            System.out.println("[MainController] FaceDataRepository 已初始化" +
                    (dbManager.isUsingFallback() ? "（H2 降级模式）" : ""));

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
                    baselineManager,
                    fatigueJudge,
                    autoExposureService,
                    faceRecognitionService,
                    personRegistry
            );
            System.out.println("[MainController] DetectionPipeline 已升级（含人脸识别）");

        } catch (Exception e) {
            System.err.println("[MainController] 数据库/人脸识别初始化失败（不影响核心功能）: " + e.getMessage());
            faceDataRepository = null;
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
            earHistory.clear();
            faceEarHistories.clear();
            faceFatigueIndices.clear();
            lastValidEar = -1;
            lastValidRawEar = -1; // 【Issue #3 修复】重置 EAR 跳跃检测基准
            staleEarFrameCount = 0;
            usingFallbackEar = false;
            noFaceFrameCount = 0;
            consecutiveDarkNoFaceFrames = 0; // 【Issue #4 修复】重置遮挡检测计数
            cameraObstructed = false; // 【Issue #4 修复】重置遮挡状态
            frameCount = 0;
            lastFpsTime = System.currentTimeMillis();
            monitorStartTime = 0;
            timeLabel.setText("运行时长: 00:00");
            if (faceCountBadge != null) {
                faceCountBadge.setText("0");
            }
            currentOcclusionHint = OcclusionHint.NONE;
            occlusionFrameCount = 0;
            updateOcclusionHintUI();

            // 结束数据库会话，刷新剩余记录
            endCurrentSession();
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
                startNewSession();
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
        faceDetector.release();

        // 3. 停止定时器
        if (timerTimeline != null) {
            timerTimeline.stop();
        }
        if (waveTimeline != null) {
            waveTimeline.stop();
        }

        // 4. 释放报警音效
        if (alarmPlayer != null) {
            alarmPlayer.stop();
            alarmPlayer.dispose();
        }

        // 5. 关闭智能体客户端
        if (agentClient != null) {
            agentClient.shutdown();
        }

        // 6. 结束当前监测会话，刷新剩余记录
        endCurrentSession();

        // 7. 释放人脸识别服务
        if (faceRecognitionService != null) {
            faceRecognitionService.release();
        }

        // 8. 关闭数据库连接池
        try {
            DatabaseManager.getInstance().close();
        } catch (Exception e) {
            // 忽略
        }

        System.out.println("[MainController] 资源清理完成");
    }

    // ========== Session / Record 持久化管理 ==========

    /**
     * 创建新的监测会话（数据库启用时）。
     */
    private void startNewSession() {
        if (faceDataRepository == null) return;
        try {
            currentSession = new Session();
            // 如果当前有识别到的人，关联 personId
            if (lastIdentifiedPerson != null) {
                currentSession.setPersonId(lastIdentifiedPerson.getId());
            }
            long sessionId = faceDataRepository.insertSession(currentSession);
            if (sessionId > 0) {
                currentSession.setId(sessionId);
                System.out.println("[MainController] 新会话已创建: sessionId=" + sessionId);
            }
        } catch (Exception e) {
            System.err.println("[MainController] 创建会话失败: " + e.getMessage());
            currentSession = null;
        }
    }

    /**
     * 结束当前监测会话，汇总统计数据并写入数据库。
     */
    private void endCurrentSession() {
        if (faceDataRepository == null || currentSession == null) return;
        try {
            // 刷新缓冲区中剩余的 Record
            int flushed = faceDataRepository.flushRecords();
            if (flushed > 0) {
                System.out.println("[MainController] 刷新剩余 " + flushed + " 条记录");
            }

            // 汇总会话统计
            long elapsed = monitorStartTime > 0
                    ? (System.currentTimeMillis() - monitorStartTime) / 1000 : 0;
            currentSession.setDurationSeconds(elapsed);
            currentSession.setEndTime(java.time.LocalDateTime.now());
            currentSession.setFinalState(fatigueJudge.getCurrentState().name());

            faceDataRepository.endSession(currentSession);
            System.out.println("[MainController] 会话已结束: sessionId=" + currentSession.getId() +
                    ", 时长=" + elapsed + "s");
            currentSession = null;
            recordFlushCounter = 0;
            lastIdentifiedPerson = null;
        } catch (Exception e) {
            System.err.println("[MainController] 结束会话失败: " + e.getMessage());
            currentSession = null;
        }
    }

    /**
     * 将当前帧数据缓冲为 Record（定期批量刷新）。
     */
    private void bufferCurrentRecord(com.fatigue.service.pipeline.PipelineResult result) {
        if (faceDataRepository == null || currentSession == null) return;
        try {
            Record record = new Record(
                    currentSession.getId(),
                    result.getDetectedFaces().size(),
                    result.getAverageEar(),
                    result.isEarValid(),
                    result.getFatigueIndex(),
                    result.getFatigueState().name(),
                    result.getBestFaceQuality().name(),
                    result.getConfidence()
            );
            faceDataRepository.bufferRecord(record);

            // 定期刷新
            recordFlushCounter++;
            if (recordFlushCounter >= RECORD_FLUSH_INTERVAL) {
                faceDataRepository.flushRecords();
                recordFlushCounter = 0;
            }
        } catch (Exception e) {
            // 静默失败，不影响主流程
        }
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
        boolean saved = SettingsDialog.show(owner, faceDetector, personRegistry);
        if (saved) {
            System.out.println("[MainController] 设置已保存，配置已热加载");
            // 重新加载报警音效
            loadAlarmSound();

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
     * 从配置路径加载报警音效文件。
     * 支持从 classpath 资源或文件系统路径加载。
     */
    private void loadAlarmSound() {
        try {
            String alarmPath = AppConfig.getInstance().getAlarmSoundPath();
            java.io.File alarmFile = new java.io.File(alarmPath);
            String soundUrl;
            if (alarmFile.exists()) {
                soundUrl = alarmFile.toURI().toString();
            } else {
                // 尝试从 classpath 加载
                java.net.URL resource = getClass().getResource("/" + alarmPath);
                if (resource != null) {
                    soundUrl = resource.toExternalForm();
                } else {
                    System.err.println("[MainController] 报警音效文件未找到: " + alarmPath);
                    alarmMedia = null;
                    return;
                }
            }
            alarmMedia = new Media(soundUrl);
            System.out.println("[MainController] 报警音效已加载: " + alarmPath);
        } catch (Exception e) {
            System.err.println("[MainController] 报警音效加载失败: " + e.getMessage());
            alarmMedia = null;
        }
    }

    /**
     * 处理每一帧的核心逻辑 — 由 CameraService 在非 UI 线程回调。
     *
     * <p>此方法运行在摄像头线程中，所有 UI 更新必须包裹在 Platform.runLater 中。</p>
     *
     * <p>帧处理流程：FrameConverter → FaceDetector → EarCalculator → FatigueJudge → Platform.runLater UI 更新</p>
     *
     * @param frame 摄像头原始帧
     */
    private void processFrame(org.bytedeco.javacv.Frame frame) {
        // 【Issue #5 修复】演示模式：如果处于演示模式，则跳过摄像头帧处理，直接生成模拟数据
        if (demoMode) {
            javafx.scene.image.Image fxImage = null;
            List<FaceLandmarks> faces = generateDemoFace();
            processDemoFrame(faces, fxImage);
            return;
        }

        // 【重构核心】使用 DetectionPipeline 处理帧（自动曝光 → 人脸检测 → EAR计算 → 疲劳判定）
        com.fatigue.service.pipeline.PipelineResult pipelineResult = detectionPipeline.processFrame(frame);

        // 注意：frameConverter.convert() 仍需在 Pipeline 处理后调用，因为 Pipeline 不返回 JavaFX Image
        javafx.scene.image.Image fxImage = frameConverter.convert(frame);

        // 从 PipelineResult 提取数据供后续使用
        List<FaceLandmarks> faces = pipelineResult.getDetectedFaces();
        boolean faceDetected = !pipelineResult.isNoFace();
        double rawEar = pipelineResult.getAverageEar();
        boolean earValid = pipelineResult.isEarValid();
        FaceLandmarks primaryFace = faceDetected ? faces.get(0) : null;
        FatigueState state = FatigueState.NORMAL; // 将在 EAR 平滑后由 FatigueJudge 更新

        // 【旧代码已迁移到 Pipeline】Step 0-2 由 Pipeline 内部执行，此处不再重复调用
        // autoExposureService.update(frame);  // ← Pipeline Step 1
        // List<FaceLandmarks> faces = faceDetector.detectAll(frame);  // ← Pipeline Step 2
        
        // C1: 【全新方案】废除陈旧 EAR 回放 — 回放睁眼值是闭眼检测失效的根因
        // 新策略：人脸在但 EAR 无效时，保持历史不变，由最小值平滑滤波器自然捕获低 EAR
        if (faceDetected) {
            noFaceFrameCount = 0;

            if (earValid) {
                // 有效 EAR：加入平滑队列
                lastValidEar = rawEar;
                staleEarFrameCount = 0;
                usingFallbackEar = false;
                earHistory.add(rawEar);
                while (earHistory.size() > EAR_SMOOTH_WINDOW) {
                    earHistory.poll();
                }
            } else {
                // 【修复】EAR 无效（双眼完全闭合导致关键点坍塌）时：
                // 注入伪闭眼 EAR，让最小值滤波器和 FatigueJudge 感知到闭眼。
                // 保持历史不变的问题是：历史中全是睁眼的高 EAR 值，
                // 最小值滤波器输出高值 → FatigueJudge 认为"睁眼" → 闭眼检测失效。
                earHistory.add(0.005); // 伪闭眼 EAR（远低于任何阈值）
                while (earHistory.size() > EAR_SMOOTH_WINDOW) {
                    earHistory.poll();
                }
                usingFallbackEar = false;
                staleEarFrameCount++;
            }
        } else {
            // 无人脸帧：注入高伪 EAR 使疲劳指数自然衰减
            // （不再调用 onNoFaceDetected()，改用统一的滑窗衰减机制）
            earHistory.add(1.0); // 伪睁眼 EAR
            while (earHistory.size() > EAR_SMOOTH_WINDOW) {
                earHistory.poll();
            }
            noFaceFrameCount++;

            // 【Issue #4 修复】摄像头遮挡检测：检查是否连续暗帧无人脸
            double brightness = autoExposureService.getSmoothedBrightness();
            if (brightness < DARK_FRAME_BRIGHTNESS) {
                consecutiveDarkNoFaceFrames++;
                if (consecutiveDarkNoFaceFrames >= CAMERA_OBSTRUCTION_THRESHOLD && !cameraObstructed) {
                    cameraObstructed = true;
                    System.out.println("[MainController] 检测到摄像头可能被遮挡（连续 " +
                            consecutiveDarkNoFaceFrames + " 帧暗帧无人脸，亮度=" +
                            String.format("%.1f", brightness) + "）");
                }
            } else {
                consecutiveDarkNoFaceFrames = 0;
                if (cameraObstructed) {
                    cameraObstructed = false;
                    System.out.println("[MainController] 摄像头遮挡已解除（亮度恢复正常）");
                }
            }

            // 超时重置：连续 face.lost.timeout 帧无人脸则完全重置疲劳状态
            if (noFaceFrameCount >= AppConfig.getInstance().getFaceLostTimeout()) {
                fatigueJudge.reset("人脸丢失超时 (" + noFaceFrameCount + " 帧)");
                earHistory.clear();
                noFaceFrameCount = 0;
            }
        }
        
        // 【全新方案】最小值平滑滤波 — 眨眼时 EAR 急剧下降，最小值保留此信号
        // 旧方案用均值滤波，1帧低EAR + 4帧高EAR → 均值仍高于阈值，眨眼被稀释消失
        // 新方案用最小值，1帧低EAR → 输出即为低EAR，眨眼信号完整保留
        double smoothedEar;
        if (earHistory.isEmpty()) {
            smoothedEar = 0.0;
        } else {
            smoothedEar = Double.MAX_VALUE;
            for (double v : earHistory) {
                if (v < smoothedEar) smoothedEar = v;
            }
        }

        // 【全新方案】疲劳判定 — 只要检测到人脸就更新疲劳判定器
        // EAR 无效时注入伪闭眼 EAR(0.005)，最小值滤波器捕获后传给 FatigueJudge
        // 无人脸时 smoothedEar=1.0（伪睁眼），不更新以避免污染滑窗
        if (faceDetected) {
            double adaptiveThreshold = baselineManager.getCalibratedThreshold(
                    AppConfig.getInstance().getEarThreshold());
            double confidence;
            switch (primaryFace.getQuality()) {
                case HIGH: confidence = 1.0; break;
                case MEDIUM: confidence = 0.8; break;
                case LOW: confidence = 0.6; break;
                default: confidence = 0.3; break;
            }
            // EAR 无效时降低置信度（数据质量不确定，但仍可能是闭眼）
            if (!earValid) {
                confidence = Math.min(confidence, 0.4);
            }
            fatigueJudge.update(smoothedEar, adaptiveThreshold, confidence);
            state = fatigueJudge.getCurrentState();
        }

        // 存储当前帧状态供 updateFaceList 使用
        currentSmoothedEar = smoothedEar;
        currentEarValid = earValid;

        // Step 3.6: 遮挡提示判定
        OcclusionHint frameHint;
        if (!faceDetected) {
            frameHint = OcclusionHint.NO_FACE;
        } else if (!earValid) {
            // 【修复】EAR 无效优先判定为眼部遮挡（闭眼），而非"无人脸"。
            // 闭眼时 assessQuality 返回 INVALID（关键点坍塌），但人脸实际在，
            // 如果先判 INVALID 会误显示"无人脸"，掩盖真正的闭眼问题。
            frameHint = OcclusionHint.EYES_OCCLUDED;
        } else if (primaryFace.getQuality() == FaceQuality.INVALID) {
            frameHint = OcclusionHint.NO_FACE;
        } else if (primaryFace.getQuality() == FaceQuality.LOW) {
            frameHint = OcclusionHint.LOW_QUALITY;
        } else {
            frameHint = OcclusionHint.NONE;
        }

        // 防抖：状态变化时重置计数，连续 N 帧才切换
        if (frameHint != OcclusionHint.NONE && frameHint != currentOcclusionHint) {
            occlusionFrameCount++;
            if (occlusionFrameCount >= OCCLUSION_DEBOUNCE_FRAMES) {
                currentOcclusionHint = frameHint;
                occlusionFrameCount = 0;
            }
        } else if (frameHint == OcclusionHint.NONE) {
            currentOcclusionHint = OcclusionHint.NONE;
            occlusionFrameCount = 0;
        }

        // 周期性诊断日志（每 30 帧输出一次，约 1 秒）
        if (frameCount % 30 == 0) {
            double adaptiveThr = baselineManager.getCalibratedThreshold(
                    AppConfig.getInstance().getEarThreshold());
            System.out.printf("[DEBUG] 帧#%d | 人脸:%s | EAR原始:%.4f | EAR平滑:%.4f | " +
                            "earValid:%s | 基线:%.4f | 自适应阈值:%.4f | 疲劳:%.1f | 状态:%s | " +
                            "亮度:%.1f | 曝光调整:%d%n",
                    frameCount, faceDetected, rawEar, smoothedEar, earValid,
                    baselineManager.getBaselineEar(),
                    adaptiveThr,
                    fatigueJudge.getFatigueIndex(), state,
                    autoExposureService.getSmoothedBrightness(),
                    AppConfig.getInstance().getAutoExposureAdjustment());
        }

        // Step 5: 帧率计算
        frameCount++;
        long now = System.currentTimeMillis();
        double fps = 0;
        if (now - lastFpsTime >= 1000) {
            fps = frameCount * 1000.0 / (now - lastFpsTime);
            frameCount = 0;
            lastFpsTime = now;
        }

        // Step 5.5: 人脸识别联动 — 更新识别到的人员、关联会话
        Person identified = pipelineResult.getIdentifiedPerson();
        if (identified != null && (lastIdentifiedPerson == null ||
                !identified.getId().equals(lastIdentifiedPerson.getId()))) {
            lastIdentifiedPerson = identified;
            // 将当前会话关联到识别到的人
            if (currentSession != null &&
                    (currentSession.getPersonId() == null || currentSession.getPersonId() == 0L)) {
                currentSession.setPersonId(identified.getId());
                try {
                    faceDataRepository.endSession(currentSession); // 更新 personId
                } catch (Exception e) {
                    // 静默
                }
            }
        }

        // Step 5.6: 缓冲当前帧检测记录到数据库
        bufferCurrentRecord(pipelineResult);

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

            // 报警逻辑
            if (finalState == FatigueState.RED && lastAlertState != FatigueState.RED) {
                if (alarmMedia != null) {
                    if (alarmPlayer != null) {
                        alarmPlayer.stop();
                        alarmPlayer.dispose();
                    }
                    alarmPlayer = new MediaPlayer(alarmMedia);
                    
                    // 应用截取时间
                    double trimStart = AppConfig.getInstance().getAlarmTrimStart();
                    double trimEnd = AppConfig.getInstance().getAlarmTrimEnd();
                    if (trimStart >= 0 && trimEnd > trimStart) {
                        alarmPlayer.seek(javafx.util.Duration.seconds(trimStart));
                        // 使用 AnimationTimer 在到达结束时间时停止
                        final javafx.animation.AnimationTimer trimTimer = new javafx.animation.AnimationTimer() {
                            @Override
                            public void handle(long now) {
                                if (alarmPlayer != null && alarmPlayer.getCurrentTime() != null
                                        && alarmPlayer.getCurrentTime().toSeconds() >= trimEnd) {
                                    alarmPlayer.stop();
                                    this.stop();
                                }
                            }
                        };
                        trimTimer.start();
                    }
                    
                    alarmPlayer.play();
                }
                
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
            }
            lastAlertState = finalState;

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

    /**
     * 【Issue #5 修复】演示模式下的帧处理逻辑
     *
     * @param faces 模拟的人脸数据
     * @param fxImage 模拟的图像
     */
    private void processDemoFrame(List<FaceLandmarks> faces, javafx.scene.image.Image fxImage) {
        // 演示模式下的帧处理逻辑
        double rawEar = demoEarValue;
        boolean faceDetected = !faces.isEmpty();
        boolean earValid = true; // 演示模式下始终有效
        FaceLandmarks primaryFace = faceDetected ? faces.get(0) : null;

        if (faceDetected) {
            noFaceFrameCount = 0; // 有人脸时重置计数

            // 演示模式下模拟眨眼行为
            if (demoEarValue <= 0.15 || demoEarValue >= 0.4) {
                demoEarDirection = -demoEarDirection; // 反转方向
            }
            demoEarValue += demoEarDirection; // 更新模拟 EAR 值
            rawEar = demoEarValue;

            // 模拟有效 EAR 的处理
            lastValidEar = rawEar;
            lastValidRawEar = rawEar; // 【Issue #3 修复】更新跳跃检测基准
            staleEarFrameCount = 0;
            usingFallbackEar = false;
            earHistory.add(rawEar);
            while (earHistory.size() > EAR_SMOOTH_WINDOW) {
                earHistory.poll();
            }
        } else {
            // 演示模式下模拟无人脸情况
            fatigueJudge.onNoFaceDetected();
            noFaceFrameCount++;
            if (noFaceFrameCount >= AppConfig.getInstance().getFaceLostTimeout()) {
                fatigueJudge.reset("人脸丢失超时 (" + noFaceFrameCount + " 帧)");
                noFaceFrameCount = 0;
            }
        }
        double smoothedEar = earCalculator.smoothEar(
                earHistory.stream().mapToDouble(Double::doubleValue).toArray()
        );

        // 演示模式下的自适应校准
        if (earValid && !usingFallbackEar) {
            earCalculator.updateBaseline(smoothedEar);
            earCalculator.updateEarRange(rawEar);
        }

        // 演示模式下的疲劳判定
        if (earValid) {
            double adaptiveThreshold = earCalculator.getAdaptiveThreshold(
                    AppConfig.getInstance().getEarThreshold());
            double confidence = usingFallbackEar ? 0.3 : 1.0;
            fatigueJudge.update(smoothedEar, adaptiveThreshold, confidence);
        }
        FatigueState state = fatigueJudge.getCurrentState();

        // 存储当前帧状态供 updateFaceList 使用
        currentSmoothedEar = smoothedEar;
        currentEarValid = earValid;

        // 演示模式下的帧率计算
        frameCount++;
        long now = System.currentTimeMillis();
        double displayFps = 0;
        if (now - lastFpsTime >= 1000) {
            displayFps = frameCount * 1000.0 / (now - lastFpsTime);
            frameCount = 0;
            lastFpsTime = now;
        }

        final double finalDisplayFps = displayFps;
        final boolean detected = faceDetected;
        final FaceLandmarks finalPrimaryFace = primaryFace;
        final FatigueState finalState = state;

        // 演示模式下的 UI 更新
        Platform.runLater(() -> {
            // 更新视频画面为演示模式提示
            if (fxImage != null) {
                videoView.setImage(fxImage);
            } else {
                javafx.scene.canvas.Canvas canvas = new javafx.scene.canvas.Canvas(640, 480);
                javafx.scene.canvas.GraphicsContext gc = canvas.getGraphicsContext2D();
                gc.setFill(javafx.scene.paint.Color.BLACK);
                gc.fillRect(0, 0, 640, 480);
                gc.setFill(javafx.scene.paint.Color.WHITE);
                gc.fillText("演示模式", 300, 240);
                gc.setFill(javafx.scene.paint.Color.GRAY);
                gc.fillText("模拟人脸检测和疲劳监测", 260, 260);
                videoView.setImage(canvas.snapshot(null, null));
            }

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

            if (finalState == FatigueState.RED && lastAlertState != FatigueState.RED) {
                if (alarmMedia != null) {
                    if (alarmPlayer != null) {
                        alarmPlayer.stop();
                        alarmPlayer.dispose();
                    }
                    alarmPlayer = new MediaPlayer(alarmMedia);

                    double trimStart = AppConfig.getInstance().getAlarmTrimStart();
                    double trimEnd = AppConfig.getInstance().getAlarmTrimEnd();
                    if (trimStart >= 0 && trimEnd > trimStart) {
                        alarmPlayer.seek(javafx.util.Duration.seconds(trimStart));
                        final javafx.animation.AnimationTimer trimTimer = new javafx.animation.AnimationTimer() {
                            @Override
                            public void handle(long now) {
                                if (alarmPlayer != null && alarmPlayer.getCurrentTime() != null
                                        && alarmPlayer.getCurrentTime().toSeconds() >= trimEnd) {
                                    alarmPlayer.stop();
                                    this.stop();
                                }
                            }
                        };
                        trimTimer.start();
                    }

                    alarmPlayer.play();
                }

                if (AppConfig.getInstance().isNotificationEnabled()) {
                    javafx.application.Platform.runLater(() -> {
                        NotificationPopup.show(
                                "演示模式 - 疲劳警告！",
                                "检测到严重疲劳状态，请立即休息！",
                                FatigueState.RED
                        );
                    });
                }
            }
            lastAlertState = finalState;

            if (detected) {
                modelLabel.setText(String.format("演示: FaceMesh (%d pts)", faces.size() * 478));
            } else {
                modelLabel.setText("演示: FaceMesh (模拟)");
            }

            statusIndicator.setFill(Color.web("#FFFF00"));
        });
    }

    // ========== 遮挡提示 UI ==========

    /**
     * 更新遮挡提示叠加层的显示/隐藏。
     * 仅在 EYES_OCCLUDED 状态时显示提示横幅。
     */
    private void updateOcclusionHintUI() {
        if (occlusionHintLabel == null) return;

        if (currentOcclusionHint == OcclusionHint.EYES_OCCLUDED) {
            occlusionHintLabel.setText(currentOcclusionHint.getMessage());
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
        return currentOcclusionHint.getMessage().isEmpty()
                ? "暂无检测到人脸"
                : currentOcclusionHint.getMessage();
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

    /**
     * 【Issue #5 修复】生成演示模式下的模拟人脸数据
     *
     * @return 包含模拟人脸关键点的列表
     */
    List<FaceLandmarks> generateDemoFace() {
        List<FaceLandmarks> faces = new LinkedList<>();

        // 创建模拟的人脸关键点
        java.util.ArrayList<FaceLandmarks.Point> points = new java.util.ArrayList<>();

        // 生成一个简单的人脸轮廓（478个点中的部分关键点）
        // 中心位置
        double centerX = 0.5;
        double centerY = 0.5;
        double faceRadius = 0.2;

        // 添加眼睛关键点（左右眼各8个点，用于EAR计算）
        // 左眼关键点
        for (int i = 0; i < 8; i++) {
            double angle = 2 * Math.PI * i / 8;
            double x = centerX - 0.1 + 0.02 * Math.cos(angle);
            double y = centerY - 0.05 + 0.01 * Math.sin(angle);
            points.add(new FaceLandmarks.Point(x, y, 0.0));
        }

        // 右眼关键点
        for (int i = 0; i < 8; i++) {
            double angle = 2 * Math.PI * i / 8;
            double x = centerX + 0.1 + 0.02 * Math.cos(angle);
            double y = centerY - 0.05 + 0.01 * Math.sin(angle);
            points.add(new FaceLandmarks.Point(x, y, 0.0));
        }

        // 填充剩余的关键点，使其总数达到478个
        // 我们用一些默认值填充其余点位
        for (int i = 16; i < 478; i++) {
            // 随机生成一些合理的位置
            double x = Math.random() * 0.8 + 0.1; // [0.1, 0.9]
            double y = Math.random() * 0.8 + 0.1; // [0.1, 0.9]
            points.add(new FaceLandmarks.Point(x, y, 0.0));
        }

        // 创建FaceLandmarks对象，使用640x480的分辨率
        FaceLandmarks face = new FaceLandmarks(points, 640, 480);
        faces.add(face);

        return faces;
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
            boolean leftContourOk = leftEarValid && FaceDetector.isValidEye(
                    normalizePoints(leftContour, face.getImageWidth(), face.getImageHeight()));
            boolean rightContourOk = rightEarValid && FaceDetector.isValidEye(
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
                    new double[]{demoMode ? demoEarValue : currentSmoothedEar});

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
        // 使用 TCP 连接检测代替 ICMP ping，避免 Windows 防火墙拦截 ICMP 导致误判
        try (java.net.Socket socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress("114.114.114.114", 53), 3000);
            return true;
        } catch (Exception e) {
            // 如果第一个 DNS 不通，再试一个备用
            try (java.net.Socket socket = new java.net.Socket()) {
                socket.connect(new java.net.InetSocketAddress("223.5.5.5", 53), 3000);
                return true;
            } catch (Exception e2) {
                return false;
            }
        }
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

    /**
     * 更新多脸监测卡片列表（右侧面板）。
     *
     * <p>显示每个人脸的编号、疲劳指数、状态、EAR值等信息。</p>
     */
    private void updateFaceList(List<FaceLandmarks> faces, Map<Integer, Person> faceIdentities) {
        if (faceListPane == null) return;
        faceListPane.getChildren().clear();

        if (faces == null || faces.isEmpty()) {
            // 【Issue #4 修复】如果检测到摄像头遮挡，显示遮挡提示
            if (cameraObstructed) {
                Label obstructionLabel = new Label("摄像头可能被遮挡");
                obstructionLabel.getStyleClass().add("empty-state-label");
                obstructionLabel.setTextFill(Color.web("#FF6B6B"));
                obstructionLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 24 0 0 0;");
                faceListPane.getChildren().add(obstructionLabel);

                Label hintLabel = new Label("请检查摄像头是否被物体遮挡");
                hintLabel.setTextFill(Color.web("#C0C0D0"));
                hintLabel.setStyle("-fx-font-size: 11px; -fx-padding: 8 0 0 0;");
                faceListPane.getChildren().add(hintLabel);
            } else {
                Label emptyLabel = new Label("暂无检测到人脸");
                emptyLabel.getStyleClass().add("empty-state-label");
                emptyLabel.setTextFill(Color.web("#C0C0D0"));
                emptyLabel.setStyle("-fx-font-size: 12px; -fx-padding: 24 0 0 0;");
                faceListPane.getChildren().add(emptyLabel);
            }
            faceEarHistories.clear();
            faceFatigueIndices.clear();
            return;
        }

        int windowSize = AppConfig.getInstance().getWindowSize();

        for (int fi = 0; fi < faces.size(); fi++) {
            FaceLandmarks face = faces.get(fi);
            int faceNum = fi + 1;

            double faceFatigueIndex;
            double displayEar = -1; // 用于 UI 显示的 EAR 值

            if (fi == 0) {
                // 主脸：直接使用 processFrame() 中已计算的疲劳指数
                // （已包含自适应阈值 + lastValidEar 回退）
                faceFatigueIndex = fatigueJudge.getFatigueIndex();
                displayEar = currentSmoothedEar; // 使用 processFrame 中的平滑 EAR
                faceEarHistories.computeIfAbsent(faceNum, k -> new LinkedList<>());
            } else {
                // 次要人脸：独立计算（使用自适应阈值）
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
                // EAR 无效时不注入任何值，保持窗口稳定
                long closedFrames = history.stream().filter(b -> b).count();
                faceFatigueIndex = history.isEmpty() ? 0.0 :
                        (double) closedFrames / history.size() * 100.0;
            }
            faceFatigueIndices.put(faceNum, faceFatigueIndex);

            // 根据疲劳指数判定疲劳状态
            double yellowThreshold = AppConfig.getInstance().getFatigueYellow();
            double redThreshold = AppConfig.getInstance().getFatigueRed();
            FatigueState faceState;
            String stateStyleClass;
            if (faceFatigueIndex >= redThreshold) {
                faceState = FatigueState.RED;
                stateStyleClass = "face-card-severe";
            } else if (faceFatigueIndex >= yellowThreshold) {
                faceState = FatigueState.YELLOW;
                stateStyleClass = "face-card-mild";
            } else {
                faceState = FatigueState.NORMAL;
                stateStyleClass = "face-card-normal";
            }

            // 清理不再存在的脸的记录
            if (fi == faces.size() - 1) {
                faceEarHistories.keySet().removeIf(k -> k > faces.size());
                faceFatigueIndices.keySet().removeIf(k -> k > faces.size());
            }

            // ===== 构建卡片 VBox =====
            VBox card = new VBox(8);
            card.getStyleClass().addAll("face-card", stateStyleClass);

            // --- 卡片头部：识别姓名（已识别）或编号（未识别） + 状态 ---
            HBox header = new HBox(8);
            header.setAlignment(Pos.CENTER_LEFT);

            Person person = faceIdentities != null ? faceIdentities.get(fi) : null;
            String displayName;
            if (person != null) {
                displayName = person.getName();   // 已识别：只显示姓名，去掉编号
            } else {
                displayName = "人脸 #" + faceNum;  // 未识别：保持原编号格式
            }
            Label numLabel = new Label(displayName);
            numLabel.getStyleClass().add("face-number");
            numLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

            Label stateLabel = new Label(faceState.getLabel());
            stateLabel.getStyleClass().add("face-state");
            stateLabel.setStyle("-fx-font-size: 12px;");

            header.getChildren().addAll(numLabel, stateLabel);
            VBox.setMargin(header, new Insets(8, 8, 0, 8));

            // --- 疲劳指数进度条 ---
            HBox progressBox = new HBox(8);
            progressBox.setAlignment(Pos.CENTER_LEFT);
            progressBox.setMaxWidth(200);

            ProgressBar progressBar = new ProgressBar();
            progressBar.setProgress(faceFatigueIndex / 100.0);
            progressBar.getStyleClass().addAll("metric-bar",
                    faceState == FatigueState.RED ? "metric-bar-severe" :
                    faceState == FatigueState.YELLOW ? "metric-bar-mild" : "metric-bar");
            progressBar.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(progressBar, Priority.ALWAYS);
            progressBar.setPrefHeight(12);

            Label progressLabel = new Label(String.format("%.1f%%", faceFatigueIndex));
            progressLabel.setStyle("-fx-font-size: 11px;");

            progressBox.getChildren().addAll(progressBar, progressLabel);
            VBox.setMargin(progressBox, new Insets(0, 8, 0, 8));

            // --- EAR 值显示 ---
            Label earLabel = new Label(String.format("EAR: %.3f", displayEar));
            earLabel.getStyleClass().add("ear-value");
            earLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #888;");
            VBox.setMargin(earLabel, new Insets(0, 8, 8, 8));

            card.getChildren().addAll(header, progressBox, earLabel);

            faceListPane.getChildren().add(card);
        }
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