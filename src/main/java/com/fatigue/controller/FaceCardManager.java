package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.db.entity.Person;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.service.EarCalculator;
import com.fatigue.service.FrameProcessingService;
import com.fatigue.service.FatigueJudge;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * 多脸监测卡片列表管理器 - 独立的 UI 组件
 *
 * <p>
 * 从 MainController 提取，职责：
 * <ul>
 * <li>维护每张脸的 EAR 历史和疲劳指数缓存</li>
 * <li>复用 FaceCardHolder 缓存 UI 节点，避免每帧重建</li>
 * <li>根据疲劳状态动态更新卡片样式</li>
 * </ul>
 *
 * <p>
 * OCP 扩展点：
 * <ul>
 * <li>可通过替换 {@link CardFactory} 自定义卡片 UI 布局</li>
 * <li>可扩展为支持不同类型的监测卡片（如心率卡片、血氧卡片）</li>
 * </ul>
 */
public class FaceCardManager {

    /**
     * 卡片工厂接口 - 支持自定义卡片 UI 布局。
     */
    public interface CardFactory {

        FaceCardHolder createCard(int faceNum);
    }

    /** 默认卡片工厂 */
    private final CardFactory defaultCardFactory = this::createDefaultFaceCard;

    private final VBox faceListPane;
    private final EarCalculator earCalculator;
    private final FatigueJudge fatigueJudge;
    private final FrameProcessingService frameProcessingService;

    /** 人脸卡片 UI 节点缓存 */
    private final Map<Integer, FaceCardHolder> faceCardHolders = new HashMap<>();

    /** 每张脸的 EAR 历史记录 */
    private final Map<Integer, Queue<Boolean>> faceEarHistories = new HashMap<>();

    /** 每张脸的疲劳指数缓存 */
    private final Map<Integer, Double> faceFatigueIndices = new HashMap<>();

    /** 空状态提示标签 */
    private Label emptyStateLabel;

    /** 当前平滑 EAR 和有效性（由 MainController 更新） */
    private double currentSmoothedEar = 0.0;
    private boolean currentEarValid = false;

    public FaceCardManager(VBox faceListPane, EarCalculator earCalculator, FatigueJudge fatigueJudge,
            FrameProcessingService frameProcessingService) {
        this.faceListPane = faceListPane;
        this.earCalculator = earCalculator;
        this.fatigueJudge = fatigueJudge;
        this.frameProcessingService = frameProcessingService;
    }

    /**
     * 更新当前帧的 EAR 数据（由 MainController 每帧调用）。
     */
    public void setCurrentEar(double smoothedEar, boolean earValid) {
        this.currentSmoothedEar = smoothedEar;
        this.currentEarValid = earValid;
    }

    /**
     * 更新多脸监测卡片列表。
     *
     * @param faces
     *            检测到的人脸列表
     * @param faceIdentities
     *            人脸识别结果映射
     */
    public int updateFaceList(List<FaceLandmarks> faces, Map<Integer, Person> faceIdentities) {
        if (faceListPane == null)
            return 0;

        if (faces == null || faces.isEmpty()) {
            faceListPane.getChildren().clear();
            faceCardHolders.clear();

            if (emptyStateLabel == null) {
                emptyStateLabel = new Label();
                emptyStateLabel.getStyleClass().add("empty-state-label");
                emptyStateLabel.setTextFill(Color.web("#C0C0D0"));
                emptyStateLabel.setStyle("-fx-font-size: 12px; -fx-padding: 24 0 0 0;");
            }

            if (frameProcessingService != null && frameProcessingService.isCameraObstructed()) {
                emptyStateLabel.setText("摄像头可能被遮挡");
                emptyStateLabel.setTextFill(Color.web("#FF6B6B"));
                emptyStateLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 24 0 0 0;");
            } else {
                emptyStateLabel.setText(getEmptyStateMessage());
                emptyStateLabel.setTextFill(Color.web("#C0C0D0"));
                emptyStateLabel.setStyle("-fx-font-size: 12px; -fx-padding: 24 0 0 0;");
            }

            if (!faceListPane.getChildren().contains(emptyStateLabel)) {
                faceListPane.getChildren().add(emptyStateLabel);
            }
            faceEarHistories.clear();
            faceFatigueIndices.clear();
            return 0;
        }

        if (emptyStateLabel != null) {
            faceListPane.getChildren().remove(emptyStateLabel);
        }

        int windowSize = AppConfig.getInstance().getWindowSize();
        int faceCount = faces.size();
        int displayedCount = 0;

        faceCardHolders.keySet().removeIf(k -> {
            if (k > faceCount) {
                FaceCardHolder removed = faceCardHolders.get(k);
                if (removed != null)
                    faceListPane.getChildren().remove(removed.card);
                return true;
            }
            return false;
        });
        faceEarHistories.keySet().removeIf(k -> k > faceCount);
        faceFatigueIndices.keySet().removeIf(k -> k > faceCount);

        if (faceListPane.getChildren().isEmpty() && !faceCardHolders.isEmpty()) {
            for (int i = 1; i <= faceCount; i++) {
                FaceCardHolder h = faceCardHolders.get(i);
                if (h != null)
                    faceListPane.getChildren().add(h.card);
            }
        }

        for (int fi = 0; fi < faceCount; fi++) {
            FaceLandmarks face = faces.get(fi);

            // 过滤低质量人脸：只展示 MEDIUM 及以上质量的人脸
            if (face.getQuality() == FaceQuality.LOW || face.getQuality() == FaceQuality.INVALID) {
                continue;
            }

            int faceNum = fi + 1;

            double faceFatigueIndex;
            double displayEar = -1;

            if (fi == 0) {
                faceFatigueIndex = fatigueJudge.getFatigueIndex();
                displayEar = currentSmoothedEar;
                faceEarHistories.computeIfAbsent(faceNum, k -> new LinkedList<>());
            } else {
                double avgEar = earCalculator.calculateAverageEar(face);
                displayEar = avgEar;
                boolean faceEarValid = (avgEar >= 0);

                Queue<Boolean> history = faceEarHistories.computeIfAbsent(faceNum, k -> new LinkedList<>());
                double earThreshold = earCalculator.getAdaptiveThreshold(AppConfig.getInstance().getEarThreshold());
                if (faceEarValid) {
                    history.add(avgEar < earThreshold);
                    while (history.size() > windowSize) {
                        history.poll();
                    }
                }
                long closedFrames = history.stream().filter(b -> b).count();
                faceFatigueIndex = history.isEmpty() ? 0.0 : (double) closedFrames / history.size() * 100.0;
            }
            faceFatigueIndices.put(faceNum, faceFatigueIndex);

            double yellowThreshold = AppConfig.getInstance().getFatigueYellow();
            double redThreshold = AppConfig.getInstance().getFatigueRed();
            FatigueState faceState;
            if (faceFatigueIndex >= redThreshold) {
                faceState = FatigueState.RED;
            } else if (faceFatigueIndex >= yellowThreshold) {
                faceState = FatigueState.YELLOW;
            } else {
                faceState = FatigueState.NORMAL;
            }

            FaceCardHolder holder = faceCardHolders.get(faceNum);
            if (holder == null) {
                holder = defaultCardFactory.createCard(faceNum);
                faceCardHolders.put(faceNum, holder);
                faceListPane.getChildren().add(holder.card);
            }

            Person person = faceIdentities != null ? faceIdentities.get(fi) : null;
            holder.nameLabel.setText(person != null ? person.getName() : "人脸 #" + faceNum);
            holder.stateLabel.setText(faceState.getLabel());
            holder.progressBar.setProgress(faceFatigueIndex / 100.0);
            holder.progressLabel.setText(String.format("%.1f%%", faceFatigueIndex));
            holder.earLabel.setText(String.format("EAR: %.3f", displayEar));

            // 卡片边框颜色随疲劳状态变化
            String targetClass;
            if (faceState == FatigueState.YELLOW) {
                targetClass = "face-card-mild";
            } else if (faceState == FatigueState.RED) {
                targetClass = "face-card-severe";
            } else {
                targetClass = "face-card-normal";
            }
            holder.card.getStyleClass().removeAll("face-card-normal", "face-card-mild", "face-card-severe");
            holder.card.getStyleClass().add(targetClass);

            // 进度条颜色随疲劳状态变化：绿色(正常) → 橙色(轻度) → 红色(严重)
            holder.progressBar.getStyleClass().removeAll("metric-bar-normal", "metric-bar-mild", "metric-bar-severe");
            if (faceState == FatigueState.YELLOW) {
                holder.progressBar.getStyleClass().add("metric-bar-mild");
            } else if (faceState == FatigueState.RED) {
                holder.progressBar.getStyleClass().add("metric-bar-severe");
            }
            displayedCount++;
        }
        return displayedCount;
    }

    /**
     * 重置所有状态（停止监测时调用）。
     */
    public void reset() {
        faceEarHistories.clear();
        faceFatigueIndices.clear();
        faceCardHolders.clear();
        if (faceListPane != null) {
            faceListPane.getChildren().clear();
        }
    }

    /**
     * 获取指定人脸的疲劳指数。
     */
    public double getFaceFatigueIndex(int faceNum) {
        return faceFatigueIndices.getOrDefault(faceNum, 0.0);
    }

    // ========== 卡片创建 ==========

    private FaceCardHolder createDefaultFaceCard(int faceNum) {
        VBox card = new VBox(8);
        card.getStyleClass().addAll("face-card", "face-card-normal");

        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);

        Label nameLabel = new Label("人脸 #" + faceNum);
        nameLabel.getStyleClass().add("face-number");
        nameLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        Label stateLabel = new Label("正常");
        stateLabel.getStyleClass().add("face-state");
        stateLabel.setStyle("-fx-font-size: 12px;");

        header.getChildren().addAll(nameLabel, stateLabel);
        VBox.setMargin(header, new Insets(8, 8, 0, 8));

        HBox progressBox = new HBox(8);
        progressBox.setAlignment(Pos.CENTER_LEFT);
        progressBox.setMaxWidth(200);

        ProgressBar progressBar = new ProgressBar();
        progressBar.setProgress(0);
        progressBar.getStyleClass().add("metric-bar");
        progressBar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progressBar, Priority.ALWAYS);
        progressBar.setPrefHeight(12);

        Label progressLabel = new Label("0.0%");
        progressLabel.setStyle("-fx-font-size: 11px;");

        progressBox.getChildren().addAll(progressBar, progressLabel);
        VBox.setMargin(progressBox, new Insets(0, 8, 0, 8));

        Label earLabel = new Label("EAR: -1.000");
        earLabel.getStyleClass().add("ear-value");
        earLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #888;");
        VBox.setMargin(earLabel, new Insets(0, 8, 8, 8));

        card.getChildren().addAll(header, progressBox, earLabel);
        return new FaceCardHolder(card, nameLabel, stateLabel, progressBar, progressLabel, earLabel);
    }

    private String getEmptyStateMessage() {
        if (frameProcessingService == null)
            return "暂无检测到人脸";
        com.fatigue.model.OcclusionHint hint = frameProcessingService.getCurrentOcclusionHint();
        return hint.getMessage().isEmpty() ? "暂无检测到人脸" : hint.getMessage();
    }

    // ========== 内部数据类 ==========

    /**
     * 人脸卡片 UI 节点持有者。
     */
    private static class FaceCardHolder {

        final VBox card;
        final Label nameLabel;
        final Label stateLabel;
        final ProgressBar progressBar;
        final Label progressLabel;
        final Label earLabel;

        FaceCardHolder(VBox card, Label nameLabel, Label stateLabel, ProgressBar progressBar, Label progressLabel,
                Label earLabel) {
            this.card = card;
            this.nameLabel = nameLabel;
            this.stateLabel = stateLabel;
            this.progressBar = progressBar;
            this.progressLabel = progressLabel;
            this.earLabel = earLabel;
        }
    }
}
