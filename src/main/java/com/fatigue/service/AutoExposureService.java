package com.fatigue.service;

import com.fatigue.config.AppConfig;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Scalar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 自动曝光服务 — 根据画面亮度自动调节亮度补偿
 *
 * <p>
 * 原理：测量每帧画面的平均亮度（灰度均值），与目标亮度（128）比较， 通过比例控制（P 控制器）+ 指数移动平均（EMA）平滑，
 * 自动计算亮度补偿值，使画面趋向于目标亮度。
 * </p>
 *
 * <p>
 * 与手动亮度补偿的关系： 最终亮度 = 用户手动值（config） + 自动曝光调整值。 当自动曝光关闭时，调整值为 0，退化为纯手动模式。
 * </p>
 *
 * <p>
 * 线程安全：所有方法仅在摄像头采集线程（单线程）中调用，无需同步。
 * </p>
 */
public class AutoExposureService {

    private static final Logger logger = LoggerFactory.getLogger(AutoExposureService.class);

    /** 目标亮度（8-bit 灰度图中间值） */
    private static final double TARGET_BRIGHTNESS = 128.0;

    /** 死区：亮度偏差在此范围内不调整，防止在合适亮度时来回震荡 */
    private static final double DEAD_ZONE = 8.0;

    /** EMA 平滑系数（越小越平滑，避免亮度剧烈跳变） */
    private static final double ALPHA = 0.05;

    /** 最大调整范围（叠加到手动值上） */
    private static final double MAX_ADJUSTMENT = 80.0;

    /** 当前自动调整值 */
    private double currentAdjustment = 0.0;

    /** 平滑后的亮度测量值（用于诊断日志） */
    private double smoothedBrightness = TARGET_BRIGHTNESS;

    /** 是否已启用（从配置读取） */
    private boolean enabled = false;

    /** Frame ↔ Mat 转换器（复用，避免每帧创建） */
    private final OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();

    /**
     * 处理一帧，更新自动曝光调整值。
     *
     * @param frame
     *            当前帧（不会修改或释放）
     */
    public void update(Frame frame) {
        enabled = AppConfig.getInstance().isAutoExposureEnabled();
        if (!enabled) {
            currentAdjustment = 0.0;
            return;
        }

        double brightness = measureBrightness(frame);
        if (brightness < 0) {
            return; // 测量失败，保持当前调整值
        }

        // EMA 平滑亮度测量值
        smoothedBrightness = smoothedBrightness * (1 - ALPHA) + brightness * ALPHA;

        // 计算偏差
        double error = smoothedBrightness - TARGET_BRIGHTNESS;

        // 死区内不调整
        if (Math.abs(error) < DEAD_ZONE) {
            return;
        }

        // 去掉死区后的有效偏差
        double effectiveError = error > 0 ? error - DEAD_ZONE : error + DEAD_ZONE;

        // 画面太亮 → 需要负补偿（降低亮度）；画面太暗 → 需要正补偿（提高亮度）
        double targetAdjustment = -effectiveError;

        // 限制调整范围
        targetAdjustment = Math.max(-MAX_ADJUSTMENT, Math.min(MAX_ADJUSTMENT, targetAdjustment));

        // EMA 平滑调整值变化（避免突变）
        currentAdjustment = currentAdjustment * (1 - ALPHA) + targetAdjustment * ALPHA;

        // 写入 AppConfig 运行时字段（FrameConverter/FaceDetector 读取）
        AppConfig.getInstance().setAutoExposureAdjustment((int) Math.round(currentAdjustment));
    }

    /**
     * 测量帧的平均亮度（灰度均值）。
     *
     * @return 0-255 的平均亮度值，测量失败返回 -1
     */
    private double measureBrightness(Frame frame) {
        if (frame == null || frame.image == null) {
            return -1;
        }

        Mat bgr = converter.convert(frame);
        if (bgr == null || bgr.empty()) {
            return -1;
        }

        Mat gray = new Mat();
        opencv_imgproc.cvtColor(bgr, gray, opencv_imgproc.COLOR_BGR2GRAY);

        Scalar mean = org.bytedeco.opencv.global.opencv_core.mean(gray);

        // gray 是我们自己分配的，需要释放
        gray.release();
        // bgr 是 converter 返回的视图，不释放（底层内存属于 Frame）

        return mean.get(0);
    }

    /**
     * 获取当前自动调整值（供诊断日志使用）。
     */
    public double getCurrentAdjustment() {
        return currentAdjustment;
    }

    /**
     * 获取平滑后的亮度测量值（供诊断日志使用）。
     */
    public double getSmoothedBrightness() {
        return smoothedBrightness;
    }

    /**
     * 重置自动曝光状态（切换摄像头或重新开始时调用）。
     */
    public void reset() {
        currentAdjustment = 0.0;
        smoothedBrightness = TARGET_BRIGHTNESS;
        AppConfig.getInstance().setAutoExposureAdjustment(0);
        logger.debug("自动曝光已重置");
    }
}
