-- ============================================================
-- gradecloud_score 成绩、预警、任务与本地事务消息表独立库建表脚本
-- ============================================================

-- 1. 成绩表（学生 x 教学班 唯一；四分项 + 加权总分 + 等级）
CREATE TABLE IF NOT EXISTS biz_score (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    student_id    BIGINT        NOT NULL                COMMENT '学生 id，跨库逻辑外键 gradecloud_academic.biz_student.id',
    class_id      BIGINT        NOT NULL                COMMENT '教学班 id，跨库逻辑外键 gradecloud_academic.biz_class.id',
    ordinary      DECIMAL(5,1)  NULL                    COMMENT '平时成绩（0-100，可空）',
    mid_term      DECIMAL(5,1)  NULL                    COMMENT '期中成绩（0-100，可空）',
    experiment    DECIMAL(5,1)  NULL                    COMMENT '实验成绩（0-100，可空）',
    final_exam    DECIMAL(5,1)  NULL                    COMMENT '期末成绩（0-100，可空）',
    total         DECIMAL(5,1)  NULL                    COMMENT '总成绩 = 权重加权',
    grade         VARCHAR(2)    NULL                    COMMENT '等级：A(>=90) B(80-89) C(70-79) D(60-69) F(<60)',
    status        TINYINT       NOT NULL DEFAULT 0      COMMENT '状态：0 草稿 1 已发布',
    published_at  DATETIME      NULL                    COMMENT '发布时间',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME      NULL                    COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sc (student_id, class_id),
    KEY idx_class (class_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成绩表';

-- 2. 学业预警表
CREATE TABLE IF NOT EXISTS biz_warning (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    student_id   BIGINT       NOT NULL                COMMENT '学生 id',
    class_id     BIGINT       NULL                    COMMENT '教学班 id（单科不及格预警时有值）',
    course_id    BIGINT       NULL                    COMMENT '课程 id（单科不及格预警时有值）',
    warning_type VARCHAR(20)  NOT NULL                COMMENT '预警类型：COURSE_FAIL 单科不及格 / GPA_LOW 绩点过低',
    level        VARCHAR(10)  NOT NULL                COMMENT '预警级别：HIGH / MID / LOW',
    content      VARCHAR(200) NULL                    COMMENT '预警说明',
    status       VARCHAR(10)  NOT NULL DEFAULT 'NEW'  COMMENT '处理状态：NEW 未处理 / READ 已读 / RESOLVED 已解决',
    handled_at   DATETIME     NULL                    COMMENT '处理时间',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
    PRIMARY KEY (id),
    KEY idx_student (student_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学业预警表';

-- 3. 异步任务表
CREATE TABLE IF NOT EXISTS biz_task (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    task_no        VARCHAR(32)  NOT NULL                COMMENT '任务编号，唯一',
    task_type      VARCHAR(20)  NOT NULL                COMMENT '任务类型，如 SCORE_IMPORT',
    status         VARCHAR(10)  NOT NULL DEFAULT 'QUEUED' COMMENT '状态机：QUEUED/RUNNING/SUCCESS/FAILED/CANCELLED',
    progress       INT          NOT NULL DEFAULT 0      COMMENT '完成百分比 0-100',
    total          INT          NOT NULL DEFAULT 0      COMMENT '总行数',
    success_count  INT          NOT NULL DEFAULT 0      COMMENT '成功条数',
    failed_count   INT          NOT NULL DEFAULT 0      COMMENT '失败条数',
    result_summary VARCHAR(500) NULL                    COMMENT '结果摘要',
    operator_id    BIGINT       NULL                    COMMENT '发起人用户 id',
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    finished_at    DATETIME     NULL                    COMMENT '完成时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_no (task_no),
    KEY idx_operator (operator_id),
    KEY idx_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='异步任务表';

-- 4. 本地事务消息表（Transactional Outbox）
CREATE TABLE IF NOT EXISTS biz_outbox_event (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    event_no     VARCHAR(64)  NOT NULL                COMMENT '全局幂等事件号',
    event_type   VARCHAR(30)  NOT NULL                COMMENT '事件类型，如 NOTIFICATION',
    payload_json TEXT         NOT NULL                COMMENT 'JSON 事件载荷',
    status       VARCHAR(15)  NOT NULL DEFAULT 'PENDING' COMMENT '投递状态：PENDING / SENT / DEAD',
    retry_count  INT          NOT NULL DEFAULT 0      COMMENT '已重试次数',
    next_retry_at DATETIME    NOT NULL                COMMENT '下次重试时间（指数退避）',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    sent_at      DATETIME     NULL                    COMMENT '成功投递时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_no (event_no),
    KEY idx_status_retry (status, next_retry_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='本地事务消息表（Outbox）';
