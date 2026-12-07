package com.cqu.webgrade.dao;

import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.util.List;

/**
 * 选课 DAO：选课关系直接对应 biz_score 行（草稿即选课记录）。
 * <p>
 * 设计取舍：实验一里"选课"与"成绩"是两条数据，这里合并为一条
 * biz_score 行——选课即创建草稿成绩行，退课删除该行；
 * 已发布（status=1）禁止退课。简化模型且满足业务闭环。
 */
public class SelectDao {

    private final JdbcTemplate jdbc;

    public SelectDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 选课名单行（联学生信息） */
    public record SelectRow(long scoreId, long studentId, String sno, String studentName,
                            String adminClass, String className, long classId) {}

    private static SelectRow map(ResultSet rs) throws Exception {
        return new SelectRow(rs.getLong("id"), rs.getLong("student_id"), rs.getString("sno"),
                rs.getString("name"), rs.getString("admin_class"), rs.getString("class_name"),
                rs.getLong("class_id"));
    }

    private static final String BASE = """
            SELECT s.id, s.student_id, st.sno, st.name, st.admin_class, c.class_name, s.class_id
            FROM biz_score s JOIN biz_student st ON st.id = s.student_id
            JOIN biz_class c ON c.id = s.class_id
            """;

    /** 班级选课名单 */
    public List<SelectRow> listByClass(long classId) {
        return jdbc.query(BASE + " WHERE s.class_id=? ORDER BY st.sno", SelectDao::map, classId);
    }

    /** 学生已选班级 */
    public List<SelectRow> listByStudent(long studentId) {
        return jdbc.query(BASE + " WHERE s.student_id=? ORDER BY s.class_id", SelectDao::map, studentId);
    }

    /** 班级已选人数 */
    public long countOfClass(long classId) {
        return jdbc.queryLong("SELECT COUNT(*) FROM biz_score WHERE class_id=?", classId);
    }

    /** 是否已选 */
    public boolean exists(long studentId, long classId) {
        Long n = jdbc.queryLong("SELECT COUNT(*) FROM biz_score WHERE student_id=? AND class_id=?", studentId, classId);
        return n != null && n > 0;
    }

    /** 选课（建草稿行） */
    public long select(long studentId, long classId) {
        return jdbc.insert("INSERT INTO biz_score(student_id, class_id, status) VALUES(?,?,0)", studentId, classId);
    }

    /** 退课（已发布行由 Service 校验禁止后才会调用） */
    public int drop(long studentId, long classId) {
        return jdbc.update("DELETE FROM biz_score WHERE student_id=? AND class_id=? AND status=0", studentId, classId);
    }
}
