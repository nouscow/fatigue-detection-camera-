-- ============================================================
-- 疲劳监测系统数据库表结构
-- 支持 PostgreSQL 16+ 和 H2 (PostgreSQL 兼容模式)
-- ============================================================

-- 1. persons 表：存储被监测人员信息
CREATE TABLE IF NOT EXISTS persons (
    id          BIGSERIAL       PRIMARY KEY,
    name        VARCHAR(100)    NOT NULL,
    employee_id VARCHAR(50)     UNIQUE,           -- 工号（可选）
    department  VARCHAR(100),                     -- 部门（可选）
    notes       TEXT,                             -- 备注
    created_at  TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 2. sessions 表：存储每次监测会话的聚合统计
CREATE TABLE IF NOT EXISTS sessions (
    id                      BIGSERIAL       PRIMARY KEY,
    person_id               BIGINT          NOT NULL REFERENCES persons(id) ON DELETE CASCADE,
    start_time              TIMESTAMP       NOT NULL,
    end_time                TIMESTAMP,                      -- NULL 表示会话仍在进行
    duration_seconds        BIGINT          DEFAULT 0,
    max_fatigue_index       DOUBLE PRECISION DEFAULT 0.0,
    avg_fatigue_index       DOUBLE PRECISION DEFAULT 0.0,
    total_blink_count       INT             DEFAULT 0,
    final_state             VARCHAR(20)     DEFAULT 'NORMAL',  -- NORMAL / YELLOW / RED
    red_duration_seconds    BIGINT          DEFAULT 0,
    yellow_duration_seconds BIGINT          DEFAULT 0,
    normal_duration_seconds BIGINT          DEFAULT 0,
    total_face_detections   BIGINT          DEFAULT 0,
    no_face_frame_count     BIGINT          DEFAULT 0,
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_final_state CHECK (final_state IN ('NORMAL', 'YELLOW', 'RED'))
);

-- 3. records 表：存储逐帧/逐条检测记录
CREATE TABLE IF NOT EXISTS records (
    id              BIGSERIAL       PRIMARY KEY,
    session_id      BIGINT          NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
    timestamp       TIMESTAMP       NOT NULL,
    face_count      INT             DEFAULT 0,          -- 检测到的人脸数量
    primary_ear     DOUBLE PRECISION,                   -- 主脸平均 EAR
    ear_valid       BOOLEAN         DEFAULT TRUE,
    fatigue_index   DOUBLE PRECISION DEFAULT 0.0,
    fatigue_state   VARCHAR(20)     DEFAULT 'NORMAL',
    quality         VARCHAR(20),                        -- HIGH / MEDIUM / LOW / INVALID
    confidence      DOUBLE PRECISION DEFAULT 1.0,
    CONSTRAINT chk_record_state CHECK (fatigue_state IN ('NORMAL', 'YELLOW', 'RED')),
    CONSTRAINT chk_record_quality CHECK (quality IN ('HIGH', 'MEDIUM', 'LOW', 'INVALID') OR quality IS NULL)
);

-- 索引优化
CREATE INDEX IF NOT EXISTS idx_sessions_person_id ON sessions(person_id);
CREATE INDEX IF NOT EXISTS idx_sessions_start_time ON sessions(start_time DESC);
CREATE INDEX IF NOT EXISTS idx_records_session_id ON records(session_id);
CREATE INDEX IF NOT EXISTS idx_records_timestamp ON records(timestamp DESC);
