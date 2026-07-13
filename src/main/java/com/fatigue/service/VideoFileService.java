package com.fatigue.service;

import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;

import java.io.File;

/**
 * 视频文件帧源 — 从本地视频文件逐帧读取，模拟摄像头采集
 *
 * <p>使用 JavaCV 的 {@link FFmpegFrameGrabber} 读取视频文件，
 * 按视频原始帧率在独立线程中循环播放，通过 {@link CameraService.FrameCallback} 回调输出帧。</p>
 *
 * <p>用途：无摄像头环境下的离线演示（答辩展示、功能测试等）。</p>
 */
public class VideoFileService implements FrameSource {

    /** 帧回调 */
    private CameraService.FrameCallback callback;

    /** FFmpeg 帧抓取器 */
    private FFmpegFrameGrabber grabber;

    /** 播放线程 */
    private Thread playThread;

    /** 是否正在播放 */
    private volatile boolean running = false;

    /** 是否循环播放 */
    private boolean loop = true;

    /** 当前加载的视频文件 */
    private File currentFile;

    @Override
    public void setFrameCallback(CameraService.FrameCallback callback) {
        this.callback = callback;
    }

    /**
     * 加载视频文件（不立即播放，等 start() 调用）。
     *
     * @param videoFile 视频文件
     * @throws Exception 文件打开失败时抛出
     */
    public void loadFile(File videoFile) throws Exception {
        if (running) {
            stop();
        }

        if (!videoFile.exists()) {
            throw new java.io.FileNotFoundException("视频文件不存在: " + videoFile.getAbsolutePath());
        }

        this.currentFile = videoFile;

        if (grabber != null) {
            try {
                grabber.stop();
                grabber.release();
            } catch (Exception ignored) {}
            grabber = null;
        }

        grabber = new FFmpegFrameGrabber(videoFile);
        grabber.setImageWidth(640);
        grabber.setImageHeight(480);
        grabber.start();

        System.out.println("[VideoFileService] 视频已加载: " + videoFile.getName()
                + " (" + grabber.getImageWidth() + "x" + grabber.getImageHeight()
                + ", " + grabber.getFrameRate() + " fps)");
    }

    @Override
    public void start() throws Exception {
        if (running) {
            System.out.println("[VideoFileService] 已在播放中");
            return;
        }

        if (grabber == null) {
            throw new IllegalStateException("请先调用 loadFile() 加载视频文件");
        }

        running = true;
        playThread = new Thread(this::playLoop, "VideoFilePlay");
        playThread.setDaemon(true);
        playThread.start();

        System.out.println("[VideoFileService] 开始播放: " + currentFile.getName()
                + (loop ? " (循环)" : ""));
    }

    @Override
    public void stop() {
        running = false;

        if (playThread != null) {
            playThread.interrupt();
            try {
                playThread.join(2000);
            } catch (InterruptedException ignored) {}
            playThread = null;
        }

        if (grabber != null) {
            try {
                grabber.stop();
                grabber.release();
            } catch (Exception e) {
                System.err.println("[VideoFileService] 释放资源失败: " + e.getMessage());
            }
            grabber = null;
        }

        System.out.println("[VideoFileService] 已停止播放");
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /**
     * 设置是否循环播放。
     */
    public void setLoop(boolean loop) {
        this.loop = loop;
    }

    /**
     * 是否循环播放。
     */
    public boolean isLoop() {
        return loop;
    }

    /**
     * 获取当前加载的视频文件。
     */
    public File getCurrentFile() {
        return currentFile;
    }

    /**
     * 播放循环 — 在独立线程中运行。
     *
     * <p>按视频原始帧率逐帧读取并回调，到达末尾时根据 loop 设置决定是否重头播放。</p>
     */
    private void playLoop() {
        double fps = grabber.getFrameRate();
        if (fps <= 0) {
            fps = 15.0; // 默认帧率
        }
        long frameIntervalMs = (long) (1000.0 / fps);

        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                long start = System.currentTimeMillis();

                Frame frame = grabber.grab();
                if (frame == null) {
                    // 视频播放完毕
                    if (loop) {
                        System.out.println("[VideoFileService] 视频播放完毕，重新开始");
                        grabber.restart();
                        continue;
                    } else {
                        System.out.println("[VideoFileService] 视频播放完毕");
                        running = false;
                        break;
                    }
                }

                if (frame.image == null) {
                    // 跳过非图像帧（音频帧等）
                    continue;
                }

                if (callback != null) {
                    callback.onFrame(frame.clone());
                }

                // 控制播放速度
                long elapsed = System.currentTimeMillis() - start;
                long sleepTime = frameIntervalMs - elapsed;
                if (sleepTime > 0) {
                    Thread.sleep(sleepTime);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                System.err.println("[VideoFileService] 播放异常: " + e.getMessage());
            }
        }
    }
}
