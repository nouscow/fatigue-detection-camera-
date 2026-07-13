package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.model.OcclusionHint;
import com.fatigue.service.*;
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

    // ========== 运行时状态 ==========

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

    /** C1: 陈旧 EAR 回退帧计数器 — 超过 MAX_STALE_FRAMES 后停止回放 */
    private int staleEarFrameCount = 0;

    /** C1: 最大回退帧数（约 2 秒 @15fps），超过后注入"不确定"状态 */
    private static final int MAX_STALE_FRAMES = 30;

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
        faceDetector.init();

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
                updateSourceModeLabel();
            } catch (Exception e) {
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
            staleEarFrameCount = 0;
            usingFallbackEar = false;
            noFaceFrameCount = 0;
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
        } else {
            try {
                activeSource.start();
                monitorStartTime = System.currentTimeMillis();
                timerTimeline.play();
                toggleButton.setText("停止监测");
                statusIndicator.setFill(Color.web("#A8E6CF"));
                updateSourceModeLabel();
            } catch (Exception e) {
                new Alert(Alert.AlertType.ERROR, "启动失败: " + e.getMessage()).showAndWait();
            }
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
        boolean saved = SettingsDialog.show(owner, faceDetector);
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
        // Step 0: 自动曝光 — 测量画面亮度并更新亮度补偿（在帧转换前执行，使后续处理使用最新亮度值）
        autoExposureService.update(frame);

        // Step 1: 帧格式转换
        javafx.scene.image.Image fxImage = frameConverter.convert(frame);

        // Step 2: 多人脸检测（返回所有人脸，按面积降序排列）
        List<FaceLandmarks> faces = faceDetector.detectAll(frame);

        // 释放克隆帧的原生内存（CameraService.clone() 分配的 buffer 必须手动释放）
        frame.close();

        // Step 3: EAR 计算（使用最大脸 = 列表第一张脸）
        double rawEar = 0.0;
        boolean faceDetected = !faces.isEmpty();
        boolean earValid = false; // EAR 值是否有效（眼睛可见）
        FaceLandmarks primaryFace = faceDetected ? faces.get(0) : null;
        if (faceDetected) {
            noFaceFrameCount = 0; // 有人脸时重置计数
            rawEar = earCalculator.calculateAverageEar(primaryFace);
            earValid = (rawEar >= 0); // -1 表示双眼都不可见

            if (earValid) {
                // 有效 EAR：更新回退值，重置陈旧计数，加入平滑队列
                lastValidEar = rawEar;
                staleEarFrameCount = 0;
                usingFallbackEar = false;
                earHistory.add(rawEar);
                while (earHistory.size() > EAR_SMOOTH_WINDOW) {
                    earHistory.poll();
                }
            } else if (lastValidEar >= 0 && staleEarFrameCount < MAX_STALE_FRAMES) {
                // C1: EAR 无效但之前有有效值，且在回退时限内：使用陈旧回退值
                rawEar = lastValidEar;
                earValid = true;
                usingFallbackEar = true;
                staleEarFrameCount++;
                earHistory.add(rawEar);
                while (earHistory.size() > EAR_SMOOTH_WINDOW) {
                    earHistory.poll();
                }
            } else {
                // C1: 回退超时或从未有过有效 EAR：注入"非闭眼"帧
                usingFallbackEar = false;
                fatigueJudge.onNoFaceDetected();
            }
        } else {
            // 无人脸帧：注入"非闭眼"帧使疲劳指数自然衰减
            fatigueJudge.onNoFaceDetected();
            noFaceFrameCount++;
            // 超时重置：连续 face.lost.timeout 帧无人脸则完全重置疲劳状态
            if (noFaceFrameCount >= AppConfig.getInstance().getFaceLostTimeout()) {
                fatigueJudge.reset("人脸丢失超时 (" + noFaceFrameCount + " 帧)");
                noFaceFrameCount = 0;
            }
        }
        double smoothedEar = earCalculator.smoothEar(
                earHistory.stream().mapToDouble(Double::doubleValue).toArray()
        );

        // Step 3.5: 自适应 EAR 基线校准 + EAR 范围追踪（仅真实有效 EAR 参与，C2: 回退 EAR 不更新自适应系统）
        if (earValid && !usingFallbackEar) {
            earCalculator.updateBaseline(smoothedEar);
            earCalculator.updateEarRange(rawEar);
        }

        // Step 4: 疲劳判定（使用自适应范围阈值，C2: 回退 EAR 使用低置信度）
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

        // Step 3.6: 遮挡提示判定（防抖：连续 N 帧才触发）
        OcclusionHint frameHint;
        if (!faceDetected) {
            frameHint = OcclusionHint.NO_FACE;
        } else if (primaryFace.getQuality() == FaceQuality.INVALID) {
            frameHint = OcclusionHint.NO_FACE;
        } else if (primaryFace.getQuality() == FaceQuality.LOW) {
            frameHint = OcclusionHint.LOW_QUALITY;
        } else if (!earValid && staleEarFrameCount >= OCCLUSION_DEBOUNCE_FRAMES) {
            frameHint = OcclusionHint.EYES_OCCLUDED;
        } else if (!earValid) {
            frameHint = currentOcclusionHint; // 保持上一帧状态，等待防抖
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
            double adaptiveThr = earCalculator.getAdaptiveThreshold(
                    AppConfig.getInstance().getEarThreshold());
            System.out.printf("[DEBUG] 帧#%d | 人脸:%s | EAR原始:%.4f | EAR平滑:%.4f | " +
                            "earValid:%s | 基线:%.4f | 自适应阈值:%.4f | 疲劳:%.1f | 状态:%s | " +
                            "亮度:%.1f | 曝光调整:%d%n",
                    frameCount, faceDetected, rawEar, smoothedEar, earValid,
                    earCalculator.getBaselineEar(),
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

        // Step 6: 在 UI 线程更新界面
        final double displayFps = fps;
        final boolean detected = faceDetected;
        Platform.runLater(() -> {
            // 更新视频画面
            if (fxImage != null) {
                videoView.setImage(fxImage);
            }

            // 绘制所有人脸的眼部关键点叠加层
            drawEyeLandmarks(faces);

            // 更新多脸监测卡片列表（右侧面板）
            updateFaceList(faces);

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
            if (state == FatigueState.RED && lastAlertState != FatigueState.RED) {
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
                                if (alarmPlayer != null && alarmPlayer.getCurrentTime().toSeconds() >= trimEnd) {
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
                        NotificationPopup.show("检测到严重疲劳状态，请注意休息！");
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
            lastAlertState = state;
        });
    }

    /**
     * 应用关闭时的清理操作。
     *
     * <p>在 App.java 的 stop() 方法中调用。</p>
     */
    public void shutdown() {
        if (timerTimeline != null) {
            timerTimeline.stop();
        }
        if (waveTimeline != null) {
            waveTimeline.stop();
        }
        if (alarmPlayer != null) {
            alarmPlayer.stop();
            alarmPlayer.dispose();
        }
        activeSource.stop();
        faceDetector.release();
        frameConverter.release();
        System.out.println("[MainController] 已关闭");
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

    // ========== 水下波纹动画 ==========

    /**
     * 初始化水下波纹动画 — 在视频区域绘制缓慢漂移的靛蓝/紫色光纹。
     */
    private void initWaveAnimation() {
        waveCanvas = new Canvas(640, 480);
        waveCanvas.setMouseTransparent(true);
        waveCanvas.setManaged(false);
        waveCanvas.getStyleClass().add("wave-canvas");

        // 插入为 StackPane 的最底层（在视频画面之前）
        videoPane.getChildren().add(0, waveCanvas);

        // 波纹动画：50ms/帧，约 20fps
        waveTimeline = new Timeline(new KeyFrame(Duration.millis(50), e -> {
            wavePhase += 0.03;
            drawWaves();
        }));
        waveTimeline.setCycleCount(Animation.INDEFINITE);
        waveTimeline.play();
    }

    /**
     * 绘制水下波纹 — 多条正弦波光纹，靛蓝/紫/浅蓝三色交替。
     */
    private void drawWaves() {
        GraphicsContext gc = waveCanvas.getGraphicsContext2D();
        double w = waveCanvas.getWidth();
        double h = waveCanvas.getHeight();
        if (w <= 0 || h <= 0) return;

        gc.clearRect(0, 0, w, h);

        // 三层波纹：绿色 → 薰衣草紫 → 暖桃
        double[][] waveConfigs = {
            // {频率, 振幅, Y偏移比例, R, G, B, 透明度}
            {0.015, 25, 0.3, 168, 230, 207, 0.4},   // 绿色光纹
            {0.012, 18, 0.55, 195, 174, 214, 0.35},  // 薰衣草紫光纹
            {0.018, 20, 0.75, 255, 211, 182, 0.3},   // 暖桃光纹
        };

        for (double[] cfg : waveConfigs) {
            double freq = cfg[0];
            double amp = cfg[1];
            double yBase = h * cfg[2];
            int r = (int) cfg[3], g = (int) cfg[4], b = (int) cfg[5];
            double alpha = cfg[6];

            gc.setStroke(Color.rgb(r, g, b, alpha));
            gc.setLineWidth(1.5);

            gc.beginPath();
            for (double x = 0; x <= w; x += 3) {
                double y = yBase + Math.sin(x * freq + wavePhase) * amp
                         + Math.sin(x * freq * 0.7 + wavePhase * 1.3) * amp * 0.4;
                if (x == 0) {
                    gc.moveTo(x, y);
                } else {
                    gc.lineTo(x, y);
                }
            }
            gc.stroke();
        }
    }

    // ========== 多脸监测卡片列表 ==========

    /**
     * 更新多脸监测卡片列表，每张脸一个卡片，包含编号、EAR 进度条、疲劳进度条和仪表环。
     *
     * @param faces 所有检测到的人脸关键点列表
     */
    private void updateFaceList(List<FaceLandmarks> faces) {
        if (faceListPane == null) return;
        faceListPane.getChildren().clear();

        if (faces == null || faces.isEmpty()) {
            Label emptyLabel = new Label(getEmptyStateMessage());
            emptyLabel.getStyleClass().add("empty-state-label");
            emptyLabel.setTextFill(Color.web("#C0C0D0"));
            emptyLabel.setStyle("-fx-font-size: 12px; -fx-padding: 24 0 0 0;");
            faceListPane.getChildren().add(emptyLabel);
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

            // --- 卡片头部：编号 + 状态 ---
            HBox header = new HBox(8);
            header.setAlignment(Pos.CENTER_LEFT);
            header.getStyleClass().add("card-header");

            Label idBadge = new Label("#" + faceNum);
            idBadge.getStyleClass().add("face-id-badge");

            Label spacer = new Label();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            Label stateLabel = new Label(faceState.getLabel());
            stateLabel.getStyleClass().add("card-state");
            stateLabel.setTextFill(Color.web(faceState.getColor()));

            header.getChildren().addAll(idBadge, spacer, stateLabel);

            // --- EAR 指标行 ---
            HBox earRow = new HBox(8);
            earRow.setAlignment(Pos.CENTER_LEFT);
            earRow.getStyleClass().add("metric-row");

            Label earLabel = new Label("EAR");
            earLabel.getStyleClass().add("metric-label");
            earLabel.setTextFill(Color.web("#8A8AA0"));
            earLabel.setMinWidth(26);

            double safeEar = Math.max(0, displayEar); // 负值时按0处理
            ProgressBar earBar = new ProgressBar(Math.max(0, Math.min(1, safeEar / 0.4)));
            earBar.getStyleClass().add("metric-bar");
            earBar.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(earBar, Priority.ALWAYS);

            Label earValue = new Label(String.format("%.3f", safeEar));
            earValue.getStyleClass().add("metric-value-text");
            earValue.setTextFill(Color.web("#4A4A6A"));
            earValue.setMinWidth(38);
            earValue.setAlignment(Pos.CENTER_RIGHT);

            earRow.getChildren().addAll(earLabel, earBar, earValue);

            // --- 疲劳指标行 ---
            HBox fatigueRow = new HBox(8);
            fatigueRow.setAlignment(Pos.CENTER_LEFT);
            fatigueRow.getStyleClass().add("metric-row");

            Label fatigueLabel = new Label("疲劳");
            fatigueLabel.getStyleClass().add("metric-label");
            fatigueLabel.setTextFill(Color.web("#8A8AA0"));
            fatigueLabel.setMinWidth(26);

            ProgressBar fatigueBar = new ProgressBar(faceFatigueIndex / 100.0);
            fatigueBar.getStyleClass().addAll("metric-bar",
                    faceState == FatigueState.RED ? "metric-bar-severe" :
                    faceState == FatigueState.YELLOW ? "metric-bar-mild" : "metric-bar");
            fatigueBar.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(fatigueBar, Priority.ALWAYS);

            Label fatigueValue = new Label(String.format("%.0f", faceFatigueIndex));
            fatigueValue.getStyleClass().add("metric-value-text");
            fatigueValue.setTextFill(Color.web("#4A4A6A"));
            fatigueValue.setMinWidth(38);
            fatigueValue.setAlignment(Pos.CENTER_RIGHT);

            fatigueRow.getChildren().addAll(fatigueLabel, fatigueBar, fatigueValue);

            // --- 仪表环 (ProgressIndicator 80x80) ---
            StackPane gaugeContainer = new StackPane();
            gaugeContainer.getStyleClass().add("gauge-container");
            gaugeContainer.setPrefSize(80, 80);
            gaugeContainer.setMaxSize(80, 80);

            ProgressIndicator gaugeRing = new ProgressIndicator(faceFatigueIndex / 100.0);
            gaugeRing.getStyleClass().addAll("gauge-ring",
                    faceState == FatigueState.RED ? "gauge-ring-severe" :
                    faceState == FatigueState.YELLOW ? "gauge-ring-mild" : "gauge-ring");
            gaugeRing.setPrefSize(80, 80);

            VBox gaugeLabels = new VBox(2);
            gaugeLabels.setAlignment(Pos.CENTER);
            gaugeLabels.setMouseTransparent(true);

            Label gaugeValue = new Label(String.format("%.0f", faceFatigueIndex));
            gaugeValue.getStyleClass().add("gauge-value");
            gaugeValue.setTextFill(Color.web("#4A4A6A"));

            Label gaugeUnit = new Label("FATIGUE");
            gaugeUnit.getStyleClass().add("gauge-unit");
            gaugeUnit.setTextFill(Color.web("#8A8AA0"));

            gaugeLabels.getChildren().addAll(gaugeValue, gaugeUnit);
            gaugeContainer.getChildren().addAll(gaugeRing, gaugeLabels);

            // --- 组装卡片 ---
            card.getChildren().addAll(header, earRow, fatigueRow, gaugeContainer);
            faceListPane.getChildren().add(card);
        }
    }

    // ========== 眼部关键点绘制 ==========

    /**
     * 将像素坐标归一化到 0-1 范围（供 isValidEye 使用）。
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
     * 在 Canvas 上绘制所有人脸的眼部关键点、矩形框和 EAR 标签。
     *
     * @param faces 所有检测到的人脸关键点列表，空列表时仅清空画布
     */
    private void drawEyeLandmarks(List<FaceLandmarks> faces) {
        GraphicsContext gc = landmarkCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, landmarkCanvas.getWidth(), landmarkCanvas.getHeight());

        if (faces == null || faces.isEmpty()) return;

        for (int fi = 0; fi < faces.size(); fi++) {
            FaceLandmarks landmarks = faces.get(fi);

            // 计算图像坐标到 Canvas 坐标的缩放比
            double scaleX = landmarkCanvas.getWidth() / landmarks.getImageWidth();
            double scaleY = landmarkCanvas.getHeight() / landmarks.getImageHeight();

            // 主脸（最大）用绿色，其他脸用橙色
            String contourColor = (fi == 0) ? "#A8E6CF" : "#FFD3B6";

            // 检查每只眼睛是否可见
            // 使用 8 点 EAR 验证作为主判定（与 EAR 管线一致），
            // 16 点轮廓验证仅决定是否绘制轮廓多边形
            FaceLandmarks.Point[] leftContour = landmarks.getLeftEyeContourPoints();
            FaceLandmarks.Point[] rightContour = landmarks.getRightEyeContourPoints();
            boolean leftEarValid = landmarks.isLeftEyeValid();
            boolean rightEarValid = landmarks.isRightEyeValid();
            boolean leftContourOk = leftEarValid && FaceDetector.isValidEye(
                    normalizePoints(leftContour, landmarks.getImageWidth(), landmarks.getImageHeight()));
            boolean rightContourOk = rightEarValid && FaceDetector.isValidEye(
                    normalizePoints(rightContour, landmarks.getImageWidth(), landmarks.getImageHeight()));

            if (leftEarValid) {
                double ear = earCalculator.calculateEar(landmarks.getLeftEyePoints());
                if (ear >= 0) {
                    // 只有 EAR 有效时才绘制
                    if (leftContourOk) {
                        drawEyeContour(gc, leftContour, scaleX, scaleY, contourColor, ear, fi + 1);
                    }
                    drawEARPoints(gc, landmarks.getLeftEyePoints(), scaleX, scaleY, contourColor);
                    // 如果轮廓没画，单独画 EAR 标签
                    if (!leftContourOk) {
                        drawEarLabel(gc, landmarks.getLeftEyePoints(), scaleX, scaleY, contourColor, ear, fi + 1);
                    }
                }
            }

            if (rightEarValid) {
                double ear = earCalculator.calculateEar(landmarks.getRightEyePoints());
                if (ear >= 0) {
                    if (rightContourOk) {
                        drawEyeContour(gc, rightContour, scaleX, scaleY, contourColor, ear, fi + 1);
                    }
                    drawEARPoints(gc, landmarks.getRightEyePoints(), scaleX, scaleY, contourColor);
                    if (!rightContourOk) {
                        drawEarLabel(gc, landmarks.getRightEyePoints(), scaleX, scaleY, contourColor, ear, fi + 1);
                    }
                }
            }
        }
    }

    /**
     * 绘制眼部轮廓（16 点闭合多边形）+ 矩形框 + EAR 标签。
     */
    private void drawEyeContour(GraphicsContext gc, FaceLandmarks.Point[] points,
                                 double scaleX, double scaleY, String color, double earValue, int faceNumber) {
        int n = points.length;
        if (n < 2) return;

        double[] xPoints = new double[n];
        double[] yPoints = new double[n];
        for (int i = 0; i < n; i++) {
            xPoints[i] = points[i].x() * scaleX;
            yPoints[i] = points[i].y() * scaleY;
        }

        // Pass 1: 黑色阴影（提升可读性）
        gc.setStroke(Color.rgb(0, 0, 0, 0.7));
        gc.setLineWidth(4.0);
        gc.strokePolyline(xPoints, yPoints, n);
        gc.strokeLine(xPoints[n - 1], yPoints[n - 1], xPoints[0], yPoints[0]);

        // Pass 2: 靛蓝/紫色高亮线
        gc.setStroke(Color.web(color, 0.9));
        gc.setLineWidth(2.5);
        gc.strokePolyline(xPoints, yPoints, n);
        gc.strokeLine(xPoints[n - 1], yPoints[n - 1], xPoints[0], yPoints[0]);

        // 关键点圆点标记
        gc.setFill(Color.web(color, 0.8));
        for (int i = 0; i < n; i++) {
            gc.fillOval(xPoints[i] - 2, yPoints[i] - 2, 4, 4);
        }

        // ===== 矩形框 =====
        double minX = xPoints[0], maxX = xPoints[0];
        double minY = yPoints[0], maxY = yPoints[0];
        for (int i = 1; i < n; i++) {
            if (xPoints[i] < minX) minX = xPoints[i];
            if (xPoints[i] > maxX) maxX = xPoints[i];
            if (yPoints[i] < minY) minY = yPoints[i];
            if (yPoints[i] > maxY) maxY = yPoints[i];
        }

        double padding = 5.0;
        double rectX = minX - padding;
        double rectY = minY - padding;
        double rectW = (maxX - minX) + padding * 2;
        double rectH = (maxY - minY) + padding * 2;

        // 矩形框：绿色描边
        gc.setStroke(Color.web("#A8E6CF", 0.85));
        gc.setLineWidth(1.5);
        gc.setLineDashes(null);
        gc.strokeRect(rectX, rectY, rectW, rectH);

        // ===== EAR 标签 + 人脸编号 =====
        String earText = String.format("#%d EAR: %.3f", faceNumber, earValue);

        double textX = rectX;
        double textY = rectY - 2;
        gc.setFill(Color.rgb(0, 0, 0, 0.6));
        gc.fillRoundRect(textX, textY - 13, 95, 15, 4, 4);

        gc.setFill(Color.web("#E8E0F0"));
        gc.setFont(javafx.scene.text.Font.font("Consolas", 11));
        gc.fillText(earText, textX + 3, textY - 2);
    }

    /**
     * 仅绘制 EAR 标签和 8 个特征点的矩形框（不绘制 16 点轮廓）。
     *
     * <p>当 8 点 EAR 验证通过但 16 点轮廓验证失败时使用，
     * 确保用户仍能看到眼睛锁定的视觉反馈。</p>
     */
    private void drawEarLabel(GraphicsContext gc, FaceLandmarks.Point[] points,
                               double scaleX, double scaleY, String color, double earValue, int faceNumber) {
        if (points.length < 2) return;

        // 计算 8 个 EAR 点的包围框
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (FaceLandmarks.Point p : points) {
            double px = p.x() * scaleX;
            double py = p.y() * scaleY;
            if (px < minX) minX = px;
            if (px > maxX) maxX = px;
            if (py < minY) minY = py;
            if (py > maxY) maxY = py;
        }

        double padding = 8.0;
        double rectX = minX - padding;
        double rectY = minY - padding;
        double rectW = (maxX - minX) + padding * 2;
        double rectH = (maxY - minY) + padding * 2;

        // 虚线矩形框（表示轮廓不可用但 EAR 可用）
        gc.setStroke(Color.web(color, 0.6));
        gc.setLineWidth(1.0);
        gc.setLineDashes(6, 4);
        gc.strokeRect(rectX, rectY, rectW, rectH);
        gc.setLineDashes(null);

        // EAR 标签
        String earText = String.format("#%d EAR: %.3f", faceNumber, earValue);
        double textX = rectX;
        double textY = rectY - 2;
        gc.setFill(Color.rgb(0, 0, 0, 0.6));
        gc.fillRoundRect(textX, textY - 13, 95, 15, 4, 4);
        gc.setFill(Color.web("#E8E0F0"));
        gc.setFont(javafx.scene.text.Font.font("Consolas", 11));
        gc.fillText(earText, textX + 3, textY - 2);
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
        if (agentAdviceLabel == null || agentAdviceBar == null) {
            return;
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
        if (agentAdviceLabel == null || agentAdviceBar == null) {
            return;
        }
        agentAdviceLabel.setText("⚠ " + error);
        agentAdviceLabel.setTextFill(Color.web("#FF8B94"));
        agentAdviceBar.setVisible(true);
        agentAdviceBar.setManaged(true);

        // 5秒后自动隐藏
        javafx.animation.PauseTransition delay = new javafx.animation.PauseTransition(
            javafx.util.Duration.seconds(5));
        delay.setOnFinished(e -> {
            agentAdviceBar.setVisible(false);
            agentAdviceBar.setManaged(false);
        });
        delay.play();
    }
}
