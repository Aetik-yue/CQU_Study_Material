package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.Course;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.util.List;

/**
 * 课程 DAO（biz_course）。
 */
public class CourseDao {

    private final JdbcTemplate jdbc;

    public CourseDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Course map(ResultSet rs) throws Exception {
        Course c = new Course();
        c.setId(rs.getLong("id"));
        c.setCourseNo(rs.getString("course_no"));
        c.setCourseName(rs.getString("course_name"));
        c.setCredit(rs.getBigDecimal("credit"));
        c.setHours(rs.getObject("hours") == null ? null : rs.getInt("hours"));
        c.setCourseType(rs.getString("course_type"));
        c.setStatus(rs.getInt("status"));
        c.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        return c;
    }

    private static final String COLS = "id,course_no,course_name,credit,hours,course_type,status,create_time";

    public List<Course> page(String keyword, int offset, int size) {
        String kw = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return jdbc.query("SELECT " + COLS + " FROM biz_course WHERE status=1 AND (course_no LIKE ? OR course_name LIKE ?) "
                + "ORDER BY course_no LIMIT ? OFFSET ?", CourseDao::map, kw, kw, size, offset);
    }

    public long count(String keyword) {
        String kw = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return jdbc.queryLong("SELECT COUNT(*) FROM biz_course WHERE status=1 AND (course_no LIKE ? OR course_name LIKE ?)", kw, kw);
    }

    public Course findById(long id) {
        return jdbc.queryOne("SELECT " + COLS + " FROM biz_course WHERE id=? AND status=1", CourseDao::map, id);
    }

    public List<Course> findAll() {
        return jdbc.query("SELECT " + COLS + " FROM biz_course WHERE status=1 ORDER BY course_no", CourseDao::map);
    }

    public long insert(Course c) {
        return jdbc.insert("INSERT INTO biz_course(course_no,course_name,credit,hours,course_type) VALUES(?,?,?,?,?)",
                c.getCourseNo(), c.getCourseName(), c.getCredit(), c.getHours(), c.getCourseType());
    }

    public int update(Course c) {
        return jdbc.update("UPDATE biz_course SET course_name=?, credit=?, hours=?, course_type=? WHERE id=?",
                c.getCourseName(), c.getCredit(), c.getHours(), c.getCourseType(), c.getId());
    }

    public int delete(long id) {
        return jdbc.update("UPDATE biz_course SET status=0 WHERE id=?", id);
    }
}
