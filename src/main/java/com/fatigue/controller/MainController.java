package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FatigueState;
import com.fatigue.service.*;
import com.fatigue.util.FrameConverter;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.chart.LineChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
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

    /** 疲劳指数进度条 */
    @FXML
    private ProgressBar fatigueBar;

    /** 疲劳指数数值标签 */
    @FXML
    private Label fatigueValueLabel;

    /** 疲劳状态文字（正常 / 轻度疲劳 / 重度疲劳） */
    @FXML
    private Label stateLabel;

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

    /** 连续未检测到人脸的帧计数器 */
    private int noFaceFrameCount = 0;

    /** 连续摄像头采集失败计数器 */
    private int grabFailCount = 0;

    /** 帧率计算 */
    private long lastFpsTime = System.currentTimeMillis();
    private int frameCount = 0;

    /** 报警音效（只在 RED 状态播放，避免重复触发） */
    private AudioClip alarmClip;
    private FatigueState lastAlertState = FatigueState.NORMAL;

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
        fatigueBar.setProgress(0);
        earValueLabel.setText("0.000");
        fatigueValueLabel.setText("0");
        stateLabel.setText("待机");
        statusIndicator.setFill(Color.GRAY);

        // 5. 注册摄像头帧回调 — 这是整个数据流的入口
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
            toggleButton.setText("开始监测");
            statusIndicator.setFill(Color.GRAY);
            stateLabel.setText("待机");
            fatigueJudge.reset();
        } else {
            try {
                cameraService.start();
                toggleButton.setText("停止监测");
                statusIndicator.setFill(Color.GREEN);
            } catch (Exception e) {
                new Alert(Alert.AlertType.ERROR, "摄像头打开失败: " + e.getMessage()).showAndWait();
            }
        }
    }

    /**
     * 处理每一帧的核心逻辑 — 由 CameraService 在非 UI 线程回调。
     *
     * <p>包含边界情况处理：
     * <ul>
     *   <li>光线过暗/过亮 → 跳过检测，提示改善光照</li>
     *   <li>连续无人脸 → 追踪帧数，超时后重置疲劳状态</li>
     *   <li>正常检测 → EAR 计算 + 疲劳判定</li>
     * </ul>
     *
     * <p>⚠️ 此方法运行在摄像头线程中，所有 UI 更新必须包裹在 Platform.runLater 中。</p>
     *
     * @param frame 摄像头原始帧
     */
    private void processFrame(org.bytedeco.javacv.Frame frame) {
        // Step 1: 帧格式转换
        javafx.scene.image.Image fxImage = frameConverter.convert(frame);

        // Step 2: 亮度检查（光线过暗/过亮时跳过人脸检测）
        double brightness = estimateBrightness(frame);
        boolean poorLighting = (brightness < 30 || brightness > 225);
        String lightingWarning = null;
        if (poorLighting) {
            lightingWarning = brightness < 30 ? "光线过暗，请改善照明" : "光线过强，请调整角度";
        }

        // Step 3: 人脸检测（光线不佳时跳过以节省资源）
        FaceLandmarks landmarks = null;
        if (!poorLighting) {
            landmarks = faceDetector.detect(frame);
        }

        // Step 4: EAR 计算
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

        // Step 5: 人脸丢失追踪与疲劳判定
        if (faceDetected) {
            // 检测到人脸，重置丢失计数
            if (noFaceFrameCount > 0) {
                System.out.println("[MainController] 人脸重新检测到 (丢失 " + noFaceFrameCount + " 帧)");
                noFaceFrameCount = 0;
            }
            fatigueJudge.update(smoothedEar);
        } else {
            // 未检测到人脸（可能是无人、人脸离开、或光线不佳）
            noFaceFrameCount++;
            fatigueJudge.onNoFaceDetected();

            int faceLostTimeout = AppConfig.getInstance().getFaceLostTimeout();
            if (noFaceFrameCount == faceLostTimeout) {
                // 达到超时阈值，完全重置疲劳状态
                fatigueJudge.reset("人脸丢失超时 (" + faceLostTimeout + " 帧)");
                earHistory.clear();
                System.out.println("[MainController] 人脸丢失超时，疲劳状态已完全重置");
            }
        }

        double fatigueIndex = fatigueJudge.getFatigueIndex();
        FatigueState state = fatigueJudge.getCurrentState();

        // Step 6: 帧率计算
        frameCount++;
        long now = System.currentTimeMillis();
        double fps = 0;
        if (now - lastFpsTime >= 1000) {
            fps = frameCount * 1000.0 / (now - lastFpsTime);
            frameCount = 0;
            lastFpsTime = now;
        }

        // Step 7: 在 UI 线程更新界面
        final double displayEar = smoothedEar;
        final double displayFps = fps;
        final boolean detected = faceDetected;
        final String lightWarn = lightingWarning;
        final int lostCount = noFaceFrameCount;
        Platform.runLater(() -> {
            // 更新视频画面
            if (fxImage != null) {
                videoView.setImage(fxImage);
            }

            // 更新 EAR 显示
            earBar.setProgress(Math.max(0, Math.min(1, displayEar / 0.4))); // 归一化到 0–0.4 范围
            earValueLabel.setText(String.format("%.3f", displayEar));

            // 更新疲劳指数显示
            fatigueBar.setProgress(fatigueIndex / 100.0);
            fatigueValueLabel.setText(String.format("%.0f", fatigueIndex));

            // 状态文字：优先显示光线警告，其次人脸丢失状态
            if (lightWarn != null) {
                stateLabel.setText(lightWarn);
                stateLabel.setStyle("-fx-text-fill: #FF9800"); // 橙色提示
            } else if (!detected) {
                int timeout = AppConfig.getInstance().getFaceLostTimeout();
                if (lostCount > timeout) {
                    stateLabel.setText("未检测到人脸 — 请面向摄像头");
                } else {
                    stateLabel.setText("未检测到人脸 (" + lostCount + "/" + timeout + ")");
                }
                stateLabel.setStyle("-fx-text-fill: #9E9E9E"); // 灰色提示
            } else {
                stateLabel.setText(state.getLabel());
                stateLabel.setStyle("-fx-text-fill: " + state.getColor());
            }
            fatigueBar.setStyle("-fx-accent: " + state.getColor());

            // 更新帧率
            if (displayFps > 0) {
                fpsLabel.setText(String.format("%.1f FPS", displayFps));
            }

            // 预警效果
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
     * 估算帧平均亮度（0–255）。
     *
     * <p>从帧数据的中间行均匀采样像素，计算平均亮度。
     * 用于检测光线过暗或过强的场景。</p>
     *
     * @param frame 摄像头帧
     * @return 平均亮度值（0=全黑, 255=全白），无法计算时返回 128（中等）
     */
    private double estimateBrightness(org.bytedeco.javacv.Frame frame) {
        if (frame == null || frame.image == null || frame.image.length == 0) {
            return 128;
        }
        java.nio.Buffer rawBuf = frame.image[0];
        if (!(rawBuf instanceof java.nio.ByteBuffer buf)) {
            return 128;
        }
        if (!buf.hasRemaining()) {
            return 128;
        }
        int width = frame.imageWidth;
        int height = frame.imageHeight;
        int channels = frame.imageChannels;
        if (width <= 0 || height <= 0 || channels <= 0) return 128;

        // 从中间行均匀采样最多 200 个像素
        int midRow = height / 2;
        int rowStart = midRow * width * channels;
        int samples = Math.min(200, width);
        int step = Math.max(1, width / samples);

        long sum = 0;
        int count = 0;
        for (int x = 0; x < width; x += step) {
            int idx = rowStart + x * channels;
            if (idx + 2 < buf.remaining()) {
                // BGR 格式，取三个通道的平均值
                int b = buf.get(idx) & 0xFF;
                int g = buf.get(idx + 1) & 0xFF;
                int r = buf.get(idx + 2) & 0xFF;
                sum += (b + g + r) / 3;
                count++;
            }
        }
        return count > 0 ? (double) sum / count : 128;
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
