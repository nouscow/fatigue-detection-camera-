package com.fatigue.controller;

import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.OcclusionHint;
import com.fatigue.service.EarCalculator;
import com.fatigue.service.FrameProcessingService;
import com.fatigue.service.pipeline.PipelineResult;
import com.fatigue.util.LandmarkValidator;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.paint.Color;

import java.util.List;

/**
 * 视频渲染器 - 负责眼部关键点叠加层绘制
 *
 * <p>
 * 从 MainController 提取，职责：
 * <ul>
 * <li>在 Canvas 上绘制眼部轮廓、EAR 特征点、辅助线</li>
 * <li>根据 EAR 有效性和轮廓可靠性选择绘制样式</li>
 * <li>管理空状态提示文案</li>
 * </ul>
 *
 * <p>
 * OCP 扩展点：
 * <ul>
 * <li>可通过替换 {@link DrawStyle} 实现不同的绘制风格</li>
 * <li>可扩展为支持全脸网格、面部朝向等可视化</li>
 * </ul>
 */
public class VideoRenderer {

    /**
     * 绘制风格策略接口 - 支持替换绘制逻辑。
     */
    public interface DrawStyle {

        String getPrimaryColor();
        String getSecondaryColor();
        double getLineWidth(boolean reliable);
        double getOpacity(boolean reliable);
    }

    /** 默认绘制风格（薄荷绿主色调） */
    private static final DrawStyle DEFAULT_STYLE = new DrawStyle() {

        @Override
        public String getPrimaryColor() {
            return "#A8E6CF";
        }
        @Override
        public String getSecondaryColor() {
            return "#FFD3B6";
        }
        @Override
        public double getLineWidth(boolean reliable) {
            return reliable ? 1.5 : 0.8;
        }
        @Override
        public double getOpacity(boolean reliable) {
            return reliable ? 0.8 : 0.3;
        }
    };

    private final Canvas landmarkCanvas;
    private final EarCalculator earCalculator;
    private final FrameProcessingService frameProcessingService;
    private final Label occlusionHintLabel;
    private DrawStyle drawStyle = DEFAULT_STYLE;

    public VideoRenderer(Canvas landmarkCanvas, EarCalculator earCalculator,
            FrameProcessingService frameProcessingService, Label occlusionHintLabel) {
        this.landmarkCanvas = landmarkCanvas;
        this.earCalculator = earCalculator;
        this.frameProcessingService = frameProcessingService;
        this.occlusionHintLabel = occlusionHintLabel;
    }

    /**
     * 设置绘制风格（支持运行时切换）。
     */
    public void setDrawStyle(DrawStyle style) {
        this.drawStyle = style != null ? style : DEFAULT_STYLE;
    }

    /**
     * 获取当前绘制风格。
     */
    public DrawStyle getDrawStyle() {
        return drawStyle;
    }

    /**
     * 绘制所有人脸的眼部关键点叠加层。
     * <p>
     * 利用头部姿态、眉-眼间距等辅助信号过滤不可靠的轮廓绘制，
     * 确保眼眶绘制的稳定性和正确性。
     * </p>
     *
     * @param faces
     *            检测到的人脸列表
     * @param result
     *            当前帧管线结果（含辅助验证信号）
     */
    public void drawEyeLandmarks(List<FaceLandmarks> faces, PipelineResult result) {
        if (landmarkCanvas == null || faces == null)
            return;

        GraphicsContext gc = landmarkCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, landmarkCanvas.getWidth(), landmarkCanvas.getHeight());

        if (faces.isEmpty())
            return;

        for (int fi = 0; fi < faces.size(); fi++) {
            FaceLandmarks face = faces.get(fi);

            // 过滤低质量人脸：与 FaceCardManager.updateFaceList() 保持一致
            // 只绘制 MEDIUM 及以上质量的人脸眼眶，避免绘制与识别列表不同步
            if (face.getQuality() == FaceQuality.LOW || face.getQuality() == FaceQuality.INVALID) {
                continue;
            }

            int faceNumber = fi + 1;

            double scaleX = landmarkCanvas.getWidth() / face.getImageWidth();
            double scaleY = landmarkCanvas.getHeight() / face.getImageHeight();

            String contourColor = (fi == 0) ? drawStyle.getPrimaryColor() : drawStyle.getSecondaryColor();

            FaceLandmarks.Point[] leftEye = face.getLeftEyePoints();
            FaceLandmarks.Point[] rightEye = face.getRightEyePoints();
            boolean leftEarValid = face.isLeftEyeValid();
            boolean rightEarValid = face.isRightEyeValid();

            // E4: 左右眼对称性检查 — 与 EarCalculator.calculateAverageEar() 对齐
            if (leftEarValid && rightEarValid) {
                double leftSpread = computePointSpreadX(leftEye);
                double rightSpread = computePointSpreadX(rightEye);
                if (leftSpread > 0 && rightSpread > 0) {
                    double symmetryRatio = Math.min(leftSpread, rightSpread) / Math.max(leftSpread, rightSpread);
                    if (symmetryRatio < 0.3) {
                        if (leftSpread < rightSpread) {
                            leftEarValid = false;
                        } else {
                            rightEarValid = false;
                        }
                    }
                }
            }

            // 辅助校验 3 — 俯仰感知回退（仅主脸有效，非主脸用经典校验）
            if (fi == 0 && result != null && Math.abs(result.getHeadPitch()) > 15) {
                if (!leftEarValid && validateEyeBasic(leftEye)) {
                    leftEarValid = true;
                }
                if (!rightEarValid && validateEyeBasic(rightEye)) {
                    rightEarValid = true;
                }
            }

            FaceLandmarks.Point[] leftContour = face.getLeftEyeContourPoints();
            FaceLandmarks.Point[] rightContour = face.getRightEyeContourPoints();

            boolean isFaceAtEdge = isFaceAtFrameEdge(face);

            // 垂直对齐检查（每张脸独立计算）
            double noseTipY = face.getPoint(1).y();
            double leftNormDist = (computeContourCenterY(leftContour) - noseTipY) / face.getImageHeight();
            double rightNormDist = (computeContourCenterY(rightContour) - noseTipY) / face.getImageHeight();
            boolean leftVerticallyAligned = leftNormDist <= -0.11 && leftNormDist >= -0.35;
            boolean rightVerticallyAligned = rightNormDist <= -0.11 && rightNormDist >= -0.35;

            // 辅助校验 1 — 头部偏转（仅主脸有效，非主脸跳过）
            boolean leftYawOk = true, rightYawOk = true;
            if (fi == 0 && result != null) {
                double headYaw = result.getHeadYaw();
                leftYawOk = headYaw <= 45;
                rightYawOk = headYaw >= -45;
            }

            // 辅助校验 2 — 眉-眼间距（仅主脸有效，非主脸跳过）
            boolean leftBrowOk = true, rightBrowOk = true;
            if (fi == 0 && result != null) {
                double leftBrowDist = result.getLeftBrowEyeDist();
                double rightBrowDist = result.getRightBrowEyeDist();
                leftBrowOk = leftBrowDist < 0 || leftBrowDist >= 0.015;
                rightBrowOk = rightBrowDist < 0 || rightBrowDist >= 0.015;
            }

            // 轮廓可见性：满足传统校验 + 辅助信号
            boolean leftContourOk = leftEarValid && leftVerticallyAligned && leftYawOk && leftBrowOk
                    && (isFaceAtEdge || LandmarkValidator.isValidEyeContour(
                            normalizePoints(leftContour, face.getImageWidth(), face.getImageHeight())));
            boolean rightContourOk = rightEarValid && rightVerticallyAligned && rightYawOk && rightBrowOk
                    && (isFaceAtEdge || LandmarkValidator.isValidEyeContour(
                            normalizePoints(rightContour, face.getImageWidth(), face.getImageHeight())));

            double leftContourDist = face.computeEyeContourCentroidDistance(FaceLandmarks.LEFT_EYE_INDICES,
                    FaceLandmarks.LEFT_EYE_CONTOUR_INDICES);
            double rightContourDist = face.computeEyeContourCentroidDistance(FaceLandmarks.RIGHT_EYE_INDICES,
                    FaceLandmarks.RIGHT_EYE_CONTOUR_INDICES);
            boolean leftContourReliable = leftContourDist <= 0.05;
            boolean rightContourReliable = rightContourDist <= 0.05;
            boolean leftContourVisible = leftContourDist <= 0.10;
            boolean rightContourVisible = rightContourDist <= 0.10;

            double earValue = result != null ? result.getSmoothedEar() : 0;

            if (leftEarValid) {
                if (leftContourOk && leftContourVisible) {
                    drawEyeContour(gc, normalizePoints(leftContour, face.getImageWidth(), face.getImageHeight()),
                            landmarkCanvas.getWidth(), landmarkCanvas.getHeight(), contourColor, faceNumber, earValue,
                            leftContourReliable);
                }
                drawEARPoints(gc, leftEye, scaleX, scaleY, contourColor);
            }

            if (rightEarValid) {
                if (rightContourOk && rightContourVisible) {
                    drawEyeContour(gc, normalizePoints(rightContour, face.getImageWidth(), face.getImageHeight()),
                            landmarkCanvas.getWidth(), landmarkCanvas.getHeight(), contourColor, faceNumber, earValue,
                            rightContourReliable);
                }
                drawEARPoints(gc, rightEye, scaleX, scaleY, contourColor);
            }
        }
    }

    /**
     * 更新遮挡提示叠加层。
     */
    public void updateOcclusionHintUI() {
        if (occlusionHintLabel == null)
            return;

        OcclusionHint hint = frameProcessingService != null
                ? frameProcessingService.getCurrentOcclusionHint()
                : OcclusionHint.NONE;
        if (hint != OcclusionHint.NONE) {
            occlusionHintLabel.setText(hint.getMessage());
            occlusionHintLabel.setVisible(true);
            occlusionHintLabel.setManaged(true);
        } else {
            occlusionHintLabel.setVisible(false);
            occlusionHintLabel.setManaged(false);
        }
    }

    // ========== 内部绘制方法 ==========

    private FaceLandmarks.Point[] normalizePoints(FaceLandmarks.Point[] points, int imgW, int imgH) {
        FaceLandmarks.Point[] normalized = new FaceLandmarks.Point[points.length];
        for (int i = 0; i < points.length; i++) {
            normalized[i] = new FaceLandmarks.Point(points[i].x() / imgW, points[i].y() / imgH, points[i].z());
        }
        return normalized;
    }

    /**
     * 计算关键点数组的 X 方向展开度（与 EarCalculator.computeEyePointSpread 一致）。
     */
    private double computePointSpreadX(FaceLandmarks.Point[] points) {
        if (points == null || points.length < 2)
            return 0;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        for (FaceLandmarks.Point p : points) {
            if (p.x() < minX)
                minX = p.x();
            if (p.x() > maxX)
                maxX = p.x();
        }
        return maxX - minX;
    }

    /**
     * 计算轮廓关键点的中心Y坐标（像素）。
     */
    private double computeContourCenterY(FaceLandmarks.Point[] points) {
        if (points == null || points.length == 0)
            return 0;
        double sumY = 0;
        for (FaceLandmarks.Point p : points) {
            sumY += p.y();
        }
        return sumY / points.length;
    }

    /**
     * 判断人脸是否在画面边缘（半脸出画场景）。
     * 基于眼部关键点是否接近画面边界来判断。
     */
    private boolean isFaceAtFrameEdge(FaceLandmarks face) {
        FaceLandmarks.Point[] leftEye = face.getLeftEyePoints();
        FaceLandmarks.Point[] rightEye = face.getRightEyePoints();
        double edgeThreshold = 0.03;

        for (FaceLandmarks.Point p : leftEye) {
            double nx = p.x() / face.getImageWidth();
            double ny = p.y() / face.getImageHeight();
            if (nx < edgeThreshold || nx > 1.0 - edgeThreshold || ny < edgeThreshold || ny > 1.0 - edgeThreshold) {
                return true;
            }
        }
        for (FaceLandmarks.Point p : rightEye) {
            double nx = p.x() / face.getImageWidth();
            double ny = p.y() / face.getImageHeight();
            if (nx < edgeThreshold || nx > 1.0 - edgeThreshold || ny < edgeThreshold || ny > 1.0 - edgeThreshold) {
                return true;
            }
        }
        return false;
    }

    private void drawEyeContour(GraphicsContext gc, FaceLandmarks.Point[] points, double canvasWidth,
            double canvasHeight, String color, int faceNumber, double earValue, boolean reliable) {
        if (points.length < 3)
            return;
        if (earValue < 0)
            return;

        double scaleX = canvasWidth;
        double scaleY = canvasHeight;

        // 将归一化关键点映射为画布像素坐标
        double[] xPts = new double[points.length];
        double[] yPts = new double[points.length];
        double sumX = 0, sumY = 0;
        for (int i = 0; i < points.length; i++) {
            xPts[i] = points[i].x() * scaleX;
            yPts[i] = points[i].y() * scaleY;
            sumX += xPts[i];
            sumY += yPts[i];
        }
        double centroidX = sumX / points.length;
        double centroidY = sumY / points.length;

        if (earValue >= 0) {
            gc.setStroke(Color.web(color, drawStyle.getOpacity(reliable)));
            gc.setLineWidth(drawStyle.getLineWidth(reliable));

            // 绘制多边形轮廓（闭合路径，贴合眼眶形状）
            gc.beginPath();
            gc.moveTo(xPts[0], yPts[0]);
            for (int i = 1; i < points.length; i++) {
                gc.lineTo(xPts[i], yPts[i]);
            }
            gc.closePath();
            gc.stroke();

            // EAR 标签：定位在轮廓质心上方
            String earText = String.format("#%d EAR: %.3f%s", faceNumber, earValue, reliable ? "" : " ?");
            double textX = centroidX - 45;
            double minY = yPts[0];
            for (double y : yPts) {
                if (y < minY)
                    minY = y;
            }
            double textY = minY - 4;
            gc.setFill(Color.rgb(0, 0, 0, 0.6));
            gc.fillRoundRect(textX, textY - 13, reliable ? 95 : 108, 15, 4, 4);
            gc.setFill(Color.web("#E8E0F0"));
            gc.setFont(javafx.scene.text.Font.font("Consolas", 11));
            gc.fillText(earText, textX + 3, textY - 2);
        }
    }

    private void drawEARPoints(GraphicsContext gc, FaceLandmarks.Point[] points, double scaleX, double scaleY,
            String color) {
        if (points.length < 6)
            return;

        double radius = 3.0;

        gc.setStroke(Color.web("#FFD3B6", 0.8));
        gc.setLineWidth(1.5);
        gc.setLineDashes(4, 4);

        if (points.length >= 8) {
            gc.strokeLine(points[1].x() * scaleX, points[1].y() * scaleY, points[7].x() * scaleX,
                    points[7].y() * scaleY);
            gc.strokeLine(points[2].x() * scaleX, points[2].y() * scaleY, points[6].x() * scaleX,
                    points[6].y() * scaleY);
            gc.strokeLine(points[3].x() * scaleX, points[3].y() * scaleY, points[5].x() * scaleX,
                    points[5].y() * scaleY);
        } else {
            gc.strokeLine(points[1].x() * scaleX, points[1].y() * scaleY, points[4].x() * scaleX,
                    points[4].y() * scaleY);
            gc.strokeLine(points[2].x() * scaleX, points[2].y() * scaleY, points[5].x() * scaleX,
                    points[5].y() * scaleY);
        }
        gc.setLineDashes(null);

        for (FaceLandmarks.Point p : points) {
            double px = p.x() * scaleX;
            double py = p.y() * scaleY;
            gc.setFill(Color.rgb(255, 255, 255, 0.9));
            gc.fillOval(px - radius - 1, py - radius - 1, (radius + 1) * 2, (radius + 1) * 2);
            gc.setFill(Color.web(color));
            gc.fillOval(px - radius, py - radius, radius * 2, radius * 2);
        }
    }

    /**
     * 宽松眼部验证：仅检查坐标范围和展开度，跳过眼-鼻关系等俯仰敏感约束。
     * <p>
     * 用于低头/抬头时的回退绘制，此时 isValidEyePoints() 的
     * eyeNoseDist 严格约束（-0.11~-0.30）会误拦正常眼眶。
     * </p>
     *
     * @param points
     *            EAR 8 关键点数组（像素坐标）
     * @return true 当坐标在画面范围内且展开度达到最低要求
     */
    private boolean validateEyeBasic(FaceLandmarks.Point[] points) {
        if (points == null || points.length < 3)
            return false;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (FaceLandmarks.Point p : points) {
            double x = p.x();
            double y = p.y();
            if (x < -0.05 || x > 1.05 || y < -0.05 || y > 1.05)
                return false;
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }
        double spreadX = maxX - minX;
        double spreadY = maxY - minY;
        return spreadX >= 0.003 && spreadY >= 0.003;
    }
}
