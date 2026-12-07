package com.cqu.gradecloud.biz.warn;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.cqu.gradecloud.api.dto.ClassMetaDTO;
import com.cqu.gradecloud.api.dto.StudentMetaDTO;
import com.cqu.gradecloud.biz.ScoreStatus;
import com.cqu.gradecloud.biz.entity.BizScore;
import com.cqu.gradecloud.biz.entity.BizWarning;
import com.cqu.gradecloud.biz.mapper.BizScoreMapper;
import com.cqu.gradecloud.biz.mapper.BizWarningMapper;
import com.cqu.gradecloud.biz.service.AcademicMetaFacade;
import com.cqu.gradecloud.event.ScorePublishedEvent;
import com.cqu.gradecloud.outbox.OutboxRelayService;
import com.cqu.gradecloud.strategy.GpaPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 分布式学业预警评估器（运行于 {@code gradecloud-score}）。
 *
 * <p>消费 {@link ScorePublishedEvent}，在发布事务提交后异步评估单科不及格（COURSE_FAIL）与
 * 行政班加权 GPA 偏低（GPA_LOW）两类预警；跨库主数据由 {@link AcademicMetaFacade} 批量拉取，
 * 新增或升级预警时写入本地 {@code biz_outbox_event} 消息表并即时触发投递至 {@code gradecloud-auth}。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class WarningEvaluator {

    private static final Logger log = LoggerFactory.getLogger(WarningEvaluator.class);

    private static final String TYPE_COURSE_FAIL = "COURSE_FAIL";
    private static final String TYPE_GPA_LOW = "GPA_LOW";
    private static final String LEVEL_HIGH = "HIGH";
    private static final String LEVEL_MID = "MID";
    private static final String STATUS_NEW = "NEW";
    private static final String STATUS_RESOLVED = "RESOLVED";

    private static final BigDecimal FAIL_LINE = new BigDecimal("60");
    private static final BigDecimal GPA_LINE = new BigDecimal("2.0");
    private static final String NOTIFY_TYPE_WARN = "WARN";
    private static final String NOTIFY_TITLE = "学业预警";

    private final BizScoreMapper bizScoreMapper;
    private final BizWarningMapper bizWarningMapper;
    private final AcademicMetaFacade metaFacade;
    private final GpaPolicy gpaPolicy;
    private final OutboxRelayService outboxRelayService;

    public WarningEvaluator(BizScoreMapper bizScoreMapper,
                            BizWarningMapper bizWarningMapper,
                            AcademicMetaFacade metaFacade,
                            GpaPolicy gpaPolicy,
                            OutboxRelayService outboxRelayService) {
        this.bizScoreMapper = bizScoreMapper;
        this.bizWarningMapper = bizWarningMapper;
        this.metaFacade = metaFacade;
        this.gpaPolicy = gpaPolicy;
        this.outboxRelayService = outboxRelayService;
    }

    /**
     * 消费成绩发布事件，异步独立事务评估预警并登记 Outbox 推送任务。
     */
    @Async("warnExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
    public void onScorePublished(ScorePublishedEvent event) {
        try {
            Long classId = event.getClassId();
            if (classId == null) {
                return;
            }
            ClassMetaDTO clazz = metaFacade.getClassById(classId);
            if (clazz == null) {
                log.warn("[warn] class missing, skip evaluation: classId={}", classId);
                return;
            }
            String courseName = event.getCourseName() == null ? "" : event.getCourseName();
            List<BizScore> publishedRows = bizScoreMapper.selectList(
                    new LambdaQueryWrapper<BizScore>()
                            .eq(BizScore::getClassId, classId)
                            .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode()));

            Map<Long, StudentMetaDTO> studentCache = metaFacade.mapStudents(event.getStudentIds());
            boolean hasOutboxEnqueued = false;
            int failWarnings = 0;
            for (BizScore row : publishedRows) {
                if (row.getTotal() == null || row.getTotal().compareTo(FAIL_LINE) >= 0) {
                    continue;
                }
                String content = "《" + courseName + "》成绩 "
                        + row.getTotal().stripTrailingZeros().toPlainString() + " 分不及格";
                if (upsertWarning(row.getStudentId(), TYPE_COURSE_FAIL, LEVEL_HIGH, content,
                        classId, clazz.getCourseId(), studentCache)) {
                    hasOutboxEnqueued = true;
                }
                failWarnings++;
            }

            GpaEvalResult gpaResult = evaluateGpa(event.getStudentIds(), studentCache);
            if (gpaResult.hasOutboxEnqueued) {
                hasOutboxEnqueued = true;
            }
            if (hasOutboxEnqueued) {
                outboxRelayService.flushPendingNow();
            }
            log.info("[warn] evaluated: classId={} publishedRows={} courseFail={} gpaLow={}",
                    classId, publishedRows.size(), failWarnings, gpaResult.count);
        } catch (Exception e) {
            log.error("[warn] evaluation failed: classId={}", event.getClassId(), e);
        }
    }

    private GpaEvalResult evaluateGpa(List<Long> studentIds, Map<Long, StudentMetaDTO> studentCache) {
        if (studentIds == null || studentIds.isEmpty()) {
            return new GpaEvalResult(0, false);
        }
        Map<String, List<Long>> idsByAdminClass = new LinkedHashMap<>();
        for (Long studentId : studentIds) {
            StudentMetaDTO st = studentCache.get(studentId);
            if (st == null || st.getAdminClass() == null || st.getAdminClass().isBlank()) {
                continue;
            }
            idsByAdminClass.computeIfAbsent(st.getAdminClass(), k -> new ArrayList<>()).add(studentId);
        }
        if (idsByAdminClass.isEmpty()) {
            return new GpaEvalResult(0, false);
        }

        // 收集待计算学生在成绩库中的全部已发布成绩，再按班级元数据补齐学分
        List<BizScore> allScores = bizScoreMapper.selectList(
                new LambdaQueryWrapper<BizScore>()
                        .in(BizScore::getStudentId, studentIds)
                        .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode())
                        .isNotNull(BizScore::getTotal));
        if (allScores.isEmpty()) {
            return new GpaEvalResult(0, false);
        }
        Map<Long, ClassMetaDTO> classMap = metaFacade.mapClasses(
                allScores.stream().map(BizScore::getClassId).collect(Collectors.toSet()));

        Map<Long, List<GpaPolicy.Pair>> pairsByStudent = new LinkedHashMap<>();
        for (BizScore sc : allScores) {
            ClassMetaDTO cl = classMap.get(sc.getClassId());
            if (cl == null || cl.getCredit() == null) {
                continue;
            }
            pairsByStudent.computeIfAbsent(sc.getStudentId(), k -> new ArrayList<>())
                    .add(new GpaPolicy.Pair(sc.getTotal(), cl.getCredit()));
        }

        int gpaWarnings = 0;
        boolean enqueued = false;
        for (Long studentId : studentIds) {
            List<GpaPolicy.Pair> pairs = pairsByStudent.get(studentId);
            if (pairs == null || pairs.isEmpty()) {
                continue;
            }
            BigDecimal gpa = gpaPolicy.computeGpa(pairs);
            if (gpa.compareTo(GPA_LINE) >= 0) {
                continue;
            }
            String content = "当前 GPA " + gpa.setScale(2, RoundingMode.HALF_UP).toPlainString()
                    + " 低于 2.0 预警线";
            if (upsertWarning(studentId, TYPE_GPA_LOW, LEVEL_MID, content, null, null, studentCache)) {
                enqueued = true;
            }
            gpaWarnings++;
        }
        return new GpaEvalResult(gpaWarnings, enqueued);
    }

    private boolean upsertWarning(Long studentId, String warningType, String level,
                                  String content, Long classId, Long courseId,
                                  Map<Long, StudentMetaDTO> studentCache) {
        BizWarning existing = bizWarningMapper.selectOne(
                new LambdaQueryWrapper<BizWarning>()
                        .eq(BizWarning::getStudentId, studentId)
                        .eq(BizWarning::getWarningType, warningType)
                        .ne(BizWarning::getStatus, STATUS_RESOLVED)
                        .last("LIMIT 1"));
        boolean notify;
        if (existing != null) {
            boolean levelChanged = !Objects.equals(existing.getLevel(), level);
            bizWarningMapper.update(null, new LambdaUpdateWrapper<BizWarning>()
                    .eq(BizWarning::getId, existing.getId())
                    .set(BizWarning::getContent, content)
                    .set(BizWarning::getLevel, level));
            notify = levelChanged;
        } else {
            BizWarning row = new BizWarning();
            row.setStudentId(studentId);
            row.setClassId(classId);
            row.setCourseId(courseId);
            row.setWarningType(warningType);
            row.setLevel(level);
            row.setContent(content);
            row.setStatus(STATUS_NEW);
            bizWarningMapper.insert(row);
            notify = true;
        }
        if (notify) {
            StudentMetaDTO st = studentCache.get(studentId);
            if (st == null) {
                st = metaFacade.getStudentById(studentId);
            }
            if (st != null && st.getUserId() != null) {
                outboxRelayService.enqueueNotification(st.getUserId(), NOTIFY_TITLE, content, NOTIFY_TYPE_WARN);
                return true;
            }
        }
        return false;
    }

    private record GpaEvalResult(int count, boolean hasOutboxEnqueued) {}
}
