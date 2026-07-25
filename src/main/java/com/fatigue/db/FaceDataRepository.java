package com.fatigue.db;

import com.fatigue.db.entity.Person;
import com.fatigue.db.entity.Record;
import com.fatigue.db.entity.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 数据访问层 - 封装所有数据库 CRUD 操作
 *
 * <p>
 * 提供 persons / sessions / records 三张表的增删改查， 并内置批量写入缓冲，减少高频 INSERT 对数据库的压力。
 * </p>
 *
 * <p>
 * 批量写入策略：
 * <ul>
 * <li>Record 先放入内存缓冲区 {@code recordBuffer}</li>
 * <li>缓冲区满（默认 200 条）或手动调用 {@link #flushRecords()} 时批量写入</li>
 * <li>使用 PreparedStatement.addBatch() + executeBatch() 减少网络往返</li>
 * <li>应用退出前必须调用 {@link #shutdown()} 确保缓冲数据落盘</li>
 * </ul>
 *
 * <p>
 * 使用方式：
 * 
 * <pre>
 * FaceDataRepository repo = new FaceDataRepository();
 * // 每帧检测后
 * repo.bufferRecord(record);
 * // 会话结束时
 * repo.flushRecords();
 * repo.endSession(session);
 * // 应用退出时
 * repo.shutdown();
 * </pre>
 */
public class FaceDataRepository {

    private static final Logger logger = LoggerFactory.getLogger(FaceDataRepository.class);

    private final DatabaseManager dbManager;

    /** Record 批量写入缓冲区 */
    private final List<Record> recordBuffer = new ArrayList<>();

    /** 批量写入阈值：缓冲区满此数量时自动 flush */
    private static final int BATCH_SIZE = 200;

    public FaceDataRepository(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    // ========== Person CRUD ==========

    /**
     * 新增人员。
     *
     * @param person
     *            人员实体（id 会被自动回填）
     * @return 自增主键 ID，失败返回 -1
     */
    public long insertPerson(Person person) {
        String sql = "INSERT INTO persons (name, employee_id, department, notes) VALUES (?, ?, ?, ?)";
        try (Connection conn = dbManager.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, person.getName());
            String eid = person.getEmployeeId();
            ps.setString(2, (eid == null || eid.isBlank()) ? null : eid.trim());
            ps.setString(3, person.getDepartment());
            ps.setString(4, person.getNotes());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    long id = rs.getLong(1);
                    person.setId(id);
                    return id;
                }
            }
        } catch (SQLException e) {
            logger.error("insertPerson 失败", e);
        }
        return -1;
    }

    /**
     * 根据 ID 查询人员。
     */
    public Person getPersonById(long id) {
        String sql = "SELECT * FROM persons WHERE id = ?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapPerson(rs);
                }
            }
        } catch (SQLException e) {
            logger.error("getPersonById 失败", e);
        }
        return null;
    }

    /**
     * 查询所有人员。
     */
    public List<Person> getAllPersons() {
        List<Person> list = new ArrayList<>();
        String sql = "SELECT * FROM persons ORDER BY id";
        try (Connection conn = dbManager.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapPerson(rs));
            }
        } catch (SQLException e) {
            logger.error("getAllPersons 失败", e);
        }
        return list;
    }

    /**
     * 按姓名精确查询人员（用于查重）。
     *
     * @param name 姓名
     * @return 匹配的人员列表（可能存在同名）
     */
    public List<Person> findPersonsByName(String name) {
        List<Person> list = new ArrayList<>();
        String sql = "SELECT * FROM persons WHERE name = ? ORDER BY id";
        try (Connection conn = dbManager.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapPerson(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("findPersonsByName 失败", e);
        }
        return list;
    }

    /**
     * 按工号精确查询人员（用于查重）。
     *
     * @param employeeId 工号
     * @return 匹配的人员，不存在返回 null
     */
    public Person findPersonByEmployeeId(String employeeId) {
        if (employeeId == null || employeeId.isBlank())
            return null;
        String sql = "SELECT * FROM persons WHERE employee_id = ? ORDER BY id LIMIT 1";
        try (Connection conn = dbManager.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, employeeId.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapPerson(rs);
                }
            }
        } catch (SQLException e) {
            logger.error("findPersonByEmployeeId 失败", e);
        }
        return null;
    }

    /**
     * 更新人员信息。
     */
    public boolean updatePerson(Person person) {
        String sql = "UPDATE persons SET name=?, employee_id=?, department=?, notes=?, updated_at=CURRENT_TIMESTAMP WHERE id=?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, person.getName());
            String eid = person.getEmployeeId();
            ps.setString(2, (eid == null || eid.isBlank()) ? null : eid.trim());
            ps.setString(3, person.getDepartment());
            ps.setString(4, person.getNotes());
            ps.setLong(5, person.getId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("updatePerson 失败", e);
        }
        return false;
    }

    /**
     * 删除人员（级联删除关联的 person_embeddings、sessions 和 records）。
     *
     * <p>
     * 先显式清理 person_embeddings 子表（schema 中虽有 ON DELETE CASCADE，
     * 但 H2 兼容模式下可能不生效），再删除 persons 主表记录。
     * </p>
     */
    public boolean deletePerson(long id) {
        try (Connection conn = dbManager.getConnection()) {
            // 先清理 person_embeddings 子表（CASCADE 兜底）
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM person_embeddings WHERE person_id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
            // 再删除 persons 主表
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM persons WHERE id = ?")) {
                ps.setLong(1, id);
                return ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            logger.error("deletePerson 失败", e);
        }
        return false;
    }

    /**
     * 更新人员的人脸特征向量。
     *
     * @param personId
     *            人员 ID
     * @param embedding
     *            特征向量序列化为 byte[]（维度取决于模型：ArcFace=512, MobileFaceNet=128）
     * @return 是否更新成功
     */
    public boolean updateEmbedding(long personId, byte[] embedding) {
        String sql = "UPDATE persons SET embedding=?, updated_at=CURRENT_TIMESTAMP WHERE id=?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBytes(1, embedding);
            ps.setLong(2, personId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("updateEmbedding 失败", e);
        }
        return false;
    }

    /**
     * 查询所有已注册人脸特征的人员。
     */
    public List<Person> getAllPersonsWithEmbedding() {
        List<Person> list = new ArrayList<>();
        String sql = "SELECT * FROM persons WHERE embedding IS NOT NULL ORDER BY id";
        try (Connection conn = dbManager.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapPerson(rs));
            }
        } catch (SQLException e) {
            logger.error("getAllPersonsWithEmbedding 失败", e);
        }
        return list;
    }

    // ========== person_embeddings 多角度特征 ==========

    /**
     * 向 person_embeddings 表插入一条特征向量。
     *
     * @param personId
     *            人员 ID
     * @param embedding
     *            特征向量 byte[]
     * @param angleLabel
     *            角度标签（FRONT/LEFT/RIGHT/UP/DOWN，可为 null）
     * @return 自增主键 ID，失败返回 -1
     */
    public long insertEmbedding(long personId, byte[] embedding, String angleLabel) {
        String sql = "INSERT INTO person_embeddings (person_id, embedding, angle_label) VALUES (?, ?, ?)";
        try (Connection conn = dbManager.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, personId);
            ps.setBytes(2, embedding);
            ps.setString(3, angleLabel);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        } catch (SQLException e) {
            logger.error("insertEmbedding 失败", e);
        }
        return -1;
    }

    /**
     * 查询指定人员的所有特征向量。
     *
     * @param personId
     *            人员 ID
     * @return 特征向量 byte[] 列表
     */
    public List<byte[]> getEmbeddingsByPerson(long personId) {
        List<byte[]> list = new ArrayList<>();
        String sql = "SELECT embedding FROM person_embeddings WHERE person_id = ? ORDER BY created_at";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, personId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    byte[] emb = rs.getBytes("embedding");
                    if (emb != null) {
                        list.add(emb);
                    }
                }
            }
        } catch (SQLException e) {
            logger.error("getEmbeddingsByPerson 失败", e);
        }
        return list;
    }

    /**
     * 删除指定人员的所有附加特征向量。
     *
     * @param personId
     *            人员 ID
     * @return 删除的条数
     */
    public int deleteEmbeddingsByPerson(long personId) {
        String sql = "DELETE FROM person_embeddings WHERE person_id = ?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, personId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            logger.error("deleteEmbeddingsByPerson 失败", e);
        }
        return 0;
    }

    /**
     * 查询所有有附加特征的人员 ID（去重）。
     *
     * @return 有附加 embedding 的 personId 列表
     */
    public List<Long> getAllPersonIdsWithEmbeddings() {
        List<Long> list = new ArrayList<>();
        String sql = "SELECT DISTINCT person_id FROM person_embeddings ORDER BY person_id";
        try (Connection conn = dbManager.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(rs.getLong("person_id"));
            }
        } catch (SQLException e) {
            logger.error("getAllPersonIdsWithEmbeddings 失败", e);
        }
        return list;
    }

    // ========== Session CRUD ==========

    /**
     * 创建新会话。
     *
     * @param session
     *            会话实体（personId 必须已设置，id 会被回填）
     * @return 自增主键 ID，失败返回 -1
     */
    public long insertSession(Session session) {
        String sql = "INSERT INTO sessions (person_id, start_time, duration_seconds, "
                + "max_fatigue_index, avg_fatigue_index, total_blink_count, final_state, "
                + "red_duration_seconds, yellow_duration_seconds, normal_duration_seconds, "
                + "total_face_detections, no_face_frame_count) " + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = dbManager.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            if (session.getPersonId() != null) {
                ps.setLong(1, session.getPersonId());
            } else {
                ps.setNull(1, java.sql.Types.BIGINT);
            }
            ps.setTimestamp(2, Timestamp.valueOf(session.getStartTime()));
            ps.setLong(3, session.getDurationSeconds());
            ps.setDouble(4, session.getMaxFatigueIndex());
            ps.setDouble(5, session.getAvgFatigueIndex());
            ps.setInt(6, session.getTotalBlinkCount());
            ps.setString(7, session.getFinalState());
            ps.setLong(8, session.getRedDurationSeconds());
            ps.setLong(9, session.getYellowDurationSeconds());
            ps.setLong(10, session.getNormalDurationSeconds());
            ps.setLong(11, session.getTotalFaceDetections());
            ps.setLong(12, session.getNoFaceFrameCount());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    long id = rs.getLong(1);
                    session.setId(id);
                    return id;
                }
            }
        } catch (SQLException e) {
            logger.error("insertSession 失败", e);
        }
        return -1;
    }

    /**
     * 结束会话：更新 end_time 和聚合统计字段。
     */
    public boolean endSession(Session session) {
        String sql = "UPDATE sessions SET end_time=?, duration_seconds=?, "
                + "max_fatigue_index=?, avg_fatigue_index=?, total_blink_count=?, "
                + "final_state=?, red_duration_seconds=?, yellow_duration_seconds=?, "
                + "normal_duration_seconds=?, total_face_detections=?, no_face_frame_count=? " + "WHERE id=?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1,
                    Timestamp.valueOf(session.getEndTime() != null ? session.getEndTime() : LocalDateTime.now()));
            ps.setLong(2, session.getDurationSeconds());
            ps.setDouble(3, session.getMaxFatigueIndex());
            ps.setDouble(4, session.getAvgFatigueIndex());
            ps.setInt(5, session.getTotalBlinkCount());
            ps.setString(6, session.getFinalState());
            ps.setLong(7, session.getRedDurationSeconds());
            ps.setLong(8, session.getYellowDurationSeconds());
            ps.setLong(9, session.getNormalDurationSeconds());
            ps.setLong(10, session.getTotalFaceDetections());
            ps.setLong(11, session.getNoFaceFrameCount());
            ps.setLong(12, session.getId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("endSession 失败", e);
        }
        return false;
    }

    /**
     * 仅更新会话的 person_id（用于中途关联识别到的人，不覆盖统计数据）。
     */
    public boolean updateSessionPersonId(long sessionId, long personId) {
        String sql = "UPDATE sessions SET person_id=? WHERE id=?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, personId);
            ps.setLong(2, sessionId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("updateSessionPersonId 失败", e);
        }
        return false;
    }

    /**
     * 根据 ID 查询会话。
     */
    public Session getSessionById(long id) {
        String sql = "SELECT * FROM sessions WHERE id = ?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapSession(rs);
                }
            }
        } catch (SQLException e) {
            logger.error("getSessionById 失败", e);
        }
        return null;
    }

    /**
     * 查询指定人员的所有会话（按开始时间倒序）。
     */
    public List<Session> getSessionsByPerson(long personId) {
        List<Session> list = new ArrayList<>();
        String sql = "SELECT * FROM sessions WHERE person_id = ? ORDER BY start_time DESC";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, personId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapSession(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("getSessionsByPerson 失败", e);
        }
        return list;
    }

    /**
     * 删除会话（级联删除关联的 records）。
     */
    public boolean deleteSession(long sessionId) {
        String sql = "DELETE FROM sessions WHERE id = ?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("deleteSession 失败", e);
        }
        return false;
    }

    // ========== Record 操作（含批量写入） ==========

    /**
     * 缓冲一条 Record，缓冲区满时自动批量写入。
     *
     * <p>
     * 此方法由主循环每帧调用，不会每次都写数据库， 而是先放入内存缓冲区，攒够 {@link #BATCH_SIZE} 条后一次性 flush。
     * </p>
     *
     * @param record
     *            检测记录
     */
    public synchronized void bufferRecord(Record record) {
        recordBuffer.add(record);
        if (recordBuffer.size() >= BATCH_SIZE) {
            flushRecords();
        }
    }

    /**
     * 立即将缓冲区中的所有 Record 批量写入数据库。
     *
     * <p>
     * 使用 PreparedStatement.addBatch() + executeBatch() 减少网络往返，
     * 写入后清空缓冲区。会话结束或应用退出时必须调用此方法。
     * </p>
     *
     * @return 成功写入的条数
     */
    public synchronized int flushRecords() {
        if (recordBuffer.isEmpty()) {
            return 0;
        }

        // 收集缓冲区中所有不同的 session_id，验证其在 sessions 表中是否存在
        // 防止数据库切换（PostgreSQL→H2）或重建后，旧 session_id 不存在导致外键约束违规
        Set<Long> sessionIds = new HashSet<>();
        for (Record r : recordBuffer) {
            sessionIds.add(r.getSessionId());
        }
        Set<Long> validSessionIds = filterExistingSessions(sessionIds);
        if (validSessionIds.isEmpty()) {
            logger.warn("缓冲区中 {} 条记录的会话均不存在（可能数据库已切换或重建），丢弃孤儿记录", recordBuffer.size());
            recordBuffer.clear();
            return 0;
        }
        if (validSessionIds.size() < sessionIds.size()) {
            Set<Long> orphanIds = new HashSet<>(sessionIds);
            orphanIds.removeAll(validSessionIds);
            logger.warn("会话 {} 不存在，相关记录将被丢弃", orphanIds);
        }

        String sql = "INSERT INTO records (session_id, timestamp, face_count, primary_ear, "
                + "ear_valid, fatigue_index, fatigue_state, quality, confidence) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

        int count = 0;
        int skipped = 0;
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {

            conn.setAutoCommit(false); // 关闭自动提交，提升批量写入性能

            for (Record r : recordBuffer) {
                if (!validSessionIds.contains(r.getSessionId())) {
                    skipped++;
                    continue; // 跳过孤儿记录
                }
                ps.setLong(1, r.getSessionId());
                ps.setTimestamp(2, Timestamp.valueOf(r.getTimestamp()));
                ps.setInt(3, r.getFaceCount());
                ps.setDouble(4, r.getPrimaryEar());
                ps.setBoolean(5, r.getEarValid());
                ps.setDouble(6, r.getFatigueIndex());
                ps.setString(7, r.getFatigueState());
                ps.setString(8, r.getQuality());
                ps.setDouble(9, r.getConfidence());
                ps.addBatch();
            }

            if (skipped > 0) {
                logger.warn("跳过 {} 条孤儿记录（会话不存在）", skipped);
            }

            int[] results = ps.executeBatch();
            conn.commit(); // 显式提交
            conn.setAutoCommit(true); // 恢复自动提交

            for (int r : results) {
                if (r >= 0 || r == Statement.SUCCESS_NO_INFO) {
                    count++;
                }
            }

            logger.info("批量写入 {} 条记录", count);
            recordBuffer.clear(); // 仅在成功后清空缓冲区
        } catch (SQLException e) {
            logger.error("flushRecords 失败", e);
            // 回滚使用同一个连接的 try-with-resources 已关闭，此处仅记录
            // 连接关闭时未 commit 的事务会自动回滚
        }

        return count;
    }

    /**
     * 检查给定的 session_id 集合中哪些在 sessions 表中实际存在。
     * 使用标准 SQL，兼容 PostgreSQL 和 H2。
     *
     * @param sessionIds
     *            待检查的会话 ID 集合
     * @return 实际存在的会话 ID 子集
     */
    private Set<Long> filterExistingSessions(Set<Long> sessionIds) {
        Set<Long> existing = new HashSet<>();
        if (sessionIds.isEmpty()) {
            return existing;
        }
        // 构建 IN 子句占位符
        StringBuilder sb = new StringBuilder("SELECT id FROM sessions WHERE id IN (");
        for (int i = 0; i < sessionIds.size(); i++) {
            sb.append(i > 0 ? ",?" : "?");
        }
        sb.append(")");
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sb.toString())) {
            int idx = 1;
            for (Long id : sessionIds) {
                ps.setLong(idx++, id);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    existing.add(rs.getLong(1));
                }
            }
        } catch (SQLException e) {
            logger.error("检查会话存在性失败", e);
            // 查询失败时保守处理：返回空集合，避免外键违规
        }
        return existing;
    }

    /**
     * 获取缓冲区中待写入的记录数。
     */
    public synchronized int getBufferedCount() {
        return recordBuffer.size();
    }

    /**
     * 查询指定会话的所有记录。
     */
    public List<Record> getRecordsBySession(long sessionId) {
        List<Record> list = new ArrayList<>();
        String sql = "SELECT * FROM records WHERE session_id = ? ORDER BY timestamp";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRecord(rs));
                }
            }
        } catch (SQLException e) {
            logger.error("getRecordsBySession 失败", e);
        }
        return list;
    }

    /**
     * 查询指定会话的记录总数。
     */
    public int getRecordCount(long sessionId) {
        String sql = "SELECT COUNT(*) FROM records WHERE session_id = ?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            logger.error("getRecordCount 失败", e);
        }
        return 0;
    }

    // ========== 生命周期 ==========

    /**
     * 关闭 Repository：flush 剩余缓冲数据。 应用退出前必须调用。
     */
    public void shutdown() {
        int flushed = flushRecords();
        logger.info("已关闭，最后 flush {} 条记录", flushed);
    }

    // ========== ResultSet 映射 ==========

    private Person mapPerson(ResultSet rs) throws SQLException {
        Person p = new Person();
        p.setId(rs.getLong("id"));
        p.setName(rs.getString("name"));
        p.setEmployeeId(rs.getString("employee_id"));
        p.setDepartment(rs.getString("department"));
        p.setNotes(rs.getString("notes"));
        byte[] embBytes = rs.getBytes("embedding");
        if (embBytes != null) {
            p.setEmbedding(embBytes);
        }
        Timestamp createdAt = rs.getTimestamp("created_at");
        if (createdAt != null)
            p.setCreatedAt(createdAt.toLocalDateTime());
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        if (updatedAt != null)
            p.setUpdatedAt(updatedAt.toLocalDateTime());
        return p;
    }

    private Session mapSession(ResultSet rs) throws SQLException {
        Session s = new Session();
        s.setId(rs.getLong("id"));
        long personId = rs.getLong("person_id");
        if (!rs.wasNull()) {
            s.setPersonId(personId);
        }
        Timestamp startTime = rs.getTimestamp("start_time");
        if (startTime != null)
            s.setStartTime(startTime.toLocalDateTime());
        Timestamp endTime = rs.getTimestamp("end_time");
        if (endTime != null)
            s.setEndTime(endTime.toLocalDateTime());
        s.setDurationSeconds(rs.getLong("duration_seconds"));
        s.setMaxFatigueIndex(rs.getDouble("max_fatigue_index"));
        s.setAvgFatigueIndex(rs.getDouble("avg_fatigue_index"));
        s.setTotalBlinkCount(rs.getInt("total_blink_count"));
        s.setFinalState(rs.getString("final_state"));
        s.setRedDurationSeconds(rs.getLong("red_duration_seconds"));
        s.setYellowDurationSeconds(rs.getLong("yellow_duration_seconds"));
        s.setNormalDurationSeconds(rs.getLong("normal_duration_seconds"));
        s.setTotalFaceDetections(rs.getLong("total_face_detections"));
        s.setNoFaceFrameCount(rs.getLong("no_face_frame_count"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        if (createdAt != null)
            s.setCreatedAt(createdAt.toLocalDateTime());
        return s;
    }

    private Record mapRecord(ResultSet rs) throws SQLException {
        Record r = new Record();
        r.setId(rs.getLong("id"));
        r.setSessionId(rs.getLong("session_id"));
        Timestamp ts = rs.getTimestamp("timestamp");
        if (ts != null)
            r.setTimestamp(ts.toLocalDateTime());
        r.setFaceCount(rs.getInt("face_count"));
        r.setPrimaryEar(rs.getDouble("primary_ear"));
        r.setEarValid(rs.getBoolean("ear_valid"));
        r.setFatigueIndex(rs.getDouble("fatigue_index"));
        r.setFatigueState(rs.getString("fatigue_state"));
        r.setQuality(rs.getString("quality"));
        r.setConfidence(rs.getDouble("confidence"));
        return r;
    }
}
