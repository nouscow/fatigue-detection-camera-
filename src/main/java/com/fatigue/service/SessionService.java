package com.fatigue.service;

import com.fatigue.db.DatabaseManager;
import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import com.fatigue.db.entity.Record;
import com.fatigue.db.entity.Session;
import com.fatigue.model.FatigueState;
import com.fatigue.service.audit.AuditEvent;
import com.fatigue.service.audit.AuditLogger;
import com.fatigue.service.pipeline.PipelineResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 会话管理服务 — 管理监测会话的生命周期与记录缓冲。
 *
 * <p>
 * 职责：
 * <ul>
 * <li>创建/结束监测会话（Session）</li>
 * <li>缓冲帧数据为记录（Record），定期批量刷新</li>
 * <li>跟踪当前识别到的人（lastIdentifiedPerson）</li>
 * </ul>
 *
 * <p>
 * 从 MainController 提取（阶段二 2d），原 startNewSession / endCurrentSession /
 * bufferCurrentRecord。
 * </p>
 */
public class SessionService {

    private static final Logger logger = LoggerFactory.getLogger(SessionService.class);

    private static final int RECORD_FLUSH_INTERVAL = 30;

    private final DatabaseManager dbManager;

    /** 数据访问层（可选，数据库未启用时为 null） */
    private FaceDataRepository faceDataRepository;

    /** 当前监测会话 */
    private Session currentSession;

    /** Record 定期刷新计数器 */
    private int recordFlushCounter = 0;

    /** 上一次识别到的人（避免重复日志） */
    private Person lastIdentifiedPerson;

    /**
     * 构造会话服务。
     *
     * @param dbManager
     *            数据库管理器
     */
    public SessionService(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    /**
     * 初始化数据库连接和数据访问层。
     *
     * @return true 如果数据库初始化成功
     */
    public boolean initDatabase() {
        try {
            dbManager.init();

            if (!dbManager.isInitialized()) {
                logger.info("数据库未启用，Session/Record 持久化不可用");
                return false;
            }

            faceDataRepository = new FaceDataRepository(dbManager);
            logger.info("FaceDataRepository 已初始化{}", dbManager.isUsingFallback() ? "（H2 降级模式）" : "");
            return true;
        } catch (Exception e) {
            logger.error("数据库初始化失败", e);
            faceDataRepository = null;
            return false;
        }
    }

    /**
     * 创建新的监测会话。
     *
     * @param monitorStartTime
     *            监测开始时间戳（用于会话关联）
     */
    public void startNewSession(long monitorStartTime) {
        if (faceDataRepository == null)
            return;
        try {
            currentSession = new Session();
            if (lastIdentifiedPerson != null) {
                currentSession.setPersonId(lastIdentifiedPerson.getId());
            }
            long sessionId = faceDataRepository.insertSession(currentSession);
            if (sessionId > 0) {
                currentSession.setId(sessionId);
                logger.info("新会话已创建: sessionId={}", sessionId);
                AuditLogger.getInstance().log(AuditEvent.SESSION_START, "sessionId=" + sessionId);
            }
        } catch (Exception e) {
            logger.error("创建会话失败", e);
            currentSession = null;
        }
    }

    /**
     * 结束当前监测会话，汇总统计数据并写入数据库。
     *
     * @param monitorStartTime
     *            监测开始时间戳
     * @param currentState
     *            当前疲劳状态
     */
    public void endCurrentSession(long monitorStartTime, FatigueState currentState) {
        if (faceDataRepository == null || currentSession == null)
            return;
        try {
            // 刷新缓冲区中剩余的 Record
            int flushed = faceDataRepository.flushRecords();
            if (flushed > 0) {
                logger.info("刷新剩余 {} 条记录", flushed);
            }

            // 汇总会话统计
            long elapsed = monitorStartTime > 0 ? (System.currentTimeMillis() - monitorStartTime) / 1000 : 0;
            currentSession.setDurationSeconds(elapsed);
            currentSession.setEndTime(java.time.LocalDateTime.now());
            currentSession.setFinalState(currentState.name());

            faceDataRepository.endSession(currentSession);
            logger.info("会话已结束: sessionId={}, 时长={}s", currentSession.getId(), elapsed);
            AuditLogger.getInstance().log(AuditEvent.SESSION_END, "sessionId=" + currentSession.getId() + ", duration=" + elapsed + "s");
            currentSession = null;
            recordFlushCounter = 0;
            lastIdentifiedPerson = null;
        } catch (Exception e) {
            logger.error("结束会话失败", e);
            currentSession = null;
        }
    }

    /**
     * 将当前帧数据缓冲为 Record（定期批量刷新）。
     */
    public void bufferCurrentRecord(PipelineResult result) {
        if (faceDataRepository == null || currentSession == null)
            return;
        try {
            Record record = new Record(currentSession.getId(), result.getDetectedFaces().size(), result.getAverageEar(),
                    result.isEarValid(), result.getFatigueIndex(), result.getFatigueState().name(),
                    result.getBestFaceQuality().name(), result.getConfidence());
            faceDataRepository.bufferRecord(record);

            // 定期刷新
            recordFlushCounter++;
            if (recordFlushCounter >= RECORD_FLUSH_INTERVAL) {
                faceDataRepository.flushRecords();
                recordFlushCounter = 0;
            }
        } catch (Exception e) {
            // 静默失败，不影响主流程
        }
    }

    /**
     * 更新当前识别到的人。
     *
     * <p>
     * 如果识别到新的人，更新 lastIdentifiedPerson 并关联到当前会话。
     * </p>
     *
     * @param identified
     *            新识别到的人（null 表示未识别到）
     */
    public void updateIdentifiedPerson(Person identified) {
        if (identified != null
                && (lastIdentifiedPerson == null || !identified.getId().equals(lastIdentifiedPerson.getId()))) {
            lastIdentifiedPerson = identified;
            // 如果当前会话尚未关联 personId，仅更新 person_id（不覆盖统计数据）
            if (currentSession != null
                    && (currentSession.getPersonId() == null || currentSession.getPersonId() == 0L)) {
                currentSession.setPersonId(identified.getId());
                if (faceDataRepository != null) {
                    faceDataRepository.updateSessionPersonId(currentSession.getId(), identified.getId());
                }
            }
        }
    }

    /**
     * 重置状态（停止监测时调用）。
     */
    public void reset() {
        currentSession = null;
        recordFlushCounter = 0;
        lastIdentifiedPerson = null;
    }

    // ========== Getters ==========

    public FaceDataRepository getRepository() {
        return faceDataRepository;
    }
    public Session getCurrentSession() {
        return currentSession;
    }
    public Person getLastIdentifiedPerson() {
        return lastIdentifiedPerson;
    }
    public boolean isAvailable() {
        return faceDataRepository != null;
    }
}
