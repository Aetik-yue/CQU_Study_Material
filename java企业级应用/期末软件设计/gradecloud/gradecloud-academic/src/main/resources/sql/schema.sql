-- gradecloud_academic 教务主数据独立库建表脚本
-- 11. 学生表
CREATE TABLE IF NOT EXISTS biz_student (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    sno         VARCHAR(20) NOT NULL                COMMENT '学号，唯一，如 2024039501',
    name        VARCHAR(50) NOT NULL                COMMENT '姓名',
    gender      TINYINT     NOT NULL DEFAULT 1      COMMENT '性别：1 男 0 女',
    major       VARCHAR(50) NULL                    COMMENT '专业',
    admin_class VARCHAR(20) NULL                    COMMENT '行政班，如 计算机2401',
    phone       VARCHAR(20) NULL                    COMMENT '手机号',
    status      TINYINT     NOT NULL DEFAULT 1      COMMENT '状态：1 在册 0 注销',
    user_id     BIGINT      NULL                    COMMENT '绑定的登录账号 id，逻辑外键 sys_user.id，未绑定则为 NULL',
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME    NULL                    COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sno (sno),
    KEY idx_class (admin_class),
    KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生表';

-- 12. 教师表
CREATE TABLE IF NOT EXISTS biz_teacher (
    id         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    tno        VARCHAR(20) NOT NULL                COMMENT '工号，唯一，如 T001',
    name       VARCHAR(50) NOT NULL                COMMENT '姓名',
    title      VARCHAR(30) NULL                    COMMENT '职称，如 副教授/讲师',
    dept       VARCHAR(50) NULL                    COMMENT '所属学院',
    user_id    BIGINT      NULL                    COMMENT '绑定的登录账号 id，逻辑外键 sys_user.id',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME    NULL                    COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tno (tno),
    KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教师表';

-- 13. 课程表
CREATE TABLE IF NOT EXISTS biz_course (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    cno         VARCHAR(20)  NOT NULL                COMMENT '课程编号，唯一，如 CS101',
    name        VARCHAR(50)  NOT NULL                COMMENT '课程名称',
    credit      DECIMAL(3,1) NOT NULL DEFAULT 2.0    COMMENT '学分（2-4），GPA 加权计算用',
    hours       INT          NOT NULL DEFAULT 32     COMMENT '学时',
    course_type VARCHAR(10)  NOT NULL DEFAULT 'REQUIRED' COMMENT '课程类型：REQUIRED 必修 / ELECTIVE 选修 / EXPERIMENT 实验（决定成绩权重策略）',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cno (cno)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程表';

-- 14. 教学班表（一门课 x 一位教师 x 一个学期 = 一个教学班）
CREATE TABLE IF NOT EXISTS biz_class (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    class_no   VARCHAR(30)  NOT NULL                COMMENT '教学班编号，唯一，如 CL240101',
    name       VARCHAR(50)  NOT NULL                COMMENT '教学班名称，如 数据结构-01班',
    course_id  BIGINT       NOT NULL                COMMENT '课程 id，逻辑外键 biz_course.id',
    teacher_id BIGINT       NOT NULL                COMMENT '授课教师 id，逻辑外键 biz_teacher.id',
    term       VARCHAR(20)  NOT NULL                COMMENT '学期，如 2024-2025-1',
    capacity   INT          NOT NULL DEFAULT 50     COMMENT '容量（选课人数上限）',
    status     TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 开课中 0 已结课',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_class_no (class_no),
    KEY idx_course (course_id),
    KEY idx_teacher (teacher_id),
    KEY idx_term (term)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教学班表';

