package com.cqu.gradeboot.biz.score.service;

import com.cqu.gradeboot.biz.entity.BizStudent;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.biz.mapper.row.GpaScoreRow;
import com.cqu.gradeboot.biz.score.vo.GpaNeighborVO;
import com.cqu.gradeboot.biz.score.vo.GpaRankVO;
import com.cqu.gradeboot.biz.score.vo.MyScoreVO;
import com.cqu.gradeboot.biz.score.vo.RankVO;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import com.cqu.gradeboot.stats.service.StatsService;
import com.cqu.gradeboot.stats.vo.RadarVO;
import com.cqu.gradeboot.strategy.GpaPolicy;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 排名查询 Service（M5.3：班级排名 / 本人成绩单 / 行政班 GPA 排名）。
 *
 * <p>包结构说明（契约交付物允许分设）：排名三类端点按语义归入
 * {@code biz/score/controller/RankController}（教师视角班级排名，
 * rank:view）与 {@code biz/score/controller/MyScoreController}
 * （学生视角本人成绩单 + 本人 GPA 名次 + M5 契约补齐的学生本人雷达
 * /api/my/radar，my:score）——二者共享本 Service 的排名解析能力；
 * 其余统计类端点（班级统计/大屏/指定学生雷达）在独立 stats 包
 * {@code StatsController}，权限码 stats:view。本 Service 的 myRadar
 * 仅复用 {@code StatsService.radar} 的四分项聚合实现（权限码仍 my:score，
 * 不引入 stats:view）。</p>
 *
 * <p>数据权限：班级排名走 {@code DataScopeResolver.assertClassReadable}
 * （TEACHER 仅任教班 / ADMIN 放行）；学生端三类（my/scores、rank/gpa、
 * my/radar）的 studentId 一律由 {@code DataScopeResolver.findStudentIdByUserId}
 * 从登录账号反查本人档案，<strong>不信任任何请求参数</strong>（隐私口径）。</p>
 *
 * <p>名次语义：RANK() 窗口（并列同名次、后跳号）——班级排名在 SQL 窗口完成；
 * GPA 排名因绩点映射是 Java 分段逻辑，在 Java 侧按同语义计算。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class RankService {

    /** 成绩 Mapper（RANK() 窗口 SQL / GPA 行投影） */
    private final BizScoreMapper bizScoreMapper;

    /** 学生 Mapper（本人档案反查 + 行政班读取） */
    private final BizStudentMapper bizStudentMapper;

    /** 数据权限判定公共组件（assertClassReadable / findStudentIdByUserId 收口） */
    private final com.cqu.gradeboot.biz.service.DataScopeResolver dataScopeResolver;

    /** GPA 策略（映射表 + 加权计算收口） */
    private final GpaPolicy gpaPolicy;

    /** 统计分析 Service（myRadar 复用其 radar 四分项聚合，禁止复制实现） */
    private final StatsService statsService;

    /**
     * 构造注入全部依赖。
     *
     * @param bizScoreMapper    成绩 Mapper
     * @param bizStudentMapper  学生 Mapper
     * @param dataScopeResolver 数据权限判定组件
     * @param gpaPolicy         GPA 策略
     * @param statsService      统计分析 Service（本人雷达聚合复用）
     */
    public RankService(BizScoreMapper bizScoreMapper,
                       BizStudentMapper bizStudentMapper,
                       com.cqu.gradeboot.biz.service.DataScopeResolver dataScopeResolver,
                       GpaPolicy gpaPolicy,
                       StatsService statsService) {
        this.bizScoreMapper = bizScoreMapper;
        this.bizStudentMapper = bizStudentMapper;
        this.dataScopeResolver = dataScopeResolver;
        this.gpaPolicy = gpaPolicy;
        this.statsService = statsService;
    }

    /**
     * 班级排名列表（GET /api/rank/class/{id}）。
     *
     * <p>SQL：RANK() OVER (ORDER BY total DESC) 窗口（并列同名次、后跳号），
     * COUNT(*) OVER () 一次性取总人数；仅 status=1 已发布成绩。</p>
     *
     * @param classId 教学班 id
     * @return 排名列表（总分降序）
     * @throws BizException 403 越权（TEACHER 非任教班）
     */
    public List<RankVO> classRank(Long classId) {
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        return bizScoreMapper.selectClassRank(classId);
    }

    /**
     * 本人成绩单（GET /api/my/scores）。
     *
     * <p>studentId 由登录账号反查本人档案（不信任请求参数）；含草稿行，
     * <strong>rank/totalCount 仅 status=1 计算、草稿恒 null</strong>
     * （隐私口径，SQL CASE 窗口实现）。每行回填本人 studentId
     * （M5 契约补齐新增字段，供学生端雷达取本人档案 id，与
     * /api/my/radar、/api/stats/radar/{studentId} 路径口径一致）。</p>
     *
     * @return 本人全部选课成绩行（按班级升序）
     * @throws BizException 403 未绑定学生档案
     */
    public List<MyScoreVO> myScores() {
        Long selfId = requireCurrentStudentId();
        List<MyScoreVO> rows = bizScoreMapper.selectMyScores(selfId);
        // M5 契约补齐：SQL 投影不含 student_id，逐行回填本人档案 id（同一登录态恒同值）
        for (MyScoreVO row : rows) {
            row.setStudentId(selfId);
        }
        return rows;
    }

    /**
     * 学生本人雷达（GET /api/my/radar，M5 契约补齐新增）。
     *
     * <p>背景：/api/stats/radar/{studentId} 挂 stats:view（仅 TEACHER/ADMIN），
     * STUDENT 查本人雷达被 URL 级拦截（403）。本端点挂 my:score（STUDENT 全量
     * 授码），studentId 一律取 {@code UserContext} 本人档案 id（不信任请求参数），
     * 聚合逻辑复用 {@code StatsService.radar}（indicators/student/classAvg
     * 与 RadarVO 字段完全一致，前端消费零改动）。</p>
     *
     * @return 本人雷达数据 VO（同一 RadarVO 契约）
     * @throws BizException 403 未绑定学生档案
     */
    public RadarVO myRadar() {
        Long selfId = requireCurrentStudentId();
        return statsService.radar(selfId);
    }

    /**
     * 行政班 GPA 排名（GET /api/rank/gpa）。
     *
     * <p>流程：本人档案 → 行政班名 → SQL 拉全班已发布（status=1）成绩-学分行 →
     * Java 按 studentId 分组经 {@code GpaPolicy.computeGpa} 加权 → RANK 语义
     * （并列同名次）排序 → 组装本人名次 + 前后各 1 名脱敏邻居。</p>
     *
     * <p>脱敏口径：邻居姓名仅取首字 + "*"（如 张*）；边界名次（第 1 名/
     * 最后一名）邻居数组对应侧缺省。</p>
     *
     * @return 本人 GPA 排名 VO
     * @throws BizException 403 未绑定学生档案 / 400 未设行政班或无已发布成绩
     */
    public GpaRankVO gpaRank() {
        Long selfId = requireCurrentStudentId();
        BizStudent self = bizStudentMapper.selectById(selfId);
        if (self == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定学生档案");
        }
        String adminClass = self.getAdminClass();
        if (adminClass == null || adminClass.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "本人档案未设置行政班，无法计算 GPA 排名");
        }
        // 1) 行政班全体学生的已发布成绩行（一次 SQL）
        List<GpaScoreRow> rows = bizScoreMapper.selectGpaRows(adminClass);
        if (rows.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "行政班暂无已发布成绩，无法计算 GPA 排名");
        }
        // 2) 按 studentId 分组（LinkedHashMap 保持首现顺序，供稳定排序前的装配）
        Map<Long, List<GpaScoreRow>> byStudent = new LinkedHashMap<>();
        Map<Long, String> nameByStudent = new LinkedHashMap<>();
        for (GpaScoreRow row : rows) {
            byStudent.computeIfAbsent(row.getStudentId(), k -> new ArrayList<>()).add(row);
            nameByStudent.putIfAbsent(row.getStudentId(), row.getStudentName());
        }
        // 3) 逐生加权 GPA（GpaPolicy 收口，禁止此处内联映射表）
        List<GpaEntry> entries = new ArrayList<>(byStudent.size());
        for (Map.Entry<Long, List<GpaScoreRow>> entry : byStudent.entrySet()) {
            List<GpaPolicy.Pair> pairs = entry.getValue().stream()
                    .map(row -> new GpaPolicy.Pair(row.getTotal(), row.getCredit()))
                    .collect(java.util.stream.Collectors.toList());
            entries.add(new GpaEntry(entry.getKey(),
                    nameByStudent.get(entry.getKey()),
                    gpaPolicy.computeGpa(pairs),
                    entry.getValue().size()));
        }
        // 4) GPA 降序、studentId 升序稳定排序；RANK 语义：并列同名次（后跳号）
        entries.sort(Comparator
                .comparing((GpaEntry e) -> e.gpa).reversed()
                .thenComparing(e -> e.studentId));
        for (int i = 0; i < entries.size(); i++) {
            GpaEntry current = entries.get(i);
            if (i > 0 && current.gpa.compareTo(entries.get(i - 1).gpa) == 0) {
                current.rank = entries.get(i - 1).rank; // 与前一名并列，同名次
            } else {
                current.rank = (long) (i + 1); // 新名次 = 已出现人数 + 1
            }
        }
        // 5) 定位本人行
        GpaEntry mine = null;
        int mineIndex = -1;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).studentId.equals(selfId)) {
                mine = entries.get(i);
                mineIndex = i;
                break;
            }
        }
        if (mine == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "本人暂无已发布成绩，无法计算 GPA 排名");
        }
        // 6) 组装 VO（邻居 = 排名前后各 1 人，姓名脱敏首字 + *）
        GpaRankVO vo = new GpaRankVO();
        vo.setAdminClass(adminClass);
        vo.setGpa(mine.gpa);
        vo.setRank(mine.rank);
        vo.setTotalCount((long) entries.size());
        vo.setPublishedCourseCount((long) mine.courseCount);
        List<GpaNeighborVO> neighbors = new ArrayList<>(2);
        if (mineIndex > 0) {
            GpaEntry before = entries.get(mineIndex - 1);
            neighbors.add(buildNeighbor(before.rank, before.name, before.gpa));
        }
        if (mineIndex < entries.size() - 1) {
            GpaEntry after = entries.get(mineIndex + 1);
            neighbors.add(buildNeighbor(after.rank, after.name, after.gpa));
        }
        vo.setNeighbors(neighbors);
        return vo;
    }

    /**
     * 组装脱敏邻居 VO。
     *
     * @param position 邻居名次
     * @param name     邻居姓名（原文）
     * @param gpa      邻居 GPA
     * @return 脱敏后的邻居 VO（首字 + *）
     */
    private GpaNeighborVO buildNeighbor(Long position, String name, BigDecimal gpa) {
        GpaNeighborVO neighbor = new GpaNeighborVO();
        neighbor.setPosition(position);
        neighbor.setNameMasked(maskName(name));
        neighbor.setGpa(gpa);
        return neighbor;
    }

    /**
     * 姓名脱敏：保留首字 + "*"（"张伟" → "张*"；单字名同样输出首字 + *）。
     *
     * @param name 原始姓名（null/空返回 "*"）
     * @return 脱敏姓名
     */
    private String maskName(String name) {
        if (name == null || name.isEmpty()) {
            return "*";
        }
        return name.charAt(0) + "*";
    }

    /**
     * 解析当前登录学生档案 id（学生端两类接口的主体判定）。
     *
     * @return 本人学生档案 id
     * @throws BizException 未绑定学生档案（403，与 DataScopeResolver 口径一致）
     */
    private Long requireCurrentStudentId() {
        LoginUser user = UserContext.getRequired();
        Long selfId = dataScopeResolver.findStudentIdByUserId(user.getUserId());
        if (selfId == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定学生档案");
        }
        return selfId;
    }

    /**
     * GPA 排名内部条目（Java 侧 RANK 计算的中间结构，非导出）。
     */
    private static class GpaEntry {

        /** 学生档案 id */
        final Long studentId;

        /** 学生姓名（邻居脱敏用） */
        final String name;

        /** 加权 GPA（2 位小数） */
        final BigDecimal gpa;

        /** 已发布课程数（publishedCourseCount 来源） */
        final int courseCount;

        /** 名次（RANK 语义，排序后回填） */
        Long rank;

        /**
         * 构造。
         *
         * @param studentId   学生档案 id
         * @param name        姓名
         * @param gpa         GPA
         * @param courseCount 已发布课程数
         */
        GpaEntry(Long studentId, String name, BigDecimal gpa, int courseCount) {
            this.studentId = studentId;
            this.name = name;
            this.gpa = gpa;
            this.courseCount = courseCount;
        }
    }
}
