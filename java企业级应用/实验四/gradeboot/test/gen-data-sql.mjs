// ============================================================
// gen-data-sql.mjs - M1.2 种子数据生成脚本（确定性，无随机数）
// 用法: node test/gen-data-sql.mjs
// 输出: src/main/resources/sql/data.sql（UTF-8 覆盖写入）
//
// 设计说明:
// - 全部 INSERT IGNORE + 固定主键 -> sql.init.mode=always 每次启动重复执行幂等
// - 密码列只插占位标记 NEED_PBKDF2_INIT，真实 PBKDF2 哈希由
//   config/DbSeedRunner 在应用启动时回填（哈希不进 SQL，附录 M1.2）
// - biz_score 90 行：30 名学生 x 每人选 3 个教学班（轮转分配，无随机），
//   四分项 + 总分按权重 20/20/20/40 预先算好，每班 2-3 个不及格样本；
//   其中实验课班 CL240203（class 6）保留最后 5 行草稿（status=0、
//   published_at=NULL）演示"录入中待发布"，其余 85 行已发布
// - 草稿样本取舍：CL240203 的 5 行草稿刻意放在 t002（无登录账号）任教班，
//   避免破坏 t001 班级排名/大屏首开数据完整性（t001 任教班保持全量已发布）；
//   "教师查看草稿→发布"动线在演示时由教师现场生成，不做种子
// - 预警 3 条：CL240101 最差两名不及格（COURSE_FAIL/HIGH）+
//   student 29 GPA 低于 2.0 样本（GPA_LOW/MID）
// - SQL 字符串内容禁止出现单引号与分号（Spring ScriptUtils 按分号切分）
// ============================================================
import { writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const OUT = join(ROOT, 'src', 'main', 'resources', 'sql', 'data.sql');

// ---------- 通用常量 ----------
const T0 = '2024-08-20 09:00:00';   // RBAC 种子公共时间
const T_STU = '2024-09-01 10:00:00'; // 学生/教师公共时间
const T_SCORE_CREATE = '2024-09-02 09:00:00'; // 成绩创建时间
const T_PUBLISH = '2025-01-15 18:00:00';      // 成绩发布时间（term 2024-2025-1 期末后）
const MARK = 'NEED_PBKDF2_INIT';    // 密码占位标记（DbSeedRunner 识别）

// ---------- 1. 账号 ----------
const users = [
  [1, 'admin', MARK, '系统管理员', 'admin@cqu.edu.cn', '023-60001001', 1, '2025-01-16 08:30:00', T0, '2025-01-16 08:30:00'],
  [2, 't001', MARK, '张伟', 't001@cqu.edu.cn', '023-60001002', 1, '2025-01-16 08:35:00', T0, '2025-01-16 08:35:00'],
  [3, 's001', MARK, '王思远', 's001@cqu.edu.cn', '13800009501', 1, null, T0, '2024-09-01 10:00:00'],
];

// ---------- 2. 角色 ----------
const roles = [
  [1, 'ADMIN', '超级管理员', 0, 'ALL', 1, '内置角色：拥有全部权限'],
  [2, 'TEACHER', '教师', 0, 'SELF', 1, '内置角色：教师，数据范围限本人任教'],
  [3, 'STUDENT', '学生', 0, 'SELF', 1, '内置角色：学生，数据范围限本人'],
];
const userRoles = [[1, 1], [2, 2], [3, 3]];

// ---------- 3. 权限树：20 个 MENU（id 1000-1019）+ 39 个 OP（id 2000-2038） ----------
// MENU: [id, code(path), name, icon, sort]
const menus = [
  [1000, '/dashboard', '仪表盘', 'Odometer', 1],
  [1001, '/biz/students', '学生管理', 'User', 2],
  [1002, '/biz/teachers', '教师管理', 'Avatar', 3],
  [1003, '/biz/courses', '课程管理', 'Reading', 4],
  [1004, '/biz/classes', '教学班管理', 'School', 5],
  [1005, '/biz/selects', '选课管理', 'Notebook', 6],
  [1006, '/score/center', '成绩中心', 'EditPen', 7],
  [1007, '/stats/analysis', '成绩分析', 'TrendCharts', 8],
  [1008, '/stats/warnings', '学业预警', 'Warning', 9],
  [1009, '/rank/gpa', 'GPA 排名', 'TrophyBase', 10],
  [1010, '/notify/center', '通知中心', 'Bell', 11],
  [1011, '/mine/scores', '我的成绩', 'Document', 12],
  [1012, '/mine/select', '我要选课', 'CircleCheck', 13],
  [1013, '/profile', '个人中心', 'Postcard', 14],
  [1014, '/rbac/users', '用户管理', 'UserFilled', 15],
  [1015, '/rbac/roles', '角色管理', 'Key', 16],
  [1016, '/rbac/permissions', '权限管理', 'Lock', 17],
  [1017, '/rbac/resources', '资源管理', 'Link', 18],
  [1018, '/rbac/audits', '审计日志', 'List', 19],
  [1019, '/rbac/tasks', '异步任务', 'Timer', 20],
];
// OP: [id, code, name, parentMenuId, sort]，OP 的 path/icon 为 NULL
const ops = [
  // /dashboard 下
  [2000, 'dashboard:view', '查看仪表盘', 1000, 1],
  [2001, 'rbac:metrics', '查看系统指标', 1000, 2],
  // /biz/students 下
  [2002, 'student:list', '学生查询', 1001, 1],
  [2003, 'student:create', '学生新增', 1001, 2],
  [2004, 'student:update', '学生修改', 1001, 3],
  [2005, 'student:delete', '学生删除', 1001, 4],
  // /biz/teachers 下
  [2006, 'teacher:list', '教师查询', 1002, 1],
  [2007, 'teacher:create', '教师新增', 1002, 2],
  [2008, 'teacher:update', '教师修改', 1002, 3],
  [2009, 'teacher:delete', '教师删除', 1002, 4],
  // /biz/courses 下
  [2010, 'course:list', '课程查询', 1003, 1],
  [2011, 'course:create', '课程新增', 1003, 2],
  [2012, 'course:update', '课程修改', 1003, 3],
  [2013, 'course:delete', '课程删除', 1003, 4],
  // /biz/classes 下
  [2014, 'class:list', '教学班查询', 1004, 1],
  [2015, 'class:create', '教学班新增', 1004, 2],
  [2016, 'class:update', '教学班修改', 1004, 3],
  [2017, 'class:delete', '教学班删除', 1004, 4],
  // /biz/selects 下
  [2018, 'select:list', '选课记录查询', 1005, 1],
  [2019, 'select:select', '选课', 1005, 2],
  [2020, 'select:drop', '退课', 1005, 3],
  // /score/center 下
  [2021, 'score:list', '成绩查询', 1006, 1],
  [2022, 'score:edit', '成绩录入', 1006, 2],
  [2023, 'score:generate', '成绩模拟生成', 1006, 3],
  [2024, 'score:publish', '成绩发布', 1006, 4],
  [2025, 'score:import', '成绩导入', 1006, 5],
  // /stats/analysis 下
  [2026, 'stats:view', '统计查看', 1007, 1],
  // /stats/warnings 下
  [2027, 'warn:view', '预警查看', 1008, 1],
  [2028, 'warn:handle', '预警处理', 1008, 2],
  // /rank/gpa 下
  [2029, 'rank:view', '排名查看', 1009, 1],
  // /notify/center 下
  [2031, 'notify:view', '通知查看', 1010, 1],
  // /mine/scores 下
  [2030, 'my:score', '我的成绩查看', 1011, 1],
  // /profile 下
  [2032, 'profile:view', '个人中心查看', 1013, 1],
  // /rbac/users 下
  [2033, 'rbac:user', '用户管理操作', 1014, 1],
  // /rbac/roles 下
  [2034, 'rbac:role', '角色管理操作', 1015, 1],
  // /rbac/permissions 下
  [2035, 'rbac:perm', '权限管理操作', 1016, 1],
  // /rbac/resources 下
  [2036, 'rbac:res', '资源管理操作', 1017, 1],
  // /rbac/audits 下
  [2037, 'rbac:audit', '审计查看', 1018, 1],
  // /rbac/tasks 下
  [2038, 'rbac:task', '任务查看', 1019, 1],
];
const permissions = [...menus, ...ops]; // 统一为 [id, code, name, type, parentId, path, icon, sort]

// ---------- 4. 角色-权限绑定（用权限码表达，再翻译成 id） ----------
// TEACHER 绑定口径（plan §5.1 新版，评审整改 B1）：名册写操作仅 ADMIN，
// TEACHER 只读名册——仅保留全部 :list 码 + 成绩/统计/预警/排名/选课记录/通知/个人中心/仪表盘
const teacherCodes = [
  '/dashboard', '/biz/students', '/biz/teachers', '/biz/courses', '/biz/classes', '/biz/selects',
  '/score/center', '/stats/analysis', '/stats/warnings', '/rank/gpa', '/notify/center', '/profile',
  'dashboard:view', 'student:list',
  'teacher:list',
  'course:list',
  'class:list',
  'select:list',
  'score:list', 'score:edit', 'score:generate', 'score:publish', 'score:import',
  'stats:view', 'warn:view', 'warn:handle', 'rank:view', 'notify:view', 'profile:view',
  'rbac:task', // 教师本人任务可见（M6 导入进度轮询；plan §5.1 /api/tasks TEACHER/ADMIN，收尾清理补回）
];
const studentCodes = [
  '/dashboard', '/rank/gpa', '/notify/center', '/mine/scores', '/mine/select', '/profile',
  'dashboard:view', 'select:list', 'select:select', 'select:drop',
  'my:score', 'notify:view', 'profile:view',
];
// 注意：rank:view 不授予 STUDENT——plan §5.1 中 /api/rank/class/{id}（班级排名）
// 仅 TEACHER/ADMIN 可见；学生本人的 GPA 名次走 my:score（STUDENT 已绑定）。
// 放开该绑定属越权回归，smoke-backend.bat step g 有守卫断言盯防。
const codeToId = new Map(permissions.map(p => [p[1], p[0]]));
const rolePermissions = [
  ...permissions.map(p => [1, p[0]]),                                   // ADMIN -> 全部
  ...teacherCodes.map(c => [2, codeToId.get(c)]),                       // TEACHER
  ...studentCodes.map(c => [3, codeToId.get(c)]),                       // STUDENT
];

// ---------- 5. 教师 ----------
const teachers = [
  [1, 'T001', '张伟', '副教授', '计算机学院', 2],
  [2, 'T002', '李芳', '讲师', '软件学院', null],
];

// ---------- 6. 课程（8 门：必修 5 / 选修 2 / 实验 1） ----------
const courses = [
  [1, 'CS101', '程序设计基础', '4.0', 64, 'REQUIRED'],
  [2, 'CS102', '数据结构', '4.0', 64, 'REQUIRED'],
  [3, 'CS103', '数据库原理', '3.5', 56, 'REQUIRED'],
  [4, 'CS104', '计算机网络', '3.5', 56, 'REQUIRED'],
  [5, 'CS105', '操作系统', '3.0', 48, 'REQUIRED'],
  [6, 'CS201', '人工智能导论', '2.0', 32, 'ELECTIVE'],
  [7, 'CS202', 'Web开发技术', '2.5', 40, 'ELECTIVE'],
  [8, 'CS203', '数据库综合实验', '2.0', 32, 'EXPERIMENT'],
];

// ---------- 7. 学生（30 人：计算机2401/2402 各 15 人） ----------
const names = [
  '王思远', '李思颖', '张子豪', '刘雨桐', '陈嘉豪', '林静怡', '黄志强', '赵欣然', '周俊杰', '吴梦琪',
  '徐浩然', '孙悦萱', '马晨曦', '朱婷婷', '胡凯文', '郭颖', '何宇轩', '高心怡', '罗志远', '郑晓彤',
  '梁嘉怡', '谢文博', '宋佳琪', '唐一鸣', '韩雪莹', '冯思远', '曹紫涵', '袁浩宇', '邓诗涵', '彭子墨',
];
const students = names.map((name, idx) => {
  const i = idx + 1;
  const major = i % 5 === 0 ? '软件工程'
    : (i % 7 === 3 ? '人工智能'
      : (i % 9 === 2 ? '数据科学与大数据技术' : '计算机科学与技术'));
  return [
    i,
    // 10 位学号，前缀 20240395（与课程真实学号口径一致）：2024039501 - 2024039530
    `20240395${String(i).padStart(2, '0')}`,
    name,
    i % 2 === 1 ? 1 : 0,                  // 性别 1 男 0 女，男女各 15
    major,
    i <= 15 ? '计算机2401' : '计算机2402', // 行政班各 15 人
    `1380000${String(9500 + i).slice(-4)}`,
    1,
    i === 1 ? 3 : null,                   // 仅 s001(学生1) 绑定账号 id=3
  ];
});

// ---------- 8. 教学班（6 个：每班 1 课 1 师，term 2024-2025-1） ----------
// 元素结构: [id, class_no, name, course_id, teacher_id, capacity]
// 注意：元素不含 term/status/created_at，拼 SQL 行时按下标显式对齐
// INSERT 列序 (id, class_no, name, course_id, teacher_id, term, capacity, status, created_at)，
// 不得用 [...c, ...] 尾部追加（曾因此把 capacity 写进 term 位、term 串写进 capacity 位）
const classes = [
  [1, 'CL240101', '数据结构-01班', 2, 1, 45],
  [2, 'CL240102', '程序设计基础-01班', 1, 2, 50],
  [3, 'CL240103', '数据库原理-01班', 3, 1, 45],
  [4, 'CL240201', '计算机网络-01班', 4, 2, 45],
  [5, 'CL240202', '人工智能导论-01班', 6, 1, 40],
  [6, 'CL240203', '数据库综合实验-01班', 8, 2, 40],
];

// ---------- 9. 成绩（确定性生成 90 行 = 30 生 x 3 班） ----------
// 选课轮转：学生 i 选班 (i-1)%6+1、+2、+4（mod 6），每生恰好 3 班，每班恰好 15 人
const studentClassIds = (i) => {
  const base = (i - 1) % 6;
  return [base, (base + 2) % 6, (base + 4) % 6].map(r => r + 1);
};
// 每班总分模板（升序位次）：A2 / B4 / C4 / D3 / F2，各班数值略有差异
const variants = [
  [94, 91, 88, 85, 83, 81, 78, 76, 74, 72, 69, 66, 62, 57, 48],
  [95, 92, 89, 86, 84, 80, 77, 75, 73, 70, 67, 64, 61, 55, 46],
  [93, 90, 87, 86, 82, 80, 79, 75, 73, 71, 68, 65, 59, 56, 49],
  [96, 91, 88, 87, 84, 82, 78, 76, 74, 70, 68, 66, 63, 59, 51],
  [94, 92, 89, 85, 83, 81, 79, 77, 72, 71, 69, 65, 62, 58, 47],
  [95, 90, 88, 86, 85, 82, 77, 74, 73, 72, 67, 66, 61, 54, 45],
];
// 四分项偏移模板，约束 o1+o2+o3+2*o4=0 -> 总分=模板值（无截断时精确还原）
const patterns = [
  [2, -1, 1, -1],
  [3, 0, -1, -1],
  [1, 2, -3, 0],
  [4, 1, -3, -1],
  [0, 3, -3, 0],
  [5, 2, -7, 0],
  [-1, -2, 3, 0],
  [6, 3, -9, 0],
];
const clamp = (v) => Math.min(100, Math.max(0, v));
const round1 = (v) => Math.round(v * 10) / 10;
const gradeOf = (total) => total >= 90 ? 'A' : total >= 80 ? 'B' : total >= 70 ? 'C' : total >= 60 ? 'D' : 'F';

// 每班学生名单（升序），再按模板位次给分（班级间错位旋转，避免同一学生每班都第一/垫底）
const scores = []; // [id, studentId, classId, ordinary, mid, exp, final, total, grade, status]
let scoreId = 0;
for (let c = 1; c <= 6; c++) {
  const roster = students.filter(s => studentClassIds(s[0]).includes(c)).map(s => s[0]);
  const variant = variants[c - 1];
  roster.forEach((studentId, pos) => {
    const t = variant[(pos + (c - 1) * 3) % 15];
    const [o1, o2, o3, o4] = patterns[(c - 1 + pos) % patterns.length];
    const ordinary = clamp(t + o1);
    const mid = clamp(t + o2);
    const exp = clamp(t + o3);
    const fin = clamp(t + o4);
    const total = round1((ordinary + mid + exp + 2 * fin) / 5);
    scoreId += 1;
    // 草稿样本：实验课班 CL240203（class 6）保留名次靠后的 5 行 status=0，
    // 模拟"教师录入中、待发布"；其余 85 行 status=1 已发布
    const status = (c === 6 && pos >= 10) ? 0 : 1;
    scores.push([scoreId, studentId, c, ordinary, mid, exp, fin, total, gradeOf(total), status]);
  });
}
const DRAFT_COUNT = scores.filter(s => s[9] === 0).length;

// ---------- 10. 通知（3 条） ----------
// 种子元素结构: [id, user_id, title, content, type, is_read, created_at]
// read_at 口径（与 schema.sql sys_notification 列注释一致）：is_read=1 的行
// 补 read_at = created_at + 5 分钟（确定性推导，模拟用户收到通知 5 分钟后点开），
// 未读行 read_at 保持 NULL；INSERT 列序见下方拼装处，read_at 在 created_at 前
const plusMinutes = (ts, min) => {
  const m = ts.match(/^(\d{4})-(\d{2})-(\d{2}) (\d{2}):(\d{2}):(\d{2})$/);
  const d = new Date(Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4], +m[5], +m[6]) + min * 60000);
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getUTCFullYear()}-${p(d.getUTCMonth() + 1)}-${p(d.getUTCDate())} ${p(d.getUTCHours())}:${p(d.getUTCMinutes())}:${p(d.getUTCSeconds())}`;
};
const notifications = [
  [1, 3, '成绩发布通知', '《数据结构》教学班 CL240101 成绩已发布，请前往“我的成绩”查看名次。', 'SCORE', 0, '2025-01-15 18:05:00'],
  [2, 3, '选课成功通知', '您已成功选修《人工智能导论》教学班 CL240202，本学期共选修 3 门课程。', 'SYSTEM', 1, '2024-09-03 09:30:00'],
  [3, 2, '导入任务完成', '教学班 CL240101 成绩导入任务已完成：成功 15 条，失败 0 条。', 'TASK', 0, '2025-01-15 17:20:00'],
].map(([id, uid, title, content, type, isRead, createdAt]) =>
  // 输出行结构: [id, user_id, title, content, type, is_read, read_at, created_at]
  [id, uid, title, content, type, isRead, isRead === 1 ? plusMinutes(createdAt, 5) : null, createdAt]);

// ---------- 11. 预警（3 条：2 条不及格自动取 1 班最差两名 + 1 条 GPA 偏低样本） ----------
const failRowsOfC1 = scores.filter(r => r[2] === 1 && r[7] < 60).sort((a, b) => a[7] - b[7]);
const warnings = failRowsOfC1.slice(0, 2).map((r, idx) => [
  idx + 1, r[1], r[2], 2, 'COURSE_FAIL', 'HIGH',
  `《数据结构》教学班 CL240101 总分 ${r[7].toFixed(1)} 分，低于 60 分，触发不及格预警，请关注。`,
  'NEW', T_PUBLISH,
]);
// GPA 计算口径（与 /api/rank/gpa 一致）：只统计已发布（status=1）成绩，
// 学分绩点加权，映射 90-100→4.0 … <60→0
const gpaOf = (sid) => {
  let credSum = 0, ptsSum = 0;
  scores.filter(s => s[1] === sid && s[9] === 1).forEach(s => {
    const cls = classes.find(c => c[0] === s[2]);
    const credit = parseFloat(courses.find(c => c[0] === cls[3])[3]);
    const t = s[7];
    const gp = t >= 90 ? 4.0 : t >= 85 ? 3.7 : t >= 82 ? 3.3 : t >= 78 ? 3.0 : t >= 75 ? 2.7 : t >= 72 ? 2.3 : t >= 68 ? 2.0 : t >= 64 ? 1.5 : t >= 60 ? 1.0 : 0;
    credSum += credit; ptsSum += gp * credit;
  });
  return ptsSum / credSum;
};
// GPA_LOW 样本：student 29（GPA 1.42 < 2.0 预警线）。class_id/course_id 置 NULL——
// GPA 为跨课程综合指标，不挂单科；content 中的 GPA 值动态取实际计算结果，保证与数据自洽
const GPA_STUDENT_ID = 29;
const GPA_WARN_LINE = '2.0';
const gpaLow = gpaOf(GPA_STUDENT_ID);
warnings.push([
  3, GPA_STUDENT_ID, null, null, 'GPA_LOW', 'MID',
  `GPA ${gpaLow.toFixed(2)} 低于 ${GPA_WARN_LINE} 预警线，请关注学业状态，必要时联系辅导员。`,
  'NEW', T_PUBLISH,
]);

// ---------- SQL 拼装 ----------
const q = (v) => v === null ? 'NULL' : typeof v === 'number' ? String(v) : `'${String(v).replace(/'/g, "''")}'`;
const rows = (vals) => vals.map(r => `(${r.map(q).join(', ')})`).join(',\n');

const sql = [];
sql.push(`-- ============================================================`);
sql.push(`-- gradeboot_db 种子数据（M1.2，幂等可重复执行）`);
sql.push(`-- ============================================================`);
sql.push(`-- 约定：`);
sql.push(`-- 1. 全部 INSERT IGNORE + 固定主键，配合 spring.sql.init.mode=always`);
sql.push(`--    每次启动重复执行不会重复插入（附录A 坑 5）；`);
sql.push(`-- 2. 密码列先插占位标记 NEED_PBKDF2_INIT，真实 PBKDF2 哈希由`);
sql.push(`--    config/DbSeedRunner 在应用启动最后一步回填（哈希不进 SQL）；`);
sql.push(`-- 3. 本文件由 test/gen-data-sql.mjs 确定性生成（无随机数），`);
sql.push(`--    重新生成执行：node test/gen-data-sql.mjs；`);
sql.push(`-- 4. biz_score 四分项 + 总分按权重 20/20/20/40 预先算好，`);
sql.push(`--    每班含 2-3 个不及格样本，支撑预警/排名/统计演示。`);
sql.push(`-- ============================================================`);
sql.push(``);

sql.push(`-- ========== RBAC 账号与角色 ==========`);
sql.push(`-- 三个演示账号：admin/Admin@123、t001/Teacher@123、s001/Student@123（密码由 DbSeedRunner 回填）`);
sql.push(`INSERT IGNORE INTO sys_user (id, username, password, real_name, email, phone, status, last_login_at, created_at, updated_at) VALUES`);
sql.push(rows(users));
sql.push(`;`);
sql.push(``);
sql.push(`-- 三个内置角色：ADMIN(数据范围 ALL) / TEACHER(SELF) / STUDENT(SELF)`);
sql.push(`INSERT IGNORE INTO sys_role (id, code, name, parent_id, data_scope, status, remark, created_at, updated_at) VALUES`);
sql.push(rows(roles.map(r => [...r, T0, T0])));
sql.push(`;`);
sql.push(``);
sql.push(`-- 账号-角色绑定：admin->ADMIN、t001->TEACHER、s001->STUDENT`);
sql.push(`INSERT IGNORE INTO sys_user_role (user_id, role_id) VALUES`);
sql.push(rows(userRoles));
sql.push(`;`);
sql.push(``);

sql.push(`-- ========== 权限树（20 MENU + 39 OP = 59 条） ==========`);
sql.push(`INSERT IGNORE INTO sys_permission (id, code, name, type, parent_id, path, icon, sort, status, created_at) VALUES`);
sql.push(rows(permissions.map(([id, code, name, iconOrParent, sort]) => {
  const isMenu = id < 2000;
  // MENU 元组: [id, code, name, icon, sort] -> parent=0, path=code
  // OP 元组: [id, code, name, parentMenuId, sort] -> parent=parentMenuId, path=NULL
  return isMenu ? [id, code, name, 'MENU', 0, code, iconOrParent, sort, 1, T0]
    : [id, code, name, 'OP', iconOrParent, null, null, sort, 1, T0];
})));
sql.push(`;`);
sql.push(``);

sql.push(`-- ========== 角色-权限绑定（ADMIN 59 全量 / TEACHER 29 只读名册 / STUDENT 13） ==========`);
sql.push(`-- TEACHER 仅名册 :list 只读码，名册写操作仅 ADMIN（plan §5.1 新版口径，评审整改 B1）`);
sql.push(`-- STUDENT 不绑定 rank:view（班级排名仅 TEACHER/ADMIN），学生 GPA 名次走 my:score`);
sql.push(`INSERT IGNORE INTO sys_role_permission (role_id, permission_id) VALUES`);
sql.push(rows(rolePermissions));
sql.push(`;`);
sql.push(``);

sql.push(`-- ========== 业务演示数据 ==========`);
sql.push(`-- 2 名教师（t001 张伟 副教授 已绑定账号2；t002 李芳 讲师）`);
sql.push(`INSERT IGNORE INTO biz_teacher (id, tno, name, title, dept, user_id, created_at, updated_at) VALUES`);
sql.push(rows(teachers.map(t => [...t, T_STU, T_STU])));
sql.push(`;`);
sql.push(``);
sql.push(`-- 8 门课程（必修 5 / 选修 2 / 实验 1，学分 2-4）`);
sql.push(`INSERT IGNORE INTO biz_course (id, cno, name, credit, hours, course_type, created_at) VALUES`);
sql.push(rows(courses.map(c => [...c, T_STU])));
sql.push(`;`);
sql.push(``);
sql.push(`-- 30 名学生（学号 2024039501-2024039530，计算机2401/2402 各 15 人，仅学生1绑定账号 s001）`);
sql.push(`INSERT IGNORE INTO biz_student (id, sno, name, gender, major, admin_class, phone, status, user_id, created_at, updated_at) VALUES`);
sql.push(rows(students.map(s => [...s, T_STU, T_STU])));
sql.push(`;`);
sql.push(``);
sql.push(`-- 6 个教学班（每班 1 门课 1 位教师，学期 2024-2025-1）`);
sql.push(`INSERT IGNORE INTO biz_class (id, class_no, name, course_id, teacher_id, term, capacity, status, created_at) VALUES`);
// classes 元素 [id, class_no, name, course_id, teacher_id, capacity] ->
// 行元组 [id, class_no, name, course_id, teacher_id, term='2024-2025-1', capacity, status=1, created_at]
// term/capacity 逐列显式对齐（下标映射），禁止 [...c, ...] 尾部追加造成列错位
sql.push(rows(classes.map(c => [c[0], c[1], c[2], c[3], c[4], '2024-2025-1', c[5], 1, T_STU])));
sql.push(`;`);
sql.push(``);
sql.push(`-- 成绩 90 行（30 生 x 3 班轮转，每生每班唯一）：85 行已发布 status=1，`);
sql.push(`-- CL240203（class 6）保留 5 行草稿 status=0（published_at=NULL）演示录入中状态`);
sql.push(`-- 四分项与总分按 20/20/20/40 权重预计算，等级 A/B/C/D/F 由总分推导`);
sql.push(`INSERT IGNORE INTO biz_score (id, student_id, class_id, ordinary, mid_term, experiment, final_exam, total, grade, status, published_at, created_at, updated_at) VALUES`);
sql.push(rows(scores.map(r => [
  r[0], r[1], r[2], r[3].toFixed(1), r[4].toFixed(1), r[5].toFixed(1), r[6].toFixed(1), r[7].toFixed(1), r[8],
  r[9],                              // status：1 已发布 / 0 草稿
  r[9] === 1 ? T_PUBLISH : null,     // published_at：草稿行必须为 NULL
  T_SCORE_CREATE,
  r[9] === 1 ? T_PUBLISH : T_SCORE_CREATE, // updated_at：草稿行停在录入时刻
])));
sql.push(`;`);
sql.push(``);
sql.push(`-- 3 条通知样例（s001 两条未读+已读混合、t001 一条未读）`);
sql.push(`-- 已读行（is_read=1）read_at = created_at + 5 分钟，未读行 read_at 为 NULL（与 schema.sql 列注释口径一致）`);
sql.push(`INSERT IGNORE INTO sys_notification (id, user_id, title, content, type, is_read, read_at, created_at) VALUES`);
sql.push(rows(notifications));
sql.push(`;`);
sql.push(``);
sql.push(`-- 3 条预警样例（NEW 状态）：2 条不及格来自 CL240101 最低分样本（COURSE_FAIL/HIGH），`);
sql.push(`-- 1 条 GPA 偏低来自 student 29（GPA_LOW/MID，class_id 与 course_id 为 NULL）`);
sql.push(`INSERT IGNORE INTO biz_warning (id, student_id, class_id, course_id, warning_type, level, content, status, created_at) VALUES`);
sql.push(rows(warnings));
sql.push(`;`);
sql.push(``);

writeFileSync(OUT, sql.join('\n'), 'utf8');

// ---------- 生成摘要（控制台核对用） ----------
const gradeCount = (classId) => {
  const g = { A: 0, B: 0, C: 0, D: 0, F: 0 };
  scores.filter(s => s[2] === classId).forEach(s => g[s[8]]++);
  return g;
};
console.log('data.sql written:', OUT);
console.log('rows: users=%d roles=%d user_roles=%d permissions=%d role_perms=%d teachers=%d courses=%d students=%d classes=%d scores=%d notifications=%d warnings=%d',
  users.length, roles.length, userRoles.length, permissions.length, rolePermissions.length,
  teachers.length, courses.length, students.length, classes.length, scores.length, notifications.length, warnings.length);
for (let c = 1; c <= 6; c++) console.log(`  class ${c} grade dist:`, JSON.stringify(gradeCount(c)));
const fails = scores.filter(s => s[7] < 60);
console.log('fail rows (%d):', fails.length, fails.map(f => `stu${f[1]}/cls${f[2]}/${f[7]}`).join(' '));
console.log('draft rows (%d):', DRAFT_COUNT, scores.filter(s => s[9] === 0).map(f => `stu${f[1]}/cls${f[2]}/${f[7]}`).join(' '));
console.log('published rows:', scores.filter(s => s[9] === 1).length);
console.log('GPA_LOW sample: student %d GPA = %s (below 2.0 line)', GPA_STUDENT_ID, gpaOf(GPA_STUDENT_ID).toFixed(2));
console.log('read notifications: %s', notifications.filter(n => n[5] === 1).map(n => `id${n[0]} read_at=${n[6]}`).join(' '));
const rank2401 = students.filter(s => s[5] === '计算机2401')
  .map(s => ({ id: s[0], gpa: round1(gpaOf(s[0]) * 100) / 100 }))
  .sort((a, b) => b.gpa - a.gpa);
console.log('s001(stu1) scores:', scores.filter(s => s[1] === 1).map(s => `cls${s[2]}=${s[7]}`).join(' '),
  'GPA=', gpaOf(1).toFixed(2), 'rank in 计算机2401 =', rank2401.findIndex(r => r.id === 1) + 1);
