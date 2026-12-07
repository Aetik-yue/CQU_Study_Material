-- ==========================================================
-- 基于RBAC的学生成绩管理Web系统 - 建表脚本（幂等：IF NOT EXISTS）
-- 由 AppContextListener 启动时自动执行；也可手工在 MySQL 执行
-- 库由 JDBC URL 的 createDatabaseIfNotExist 自动创建
-- ==========================================================

-- ---------------- RBAC 七表（沿用实验二结构） ----------------

-- 用户表
CREATE TABLE IF NOT EXISTS sys_user (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username         VARCHAR(50)  NOT NULL COMMENT '登录名',
    password         VARCHAR(200) NOT NULL COMMENT '密码（PBKDF2加盐哈希）',
    salt             VARCHAR(64)  NOT NULL COMMENT '盐值',
    real_name        VARCHAR(50)           DEFAULT NULL COMMENT '姓名',
    email            VARCHAR(100)          DEFAULT NULL COMMENT '邮箱',
    phone            VARCHAR(20)           DEFAULT NULL COMMENT '电话',
    status           TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
    login_fail_count INT          NOT NULL DEFAULT 0 COMMENT '连续登录失败次数',
    lock_until       DATETIME              DEFAULT NULL COMMENT '锁定截止时间',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户表';

-- 角色表
CREATE TABLE IF NOT EXISTS sys_role (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    role_name   VARCHAR(50) NOT NULL COMMENT '角色名称',
    role_code   VARCHAR(50) NOT NULL COMMENT '角色编码',
    parent_id   BIGINT               DEFAULT 0 COMMENT '父角色id（0表示无，角色继承）',
    description VARCHAR(200)         DEFAULT NULL,
    status      TINYINT     NOT NULL DEFAULT 1,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='角色表';

-- 权限表（MENU 类型驱动动态菜单，path 即 URL）
CREATE TABLE IF NOT EXISTS sys_permission (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    permission_name VARCHAR(80)  NOT NULL COMMENT '权限名称',
    permission_code VARCHAR(100) NOT NULL COMMENT '权限编码，如 student:list',
    permission_type VARCHAR(20)  NOT NULL COMMENT 'MENU / OPERATION / RESOURCE',
    parent_id       BIGINT       NOT NULL DEFAULT 0 COMMENT '父权限id（权限树）',
    resource_id     BIGINT                DEFAULT NULL COMMENT '关联资源id',
    path            VARCHAR(200)          DEFAULT NULL COMMENT '菜单路径/标识',
    icon            VARCHAR(50)           DEFAULT NULL COMMENT '菜单图标（文字/emoji）',
    sort_order      INT          NOT NULL DEFAULT 0 COMMENT '排序',
    status          TINYINT      NOT NULL DEFAULT 1,
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_permission_code (permission_code),
    KEY idx_parent (parent_id),
    KEY idx_type (permission_type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='权限表';

-- 资源表
CREATE TABLE IF NOT EXISTS sys_resource (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    resource_name VARCHAR(80)  NOT NULL COMMENT '资源名称',
    resource_code VARCHAR(100) NOT NULL COMMENT '资源编码',
    resource_type VARCHAR(20)  NOT NULL COMMENT 'MENU / FILE / API / DATA',
    resource_path VARCHAR(255)          DEFAULT NULL COMMENT '资源路径/URI',
    description   VARCHAR(200)          DEFAULT NULL,
    status        TINYINT      NOT NULL DEFAULT 1,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_resource_code (resource_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='资源表';

-- 用户-角色 关联表
CREATE TABLE IF NOT EXISTS sys_user_role (
    id      BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id),
    KEY idx_role (role_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户角色关联';

-- 角色-权限 关联表
CREATE TABLE IF NOT EXISTS sys_role_permission (
    id            BIGINT NOT NULL AUTO_INCREMENT,
    role_id       BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_perm (role_id, permission_id),
    KEY idx_perm (permission_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='角色权限关联';

-- 审计日志表
CREATE TABLE IF NOT EXISTS sys_audit_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    user_id       BIGINT                DEFAULT NULL,
    username      VARCHAR(50)           DEFAULT NULL COMMENT '操作人用户名',
    module        VARCHAR(50)           DEFAULT NULL COMMENT '模块：用户/角色/成绩/安全/鉴权...',
    operation     VARCHAR(50)           DEFAULT NULL COMMENT '操作：LOGIN/CREATE/UPDATE/DELETE/PUBLISH...',
    target_object VARCHAR(200)          DEFAULT NULL COMMENT '操作对象',
    detail        VARCHAR(500)          DEFAULT NULL COMMENT '操作详情（脱敏）',
    result        VARCHAR(20)  NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS / FAILURE',
    duration_ms   BIGINT       NOT NULL DEFAULT 0 COMMENT '耗时(毫秒)',
    error_message VARCHAR(500)          DEFAULT NULL COMMENT '失败原因',
    client        VARCHAR(50)           DEFAULT 'WEB' COMMENT '客户端标识',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_user (username),
    KEY idx_module (module),
    KEY idx_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='审计日志表';

-- ---------------- 业务六表（实验一模型落库） ----------------

-- 学生表
CREATE TABLE IF NOT EXISTS biz_student (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    sno         VARCHAR(20) NOT NULL COMMENT '学号',
    name        VARCHAR(50) NOT NULL COMMENT '姓名',
    gender      VARCHAR(4)           DEFAULT NULL COMMENT '性别',
    major       VARCHAR(50)          DEFAULT NULL COMMENT '专业',
    admin_class VARCHAR(50)          DEFAULT NULL COMMENT '行政班',
    phone       VARCHAR(20)          DEFAULT NULL,
    status      TINYINT     NOT NULL DEFAULT 1 COMMENT '1在读 0删除',
    user_id     BIGINT               DEFAULT NULL COMMENT '绑定登录账号',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sno (sno)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='学生表';

-- 教师表
CREATE TABLE IF NOT EXISTS biz_teacher (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    tno         VARCHAR(20) NOT NULL COMMENT '工号',
    name        VARCHAR(50) NOT NULL COMMENT '姓名',
    title       VARCHAR(50)          DEFAULT NULL COMMENT '职称',
    dept        VARCHAR(50)          DEFAULT NULL COMMENT '院系',
    status      TINYINT     NOT NULL DEFAULT 1,
    user_id     BIGINT               DEFAULT NULL COMMENT '绑定登录账号',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tno (tno)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='教师表';

-- 课程表
CREATE TABLE IF NOT EXISTS biz_course (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    course_no   VARCHAR(20)  NOT NULL COMMENT '课程号',
    course_name VARCHAR(80)  NOT NULL COMMENT '课程名',
    credit      DECIMAL(3,1)          DEFAULT 2.0 COMMENT '学分',
    hours       INT                   DEFAULT 32 COMMENT '学时',
    course_type VARCHAR(10)           DEFAULT '必修' COMMENT '必修/选修/实验',
    status      TINYINT      NOT NULL DEFAULT 1,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_course_no (course_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='课程表';

-- 教学班表（一门课 + 一位教师 + 一学期）
CREATE TABLE IF NOT EXISTS biz_class (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    class_no    VARCHAR(30) NOT NULL COMMENT '教学班号',
    class_name  VARCHAR(80)          DEFAULT NULL COMMENT '教学班名',
    course_id   BIGINT      NOT NULL COMMENT '课程id',
    teacher_id  BIGINT      NOT NULL COMMENT '教师id',
    term        VARCHAR(20)          DEFAULT NULL COMMENT '学期，如 2026-2027-1',
    capacity    INT                  DEFAULT 60 COMMENT '容量',
    status      TINYINT     NOT NULL DEFAULT 1,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_class_no (class_no),
    KEY idx_teacher (teacher_id),
    KEY idx_course (course_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='教学班表';

-- 成绩表（一名学生在一个教学班的四分项成绩）
CREATE TABLE IF NOT EXISTS biz_score (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    student_id      BIGINT        NOT NULL,
    class_id        BIGINT        NOT NULL,
    ordinary        DECIMAL(5,1)           DEFAULT NULL COMMENT '平时成绩(NULL未录)',
    mid             DECIMAL(5,1)           DEFAULT NULL COMMENT '期中成绩',
    experiment      DECIMAL(5,1)           DEFAULT NULL COMMENT '实验成绩',
    final_exam      DECIMAL(5,1)           DEFAULT NULL COMMENT '期末成绩',
    total           DECIMAL(5,1)           DEFAULT NULL COMMENT '综合成绩',
    grade_level     CHAR(2)                DEFAULT NULL COMMENT 'A/B/C/D/F',
    status          TINYINT       NOT NULL DEFAULT 0 COMMENT '0草稿 1已发布',
    publish_time    DATETIME               DEFAULT NULL,
    ordinary_time   DATETIME               DEFAULT NULL,
    mid_time        DATETIME               DEFAULT NULL,
    experiment_time DATETIME               DEFAULT NULL,
    final_time      DATETIME               DEFAULT NULL,
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_stu_class (student_id, class_id),
    KEY idx_class (class_id),
    KEY idx_student (student_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='成绩表';

-- 异步任务表（CSV 导入等，沿用实验二 BizTask 思想）
CREATE TABLE IF NOT EXISTS biz_task (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    task_type   VARCHAR(30)           DEFAULT NULL COMMENT 'SCORE_IMPORT...',
    task_name   VARCHAR(100)          DEFAULT NULL,
    status      VARCHAR(10)           DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCESS/FAILED',
    progress    INT                   DEFAULT 0 COMMENT '0-100',
    total_rows  INT                   DEFAULT 0,
    ok_rows     INT                   DEFAULT 0,
    fail_rows   INT                   DEFAULT 0,
    result_msg  VARCHAR(500)          DEFAULT NULL COMMENT '失败明细摘要',
    creator     VARCHAR(50)           DEFAULT NULL COMMENT '发起人用户名',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finish_time DATETIME              DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_status (status),
    KEY idx_creator (creator)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='异步任务表';

-- ---------------- 特色功能新增两表 ----------------

-- 站内通知表
CREATE TABLE IF NOT EXISTS sys_notification (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL COMMENT '接收者',
    title       VARCHAR(100) NOT NULL,
    content     VARCHAR(500)          DEFAULT NULL,
    notify_type VARCHAR(10)           DEFAULT 'INFO' COMMENT 'INFO/WARN/SUCCESS',
    biz_type    VARCHAR(30)           DEFAULT NULL COMMENT 'SCORE_PUBLISH/TASK_FINISH/WARNING',
    biz_id      BIGINT                DEFAULT NULL COMMENT '关联业务id（防重发依据）',
    is_read     TINYINT      NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_user_read (user_id, is_read)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='站内通知表';

-- 记住我 token 表（只存哈希，不存原 token）
CREATE TABLE IF NOT EXISTS sys_remember_me (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    token_hash  CHAR(64)    NOT NULL COMMENT 'SHA-256(token) hex',
    user_id     BIGINT      NOT NULL,
    expires_at  DATETIME    NOT NULL,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_token (token_hash)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='记住我令牌表';
