package com.fatigue.service;

import com.fatigue.config.AppConfig;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameGrabber;

/**
 * 摄像头采集服务
 *
 * <p>负责在独立线程中循环采集摄像头帧，通过回调将每一帧传递给消费者。</p>
 *
 * <p>【核心职责】
 * <ul>
 *   <li>打开/关闭摄像头（OpenCVFrameGrabber）</li>
 *   <li>以固定帧率（~15fps）循环 grab 帧</li>
 *   <li>通过 {@link FrameCallback} 回调输出每一帧</li>
 *   <li>支持 start / stop 控制</li>
 * </ul>
 *
 * <p>【线程模型】
 * 摄像头采集必须在非 UI 线程运行，否则会阻塞 JavaFX 渲染。
 * MainController 中通过 new Thread(this::run) 启动。</p>
 *
 * <p>【李】实现此类的核心采集逻辑。</p>
 * <p>【樊】在 MainController 中调用 start()/stop()，并注册回调处理帧。</p>
 */
public class CameraService {

    /**
     * 帧回调接口 — 每采集到一帧就调用一次。
     */
    @FunctionalInterface
    public interface FrameCallback {
        void onFrame(Frame frame);
    }

    /** 摄像头采集器（JavaCV 封装的 OpenCV VideoCapture） */
    private OpenCVFrameGrabber grabber;

    /** 采集线程 */
    private Thread captureThread;

    /** 是否正在运行 */
    private volatile boolean running = false;

    /** 帧回调 */
    private FrameCallback callback;

    /** 目标帧率 */
    private static final double TARGET_FPS = 15.0;

    /** 每帧间隔（毫秒） */
    private static final long FRAME_INTERVAL_MS = (long) (1000.0 / TARGET_FPS);

    /**
     * 设置帧回调。必须在 {@link #start()} 之前调用。
     *
     * @param callback 每帧回调
     */
    public void setFrameCallback(FrameCallback callback) {
        this.callback = callback;
    }

    /**
     * 启动摄像头采集。
     *
     * <p>内部会：
     * <ol>
     *   <li>根据 config.json 的 camera.index 打开摄像头</li>
     *   <li>启动独立采集线程，以 ~15fps 循环 grab</li>
     * </ol>
     *
     * @throws Exception 摄像头打开失败时抛出
     */
    public void start() throws Exception {
        if (running) {
            System.out.println("[CameraService] 已在运行中");
            return;
        }

        int cameraIndex = AppConfig.getInstance().getCameraIndex();
        grabber = new OpenCVFrameGrabber(cameraIndex);
        grabber.setImageWidth(640);   // TODO: 可配置化
        grabber.setImageHeight(480);  // TODO: 可配置化
        grabber.start();

        running = true;
        captureThread = new Thread(this::captureLoop, "CameraCapture");
        captureThread.setDaemon(true); // 守护线程，主线程退出时自动结束
        captureThread.start();

        System.out.println("[CameraService] 摄像头已启动 (index=" + cameraIndex + ")");
    }

    /**
     * 停止摄像头采集，释放资源。
     */
    public void stop() {
        running = false;

        if (captureThread != null) {
            captureThread.interrupt();
            try {
                captureThread.join(2000); // 等待最多 2 秒
            } catch (InterruptedException ignored) {}
            captureThread = null;
        }

        if (grabber != null) {
            try {
                grabber.stop();
                grabber.release();
            } catch (Exception e) {
                System.err.println("[CameraService] 释放摄像头失败: " + e.getMessage());
            }
            grabber = null;
        }

        System.out.println("[CameraService] 摄像头已停止");
    }

    /** 是否正在采集 */
    public boolean isRunning() {
        return running;
    }

    /** 连续采集失败计数 */
    private int consecutiveGrabFailures = 0;

    /** 最大连续失败次数，超过后尝试重启摄像头 */
    private static final int MAX_GRAB_FAILURES = 30;

    /**
     * 采集循环 — 在独立线程中运行。
     *
     * <p>包含异常处理：
     * <ul>
     *   <li>grab() 返回 null → 计数，超过阈值后尝试重启摄像头</li>
     *   <li>grab() 抛异常 → 记录日志，持续失败则通知用户</li>
     * </ul>
     */
    private void captureLoop() {
        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                long start = System.currentTimeMillis();

                Frame frame = grabber.grab();
                if (frame != null) {
                    consecutiveGrabFailures = 0;
                    if (callback != null) {
                        // clone 防止下次 grab() 覆盖底层 buffer
                        callback.onFrame(frame.clone());
                    }
                } else {
                    consecutiveGrabFailures++;
                    if (consecutiveGrabFailures == 10) {
                        System.err.println("[CameraService] 连续 10 帧采集失败，摄像头可能已断开");
                    }
                    if (consecutiveGrabFailures >= MAX_GRAB_FAILURES) {
                        System.err.println("[CameraService] 连续 " + MAX_GRAB_FAILURES + " 帧采集失败，尝试重启摄像头...");
                        if (tryRestartGrabber()) {
                            consecutiveGrabFailures = 0;
                            System.out.println("[CameraService] 摄像头重启成功");
                        }
                    }
                }

                // 控制帧率
                long elapsed = System.currentTimeMillis() - start;
                long sleepTime = FRAME_INTERVAL_MS - elapsed;
                if (sleepTime > 0) {
                    Thread.sleep(sleepTime);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                System.err.println("[CameraService] 采集异常: " + e.getMessage());
                consecutiveGrabFailures++;
                if (consecutiveGrabFailures >= MAX_GRAB_FAILURES) {
                    System.err.println("[CameraService] 连续异常过多，尝试重启摄像头...");
                    if (tryRestartGrabber()) {
                        consecutiveGrabFailures = 0;
                    }
                }
            }
        }
    }

    /**
     * 尝试重启摄像头采集器。
     *
     * @return true 如果重启成功
     */
    private boolean tryRestartGrabber() {
        try {
            if (grabber != null) {
                try {
                    grabber.stop();
                    grabber.release();
                } catch (Exception ignored) {}
                grabber = null;
            }

            int cameraIndex = AppConfig.getInstance().getCameraIndex();
            grabber = new OpenCVFrameGrabber(cameraIndex);
            grabber.setImageWidth(640);
            grabber.setImageHeight(480);
            grabber.start();
            return true;
        } catch (Exception e) {
            System.err.println("[CameraService] 重启摄像头失败: " + e.getMessage());
            return false;
        }
    }

    /**
     * 【Issue #5 修复】枚举系统中可用的摄像头设备。
     *
     * <p>通过尝试打开不同索引的摄像头来检测可用设备。
     * 返回摄像头名称列表（格式："Camera 0", "Camera 1" 等）。</p>
     *
     * @return 可用摄像头的描述列表
     */
    public static java.util.List<String> enumerateCameras() {
        java.util.List<String> cameras = new java.util.ArrayList<>();
        
        // 尝试索引 0-9 的摄像头
        for (int i = 0; i <= 9; i++) {
            OpenCVFrameGrabber testGrabber = null;
            try {
                testGrabber = new OpenCVFrameGrabber(i);
                testGrabber.setImageWidth(640);
                testGrabber.setImageHeight(480);
                testGrabber.start();
                
                // 如果能成功打开，说明该摄像头可用
                cameras.add("Camera " + i + " (index=" + i + ")");
                
                testGrabber.stop();
                testGrabber.release();
            } catch (Exception e) {
                // 该索引不可用，跳过
                if (testGrabber != null) {
                    try {
                        testGrabber.stop();
                        testGrabber.release();
                    } catch (Exception ignored) {}
                }
            }
        }
        
        if (cameras.isEmpty()) {
            cameras.add("未检测到可用摄像头");
        }
        
        System.out.println("[CameraService] 检测到 " + cameras.size() + " 个摄像头设备");
        return cameras;
    }
}
