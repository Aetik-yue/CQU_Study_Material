-- ============================================================
-- gradecloud_auth 种子数据（M1.2，幂等可重复执行）
-- ============================================================
-- 约定：
-- 1. 全部 INSERT IGNORE + 固定主键，配合 spring.sql.init.mode=always
--    每次启动重复执行不会重复插入（附录A 坑 5）；
-- 2. 密码列先插占位标记 NEED_PBKDF2_INIT，真实 PBKDF2 哈希由
--    config/DbSeedRunner 在应用启动最后一步回填（哈希不进 SQL）；
-- 3. 本文件由 test/gen-data-sql.mjs 确定性生成（无随机数），
--    重新生成执行：node test/gen-data-sql.mjs；
-- 4. biz_score 四分项 + 总分按权重 20/20/20/40 预先算好，
--    每班含 2-3 个不及格样本，支撑预警/排名/统计演示。
-- ============================================================

-- ========== RBAC 账号与角色 ==========
-- 三个演示账号：admin/Admin@123、t001/Teacher@123、s001/Student@123（密码由 DbSeedRunner 回填）
INSERT IGNORE INTO sys_user (id, username, password, real_name, email, phone, status, last_login_at, created_at, updated_at) VALUES
(1, 'admin', 'NEED_PBKDF2_INIT', '系统管理员', 'admin@cqu.edu.cn', '023-60001001', 1, '2025-01-16 08:30:00', '2024-08-20 09:00:00', '2025-01-16 08:30:00'),
(2, 't001', 'NEED_PBKDF2_INIT', '张伟', 't001@cqu.edu.cn', '023-60001002', 1, '2025-01-16 08:35:00', '2024-08-20 09:00:00', '2025-01-16 08:35:00'),
(3, 's001', 'NEED_PBKDF2_INIT', '王思远', 's001@cqu.edu.cn', '13800009501', 1, NULL, '2024-08-20 09:00:00', '2024-09-01 10:00:00')
;

-- 三个内置角色：ADMIN(数据范围 ALL) / TEACHER(SELF) / STUDENT(SELF)
INSERT IGNORE INTO sys_role (id, code, name, parent_id, data_scope, status, remark, created_at, updated_at) VALUES
(1, 'ADMIN', '超级管理员', 0, 'ALL', 1, '内置角色：拥有全部权限', '2024-08-20 09:00:00', '2024-08-20 09:00:00'),
(2, 'TEACHER', '教师', 0, 'SELF', 1, '内置角色：教师，数据范围限本人任教', '2024-08-20 09:00:00', '2024-08-20 09:00:00'),
(3, 'STUDENT', '学生', 0, 'SELF', 1, '内置角色：学生，数据范围限本人', '2024-08-20 09:00:00', '2024-08-20 09:00:00')
;

-- 账号-角色绑定：admin->ADMIN、t001->TEACHER、s001->STUDENT
INSERT IGNORE INTO sys_user_role (user_id, role_id) VALUES
(1, 1),
(2, 2),
(3, 3)
;

-- ========== 权限树（20 MENU + 39 OP = 59 条） ==========
INSERT IGNORE INTO sys_permission (id, code, name, type, parent_id, path, icon, sort, status, created_at) VALUES
(1000, '/dashboard', '仪表盘', 'MENU', 0, '/dashboard', 'Odometer', 1, 1, '2024-08-20 09:00:00'),
(1001, '/biz/students', '学生管理', 'MENU', 0, '/biz/students', 'User', 2, 1, '2024-08-20 09:00:00'),
(1002, '/biz/teachers', '教师管理', 'MENU', 0, '/biz/teachers', 'Avatar', 3, 1, '2024-08-20 09:00:00'),
(1003, '/biz/courses', '课程管理', 'MENU', 0, '/biz/courses', 'Reading', 4, 1, '2024-08-20 09:00:00'),
(1004, '/biz/classes', '教学班管理', 'MENU', 0, '/biz/classes', 'School', 5, 1, '2024-08-20 09:00:00'),
(1005, '/biz/selects', '选课管理', 'MENU', 0, '/biz/selects', 'Notebook', 6, 1, '2024-08-20 09:00:00'),
(1006, '/score/center', '成绩中心', 'MENU', 0, '/score/center', 'EditPen', 7, 1, '2024-08-20 09:00:00'),
(1007, '/stats/analysis', '成绩分析', 'MENU', 0, '/stats/analysis', 'TrendCharts', 8, 1, '2024-08-20 09:00:00'),
(1008, '/stats/warnings', '学业预警', 'MENU', 0, '/stats/warnings', 'Warning', 9, 1, '2024-08-20 09:00:00'),
(1009, '/rank/gpa', 'GPA 排名', 'MENU', 0, '/rank/gpa', 'TrophyBase', 10, 1, '2024-08-20 09:00:00'),
(1010, '/notify/center', '通知中心', 'MENU', 0, '/notify/center', 'Bell', 11, 1, '2024-08-20 09:00:00'),
(1011, '/mine/scores', '我的成绩', 'MENU', 0, '/mine/scores', 'Document', 12, 1, '2024-08-20 09:00:00'),
(1012, '/mine/select', '我要选课', 'MENU', 0, '/mine/select', 'CircleCheck', 13, 1, '2024-08-20 09:00:00'),
(1013, '/profile', '个人中心', 'MENU', 0, '/profile', 'Postcard', 14, 1, '2024-08-20 09:00:00'),
(1014, '/rbac/users', '用户管理', 'MENU', 0, '/rbac/users', 'UserFilled', 15, 1, '2024-08-20 09:00:00'),
(1015, '/rbac/roles', '角色管理', 'MENU', 0, '/rbac/roles', 'Key', 16, 1, '2024-08-20 09:00:00'),
(1016, '/rbac/permissions', '权限管理', 'MENU', 0, '/rbac/permissions', 'Lock', 17, 1, '2024-08-20 09:00:00'),
(1017, '/rbac/resources', '资源管理', 'MENU', 0, '/rbac/resources', 'Link', 18, 1, '2024-08-20 09:00:00'),
(1018, '/rbac/audits', '审计日志', 'MENU', 0, '/rbac/audits', 'List', 19, 1, '2024-08-20 09:00:00'),
(1019, '/rbac/tasks', '异步任务', 'MENU', 0, '/rbac/tasks', 'Timer', 20, 1, '2024-08-20 09:00:00'),
(2000, 'dashboard:view', '查看仪表盘', 'OP', 1000, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2001, 'rbac:metrics', '查看系统指标', 'OP', 1000, NULL, NULL, 2, 1, '2024-08-20 09:00:00'),
(2002, 'student:list', '学生查询', 'OP', 1001, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2003, 'student:create', '学生新增', 'OP', 1001, NULL, NULL, 2, 1, '2024-08-20 09:00:00'),
(2004, 'student:update', '学生修改', 'OP', 1001, NULL, NULL, 3, 1, '2024-08-20 09:00:00'),
(2005, 'student:delete', '学生删除', 'OP', 1001, NULL, NULL, 4, 1, '2024-08-20 09:00:00'),
(2006, 'teacher:list', '教师查询', 'OP', 1002, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2007, 'teacher:create', '教师新增', 'OP', 1002, NULL, NULL, 2, 1, '2024-08-20 09:00:00'),
(2008, 'teacher:update', '教师修改', 'OP', 1002, NULL, NULL, 3, 1, '2024-08-20 09:00:00'),
(2009, 'teacher:delete', '教师删除', 'OP', 1002, NULL, NULL, 4, 1, '2024-08-20 09:00:00'),
(2010, 'course:list', '课程查询', 'OP', 1003, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2011, 'course:create', '课程新增', 'OP', 1003, NULL, NULL, 2, 1, '2024-08-20 09:00:00'),
(2012, 'course:update', '课程修改', 'OP', 1003, NULL, NULL, 3, 1, '2024-08-20 09:00:00'),
(2013, 'course:delete', '课程删除', 'OP', 1003, NULL, NULL, 4, 1, '2024-08-20 09:00:00'),
(2014, 'class:list', '教学班查询', 'OP', 1004, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2015, 'class:create', '教学班新增', 'OP', 1004, NULL, NULL, 2, 1, '2024-08-20 09:00:00'),
(2016, 'class:update', '教学班修改', 'OP', 1004, NULL, NULL, 3, 1, '2024-08-20 09:00:00'),
(2017, 'class:delete', '教学班删除', 'OP', 1004, NULL, NULL, 4, 1, '2024-08-20 09:00:00'),
(2018, 'select:list', '选课记录查询', 'OP', 1005, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2019, 'select:select', '选课', 'OP', 1005, NULL, NULL, 2, 1, '2024-08-20 09:00:00'),
(2020, 'select:drop', '退课', 'OP', 1005, NULL, NULL, 3, 1, '2024-08-20 09:00:00'),
(2021, 'score:list', '成绩查询', 'OP', 1006, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2022, 'score:edit', '成绩录入', 'OP', 1006, NULL, NULL, 2, 1, '2024-08-20 09:00:00'),
(2023, 'score:generate', '成绩模拟生成', 'OP', 1006, NULL, NULL, 3, 1, '2024-08-20 09:00:00'),
(2024, 'score:publish', '成绩发布', 'OP', 1006, NULL, NULL, 4, 1, '2024-08-20 09:00:00'),
(2025, 'score:import', '成绩导入', 'OP', 1006, NULL, NULL, 5, 1, '2024-08-20 09:00:00'),
(2026, 'stats:view', '统计查看', 'OP', 1007, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2027, 'warn:view', '预警查看', 'OP', 1008, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2028, 'warn:handle', '预警处理', 'OP', 1008, NULL, NULL, 2, 1, '2024-08-20 09:00:00'),
(2029, 'rank:view', '排名查看', 'OP', 1009, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2031, 'notify:view', '通知查看', 'OP', 1010, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2030, 'my:score', '我的成绩查看', 'OP', 1011, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2032, 'profile:view', '个人中心查看', 'OP', 1013, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2033, 'rbac:user', '用户管理操作', 'OP', 1014, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2034, 'rbac:role', '角色管理操作', 'OP', 1015, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2035, 'rbac:perm', '权限管理操作', 'OP', 1016, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2036, 'rbac:res', '资源管理操作', 'OP', 1017, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2037, 'rbac:audit', '审计查看', 'OP', 1018, NULL, NULL, 1, 1, '2024-08-20 09:00:00'),
(2038, 'rbac:task', '任务查看', 'OP', 1019, NULL, NULL, 1, 1, '2024-08-20 09:00:00')
;

-- ========== 角色-权限绑定（ADMIN 59 全量 / TEACHER 29 只读名册 / STUDENT 13） ==========
-- TEACHER 仅名册 :list 只读码，名册写操作仅 ADMIN（plan §5.1 新版口径，评审整改 B1）
-- STUDENT 不绑定 rank:view（班级排名仅 TEACHER/ADMIN），学生 GPA 名次走 my:score
INSERT IGNORE INTO sys_role_permission (role_id, permission_id) VALUES
(1, 1000),
(1, 1001),
(1, 1002),
(1, 1003),
(1, 1004),
(1, 1005),
(1, 1006),
(1, 1007),
(1, 1008),
(1, 1009),
(1, 1010),
(1, 1011),
(1, 1012),
(1, 1013),
(1, 1014),
(1, 1015),
(1, 1016),
(1, 1017),
(1, 1018),
(1, 1019),
(1, 2000),
(1, 2001),
(1, 2002),
(1, 2003),
(1, 2004),
(1, 2005),
(1, 2006),
(1, 2007),
(1, 2008),
(1, 2009),
(1, 2010),
(1, 2011),
(1, 2012),
(1, 2013),
(1, 2014),
(1, 2015),
(1, 2016),
(1, 2017),
(1, 2018),
(1, 2019),
(1, 2020),
(1, 2021),
(1, 2022),
(1, 2023),
(1, 2024),
(1, 2025),
(1, 2026),
(1, 2027),
(1, 2028),
(1, 2029),
(1, 2031),
(1, 2030),
(1, 2032),
(1, 2033),
(1, 2034),
(1, 2035),
(1, 2036),
(1, 2037),
(1, 2038),
(2, 1000),
(2, 1001),
(2, 1002),
(2, 1003),
(2, 1004),
(2, 1005),
(2, 1006),
(2, 1007),
(2, 1008),
(2, 1009),
(2, 1010),
(2, 1013),
(2, 2000),
(2, 2002),
(2, 2006),
(2, 2010),
(2, 2014),
(2, 2018),
(2, 2021),
(2, 2022),
(2, 2023),
(2, 2024),
(2, 2025),
(2, 2026),
(2, 2027),
(2, 2028),
(2, 2029),
(2, 2031),
(2, 2032),
(2, 2038),
(3, 1000),
(3, 1009),
(3, 1010),
(3, 1011),
(3, 1012),
(3, 1013),
(3, 2000),
(3, 2018),
(3, 2019),
(3, 2020),
(3, 2030),
(3, 2031),
(3, 2032)
;


-- 新增微服务治理中心 MENU 权限（仅 ADMIN）
INSERT IGNORE INTO sys_permission (id, code, name, type, parent_id, path, icon, sort, status, created_at) VALUES
(1020, '/ops/governance', '微服务治理', 'MENU', 0, '/ops/governance', 'Monitor', 21, 1, '2024-08-20 09:00:00');
INSERT IGNORE INTO sys_role_permission (role_id, permission_id) VALUES (1, 1020);

-- 3 条通知样例（s001 两条未读+已读混合、t001 一条未读）
-- 已读行（is_read=1）read_at = created_at + 5 分钟，未读行 read_at 为 NULL（与 schema.sql 列注释口径一致）
INSERT IGNORE INTO sys_notification (id, user_id, title, content, type, is_read, read_at, created_at) VALUES
(1, 3, '成绩发布通知', '《数据结构》教学班 CL240101 成绩已发布，请前往“我的成绩”查看名次。', 'SCORE', 0, NULL, '2025-01-15 18:05:00'),
(2, 3, '选课成功通知', '您已成功选修《人工智能导论》教学班 CL240202，本学期共选修 3 门课程。', 'SYSTEM', 1, '2024-09-03 09:35:00', '2024-09-03 09:30:00'),
(3, 2, '导入任务完成', '教学班 CL240101 成绩导入任务已完成：成功 15 条，失败 0 条。', 'TASK', 0, NULL, '2025-01-15 17:20:00')
;

