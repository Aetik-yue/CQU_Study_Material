package com.cqu.gradeboot.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.mapper.row.GpaScoreRow;
import com.cqu.gradeboot.biz.score.vo.MyScoreVO;
import com.cqu.gradeboot.biz.score.vo.RankVO;
import com.cqu.gradeboot.biz.score.vo.ScoreEntryVO;
import com.cqu.gradeboot.stats.vo.BinVO;
import com.cqu.gradeboot.stats.vo.ClassCompareVO;
import com.cqu.gradeboot.stats.vo.ClassStatsVO;
import com.cqu.gradeboot.stats.vo.TopStudentVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 成绩 Mapper（继承 MyBatis-Plus BaseMapper + M5 手写注解 SQL）。
 *
 * <p>M5 复杂查询全部在本 Mapper 以 @Select 注解 SQL 手写（契约钉死）：</p>
 * <ul>
 *   <li>班级排名 / GPA 名次用 <strong>RANK() OVER 窗口函数</strong>（MySQL 8 原生窗口，
 *       并列同名次、后跳号——与教务口径一致）；</li>
 *   <li>统计聚合（班级直方图/大屏对比/Top10）用 GROUP BY 与 ROW_NUMBER() 窗口；</li>
 *   <li>radar 采用 Java 聚合（selectList 后平均，行数小且需要"全 null→null"的
 *       分项容错语义，SQL AVG 无法区分"空集 0"与"全缺失 null"）。</li>
 * </ul>
 *
 * <p>注意：别名 {@code rank} 是 MySQL 8 保留字（窗口函数名），列别名必须反引号；
 * {@code max}/{@code min}/{@code avg}/{@code count} 是函数名但非保留字，可作别名。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface BizScoreMapper extends BaseMapper<BizScore> {

    /**
     * 班级成绩表（join biz_student；含未录全/草稿行——选课即建行，天然覆盖
     * "无成绩行的选课学生"，四项 null 即草稿）。
     *
     * @param classId 教学班 id
     * @return 成绩行列表（按学号升序）
     */
    @Select("SELECT sc.id AS scoreId, sc.student_id AS studentId, st.name AS studentName, "
            + "st.sno AS sno, sc.ordinary, sc.mid_term AS midTerm, sc.experiment, "
            + "sc.final_exam AS finalExam, sc.total, sc.grade, sc.status, "
            + "sc.published_at AS publishedAt "
            + "FROM biz_score sc JOIN biz_student st ON st.id = sc.student_id "
            + "WHERE sc.class_id = #{classId} "
            + "ORDER BY st.sno")
    List<ScoreEntryVO> selectClassScoreEntries(@Param("classId") Long classId);

    /**
     * 单条成绩行 VO（PUT 录入后的回显）。
     *
     * @param scoreId 成绩行 id
     * @return 成绩行 VO；不存在返回 null
     */
    @Select("SELECT sc.id AS scoreId, sc.student_id AS studentId, st.name AS studentName, "
            + "st.sno AS sno, sc.ordinary, sc.mid_term AS midTerm, sc.experiment, "
            + "sc.final_exam AS finalExam, sc.total, sc.grade, sc.status, "
            + "sc.published_at AS publishedAt "
            + "FROM biz_score sc JOIN biz_student st ON st.id = sc.student_id "
            + "WHERE sc.id = #{scoreId}")
    ScoreEntryVO selectScoreEntryById(@Param("scoreId") Long scoreId);

    /**
     * 班级排名（RANK() OVER 窗口函数，MySQL 8；契约 M5.3）。
     *
     * <p>仅统计 status=1 已发布行；RANK() 对并列总分给同名次并跳号
     * （如 96, 96, 91 → 1, 1, 3）；COUNT(*) OVER () 取该班参与排名总人数。
     * 别名 rank 为保留字，必须反引号。</p>
     *
     * @param classId 教学班 id
     * @return 排名列表（总分降序、同分次序稳定）
     */
    @Select("SELECT sc.student_id AS studentId, st.name AS studentName, st.sno AS sno, "
            + "sc.total AS total, "
            + "RANK() OVER (ORDER BY sc.total DESC) AS `rank`, "
            + "COUNT(*) OVER () AS totalCount "
            + "FROM biz_score sc JOIN biz_student st ON st.id = sc.student_id "
            + "WHERE sc.class_id = #{classId} AND sc.status = 1 AND sc.total IS NOT NULL "
            + "ORDER BY sc.total DESC, st.sno")
    List<RankVO> selectClassRank(@Param("classId") Long classId);

    /**
     * 学生本人成绩单（含草稿行；rank/totalCount 仅 status=1 时计算——隐私口径）。
     *
     * <p><strong>修复（截图实测缺陷 1：名次恒"第1名/共1人"）</strong>：原实现把
     * RANK()/COUNT(*) OVER 窗口函数与 {@code WHERE student_id=本人} 写在同层，
     * 而 SQL 语义是 WHERE 先于窗口求值——窗口只看到"本人"的极少行，
     * PARTITION BY class_id, status 退化为"本人单条行的分区"，名次恒 1、
     * 总人数恒 1。</p>
     *
     * <p>现改为<strong>派生表先按全班算窗口、外层再过滤本人</strong>：子查询对
     * 全部 status=1 且 total 非空行计算
     * {@code RANK() OVER (PARTITION BY class_id ORDER BY total DESC)} 与
     * {@code COUNT(*) OVER (PARTITION BY class_id)}（口径与
     * {@link #selectClassRank} 教师端班级排名逐字一致：并列同名次、后跳号），
     * 外层 LEFT JOIN 回本人成绩行（join 键 class_id + student_id）。</p>
     *
     * <p>隐私口径不变：派生表只含 status=1 行，LEFT JOIN 天然使草稿行
     * rank/totalCount 为 NULL（无需 CASE WHEN 置空）——学生看不到未发布名次。</p>
     *
     * @param studentId 本人学生档案 id（DataScopeResolver 解析，不信任请求参数）
     * @return 本人全部选课成绩行（按班级升序）
     */
    @Select("SELECT sc.class_id AS classId, cl.name AS className, co.name AS courseName, "
            + "co.credit AS credit, te.name AS teacherName, "
            + "sc.ordinary, sc.mid_term AS midTerm, sc.experiment, sc.final_exam AS finalExam, "
            + "sc.total, sc.grade, sc.status, sc.published_at AS publishedAt, "
            + "ranked.`rank` AS `rank`, ranked.totalCount AS totalCount "
            + "FROM biz_score sc "
            + "JOIN biz_class cl ON cl.id = sc.class_id "
            + "JOIN biz_course co ON co.id = cl.course_id "
            + "JOIN biz_teacher te ON te.id = cl.teacher_id "
            // 派生表：全班已发布行的名次/总人数（WHERE 前置于窗口导致恒 1/1 的修复）
            + "LEFT JOIN ( "
            + "SELECT class_id, student_id, "
            + "RANK() OVER (PARTITION BY class_id ORDER BY total DESC) AS `rank`, "
            + "COUNT(*) OVER (PARTITION BY class_id) AS totalCount "
            + "FROM biz_score "
            + "WHERE status = 1 AND total IS NOT NULL "
            + ") ranked ON ranked.class_id = sc.class_id AND ranked.student_id = sc.student_id "
            + "WHERE sc.student_id = #{studentId} "
            + "ORDER BY sc.class_id")
    List<MyScoreVO> selectMyScores(@Param("studentId") Long studentId);

    /**
     * 行政班 GPA 排名原始行（join 学生/班级/课程；仅 status=1 且 total 非空）。
     *
     * <p>绩点映射在 Java（{@code GpaPolicy}），本 SQL 只拉行投影——
     * 避免把分段口径复制进 SQL CASE。</p>
     *
     * @param adminClass 行政班名（biz_student.admin_class）
     * @return 成绩-学分行投影列表
     */
    @Select("SELECT sc.student_id AS studentId, st.name AS studentName, "
            + "sc.total AS total, co.credit AS credit "
            + "FROM biz_score sc "
            + "JOIN biz_student st ON st.id = sc.student_id "
            + "JOIN biz_class cl ON cl.id = sc.class_id "
            + "JOIN biz_course co ON co.id = cl.course_id "
            + "WHERE st.admin_class = #{adminClass} AND sc.status = 1 AND sc.total IS NOT NULL")
    List<GpaScoreRow> selectGpaRows(@Param("adminClass") String adminClass);

    /**
     * 班级成绩统计聚合（一条 SQL 返回 avg/max/min/passRate/excellentRate；
     * 仅 status=1 且 total 非空）。空班除零由 MySQL 返回 NULL + COALESCE 兜 0。
     *
     * <p>rate 口径：百分数 double（两位小数在 Service setScale），
     * 及格 = total >= 60，优秀 = total >= 90。</p>
     *
     * @param classId 教学班 id
     * @return 聚合行；无已发布成绩时各列为 COALESCE 的 0
     */
    @Select("SELECT COALESCE(AVG(sc.total), 0) AS avg, "
            + "COALESCE(MAX(sc.total), 0) AS max, "
            + "COALESCE(MIN(sc.total), 0) AS min, "
            + "COALESCE(SUM(CASE WHEN sc.total >= 60 THEN 1 ELSE 0 END) * 100.0 / COUNT(*), 0) AS passRate, "
            + "COALESCE(SUM(CASE WHEN sc.total >= 90 THEN 1 ELSE 0 END) * 100.0 / COUNT(*), 0) AS excellentRate "
            + "FROM biz_score sc "
            + "WHERE sc.class_id = #{classId} AND sc.status = 1 AND sc.total IS NOT NULL")
    ClassStatsVO selectClassStats(@Param("classId") Long classId);

    /**
     * 班级分数直方图分箱（0-59/60-69/70-79/80-89/90-100 五段）。
     *
     * <p>CASE 分段左闭右开（上界归下一段）；GROUP BY 后<strong>可能缺空段</strong>
     * （如无不及格样本则缺 0-59 行）——由 Service 补齐五段顺序。</p>
     *
     * @param classId 教学班 id
     * @return 分箱计数（每行 {label, count}）
     */
    @Select("SELECT CASE WHEN sc.total < 60 THEN '0-59' "
            + "WHEN sc.total < 70 THEN '60-69' "
            + "WHEN sc.total < 80 THEN '70-79' "
            + "WHEN sc.total < 90 THEN '80-89' "
            + "ELSE '90-100' END AS label, "
            + "COUNT(*) AS `count` "
            + "FROM biz_score sc "
            + "WHERE sc.class_id = #{classId} AND sc.status = 1 AND sc.total IS NOT NULL "
            + "GROUP BY label")
    List<BinVO> selectClassBins(@Param("classId") Long classId);

    /**
     * 全部教学班已发布成绩对比聚合（大屏，M5.4）。
     *
     * <p>INNER JOIN biz_score 使<strong>无已发布成绩的教学班不出现</strong>
     * （对比口径）；rate 与 {@link #selectClassStats} 同口径。</p>
     *
     * @return 每班一行（按班级 id 升序）
     */
    @Select("SELECT cl.id AS classId, cl.name AS className, co.name AS courseName, "
            + "te.name AS teacherName, "
            + "COALESCE(AVG(sc.total), 0) AS avg, "
            + "COALESCE(SUM(CASE WHEN sc.total >= 60 THEN 1 ELSE 0 END) * 100.0 / COUNT(sc.id), 0) AS passRate, "
            + "COALESCE(SUM(CASE WHEN sc.total >= 90 THEN 1 ELSE 0 END) * 100.0 / COUNT(sc.id), 0) AS excellentRate "
            + "FROM biz_class cl "
            + "JOIN biz_course co ON co.id = cl.course_id "
            + "JOIN biz_teacher te ON te.id = cl.teacher_id "
            + "JOIN biz_score sc ON sc.class_id = cl.id AND sc.status = 1 AND sc.total IS NOT NULL "
            + "GROUP BY cl.id, cl.name, co.name, te.name "
            + "ORDER BY cl.id")
    List<ClassCompareVO> selectClassCompare();

    /**
     * 每班总分 Top10（ROW_NUMBER() 窗口按班分区取前 10；并列分按 id 稳定排序）。
     *
     * <p>返回行携带 classId 供 Service 分组回填到各班的 top10 数组；
     * classId 在 {@link TopStudentVO} 标注 @JsonIgnore，不进契约载荷。</p>
     *
     * @return 全部班级的 Top10 行（班级升序、名次升序）
     */
    @Select("SELECT t.classId AS classId, t.studentName AS studentName, t.total AS total FROM ( "
            + "SELECT sc.class_id AS classId, st.name AS studentName, sc.total AS total, "
            + "ROW_NUMBER() OVER (PARTITION BY sc.class_id ORDER BY sc.total DESC, sc.id ASC) AS rn "
            + "FROM biz_score sc JOIN biz_student st ON st.id = sc.student_id "
            + "WHERE sc.status = 1 AND sc.total IS NOT NULL "
            + ") t WHERE t.rn <= 10 "
            + "ORDER BY t.classId, t.rn")
    List<TopStudentVO> selectTop10Rows();
}
