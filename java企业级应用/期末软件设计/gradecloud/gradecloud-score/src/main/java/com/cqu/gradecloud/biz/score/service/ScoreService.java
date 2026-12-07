package com.cqu.gradecloud.biz.score.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.cqu.gradecloud.api.dto.ClassMetaDTO;
import com.cqu.gradecloud.api.dto.StudentMetaDTO;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.biz.ScoreStatus;
import com.cqu.gradecloud.biz.entity.BizScore;
import com.cqu.gradecloud.biz.mapper.BizScoreMapper;
import com.cqu.gradecloud.biz.score.dto.PublishResult;
import com.cqu.gradecloud.biz.score.dto.ScoreUpdateDTO;
import com.cqu.gradecloud.biz.score.vo.ScoreEntryVO;
import com.cqu.gradecloud.biz.service.AcademicMetaFacade;
import com.cqu.gradecloud.biz.service.DataScopeResolver;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.event.ScorePublishedEvent;
import com.cqu.gradecloud.outbox.OutboxRelayService;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import com.cqu.gradecloud.strategy.ScorePolicyFactory;
import com.cqu.gradecloud.strategy.SimulateStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 成绩中心核心 Service（运行于 {@code gradecloud-score}）。
 *
 * <p>采用字段级 CAS 条件更新 + FOR UPDATE 当前读防止并发丢更新；发布成绩时
 * 在同一事务内写入本地 {@code biz_outbox_event} 消息表，提交后由监听器扇出
 * 触发学业预警评估与跨服务 SSE 通知推送。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class ScoreService {

    private static final Logger log = LoggerFactory.getLogger(ScoreService.class);

    private final BizScoreMapper bizScoreMapper;
    private final AcademicMetaFacade metaFacade;
    private final DataScopeResolver dataScopeResolver;
    private final ScorePolicyFactory scorePolicyFactory;
    private final SimulateStrategy simulateStrategy;
    private final RemoteAuditPublisher auditPublisher;
    private final ApplicationEventPublisher eventPublisher;
    private final OutboxRelayService outboxRelayService;

    public ScoreService(BizScoreMapper bizScoreMapper,
                        AcademicMetaFacade metaFacade,
                        DataScopeResolver dataScopeResolver,
                        ScorePolicyFactory scorePolicyFactory,
                        SimulateStrategy simulateStrategy,
                        RemoteAuditPublisher auditPublisher,
                        ApplicationEventPublisher eventPublisher,
                        OutboxRelayService outboxRelayService) {
        this.bizScoreMapper = bizScoreMapper;
        this.metaFacade = metaFacade;
        this.dataScopeResolver = dataScopeResolver;
        this.scorePolicyFactory = scorePolicyFactory;
        this.simulateStrategy = simulateStrategy;
        this.auditPublisher = auditPublisher;
        this.eventPublisher = eventPublisher;
        this.outboxRelayService = outboxRelayService;
    }

    public List<ScoreEntryVO> listEntries(Long classId) {
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        List<BizScore> rows = bizScoreMapper.selectList(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getClassId, classId));
        return toEntryVOs(rows);
    }

    @Transactional
    public ScoreEntryVO update(Long scoreId, ScoreUpdateDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        BizScore score = bizScoreMapper.selectById(scoreId);
        if (score == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成绩行不存在：id=" + scoreId);
        }
        dataScopeResolver.assertClassReadable(user, score.getClassId());

        writeDraftComponents(scoreId,
                dto.getOrdinary(), dto.getMidTerm(), dto.getExperiment(), dto.getFinalExam(),
                "成绩行不存在：id=" + scoreId, "已发布成绩不可修改");
        auditPublisher.publishSuccess("score", "score.edit",
                "scoreId=" + scoreId + ",classId=" + score.getClassId(), begin);
        BizScore updated = bizScoreMapper.selectById(scoreId);
        return toEntryVOs(List.of(updated)).get(0);
    }

    @Transactional
    public void applyImportRow(Long studentId, Long classId,
                               BigDecimal ordinary, BigDecimal midTerm,
                               BigDecimal experiment, BigDecimal finalExam) {
        BizScore row = bizScoreMapper.selectOne(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getStudentId, studentId)
                .eq(BizScore::getClassId, classId));
        if (row == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该学生未选本班课程");
        }
        writeDraftComponents(row.getId(), ordinary, midTerm, experiment, finalExam,
                "成绩行不存在：studentId=" + studentId + ",classId=" + classId,
                "已发布不可导入");
    }

    private void writeDraftComponents(Long scoreId,
                                      BigDecimal ordinary, BigDecimal midTerm,
                                      BigDecimal experiment, BigDecimal finalExam,
                                      String notFoundMessage, String publishedMessage) {
        LambdaUpdateWrapper<BizScore> fields = new LambdaUpdateWrapper<>();
        fields.eq(BizScore::getId, scoreId).eq(BizScore::getStatus, ScoreStatus.DRAFT.getCode());
        if (ordinary != null) fields.set(BizScore::getOrdinary, ordinary);
        if (midTerm != null) fields.set(BizScore::getMidTerm, midTerm);
        if (experiment != null) fields.set(BizScore::getExperiment, experiment);
        if (finalExam != null) fields.set(BizScore::getFinalExam, finalExam);
        fields.set(BizScore::getUpdatedAt, LocalDateTime.now());
        int changed = bizScoreMapper.update(null, fields);
        if (changed == 0) {
            BizScore current = bizScoreMapper.selectById(scoreId);
            if (current == null) throw new BizException(ErrorCode.NOT_FOUND, notFoundMessage);
            throw new BizException(ErrorCode.BAD_REQUEST, publishedMessage);
        }

        List<BizScore> locked = bizScoreMapper.selectList(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getId, scoreId).last("FOR UPDATE"));
        if (locked.isEmpty()) throw new BizException(ErrorCode.NOT_FOUND, notFoundMessage);
        BizScore fresh = locked.get(0);
        scorePolicyFactory.recalc(fresh, resolveCourseType(fresh.getClassId()));
        LambdaUpdateWrapper<BizScore> recalc = new LambdaUpdateWrapper<>();
        recalc.eq(BizScore::getId, scoreId)
                .eq(BizScore::getStatus, ScoreStatus.DRAFT.getCode())
                .set(BizScore::getTotal, fresh.getTotal())
                .set(BizScore::getGrade, fresh.getGrade())
                .set(BizScore::getUpdatedAt, LocalDateTime.now());
        bizScoreMapper.update(null, recalc);
    }

    @Transactional
    public int generate(Long classId) {
        long begin = RemoteAuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        String courseType = resolveCourseType(classId);
        List<BizScore> drafts = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getClassId, classId)
                .eq(BizScore::getStatus, ScoreStatus.DRAFT.getCode()));
        for (BizScore score : drafts) {
            score.setOrdinary(simulateStrategy.nextScore());
            score.setMidTerm(simulateStrategy.nextScore());
            score.setExperiment(simulateStrategy.nextScore());
            score.setFinalExam(simulateStrategy.nextScore());
            scorePolicyFactory.recalc(score, courseType);
            bizScoreMapper.updateById(score);
        }
        auditPublisher.publishSuccess("score", "score.generate",
                "classId=" + classId + ",rows=" + drafts.size(), begin);
        return drafts.size();
    }

    @Transactional
    public PublishResult publish(Long classId) {
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        List<BizScore> rows = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getClassId, classId)
                .last("FOR UPDATE"));
        if (rows.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该班级暂无成绩行（无学生选课）");
        }
        long published = rows.stream()
                .filter(row -> row.getStatus() != null && row.getStatus() == ScoreStatus.PUBLISHED.getCode())
                .count();
        if (published == rows.size()) {
            return PublishResult.noChange();
        }
        long begin = RemoteAuditPublisher.nowNanos();
        long missing = rows.stream()
                .filter(row -> row.getOrdinary() == null || row.getMidTerm() == null
                        || row.getExperiment() == null || row.getFinalExam() == null)
                .count();
        if (missing > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "还有 " + missing + " 名学生成绩未录完");
        }
        ClassMetaDTO clazz = metaFacade.getClassById(classId);
        String courseType = clazz == null ? null : clazz.getCourseType();
        LocalDateTime now = LocalDateTime.now();
        int publishedRows = 0;

        for (BizScore score : rows) {
            scorePolicyFactory.recalc(score, courseType);
            if (score.getStatus() != null && score.getStatus() == ScoreStatus.PUBLISHED.getCode()) {
                LambdaUpdateWrapper<BizScore> republish = new LambdaUpdateWrapper<>();
                republish.eq(BizScore::getId, score.getId())
                        .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode())
                        .set(BizScore::getTotal, score.getTotal())
                        .set(BizScore::getGrade, score.getGrade())
                        .set(BizScore::getUpdatedAt, LocalDateTime.now());
                bizScoreMapper.update(null, republish);
                continue;
            }
            LambdaUpdateWrapper<BizScore> fields = new LambdaUpdateWrapper<>();
            fields.eq(BizScore::getId, score.getId())
                    .eq(BizScore::getStatus, ScoreStatus.DRAFT.getCode())
                    .set(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode())
                    .set(BizScore::getPublishedAt, now)
                    .set(BizScore::getTotal, score.getTotal())
                    .set(BizScore::getGrade, score.getGrade())
                    .set(BizScore::getUpdatedAt, LocalDateTime.now());
            if (bizScoreMapper.update(null, fields) > 0) {
                publishedRows++;
            }
        }

        // 在本地同一事务内写入 Outbox 消息表，确保绑定登录账号的学生必能收到通知
        String courseName = clazz == null || clazz.getCourseName() == null ? "课程" : clazz.getCourseName();
        String className = clazz == null || clazz.getName() == null ? "" : clazz.getName();
        List<Long> studentIds = rows.stream().map(BizScore::getStudentId).collect(Collectors.toList());
        Map<Long, StudentMetaDTO> smap = metaFacade.mapStudents(studentIds);
        for (Long sid : studentIds) {
            StudentMetaDTO st = smap.get(sid);
            if (st != null && st.getUserId() != null) {
                outboxRelayService.enqueueNotification(
                        st.getUserId(),
                        "成绩发布通知",
                        "《" + courseName + "》教学班 " + className + " 成绩已发布，请前往“我的成绩”查看名次。",
                        "SCORE");
            }
        }

        auditPublisher.publishSuccess("score", "score.publish",
                "classId=" + classId + ",rows=" + publishedRows, begin);
        eventPublisher.publishEvent(new ScorePublishedEvent(
                classId, studentIds, courseName, className, user.getUsername()));
        return PublishResult.published(publishedRows);
    }

    private String resolveCourseType(Long classId) {
        ClassMetaDTO clazz = metaFacade.getClassById(classId);
        return clazz == null ? null : clazz.getCourseType();
    }

    private List<ScoreEntryVO> toEntryVOs(List<BizScore> rows) {
        if (rows.isEmpty()) return Collections.emptyList();
        Map<Long, StudentMetaDTO> smap = metaFacade.mapStudents(
                rows.stream().map(BizScore::getStudentId).collect(Collectors.toSet()));
        List<ScoreEntryVO> out = new ArrayList<>(rows.size());
        for (BizScore sc : rows) {
            ScoreEntryVO vo = new ScoreEntryVO();
            vo.setScoreId(sc.getId());
            vo.setStudentId(sc.getStudentId());
            StudentMetaDTO st = smap.get(sc.getStudentId());
            if (st != null) {
                vo.setStudentName(st.getName());
                vo.setSno(st.getSno());
            }
            vo.setOrdinary(sc.getOrdinary());
            vo.setMidTerm(sc.getMidTerm());
            vo.setExperiment(sc.getExperiment());
            vo.setFinalExam(sc.getFinalExam());
            vo.setTotal(sc.getTotal());
            vo.setGrade(sc.getGrade());
            vo.setStatus(sc.getStatus());
            vo.setPublishedAt(sc.getPublishedAt());
            out.add(vo);
        }
        out.sort(Comparator.comparing(v -> v.getSno() == null ? "" : v.getSno()));
        return out;
    }
}
