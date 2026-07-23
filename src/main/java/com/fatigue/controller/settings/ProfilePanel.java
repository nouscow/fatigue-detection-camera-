package com.fatigue.controller.settings;

import com.fatigue.controller.SessionDetailDialog;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.db.entity.Session;
import com.fatigue.service.DataExportService;
import com.fatigue.service.PersonRegistry;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import com.fatigue.util.FileResolver;

import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 「个人档案」设置面板 — 人员管理 + 历史会话。
 */
public class ProfilePanel implements SettingsPanel {

    private static final Logger logger = LoggerFactory.getLogger(ProfilePanel.class);

    private final SettingsContext ctx;
    private final VBox root;
    private final FaceDataRepository repo;
    private final AtomicReference<Person> selectedPerson = new AtomicReference<>();

    private ListView<Person> personListView;
    private ListView<Session> sessionListView;
    private Label profileStats;
    private Label sessionHintLabel;
    private Tab sessionsTab;
    private TabPane tabPane;
    private TextField searchField;

    public ProfilePanel(SettingsContext ctx) {
        this.ctx = ctx;
        // 使用 SettingsContext 中的 dbManager（如果可用），否则使用 null（降级模式）
        com.fatigue.db.DatabaseManager dbManager = ctx.dbManager();
        this.repo = new FaceDataRepository(dbManager);
        root = new VBox(0);
        buildUI();
    }

    private void buildUI() {
        root.setPadding(new Insets(0));

        // 顶部标题栏
        Label profileTitle = new Label("个人档案与历史记录");
        profileTitle.getStyleClass().add("settings-section");
        profileTitle.setPadding(new Insets(12, 16, 8, 16));

        // 工具栏
        searchField = new TextField();
        searchField.setPromptText("搜索姓名/工号...");
        searchField.setPrefWidth(160);
        searchField.getStyleClass().addAll("settings-hint", "profile-search-field");
        Button addPersonBtn = new Button("+ 新增人员");
        addPersonBtn.getStyleClass().add("btn-settings");
        Button exportCsvBtn = new Button("导出CSV");
        exportCsvBtn.getStyleClass().add("btn-settings");
        HBox toolBar = new HBox(8, addPersonBtn, searchField, new Pane(), exportCsvBtn);
        HBox.setHgrow(toolBar.getChildren().get(2), Priority.ALWAYS);
        toolBar.setAlignment(Pos.CENTER_LEFT);
        toolBar.setPadding(new Insets(0, 16, 8, 16));

        // TabPane
        tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabPane.setPrefHeight(380);
        tabPane.getStyleClass().add("profile-tab-pane");

        // Tab 1: 人员管理
        VBox personsTabContent = new VBox(6);
        personsTabContent.setPadding(new Insets(8));

        personListView = new ListView<>();
        personListView.setPrefHeight(300);
        personListView.getStyleClass().add("profile-list-view");
        personListView.setCellFactory(lv -> new ListCell<>() {

            @Override
            protected void updateItem(Person item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String name = item.getName() != null ? item.getName() : "";
                    String dept = item.getDepartment() != null ? item.getDepartment() : "";
                    String eid = item.getEmployeeId() != null ? item.getEmployeeId() : "";
                    boolean hasFace = item.getEmbedding() != null && item.getEmbedding().length > 0;
                    String faceIcon = hasFace ? "\u2705" : "\u274C";
                    Label nameLabel = new Label(faceIcon + " " + name);
                    nameLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #4A4A6A;");
                    Label detailLabel = new Label(eid + (dept.isEmpty() ? "" : " · " + dept));
                    detailLabel.setStyle("-fx-text-fill: #8A8AA0; -fx-font-size: 11px;");
                    VBox cell = new VBox(2, nameLabel, detailLabel);
                    setGraphic(cell);
                    setText(null);
                }
            }
        });

        HBox personBtnBox = new HBox(6);
        personBtnBox.setPadding(new Insets(6, 0, 0, 0));
        Button editPersonBtn = new Button("编辑");
        editPersonBtn.getStyleClass().add("btn-settings");
        Button deletePersonBtn = new Button("删除");
        deletePersonBtn.getStyleClass().add("btn-settings");
        Button registerFaceBtn = new Button("注册人脸");
        registerFaceBtn.getStyleClass().add("btn-settings");
        PersonRegistry personRegistry = ctx.personRegistry();
        registerFaceBtn.setDisable(personRegistry == null);
        if (personRegistry == null) {
            registerFaceBtn.setTooltip(new Tooltip("人脸识别服务未启用"));
        }
        Button deleteFaceBtn = new Button("删除人脸");
        deleteFaceBtn.getStyleClass().add("btn-settings");
        deleteFaceBtn.setDisable(personRegistry == null);
        personBtnBox.getChildren().addAll(editPersonBtn, deletePersonBtn, new Pane(), registerFaceBtn, deleteFaceBtn);
        HBox.setHgrow(personBtnBox.getChildren().get(2), Priority.ALWAYS);

        personsTabContent.getChildren().addAll(personListView, personBtnBox);
        Tab personsTab = new Tab("人员管理", personsTabContent);

        // Tab 2: 历史会话
        VBox sessionsTabContent = new VBox(6);
        sessionsTabContent.setPadding(new Insets(8));

        sessionHintLabel = new Label("请先在「人员管理」中选择人员");
        sessionHintLabel.getStyleClass().add("profile-hint-label");
        sessionHintLabel.setPadding(new Insets(8));

        sessionListView = new ListView<>();
        sessionListView.setPrefHeight(300);
        sessionListView.getStyleClass().add("profile-list-view");
        sessionListView.setCellFactory(lv -> new ListCell<>() {

            @Override
            protected void updateItem(Session item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String time = item.getStartTime() != null
                            ? item.getStartTime().toString().replace("T", " ").substring(0, 16)
                            : "--";
                    long dur = item.getDurationSeconds() != null ? item.getDurationSeconds() : 0;
                    String state = item.getFinalState() != null ? item.getFinalState() : "NORMAL";
                    String stateText = switch (state) {
                        case "RED" -> "重度疲劳";
                        case "YELLOW" -> "轻度疲劳";
                        default -> "正常";
                    };
                    String stateColor = switch (state) {
                        case "RED" -> "#FF8B94";
                        case "YELLOW" -> "#FFD3B6";
                        default -> "#A8E6CF";
                    };
                    Label timeLabel = new Label(time);
                    timeLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #4A4A6A;");
                    Label infoLabel = new Label(String.format("时长: %d分%d秒  状态: %s", dur / 60, dur % 60, stateText));
                    infoLabel.setStyle("-fx-text-fill: #8A8AA0; -fx-font-size: 11px;");
                    Label stateIndicator = new Label("●");
                    stateIndicator.setStyle("-fx-text-fill: " + stateColor + "; -fx-font-size: 14;");
                    HBox topRow = new HBox(6, stateIndicator, timeLabel);
                    topRow.setAlignment(Pos.CENTER_LEFT);
                    VBox cell = new VBox(2, topRow, infoLabel);
                    setGraphic(cell);
                    setText(null);
                }
            }
        });

        HBox sessionBtnBox = new HBox(6);
        sessionBtnBox.setPadding(new Insets(6, 0, 0, 0));
        Button viewDetailBtn = new Button("查看详情");
        viewDetailBtn.getStyleClass().add("btn-settings");
        Button deleteSessionBtn = new Button("删除");
        deleteSessionBtn.getStyleClass().add("btn-settings");
        sessionBtnBox.getChildren().addAll(viewDetailBtn, deleteSessionBtn);

        sessionsTabContent.getChildren().addAll(sessionHintLabel, sessionListView, sessionBtnBox);
        sessionsTab = new Tab("历史会话", sessionsTabContent);

        tabPane.getTabs().addAll(personsTab, sessionsTab);

        // 底部统计
        profileStats = new Label("共 0 人 | 0 次会话 | 总监测 0 小时");
        profileStats.getStyleClass().add("profile-stats-label");

        root.getChildren().addAll(profileTitle, toolBar, tabPane, profileStats);

        // 数据库已由 MainController 初始化，无需再次调用 init()

        // 绑定事件
        Runnable refreshPersons = this::refreshPersonList;
        refreshPersons.run();

        personListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            selectedPerson.set(newVal);
            if (newVal != null) {
                try {
                    List<Session> sessions = repo.getSessionsByPerson(newVal.getId());
                    sessionListView.getItems().setAll(sessions);
                    long totalSeconds = sessions.stream()
                            .mapToLong(s -> s.getDurationSeconds() != null ? s.getDurationSeconds() : 0).sum();
                    profileStats.setText(String.format("共 %d 人 | %d 次会话 | 总监测 %.1f 小时",
                            personListView.getItems().size(), sessions.size(), totalSeconds / 3600.0));
                    sessionHintLabel.setVisible(false);
                    sessionHintLabel.setManaged(false);
                    tabPane.getSelectionModel().select(sessionsTab);
                } catch (Exception ex) {
                    sessionListView.getItems().clear();
                    profileStats.setText("加载会话失败: " + ex.getMessage());
                }
            } else {
                sessionListView.getItems().clear();
                sessionHintLabel.setVisible(true);
                sessionHintLabel.setManaged(true);
            }
        });

        searchField.textProperty().addListener((obs, oldVal, newVal) -> {
            String query = newVal == null ? "" : newVal.trim().toLowerCase();
            try {
                if (query.isEmpty()) {
                    personListView.getItems().setAll(repo.getAllPersons());
                } else {
                    personListView.getItems().setAll(repo.getAllPersons().stream()
                            .filter(p -> (p.getName() != null && p.getName().toLowerCase().contains(query))
                                    || (p.getEmployeeId() != null && p.getEmployeeId().toLowerCase().contains(query)))
                            .toList());
                }
            } catch (Exception ex) {
                logger.warn("搜索失败", ex);
            }
        });

        addPersonBtn.setOnAction(e -> showAddPersonDialog(refreshPersons));
        editPersonBtn.setOnAction(e -> showEditPersonDialog(refreshPersons));
        deletePersonBtn.setOnAction(e -> deletePerson(refreshPersons));
        registerFaceBtn.setOnAction(e -> registerFace(refreshPersons));
        deleteFaceBtn.setOnAction(e -> deleteFace(refreshPersons));
        viewDetailBtn.setOnAction(e -> viewSessionDetail());
        deleteSessionBtn.setOnAction(e -> deleteSession());
        exportCsvBtn.setOnAction(e -> exportCsv());
    }

    private void refreshPersonList() {
        try {
            List<Person> persons = repo.getAllPersons();
            personListView.getItems().setAll(persons);
            selectedPerson.set(null);
            sessionListView.getItems().clear();
            profileStats.setText(String.format("共 %d 人 | 0 次会话 | 总监测 0 小时", persons.size()));
        } catch (Exception ex) {
            logger.error("加载人员列表失败", ex);
            profileStats.setText("数据库连接失败: " + ex.getMessage());
        }
    }

    private void showAddPersonDialog(Runnable refresh) {
        Dialog<Person> personDialog = createPersonDialog("新增人员", null);
        personDialog.showAndWait().ifPresent(p -> {
            try {
                long id = repo.insertPerson(p);
                if (id > 0) {
                    refresh.run();
                } else {
                    new Alert(Alert.AlertType.ERROR, "新增人员失败，请重试。").showAndWait();
                }
            } catch (Exception ex) {
                new Alert(Alert.AlertType.ERROR, "数据库错误: " + ex.getMessage()).showAndWait();
            }
        });
    }

    private void showEditPersonDialog(Runnable refresh) {
        Person p = personListView.getSelectionModel().getSelectedItem();
        if (p == null)
            return;
        Dialog<Person> personDialog = createPersonDialog("编辑人员", p);
        personDialog.showAndWait().ifPresent(pp -> {
            try {
                repo.updatePerson(pp);
                refresh.run();
            } catch (Exception ex) {
                new Alert(Alert.AlertType.ERROR, "更新失败: " + ex.getMessage()).showAndWait();
            }
        });
    }

    private Dialog<Person> createPersonDialog(String title, Person existing) {
        Dialog<Person> personDialog = new Dialog<>();
        personDialog.setTitle(title);
        personDialog.setHeaderText(null);
        if (ctx.owner() != null)
            personDialog.initOwner(ctx.owner());
        personDialog.getDialogPane().getStyleClass().add("settings-dialog");
        personDialog.getDialogPane().getStylesheets()
                .add(ProfilePanel.class.getResource("/css/style.css").toExternalForm());
        String themeUrl = com.fatigue.config.ThemeManager.getInstance().getCurrentTheme().getStylesheetUrl();
        if (themeUrl != null) {
            personDialog.getDialogPane().getStylesheets().add(themeUrl);
        }
        ButtonType okBtn = new ButtonType("确定", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn2 = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        personDialog.getDialogPane().getButtonTypes().addAll(okBtn, cancelBtn2);

        GridPane g = SettingsUtils.createGrid();
        TextField nameF = new TextField();
        nameF.setPromptText("必填");
        nameF.setPrefWidth(180);
        TextField eidF = new TextField();
        eidF.setPromptText("如 EMP001");
        eidF.setPrefWidth(180);
        TextField deptF = new TextField();
        deptF.setPromptText("如 技术部");
        deptF.setPrefWidth(180);
        TextArea notesF = new TextArea();
        notesF.setPrefRowCount(2);
        notesF.setPrefWidth(180);

        if (existing != null) {
            nameF.setText(existing.getName() != null ? existing.getName() : "");
            eidF.setText(existing.getEmployeeId() != null ? existing.getEmployeeId() : "");
            deptF.setText(existing.getDepartment() != null ? existing.getDepartment() : "");
            notesF.setText(existing.getNotes() != null ? existing.getNotes() : "");
        }

        SettingsUtils.addRow(g, 0, "姓名", nameF, "必填");
        SettingsUtils.addRow(g, 1, "工号", eidF, "可选");
        SettingsUtils.addRow(g, 2, "部门", deptF, "可选");
        SettingsUtils.addRow(g, 3, "备注", notesF, "可选");
        g.getColumnConstraints().addAll(SettingsUtils.col(80), SettingsUtils.col(200), SettingsUtils.col(160));
        personDialog.getDialogPane().setContent(g);

        personDialog.setResultConverter(btn -> {
            if (btn == okBtn) {
                String name = nameF.getText().trim();
                if (name.isEmpty())
                    return null;
                if (existing != null) {
                    existing.setName(name);
                    existing.setEmployeeId(eidF.getText().trim());
                    existing.setDepartment(deptF.getText().trim());
                    existing.setNotes(notesF.getText().trim());
                    return existing;
                } else {
                    Person p = new Person(name, eidF.getText().trim(), deptF.getText().trim());
                    p.setNotes(notesF.getText().trim());
                    return p;
                }
            }
            return null;
        });
        return personDialog;
    }

    private void deletePerson(Runnable refresh) {
        Person p = personListView.getSelectionModel().getSelectedItem();
        if (p == null)
            return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "确定要删除人员「" + p.getName() + "」及其所有会话记录吗？\n此操作不可撤销。",
                ButtonType.YES, ButtonType.NO);
        confirm.initOwner(ctx.owner());
        confirm.showAndWait().ifPresent(result -> {
            if (result == ButtonType.YES) {
                try {
                    repo.deletePerson(p.getId());
                    refresh.run();
                } catch (Exception ex) {
                    new Alert(Alert.AlertType.ERROR, "删除失败: " + ex.getMessage()).showAndWait();
                }
            }
        });
    }

    private void registerFace(Runnable refresh) {
        Person p = personListView.getSelectionModel().getSelectedItem();
        if (p == null) {
            new Alert(Alert.AlertType.WARNING, "请先选择一名人员").showAndWait();
            return;
        }
        PersonRegistry personRegistry = ctx.personRegistry();
        if (personRegistry == null)
            return;

        FileChooser fc = new FileChooser();
        fc.setTitle("选择人脸照片");
        fc.getExtensionFilters().addAll(new FileChooser.ExtensionFilter("图片文件", "*.jpg", "*.jpeg", "*.png", "*.bmp"),
                new FileChooser.ExtensionFilter("所有文件", "*.*"));
        File imgFile = fc.showOpenDialog(ctx.owner());
        if (imgFile == null)
            return;

        try {
            /* 非 ASCII 路径（如中文目录）会导致 OpenCV imread 静默失败，
             * 需先将图片拷贝到临时目录再加载（与 FaceDetectorService 同理）。 */
            File loadFile = imgFile;
            if (!FileResolver.isAsciiPath(imgFile.getAbsolutePath())) {
                String name = imgFile.getName();
                String tempName = "face_reg_" + System.currentTimeMillis() + "_" + name;
                File tempFile = new File(System.getProperty("java.io.tmpdir"), tempName);
                java.nio.file.Files.copy(imgFile.toPath(), tempFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                loadFile = tempFile;
                logger.info("人脸照片路径含非 ASCII 字符，已拷贝到临时目录: {}", tempFile.getAbsolutePath());
            }

            org.bytedeco.opencv.opencv_core.Mat bgr = org.bytedeco.opencv.global.opencv_imgcodecs
                    .imread(loadFile.getAbsolutePath());

            // 加载完成后清理临时文件
            if (loadFile != imgFile) {
                loadFile.delete();
            }

            if (bgr == null || bgr.empty()) {
                new Alert(Alert.AlertType.ERROR, "无法读取图片文件").showAndWait();
                return;
            }
            int w = bgr.cols(), h = bgr.rows();
            int side = Math.min(w, h);
            int x = (w - side) / 2, y = (h - side) / 2;
            org.bytedeco.opencv.opencv_core.Mat cropped = new org.bytedeco.opencv.opencv_core.Mat(bgr,
                    new org.bytedeco.opencv.opencv_core.Rect(x, y, side, side));

            float[] embedding = personRegistry.getRecognitionService().extractEmbedding(cropped);
            bgr.release();
            cropped.release();

            if (embedding == null) {
                new Alert(Alert.AlertType.ERROR, "特征提取失败，请检查照片是否包含清晰人脸").showAndWait();
                return;
            }

            boolean ok = personRegistry.registerFace(p.getId(), embedding);
            if (ok) {
                new Alert(Alert.AlertType.INFORMATION, "人脸注册成功！\n人员: " + p.getName()).showAndWait();
                refresh.run();
            } else {
                new Alert(Alert.AlertType.ERROR, "人脸注册失败").showAndWait();
            }
        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR, "注册失败: " + ex.getMessage()).showAndWait();
        }
    }

    private void deleteFace(Runnable refresh) {
        Person p = personListView.getSelectionModel().getSelectedItem();
        if (p == null)
            return;
        PersonRegistry personRegistry = ctx.personRegistry();
        if (personRegistry == null)
            return;

        if (p.getEmbedding() == null || p.getEmbedding().length == 0) {
            new Alert(Alert.AlertType.INFORMATION, "该人员尚未注册人脸").showAndWait();
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "确定要删除「" + p.getName() + "」的人脸数据吗？\n删除后将无法自动识别此人。",
                ButtonType.YES, ButtonType.NO);
        confirm.initOwner(ctx.owner());
        confirm.showAndWait().ifPresent(result -> {
            if (result == ButtonType.YES) {
                try {
                    personRegistry.getRecognitionService().removeFace(p.getId());
                    refresh.run();
                } catch (Exception ex) {
                    new Alert(Alert.AlertType.ERROR, "删除失败: " + ex.getMessage()).showAndWait();
                }
            }
        });
    }

    private void viewSessionDetail() {
        Session s = sessionListView.getSelectionModel().getSelectedItem();
        if (s == null)
            return;
        Person p = selectedPerson.get();
        Stage detailOwner = (ctx.owner() instanceof Stage) ? (Stage) ctx.owner() : null;
        SessionDetailDialog.show(detailOwner, s, p, repo);
    }

    private void deleteSession() {
        Session s = sessionListView.getSelectionModel().getSelectedItem();
        if (s == null)
            return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "确定要删除此会话记录吗？\n此操作不可撤销。", ButtonType.YES,
                ButtonType.NO);
        confirm.initOwner(ctx.owner());
        confirm.showAndWait().ifPresent(result -> {
            if (result == ButtonType.YES) {
                try {
                    repo.deleteSession(s.getId());
                    if (selectedPerson.get() != null) {
                        sessionListView.getItems().setAll(repo.getSessionsByPerson(selectedPerson.get().getId()));
                    }
                } catch (Exception ex) {
                    new Alert(Alert.AlertType.ERROR, "删除失败: " + ex.getMessage()).showAndWait();
                }
            }
        });
    }

    private void exportCsv() {
        Person p = selectedPerson.get();
        if (p == null) {
            new Alert(Alert.AlertType.WARNING, "请先选择要导出的人员").showAndWait();
            return;
        }
        List<Session> sessions = repo.getSessionsByPerson(p.getId());
        if (sessions.isEmpty()) {
            new Alert(Alert.AlertType.INFORMATION, "该人员暂无会话记录可导出。").showAndWait();
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("导出CSV（脱敏）");
        fc.setInitialFileName("fatigue_export_" + System.currentTimeMillis() + ".csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV文件", "*.csv"));
        File file = fc.showSaveDialog(ctx.owner());
        if (file != null) {
            DataExportService.exportSessionsCsv(file, sessions);
            new Alert(Alert.AlertType.INFORMATION, "已导出 " + sessions.size() + " 条记录到:\n" + file.getAbsolutePath())
                    .showAndWait();
        }
    }

    @Override
    public String getCategoryName() {
        return "个人档案";
    }

    @Override
    public Node getNode() {
        return root;
    }

    @Override
    public void loadFromConfig() {
        // 个人档案面板不依赖 AppConfig，数据在构造时已从数据库加载
    }

    @Override
    public PanelSaveResult saveToConfig() {
        // 个人档案面板的修改直接写入数据库，无需通过 AppConfig
        return PanelSaveResult.NONE;
    }
}
