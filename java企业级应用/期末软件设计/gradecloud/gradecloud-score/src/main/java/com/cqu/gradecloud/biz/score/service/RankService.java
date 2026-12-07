package com.cqu.gradecloud.biz.score.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.api.dto.ClassMetaDTO;
import com.cqu.gradecloud.api.dto.StudentMetaDTO;
import com.cqu.gradecloud.biz.ScoreStatus;
import com.cqu.gradecloud.biz.entity.BizScore;
import com.cqu.gradecloud.biz.mapper.BizScoreMapper;
import com.cqu.gradecloud.biz.mapper.row.GpaScoreRow;
import com.cqu.gradecloud.biz.score.vo.GpaNeighborVO;
import com.cqu.gradecloud.biz.score.vo.GpaRankVO;
import com.cqu.gradecloud.biz.score.vo.MyScoreVO;
import com.cqu.gradecloud.biz.score.vo.RankVO;
import com.cqu.gradecloud.biz.service.AcademicMetaFacade;
import com.cqu.gradecloud.biz.service.DataScopeResolver;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import com.cqu.gradecloud.stats.service.StatsService;
import com.cqu.gradecloud.stats.vo.RadarVO;
import com.cqu.gradecloud.strategy.GpaPolicy;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 排名查询 Service（基于成绩单库窗口函数 + AcademicMetaFacade 跨库组装姓名与课程信息）。
 *
 * @author 20240395严浩睿
 */
@Service
public class RankService {

    private final BizScoreMapper bizScoreMapper;
    private final AcademicMetaFacade metaFacade;
    private final DataScopeResolver dataScopeResolver;
    private final GpaPolicy gpaPolicy;
    private final StatsService statsService;

    public RankService(BizScoreMapper bizScoreMapper,
                       AcademicMetaFacade metaFacade,
                       DataScopeResolver dataScopeResolver,
                       GpaPolicy gpaPolicy,
                       StatsService statsService) {
        this.bizScoreMapper = bizScoreMapper;
        this.metaFacade = metaFacade;
        this.dataScopeResolver = dataScopeResolver;
        this.gpaPolicy = gpaPolicy;
        this.statsService = statsService;
    }

    public List<RankVO> classRank(Long classId) {
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        List<RankVO> rows = bizScoreMapper.selectClassRank(classId);
        if (rows.isEmpty()) return rows;
        Map<Long, StudentMetaDTO> smap = metaFacade.mapStudents(
                rows.stream().map(RankVO::getStudentId).collect(Collectors.toSet()));
        for (RankVO r : rows) {
            StudentMetaDTO st = smap.get(r.getStudentId());
            if (st != null) {
                r.setStudentName(st.getName());
                r.setSno(st.getSno());
            }
        }
        return rows;
    }

    public List<MyScoreVO> myScores() {
        Long selfId = requireCurrentStudentId();
        List<MyScoreVO> rows = bizScoreMapper.selectMyScores(selfId);
        if (rows.isEmpty()) return rows;
        Map<Long, ClassMetaDTO> cmap = metaFacade.mapClasses(
                rows.stream().map(MyScoreVO::getClassId).collect(Collectors.toSet()));
        for (MyScoreVO row : rows) {
            row.setStudentId(selfId);
            ClassMetaDTO cl = cmap.get(row.getClassId());
            if (cl != null) {
                row.setClassName(cl.getName());
                row.setCourseName(cl.getCourseName());
                row.setCredit(cl.getCredit());
                row.setTeacherName(cl.getTeacherName());
            }
        }
        return rows;
    }

    public RadarVO myRadar() {
        return statsService.radar(requireCurrentStudentId());
    }

    public GpaRankVO gpaRank() {
        Long selfId = requireCurrentStudentId();
        StudentMetaDTO self = metaFacade.getStudentById(selfId);
        if (self == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定学生档案");
        }
        String adminClass = self.getAdminClass();
        if (adminClass == null || adminClass.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "本人档案未设置行政班，无法计算 GPA 排名");
        }
        List<StudentMetaDTO> classmates = metaFacade.listStudentsByAdminClass(adminClass);
        if (classmates.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "行政班暂无学生");
        }
        Map<Long, String> nameByStudent = classmates.stream()
                .collect(Collectors.toMap(StudentMetaDTO::getId, StudentMetaDTO::getName, (a, b) -> a));
        List<Long> sids = new ArrayList<>(nameByStudent.keySet());
        List<BizScore> scores = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                .in(BizScore::getStudentId, sids)
                .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode())
                .isNotNull(BizScore::getTotal));
        if (scores.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "行政班暂无已发布成绩，无法计算 GPA 排名");
        }
        Map<Long, ClassMetaDTO> cmap = metaFacade.mapClasses(
                scores.stream().map(BizScore::getClassId).collect(Collectors.toSet()));

        Map<Long, List<GpaScoreRow>> byStudent = new LinkedHashMap<>();
        for (BizScore sc : scores) {
            ClassMetaDTO cl = cmap.get(sc.getClassId());
            if (cl == null || cl.getCredit() == null) continue;
            GpaScoreRow r = new GpaScoreRow();
            r.setStudentId(sc.getStudentId());
            r.setStudentName(nameByStudent.get(sc.getStudentId()));
            r.setTotal(sc.getTotal());
            r.setCredit(cl.getCredit());
            byStudent.computeIfAbsent(sc.getStudentId(), k -> new ArrayList<>()).add(r);
        }
        List<GpaEntry> entries = new ArrayList<>(byStudent.size());
        for (Map.Entry<Long, List<GpaScoreRow>> e : byStudent.entrySet()) {
            List<GpaPolicy.Pair> pairs = e.getValue().stream()
                    .map(row -> new GpaPolicy.Pair(row.getTotal(), row.getCredit()))
                    .collect(Collectors.toList());
            BigDecimal gpa = gpaPolicy.computeGpa(pairs);
            entries.add(new GpaEntry(e.getKey(), nameByStudent.get(e.getKey()), gpa));
        }
        entries.sort(Comparator.comparing(GpaEntry::gpa).reversed().thenComparing(GpaEntry::studentId));

        int selfIdx = -1;
        int[] ranks = new int[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            ranks[i] = (i > 0 && entries.get(i).gpa().compareTo(entries.get(i - 1).gpa()) == 0)
                    ? ranks[i - 1] : (i + 1);
            if (entries.get(i).studentId().equals(selfId)) {
                selfIdx = i;
            }
        }
        if (selfIdx < 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "本人暂无已发布成绩，暂无 GPA 排名");
        }
        GpaRankVO vo = new GpaRankVO();
        vo.setAdminClass(adminClass);
        vo.setGpa(entries.get(selfIdx).gpa());
        vo.setRank((long) ranks[selfIdx]);
        vo.setTotalCount((long) entries.size());
        vo.setPublishedCourseCount((long) byStudent.getOrDefault(selfId, List.of()).size());
        List<GpaNeighborVO> neighbors = new ArrayList<>();
        if (selfIdx > 0) neighbors.add(toNeighbor(ranks[selfIdx - 1], entries.get(selfIdx - 1)));
        if (selfIdx < entries.size() - 1) neighbors.add(toNeighbor(ranks[selfIdx + 1], entries.get(selfIdx + 1)));
        vo.setNeighbors(neighbors);
        return vo;
    }

    private GpaNeighborVO toNeighbor(int rank, GpaEntry e) {
        GpaNeighborVO n = new GpaNeighborVO();
        n.setPosition((long) rank);
        String name = e.name();
        n.setNameMasked(name == null || name.isEmpty() ? "*" : name.charAt(0) + "*");
        n.setGpa(e.gpa());
        return n;
    }

    private Long requireCurrentStudentId() {
        LoginUser user = UserContext.getRequired();
        Long sid = dataScopeResolver.findStudentIdByUserId(user.getUserId());
        if (sid == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前登录账号未绑定学生档案");
        }
        return sid;
    }

    private record GpaEntry(Long studentId, String name, BigDecimal gpa) {}
}
