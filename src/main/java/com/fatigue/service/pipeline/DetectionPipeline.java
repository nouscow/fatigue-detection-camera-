package com.fatigue.service.pipeline;

import com.fatigue.config.AppConfig;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.service.AutoExposureService;
import com.fatigue.service.EarBaselineManager;
import com.fatigue.service.EarCalculator;
import com.fatigue.service.FaceDetectorService;
import com.fatigue.service.FatigueJudge;
import org.bytedeco.javacv.Frame;

import java.util.Comparator;
import java.util.List;

/**
 * 检测流水线编排器 - 串联从原始帧到疲劳判定的完整流程
 *
 * <p>此类是重构后的核心组件，负责编排各个Service的调用顺序，
 * 将原本分散在 MainController 中的业务逻辑集中到这里。</p>
 *
 * <p>处理流程：
 * <pre>
 * Frame → AutoExposureService → FaceDetector → EarCalculator
 *       → EarBaselineManager → FatigueJudge → PipelineResult
 * </pre>
 *
 * <p>设计原则：
 * <ul>
 *   <li>单一职责：只负责流程编排，不包含具体算法实现</li>
 *   <li>依赖注入：所有Service通过构造函数注入，便于测试</li>
 *   <li>无状态：本身不保存状态，状态由各Service管理</li>
 * </ul>
 */
public class DetectionPipeline {

    private final FaceDetectorService faceDetector;
    private final EarCalculator earCalculator;
    private final EarBaselineManager baselineManager;
    private final FatigueJudge fatigueJudge;
    private final AutoExposureService exposureService;

    /**
     * 构造检测流水线。
     *
     * @param detector 人脸检测服务
     * @param earCalc EAR计算器
     * @param baselineMgr EAR基线管理器
     * @param judge 疲劳判定器
     * @param exposure 自动曝光服务
     */
    public DetectionPipeline(FaceDetectorService detector,
                            EarCalculator earCalc,
                            EarBaselineManager baselineMgr,
                            FatigueJudge judge,
                            AutoExposureService exposure) {
        this.faceDetector = detector;
        this.earCalculator = earCalc;
        this.baselineManager = baselineMgr;
        this.fatigueJudge = judge;
        this.exposureService = exposure;
    }

    /**
     * 处理单帧 - 执行完整的检测流程并返回结果。
     *
     * <p>此方法运行在非UI线程（摄像头回调线程）中，
     * 所有UI更新应由调用方在 Platform.runLater 中执行。</p>
     *
     * @param frame 摄像头原始帧
     * @return 结构化的检测结果
     */
    public PipelineResult processFrame(Frame frame) {
        // Step 1: 自动曝光调整
        if (exposureService != null) {
            exposureService.update(frame);
        }

        // Step 2: 人脸检测（多脸模式）
        List<FaceLandmarks> faces = faceDetector.detectAll(frame);

        // Step 3: 无人脸处理
        if (faces == null || faces.isEmpty()) {
            // 注意：不再在此处调用 fatigueJudge.onNoFaceDetected()
            // 由 MainController 统一管理疲劳判定，避免双重调用
            return PipelineResult.noFace();
        }

        // Step 4: 选取最佳质量的人脸
        FaceLandmarks bestFace = selectBestFace(faces);

        // Step 5: EAR计算
        double avgEar = earCalculator.calculateAverageEar(bestFace);
        boolean earValid = avgEar >= 0;

        // Step 6: 基线更新（仅当EAR有效时）
        double threshold = AppConfig.getInstance().getEarThreshold();
        if (earValid) {
            baselineManager.updateBaseline(avgEar);
            threshold = baselineManager.getCalibratedThreshold(threshold);
        }

        // Step 7: 确定置信度
        double confidence = determineConfidence(bestFace.getQuality());

        // Step 8: 疲劳判定 — 已由 MainController 统一管理（使用平滑后的 EAR + 回退机制）
        // Pipeline 不再直接调用 fatigueJudge，避免绕过 Controller 的 EAR 平滑/回退逻辑

        // Step 9: 构建结果
        return new PipelineResult(
            faces,
            avgEar,
            earValid,
            bestFace.getQuality(),
            fatigueJudge.getFatigueIndex(),
            fatigueJudge.getCurrentState(),
            threshold,
            confidence
        );
    }

    /**
     * 从多张人脸中选择最佳质量的一张。
     *
     * @param faces 检测到的人脸列表
     * @return 质量最高的人脸
     */
    private FaceLandmarks selectBestFace(List<FaceLandmarks> faces) {
        // FaceQuality.ordinal(): HIGH=0, MEDIUM=1, LOW=2, INVALID=3
        // 使用 min() 选择 ordinal 最小的（即质量最高的）
        return faces.stream()
            .min(Comparator.comparingInt(f -> f.getQuality().ordinal()))
            .orElse(faces.get(0));
    }

    /**
     * 根据人脸质量确定置信度。
     *
     * @param quality 人脸质量等级
     * @return 0.0-1.0的置信度值
     */
    private double determineConfidence(FaceQuality quality) {
        switch (quality) {
            case HIGH:
                return 1.0;
            case MEDIUM:
                return 0.6;
            case LOW:
                return 0.3;
            case INVALID:
            default:
                return 0.1;
        }
    }

    /**
     * 重置所有状态（切换摄像头或重新校准时调用）。
     */
    public void reset() {
        if (fatigueJudge != null) {
            fatigueJudge.reset("Pipeline重置");
        }
        if (baselineManager != null) {
            baselineManager.reset();
        }
        if (exposureService != null) {
            exposureService.reset();
        }
    }

    /**
     * 获取疲劳判定器引用（用于高级用法）。
     */
    public FatigueJudge getFatigueJudge() {
        return fatigueJudge;
    }

    /**
     * 获取EAR基线管理器引用（用于高级用法）。
     */
    public EarBaselineManager getBaselineManager() {
        return baselineManager;
    }
}
