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
import java.util.List;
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

    /** 连续无人脸帧计数器（用于 face.lost.timeout 超时重置） */
    private int noFaceFrameCount = 0;

    /** 运行时长定时器（每秒更新 timeLabel） */
    private Timeline timerTimeline;

    /** 水下波纹动画（设计文档 §9.1 — 枫丹海底氛围） */
    private Timeline waveTimeline;
    private Canvas waveCanvas;
    private double wavePhase = 0;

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
        statusIndicator.setFill(Color.web("#A09780"));

        // 5. 关键点画布鼠标穿透（不拦截点击事件），尺寸由 FXML 的 width/height 指定
        landmarkCanvas.setMouseTransparent(true);
        // 显式确保 Canvas 在 ImageView 之上（防止高频 setImage 时硬件渲染穿透）
        landmarkCanvas.toFront();

        // 6. 注册摄像头帧回调 — 这是整个数据流的入口
        cameraService.setFrameCallback(this::processFrame);

        // 7. 运行时长定时器 — 每秒更新 timeLabel
        timerTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (monitorStartTime > 0) {
                long elapsed = (System.currentTimeMillis() - monitorStartTime) / 1000;
                long minutes = elapsed / 60;
                long seconds = elapsed % 60;
                timeLabel.setText(String.format("⏳ 运行时长: %02d:%02d", minutes, seconds));
            }
        }));
        timerTimeline.setCycleCount(Animation.INDEFINITE);

        // 8. 水下波纹动画（设计文档 §9.1 — 仪表盘背景氛围）
        initWaveAnimation();

        // 9. 默认自动开启摄像头
        Platform.runLater(() -> {
            try {
                cameraService.start();
                monitorStartTime = System.currentTimeMillis();
                timerTimeline.play();
                toggleButton.setText("■ 停止监测");
                statusIndicator.setFill(Color.web("#68C3A0"));
            } catch (Exception e) {
                System.err.println("[MainController] 自动启动摄像头失败: " + e.getMessage());
            }
        });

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
            timerTimeline.stop();
            toggleButton.setText("▶ 开始监测");
            statusIndicator.setFill(Color.web("#A09780"));
            stateLabel.setText("★ 待机");
            fatigueJudge.reset();
            earHistory.clear();
            noFaceFrameCount = 0;
            frameCount = 0;
            lastFpsTime = System.currentTimeMillis();
            monitorStartTime = 0;
            timeLabel.setText("⏳ 运行时长: 00:00");
        } else {
            try {
                cameraService.start();
                monitorStartTime = System.currentTimeMillis();
                timerTimeline.play();
                toggleButton.setText("■ 停止监测");
                statusIndicator.setFill(Color.web("#68C3A0"));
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

        // Step 2: 多人脸检测（返回所有人脸，按面积降序排列）
        List<FaceLandmarks> faces = faceDetector.detectAll(frame);

        // 释放克隆帧的原生内存（CameraService.clone() 分配的 buffer 必须手动释放）
        frame.close();

        // Step 3: EAR 计算（使用最大脸 = 列表第一张脸）
        double rawEar = 0.0;
        boolean faceDetected = !faces.isEmpty();
        FaceLandmarks primaryFace = faceDetected ? faces.get(0) : null;
        if (faceDetected) {
            noFaceFrameCount = 0; // 有人脸时重置计数
            rawEar = earCalculator.calculateAverageEar(primaryFace);

            // 平滑滤波
            earHistory.add(rawEar);
            while (earHistory.size() > EAR_SMOOTH_WINDOW) {
                earHistory.poll();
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

        // Step 4: 疲劳判定
        if (faceDetected) {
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

            // 绘制所有人脸的眼部关键点叠加层
            drawEyeLandmarks(faces);

            // 更新 EAR 显示
            earBar.setProgress(Math.max(0, Math.min(1, displayEar / 0.4))); // 归一化到 0–0.4 范围
            earValueLabel.setText(String.format("%.3f", displayEar));

            // 更新疲劳指数环形指示器
            fatigueIndicator.setProgress(fatigueIndex / 100.0);
            fatigueValueLabel.setText(String.format("%.0f", fatigueIndex));
            stateLabel.setText(detected ? state.getLabel() : "未检测到人脸");
            stateLabel.setStyle("-fx-text-fill: " + state.getColor() + ";");
            fatigueIndicator.setStyle("-fx-progress-color: " + state.getColor() + ";");

            // 更新帧率
            if (displayFps > 0) {
                fpsLabel.setText(String.format("%.1f fps", displayFps));
            }

            // 更新底部分辨率
            if (detected && primaryFace != null) {
                resolutionLabel.setText(String.format("画境: %d×%d",
                        primaryFace.getImageWidth(), primaryFace.getImageHeight()));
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
        if (timerTimeline != null) {
            timerTimeline.stop();
        }
        if (waveTimeline != null) {
            waveTimeline.stop();
        }
        cameraService.stop();
        faceDetector.release();
        frameConverter.release();
        System.out.println("[MainController] 已关闭");
    }

    // ========== 水下波纹动画（设计文档 §9.1） ==========

    /**
     * 初始化水下波纹动画 — 在仪表盘背景上绘制缓慢漂移的柔金/柔翡翠光纹。
     *
     * <p>创建透明 Canvas 叠加在仪表盘上，通过 Timeline 每 50ms 更新波纹相位，
     * 营造枫丹海底的沉静氛围。Canvas 设置 mouseTransparent 不影响交互。</p>
     */
    private void initWaveAnimation() {
        waveCanvas = new Canvas(640, 480);
        waveCanvas.setMouseTransparent(true);
        waveCanvas.setManaged(false);
        waveCanvas.getStyleClass().add("wave-canvas");

        // 插入为 StackPane 的最底层（在视频画面之前）
        videoPane.getChildren().add(0, waveCanvas);

        // 波纹动画：50ms/帧，约 20fps，足够平滑
        waveTimeline = new Timeline(new KeyFrame(Duration.millis(50), e -> {
            wavePhase += 0.03;
            drawWaves();
        }));
        waveTimeline.setCycleCount(Animation.INDEFINITE);
        waveTimeline.play();
    }

    /**
     * 绘制水下波纹 — 多条正弦波光纹，柔金/柔翡翠/沧澜蓝三色交替。
     */
    private void drawWaves() {
        GraphicsContext gc = waveCanvas.getGraphicsContext2D();
        double w = waveCanvas.getWidth();
        double h = waveCanvas.getHeight();
        if (w <= 0 || h <= 0) return;

        gc.clearRect(0, 0, w, h);

        // 三层波纹：柔金 → 柔翡翠 → 沧澜蓝
        double[][] waveConfigs = {
            // {频率, 振幅, Y偏移比例, R, G, B, 透明度}
            {0.015, 25, 0.3, 201, 183, 138, 0.5},   // 柔金光纹
            {0.012, 18, 0.55, 104, 195, 160, 0.35},  // 柔翡翠光纹
            {0.018, 20, 0.75, 91, 163, 201, 0.25},   // 沧澜蓝光纹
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

    // ========== 眼部关键点绘制 ==========

    /**
     * 将像素坐标归一化到 0-1 范围（供 isValidEye 使用）。
     *
     * <p>isValidEye 的阈值基于归一化坐标设计（spreadX &lt; 0.005, 坐标 &gt; 1.1 等），
     * 而 FaceLandmarks.getXxxPoints() 返回的是像素坐标，需先转换。</p>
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
     * <p>每帧调用一次，先清空画布再绘制。
     * 对每张人脸分别验证左右眼可见性（处理单眼/侧脸/遮挡场景），
     * 仅绘制可见的眼睛。多人场景用不同颜色区分。</p>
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

            // 主脸（最大）用柔翡翠色，其他脸用海雾紫
            String contourColor = (fi == 0) ? "#68C3A0" : "#7B6E9E";

            // 检查每只眼睛是否可见（处理单眼/侧脸/遮挡场景）
            // 注意：isValidEye 期望归一化坐标 (0-1)，而 getContourPoints 返回像素坐标，需先归一化
            FaceLandmarks.Point[] leftContour = landmarks.getLeftEyeContourPoints();
            FaceLandmarks.Point[] rightContour = landmarks.getRightEyeContourPoints();
            boolean leftVisible = FaceDetector.isValidEye(normalizePoints(leftContour, landmarks.getImageWidth(), landmarks.getImageHeight()));
            boolean rightVisible = FaceDetector.isValidEye(normalizePoints(rightContour, landmarks.getImageWidth(), landmarks.getImageHeight()));

            if (leftVisible) {
                double ear = earCalculator.calculateEar(landmarks.getLeftEyePoints());
                drawEyeContour(gc, leftContour, scaleX, scaleY, contourColor, ear);
                drawEARPoints(gc, landmarks.getLeftEyePoints(), scaleX, scaleY, contourColor);
            }

            if (rightVisible) {
                double ear = earCalculator.calculateEar(landmarks.getRightEyePoints());
                drawEyeContour(gc, rightContour, scaleX, scaleY, contourColor, ear);
                drawEARPoints(gc, landmarks.getRightEyePoints(), scaleX, scaleY, contourColor);
            }
        }
    }

    /**
     * 绘制眼部轮廓（16 点闭合多边形）+ 绿色矩形框 + EAR 标签。
     *
     * <p>绘制内容：
     * <ul>
     *   <li>双层描边多边形（黑色阴影 4px + 柔翡翠 2.5px）</li>
     *   <li>绿色矩形包围框（基于轮廓点包围盒 + 5px 内边距）</li>
     *   <li>矩形框左上角显示 EAR 值（白底黑字，提升可读性）</li>
     * </ul>
     *
     * @param earValue 该眼的 EAR 值，显示在矩形框左上角
     */
    private void drawEyeContour(GraphicsContext gc, FaceLandmarks.Point[] points,
                                 double scaleX, double scaleY, String color, double earValue) {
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

        // Pass 2: 柔翡翠高亮线
        gc.setStroke(Color.web(color, 0.9));
        gc.setLineWidth(2.5);
        gc.strokePolyline(xPoints, yPoints, n);
        gc.strokeLine(xPoints[n - 1], yPoints[n - 1], xPoints[0], yPoints[0]);

        // 关键点圆点标记
        gc.setFill(Color.web(color, 0.8));
        for (int i = 0; i < n; i++) {
            gc.fillOval(xPoints[i] - 2, yPoints[i] - 2, 4, 4);
        }

        // ===== 绿色矩形框 =====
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

        // 矩形框：柔翡翠色描边
        gc.setStroke(Color.web("#68C3A0", 0.85));
        gc.setLineWidth(1.5);
        gc.setLineDashes(null);
        gc.strokeRect(rectX, rectY, rectW, rectH);

        // ===== EAR 标签（矩形框左上角） =====
        String earText = String.format("EAR: %.3f", earValue);

        // 先画半透明黑底（提升文字可读性）
        double textX = rectX;
        double textY = rectY - 2;
        gc.setFill(Color.rgb(0, 0, 0, 0.6));
        gc.fillRoundRect(textX, textY - 13, 70, 15, 4, 4);

        // 白色文字
        gc.setFill(Color.web("#E4D7C3"));
        gc.setFont(javafx.scene.text.Font.font("Consolas", 11));
        gc.fillText(earText, textX + 3, textY - 2);
    }

    /**
     * 绘制 EAR 6 个特征点及辅助线。
     *
     * <p>绘制内容：
     * <ul>
     *   <li>上眼睑→下眼睑的金琥珀色虚线（垂直距离辅助线）</li>
     *   <li>白底双环圆点标记（外环白色、内环柔翡翠）</li>
     * </ul>
     * EAR 6 点顺序：P1(左角), P2(上1), P3(上2), P4(右角), P5(下1), P6(下2)</p>
     */
    private void drawEARPoints(GraphicsContext gc, FaceLandmarks.Point[] points,
                                double scaleX, double scaleY, String color) {
        if (points.length < 6) return;

        double radius = 3.0;

        // 金琥珀色虚线：上眼睑(P2,P3) → 下眼睑(P5,P6)
        gc.setStroke(Color.web("#CEA85E", 0.8));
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
            // 内环：柔翡翠色
            gc.setFill(Color.web(color));
            gc.fillOval(px - radius, py - radius, radius * 2, radius * 2);
        }
    }
}
