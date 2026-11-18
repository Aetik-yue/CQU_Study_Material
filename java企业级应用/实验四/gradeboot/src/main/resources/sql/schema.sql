-- ============================================================
-- gradeboot_db 建表脚本（M1.1，幂等可重复执行）
-- ============================================================
-- 约定：
-- 1. 全部 CREATE TABLE IF NOT EXISTS + INSERT IGNORE 数据脚本配合
--    spring.sql.init.mode=always，每次启动重复执行不报错（附录A 坑 5）；
-- 2. 建库（CREATE DATABASE）不放在本文件，由 run.bat / smoke-backend.bat
--    的 mysql 客户端负责，datasource 连不上库时 Boot 起不来；
-- 3. 引擎 InnoDB、字符集 utf8mb4（emoji 与生僻字安全）；
-- 4. 列名已避开 MySQL 8 保留字（rank / groups / system 等），
--    若后续必须使用请加反引号；
-- 5. 表间关联为逻辑外键（应用层维护完整性），不建物理 FOREIGN KEY，
--    便于种子数据灌入与后续结构演进；
-- 6. 状态约定：用户/角色/学生/教学班 status 1 启用 0 禁用；
--    成绩 status 0 草稿 1 已发布；token revoked 0 有效 1 吊销；
--    预警 status NEW/READ/RESOLVED；通知 is_read 0 未读 1 已读。
-- 7. 列演进约定：本脚本仅 CREATE TABLE IF NOT EXISTS，对已存在的旧库不补新列
--    （无自动列迁移）——schema 加列后，旧库必须 DROP DATABASE gradeboot_db
--    重建，让新列随建表生效；教学场景约定不做 ALTER 迁移。
-- ============================================================

-- ========== RBAC 七表（沿用实验二/三结构） ==========

-- 1. 系统用户表
CREATE TABLE IF NOT EXISTS sys_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    username      VARCHAR(50)  NOT NULL                COMMENT '登录名，唯一',
    password      VARCHAR(128) NOT NULL                COMMENT 'PBKDF2 哈希，格式 saltHex:hashHex；种子数据先插占位 NEED_PBKDF2_INIT，由 DbSeedRunner 启动时回填',
    real_name     VARCHAR(50)  NULL                    COMMENT '真实姓名',
    email         VARCHAR(100) NULL                    COMMENT '电子邮箱',
    phone         VARCHAR(20)  NULL                    COMMENT '手机号',
    status        TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 启用 0 禁用',
    last_login_at DATETIME     NULL                    COMMENT '最后登录时间',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME     NULL                    COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户表';

-- 2. 角色表（ADMIN/TEACHER/STUDENT 为内置角色，禁止删除）
CREATE TABLE IF NOT EXISTS sys_role (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    code       VARCHAR(30)  NOT NULL                COMMENT '角色码，唯一，如 ADMIN/TEACHER/STUDENT',
    name       VARCHAR(50)  NOT NULL                COMMENT '角色名称',
    parent_id  BIGINT       NOT NULL DEFAULT 0      COMMENT '父角色 id，0 表示根（角色继承链）',
    data_scope VARCHAR(10)  NOT NULL DEFAULT 'SELF' COMMENT '数据权限范围：ALL 全部 / SELF 仅本人相关 / NONE 仅登录无业务数据（M2 LoginUser.dataScope 枚举口径）',
    status     TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 启用 0 禁用',
    remark     VARCHAR(200) NULL                    COMMENT '备注',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME     NULL                    COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统角色表';

-- 3. 权限表（树形：MENU 菜单 + OP 操作码两级）
CREATE TABLE IF NOT EXISTS sys_permission (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    code       VARCHAR(50)  NOT NULL                COMMENT '权限码，唯一；MENU 为前端路由 path，OP 为 模块:操作 格式（如 score:edit）',
    name       VARCHAR(50)  NOT NULL                COMMENT '权限名称',
    type       VARCHAR(10)  NOT NULL                COMMENT '类型：MENU 菜单 / OP 操作',
    parent_id  BIGINT       NOT NULL DEFAULT 0      COMMENT '父权限 id，MENU 的父为 0（根），OP 挂在对应 MENU 下',
    path       VARCHAR(100) NULL                    COMMENT '前端路由 path（仅 MENU 有值，如 /score/center）',
    icon       VARCHAR(50)  NULL                    COMMENT '菜单图标名（仅 MENU）',
    sort       INT          NOT NULL DEFAULT 0      COMMENT '排序号，越小越靠前',
    status     TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 启用 0 禁用',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_code (code),
    KEY idx_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统权限表（MENU 菜单 + OP 操作码）';

-- 4. 接口资源表（URL 级资源登记，供拦截器映射权限码）
CREATE TABLE IF NOT EXISTS sys_resource (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    code       VARCHAR(50)  NOT NULL                COMMENT '资源码，唯一',
    name       VARCHAR(50)  NOT NULL                COMMENT '资源名称',
    url        VARCHAR(200) NOT NULL                COMMENT '接口地址，支持 /api/scores/** 通配',
    method     VARCHAR(10)  NULL                    COMMENT 'HTTP 方法：GET/POST/PUT/DELETE，空表示不限',
    status     TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 启用 0 禁用',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统接口资源表';

-- 5. 用户-角色关联表（复合主键，无单独自增 id）
CREATE TABLE IF NOT EXISTS sys_user_role (
    user_id BIGINT NOT NULL COMMENT '用户 id，逻辑外键 sys_user.id',
    role_id BIGINT NOT NULL COMMENT '角色 id，逻辑外键 sys_role.id',
    PRIMARY KEY (user_id, role_id),
    KEY idx_role (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户-角色关联表';

-- 6. 角色-权限关联表（复合主键，无单独自增 id）
CREATE TABLE IF NOT EXISTS sys_role_permission (
    role_id       BIGINT NOT NULL COMMENT '角色 id，逻辑外键 sys_role.id',
    permission_id BIGINT NOT NULL COMMENT '权限 id，逻辑外键 sys_permission.id',
    PRIMARY KEY (role_id, permission_id),
    KEY idx_perm (permission_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色-权限关联表';

-- 7. 审计日志表（异步落库，业务写操作与鉴权失败均留痕）
CREATE TABLE IF NOT EXISTS sys_audit_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    user_id     BIGINT       NULL                    COMMENT '操作用户 id（匿名请求为 NULL）',
    username    VARCHAR(50)  NULL                    COMMENT '操作用户登录名（冗余，防用户删除后无法追溯）',
    module      VARCHAR(30)  NOT NULL                COMMENT '业务模块，如 score/rbac/biz',
    operation   VARCHAR(50)  NOT NULL                COMMENT '操作名，如 publish/login',
    target      VARCHAR(100) NULL                    COMMENT '操作对象标识，如 classId=1',
    result      TINYINT      NOT NULL DEFAULT 1      COMMENT '结果：1 成功 0 失败',
    error_msg   VARCHAR(500) NULL                    COMMENT '失败原因摘要',
    ip          VARCHAR(45)  NULL                    COMMENT '客户端 IP（兼容 IPv6 的 45 长度）',
    duration_ms INT          NULL                    COMMENT '耗时（毫秒）',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_created (created_at),
    KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统审计日志表';

-- ========== 新增三表 ==========

-- 8. 登录令牌表（refresh token 持久化，只存 SHA-256 哈希不存原文）
CREATE TABLE IF NOT EXISTS sys_login_token (
    id         BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    user_id    BIGINT   NOT NULL                COMMENT '用户 id，逻辑外键 sys_user.id',
    token_hash CHAR(64) NOT NULL                COMMENT 'refresh token 的 SHA-256 十六进制哈希（64 位定长），唯一',
    expires_at DATETIME NOT NULL                COMMENT '过期时间',
    revoked    TINYINT  NOT NULL DEFAULT 0      COMMENT '是否吊销：0 有效 1 已吊销（轮换/登出后置 1）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '签发时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_token_hash (token_hash),
    KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录令牌表（refresh token）';

-- 9. 站内通知表（成绩发布/导入完成/预警生成等事件落库 + SSE 推送）
CREATE TABLE IF NOT EXISTS sys_notification (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    user_id    BIGINT       NOT NULL                COMMENT '接收用户 id，逻辑外键 sys_user.id',
    title      VARCHAR(100) NOT NULL                COMMENT '通知标题',
    content    VARCHAR(500) NULL                    COMMENT '通知内容',
    type       VARCHAR(10)  NOT NULL DEFAULT 'SYSTEM' COMMENT '类型：SCORE 成绩 / TASK 任务 / WARN 预警 / SYSTEM 系统',
    is_read    TINYINT      NOT NULL DEFAULT 0      COMMENT '是否已读：0 未读 1 已读',
    read_at    DATETIME     NULL                    COMMENT '已读时间（is_read 置 1 时的状态流转时间，未读为 NULL）',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_user_read (user_id, is_read)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内通知表';

-- 10. 学业预警表（成绩发布事件触发 WarningEvaluator 生成快照）
CREATE TABLE IF NOT EXISTS biz_warning (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    student_id   BIGINT       NOT NULL                COMMENT '学生 id，逻辑外键 biz_student.id',
    class_id     BIGINT       NULL                    COMMENT '教学班 id（单科不及格预警时有值）',
    course_id    BIGINT       NULL                    COMMENT '课程 id（单科不及格预警时有值）',
    warning_type VARCHAR(20)  NOT NULL                COMMENT '预警类型：COURSE_FAIL 单科不及格 / GPA_LOW 绩点过低',
    level        VARCHAR(10)  NOT NULL                COMMENT '预警级别：HIGH / MID / LOW',
    content      VARCHAR(200) NULL                    COMMENT '预警说明',
    status       VARCHAR(10)  NOT NULL DEFAULT 'NEW'  COMMENT '处理状态：NEW 未处理 / READ 已读 / RESOLVED 已解决',
    handled_at   DATETIME     NULL                    COMMENT '处理时间（status 流转为 READ/RESOLVED 时的状态流转时间，未处理为 NULL）',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
    PRIMARY KEY (id),
    KEY idx_student (student_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学业预警表';

-- ========== 业务六表（沿用实验三结构） ==========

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

-- 15. 成绩表（学生 x 教学班 唯一；四分项 + 加权总分 + 等级）
CREATE TABLE IF NOT EXISTS biz_score (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    student_id    BIGINT        NOT NULL                COMMENT '学生 id，逻辑外键 biz_student.id',
    class_id      BIGINT        NOT NULL                COMMENT '教学班 id，逻辑外键 biz_class.id',
    ordinary      DECIMAL(5,1)  NULL                    COMMENT '平时成绩（0-100，可空）',
    mid_term      DECIMAL(5,1)  NULL                    COMMENT '期中成绩（0-100，可空）',
    experiment    DECIMAL(5,1)  NULL                    COMMENT '实验成绩（0-100，可空）',
    final_exam    DECIMAL(5,1)  NULL                    COMMENT '期末成绩（0-100，可空）',
    total         DECIMAL(5,1)  NULL                    COMMENT '总成绩 = 权重加权（默认 20/20/20/40），可空（未录完不计）',
    grade         VARCHAR(2)    NULL                    COMMENT '等级：A(>=90) B(80-89) C(70-79) D(60-69) F(<60)',
    status        TINYINT       NOT NULL DEFAULT 0      COMMENT '状态：0 草稿 1 已发布（发布后学生才可见）',
    published_at  DATETIME      NULL                    COMMENT '发布时间',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME      NULL                    COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sc (student_id, class_id),
    KEY idx_class (class_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成绩表';

-- 16. 异步任务表（Excel 导入等任务的进度与结果）
CREATE TABLE IF NOT EXISTS biz_task (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
    task_no        VARCHAR(32)  NOT NULL                COMMENT '任务编号，唯一，如 T20250110100000A1B2',
    task_type      VARCHAR(20)  NOT NULL                COMMENT '任务类型，如 SCORE_IMPORT 成绩导入',
    status         VARCHAR(10)  NOT NULL DEFAULT 'QUEUED' COMMENT '状态机：QUEUED 排队 / RUNNING 执行中 / SUCCESS 成功 / FAILED 失败 / CANCELLED 已取消（协作式取消终态，M6 启用）',
    progress       INT          NOT NULL DEFAULT 0      COMMENT '完成百分比 0-100（每 10 行刷新，协作式取消时冻结在取消点）',
    total          INT          NOT NULL DEFAULT 0      COMMENT '总行数',
    success_count  INT          NOT NULL DEFAULT 0      COMMENT '成功条数',
    failed_count   INT          NOT NULL DEFAULT 0      COMMENT '失败条数',
    result_summary VARCHAR(500) NULL                    COMMENT '结果摘要（含失败明细前 5 条）',
    operator_id    BIGINT       NULL                    COMMENT '发起人用户 id，逻辑外键 sys_user.id',
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    finished_at    DATETIME     NULL                    COMMENT '完成时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_no (task_no),
    KEY idx_operator (operator_id),
    KEY idx_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='异步任务表';
