package com.cqu.gradecloud.dashboard;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.api.client.AuthInternalClient;
import com.cqu.gradecloud.api.dto.AcademicCountsDTO;
import com.cqu.gradecloud.api.dto.AuthOverviewDTO;
import com.cqu.gradecloud.api.dto.ClassMetaDTO;
import com.cqu.gradecloud.api.dto.TrendPointDTO;
import com.cqu.gradecloud.biz.ScoreStatus;
import com.cqu.gradecloud.biz.TaskStatus;
import com.cqu.gradecloud.biz.entity.BizScore;
import com.cqu.gradecloud.biz.entity.BizTask;
import com.cqu.gradecloud.biz.mapper.BizScoreMapper;
import com.cqu.gradecloud.biz.mapper.BizTaskMapper;
import com.cqu.gradecloud.biz.service.AcademicMetaFacade;
import com.cqu.gradecloud.biz.service.DataScopeResolver;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.common.RoleCode;
import com.cqu.gradecloud.security.DataScope;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import com.cqu.gradecloud.strategy.GpaPolicy;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 分布式仪表盘聚合 Service（运行于 {@code gradecloud-score}）。
 *
 * <p>通过 OpenFeign 并行汇聚 {@code gradecloud-academic}（师生课班计数）、
 * {@code gradecloud-auth}（今日审计数、近 7 日审计趋势、未读通知数）与本地
 * {@code gradecloud_score}（成绩状态、GPA、异步任务数），按登录角色裁剪展示卡片。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class DashboardService {

    private static final int TREND_DAYS = 7;
    private static final DateTimeFormatter TREND_LABEL = DateTimeFormatter.ofPattern("MM-dd");

    private final AcademicMetaFacade metaFacade;
    private final AuthInternalClient authInternalClient;
    private final DataScopeResolver dataScopeResolver;
    private final BizScoreMapper bizScoreMapper;
    private final BizTaskMapper bizTaskMapper;
    private final GpaPolicy gpaPolicy;

    public DashboardService(AcademicMetaFacade metaFacade,
                            AuthInternalClient authInternalClient,
                            DataScopeResolver dataScopeResolver,
                            BizScoreMapper bizScoreMapper,
                            BizTaskMapper bizTaskMapper,
                            GpaPolicy gpaPolicy) {
        this.metaFacade = metaFacade;
        this.authInternalClient = authInternalClient;
        this.dataScopeResolver = dataScopeResolver;
        this.bizScoreMapper = bizScoreMapper;
        this.bizTaskMapper = bizTaskMapper;
        this.gpaPolicy = gpaPolicy;
    }

    /**
     * 组装当前登录用户的仪表盘卡片与近 7 日趋势。
     */
    public DashboardVO stats() {
        LoginUser user = UserContext.getRequired();
        AuthOverviewDTO authOverview = fetchAuthOverview(user.getUserId());
        DashboardVO vo = new DashboardVO();
        String role = resolveRole(user);
        vo.setRole(role);
        List<DashboardCardVO> cards = new ArrayList<>();
        switch (role) {
            case RoleCode.ADMIN -> buildAdminCards(cards, authOverview);
            case RoleCode.TEACHER -> buildTeacherCards(user, cards);
            case RoleCode.STUDENT -> buildStudentCards(user, cards, authOverview);
            default -> {
                // 无业务角色
            }
        }
        vo.setCards(cards);
        vo.setTrend7d(toTrendList(authOverview));
        return vo;
    }

    private AuthOverviewDTO fetchAuthOverview(Long userId) {
        try {
            Result<AuthOverviewDTO> res = authInternalClient.getOverview(userId);
            if (res != null && res.getCode() == 0 && res.getData() != null) {
                return res.getData();
            }
        } catch (Exception ignored) {
            // 降级兜底空概览
        }
        AuthOverviewDTO empty = new AuthOverviewDTO();
        empty.setTodayAuditCount(0L);
        empty.setUnreadNotificationCount(0L);
        empty.setTrend7d(Collections.emptyList());
        return empty;
    }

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

    private void buildAdminCards(List<DashboardCardVO> cards, AuthOverviewDTO authOverview) {
        AcademicCountsDTO counts = metaFacade.getCounts();
        cards.add(new DashboardCardVO("studentCount", "学生总数", (int) counts.getStudentCount()));
        cards.add(new DashboardCardVO("teacherCount", "教师数", (int) counts.getTeacherCount()));
        cards.add(new DashboardCardVO("courseCount", "课程数", (int) counts.getCourseCount()));
        cards.add(new DashboardCardVO("classCount", "教学班数", (int) counts.getClassCount()));
        cards.add(new DashboardCardVO("todayAudit", "今日审计", (int) authOverview.getTodayAuditCount()));
        long running = longOf(bizTaskMapper.selectCount(
                new LambdaQueryWrapper<BizTask>().eq(BizTask::getStatus, TaskStatus.RUNNING.name())));
        cards.add(new DashboardCardVO("runningTask", "运行中任务", (int) running));
    }

    private void buildTeacherCards(LoginUser user, List<DashboardCardVO> cards) {
        List<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId());
        int pendingEntry = 0;
        int pendingPublish = 0;
        int published = 0;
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

    private ClassProgress classifyClass(List<BizScore> rows) {
        boolean hasDraft = false;
        boolean draftIncomplete = false;
        for (BizScore row : rows) {
            if (row.getStatus() != null && row.getStatus() == ScoreStatus.DRAFT.getCode()) {
                hasDraft = true;
                if (row.getOrdinary() == null || row.getMidTerm() == null
                        || row.getExperiment() == null || row.getFinalExam() == null) {
                    draftIncomplete = true;
                }
            }
        }
        if (!hasDraft) {
            return ClassProgress.PUBLISHED;
        }
        return draftIncomplete ? ClassProgress.PENDING_ENTRY : ClassProgress.PENDING_PUBLISH;
    }

    private void buildStudentCards(LoginUser user, List<DashboardCardVO> cards, AuthOverviewDTO authOverview) {
        Long studentId = dataScopeResolver.findStudentIdByUserId(user.getUserId());
        if (studentId == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定学生档案");
        }
        long selected = longOf(bizScoreMapper.selectCount(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getStudentId, studentId)));
        List<BizScore> publishedRows = bizScoreMapper.selectList(
                new LambdaQueryWrapper<BizScore>()
                        .eq(BizScore::getStudentId, studentId)
                        .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode()));
        BigDecimal gpa = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (!publishedRows.isEmpty()) {
            Map<Long, ClassMetaDTO> cmap = metaFacade.mapClasses(
                    publishedRows.stream().map(BizScore::getClassId).collect(Collectors.toSet()));
            List<GpaPolicy.Pair> pairs = new ArrayList<>();
            for (BizScore sc : publishedRows) {
                ClassMetaDTO cl = cmap.get(sc.getClassId());
                if (cl != null && cl.getCredit() != null && sc.getTotal() != null) {
                    pairs.add(new GpaPolicy.Pair(sc.getTotal(), cl.getCredit()));
                }
            }
            if (!pairs.isEmpty()) {
                gpa = gpaPolicy.computeGpa(pairs);
            }
        }
        cards.add(new DashboardCardVO("selectedCourses", "已选课程", (int) selected));
        cards.add(new DashboardCardVO("publishedScores", "已发布成绩", publishedRows.size()));
        cards.add(new DashboardCardVO("gpa", "GPA", gpa));
        cards.add(new DashboardCardVO("unreadNotifications", "未读通知",
                (int) authOverview.getUnreadNotificationCount()));
    }

    private List<DashboardTrendVO> toTrendList(AuthOverviewDTO overview) {
        List<TrendPointDTO> raw = overview.getTrend7d();
        if (raw != null && raw.size() == TREND_DAYS) {
            List<DashboardTrendVO> out = new ArrayList<>(TREND_DAYS);
            for (TrendPointDTO p : raw) {
                out.add(new DashboardTrendVO(p.getDate(), p.getCount()));
            }
            return out;
        }
        LocalDate today = LocalDate.now();
        List<DashboardTrendVO> fallback = new ArrayList<>(TREND_DAYS);
        for (int i = TREND_DAYS - 1; i >= 0; i--) {
            fallback.add(new DashboardTrendVO(today.minusDays(i).format(TREND_LABEL), 0L));
        }
        return fallback;
    }

    private static long longOf(Long value) {
        return value == null ? 0L : value;
    }

    private enum ClassProgress {
        PENDING_ENTRY,
        PENDING_PUBLISH,
        PUBLISHED
    }
}
