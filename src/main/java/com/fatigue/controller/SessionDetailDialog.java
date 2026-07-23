package com.fatigue.controller;

import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.db.entity.Record;
import com.fatigue.db.entity.Session;
import javafx.geometry.Insets;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 会话详情弹窗 — 展示单次监测会话的详细数据和疲劳指数曲线
 */
public class SessionDetailDialog {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /**
     * 显示会话详情对话框。
     */
    public static void show(javafx.stage.Stage owner, Session session, Person person, FaceDataRepository repo) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("会话详情");
        dialog.setHeaderText(null);
        if (owner != null)
            dialog.initOwner(owner);
        dialog.getDialogPane().getStyleClass().add("settings-dialog");
        dialog.getDialogPane().getStylesheets()
                .add(SessionDetailDialog.class.getResource("/css/style.css").toExternalForm());
        String themeUrl = com.fatigue.config.ThemeManager.getInstance().getCurrentTheme().getStylesheetUrl();
        if (themeUrl != null) {
            dialog.getDialogPane().getStylesheets().add(themeUrl);
        }

        ButtonType closeBtn = new ButtonType("关闭", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(closeBtn);

        VBox content = new VBox(12);
        content.setPadding(new Insets(16));
        content.setMinWidth(560);

        // 人员信息
        if (person != null) {
            Label personInfo = new Label(
                    String.format("人员: %s  |  工号: %s  |  部门: %s", person.getName() != null ? person.getName() : "--",
                            person.getEmployeeId() != null ? person.getEmployeeId() : "--",
                            person.getDepartment() != null ? person.getDepartment() : "--"));
            personInfo.setStyle("-fx-font-size: 13; -fx-text-fill: #555;");
            content.getChildren().add(personInfo);
        }

        // 会话基本信息
        String startStr = session.getStartTime() != null ? session.getStartTime().format(TIME_FMT) : "--";
        String endStr = session.getEndTime() != null ? session.getEndTime().format(TIME_FMT) : "--";
        long dur = session.getDurationSeconds() != null ? session.getDurationSeconds() : 0;
        Label sessionInfo = new Label(
                String.format("会话: %s ~ %s  |  时长: %d分%d秒", startStr, endStr, dur / 60, dur % 60));
        sessionInfo.setStyle("-fx-font-size: 12; -fx-text-fill: #666;");
        content.getChildren().add(sessionInfo);

        // 疲劳指数曲线图
        Canvas chart = new Canvas(520, 200);
        content.getChildren().add(chart);

        // 统计概览
        double maxIdx = session.getMaxFatigueIndex() != null ? session.getMaxFatigueIndex() : 0;
        double avgIdx = session.getAvgFatigueIndex() != null ? session.getAvgFatigueIndex() : 0;
        int blinks = session.getTotalBlinkCount() != null ? session.getTotalBlinkCount() : 0;
        String finalState = session.getFinalState() != null ? session.getFinalState() : "NORMAL";
        long redDur = session.getRedDurationSeconds() != null ? session.getRedDurationSeconds() : 0;
        long yellowDur = session.getYellowDurationSeconds() != null ? session.getYellowDurationSeconds() : 0;
        long normalDur = session.getNormalDurationSeconds() != null ? session.getNormalDurationSeconds() : 0;

        VBox statsBox = new VBox(4);
        statsBox.setPadding(new Insets(8, 0, 0, 0));
        statsBox.getChildren().addAll(createStatLabel("最大疲劳指数", String.format("%.1f", maxIdx)),
                createStatLabel("平均疲劳指数", String.format("%.1f", avgIdx)),
                createStatLabel("眨眼次数", String.valueOf(blinks)),
                createStatLabel("正常状态",
                        String.format("%d分%d秒 (%.0f%%)", normalDur / 60, normalDur % 60,
                                dur > 0 ? normalDur * 100.0 / dur : 0)),
                createStatLabel("轻度疲劳",
                        String.format("%d分%d秒 (%.0f%%)", yellowDur / 60, yellowDur % 60,
                                dur > 0 ? yellowDur * 100.0 / dur : 0)),
                createStatLabel("重度疲劳", String.format("%d分%d秒 (%.0f%%)", redDur / 60, redDur % 60,
                        dur > 0 ? redDur * 100.0 / dur : 0)));
        content.getChildren().add(statsBox);

        dialog.getDialogPane().setContent(content);

        // 异步加载记录并绘制曲线
        dialog.setOnShown(e -> {
            Thread loadThread = new Thread(() -> {
                try {
                    List<Record> records = repo.getRecordsBySession(session.getId());
                    javafx.application.Platform.runLater(() -> {
                        try {
                            drawFatigueChart(chart, records, session);
                        } catch (Exception uiEx) {
                            drawChartError(chart, "图表绘制失败: " + uiEx.getMessage());
                        }
                    });
                } catch (Exception dbEx) {
                    javafx.application.Platform.runLater(() ->
                            drawChartError(chart, "加载记录失败: " + dbEx.getMessage()));
                }
            }, "session-detail-loader");
            loadThread.setDaemon(true);
            loadThread.start();
        });

        dialog.showAndWait();
    }

    private static Label createStatLabel(String name, String value) {
        Label label = new Label(name + ":  " + value);
        label.setStyle("-fx-font-size: 12; -fx-text-fill: #444;");
        return label;
    }

    /**
     * 在 Canvas 上绘制疲劳指数曲线
     */
    private static void drawFatigueChart(Canvas canvas, List<Record> records, Session session) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        double padLeft = 45, padRight = 15, padTop = 15, padBottom = 30;
        double plotW = w - padLeft - padRight;
        double plotH = h - padTop - padBottom;

        // 清空
        gc.clearRect(0, 0, w, h);
        gc.setFill(Color.WHITE);
        gc.fillRect(0, 0, w, h);

        if (records == null || records.isEmpty()) {
            gc.setFill(Color.GRAY);
            gc.fillText("暂无逐帧数据", w / 2 - 30, h / 2);
            return;
        }

        // Y轴 0~100
        double yellowTh = 40, redTh = 70;

        // 绘制阈值区域
        gc.setGlobalAlpha(0.15);
        gc.setFill(Color.web("#FFD3B6"));
        gc.fillRect(padLeft, padTop + plotH * (1 - redTh / 100), plotW, plotH * ((redTh - yellowTh) / 100));
        gc.setFill(Color.web("#FF8B94"));
        gc.fillRect(padLeft, padTop, plotW, plotH * (1 - redTh / 100));
        gc.setGlobalAlpha(1.0);

        // 绘制阈值线
        gc.setStroke(Color.web("#FFD3B6"));
        gc.setLineWidth(1);
        drawDashedLine(gc, padLeft, padTop + plotH * (1 - yellowTh / 100), padLeft + plotW,
                padTop + plotH * (1 - yellowTh / 100), 4);
        gc.setStroke(Color.web("#FF8B94"));
        drawDashedLine(gc, padLeft, padTop + plotH * (1 - redTh / 100), padLeft + plotW,
                padTop + plotH * (1 - redTh / 100), 4);

        // 绘制曲线
        int n = records.size();
        double stepX = plotW / Math.max(n - 1, 1);
        gc.setStroke(Color.web("#7C6DAF"));
        gc.setLineWidth(1.5);
        for (int i = 0; i < n - 1; i++) {
            double x1 = padLeft + i * stepX;
            double y1 = padTop + plotH * (1 - clamp(records.get(i).getFatigueIndex()) / 100);
            double x2 = padLeft + (i + 1) * stepX;
            double y2 = padTop + plotH * (1 - clamp(records.get(i + 1).getFatigueIndex()) / 100);
            gc.strokeLine(x1, y1, x2, y2);
        }

        // Y轴标签
        gc.setFill(Color.GRAY);
        gc.setFont(javafx.scene.text.Font.font(10));
        for (int v = 0; v <= 100; v += 20) {
            double y = padTop + plotH * (1 - v / 100.0);
            gc.fillText(String.valueOf(v), padLeft - 30, y + 4);
            gc.setStroke(Color.LIGHTGRAY);
            gc.strokeLine(padLeft, y, padLeft + plotW, y);
        }

        // X轴标签
        gc.setFill(Color.GRAY);
        LocalDateTime start = session.getStartTime();
        if (start != null && n > 1) {
            long totalSec = session.getDurationSeconds() != null ? session.getDurationSeconds() : 0;
            int labelCount = Math.min(6, n);
            for (int i = 0; i < labelCount; i++) {
                double ratio = i / (double) (labelCount - 1);
                double x = padLeft + plotW * ratio;
                long sec = (long) (totalSec * ratio);
                String label = String.format("%dm%ds", sec / 60, sec % 60);
                gc.fillText(label, x - 15, h - 5);
            }
        }

        // 图例
        gc.setFill(Color.web("#7C6DAF"));
        gc.fillText("— 疲劳指数", w - 100, padTop + 12);
        gc.setFill(Color.web("#FFD3B6"));
        gc.fillText("■ 轻度区间", w - 100, padTop + 26);
        gc.setFill(Color.web("#FF8B94"));
        gc.fillText("■ 重度区间", w - 100, padTop + 40);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(100, v));
    }

    /**
     * 在 Canvas 上显示错误信息
     */
    private static void drawChartError(Canvas canvas, String message) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        gc.clearRect(0, 0, w, h);
        gc.setFill(Color.WHITE);
        gc.fillRect(0, 0, w, h);
        gc.setFill(Color.web("#FF8B94"));
        gc.setFont(javafx.scene.text.Font.font(13));
        gc.fillText(message != null ? message : "未知错误", w / 2 - 60, h / 2);
    }

    /**
     * 绘制虚线（JavaFX GraphicsContext 不支持 setLineDash，手动分段绘制）
     */
    private static void drawDashedLine(GraphicsContext gc, double x1, double y1, double x2, double y2, double dashLen) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len == 0)
            return;
        int dashes = (int) (len / dashLen);
        for (int i = 0; i < dashes; i += 2) {
            double start = i * dashLen / len;
            double end = Math.min((i + 1) * dashLen / len, 1.0);
            gc.strokeLine(x1 + dx * start, y1 + dy * start, x1 + dx * end, y1 + dy * end);
        }
    }
}
