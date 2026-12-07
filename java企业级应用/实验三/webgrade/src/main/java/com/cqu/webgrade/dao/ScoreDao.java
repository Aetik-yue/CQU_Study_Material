package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.Score;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.List;

/**
 * 成绩 DAO（biz_score）：upsert、按班/按人查询、聚合统计。
 */
public class ScoreDao {

    private final JdbcTemplate jdbc;

    public ScoreDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String BASE = """
            SELECT s.*, st.name AS student_name, st.sno AS student_sno, c.class_name AS class_name
            FROM biz_score s
            JOIN biz_student st ON st.id = s.student_id
            JOIN biz_class c ON c.id = s.class_id
            """;

    private static Score map(ResultSet rs) throws Exception {
        Score s = new Score();
        s.setId(rs.getLong("id"));
        s.setStudentId(rs.getLong("student_id"));
        s.setClassId(rs.getLong("class_id"));
        s.setOrdinary(rs.getBigDecimal("ordinary"));
        s.setMid(rs.getBigDecimal("mid"));
        s.setExperiment(rs.getBigDecimal("experiment"));
        s.setFinalExam(rs.getBigDecimal("final_exam"));
        s.setTotal(rs.getBigDecimal("total"));
        s.setGradeLevel(rs.getString("grade_level"));
        s.setStatus(rs.getInt("status"));
        Timestamp p = rs.getTimestamp("publish_time");
        s.setPublishTime(p == null ? null : p.toLocalDateTime());
        s.setOrdinaryTime(getTs(rs, "ordinary_time"));
        s.setMidTime(getTs(rs, "mid_time"));
        s.setExperimentTime(getTs(rs, "experiment_time"));
        s.setFinalTime(getTs(rs, "final_time"));
        s.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        s.setStudentName(rs.getString("student_name"));
        s.setStudentSno(rs.getString("student_sno"));
        s.setClassName(rs.getString("class_name"));
        return s;
    }

    private static java.time.LocalDateTime getTs(ResultSet rs, String col) throws Exception {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toLocalDateTime();
    }

    /** 插入或更新（选课即建草稿行；录入更新分项；发布更新总分与等级） */
    public long upsert(Score s) {
        return jdbc.insert("""
                INSERT INTO biz_score(student_id, class_id, ordinary, mid, experiment, final_exam,
                                      ordinary_time, mid_time, experiment_time, final_time,
                                      total, grade_level)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE
                  ordinary=VALUES(ordinary), mid=VALUES(mid), experiment=VALUES(experiment), final_exam=VALUES(final_exam),
                  ordinary_time=VALUES(ordinary_time), mid_time=VALUES(mid_time),
                  experiment_time=VALUES(experiment_time), final_time=VALUES(final_time),
                  total=VALUES(total), grade_level=VALUES(grade_level)
                """, s.getStudentId(), s.getClassId(), s.getOrdinary(), s.getMid(), s.getExperiment(), s.getFinalExam(),
                s.getOrdinaryTime(), s.getMidTime(), s.getExperimentTime(), s.getFinalTime(),
                s.getTotal(), s.getGradeLevel());
    }

    /** 班级全部成绩（含未选/已选） */
    public List<Score> listByClass(long classId) {
        return jdbc.query(BASE + " WHERE s.class_id=? ORDER BY st.sno", ScoreDao::map, classId);
    }

    /** 某学生某班 */
    public Score findByStudentAndClass(long studentId, long classId) {
        return jdbc.queryOne(BASE + " WHERE s.student_id=? AND s.class_id=?", ScoreDao::map, studentId, classId);
    }

    /** 某学生全部成绩（我的成绩单） */
    public List<Score> listByStudent(long studentId) {
        return jdbc.query(BASE + " WHERE s.student_id=? ORDER BY s.id DESC", ScoreDao::map, studentId);
    }

    /** 某学生已发布成绩（学生端仅可见已发布） */
    public List<Score> listPublishedByStudent(long studentId) {
        return jdbc.query(BASE + " WHERE s.student_id=? AND s.status=1 ORDER BY s.id DESC", ScoreDao::map, studentId);
    }

    /** 批量发布（事务置状态+发布时间） */
    public void publish(long classId) {
        jdbc.tx(tmp -> {
            List<Long> ids = tmp.query("SELECT id FROM biz_score WHERE class_id=? AND status=0", rs -> rs.getLong(1), classId);
            for (Long id : ids) {
                tmp.update("UPDATE biz_score SET status=1, publish_time=NOW() WHERE id=?", id);
            }
        });
    }

    // ===== 聚合统计（统计页/大屏/预警） =====

    /** 班级统计卡片 */
    public record ClassStat(long classId, long cnt, BigDecimal avg, BigDecimal max, BigDecimal min,
                            long passCount, long excellentCount) {
        public double passRate() { return cnt == 0 ? 0 : passCount * 100.0 / cnt; }
        public double excellentRate() { return cnt == 0 ? 0 : excellentCount * 100.0 / cnt; }
    }

    public ClassStat classStat(long classId) {
        return jdbc.queryOne("""
                SELECT class_id, COUNT(*) cnt,
                       AVG(total) avg_v, MAX(total) max_v, MIN(total) min_v,
                       SUM(total>=60) pass_cnt, SUM(total>=90) exc_cnt
                FROM biz_score WHERE class_id=? AND status=1 AND total IS NOT NULL
                """, rs -> new ClassStat(rs.getLong("class_id"), rs.getLong("cnt"),
                rs.getBigDecimal("avg_v"), rs.getBigDecimal("max_v"), rs.getBigDecimal("min_v"),
                rs.getLong("pass_cnt"), rs.getLong("exc_cnt")), classId);
    }

    /** 分数段分布（10 分一段） */
    public record Dist(String range, long count) {}

    public List<Dist> distByClass(long classId) {
        return jdbc.query("""
                SELECT CONCAT(LEAST(FLOOR(total/10)*10, 90), '-', LEAST(FLOOR(total/10)*10+10, 100)) AS rng,
                       COUNT(*) cnt
                FROM biz_score WHERE class_id=? AND status=1 AND total IS NOT NULL
                GROUP BY rng ORDER BY MIN(total)
                """, rs -> new Dist(rs.getString("rng"), rs.getLong("cnt")), classId);
    }

    /** 四分项均值（雷达图班级均值） */
    public BigDecimal[] stageAvgByClass(long classId) {
        return jdbc.queryOne("""
                SELECT AVG(ordinary) a1, AVG(mid) a2, AVG(experiment) a3, AVG(final_exam) a4
                FROM biz_score WHERE class_id=? AND status=1
                """, rs -> new BigDecimal[]{rs.getBigDecimal("a1"), rs.getBigDecimal("a2"),
                rs.getBigDecimal("a3"), rs.getBigDecimal("a4")}, classId);
    }

    /** 预警：已发布成绩中 total<60 的学生 */
    public List<Score> listWarnings(Long teacherId) {
        String sql = BASE + " WHERE s.status=1 AND s.total < 60";
        Object[] args;
        if (teacherId != null) {
            sql += " AND c.teacher_id=?";
            args = new Object[]{teacherId};
        } else {
            args = new Object[0];
        }
        sql += " ORDER BY s.total";
        return jdbc.query(sql, ScoreDao::map, args);
    }
}
