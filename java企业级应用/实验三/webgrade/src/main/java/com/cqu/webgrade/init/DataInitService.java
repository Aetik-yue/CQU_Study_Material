package com.cqu.webgrade.init;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.dao.CourseDao;
import com.cqu.webgrade.dao.StudentDao;
import com.cqu.webgrade.dao.TeacherDao;
import com.cqu.webgrade.dao.UserDao;
import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.domain.entity.Course;
import com.cqu.webgrade.domain.entity.Permission;
import com.cqu.webgrade.domain.entity.Role;
import com.cqu.webgrade.domain.entity.Student;
import com.cqu.webgrade.domain.entity.Teacher;
import com.cqu.webgrade.domain.entity.User;
import com.cqu.webgrade.jdbc.JdbcTemplate;
import com.cqu.webgrade.util.RandomUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 种子数据初始化（仅当 sys_user 为空时执行一次）。
 * <p>
 * 内容：①三个演示账号（ADMIN/TEACHER/STUDENT）②RBAC 权限树与角色绑定
 * ③演示业务数据（课程/教师/学生/教学班/选课/分阶段成绩）。
 * 保证首次启动后每个页面都有数据、图表有形。
 */
public class DataInitService {

    private static final Logger log = LoggerFactory.getLogger(DataInitService.class);

    private final JdbcTemplate jdbc;
    private final UserDao userDao;
    private final RoleDaoHolder roles = new RoleDaoHolder();

    /** 角色 DAO 延迟取用（AppContext 就绪后创建本类，可直接 get） */
    private static final class RoleDaoHolder {
        com.cqu.webgrade.dao.RoleDao get() {
            return AppContext.get().roleDao();
        }
    }

    public DataInitService() {
        this.jdbc = AppContext.get().jdbc();
        this.userDao = AppContext.get().userDao();
    }

    /** 入口：空库才初始化；检测到半初始化状态（角色已插但用户未插）则清理后重来 */
    public void initIfEmpty() {
        if (userDao.countAll() > 0) {
            log.info("种子数据已存在，跳过初始化");
            return;
        }
        // 自愈：上一次初始化中断可能残留部分 RBAC/业务数据
        if (!AppContext.get().roleDao().findAll().isEmpty()) {
            log.warn("检测到半初始化残留，清理后重新初始化");
            jdbc.update("DELETE FROM sys_role_permission");
            jdbc.update("DELETE FROM sys_user_role");
            jdbc.update("DELETE FROM sys_role");
            jdbc.update("DELETE FROM sys_permission");
            jdbc.update("DELETE FROM sys_notification");
            jdbc.update("DELETE FROM sys_remember_me");
            jdbc.update("DELETE FROM biz_score");
            jdbc.update("DELETE FROM biz_task");
            jdbc.update("DELETE FROM biz_class");
            jdbc.update("DELETE FROM biz_course");
            jdbc.update("DELETE FROM biz_teacher");
            jdbc.update("DELETE FROM biz_student");
        }
        log.info("开始初始化种子数据 ...");
        initRbac();
        initBiz();
        log.info("种子数据初始化完成");
    }

    // ==================== RBAC ====================

    private void initRbac() {
        // ---- 角色 ----
        long adminRole = roles.get().insert(role("系统管理员", "ROLE_ADMIN", "全部权限"));
        long teacherRole = roles.get().insert(role("教师", "ROLE_TEACHER", "教学与成绩管理"));
        long studentRole = roles.get().insert(role("学生", "ROLE_STUDENT", "选课与成绩查询"));

        // ---- 权限树：父菜单 + 子菜单 + 操作码 ----
        var permDao = AppContext.get().permissionDao();

        long mBiz = permDao.insert(menu("业务管理", "menu:biz", null, "#", 1));
        long mScore = permDao.insert(menu("成绩中心", "menu:score", null, "#", 2));
        long mMy = permDao.insert(menu("我的事务", "menu:my", null, "#", 3));
        long mSys = permDao.insert(menu("系统管理", "menu:sys", null, "#", 4));

        List<Long> allOps = new ArrayList<>();
        allOps.add(permDao.insert(op("工作台", "dashboard:view", mBiz, "/dashboard", 1)));

        allOps.add(permDao.insert(menuOf("学生管理", "student:list", mBiz, "/students", 10)));
        allOps.add(permDao.insert(menuOf("教师管理", "teacher:list", mBiz, "/teachers", 11)));
        allOps.add(permDao.insert(menuOf("课程管理", "course:list", mBiz, "/courses", 12)));
        allOps.add(permDao.insert(menuOf("教学班管理", "class:list", mBiz, "/classes", 13)));
        allOps.add(permDao.insert(op("学生-新增", "student:create", mBiz, null, 0)));
        allOps.add(permDao.insert(op("学生-修改", "student:update", mBiz, null, 0)));
        allOps.add(permDao.insert(op("学生-删除", "student:delete", mBiz, null, 0)));
        allOps.add(permDao.insert(op("教师-新增", "teacher:create", mBiz, null, 0)));
        allOps.add(permDao.insert(op("教师-修改", "teacher:update", mBiz, null, 0)));
        allOps.add(permDao.insert(op("教师-删除", "teacher:delete", mBiz, null, 0)));
        allOps.add(permDao.insert(op("课程-新增", "course:create", mBiz, null, 0)));
        allOps.add(permDao.insert(op("课程-修改", "course:update", mBiz, null, 0)));
        allOps.add(permDao.insert(op("课程-删除", "course:delete", mBiz, null, 0)));
        allOps.add(permDao.insert(op("教学班-新增", "class:create", mBiz, null, 0)));
        allOps.add(permDao.insert(op("教学班-修改", "class:update", mBiz, null, 0)));
        allOps.add(permDao.insert(op("教学班-删除", "class:delete", mBiz, null, 0)));

        allOps.add(permDao.insert(menuOf("成绩录入", "score:list", mScore, "/scores", 20)));
        allOps.add(permDao.insert(menuOf("统计分析", "stats:view", mScore, "/stats", 21)));
        allOps.add(permDao.insert(menuOf("成绩预警", "warn:view", mScore, "/warnings", 22)));
        allOps.add(permDao.insert(op("成绩-编辑", "score:edit", mScore, null, 0)));
        allOps.add(permDao.insert(op("成绩-发布", "score:publish", mScore, null, 0)));
        allOps.add(permDao.insert(op("成绩-模拟生成", "score:generate", mScore, null, 0)));
        allOps.add(permDao.insert(op("成绩-批量导入", "score:import", mScore, null, 0)));
        allOps.add(permDao.insert(op("选课-管理", "select:list", mScore, null, 0)));

        allOps.add(permDao.insert(menuOf("我的成绩", "my:score", mMy, "/my/scores", 30)));
        allOps.add(permDao.insert(menuOf("我的选课", "my:select", mMy, "/selects", 31)));
        allOps.add(permDao.insert(op("选课-选课", "select:select", mMy, null, 0)));
        allOps.add(permDao.insert(op("选课-退课", "select:drop", mMy, null, 0)));

        allOps.add(permDao.insert(menuOf("用户管理", "rbac:user", mSys, "/admin/users", 40)));
        allOps.add(permDao.insert(menuOf("角色管理", "rbac:role", mSys, "/admin/roles", 41)));
        allOps.add(permDao.insert(menuOf("权限管理", "rbac:perm", mSys, "/admin/permissions", 42)));
        allOps.add(permDao.insert(menuOf("资源管理", "rbac:res", mSys, "/admin/resources", 43)));
        allOps.add(permDao.insert(menuOf("审计日志", "rbac:audit", mSys, "/admin/audit", 44)));
        allOps.add(permDao.insert(menuOf("异步任务", "rbac:task", mSys, "/admin/tasks", 45)));
        allOps.add(permDao.insert(menuOf("运行监控", "rbac:metrics", mSys, "/admin/metrics", 46)));

        // ---- 角色-权限绑定 ----
        // ADMIN：全部
        bindRolePerms(adminRole, allOps);
        // TEACHER：成绩中心 + 业务只读列表
        bindRolePerms(teacherRole, List.of(
                code("score:list"), code("stats:view"), code("warn:view"),
                code("score:edit"), code("score:publish"), code("score:generate"),
                code("score:import"), code("select:list"),
                code("class:list"), code("student:list"), code("course:list")));
        // STUDENT：我的事务
        bindRolePerms(studentRole, List.of(
                code("my:score"), code("my:select"), code("select:select"),
                code("select:drop"), code("stats:view")));

        // ---- 账号 ----
        long adminUser = createUser("admin", "Admin@123", "系统管理员", adminRole, null, null);
        createUser("t001", "Teacher@123", "张伟", teacherRole, "T001", null);
        createUser("s001", "Student@123", "李明", studentRole, null, "20230101");
        log.info("演示账号就绪: admin/t001/s001 (adminUser={})", adminUser);

        // ---- 补齐演示联系方式（评审：s04 用户邮箱列 / s23 个人中心空输入框） ----
        jdbc.tx(tmp -> {
            for (String un : new String[]{"admin", "t001", "s001"}) {
                tmp.update("UPDATE sys_user SET email=?, phone=? WHERE username=? AND (email IS NULL OR email='')",
                        un + "@webgrade.edu.cn", randomPhone(), un);
            }
        });
    }

    /** 随机 11 位演示手机号（13x + 8 位） */
    private static String randomPhone() {
        return "13" + String.format("%09d", RandomUtil.randomInt(0, 999999999));
    }

    private Role role(String name, String code, String desc) {
        Role r = new Role();
        r.setRoleName(name);
        r.setRoleCode(code);
        r.setParentId(0L);
        r.setDescription(desc);
        return r;
    }

    private Permission menu(String name, String code, Long parent, String path, int sort) {
        return perm(name, code, Permission.TYPE_MENU, parent, path, "ti-point", sort);
    }

    private Permission menuOf(String name, String code, Long parent, String path, int sort) {
        return perm(name, code, Permission.TYPE_MENU, parent, path, MenuIcons.of(code), sort);
    }

    private Permission op(String name, String code, Long parent, String path, int sort) {
        return perm(name, code, Permission.TYPE_OPERATION, parent, path, null, sort);
    }

    private Permission perm(String name, String code, String type, Long parent, String path, String icon, int sort) {
        Permission p = new Permission();
        p.setPermissionName(name);
        p.setPermissionCode(code);
        p.setPermissionType(type);
        p.setParentId(parent == null ? 0L : parent);
        p.setPath(path);
        p.setIcon(icon);
        p.setSortOrder(sort);
        return p;
    }

    private void bindRolePerms(long roleId, List<Long> permIds) {
        List<Long> ids = permIds.stream().filter(java.util.Objects::nonNull).toList();
        roles.get().assignPermissions(roleId, ids);
    }

    /** 按权限码取 id（种子绑定辅助） */
    private Long code(String permissionCode) {
        return AppContext.get().permissionDao().findIdByCode(permissionCode);
    }

    /** 建账号并绑定角色与业务身份 */
    private long createUser(String username, String rawPwd, String realName,
                            long roleId, String tno, String sno) {
        var encoder = AppContext.get().passwordEncoder();
        User u = new User();
        u.setUsername(username);
        u.setSalt(encoder.generateSalt());
        u.setPassword(encoder.encode(rawPwd, u.getSalt()));
        u.setRealName(realName);
        u.setStatus(1);
        long userId = userDao.insert(u);

        com.cqu.webgrade.dao.UserDao ud = AppContext.get().userDao();
        ud.assignRoles(userId, List.of(roleId));

        // 绑定业务身份
        if (tno != null) {
            Teacher t = AppContext.get().teacherDao().findByTno(tno);
            if (t != null) {
                jdbc.update("UPDATE biz_teacher SET user_id=? WHERE id=?", userId, t.getId());
            }
        }
        if (sno != null) {
            Student s = AppContext.get().studentDao().findBySno(sno);
            if (s != null) {
                jdbc.update("UPDATE biz_student SET user_id=? WHERE id=?", userId, s.getId());
            }
        }
        return userId;
    }

    // ==================== 业务演示数据 ====================

    private void initBiz() {
        StudentDao studentDao = AppContext.get().studentDao();
        TeacherDao teacherDao = AppContext.get().teacherDao();
        CourseDao courseDao = AppContext.get().courseDao();

        // ---- 8 门课程 ----
        long javaCourse = courseDao.insert(course("C0001", "Java企业级应用", 3.0, 48, Course.TYPE_REQUIRED));
        long dsCourse = courseDao.insert(course("C0002", "数据结构", 4.0, 64, Course.TYPE_REQUIRED));
        long osCourse = courseDao.insert(course("C0003", "操作系统", 3.5, 56, Course.TYPE_REQUIRED));
        long netCourse = courseDao.insert(course("C0004", "计算机网络", 3.0, 48, Course.TYPE_REQUIRED));
        long dbCourse = courseDao.insert(course("C0005", "数据库原理", 3.0, 48, Course.TYPE_REQUIRED));
        long seCourse = courseDao.insert(course("C0006", "软件工程", 2.5, 40, Course.TYPE_ELECTIVE));
        long expCourse = courseDao.insert(course("C0007", "Java Web 课程实验", 1.5, 32, Course.TYPE_EXPERIMENT));
        courseDao.insert(course("C0008", "编译原理", 3.0, 48, Course.TYPE_REQUIRED));

        // ---- 4 名教师（t001=张伟 已在账号步骤插入） ----
        // 账号创建时若教师不存在则此处补齐：先插教师再绑定账号
        long tZhang = teacherDao.findByTno("T001") != null
                ? teacherDao.findByTno("T001").getId()
                : teacherDao.insert(teacher("T001", "张伟", "副教授", "计算机学院"));
        long tLi = teacherDao.insert(teacher("T002", "李娜", "讲师", "计算机学院"));
        long tWang = teacherDao.insert(teacher("T003", "王强", "教授", "软件学院"));
        long tZhao = teacherDao.insert(teacher("T004", "赵敏", "讲师", "网络学院"));
        // 绑定 t001 账号
        User tu = userDao.findByUsername("t001");
        if (tu != null) {
            jdbc.update("UPDATE biz_teacher SET user_id=? WHERE id=?", tu.getId(), tZhang);
        }

        // ---- 30 名学生（s001=李明 已存在则复用；绑定账号必须在插入后重新查询） ----
        List<Long> stuIds = new ArrayList<>();
        Student s001row = studentDao.findBySno("20230101");
        if (s001row == null) {
            studentDao.insert(student("20230101", "李明", "男", "计算机科学与技术", "计科2301"));
            s001row = studentDao.findBySno("20230101");
        }
        stuIds.add(s001row.getId());
        String[] majors = {"计算机科学与技术", "软件工程", "网络工程"};
        String[] classes = {"计科2301", "计科2302", "软工2301", "网络2301"};
        for (int i = 2; i <= 30; i++) {
            String sno = String.format("2023%04d", i);
            stuIds.add(studentDao.insert(student(sno, RandomUtil.randomName(), RandomUtil.randomGender(),
                    majors[RandomUtil.randomInt(0, 2)], classes[RandomUtil.randomInt(0, 3)])));
        }
        User su = userDao.findByUsername("s001");
        if (su != null && s001row != null) {
            jdbc.update("UPDATE biz_student SET user_id=? WHERE id=?", su.getId(), s001row.getId());
        }

        // ---- 6 个教学班：Java×3（张伟）+ 数据结构/操作系统/网络 各1 ----
        long c1 = classDao().insert(bizClass("CL2601", "Java企业级应用-1班", javaCourse, tZhang, "2026-2027-1", 30));
        long c2 = classDao().insert(bizClass("CL2602", "Java企业级应用-2班", javaCourse, tZhang, "2026-2027-1", 30));
        long c3 = classDao().insert(bizClass("CL2603", "Java企业级应用-3班", javaCourse, tZhang, "2026-2027-1", 30));
        long c4 = classDao().insert(bizClass("CL2604", "数据结构-1班", dsCourse, tLi, "2026-2027-1", 30));
        long c5 = classDao().insert(bizClass("CL2605", "操作系统-1班", osCourse, tWang, "2026-2027-1", 30));
        long c6 = classDao().insert(bizClass("CL2606", "JavaWeb实验-1班", expCourse, tZhao, "2026-2027-1", 30));

        // ---- 选课 + 分阶段成绩：c1/c4 已发布（全分项），c2 半录，c3/c5/c6 草稿 ----
        seedScores(c1, javaCourse, stuIds, true);
        seedScores(c4, dsCourse, stuIds, true);
        seedScores(c2, javaCourse, stuIds, false);
        seedScores(c3, javaCourse, stuIds, false);
        seedScores(c5, osCourse, stuIds, false);
        seedScores(c6, expCourse, stuIds, false);
        log.info("演示业务数据完成: 课程8/教师4/学生30/教学班6");
    }

    private com.cqu.webgrade.dao.ClassDao classDao() {
        return AppContext.get().classDao();
    }

    private Course course(String no, String name, double credit, int hours, String type) {
        Course c = new Course();
        c.setCourseNo(no);
        c.setCourseName(name);
        c.setCredit(BigDecimal.valueOf(credit));
        c.setHours(hours);
        c.setCourseType(type);
        return c;
    }

    private Teacher teacher(String no, String name, String title, String dept) {
        Teacher t = new Teacher();
        t.setTno(no);
        t.setName(name);
        t.setTitle(title);
        t.setDept(dept);
        return t;
    }

    private Student student(String sno, String name, String gender, String major, String adminClass) {
        Student s = new Student();
        s.setSno(sno);
        s.setName(name);
        s.setGender(gender);
        s.setMajor(major);
        s.setAdminClass(adminClass);
        // 演示联系方式（评审：s02 学生手机号列 10 行全空）
        s.setPhone("13" + String.format("%09d", RandomUtil.randomInt(0, 999999999)));
        return s;
    }

    private ClassRoom bizClass(String no, String name, long courseId, long teacherId, String term, int cap) {
        ClassRoom c = new ClassRoom();
        c.setClassNo(no);
        c.setClassName(name);
        c.setCourseId(courseId);
        c.setTeacherId(teacherId);
        c.setTerm(term);
        c.setCapacity(cap);
        return c;
    }

    /**
     * 为班级播种选课与成绩。
     *
     * @param published true=全部四分项+总分并已发布；false=随机 0~4 项分项（草稿）
     */
    private void seedScores(long classId, long courseId, List<Long> stuIds, boolean published) {
        // 随机选 15~25 名学生
        List<Long> picked = new ArrayList<>(stuIds);
        java.util.Collections.shuffle(picked);
        int n = RandomUtil.randomInt(15, Math.min(25, picked.size()));
        List<Long> chosen = picked.subList(0, n);

        jdbc.tx(tmp -> {
            for (Long stuId : chosen) {
                tmp.insert("INSERT INTO biz_score(student_id, class_id, status) VALUES(?,?,0)", stuId, classId);
            }
        });

        for (Long stuId : chosen) {
            BigDecimal ord = null, mid = null, exp = null, fin = null;
            if (published) {
                ord = RandomUtil.randomScore(55, 98);
                mid = RandomUtil.randomScore(50, 97);
                exp = RandomUtil.randomScore(60, 99);
                fin = RandomUtil.randomScore(45, 96);
            } else {
                int stages = RandomUtil.randomInt(0, 4);
                if (stages > 0) ord = RandomUtil.randomScore(50, 95);
                if (stages > 1) mid = RandomUtil.randomScore(45, 92);
                if (stages > 2) exp = RandomUtil.randomScore(55, 96);
                if (stages > 3) fin = RandomUtil.randomScore(40, 90);
            }
            BigDecimal total = null;
            String level = null;
            if (ord != null && mid != null && exp != null && fin != null) {
                total = ord.multiply(BigDecimal.valueOf(0.2))
                        .add(mid.multiply(BigDecimal.valueOf(0.2)))
                        .add(exp.multiply(BigDecimal.valueOf(0.2)))
                        .add(fin.multiply(BigDecimal.valueOf(0.4)))
                        .setScale(1, java.math.RoundingMode.HALF_UP);
                double t = total.doubleValue();
                level = t >= 90 ? "A" : t >= 80 ? "B" : t >= 70 ? "C" : t >= 60 ? "D" : "F";
            }
            jdbc.update("""
                    UPDATE biz_score SET ordinary=?, mid=?, experiment=?, final_exam=?, total=?, grade_level=?, status=?
                    WHERE student_id=? AND class_id=?
                    """, ord, mid, exp, fin, total, level, published ? 1 : 0, stuId, classId);
        }
        if (published) {
            jdbc.update("UPDATE biz_score SET publish_time=NOW() WHERE class_id=? AND status=1", classId);
        }
    }
}
