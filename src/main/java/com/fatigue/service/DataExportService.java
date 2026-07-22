package com.fatigue.service;

import com.fatigue.db.entity.Session;
import com.fatigue.service.audit.AuditEvent;
import com.fatigue.service.audit.AuditLogger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 数据导出服务 — 将会话数据导出为 CSV（脱敏）
 *
 * <p>
 * 导出字段：会话ID、开始时间、结束时间、时长、最大疲劳指数、平均疲劳指数、 眨眼次数、最终状态、各状态时长。
 * </p>
 * <p>
 * 不导出敏感个人信息（姓名、工号等）。
 * </p>
 */
public class DataExportService {

    private static final Logger logger = LoggerFactory.getLogger(DataExportService.class);

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 将会话列表导出为 CSV 文件（脱敏）。
     *
     * @param file
     *            目标文件
     * @param sessions
     *            会话列表
     */
    public static void exportSessionsCsv(File file, List<Session> sessions) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(file))) {
            // CSV 头
            pw.println("会话ID,开始时间,结束时间,时长(秒),最大疲劳指数,平均疲劳指数,眨眼次数,最终状态,正常时长(秒),轻度时长(秒),重度时长(秒)");

            for (Session s : sessions) {
                pw.println(String.join(",", String.valueOf(s.getId()),
                        s.getStartTime() != null ? s.getStartTime().format(TIME_FMT) : "",
                        s.getEndTime() != null ? s.getEndTime().format(TIME_FMT) : "",
                        String.valueOf(s.getDurationSeconds() != null ? s.getDurationSeconds() : 0),
                        String.valueOf(s.getMaxFatigueIndex() != null ? s.getMaxFatigueIndex() : 0),
                        String.valueOf(s.getAvgFatigueIndex() != null ? s.getAvgFatigueIndex() : 0),
                        String.valueOf(s.getTotalBlinkCount() != null ? s.getTotalBlinkCount() : 0),
                        s.getFinalState() != null ? s.getFinalState() : "NORMAL",
                        String.valueOf(s.getNormalDurationSeconds() != null ? s.getNormalDurationSeconds() : 0),
                        String.valueOf(s.getYellowDurationSeconds() != null ? s.getYellowDurationSeconds() : 0),
                        String.valueOf(s.getRedDurationSeconds() != null ? s.getRedDurationSeconds() : 0)));
            }
            logger.info("已导出 {} 条记录到 {}", sessions.size(), file.getAbsolutePath());
            AuditLogger.getInstance().log(AuditEvent.DATA_EXPORT, "count=" + sessions.size() + ", path=" + file.getAbsolutePath());
        } catch (Exception e) {
            logger.error("导出失败", e);
        }
    }
}
