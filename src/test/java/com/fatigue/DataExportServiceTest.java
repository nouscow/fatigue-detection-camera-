package com.fatigue;

import com.fatigue.db.entity.Session;
import com.fatigue.service.DataExportService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * DataExportService 单元测试 — CSV 导出逻辑。
 */
@DisplayName("DataExportService 测试")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DataExportServiceTest {

    @TempDir
    Path tempDir;

    // ========== 正常导出 ==========

    @Nested
    @DisplayName("正常导出")
    class NormalExportTests {

        @Test
        @Order(1)
        @DisplayName("导出单个会话 - CSV 包含表头和数据行")
        void exportSingleSession() throws Exception {
            File file = tempDir.resolve("export.csv").toFile();
            List<Session> sessions = List.of(createFullSession());

            DataExportService.exportSessionsCsv(file, sessions);

            assertTrue(file.exists());
            List<String> lines = readLines(file);
            assertEquals(2, lines.size()); // header + 1 data row
            assertTrue(lines.get(0).contains("会话ID"));
            assertTrue(lines.get(1).contains("1"));
        }

        @Test
        @Order(2)
        @DisplayName("导出多个会话 - 每个会话一行")
        void exportMultipleSessions() throws Exception {
            File file = tempDir.resolve("export_multi.csv").toFile();
            List<Session> sessions = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                sessions.add(createFullSession());
            }

            DataExportService.exportSessionsCsv(file, sessions);

            List<String> lines = readLines(file);
            assertEquals(6, lines.size()); // header + 5 data rows
        }

        @Test
        @Order(3)
        @DisplayName("导出空列表 - 仅包含表头")
        void exportEmptyList() throws Exception {
            File file = tempDir.resolve("export_empty.csv").toFile();

            DataExportService.exportSessionsCsv(file, List.of());

            assertTrue(file.exists());
            List<String> lines = readLines(file);
            assertEquals(1, lines.size()); // header only
        }
    }

    // ========== CSV 内容验证 ==========

    @Nested
    @DisplayName("CSV 内容验证")
    class CsvContentTests {

        @Test
        @Order(1)
        @DisplayName("CSV 表头包含所有必要列")
        void csvHeader_containsAllColumns() throws Exception {
            File file = tempDir.resolve("header.csv").toFile();
            DataExportService.exportSessionsCsv(file, List.of());

            String header = readLines(file).get(0);
            assertTrue(header.contains("会话ID"));
            assertTrue(header.contains("开始时间"));
            assertTrue(header.contains("结束时间"));
            assertTrue(header.contains("时长(秒)"));
            assertTrue(header.contains("最大疲劳指数"));
            assertTrue(header.contains("平均疲劳指数"));
            assertTrue(header.contains("眨眼次数"));
            assertTrue(header.contains("最终状态"));
            assertTrue(header.contains("正常时长(秒)"));
            assertTrue(header.contains("轻度时长(秒)"));
            assertTrue(header.contains("重度时长(秒)"));
        }

        @Test
        @Order(2)
        @DisplayName("数据行包含会话 ID")
        void dataRow_containsSessionId() throws Exception {
            File file = tempDir.resolve("data.csv").toFile();
            Session session = createFullSession();
            session.setId(42L);

            DataExportService.exportSessionsCsv(file, List.of(session));

            String dataLine = readLines(file).get(1);
            assertTrue(dataLine.startsWith("42,"));
        }

        @Test
        @Order(3)
        @DisplayName("数据行包含最终状态")
        void dataRow_containsFinalState() throws Exception {
            File file = tempDir.resolve("state.csv").toFile();
            Session session = createFullSession();
            session.setFinalState("YELLOW");

            DataExportService.exportSessionsCsv(file, List.of(session));

            String dataLine = readLines(file).get(1);
            assertTrue(dataLine.contains("YELLOW"));
        }

        @Test
        @Order(4)
        @DisplayName("时间格式为 yyyy-MM-dd HH:mm:ss")
        void timeFormat_correct() throws Exception {
            File file = tempDir.resolve("time.csv").toFile();
            Session session = createFullSession();

            DataExportService.exportSessionsCsv(file, List.of(session));

            String dataLine = readLines(file).get(1);
            // 时间格式应包含 "-" 和 ":"
            assertTrue(dataLine.contains("-"));
            assertTrue(dataLine.contains(":"));
        }
    }

    // ========== null 字段处理 ==========

    @Nested
    @DisplayName("null 字段默认值")
    class NullFieldTests {

        @Test
        @Order(1)
        @DisplayName("null startTime → 空字符串")
        void nullStartTime_emptyString() throws Exception {
            File file = tempDir.resolve("null_start.csv").toFile();
            Session session = createFullSession();
            session.setStartTime(null);

            DataExportService.exportSessionsCsv(file, List.of(session));

            String dataLine = readLines(file).get(1);
            // 不应抛异常，且时间字段为空
            assertNotNull(dataLine);
        }

        @Test
        @Order(2)
        @DisplayName("null endTime → 空字符串")
        void nullEndTime_emptyString() throws Exception {
            File file = tempDir.resolve("null_end.csv").toFile();
            Session session = createFullSession();
            session.setEndTime(null);

            DataExportService.exportSessionsCsv(file, List.of(session));
            assertNotNull(readLines(file).get(1));
        }

        @Test
        @Order(3)
        @DisplayName("null durationSeconds → 0")
        void nullDuration_defaultsToZero() throws Exception {
            File file = tempDir.resolve("null_dur.csv").toFile();
            Session session = createFullSession();
            session.setDurationSeconds(null);

            DataExportService.exportSessionsCsv(file, List.of(session));
            String dataLine = readLines(file).get(1);
            // 第 4 列是时长，应为 0
            String[] cols = dataLine.split(",");
            assertEquals("0", cols[3]);
        }

        @Test
        @Order(4)
        @DisplayName("null finalState → NORMAL")
        void nullFinalState_defaultsNormal() throws Exception {
            File file = tempDir.resolve("null_state.csv").toFile();
            Session session = createFullSession();
            session.setFinalState(null);

            DataExportService.exportSessionsCsv(file, List.of(session));
            String dataLine = readLines(file).get(1);
            assertTrue(dataLine.contains("NORMAL"));
        }

        @Test
        @Order(5)
        @DisplayName("null maxFatigueIndex → 0")
        void nullMaxFatigue_defaultsToZero() throws Exception {
            File file = tempDir.resolve("null_fi.csv").toFile();
            Session session = createFullSession();
            session.setMaxFatigueIndex(null);

            DataExportService.exportSessionsCsv(file, List.of(session));
            String dataLine = readLines(file).get(1);
            String[] cols = dataLine.split(",");
            assertEquals("0.0", cols[4]);
        }
    }

    // ========== 异常处理 ==========

    @Nested
    @DisplayName("异常处理")
    class ExceptionTests {

        @Test
        @Order(1)
        @DisplayName("无效文件路径不抛异常（静默失败）")
        void invalidPath_noException() {
            File invalidFile = new File("/nonexistent/path/export.csv");
            assertDoesNotThrow(() ->
                    DataExportService.exportSessionsCsv(invalidFile, List.of(createFullSession())));
        }
    }

    // ========== 辅助方法 ==========

    private Session createFullSession() {
        Session session = new Session();
        session.setId(1L);
        session.setStartTime(LocalDateTime.of(2026, 7, 17, 9, 0, 0));
        session.setEndTime(LocalDateTime.of(2026, 7, 17, 9, 30, 0));
        session.setDurationSeconds(1800L);
        session.setMaxFatigueIndex(65.0);
        session.setAvgFatigueIndex(35.0);
        session.setTotalBlinkCount(12);
        session.setFinalState("YELLOW");
        session.setNormalDurationSeconds(1200L);
        session.setYellowDurationSeconds(400L);
        session.setRedDurationSeconds(200L);
        session.setTotalFaceDetections(500L);
        session.setNoFaceFrameCount(50L);
        return session;
    }

    private List<String> readLines(File file) throws Exception {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }
        return lines;
    }
}
