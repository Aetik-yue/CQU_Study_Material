package com.cqu.gradeboot.dashboard;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradeboot.biz.ScoreStatus;
import com.cqu.gradeboot.biz.TaskStatus;
import com.cqu.gradeboot.biz.entity.BizClass;
import com.cqu.gradeboot.biz.entity.BizCourse;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.entity.BizStudent;
import com.cqu.gradeboot.biz.entity.BizTask;
import com.cqu.gradeboot.biz.entity.BizTeacher;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizCourseMapper;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.biz.mapper.BizTaskMapper;
import com.cqu.gradeboot.biz.mapper.BizTeacherMapper;
import com.cqu.gradeboot.biz.mapper.row.GpaScoreRow;
import com.cqu.gradeboot.biz.service.DataScopeResolver;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.RoleCode;
import com.cqu.gradeboot.rbac.mapper.SysAuditLogMapper;
import com.cqu.gradeboot.rbac.mapper.SysNotificationMapper;
import com.cqu.gradeboot.security.DataScope;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import com.cqu.gradeboot.strategy.GpaPolicy;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 仪表盘 Service（按角色裁剪统计，M7.3）。
 *
 * <p><strong>角色裁剪口径（契约钉死）</strong>：主角色按
 * {@code ADMIN > TEACHER > STUDENT} 优先级解析（多角色取最宽）：</p>
 * <ul>
 *   <li><strong>ADMIN</strong>：全库计数脉动——学生总数 / 教师数 / 课程数 /
 *       教学班数 / 今日审计（created_at ≥ 今日 00:00）/ 运行中任务
 *       （biz_task.status = RUNNING）；</li>
 *   <li><strong>TEACHER</strong>：任教班教学进度——任教班数 / 待录入班
 *       （班内存在草稿行且草稿行有分项缺失）/ 待发布班（全录未发：有草稿行且
 *       草稿行四分项齐全）/ 已发布班（无草稿行）；进度语义收口在
 *       {@link #classifyClass}，状态字面量走 {@link ScoreStatus} 单一事实源；</li>
 *   <li><strong>STUDENT</strong>：个人学业概况——已选课程 / 已发布成绩 /
 *       GPA（GpaPolicy 已发布加权，与 /api/rank/gpa 同口径）/ 未读通知。</li>
 * </ul>
 *
 * <p><strong>trend7d 口径（契约授权自定，此处钉死）</strong>：近 7 天
 * {@code sys_audit_log} 按日计数，<strong>三角色同口径</strong>（全平台计数，
 * 不按角色过滤）。理由：审计趋势是<strong>平台运营脉动</strong>指标（仅计数，
 * 不含身份/操作明细——明细在 ADMIN 专属的审计页 rbac:audit）， TEACHER/STUDENT
 * 看到同口径平台曲线不泄露任何个体数据；若按 user_id 过滤，非 ADMIN 角色的
 * 曲线将长期为空值，失去仪表盘意义。SQL 一条 GROUP BY DATE(created_at)
 * （{@code SysAuditLogMapper.countByDay}），Java 侧补齐 7 点空位（空日 0）。</p>
 *
 * <p>数据权限：复用 {@link DataScopeResolver}（任教班集合 / 本人档案反查），
 * 不复制档案反查逻辑（评审整改 B2 口径）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class DashboardService {

    /** 趋势天数（契约钉死近 7 天） */
    private static final int TREND_DAYS = 7;

    /** 日期标签格式（MM-dd） */
    private static final DateTimeFormatter TREND_LABEL =
            DateTimeFormatter.ofPattern("MM-dd");

    /** 学生 Mapper（ADMIN 学生总数 / STUDENT 本人行政班） */
    private final BizStudentMapper bizStudentMapper;

    /** 教师 Mapper（ADMIN 教师数） */
    private final BizTeacherMapper bizTeacherMapper;

    /** 课程 Mapper（ADMIN 课程数） */
    private final BizCourseMapper bizCourseMapper;

    /** 教学班 Mapper（ADMIN 教学班数） */
    private final BizClassMapper bizClassMapper;

    /** 任务 Mapper（ADMIN 运行中任务） */
    private final BizTaskMapper bizTaskMapper;

    /** 成绩 Mapper（TEACHER 班内草稿判定 / STUDENT 选课与 GPA 行） */
    private final BizScoreMapper bizScoreMapper;

    /** 审计 Mapper（trend7d 聚合 + ADMIN 今日审计） */
    private final SysAuditLogMapper sysAuditLogMapper;

    /** 通知 Mapper（STUDENT 未读通知） */
    private final SysNotificationMapper sysNotificationMapper;

    /** 数据权限判定公共组件（任教班集合 + 本人档案反查） */
    private final DataScopeResolver dataScopeResolver;

    /** GPA 策略（学生卡 GPA，映射表收口） */
    private final GpaPolicy gpaPolicy;

    /**
     * 构造注入全部依赖。
     *
     * @param bizStudentMapper      学生 Mapper
     * @param bizTeacherMapper      教师 Mapper
     * @param bizCourseMapper       课程 Mapper
     * @param bizClassMapper        教学班 Mapper
     * @param bizTaskMapper         任务 Mapper
     * @param bizScoreMapper        成绩 Mapper
     * @param sysAuditLogMapper     审计 Mapper
     * @param sysNotificationMapper 通知 Mapper
     * @param dataScopeResolver     数据权限组件
     * @param gpaPolicy             GPA 策略
     */
    public DashboardService(BizStudentMapper bizStudentMapper,
                            BizTeacherMapper bizTeacherMapper,
                            BizCourseMapper bizCourseMapper,
                            BizClassMapper bizClassMapper,
                            BizTaskMapper bizTaskMapper,
                            BizScoreMapper bizScoreMapper,
                            SysAuditLogMapper sysAuditLogMapper,
                            SysNotificationMapper sysNotificationMapper,
                            DataScopeResolver dataScopeResolver,
                            GpaPolicy gpaPolicy) {
        this.bizStudentMapper = bizStudentMapper;
        this.bizTeacherMapper = bizTeacherMapper;
        this.bizCourseMapper = bizCourseMapper;
        this.bizClassMapper = bizClassMapper;
        this.bizTaskMapper = bizTaskMapper;
        this.bizScoreMapper = bizScoreMapper;
        this.sysAuditLogMapper = sysAuditLogMapper;
        this.sysNotificationMapper = sysNotificationMapper;
        this.dataScopeResolver = dataScopeResolver;
        this.gpaPolicy = gpaPolicy;
    }

    /**
     * 组装仪表盘数据（按登录角色裁剪 cards + 三角色同口径 trend7d）。
     *
     * @return 仪表盘 VO
     */
    public DashboardVO stats() {
        LoginUser user = UserContext.getRequired();
        DashboardVO vo = new DashboardVO();
        String role = resolveRole(user);
        vo.setRole(role);
        List<DashboardCardVO> cards = new ArrayList<>();
        switch (role) {
            case RoleCode.ADMIN -> buildAdminCards(cards);
            case RoleCode.TEACHER -> buildTeacherCards(user, cards);
            case RoleCode.STUDENT -> buildStudentCards(user, cards);
            default -> {
                // NONE：无任何已知角色（脏数据/未授角色），cards 空、trend 仍可用
            }
        }
        vo.setCards(cards);
        vo.setTrend7d(buildTrend7d());
        return vo;
    }

    /**
     * 解析主角色（多角色按 ADMIN > TEACHER > STUDENT 取最宽；未知兜底：
     * dataScope=ALL 视作 ADMIN，否则 NONE）。
     *
     * @param user 当前登录用户
     * @return 角色码
     */
    private String resolveRole(LoginUser user) {
        if (user.getRoles().contains(RoleCode.ADMIN)) {
            return RoleCode.ADMIN;
        }
        if (user.getRoles().contains(RoleCode.TEACHER)) {
            return RoleCode.TEACHER;
        }
        if (user.getRoles().contains(RoleCode.STUDENT)) {
            return RoleCode.STUDENT;
        }
        return user.getDataScope() == DataScope.ALL ? RoleCode.ADMIN : "NONE";
    }

    /**
     * ADMIN 卡片：全库计数脉动（学生/教师/课程/教学班/今日审计/运行中任务）。
     *
     * @param cards 卡片收集列表
     */
    private void buildAdminCards(List<DashboardCardVO> cards) {
        cards.add(new DashboardCardVO("studentCount", "学生总数",
                (int) longOf(bizStudentMapper.selectCount(null))));
        cards.add(new DashboardCardVO("teacherCount", "教师数",
                (int) longOf(bizTeacherMapper.selectCount(null))));
        cards.add(new DashboardCardVO("courseCount", "课程数",
                (int) longOf(bizCourseMapper.selectCount(null))));
        cards.add(new DashboardCardVO("classCount", "教学班数",
                (int) longOf(bizClassMapper.selectCount(null))));
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        long todayAudit = longOf(sysAuditLogMapper.selectCount(
                new LambdaQueryWrapper<com.cqu.gradeboot.rbac.entity.SysAuditLog>()
                        .ge(com.cqu.gradeboot.rbac.entity.SysAuditLog::getCreatedAt, todayStart)));
        cards.add(new DashboardCardVO("todayAudit", "今日审计", (int) todayAudit));
        long running = longOf(bizTaskMapper.selectCount(
                new LambdaQueryWrapper<BizTask>()
                        .eq(BizTask::getStatus, TaskStatus.RUNNING.name())));
        cards.add(new DashboardCardVO("runningTask", "运行中任务", (int) running));
    }

    /**
     * TEACHER 卡片：任教班教学进度四卡（任教班数/待录入/待发布/已发布）。
     *
     * <p>每班一次行投影查询（status + 四分项），Java 侧分类——班数量级小
     * （种子 3 班），避免四条动态 SQL 聚合；分类口径见 {@link #classifyClass}。</p>
     *
     * @param user  当前登录教师
     * @param cards 卡片收集列表
     */
    private void buildTeacherCards(LoginUser user, List<DashboardCardVO> cards) {
        List<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId());
        int pendingEntry = 0;  // 待录入：有草稿行且存在分项缺失
        int pendingPublish = 0; // 待发布：有草稿行且四分项齐全
        int published = 0;      // 已发布：无草稿行
        for (Long classId : taught) {
            List<BizScore> rows = bizScoreMapper.selectList(
                    new LambdaQueryWrapper<BizScore>()
                            .eq(BizScore::getClassId, classId)
                            .select(BizScore::getId, BizScore::getStatus,
                                    BizScore::getOrdinary, BizScore::getMidTerm,
                                    BizScore::getExperiment, BizScore::getFinalExam));
            switch (classifyClass(rows)) {
                case PENDING_ENTRY -> pendingEntry++;
                case PENDING_PUBLISH -> pendingPublish++;
                case PUBLISHED -> published++;
            }
        }
        cards.add(new DashboardCardVO("taughtClasses", "任教班数", taught.size()));
        cards.add(new DashboardCardVO("pendingEntry", "待录入班", pendingEntry));
        cards.add(new DashboardCardVO("pendingPublish", "待发布班", pendingPublish));
        cards.add(new DashboardCardVO("publishedClasses", "已发布班", published));
    }

    /**
     * 班级进度分类（TEACHER 卡片口径，状态字面量走 {@link ScoreStatus}）。
     *
     * <ul>
     *   <li>无草稿行（全班已发布，<strong>含无成绩行的空班</strong>——无选课行即
     *       无"待录入"对象，无草稿即无待办）&rarr; <strong>PUBLISHED</strong>；
     *       （M7 评审整改：旧版 Javadoc 此处误写 PENDING_ENTRY，与代码实际返回
     *       的 PUBLISHED 不符，已按代码口径修正）；</li>
     *   <li>有草稿行且存在草稿行分项缺失 → PENDING_ENTRY（待录入）；</li>
     *   <li>有草稿行且全部草稿行四分项齐全 → PENDING_PUBLISH（全录未发）。</li>
     * </ul>
     *
     * @param rows 班级成绩行（status + 四分项投影）
     * @return 班级进度枚举
     */
    private ClassProgress classifyClass(List<BizScore> rows) {
        boolean hasDraft = false;
        boolean draftIncomplete = false;
        for (BizScore row : rows) {
            if (row.getStatus() != null
                    && row.getStatus() == ScoreStatus.DRAFT.getCode()) {
                hasDraft = true;
                if (row.getOrdinary() == null || row.getMidTerm() == null
                        || row.getExperiment() == null || row.getFinalExam() == null) {
                    draftIncomplete = true;
                }
            }
        }
        if (!hasDraft) {
            // 无草稿行：全班已发布（无选课行的空班也归此类——无"待录入"对象）
            return ClassProgress.PUBLISHED;
        }
        return draftIncomplete ? ClassProgress.PENDING_ENTRY : ClassProgress.PENDING_PUBLISH;
    }

    /**
     * STUDENT 卡片：个人学业概况（已选课程/已发布成绩/GPA/未读通知）。
     *
     * <p>GPA 口径与 /api/rank/gpa 完全一致：行政班已发布成绩行经
     * {@link GpaPolicy#computeGpa} 加权；<strong>无已发布成绩时 GPA 记 0</strong>
     * （与 RankService.gpaRank 抛 400 不同——仪表盘是概况展示，不阻断渲染）。
     * 未绑定学生档案 403（与 myWarnings 口径一致）。</p>
     *
     * @param user  当前登录学生
     * @param cards 卡片收集列表
     */
    private void buildStudentCards(LoginUser user, List<DashboardCardVO> cards) {
        Long studentId = dataScopeResolver.findStudentIdByUserId(user.getUserId());
        if (studentId == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定学生档案");
        }
        long selected = longOf(bizScoreMapper.selectCount(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getStudentId, studentId)));
        long publishedScores = longOf(bizScoreMapper.selectCount(
                new LambdaQueryWrapper<BizScore>()
                        .eq(BizScore::getStudentId, studentId)
                        .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode())));
        BigDecimal gpa = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BizStudent self = bizStudentMapper.selectById(studentId);
        if (self != null && self.getAdminClass() != null && !self.getAdminClass().isBlank()) {
            List<GpaScoreRow> rows = bizScoreMapper.selectGpaRows(self.getAdminClass());
            List<GpaPolicy.Pair> mine = rows.stream()
                    .filter(r -> studentId.equals(r.getStudentId()))
                    .map(r -> new GpaPolicy.Pair(r.getTotal(), r.getCredit()))
                    .toList();
            if (!mine.isEmpty()) {
                gpa = gpaPolicy.computeGpa(mine); // computeGpa 已 2 位小数
            }
        }
        long unread = longOf(sysNotificationMapper.selectCount(
                new LambdaQueryWrapper<com.cqu.gradeboot.rbac.entity.SysNotification>()
                        .eq(com.cqu.gradeboot.rbac.entity.SysNotification::getUserId,
                                user.getUserId())
                        .eq(com.cqu.gradeboot.rbac.entity.SysNotification::getIsRead, 0)));
        cards.add(new DashboardCardVO("selectedCourses", "已选课程", (int) selected));
        cards.add(new DashboardCardVO("publishedScores", "已发布成绩", (int) publishedScores));
        cards.add(new DashboardCardVO("gpa", "GPA", gpa));
        cards.add(new DashboardCardVO("unreadNotifications", "未读通知", (int) unread));
    }

    /**
     * 近 7 天审计趋势（三角色同口径，口径论证见类 Javadoc）。
     *
     * <p>一条 GROUP BY DATE(created_at) 聚合 + Java 补齐 7 点：
     * 以今天为第 7 点倒推 6 天，无审计日期 count=0（ECharts 折线不断线）。</p>
     *
     * @return 趋势点列表（恒 7 点，日期升序）
     */
    private List<DashboardTrendVO> buildTrend7d() {
        LocalDate today = LocalDate.now();
        LocalDateTime start = today.minusDays(TREND_DAYS - 1L).atStartOfDay();
        Map<String, Long> countByDate = new LinkedHashMap<>();
        for (DashboardTrendVO row : sysAuditLogMapper.countByDay(start)) {
            countByDate.put(row.getDate(), row.getCount());
        }
        List<DashboardTrendVO> trend = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            String label = start.plusDays(i).format(TREND_LABEL);
            trend.add(new DashboardTrendVO(label, countByDate.getOrDefault(label, 0L)));
        }
        return trend;
    }

    /**
     * Long 计数空值防御（MP count 理论上非 null，防御脏返回）。
     *
     * @param value count 返回值
     * @return 非 null 的 long
     */
    private static long longOf(Long value) {
        return value == null ? 0L : value;
    }

    /**
     * 班级进度枚举（TEACHER 卡片内部口径，不导出）。
     */
    private enum ClassProgress {

        /** 待录入：有草稿行且存在分项缺失 */
        PENDING_ENTRY,

        /** 待发布：有草稿行且四分项齐全（全录未发） */
        PENDING_PUBLISH,

        /** 已发布：无草稿行（全班已发布；无成绩行的空班也归此类） */
        PUBLISHED
    }
}
