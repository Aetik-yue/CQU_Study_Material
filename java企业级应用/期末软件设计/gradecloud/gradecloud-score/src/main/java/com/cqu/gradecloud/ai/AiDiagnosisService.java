package com.cqu.gradecloud.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.ai.vo.ClassDiagnosisVO;
import com.cqu.gradecloud.ai.vo.StudentDiagnosisVO;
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
import com.cqu.gradecloud.strategy.GpaPolicy;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * AI 智能学业诊断与评语生成引擎（运行于 {@code gradecloud-score}）。
 *
 * <p>融合四分项能力雷达归因、Z-Score 相对位次分析、学分加权目标 GPA 推演与
 * 教学班分布诊断模型，自动生成结构化学业诊断报告与教师个性化评语。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class AiDiagnosisService {

    private static final String ENGINE_MODE = "Statistical-Rule-Engine v2.0 (Z-Score + Weighted GPA)";
    private static final String[] COMP_NAMES = {"平时表现", "期中测评", "实验实践", "期末考核"};

    private final BizScoreMapper bizScoreMapper;
    private final AcademicMetaFacade metaFacade;
    private final DataScopeResolver dataScopeResolver;
    private final GpaPolicy gpaPolicy;

    public AiDiagnosisService(BizScoreMapper bizScoreMapper,
                              AcademicMetaFacade metaFacade,
                              DataScopeResolver dataScopeResolver,
                              GpaPolicy gpaPolicy) {
        this.bizScoreMapper = bizScoreMapper;
        this.metaFacade = metaFacade;
        this.dataScopeResolver = dataScopeResolver;
        this.gpaPolicy = gpaPolicy;
    }

    /**
     * 生成学生个人 AI 学业诊断与目标 GPA 推演报告。
     */
    public StudentDiagnosisVO diagnoseStudent(Long studentIdParam, BigDecimal targetGpaParam, BigDecimal plannedCreditsParam) {
        LoginUser user = UserContext.getRequired();
        if (!user.hasPermission("my:score") && !user.hasPermission("stats:view")) {
            throw new BizException(ErrorCode.FORBIDDEN, "缺少操作权限：my:score 或 stats:view");
        }
        Long studentId = resolveTargetStudentId(user, studentIdParam);
        StudentMetaDTO student = metaFacade.getStudentById(studentId);
        if (student == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "学生档案不存在：id=" + studentId);
        }

        BigDecimal targetGpa = targetGpaParam == null ? new BigDecimal("3.50")
                : targetGpaParam.max(BigDecimal.ZERO).min(new BigDecimal("4.00")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal plannedCredits = (plannedCreditsParam == null || plannedCreditsParam.compareTo(BigDecimal.ZERO) <= 0)
                ? new BigDecimal("15.0") : plannedCreditsParam.setScale(1, RoundingMode.HALF_UP);

        List<BizScore> published = bizScoreMapper.selectList(
                new LambdaQueryWrapper<BizScore>()
                        .eq(BizScore::getStudentId, studentId)
                        .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode())
                        .isNotNull(BizScore::getTotal));

        StudentDiagnosisVO vo = new StudentDiagnosisVO();
        vo.setStudentId(student.getId());
        vo.setSno(student.getSno());
        vo.setStudentName(student.getName());
        vo.setMajor(student.getMajor());
        vo.setAdminClass(student.getAdminClass());
        vo.setEngineMode(ENGINE_MODE);
        vo.setTargetGpa(targetGpa);
        vo.setPlannedCredits(plannedCredits);

        if (published.isEmpty()) {
            vo.setCurrentGpa(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            vo.setTotalCredits(BigDecimal.ZERO);
            vo.setPublishedCount(0);
            vo.setAvgScore(BigDecimal.ZERO);
            vo.setScoreStdDev(BigDecimal.ZERO);
            vo.setRiskLevel("LOW");
            vo.setStrongestDimension("暂无数据");
            vo.setWeakestDimension("暂无数据");
            vo.setRequiredNextGpa(targetGpa);
            vo.setRequiredNextAvgScore(gpaToApproxScore(targetGpa));
            vo.setTargetAchievable(targetGpa.compareTo(new BigDecimal("4.00")) <= 0);
            vo.setCourseInsights(List.of());
            vo.setSummaryNarrative("当前暂无已发布成绩，暂无法生成量化画像。建议在课程成绩发布后重新触发 AI 学业诊断。");
            vo.setActionSuggestions(List.of("按时完成各科平时作业与实验报告，打好过程性考核基础。"));
            return vo;
        }

        Set<Long> classIds = published.stream().map(BizScore::getClassId).collect(Collectors.toSet());
        Map<Long, ClassMetaDTO> classMap = metaFacade.mapClasses(classIds);
        List<BizScore> peerRows = bizScoreMapper.selectList(
                new LambdaQueryWrapper<BizScore>()
                        .in(BizScore::getClassId, classIds)
                        .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode())
                        .isNotNull(BizScore::getTotal));
        Map<Long, List<Double>> peersByClass = new HashMap<>();
        for (BizScore p : peerRows) {
            peersByClass.computeIfAbsent(p.getClassId(), k -> new ArrayList<>())
                    .add(p.getTotal().doubleValue());
        }

        List<GpaPolicy.Pair> gpaPairs = new ArrayList<>();
        BigDecimal totalCredits = BigDecimal.ZERO;
        List<Double> totals = new ArrayList<>();
        double[] compSums = new double[4];
        int[] compCnts = new int[4];
        List<StudentDiagnosisVO.CourseZScoreItem> insights = new ArrayList<>();
        int failCount = 0;

        for (BizScore sc : published) {
            ClassMetaDTO cl = classMap.get(sc.getClassId());
            BigDecimal credit = cl != null && cl.getCredit() != null ? cl.getCredit() : new BigDecimal("2.0");
            gpaPairs.add(new GpaPolicy.Pair(sc.getTotal(), credit));
            totalCredits = totalCredits.add(credit);
            double scoreVal = sc.getTotal().doubleValue();
            totals.add(scoreVal);
            if (scoreVal < 60.0) {
                failCount++;
            }

            BigDecimal[] comps = {sc.getOrdinary(), sc.getMidTerm(), sc.getExperiment(), sc.getFinalExam()};
            for (int i = 0; i < 4; i++) {
                if (comps[i] != null) {
                    compSums[i] += comps[i].doubleValue();
                    compCnts[i]++;
                }
            }

            List<Double> classScores = peersByClass.getOrDefault(sc.getClassId(), List.of(scoreVal));
            double mean = mean(classScores);
            double sd = stdDev(classScores, mean);
            double z = sd < 1e-6 ? 0.0 : (scoreVal - mean) / sd;

            StudentDiagnosisVO.CourseZScoreItem item = new StudentDiagnosisVO.CourseZScoreItem();
            item.setClassId(sc.getClassId());
            item.setCourseName(cl != null ? cl.getCourseName() : ("教学班#" + sc.getClassId()));
            item.setCredit(credit);
            item.setScore(sc.getTotal());
            item.setGrade(sc.getGrade());
            item.setClassMean(bd1(mean));
            item.setZScore(bd2(z));
            item.setTag(z >= 0.8 ? "显著优势" : (z <= -0.8 ? "急需巩固" : (scoreVal < 60.0 ? "不及格风险" : "稳健达标")));
            insights.add(item);
        }

        BigDecimal currentGpa = gpaPolicy.computeGpa(gpaPairs);
        double avgVal = mean(totals);
        double stdVal = stdDev(totals, avgVal);

        int bestIdx = 0;
        int weakIdx = 0;
        double bestAvg = -1;
        double weakAvg = 101;
        for (int i = 0; i < 4; i++) {
            double cAvg = compCnts[i] == 0 ? 0.0 : compSums[i] / compCnts[i];
            if (cAvg > bestAvg) {
                bestAvg = cAvg;
                bestIdx = i;
            }
            if (cAvg < weakAvg) {
                weakAvg = cAvg;
                weakIdx = i;
            }
        }

        String riskLevel = (failCount > 0 || currentGpa.compareTo(new BigDecimal("2.0")) < 0)
                ? "HIGH" : (currentGpa.compareTo(new BigDecimal("2.8")) < 0 ? "MEDIUM" : "LOW");

        // 目标 GPA 推演公式: (target * (totalCredits + plannedCredits) - currentGpa * totalCredits) / plannedCredits
        BigDecimal totalAfter = totalCredits.add(plannedCredits);
        BigDecimal reqGpa = targetGpa.multiply(totalAfter)
                .subtract(currentGpa.multiply(totalCredits))
                .divide(plannedCredits, 2, RoundingMode.HALF_UP);
        boolean achievable = reqGpa.compareTo(new BigDecimal("4.00")) <= 0;
        BigDecimal clampedReqGpa = reqGpa.max(BigDecimal.ZERO);

        vo.setCurrentGpa(currentGpa);
        vo.setTotalCredits(totalCredits.setScale(1, RoundingMode.HALF_UP));
        vo.setPublishedCount(published.size());
        vo.setAvgScore(bd1(avgVal));
        vo.setScoreStdDev(bd2(stdVal));
        vo.setRiskLevel(riskLevel);
        vo.setStrongestDimension(COMP_NAMES[bestIdx] + "（均分 " + bd1(bestAvg) + "）");
        vo.setWeakestDimension(COMP_NAMES[weakIdx] + "（均分 " + bd1(weakAvg) + "）");
        vo.setRequiredNextGpa(clampedReqGpa);
        vo.setRequiredNextAvgScore(gpaToApproxScore(clampedReqGpa));
        vo.setTargetAchievable(achievable);
        vo.setCourseInsights(insights);

        StringBuilder narrative = new StringBuilder();
        narrative.append(student.getName()).append("同学（").append(student.getSno()).append("）已完成 ")
                .append(published.size()).append(" 门课程（共 ").append(vo.getTotalCredits()).append(" 学分），当前加权 GPA 为 ")
                .append(currentGpa).append("，加权/算数均分 ").append(vo.getAvgScore())
                .append("（标准差 ").append(vo.getScoreStdDev()).append("）。")
                .append("在四维考核结构中，【").append(COMP_NAMES[bestIdx]).append("】表现最为突出，而【")
                .append(COMP_NAMES[weakIdx]).append("】相对薄弱。");
        if (achievable) {
            narrative.append("若下学期修读 ").append(plannedCredits).append(" 学分，需取得约 ")
                    .append(clampedReqGpa).append(" 的平均绩点（约合百分制 ").append(vo.getRequiredNextAvgScore())
                    .append(" 分）即可达成目标 GPA ").append(targetGpa).append("。");
        } else {
            narrative.append("由于已修学分基数较大，仅靠下学期 ").append(plannedCredits)
                    .append(" 学分无法达到 GPA ").append(targetGpa).append("（理论需 ")
                    .append(clampedReqGpa).append(" > 4.00），建议适当下调阶段性目标或增加高学分选修。");
        }
        vo.setSummaryNarrative(narrative.toString());

        List<String> suggestions = new ArrayList<>();
        if (failCount > 0) {
            suggestions.add("当前存在 " + failCount + " 门不及格课程，请优先制定重修/补考复习计划，避免影响学业毕业资格。");
        }
        if (weakIdx == 3) {
            suggestions.add("期末考核得分偏低，建议在考前 3 周启动真题模拟与错题复盘，提升大权重闭卷应试稳定性。");
        } else if (weakIdx == 2) {
            suggestions.add("实验实践环节得分相对偏弱，建议重视课程实验的代码规范、实验报告完整性与验收答辩。");
        } else {
            suggestions.add("持续保持过程性作业与阶段测验投入，围绕短板维度【" + COMP_NAMES[weakIdx] + "】制定每周复盘清单。");
        }
        insights.stream()
                .filter(c -> c.getZScore().compareTo(new BigDecimal("-0.50")) < 0)
                .limit(2)
                .forEach(c -> suggestions.add("课程《" + c.getCourseName() + "》（Z=" + c.getZScore()
                        + "）低于班级均值，建议重点回看核心知识模块。"));
        vo.setActionSuggestions(suggestions);
        return vo;
    }

    /**
     * 生成教学班 AI 学情诊断与教师个性化评语。
     */
    public ClassDiagnosisVO diagnoseClass(Long classId) {
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        ClassMetaDTO clazz = metaFacade.getClassById(classId);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + classId);
        }

        List<BizScore> rows = bizScoreMapper.selectList(
                new LambdaQueryWrapper<BizScore>()
                        .eq(BizScore::getClassId, classId)
                        .isNotNull(BizScore::getTotal));
        Map<Long, StudentMetaDTO> studentMap = metaFacade.mapStudents(
                rows.stream().map(BizScore::getStudentId).collect(Collectors.toSet()));

        ClassDiagnosisVO vo = new ClassDiagnosisVO();
        vo.setClassId(classId);
        vo.setClassName(clazz.getName());
        vo.setCourseName(clazz.getCourseName());
        vo.setEngineMode(ENGINE_MODE);
        vo.setSampleCount(rows.size());

        if (rows.isEmpty()) {
            vo.setMeanScore(BigDecimal.ZERO);
            vo.setMedianScore(BigDecimal.ZERO);
            vo.setStdDev(BigDecimal.ZERO);
            vo.setPassRate(BigDecimal.ZERO);
            vo.setExcellentRate(BigDecimal.ZERO);
            vo.setWeakestComponent("暂无数据");
            vo.setClassDiagnosisSummary("该教学班暂无已录入总分的成绩记录。");
            vo.setTeachingRecommendations(List.of("请先完成成绩录入或模拟生成后查看 AI 学情诊断。"));
            vo.setStudentComments(List.of());
            return vo;
        }

        List<Double> totals = rows.stream().map(r -> r.getTotal().doubleValue()).sorted().toList();
        double mean = mean(totals);
        double sd = stdDev(totals, mean);
        double median = totals.size() % 2 == 1
                ? totals.get(totals.size() / 2)
                : (totals.get(totals.size() / 2 - 1) + totals.get(totals.size() / 2)) / 2.0;
        long passCnt = totals.stream().filter(v -> v >= 60.0).count();
        long excCnt = totals.stream().filter(v -> v >= 90.0).count();

        double[] compSums = new double[4];
        int[] compCnts = new int[4];
        for (BizScore r : rows) {
            BigDecimal[] cs = {r.getOrdinary(), r.getMidTerm(), r.getExperiment(), r.getFinalExam()};
            for (int i = 0; i < 4; i++) {
                if (cs[i] != null) {
                    compSums[i] += cs[i].doubleValue();
                    compCnts[i]++;
                }
            }
        }
        int weakIdx = 0;
        double weakAvg = 101;
        for (int i = 0; i < 4; i++) {
            double cAvg = compCnts[i] == 0 ? 0.0 : compSums[i] / compCnts[i];
            if (cAvg < weakAvg) {
                weakAvg = cAvg;
                weakIdx = i;
            }
        }

        List<ClassDiagnosisVO.StudentCommentItem> comments = new ArrayList<>(rows.size());
        for (BizScore r : rows) {
            StudentMetaDTO st = studentMap.get(r.getStudentId());
            double score = r.getTotal().doubleValue();
            double z = sd < 1e-6 ? 0.0 : (score - mean) / sd;

            ClassDiagnosisVO.StudentCommentItem item = new ClassDiagnosisVO.StudentCommentItem();
            item.setStudentId(r.getStudentId());
            item.setSno(st == null ? String.valueOf(r.getStudentId()) : st.getSno());
            item.setStudentName(st == null ? ("学生#" + r.getStudentId()) : st.getName());
            item.setTotal(r.getTotal());
            item.setGrade(r.getGrade());
            item.setZScore(bd2(z));
            item.setRiskTag(score < 60.0 ? "HIGH_RISK" : (score < 68.0 ? "BORDERLINE" : (score >= 90.0 ? "EXCELLENT" : "NORMAL")));
            item.setAiComment(buildStudentComment(item.getStudentName(), r, z));
            comments.add(item);
        }
        comments.sort(Comparator.comparing(ClassDiagnosisVO.StudentCommentItem::getTotal));

        vo.setMeanScore(bd1(mean));
        vo.setMedianScore(bd1(median));
        vo.setStdDev(bd2(sd));
        vo.setPassRate(bd2(passCnt * 100.0 / rows.size()));
        vo.setExcellentRate(bd2(excCnt * 100.0 / rows.size()));
        vo.setWeakestComponent(COMP_NAMES[weakIdx] + "（班均 " + bd1(weakAvg) + "）");
        vo.setStudentComments(comments);

        vo.setClassDiagnosisSummary(String.format(
                "《%s》（%s）共 %d 名学生参与统计：班级平均分 %s，中位数 %s，标准差 %s，及格率 %s%%，优秀率 %s%%。整体薄弱分项集中在【%s】。",
                clazz.getCourseName(), clazz.getName(), rows.size(),
                vo.getMeanScore(), vo.getMedianScore(), vo.getStdDev(),
                vo.getPassRate(), vo.getExcellentRate(), vo.getWeakestComponent()));

        List<String> recs = new ArrayList<>();
        if (vo.getPassRate().compareTo(new BigDecimal("85.0")) < 0) {
            recs.add("班级及格率低于 85%，建议对总分低于 65 分的学生安排考前集中答疑与辅导。");
        }
        if (sd > 14.0) {
            recs.add("成绩标准差达 " + vo.getStdDev() + "，两极分化较明显，建议实施分层练习与实验进阶任务。");
        }
        recs.add("针对班级短板【" + COMP_NAMES[weakIdx] + "】，可在下轮教学大纲中增加过程性案例演示与阶段测验反馈。");
        vo.setTeachingRecommendations(recs);
        return vo;
    }

    private Long resolveTargetStudentId(LoginUser user, Long studentIdParam) {
        if (studentIdParam == null) {
            Long selfId = dataScopeResolver.findStudentIdByUserId(user.getUserId());
            if (selfId == null) {
                throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定学生档案");
            }
            return selfId;
        }
        if (user.getDataScope() == DataScope.ALL) {
            return studentIdParam;
        }
        if (user.getRoles().contains(RoleCode.TEACHER)) {
            List<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId());
            if (!taught.isEmpty()) {
                long cnt = bizScoreMapper.selectCount(new LambdaQueryWrapper<BizScore>()
                        .eq(BizScore::getStudentId, studentIdParam)
                        .in(BizScore::getClassId, taught));
                if (cnt > 0) {
                    return studentIdParam;
                }
            }
            throw new BizException(ErrorCode.FORBIDDEN, "只能诊断本人任教班学生");
        }
        dataScopeResolver.assertStudentSelf(user, studentIdParam);
        return studentIdParam;
    }

    private String buildStudentComment(String name, BizScore r, double z) {
        double total = r.getTotal().doubleValue();
        double exp = r.getExperiment() == null ? total : r.getExperiment().doubleValue();
        double fin = r.getFinalExam() == null ? total : r.getFinalExam().doubleValue();
        if (total >= 90.0) {
            return name + "表现卓越（Z=" + bd2(z) + "），各分项均衡扎实，具备深造与学科竞赛潜力。";
        }
        if (total < 60.0) {
            return name + "本课程未达及格线（总分 " + r.getTotal() + "），期末与基础概念掌握薄弱，建议约谈辅导并制定补考计划。";
        }
        if (exp - fin >= 12.0) {
            return name + "动手实践能力较强（实验 " + r.getExperiment() + "），但期末闭卷发挥偏弱（期末 " + r.getFinalExam() + "），需加强理论体系梳理。";
        }
        if (fin - exp >= 12.0) {
            return name + "理论应试基础扎实（期末 " + r.getFinalExam() + "），建议在平时实验与工程实践环节投入更多精力。";
        }
        if (z >= 0.0) {
            return name + "学习状态稳健，成绩位于班级中上游，可进一步冲刺高分段。";
        }
        return name + "整体成绩处于及格边缘或中下游区间，建议加强平时作业巩固与课后答疑。";
    }

    private double mean(List<Double> vals) {
        if (vals.isEmpty()) return 0.0;
        double s = 0.0;
        for (double v : vals) s += v;
        return s / vals.size();
    }

    private double stdDev(List<Double> vals, double mean) {
        if (vals.size() <= 1) return 0.0;
        double sumSq = 0.0;
        for (double v : vals) {
            double d = v - mean;
            sumSq += d * d;
        }
        return Math.sqrt(sumSq / vals.size());
    }

    private BigDecimal gpaToApproxScore(BigDecimal gpa) {
        double g = gpa.doubleValue();
        if (g >= 4.0) return new BigDecimal("95.0");
        double approx = 55.0 + g * 10.0;
        return bd1(Math.max(50.0, Math.min(98.0, approx)));
    }

    private BigDecimal bd1(double v) {
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP);
    }

    private BigDecimal bd2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }
}
