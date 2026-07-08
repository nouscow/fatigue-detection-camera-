package com.fatigue.util;

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_core.Mat;

import java.nio.ByteBuffer;

/**
 * JavaCV Frame → JavaFX Image 转换器
 *
 * <p>摄像头采集到的帧是 JavaCV 的 {@link Frame} 格式（底层是 OpenCV Mat），
 * JavaFX 的 {@link javafx.scene.image.ImageView} 只能显示 {@link Image}，
 * 因此需要做格式转换。</p>
 *
 * <p>转换流程：
 * <ol>
 *   <li>Frame → OpenCV Mat（通过 OpenCVFrameConverter）</li>
 *   <li>Mat BGR → Mat RGB（OpenCV 默认 BGR，JavaFX 需要 RGB）</li>
 *   <li>Mat RGB → byte[] → WritableImage（通过 PixelWriter）</li>
 * </ol>
 *
 * <p>【性能提示】避免每帧都 new WritableImage，应复用同一实例。
 * 本类内部缓存了 rgbMat 和 WritableImage，只需首次创建。</p>
 *
 * <p>【李】在 CameraService 的采集循环中调用 {@link #convert(Frame)} 拿到 JavaFX Image。</p>
 * <p>【樊】在 MainController 中将返回的 Image 设置到 ImageView。</p>
 */
public class FrameConverter {

    /** Frame ↔ Mat 转换器（JavaCV 提供） */
    private final OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();

    /** 复用：BGR → RGB 转换后的 Mat，避免每帧分配 */
    private Mat rgbMat;

    /** 复用：JavaFX 可写图像，避免每帧分配 */
    private WritableImage writableImage;

    /** 复用的像素字节缓冲区 */
    private byte[] pixelBuffer;

    /**
     * 将 JavaCV Frame 转换为 JavaFX Image。
     *
     * <p>注意：此方法返回的 Image 是内部缓存的 WritableImage，
     * 每次调用都会覆盖其内容。如果需要在别处保留某一帧的快照，
     * 请调用 {@code SnapshotParameters} 截图。</p>
     *
     * @param frame JavaCV 采集到的原始帧
     * @return 可直接设置到 ImageView 的 JavaFX Image，转换失败返回 null
     */
    public Image convert(Frame frame) {
        if (frame == null || frame.image == null) {
            return null;
        }

        // Step 1: Frame → Mat (BGR)
        Mat bgrMat = converter.convert(frame);
        if (bgrMat == null || bgrMat.empty()) {
            return null;
        }

        int width = bgrMat.cols();
        int height = bgrMat.rows();

        // Step 2: BGR → RGB
        if (rgbMat == null || rgbMat.cols() != width || rgbMat.rows() != height) {
            rgbMat = new Mat(height, width, bgrMat.type());
        }
        opencv_imgproc.cvtColor(bgrMat, rgbMat, opencv_imgproc.COLOR_BGR2RGB);

        // Step 3: Mat → byte[] → WritableImage
        int bufferSize = width * height * 3; // RGB 3 bytes per pixel
        if (pixelBuffer == null || pixelBuffer.length != bufferSize) {
            pixelBuffer = new byte[bufferSize];
        }
        rgbMat.data().get(pixelBuffer);

        if (writableImage == null || (int) writableImage.getWidth() != width || (int) writableImage.getHeight() != height) {
            writableImage = new WritableImage(width, height);
        }

        // 使用 PixelWriter 直接写入，避免中间对象
        writableImage.getPixelWriter().setPixels(
                0, 0, width, height,
                PixelFormat.getByteRgbInstance(),
                ByteBuffer.wrap(pixelBuffer),
                width * 3 // scanline stride
        );

        return writableImage;
    }

    /**
     * 释放本地资源（应用退出时调用）。
     */
    public void release() {
        if (rgbMat != null) {
            rgbMat.release();
            rgbMat = null;
        }
        // WritableImage 是 Java 对象，由 GC 回收
        pixelBuffer = null;
    }
}
