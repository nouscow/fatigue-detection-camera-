package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FatigueState;
import com.fatigue.service.*;
import com.fatigue.util.FrameConverter;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.media.AudioClip;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.util.Duration;

import java.net.URL;
import java.util.LinkedList;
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

    /** 实时帧率显示 */
    @FXML
    private Label fpsLabel;

    /** 摄像头状态指示灯（绿色=运行中，灰色=停止） */
    @FXML
    private Circle statusIndicator;

    /** 实时 EAR 值进度条 */
    @FXML
    private ProgressBar earBar;

    /** EAR 数值标签 */
    @FXML
    private Label earValueLabel;

    /** 疲劳指数环形指示器 */
    @FXML
    private ProgressIndicator fatigueIndicator;

    /** 疲劳指数数值标签（环形内大字） */
    @FXML
    private Label fatigueValueLabel;

    /** 疲劳指数状态文字（环形内小字） */
    @FXML
    private Label fatigueLabel;

    /** 疲劳状态文字（正常 / 轻度疲劳 / 重度疲劳） */
    @FXML
    private Label stateLabel;

    /** 运行时长标签 */
    @FXML
    private Label timeLabel;

    /** 底部分辨率标签 */
    @FXML
    private Label resolutionLabel;

    /** 底部模型状态标签 */
    @FXML
    private Label modelLabel;

    // ========== 服务实例 ==========

    private final CameraService cameraService = new CameraService();
    private final FaceDetector faceDetector = new FaceDetector();
    private final EarCalculator earCalculator = new EarCalculator();
    private final FatigueJudge fatigueJudge = new FatigueJudge();
    private final FrameConverter frameConverter = new FrameConverter();

    // ========== 运行时状态 ==========

    /** EAR 平滑用的历史队列（最近 5 帧） */
    private final Queue<Double> earHistory = new LinkedList<>();
    private static final int EAR_SMOOTH_WINDOW = 5;

    /** 帧率计算 */
    private long lastFpsTime = System.currentTimeMillis();
    private int frameCount = 0;

    /** 报警音效（只在 RED 状态播放，避免重复触发） */
    private AudioClip alarmClip;
    private FatigueState lastAlertState = FatigueState.NORMAL;

    /** 监测开始时间（用于计算运行时长） */
    private long monitorStartTime = 0;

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

        // 3. 加载报警音效（放在 resources/audio/alarm.wav）
        //    注意：如果音效文件不存在会报错，先注释掉
        // try {
        //     alarmClip = new AudioClip(getClass().getResource("/audio/alarm.wav").toExternalForm());
        // } catch (Exception e) {
        //     System.err.println("报警音效加载失败: " + e.getMessage());
        // }

        // 4. 初始化 UI 状态
        earBar.setProgress(0);
        fatigueIndicator.setProgress(0);
        earValueLabel.setText("--");
        fatigueValueLabel.setText("--");
        fatigueLabel.setText("待机");
        stateLabel.setText("★ 待机");
        timeLabel.setText("⏳ 运行时长: 00:00");
        statusIndicator.setFill(Color.web("#908A70"));

        // 5. 关键点画布鼠标穿透（不拦截点击事件），尺寸由 FXML 的 width/height 指定
        landmarkCanvas.setMouseTransparent(true);

        // 6. 注册摄像头帧回调 — 这是整个数据流的入口
        cameraService.setFrameCallback(this::processFrame);

        System.out.println("[MainController] 初始化完成");
    }

    /**
     * "开始监测" / "停止监测" 按钮点击事件。
     *
     * <p>在 main.fxml 中通过 onAction="#onToggleMonitor" 绑定。</p>
     */
    @FXML
    private void onToggleMonitor() {
        if (cameraService.isRunning()) {
            cameraService.stop();
            toggleButton.setText("▶ 开始监测");
            statusIndicator.setFill(Color.web("#908A70"));
            stateLabel.setText("★ 待机");
            fatigueJudge.reset();
            monitorStartTime = 0;
            timeLabel.setText("⏳ 运行时长: 00:00");
        } else {
            try {
                cameraService.start();
                toggleButton.setText("■ 停止监测");
                statusIndicator.setFill(Color.web("#7BE0AD"));
                monitorStartTime = System.currentTimeMillis();
            } catch (Exception e) {
                new Alert(Alert.AlertType.ERROR, "摄像头打开失败: " + e.getMessage()).showAndWait();
            }
        }
    }

    /**
     * 处理每一帧的核心逻辑 — 由 CameraService 在非 UI 线程回调。
     *
     * <p>⚠️ 此方法运行在摄像头线程中，所有 UI 更新必须包裹在 Platform.runLater 中。</p>
     *
     * <p>帧处理流程：FrameConverter → FaceDetector → EarCalculator → FatigueJudge → Platform.runLater UI 更新</p>
     *
     * @param frame 摄像头原始帧
     */
    private void processFrame(org.bytedeco.javacv.Frame frame) {
        // Step 1: 帧格式转换
        javafx.scene.image.Image fxImage = frameConverter.convert(frame);

        // Step 2: 人脸检测（可能返回 null = 未检测到人脸）
        FaceLandmarks landmarks = faceDetector.detect(frame);

        // Step 3: EAR 计算（仅对有效的眼睛计算）
        double rawEar = 0.0;
        boolean faceDetected = (landmarks != null);
        boolean eyesValidTmp = false;
        if (faceDetected) {
            rawEar = earCalculator.calculateAverageEar(landmarks);
            if (rawEar >= 0) {
                // 至少有一只眼睛有效
                eyesValidTmp = true;

                // 平滑滤波
                earHistory.add(rawEar);
                while (earHistory.size() > EAR_SMOOTH_WINDOW) {
                    earHistory.poll();
                }
            }
            // rawEar < 0 表示双眼都被遮挡或超出画面，不更新 EAR
        }
        final boolean eyesValid = eyesValidTmp;
        double smoothedEar = earCalculator.smoothEar(
                earHistory.stream().mapToDouble(Double::doubleValue).toArray()
        );

        // Step 4: 疲劳判定（仅在有有效眼睛时更新，避免遮挡时误判）
        if (eyesValid) {
            fatigueJudge.update(smoothedEar);
        }
        double fatigueIndex = fatigueJudge.getFatigueIndex();
        FatigueState state = fatigueJudge.getCurrentState();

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
        final double displayEar = smoothedEar;
        final double displayFps = fps;
        final boolean detected = faceDetected;
        Platform.runLater(() -> {
            // 更新视频画面
            if (fxImage != null) {
                videoView.setImage(fxImage);
            }

            // 绘制眼部关键点和轮廓叠加层
            drawEyeLandmarks(landmarks);

            // 更新 EAR 显示
            earBar.setProgress(Math.max(0, Math.min(1, displayEar / 0.4))); // 归一化到 0–0.4 范围
            earValueLabel.setText(String.format("%.3f", displayEar));

            // 更新疲劳指数环形指示器
            fatigueIndicator.setProgress(fatigueIndex / 100.0);
            fatigueValueLabel.setText(String.format("%.0f", fatigueIndex));
            if (!detected) {
                stateLabel.setText("未检测到人脸");
                stateLabel.setStyle("-fx-text-fill: #908A70;");
            } else if (!eyesValid) {
                stateLabel.setText("眼部被遮挡");
                stateLabel.setStyle("-fx-text-fill: #F5D742;");
            } else {
                stateLabel.setText(state.getLabel());
                stateLabel.setStyle("-fx-text-fill: " + state.getColor() + ";");
            }
            fatigueIndicator.setStyle("-fx-progress-color: " + state.getColor() + ";");

            // 更新帧率
            if (displayFps > 0) {
                fpsLabel.setText(String.format("%.1f fps", displayFps));
            }

            // 更新底部分辨率
            if (detected && landmarks != null) {
                resolutionLabel.setText(String.format("画境: %d×%d",
                        landmarks.getImageWidth(), landmarks.getImageHeight()));
            }

            // TODO【樊】添加红色闪烁动画（Timeline），报警音骨架已就位
             if (state == FatigueState.RED && lastAlertState != FatigueState.RED) {
                 // 触发红色闪烁动画（Timeline）
                 // 播放报警音
                 if (alarmClip != null) alarmClip.play();
             } else if (state == FatigueState.YELLOW) {
                 // 黄色提示
             } else {
                 // 停止闪烁和音效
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
        cameraService.stop();
        faceDetector.release();
        frameConverter.release();
        System.out.println("[MainController] 已关闭");
    }

    // ========== 眼部关键点绘制 ==========

    /**
     * 在 Canvas 上绘制眼部关键点和轮廓叠加层。
     *
     * <p>每帧调用一次，先清空画布再绘制。
     * 坐标映射：关键点像素坐标 → Canvas 坐标（考虑缩放比例）。</p>
     *
     * @param landmarks 人脸关键点数据，null 时仅清空画布
     */
    private void drawEyeLandmarks(FaceLandmarks landmarks) {
        GraphicsContext gc = landmarkCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, landmarkCanvas.getWidth(), landmarkCanvas.getHeight());

        if (landmarks == null) return;

        // 计算图像坐标到 Canvas 坐标的缩放比
        double scaleX = landmarkCanvas.getWidth() / landmarks.getImageWidth();
        double scaleY = landmarkCanvas.getHeight() / landmarks.getImageHeight();

        // 翠青色（璃月主题）
        String contourColor = "#7BE0AD";

        // 分别检查左右眼有效性（遮挡或超出画面时跳过绘制）
        boolean leftValid = landmarks.isLeftEyeValid();
        boolean rightValid = landmarks.isRightEyeValid();

        if (leftValid) {
            drawEyeContour(gc, landmarks.getLeftEyeContourPoints(), scaleX, scaleY, contourColor);
            drawEARPoints(gc, landmarks.getLeftEyePoints(), scaleX, scaleY, contourColor);
        }
        if (rightValid) {
            drawEyeContour(gc, landmarks.getRightEyeContourPoints(), scaleX, scaleY, contourColor);
            drawEARPoints(gc, landmarks.getRightEyePoints(), scaleX, scaleY, contourColor);
        }
    }

    /**
     * 绘制眼部轮廓（16 点闭合多边形）。
     *
     * <p>双 pass 绘制：先画黑色阴影线（4px），再画翠青高亮线（2.5px），
     * 最后在每个关键点位置画小圆点标记。</p>
     */
    private void drawEyeContour(GraphicsContext gc, FaceLandmarks.Point[] points,
                                 double scaleX, double scaleY, String color) {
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
        // 闭合多边形：从最后一点画回第一点
        gc.strokeLine(xPoints[n - 1], yPoints[n - 1], xPoints[0], yPoints[0]);

        // Pass 2: 翠青高亮线
        gc.setStroke(Color.web(color, 0.9));
        gc.setLineWidth(2.5);
        gc.strokePolyline(xPoints, yPoints, n);
        gc.strokeLine(xPoints[n - 1], yPoints[n - 1], xPoints[0], yPoints[0]);

        // 关键点圆点标记
        gc.setFill(Color.web(color, 0.8));
        for (int i = 0; i < n; i++) {
            gc.fillOval(xPoints[i] - 2, yPoints[i] - 2, 4, 4);
        }
    }

    /**
     * 绘制 EAR 6 个特征点及辅助线。
     *
     * <p>绘制内容：
     * <ul>
     *   <li>上眼睑→下眼睑的黄色虚线（垂直距离辅助线）</li>
     *   <li>白底双环圆点标记（外环白色、内环翠青）</li>
     * </ul>
     * EAR 6 点顺序：P1(左角), P2(上1), P3(上2), P4(右角), P5(下1), P6(下2)</p>
     */
    private void drawEARPoints(GraphicsContext gc, FaceLandmarks.Point[] points,
                                double scaleX, double scaleY, String color) {
        if (points.length < 6) return;

        double radius = 3.0;

        // 黄色虚线：上眼睑(P2,P3) → 下眼睑(P5,P6)
        gc.setStroke(Color.web("#F5D742", 0.8));
        gc.setLineWidth(1.5);
        gc.setLineDashes(4, 4);
        // P2→P5
        gc.strokeLine(points[1].x() * scaleX, points[1].y() * scaleY,
                       points[4].x() * scaleX, points[4].y() * scaleY);
        // P3→P6
        gc.strokeLine(points[2].x() * scaleX, points[2].y() * scaleY,
                       points[5].x() * scaleX, points[5].y() * scaleY);
        gc.setLineDashes(null); // 恢复实线

        // 双环圆点标记
        for (FaceLandmarks.Point p : points) {
            double px = p.x() * scaleX;
            double py = p.y() * scaleY;
            // 外环：白色底
            gc.setFill(Color.rgb(255, 255, 255, 0.9));
            gc.fillOval(px - radius - 1, py - radius - 1, (radius + 1) * 2, (radius + 1) * 2);
            // 内环：翠青色
            gc.setFill(Color.web(color));
            gc.fillOval(px - radius, py - radius, radius * 2, radius * 2);
        }
    }
}
