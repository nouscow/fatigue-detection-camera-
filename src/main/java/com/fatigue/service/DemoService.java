package com.fatigue.service;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FatigueState;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/**
 * 演示模式服务 — 管理无摄像头时的模拟人脸检测与疲劳判定。
 *
 * <p>
 * 职责：
 * <ul>
 * <li>生成模拟人脸关键点数据（478 点）</li>
 * <li>模拟 EAR 眨眼波形</li>
 * <li>调用 EarCalculator / FatigueJudge 进行疲劳判定</li>
 * </ul>
 *
 * <p>
 * 从 MainController 提取（阶段二 2c），原 processDemoFrame + generateDemoFace。
 * </p>
 */
public class DemoService {

    /** 演示模式是否激活 */
    private boolean active = false;

    /** 模拟 EAR 值 */
    private double demoEarValue = 0.3;

    /** 模拟 EAR 变化方向（正=睁眼，负=闭眼） */
    private double demoEarDirection = -0.02;

    private final EarCalculator earCalculator;
    private final FatigueJudge fatigueJudge;

    /**
     * 构造演示服务。
     *
     * @param earCalculator
     *            EAR 计算器（共享实例，演示模式下也需更新基线）
     * @param fatigueJudge
     *            疲劳判定器（共享实例）
     */
    public DemoService(EarCalculator earCalculator, FatigueJudge fatigueJudge) {
        this.earCalculator = earCalculator;
        this.fatigueJudge = fatigueJudge;
    }

    /**
     * 处理一帧演示数据。
     *
     * <p>
     * 生成模拟人脸 → 模拟 EAR → 更新基线 → 疲劳判定。
     * </p>
     *
     * @return 不可变的演示帧结果
     */
    public DemoResult processFrame() {
        List<FaceLandmarks> faces = generateDemoFace();
        double rawEar = demoEarValue;
        boolean faceDetected = !faces.isEmpty();
        boolean earValid = true; // 演示模式下始终有效
        FaceLandmarks primaryFace = faceDetected ? faces.get(0) : null;

        if (faceDetected) {
            // 模拟眨眼行为
            if (demoEarValue <= 0.15 || demoEarValue >= 0.4) {
                demoEarDirection = -demoEarDirection;
            }
            demoEarValue += demoEarDirection;
            rawEar = demoEarValue;

            // 自适应校准
            earCalculator.updateBaseline(rawEar);
            earCalculator.updateEarRange(rawEar);

            // 疲劳判定
            double adaptiveThreshold = earCalculator.getAdaptiveThreshold(AppConfig.getInstance().getEarThreshold());
            fatigueJudge.update(rawEar, adaptiveThreshold, 1.0);
        } else {
            fatigueJudge.onNoFaceDetected();
        }

        FatigueState state = fatigueJudge.getCurrentState();
        return new DemoResult(faces, rawEar, earValid, faceDetected, state, primaryFace);
    }

    /**
     * 生成模拟人脸关键点数据（478 点）。
     */
    private List<FaceLandmarks> generateDemoFace() {
        List<FaceLandmarks> faces = new LinkedList<>();
        ArrayList<FaceLandmarks.Point> points = new ArrayList<>();

        double centerX = 0.5;
        double centerY = 0.5;

        // 左眼关键点（8 个）
        for (int i = 0; i < 8; i++) {
            double angle = 2 * Math.PI * i / 8;
            double x = centerX - 0.1 + 0.02 * Math.cos(angle);
            double y = centerY - 0.05 + 0.01 * Math.sin(angle);
            points.add(new FaceLandmarks.Point(x, y, 0.0));
        }

        // 右眼关键点（8 个）
        for (int i = 0; i < 8; i++) {
            double angle = 2 * Math.PI * i / 8;
            double x = centerX + 0.1 + 0.02 * Math.cos(angle);
            double y = centerY - 0.05 + 0.01 * Math.sin(angle);
            points.add(new FaceLandmarks.Point(x, y, 0.0));
        }

        // 填充剩余关键点至 478 个
        for (int i = 16; i < 478; i++) {
            double x = Math.random() * 0.8 + 0.1;
            double y = Math.random() * 0.8 + 0.1;
            points.add(new FaceLandmarks.Point(x, y, 0.0));
        }

        FaceLandmarks face = new FaceLandmarks(points, 640, 480);
        faces.add(face);
        return faces;
    }

    /**
     * 重置演示状态。
     */
    public void reset() {
        demoEarValue = 0.3;
        demoEarDirection = -0.02;
    }

    // ========== 结果类 ==========

    /**
     * 演示帧处理结果（不可变）。
     */
    public static class DemoResult {

        private final List<FaceLandmarks> faces;
        private final double rawEar;
        private final boolean earValid;
        private final boolean faceDetected;
        private final FatigueState fatigueState;
        private final FaceLandmarks primaryFace;

        public DemoResult(List<FaceLandmarks> faces, double rawEar, boolean earValid, boolean faceDetected,
                FatigueState fatigueState, FaceLandmarks primaryFace) {
            this.faces = faces;
            this.rawEar = rawEar;
            this.earValid = earValid;
            this.faceDetected = faceDetected;
            this.fatigueState = fatigueState;
            this.primaryFace = primaryFace;
        }

        public List<FaceLandmarks> getFaces() {
            return faces;
        }
        public double getRawEar() {
            return rawEar;
        }
        public boolean isEarValid() {
            return earValid;
        }
        public boolean isFaceDetected() {
            return faceDetected;
        }
        public FatigueState getFatigueState() {
            return fatigueState;
        }
        public FaceLandmarks getPrimaryFace() {
            return primaryFace;
        }
    }

    // ========== Getters / Setters ==========

    public boolean isActive() {
        return active;
    }
    public void setActive(boolean active) {
        this.active = active;
    }
}
