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
     *   <li>根据 config.properties 的 camera.index 打开摄像头</li>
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

    /**
     * 采集循环 — 在独立线程中运行。
     *
     * <p>TODO【李】实现要点：
     * <ol>
     *   <li>循环条件：running == true && !Thread.interrupted()</li>
     *   <li>每帧调用 grabber.grab() 获取 Frame</li>
     *   <li>如果 frame != null 且 callback != null，调用 callback.onFrame(frame)</li>
     *   <li>使用 Thread.sleep(FRAME_INTERVAL_MS) 控制帧率</li>
     *   <li>注意：grab() 返回的 Frame 可能被下次 grab 复用，
     *       如果需要在回调中异步使用，必须 clone 一份</li>
     * </ol>
     */
    private void captureLoop() {
        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                long start = System.currentTimeMillis();

                Frame frame = grabber.grab();
                if (frame != null && callback != null) {
                    // clone 防止下次 grab() 覆盖底层 buffer
                    callback.onFrame(frame.clone());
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
                // TODO: 是否需要重试或通知 UI？
            }
        }
    }
}
