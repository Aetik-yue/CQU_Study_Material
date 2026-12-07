package com.cqu.gradecloud.stats.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.api.dto.ClassMetaDTO;
import com.cqu.gradecloud.api.dto.StudentMetaDTO;
import com.cqu.gradecloud.biz.ScoreStatus;
import com.cqu.gradecloud.biz.entity.BizScore;
import com.cqu.gradecloud.biz.mapper.BizScoreMapper;
import com.cqu.gradecloud.biz.service.AcademicMetaFacade;
import com.cqu.gradecloud.biz.service.DataScopeResolver;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.RoleCode;
import com.cqu.gradecloud.security.DataScope;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import com.cqu.gradecloud.stats.vo.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 统计分析 Service（单库聚合 + 教务元数据 Feign 回填）。
 *
 * @author 20240395严浩睿
 */
@Service
public class StatsService {

    private static final List<String> INDICATORS = Arrays.asList("平时", "期中", "实验", "期末");
    private static final String[] BIN_LABELS = {"0-59", "60-69", "70-79", "80-89", "90-100"};

    private final BizScoreMapper bizScoreMapper;
    private final AcademicMetaFacade metaFacade;
    private final DataScopeResolver dataScopeResolver;

    public StatsService(BizScoreMapper bizScoreMapper,
                        AcademicMetaFacade metaFacade,
                        DataScopeResolver dataScopeResolver) {
        this.bizScoreMapper = bizScoreMapper;
        this.metaFacade = metaFacade;
        this.dataScopeResolver = dataScopeResolver;
    }

    public RadarVO radar(Long studentId) {
        assertRadarReadable(studentId);
        if (metaFacade.getStudentById(studentId) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "学生不存在：id=" + studentId);
        }
        List<BizScore> mine = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getStudentId, studentId)
                .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode()));
        Set<Long> classIds = mine.stream().map(BizScore::getClassId)
                .filter(cid -> cid != null && cid != 0L).collect(Collectors.toSet());
        List<BizScore> classRows = classIds.isEmpty() ? List.of()
                : bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                        .in(BizScore::getClassId, classIds)
                        .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode()));
        RadarVO vo = new RadarVO();
        vo.setIndicators(INDICATORS);
        vo.setStudent(averageComponents(mine, true));
        vo.setClassAvg(averageComponents(classRows, false));
        return vo;
    }

    public ClassStatsVO classStats(Long classId) {
        ClassStatsVO stats = bizScoreMapper.selectClassStats(classId);
        if (stats == null) {
            stats = new ClassStatsVO();
            stats.setAvg(BigDecimal.ZERO);
            stats.setMax(BigDecimal.ZERO);
            stats.setMin(BigDecimal.ZERO);
            stats.setPassRate(BigDecimal.ZERO);
            stats.setExcellentRate(BigDecimal.ZERO);
        }
        stats.setPassRate(scaleRate(stats.getPassRate()));
        stats.setExcellentRate(scaleRate(stats.getExcellentRate()));
        stats.setBins(buildBins(bizScoreMapper.selectClassBins(classId)));
        return stats;
    }

    public List<ClassCompareVO> bigscreen() {
        List<ClassCompareVO> rows = bizScoreMapper.selectClassCompareRaw();
        if (rows.isEmpty()) return rows;
        Map<Long, ClassMetaDTO> cmap = metaFacade.mapClasses(
                rows.stream().map(ClassCompareVO::getClassId).collect(Collectors.toSet()));
        List<TopStudentVO> topRows = bizScoreMapper.selectTop10RowsRaw();
        Map<Long, StudentMetaDTO> smap = metaFacade.mapStudents(
                topRows.stream().map(TopStudentVO::getStudentId).collect(Collectors.toSet()));

        Map<Long, List<TopStudentVO>> topByClass = new LinkedHashMap<>();
        for (TopStudentVO t : topRows) {
            StudentMetaDTO st = smap.get(t.getStudentId());
            t.setStudentName(st == null ? ("学生#" + t.getStudentId()) : st.getName());
            topByClass.computeIfAbsent(t.getClassId(), k -> new ArrayList<>()).add(t);
        }
        for (ClassCompareVO r : rows) {
            ClassMetaDTO cl = cmap.get(r.getClassId());
            if (cl != null) {
                r.setClassName(cl.getName());
                r.setCourseName(cl.getCourseName());
                r.setTeacherName(cl.getTeacherName());
            }
            r.setPassRate(scaleRate(r.getPassRate()));
            r.setExcellentRate(scaleRate(r.getExcellentRate()));
            r.setTop10(topByClass.getOrDefault(r.getClassId(), List.of()));
        }
        return rows;
    }

    private void assertRadarReadable(Long studentId) {
        LoginUser user = UserContext.getRequired();
        if (user.getDataScope() == DataScope.ALL) return;
        if (user.getRoles().contains(RoleCode.STUDENT)) {
            dataScopeResolver.assertStudentSelf(user, studentId);
            return;
        }
        if (user.getRoles().contains(RoleCode.TEACHER)) {
            List<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId());
            if (taught.isEmpty()) throw new BizException(ErrorCode.FORBIDDEN, "无权查看该学生雷达");
            long cnt = bizScoreMapper.selectCount(new LambdaQueryWrapper<BizScore>()
                    .eq(BizScore::getStudentId, studentId)
                    .in(BizScore::getClassId, taught));
            if (cnt > 0) return;
        }
        throw new BizException(ErrorCode.FORBIDDEN, "无权查看该学生雷达");
    }

    private List<BigDecimal> averageComponents(List<BizScore> rows, boolean nullable) {
        BigDecimal[] sums = new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        int[] counts = new int[4];
        for (BizScore r : rows) {
            BigDecimal[] vals = {r.getOrdinary(), r.getMidTerm(), r.getExperiment(), r.getFinalExam()};
            for (int i = 0; i < 4; i++) {
                if (vals[i] != null) {
                    sums[i] = sums[i].add(vals[i]);
                    counts[i]++;
                }
            }
        }
        List<BigDecimal> out = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            if (counts[i] == 0) {
                out.add(nullable ? null : BigDecimal.ZERO);
            } else {
                out.add(sums[i].divide(BigDecimal.valueOf(counts[i]), 1, RoundingMode.HALF_UP));
            }
        }
        return out;
    }

    private List<BinVO> buildBins(List<BinVO> raw) {
        Map<String, Long> map = new HashMap<>();
        for (BinVO b : raw) map.put(b.getLabel(), b.getCount());
        List<BinVO> out = new ArrayList<>(BIN_LABELS.length);
        for (String lbl : BIN_LABELS) {
            BinVO b = new BinVO();
            b.setLabel(lbl);
            b.setCount(map.getOrDefault(lbl, 0L));
            out.add(b);
        }
        return out;
    }

    private BigDecimal scaleRate(BigDecimal val) {
        return val == null ? BigDecimal.ZERO : val.setScale(2, RoundingMode.HALF_UP);
    }
}
