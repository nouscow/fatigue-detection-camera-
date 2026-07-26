package com.fatigue.controller;

import com.fatigue.config.AppConfig;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.model.FaceLandmarks;
import com.fatigue.model.FaceQuality;
import com.fatigue.model.FatigueState;
import com.fatigue.service.EarCalculator;
import com.fatigue.service.FaceRecognitionService;
import com.fatigue.service.FrameProcessingService;
import com.fatigue.service.FatigueJudge;
import com.fatigue.service.PersonRegistry;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

    private static final Logger logger = LoggerFactory.getLogger(FaceCardManager.class);

    /**
     * 卡片工厂接口 - 支持自定义卡片 UI 布局。
     */
    public interface CardFactory {

        FaceCardHolder createCard(int faceId, int displayNum);
    }

    /** 默认卡片工厂 */
    private final CardFactory defaultCardFactory = this::createDefaultFaceCard;

    private final VBox faceListPane;
    private final EarCalculator earCalculator;
    private final FatigueJudge fatigueJudge;
    private final FrameProcessingService frameProcessingService;

    /** 人脸卡片 UI 节点缓存（key = faceId） */
    private final Map<Integer, FaceCardHolder> faceCardHolders = new HashMap<>();

    /** 每张脸的 EAR 历史记录（key = faceId） */
    private final Map<Integer, Queue<Boolean>> faceEarHistories = new HashMap<>();

    /** 每张脸的疲劳指数缓存（key = faceId） */
    private final Map<Integer, Double> faceFatigueIndices = new HashMap<>();

    /** 每张脸对应的人员身份（key = faceId，右键菜单判断已建档/未建档） */
    private final Map<Integer, Person> facePersonMap = new HashMap<>();

    /** [Fix #6] faceId → 显示编号（按首次出现顺序分配 #1, #2, #3...） */
    private final Map<Integer, Integer> faceIdToDisplayNum = new LinkedHashMap<>();

    /** [Fix #6] 下一个显示编号（不回收，保证同一会话内编号唯一） */
    private int nextDisplayNum = 1;

    /** 当前帧的人脸列表引用（由 updateFaceList 更新，供 handleCreateProfile 读取 embedding） */
    private List<FaceLandmarks> currentFaces;

    /** 空状态提示标签 */
    private Label emptyStateLabel;

    /** 当前平滑 EAR 和有效性（由 MainController 更新） */
    private double currentSmoothedEar = 0.0;
    private boolean currentEarValid = false;

    // ========== 人脸卡片点击注册依赖（可选，由 MainController 注入） ==========

    /** 人脸识别服务 — 用于注册 embedding */
    private FaceRecognitionService faceRecognitionService;

    /** 人员数据仓库 — 用于新增 Person 记录 */
    private FaceDataRepository faceDataRepository;

    /** 人员注册管理 — 用于关联 embedding 与 Person */
    private PersonRegistry personRegistry;

    /** embedding 提供者 — 从人脸索引获取最新的 embedding（通常由 DetectionPipeline 提供） */
    private Function<Integer, float[]> embeddingProvider;

    /** 注册/删除档案后触发的回调（使识别缓存失效，强制下一帧重新识别） */
    private Runnable onProfileChanged;

    public FaceCardManager(VBox faceListPane, EarCalculator earCalculator, FatigueJudge fatigueJudge,
            FrameProcessingService frameProcessingService) {
        this.faceListPane = faceListPane;
        this.earCalculator = earCalculator;
        this.fatigueJudge = fatigueJudge;
        this.frameProcessingService = frameProcessingService;
    }

    /**
     * 注入人脸注册相关依赖（可选）。
     *
     * <p>
     * 注入后，右键点击人脸卡片可新建档案/删除。
     * 未注入时右键菜单选项为禁用状态。
     * </p>
     *
     * @param recognitionService 人脸识别服务
     * @param repository         人员数据仓库
     * @param registry           人员注册管理
     * @param embeddingProvider  从人脸索引获取最新 embedding 的函数
     * @param onProfileChanged   注册/删除档案后的回调（用于使识别缓存失效）
     */
    public void setRegistrationDeps(FaceRecognitionService recognitionService,
            FaceDataRepository repository, PersonRegistry registry,
            Function<Integer, float[]> embeddingProvider,
            Runnable onProfileChanged) {
        this.faceRecognitionService = recognitionService;
        this.faceDataRepository = repository;
        this.personRegistry = registry;
        this.embeddingProvider = embeddingProvider;
        this.onProfileChanged = onProfileChanged;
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

        this.currentFaces = faces;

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

        // 收集当前帧活跃的 faceId，用于清理不活跃的卡片
        Set<Integer> activeFaceIds = new HashSet<>();
        for (int fi = 0; fi < faces.size(); fi++) {
            FaceLandmarks face = faces.get(fi);
            if (face.getQuality() != FaceQuality.LOW && face.getQuality() != FaceQuality.INVALID) {
                int fid = face.getFaceId();
                if (fid < 0) fid = fi; // fallback：未经 pipeline 处理的人脸
                activeFaceIds.add(fid);
            }
        }

        // 清理不活跃的 faceId 对应的卡片和缓存
        faceCardHolders.keySet().removeIf(id -> {
            if (!activeFaceIds.contains(id)) {
                FaceCardHolder removed = faceCardHolders.get(id);
                if (removed != null)
                    faceListPane.getChildren().remove(removed.card);
                return true;
            }
            return false;
        });
        faceEarHistories.keySet().removeIf(id -> !activeFaceIds.contains(id));
        faceFatigueIndices.keySet().removeIf(id -> !activeFaceIds.contains(id));
        facePersonMap.keySet().removeIf(id -> !activeFaceIds.contains(id));
        faceIdToDisplayNum.keySet().removeIf(id -> !activeFaceIds.contains(id));
        // 注意：nextDisplayNum 不回收，保证同一会话内编号唯一

        if (faceListPane.getChildren().isEmpty() && !faceCardHolders.isEmpty()) {
            for (FaceCardHolder h : faceCardHolders.values()) {
                faceListPane.getChildren().add(h.card);
            }
        }

        for (int fi = 0; fi < faceCount; fi++) {
            FaceLandmarks face = faces.get(fi);

            // 过滤低质量人脸：只展示 MEDIUM 及以上质量的人脸
            if (face.getQuality() == FaceQuality.LOW || face.getQuality() == FaceQuality.INVALID) {
                continue;
            }

            int faceId = face.getFaceId();
            if (faceId < 0) faceId = fi; // fallback：未经 pipeline 处理的人脸（如演示模式）

            // [Fix #6] 显示编号：按首次出现顺序分配，对用户有意义
            int displayNum = faceIdToDisplayNum.computeIfAbsent(faceId, k -> nextDisplayNum++);

            double faceFatigueIndex;
            double displayEar = -1;
            FatigueState faceState;

            if (fi == 0) {
                // 主脸：始终使用 PipelineResult 的全局数据（FatigueJudge 主脸链路）
                faceFatigueIndex = fatigueJudge.getFatigueIndex();
                displayEar = currentSmoothedEar;
                faceEarHistories.computeIfAbsent(faceId, k -> new LinkedList<>());
                double yellowThreshold = AppConfig.getInstance().getFatigueYellow();
                double redThreshold = AppConfig.getInstance().getFatigueRed();
                faceState = FatigueState.fromIndex(faceFatigueIndex, yellowThreshold, redThreshold);
            } else if (AppConfig.getInstance().isPerFaceEarEnabled()) {
                // [Phase 2] 非主脸：直接从 FaceLandmarks 读取（Pipeline 已处理）
                displayEar = face.getCurrentEar();
                faceFatigueIndex = face.getFatigueIndex();
                faceState = face.getFatigueState();
            } else {
                // fallback：当前的裸滑窗逻辑（保留不删）
                double avgEar = earCalculator.calculateAverageEar(face);
                displayEar = avgEar;
                boolean faceEarValid = (avgEar >= 0);

                Queue<Boolean> history = faceEarHistories.computeIfAbsent(faceId, k -> new LinkedList<>());
                double earThreshold = earCalculator.getCalibratedThreshold(AppConfig.getInstance().getEarThreshold());
                if (faceEarValid) {
                    history.add(avgEar < earThreshold);
                    while (history.size() > windowSize) {
                        history.poll();
                    }
                }
                long closedFrames = history.stream().filter(b -> b).count();
                faceFatigueIndex = history.isEmpty() ? 0.0 : (double) closedFrames / history.size() * 100.0;
                double yellowThreshold = AppConfig.getInstance().getFatigueYellow();
                double redThreshold = AppConfig.getInstance().getFatigueRed();
                faceState = FatigueState.fromIndex(faceFatigueIndex, yellowThreshold, redThreshold);
            }
            faceFatigueIndices.put(faceId, faceFatigueIndex);

            FaceCardHolder holder = faceCardHolders.get(faceId);
            if (holder == null) {
                holder = defaultCardFactory.createCard(faceId, displayNum);
                faceCardHolders.put(faceId, holder);
                faceListPane.getChildren().add(holder.card);
            }

            // 优先从 FaceLandmarks 对象直接读取身份（已由 DetectionPipeline 异步绑定）
            // 回退到 faceIdentities 映射（向后兼容，key 现在是 faceId）
            Person person = face.getIdentifiedPerson();
            if (person == null && faceIdentities != null) {
                person = faceIdentities.get(faceId);
            }
            
            // 身份缓存策略：
            // - 识别到人员 → 更新缓存，显示识别结果
            // - 识别返回 null（新面孔未建档）→ 清除旧缓存，显示"人脸 #N"
            // - 识别未运行（faceIdentities 为空）→ 保留手动注册的缓存
            if (person != null) {
                // 识别到了人员，更新缓存
                facePersonMap.put(faceId, person);
            } else if (faceIdentities != null && !faceIdentities.isEmpty()) {
                // 识别已运行但未识别到此人脸 → 清除旧缓存，避免身份粘滞
                facePersonMap.remove(faceId);
            } else {
                // 识别未运行（首帧或识别服务未启用）→ 保留手动注册的缓存
                person = facePersonMap.get(faceId);
            }
            holder.nameLabel.setText(person != null ? person.getName() : "人脸 #" + displayNum);
            holder.stateLabel.setText(faceState.getLabel());
            holder.progressBar.setProgress(faceFatigueIndex / 100.0);
            holder.progressLabel.setText(String.format("%.1f%%", faceFatigueIndex));
            holder.earLabel.setText(String.format("EAR: %.3f", displayEar));

            // 更新 embedding 就绪状态
            boolean hasEmbedding = face.getFaceEmbedding() != null;
            if (person != null) {
                holder.embeddingStatusLabel.setText("已建档");
                holder.embeddingStatusLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #4CAF50;");
            } else if (hasEmbedding) {
                holder.embeddingStatusLabel.setText("特征就绪 · 右键可建档");
                holder.embeddingStatusLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #4CAF50;");
            } else {
                holder.embeddingStatusLabel.setText("特征提取中…");
                holder.embeddingStatusLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #999;");
            }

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
        facePersonMap.clear();
        faceIdToDisplayNum.clear();
        nextDisplayNum = 1;
        currentFaces = null;
        if (faceListPane != null) {
            faceListPane.getChildren().clear();
        }
    }

    /**
     * 获取指定人脸的疲劳指数。
     *
     * @param faceId 人脸的跨帧稳定标识
     */
    public double getFaceFatigueIndex(int faceId) {
        return faceFatigueIndices.getOrDefault(faceId, 0.0);
    }

    // ========== 卡片创建 ==========

    private FaceCardHolder createDefaultFaceCard(int faceId, int displayNum) {
        VBox card = new VBox(8);
        card.getStyleClass().addAll("face-card", "face-card-normal");

        // 右键上下文菜单：便捷人脸管理
        ContextMenu contextMenu = new ContextMenu();
        MenuItem createItem = new MenuItem("新建档案");
        MenuItem deleteItem = new MenuItem("删除");

        createItem.setOnAction(e -> handleCreateProfile(faceId));
        deleteItem.setOnAction(e -> handleDeleteFace(faceId));

        contextMenu.getItems().addAll(createItem, new SeparatorMenuItem(), deleteItem);
        card.setOnContextMenuRequested(event -> {
            Person person = facePersonMap.get(faceId);
            boolean identified = (person != null);
            // 检查该人脸的 embedding 是否已就绪（异步识别完成后才有）
            boolean embeddingReady = false;
            if (currentFaces != null) {
                for (FaceLandmarks f : currentFaces) {
                    if (f.getFaceId() == faceId) {
                        embeddingReady = f.getFaceEmbedding() != null;
                        break;
                    }
                }
            }
            logger.info("[右键菜单] faceId={}, displayNum={}, identified={}, embeddingReady={}, faceRecognitionService={}",
                    faceId, displayNum, identified, embeddingReady,
                    faceRecognitionService != null ? "OK" : "null");
            // 禁用条件：已建档 / 识别服务不可用 / embedding未就绪
            createItem.setDisable(identified || faceRecognitionService == null || !embeddingReady);
            deleteItem.setDisable(!identified || faceDataRepository == null);
            if (identified) {
                createItem.setText("已建档: " + person.getName());
            } else if (!embeddingReady) {
                createItem.setText("新建档案（特征提取中…）");
            } else {
                createItem.setText("新建档案");
            }
            contextMenu.show(card, event.getScreenX(), event.getScreenY());
            event.consume();
        });

        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);

        Label nameLabel = new Label("人脸 #" + displayNum);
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
        VBox.setMargin(earLabel, new Insets(0, 8, 0, 8));

        Label embeddingStatusLabel = new Label("特征提取中…");
        embeddingStatusLabel.getStyleClass().add("embedding-status");
        embeddingStatusLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #999;");
        VBox.setMargin(embeddingStatusLabel, new Insets(0, 8, 8, 8));

        card.getChildren().addAll(header, progressBox, earLabel, embeddingStatusLabel);
        return new FaceCardHolder(card, nameLabel, stateLabel, progressBar, progressLabel, earLabel, embeddingStatusLabel);
    }

    /**
     * 右键菜单 — 新建档案并注册人脸。
     *
     * <p>
     * 流程：获取缓存的 embedding → 弹出姓名/工号输入框 → 创建 Person →
     * 注册 embedding → 刷新缓存。
     * </p>
     *
     * @param faceId 人脸的跨帧稳定标识
     */
    private void handleCreateProfile(int faceId) {
        // 1. 获取该人脸的最新 embedding
        // 优先从 FaceLandmarks 对象直接读取（已由 DetectionPipeline 通过空间匹配绑定，不受索引错位影响）
        float[] embedding = null;
        int displayNum = faceIdToDisplayNum.getOrDefault(faceId, faceId);
        logger.info("[注册诊断] faceId={}, displayNum={}, currentFaces={}",
                faceId, displayNum, currentFaces != null ? currentFaces.size() : "null");
        if (currentFaces != null) {
            for (FaceLandmarks f : currentFaces) {
                if (f.getFaceId() == faceId) {
                    embedding = f.getFaceEmbedding();
                    logger.info("[注册诊断] FaceLandmarks.getFaceEmbedding() = {}", embedding != null ? "有(" + embedding.length + "维)" : "null");
                    break;
                }
            }
        }
        // 回退到 faceId 式 embeddingProvider（向后兼容）
        if (embedding == null && embeddingProvider != null) {
            embedding = embeddingProvider.apply(faceId);
            logger.info("[注册诊断] embeddingProvider回退 = {}", embedding != null ? "有(" + embedding.length + "维)" : "null");
        }
        if (embedding == null) {
            logger.warn("[注册诊断] embedding为null，无法注册");
            new Alert(Alert.AlertType.WARNING, "暂无人脸特征数据，请等待识别完成后再试。").showAndWait();
            return;
        }
        final float[] embeddingToRegister = embedding;

        // 2. 弹出输入对话框
        Dialog<String[]> dialog = new Dialog<>();
        dialog.setTitle("新建人员档案");
        dialog.setHeaderText("为人脸 #" + displayNum + " 创建档案");

        ButtonType okBtn = new ButtonType("确定", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(okBtn, cancelBtn);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        TextField nameField = new TextField();
        nameField.setPromptText("必填");
        nameField.setPrefWidth(200);
        TextField eidField = new TextField();
        eidField.setPromptText("可选");
        eidField.setPrefWidth(200);

        grid.add(new Label("姓名:"), 0, 0);
        grid.add(nameField, 1, 0);
        grid.add(new Label("工号:"), 0, 1);
        grid.add(eidField, 1, 1);

        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(btn -> {
            if (btn == okBtn) {
                String name = nameField.getText().trim();
                if (name.isEmpty()) return null;
                return new String[]{name, eidField.getText().trim()};
            }
            return null;
        });

        dialog.showAndWait().ifPresent(result -> {
            try {
                String name = result[0];
                String eid = result[1];

                // 3. 查重校验
                // 3a. 工号查重：工号必须唯一
                if (!eid.isEmpty()) {
                    Person existingEid = faceDataRepository.findPersonByEmployeeId(eid);
                    if (existingEid != null) {
                        new Alert(Alert.AlertType.WARNING,
                                String.format("工号「%s」已存在，对应人员: %s (ID=%d)。\n请使用不同工号或留空。",
                                        eid, existingEid.getName(), existingEid.getId())).showAndWait();
                        return;
                    }
                }

                // 3b. 姓名查重：提示确认（允许同名不同人）
                List<Person> sameNameList = faceDataRepository.findPersonsByName(name);
                if (!sameNameList.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    sb.append(String.format("已存在 %d 个同名人员:\n", sameNameList.size()));
                    for (Person p : sameNameList) {
                        sb.append(String.format("  · %s (ID=%d, 工号=%s)\n",
                                p.getName(), p.getId(),
                                p.getEmployeeId() != null ? p.getEmployeeId() : "无"));
                    }
                    sb.append("\n是否仍要新建档案？");

                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, sb.toString(),
                            ButtonType.YES, ButtonType.NO);
                    confirm.setHeaderText("姓名重复");
                    confirm.showAndWait().ifPresent(btn -> {
                        if (btn != ButtonType.YES) {
                            return;
                        }
                        // 用户确认继续，执行注册
                        doRegister(name, eid, embeddingToRegister, faceId);
                    });
                    return;
                }

                // 无重复，直接注册
                doRegister(name, eid, embeddingToRegister, faceId);
            } catch (Exception ex) {
                logger.error("注册人脸失败", ex);
                new Alert(Alert.AlertType.ERROR, "注册失败: " + ex.getMessage()).showAndWait();
            }
        });
    }

    /**
     * 执行注册：创建 Person 记录 + 注册 embedding。
     *
     * <p>由 {@link #handleCreateProfile(int)} 在查重通过后调用。</p>
     */
    private void doRegister(String name, String eid, float[] embedding, int faceId) {
        try {
            Person person = new Person(name, eid.isEmpty() ? null : eid, null);
            long personId = faceDataRepository.insertPerson(person);
            if (personId <= 0) {
                new Alert(Alert.AlertType.ERROR, "新建档案失败，请重试。").showAndWait();
                return;
            }

            boolean registered = faceRecognitionService.registerFace(personId, embedding);
            if (registered) {
                if (onProfileChanged != null) onProfileChanged.run();

                person.setId(personId);
                facePersonMap.put(faceId, person);

                logger.info("人脸注册成功: personId={}, name={}", personId, name);
                new Alert(Alert.AlertType.INFORMATION,
                        String.format("已成功创建「%s」的档案并注册人脸。", name)).showAndWait();
            } else {
                try {
                    faceDataRepository.deletePerson(personId);
                    logger.warn("embedding 注册失败，已回滚 Person 记录: personId={}", personId);
                } catch (Exception rollbackEx) {
                    logger.error("回滚 Person 记录失败: personId={}", personId, rollbackEx);
                }
                new Alert(Alert.AlertType.ERROR, "人脸特征注册失败，档案已自动撤销。").showAndWait();
            }
        } catch (Exception ex) {
            logger.error("注册人脸失败", ex);
            new Alert(Alert.AlertType.ERROR, "注册失败: " + ex.getMessage()).showAndWait();
        }
    }

    /**
     * 右键菜单 — 删除人员档案。
     *
     * <p>
     * 确认后删除该人员的人脸特征和数据库记录。
     * </p>
     *
     * @param faceId 人脸的跨帧稳定标识
     */
    private void handleDeleteFace(int faceId) {
        Person person = facePersonMap.get(faceId);
        if (person == null || faceDataRepository == null) {
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                String.format("确定要删除「%s」的档案及人脸数据吗？\n此操作不可撤销。", person.getName()),
                ButtonType.YES, ButtonType.NO);
        confirm.setTitle("删除确认");
        confirm.setHeaderText(null);
        confirm.showAndWait().ifPresent(result -> {
            if (result == ButtonType.YES) {
                try {
                    // 先删除人脸特征（removeFace 内部已更新 embeddingCache）
                    if (faceRecognitionService != null) {
                        faceRecognitionService.removeFace(person.getId());
                    }
                    // 再删除人员记录
                    faceDataRepository.deletePerson(person.getId());
                    facePersonMap.remove(faceId);
                    if (onProfileChanged != null) onProfileChanged.run();
                    logger.info("已删除人员档案: personId={}, name={}", person.getId(), person.getName());
                } catch (Exception ex) {
                    logger.error("删除档案失败", ex);
                    new Alert(Alert.AlertType.ERROR, "删除失败: " + ex.getMessage()).showAndWait();
                }
            }
        });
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
        final Label embeddingStatusLabel;

        FaceCardHolder(VBox card, Label nameLabel, Label stateLabel, ProgressBar progressBar, Label progressLabel,
                Label earLabel, Label embeddingStatusLabel) {
            this.card = card;
            this.nameLabel = nameLabel;
            this.stateLabel = stateLabel;
            this.progressBar = progressBar;
            this.progressLabel = progressLabel;
            this.earLabel = earLabel;
            this.embeddingStatusLabel = embeddingStatusLabel;
        }
    }
}
