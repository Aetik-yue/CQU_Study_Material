package com.cqu.gradeboot.stats.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradeboot.biz.ScoreStatus;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.biz.service.DataScopeResolver;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.RoleCode;
import com.cqu.gradeboot.security.DataScope;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import com.cqu.gradeboot.stats.vo.BinVO;
import com.cqu.gradeboot.stats.vo.ClassCompareVO;
import com.cqu.gradeboot.stats.vo.ClassStatsVO;
import com.cqu.gradeboot.stats.vo.RadarVO;
import com.cqu.gradeboot.stats.vo.TopStudentVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 统计分析 Service（M5.4：radar / 班级统计 / 大屏对比）。
 *
 * <p>包结构说明（契约交付物允许分设）：本包聚合全部统计端点
 * （radar/class/bigscreen），与 biz/score 的排名端点分设——统计是只读聚合
 * （权限码 stats:view，TEACHER/ADMIN），与成绩录入写链路（score:*）无交集；
 * 分包让 URL 规则表的两条泛规则（/api/stats/** → stats:view、
 * /api/rank/** → rank:view）各归其位。</p>
 *
 * <p>数据权限：</p>
 * <ul>
 *   <li>radar：ADMIN 放行；STUDENT 走 {@code assertStudentSelf}（仅本人，
 *       实际被 stats:view 码拦截，保留纵深防御）；TEACHER 目标学生必须在
 *       本人任教班中有成绩行（用 {@code findTaughtClassIdsByUserId} 判定，
 *       不复制档案反查）。</li>
 *   <li>class/bigscreen：stats:view 码本身即 TEACHER/ADMIN 专属，班级统计
 *       为聚合口径（无个人明细），不做班级数据权限收缩（与 plan §5.1 口径一致）。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
@Service
public class StatsService {

    /** 指标名数组（契约钉死，顺序对应四分项） */
    private static final List<String> INDICATORS = Arrays.asList("平时", "期中", "实验", "期末");

    /** 直方图五段标签（契约钉死顺序） */
    private static final String[] BIN_LABELS = {"0-59", "60-69", "70-79", "80-89", "90-100"};

    /** 统计 rate 保留小数位（百分数两位小数） */
    private static final int RATE_SCALE = 2;

    /** 成绩 Mapper（统计聚合 SQL） */
    private final BizScoreMapper bizScoreMapper;

    /** 学生 Mapper（radar 学生存在性） */
    private final BizStudentMapper bizStudentMapper;

    /** 数据权限判定公共组件（findTaughtClassIdsByUserId / assertStudentSelf 复用） */
    private final DataScopeResolver dataScopeResolver;

    /**
     * 构造注入全部依赖。
     *
     * @param bizScoreMapper    成绩 Mapper
     * @param bizStudentMapper  学生 Mapper
     * @param dataScopeResolver 数据权限判定组件
     */
    public StatsService(BizScoreMapper bizScoreMapper,
                        BizStudentMapper bizStudentMapper,
                        DataScopeResolver dataScopeResolver) {
        this.bizScoreMapper = bizScoreMapper;
        this.bizStudentMapper = bizStudentMapper;
        this.dataScopeResolver = dataScopeResolver;
    }

    /**
     * 雷达图数据对（GET /api/stats/radar/{studentId}）。
     *
     * <p>student = 该生全部已发布行的四项平均（某项全缺失为 null——ECharts
     * radar null 容错）；classAvg = 该生成绩所属班级集合的全体已发布行四项平均
     * （Java 聚合，SQL AVG 无法区分"空集 0"与"全缺失 null"）。</p>
     *
     * @param studentId 目标学生档案 id
     * @return 雷达数据 VO
     * @throws BizException 403 越权 / 404 学生不存在
     */
    public RadarVO radar(Long studentId) {
        assertRadarReadable(studentId);
        if (bizStudentMapper.selectById(studentId) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "学生不存在：id=" + studentId);
        }
        // 1) 本人已发布成绩行
        List<BizScore> mine = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getStudentId, studentId)
                .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode()));
        Set<Long> classIds = mine.stream().map(BizScore::getClassId)
                .filter(cid -> cid != null && cid != 0L).collect(Collectors.toSet());
        // 2) 所属班级集合的全体已发布行（一次 IN 查询，禁止循环点查）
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

    /**
     * 班级成绩统计（GET /api/stats/class/{id}）。
     *
     * <p>avg/max/min/passRate/excellentRate 一条聚合 SQL；bins 五段直方图
     * （SQL GROUP BY 可能缺空段，Java 补齐固定五段顺序）；rate 百分数两位小数。</p>
     *
     * @param classId 教学班 id
     * @return 班级统计 VO
     */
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
        // rate 统一两位小数（SQL 返回带多位精度）
        stats.setPassRate(scaleRate(stats.getPassRate()));
        stats.setExcellentRate(scaleRate(stats.getExcellentRate()));
        stats.setBins(buildBins(bizScoreMapper.selectClassBins(classId)));
        return stats;
    }

    /**
     * 全部教学班已发布成绩对比（GET /api/stats/bigscreen，深色大屏数据源）。
     *
     * <p>班粒度聚合一条 SQL（无已发布成绩的班不出现）+ ROW_NUMBER 窗口
     * Top10 一条 SQL，Java 按 classId 分组回填。</p>
     *
     * @return 班级对比列表（按班级 id 升序）
     */
    public List<ClassCompareVO> bigscreen() {
        List<ClassCompareVO> rows = bizScoreMapper.selectClassCompare();
        if (rows.isEmpty()) {
            return rows;
        }
        // Top10 行按班分组，回填到各班 VO（一次窗口 SQL，禁止循环查询）
        List<TopStudentVO> topRows = bizScoreMapper.selectTop10Rows();
        Map<Long, List<TopStudentVO>> topByClass = new LinkedHashMap<>();
        for (TopStudentVO row : topRows) {
            topByClass.computeIfAbsent(row.getClassId(), k -> new ArrayList<>()).add(row);
        }
        for (ClassCompareVO row : rows) {
            row.setPassRate(scaleRate(row.getPassRate()));
            row.setExcellentRate(scaleRate(row.getExcellentRate()));
            row.setTop10(topByClass.getOrDefault(row.getClassId(), List.of()));
        }
        return rows;
    }

    /**
     * radar 数据权限断言（口径见类 Javadoc）。
     *
     * @param studentId 目标学生档案 id
     * @throws BizException 403 越权
     */
    private void assertRadarReadable(Long studentId) {
        LoginUser user = UserContext.getRequired();
        if (user.getDataScope() == DataScope.ALL) {
            return; // ADMIN 放行
        }
        if (user.getRoles().contains(RoleCode.STUDENT)) {
            // 学生仅本人（stats:view 码 STUDENT 未授，纵深防御保留）
            dataScopeResolver.assertStudentSelf(user, studentId);
            return;
        }
        if (user.getRoles().contains(RoleCode.TEACHER)) {
            // 教师：目标学生须在本人任教班中有成绩行（复用任教班解析，不复制档案反查）
            Set<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId())
                    .stream().collect(Collectors.toSet());
            if (taught.isEmpty()) {
                throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人任教班学生的成绩分析");
            }
            long count = bizScoreMapper.selectCount(new LambdaQueryWrapper<BizScore>()
                    .eq(BizScore::getStudentId, studentId)
                    .in(BizScore::getClassId, taught));
            if (count == 0) {
                throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人任教班学生的成绩分析");
            }
            return;
        }
        throw new BizException(ErrorCode.FORBIDDEN, "没有查看成绩分析的权限");
    }

    /**
     * 四分项平均（Java 聚合）：逐项忽略 null 求均值；
     * 某项全缺失输出 null（student 口径），整体空集输出全 null；
     * classAvg 口径空集输出全 0（allowZero）。
     *
     * @param rows      成绩行
     * @param nullAware true=学生口径（全缺失为 null）；false=班级口径（空集 0）
     * @return 四项均值列表（顺序对应 indicators）
     */
    private List<BigDecimal> averageComponents(List<BizScore> rows, boolean nullAware) {
        List<BigDecimal> result = new ArrayList<>(4);
        for (int component = 0; component < 4; component++) {
            BigDecimal sum = BigDecimal.ZERO;
            int counted = 0;
            for (BizScore row : rows) {
                BigDecimal value = pickComponent(row, component);
                if (value != null) {
                    sum = sum.add(value);
                    counted++;
                }
            }
            if (counted == 0) {
                // 该项无任何已发布数据：学生口径 null（radar 容错），班级口径 0
                result.add(nullAware ? null : BigDecimal.ZERO);
            } else {
                result.add(sum.divide(new BigDecimal(counted), 1, RoundingMode.HALF_UP));
            }
        }
        return result;
    }

    /**
     * 按序取四分项（0 平时 / 1 期中 / 2 实验 / 3 期末）。
     *
     * @param row       成绩行
     * @param component 分项序号
     * @return 分项值
     */
    private BigDecimal pickComponent(BizScore row, int component) {
        switch (component) {
            case 0:
                return row.getOrdinary();
            case 1:
                return row.getMidTerm();
            case 2:
                return row.getExperiment();
            default:
                return row.getFinalExam();
        }
    }

    /**
     * 组装五段直方图（SQL 可能缺空段，按契约标签顺序补齐 0 计数）。
     *
     * @param rows SQL 分箱结果
     * @return 恒 5 个元素的分箱列表
     */
    private List<BinVO> buildBins(List<BinVO> rows) {
        Map<String, Long> countByLabel = rows == null ? Map.of()
                : rows.stream().collect(Collectors.toMap(
                        BinVO::getLabel, BinVO::getCount, (a, b) -> a, LinkedHashMap::new));
        List<BinVO> bins = new ArrayList<>(BIN_LABELS.length);
        for (String label : BIN_LABELS) {
            BinVO bin = new BinVO();
            bin.setLabel(label);
            bin.setCount(countByLabel.getOrDefault(label, 0L));
            bins.add(bin);
        }
        return bins;
    }

    /**
     * rate 百分数统一两位小数（HALF_UP）。
     *
     * @param rate 原值
     * @return 两位小数的百分数
     */
    private BigDecimal scaleRate(BigDecimal rate) {
        return rate == null ? BigDecimal.ZERO : rate.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }
}
