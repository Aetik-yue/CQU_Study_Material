package com.cqu.gradecloud.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.biz.entity.BizScore;
import com.cqu.gradecloud.biz.score.vo.MyScoreVO;
import com.cqu.gradecloud.biz.score.vo.RankVO;
import com.cqu.gradecloud.stats.vo.BinVO;
import com.cqu.gradecloud.stats.vo.ClassCompareVO;
import com.cqu.gradecloud.stats.vo.ClassStatsVO;
import com.cqu.gradecloud.stats.vo.TopStudentVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 成绩 Mapper（单库 {@code gradecloud_score}，零跨库 JOIN）。
 *
 * <p>保留 MySQL 8 原生窗口函数 {@code RANK() OVER} 与 {@code ROW_NUMBER() OVER}
 * 在成绩单库内高效计算排名与直方图分箱；学生姓名、课程名称、教师姓名等主数据
 * 均由 Service 层经 {@code AcademicInternalClient} 批量拉取组装。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface BizScoreMapper extends BaseMapper<BizScore> {

    @Select("SELECT sc.student_id AS studentId, sc.total AS total, "
            + "RANK() OVER (ORDER BY sc.total DESC) AS `rank`, "
            + "COUNT(*) OVER () AS totalCount "
            + "FROM biz_score sc "
            + "WHERE sc.class_id = #{classId} AND sc.status = 1 AND sc.total IS NOT NULL "
            + "ORDER BY sc.total DESC, sc.student_id")
    List<RankVO> selectClassRank(@Param("classId") Long classId);

    @Select("SELECT sc.class_id AS classId, sc.student_id AS studentId, "
            + "sc.ordinary, sc.mid_term AS midTerm, sc.experiment, sc.final_exam AS finalExam, "
            + "sc.total, sc.grade, sc.status, sc.published_at AS publishedAt, "
            + "ranked.`rank` AS `rank`, ranked.totalCount AS totalCount "
            + "FROM biz_score sc "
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

    @Select("SELECT COALESCE(AVG(sc.total), 0) AS avg, "
            + "COALESCE(MAX(sc.total), 0) AS max, "
            + "COALESCE(MIN(sc.total), 0) AS min, "
            + "COALESCE(SUM(CASE WHEN sc.total >= 60 THEN 1 ELSE 0 END) * 100.0 / COUNT(*), 0) AS passRate, "
            + "COALESCE(SUM(CASE WHEN sc.total >= 90 THEN 1 ELSE 0 END) * 100.0 / COUNT(*), 0) AS excellentRate "
            + "FROM biz_score sc "
            + "WHERE sc.class_id = #{classId} AND sc.status = 1 AND sc.total IS NOT NULL")
    ClassStatsVO selectClassStats(@Param("classId") Long classId);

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

    @Select("SELECT sc.class_id AS classId, "
            + "COALESCE(AVG(sc.total), 0) AS avg, "
            + "COALESCE(SUM(CASE WHEN sc.total >= 60 THEN 1 ELSE 0 END) * 100.0 / COUNT(sc.id), 0) AS passRate, "
            + "COALESCE(SUM(CASE WHEN sc.total >= 90 THEN 1 ELSE 0 END) * 100.0 / COUNT(sc.id), 0) AS excellentRate "
            + "FROM biz_score sc "
            + "WHERE sc.status = 1 AND sc.total IS NOT NULL "
            + "GROUP BY sc.class_id ORDER BY sc.class_id")
    List<ClassCompareVO> selectClassCompareRaw();

    @Select("SELECT t.classId AS classId, t.studentId AS studentId, t.total AS total FROM ( "
            + "SELECT sc.class_id AS classId, sc.student_id AS studentId, sc.total AS total, "
            + "ROW_NUMBER() OVER (PARTITION BY sc.class_id ORDER BY sc.total DESC, sc.id ASC) AS rn "
            + "FROM biz_score sc "
            + "WHERE sc.status = 1 AND sc.total IS NOT NULL "
            + ") t WHERE t.rn <= 10 "
            + "ORDER BY t.classId, t.rn")
    List<TopStudentVO> selectTop10RowsRaw();
}
