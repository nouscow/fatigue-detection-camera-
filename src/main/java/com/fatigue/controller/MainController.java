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
        // TODO【樊】初始化要点：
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
     * <p>TODO【樊 + 李】协作实现：
     * <ol>
     *   <li>FrameConverter 转换帧为 JavaFX Image</li>
     *   <li>FaceDetector 检测人脸关键点</li>
     *   <li>EarCalculator 计算 EAR</li>
     *   <li>FatigueJudge 更新疲劳指数</li>
     *   <li>Platform.runLater 更新所有 UI 组件</li>
     * </ol>
     *
     * @param frame 摄像头原始帧
     */
    private void processFrame(org.bytedeco.javacv.Frame frame) {
        // Step 1: 帧格式转换
        javafx.scene.image.Image fxImage = frameConverter.convert(frame);

        // Step 2: 人脸检测（可能返回 null = 未检测到人脸）
        FaceLandmarks landmarks = faceDetector.detect(frame);

        // Step 3: EAR 计算
        double rawEar = 0.0;
        boolean faceDetected = (landmarks != null);
        if (faceDetected) {
            rawEar = earCalculator.calculateAverageEar(landmarks);

            // 平滑滤波
            earHistory.add(rawEar);
            while (earHistory.size() > EAR_SMOOTH_WINDOW) {
                earHistory.poll();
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

            // 绘制眼部关键点和轮廓叠加层
            drawEyeLandmarks(landmarks);

            // 更新 EAR 显示
            earBar.setProgress(Math.max(0, Math.min(1, displayEar / 0.4))); // 归一化到 0–0.4 范围
            earValueLabel.setText(String.format("%.3f", displayEar));

            // 更新疲劳指数环形指示器
            fatigueIndicator.setProgress(fatigueIndex / 100.0);
            fatigueValueLabel.setText(String.format("%.0f", fatigueIndex));
            fatigueLabel.setText(detected ? state.getLabel() : "未检测到");
            fatigueIndicator.setStyle("-fx-progress-color: " + state.getColor() + ";");

            // 更新状态文字（璃月风格 ★ 前缀）
            stateLabel.setText(detected ? "★ " + state.getLabel() : "★ 未检测到人脸");
            stateLabel.setStyle("-fx-text-fill: " + state.getColor() + ";");

            // 更新运行时长
            if (monitorStartTime > 0) {
                long elapsed = (System.currentTimeMillis() - monitorStartTime) / 1000;
                long mins = elapsed / 60;
                long secs = elapsed % 60;
                timeLabel.setText(String.format("⏳ 运行时长: %02d:%02d", mins, secs));
            }

            // 更新帧率
            if (displayFps > 0) {
                fpsLabel.setText(String.format("%.1f fps", displayFps));
            }

            // 更新底部分辨率
            if (detected && landmarks != null) {
                resolutionLabel.setText(String.format("画境: %d×%d",
                        landmarks.getImageWidth(), landmarks.getImageHeight()));
            }

            // TODO【樊】预警效果：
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
     * 在画布上绘制眼部关键点和轮廓叠加层。
     *
     * <p>绘制内容：
     * <ul>
     *   <li>眼部完整轮廓：连接 16 个轮廓点的半透明线条</li>
     *   <li>关键点标记：每个轮廓点用彩色圆点标示</li>
     *   <li>EAR 特征点：用于 EAR 计算的 6 个关键点用亮色突出显示</li>
     * </ul>
     *
     * @param landmarks 人脸关键点数据，为 null 时清空画布
     */
    private void drawEyeLandmarks(FaceLandmarks landmarks) {
        GraphicsContext gc = landmarkCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, landmarkCanvas.getWidth(), landmarkCanvas.getHeight());

        if (landmarks == null) {
            return;
        }

        double canvasW = landmarkCanvas.getWidth();
        double canvasH = landmarkCanvas.getHeight();
        double scaleX = canvasW / landmarks.getImageWidth();
        double scaleY = canvasH / landmarks.getImageHeight();

        // 绘制左眼和右眼轮廓（翠青 — 风元素）
        Color contourColor = Color.web("#7BE0AD");
        drawEyeContour(gc, landmarks.getLeftEyeContourPoints(), scaleX, scaleY, contourColor);
        drawEyeContour(gc, landmarks.getRightEyeContourPoints(), scaleX, scaleY, contourColor);

        // 突出显示 EAR 计算用的 6 个特征点（琉璃白）
        Color earPointColor = Color.web("#F5E6C8");
        drawEARPoints(gc, landmarks.getLeftEyePoints(), scaleX, scaleY, earPointColor);
        drawEARPoints(gc, landmarks.getRightEyePoints(), scaleX, scaleY, earPointColor);
    }

    /**
     * 绘制单只眼睛的完整轮廓线和关键点。
     *
     * @param gc      图形上下文
     * @param points  轮廓点数组（像素坐标）
     * @param scaleX  X 方向缩放比（画布宽度 / 原始图像宽度）
     * @param scaleY  Y 方向缩放比（画布高度 / 原始图像高度）
     * @param color   线条和点的颜色
     */
    private void drawEyeContour(GraphicsContext gc, FaceLandmarks.Point[] points,
                                double scaleX, double scaleY, Color color) {
        if (points == null || points.length == 0) {
            return;
        }

        double[] xPoints = new double[points.length];
        double[] yPoints = new double[points.length];
        for (int i = 0; i < points.length; i++) {
            xPoints[i] = points[i].x() * scaleX;
            yPoints[i] = points[i].y() * scaleY;
        }

        // 第一遍：黑色粗描边做底，增强与任何背景的对比度
        gc.setStroke(Color.BLACK);
        gc.setLineWidth(4.0);
        gc.setGlobalAlpha(0.4);
        gc.beginPath();
        gc.moveTo(xPoints[0], yPoints[0]);
        for (int i = 1; i < points.length; i++) {
            gc.lineTo(xPoints[i], yPoints[i]);
        }
        gc.closePath();
        gc.stroke();

        // 第二遍：亮色轮廓线
        gc.setStroke(color);
        gc.setLineWidth(2.5);
        gc.setGlobalAlpha(1.0);
        gc.beginPath();
        gc.moveTo(xPoints[0], yPoints[0]);
        for (int i = 1; i < points.length; i++) {
            gc.lineTo(xPoints[i], yPoints[i]);
        }
        gc.closePath();
        gc.stroke();

        // 轮廓关键点：白底 + 彩色圆心，确保醒目
        double dotRadius = 3.0;
        for (int i = 0; i < points.length; i++) {
            gc.setFill(Color.WHITE);
            gc.setGlobalAlpha(0.9);
            gc.fillOval(xPoints[i] - dotRadius - 1, yPoints[i] - dotRadius - 1,
                    (dotRadius + 1) * 2, (dotRadius + 1) * 2);
            gc.setFill(color);
            gc.setGlobalAlpha(1.0);
            gc.fillOval(xPoints[i] - dotRadius, yPoints[i] - dotRadius,
                    dotRadius * 2, dotRadius * 2);
        }

        gc.setGlobalAlpha(1.0);
    }

    /**
     * 突出绘制 EAR 计算使用的 6 个特征点。
     *
     * @param gc      图形上下文
     * @param points  EAR 特征点数组
     * @param scaleX  X 方向缩放比
     * @param scaleY  Y 方向缩放比
     * @param color   点的颜色
     */
    private void drawEARPoints(GraphicsContext gc, FaceLandmarks.Point[] points,
                               double scaleX, double scaleY, Color color) {
        if (points == null || points.length < 6) {
            return;
        }

        // 绘制上下眼睑之间的纵向连线（明黄虚线），直观展示眼睛开合距离
        gc.setStroke(Color.web("#F5D742"));
        gc.setLineWidth(1.5);
        gc.setGlobalAlpha(0.9);
        gc.setLineDashes(4, 3);
        // P2(idx1)-P6(idx5) 和 P3(idx2)-P5(idx4)
        int[][] verticalPairs = {{1, 5}, {2, 4}};
        for (int[] pair : verticalPairs) {
            double x1 = points[pair[0]].x() * scaleX;
            double y1 = points[pair[0]].y() * scaleY;
            double x2 = points[pair[1]].x() * scaleX;
            double y2 = points[pair[1]].y() * scaleY;
            gc.strokeLine(x1, y1, x2, y2);
        }
        gc.setLineDashes(null);

        // EAR 特征点：白色外圈 + 彩色圆心，大尺寸确保醒目
        double outerRadius = 6.0;
        double innerRadius = 4.0;
        for (FaceLandmarks.Point p : points) {
            double cx = p.x() * scaleX;
            double cy = p.y() * scaleY;
            // 白色外圈
            gc.setFill(Color.WHITE);
            gc.setGlobalAlpha(1.0);
            gc.fillOval(cx - outerRadius, cy - outerRadius, outerRadius * 2, outerRadius * 2);
            // 彩色圆心
            gc.setFill(color);
            gc.fillOval(cx - innerRadius, cy - innerRadius, innerRadius * 2, innerRadius * 2);
        }

        gc.setGlobalAlpha(1.0);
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
}
