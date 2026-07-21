package com.fatigue.service;

/**
 * 帧源接口 — 统一摄像头采集和视频文件播放
 *
 * <p>
 * MainController 通过此接口消费帧数据，不感知底层数据源是摄像头还是视频文件。
 * </p>
 *
 * <p>
 * 实现类：
 * <ul>
 * <li>{@link CameraService} — 实时摄像头采集</li>
 * <li>{@link VideoFileService} — 视频文件逐帧播放</li>
 * </ul>
 */
public interface FrameSource {

    /**
     * 设置帧回调。必须在 {@link #start()} 之前调用。
     *
     * @param callback
     *            每帧回调
     */
    void setFrameCallback(CameraService.FrameCallback callback);

    /**
     * 启动帧采集/播放。
     *
     * @throws Exception
     *             采集源打开失败时抛出
     */
    void start() throws Exception;

    /**
     * 停止帧采集/播放，释放资源。
     */
    void stop();

    /**
     * 是否正在采集/播放。
     */
    boolean isRunning();
}
