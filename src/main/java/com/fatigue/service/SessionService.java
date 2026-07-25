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

    // ========== 会话统计累加器 ==========
    private double accMaxFatigueIndex = 0.0;
    private double accSumFatigueIndex = 0.0;
    private long accRecordCount = 0;
    private long accRedFrames = 0;
    private long accYellowFrames = 0;
    private long accNormalFrames = 0;
    private long accTotalFaces = 0;
    private long accNoFaceFrames = 0;
    private boolean accPrevEarInvalid = false;
    private int accBlinkCount = 0;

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
            // 重置统计累加器
            accMaxFatigueIndex = 0.0;
            accSumFatigueIndex = 0.0;
            accRecordCount = 0;
            accRedFrames = 0;
            accYellowFrames = 0;
            accNormalFrames = 0;
            accTotalFaces = 0;
            accNoFaceFrames = 0;
            accPrevEarInvalid = false;
            accBlinkCount = 0;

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

            // 写入累加的统计数据
            currentSession.setMaxFatigueIndex(accMaxFatigueIndex);
            currentSession.setAvgFatigueIndex(accRecordCount > 0 ? accSumFatigueIndex / accRecordCount : 0.0);
            currentSession.setTotalBlinkCount(accBlinkCount);
            currentSession.setTotalFaceDetections(accTotalFaces);
            currentSession.setNoFaceFrameCount(accNoFaceFrames);

            // 按帧数比例分配各状态时长
            if (accRecordCount > 0 && elapsed > 0) {
                currentSession.setRedDurationSeconds(elapsed * accRedFrames / accRecordCount);
                currentSession.setYellowDurationSeconds(elapsed * accYellowFrames / accRecordCount);
                currentSession.setNormalDurationSeconds(elapsed * accNormalFrames / accRecordCount);
            }

            faceDataRepository.endSession(currentSession);
            logger.info("会话已结束: sessionId={}, 时长={}s, 最高疲劳={}, 平均疲劳={}",
                    currentSession.getId(), elapsed,
                    String.format("%.1f", accMaxFatigueIndex),
                    String.format("%.1f", accRecordCount > 0 ? accSumFatigueIndex / accRecordCount : 0.0));
            AuditLogger.getInstance().log(AuditEvent.SESSION_END, "sessionId=" + currentSession.getId() + ", duration=" + elapsed + "s");

            // 最终修补：如果会话结束时仍未关联人员，但期间曾识别到人，做最后一次修补
            if (currentSession.getPersonId() == null && lastIdentifiedPerson != null) {
                faceDataRepository.updateSessionPersonId(currentSession.getId(), lastIdentifiedPerson.getId());
                logger.info("会话结束前最终修补 person_id: sessionId={}, personId={}",
                        currentSession.getId(), lastIdentifiedPerson.getId());
            }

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

            // 累加会话统计
            double fi = result.getFatigueIndex();
            accMaxFatigueIndex = Math.max(accMaxFatigueIndex, fi);
            accSumFatigueIndex += fi;
            accRecordCount++;

            int faceCount = result.getDetectedFaces().size();
            accTotalFaces += faceCount;
            if (faceCount == 0) {
                accNoFaceFrames++;
            }

            String stateName = result.getFatigueState().name();
            switch (stateName) {
                case "RED" -> accRedFrames++;
                case "YELLOW" -> accYellowFrames++;
                default -> accNormalFrames++;
            }

            // 简易眨眼检测：EAR 从有效变为无效视为一次眨眼事件
            boolean earInvalid = !result.isEarValid();
            if (earInvalid && !accPrevEarInvalid) {
                accBlinkCount++;
            }
            accPrevEarInvalid = earInvalid;

            // 定期刷新
            recordFlushCounter++;
            if (recordFlushCounter >= RECORD_FLUSH_INTERVAL) {
                faceDataRepository.flushRecords();
                recordFlushCounter = 0;
            }
        } catch (Exception e) {
            logger.warn("缓冲帧记录失败", e);
        }
    }

    /**
     * 更新当前识别到的人。
     *
     * <p>
     * 如果识别到新的人，更新 lastIdentifiedPerson 并关联到当前会话。
     * 即使同一人持续被识别，只要当前会话尚未关联 person_id，也会进行修补。
     * </p>
     *
     * @param identified
     *            新识别到的人（null 表示未识别到）
     */
    public void updateIdentifiedPerson(Person identified) {
        if (identified == null)
            return;

        // 人员变化追踪（日志/去重用）
        boolean personChanged = lastIdentifiedPerson == null
                || !identified.getId().equals(lastIdentifiedPerson.getId());
        if (personChanged) {
            lastIdentifiedPerson = identified;
            logger.info("识别到人员变更: personId={}", identified.getId());
        }

        // 会话 person_id 更新：只要当前会话的 person_id 与识别到的人不一致就修补
        // 修复 Bug 10：原逻辑仅在 personChanged 时进入，导致同一人跨会话持续识别时新会话无法关联
        if (currentSession != null
                && (currentSession.getPersonId() == null
                        || !currentSession.getPersonId().equals(identified.getId()))) {
            currentSession.setPersonId(identified.getId());
            if (faceDataRepository != null) {
                faceDataRepository.updateSessionPersonId(currentSession.getId(), identified.getId());
                logger.debug("会话 person_id 已更新: sessionId={}, personId={}",
                        currentSession.getId(), identified.getId());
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
        accMaxFatigueIndex = 0.0;
        accSumFatigueIndex = 0.0;
        accRecordCount = 0;
        accRedFrames = 0;
        accYellowFrames = 0;
        accNormalFrames = 0;
        accTotalFaces = 0;
        accNoFaceFrames = 0;
        accPrevEarInvalid = false;
        accBlinkCount = 0;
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
