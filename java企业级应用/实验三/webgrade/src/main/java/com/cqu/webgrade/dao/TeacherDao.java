package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.Teacher;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.util.List;

/**
 * 教师 DAO（biz_teacher）。
 */
public class TeacherDao {

    private final JdbcTemplate jdbc;

    public TeacherDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Teacher map(ResultSet rs) throws Exception {
        Teacher t = new Teacher();
        t.setId(rs.getLong("id"));
        t.setTno(rs.getString("tno"));
        t.setName(rs.getString("name"));
        t.setTitle(rs.getString("title"));
        t.setDept(rs.getString("dept"));
        t.setStatus(rs.getInt("status"));
        t.setUserId(rs.getObject("user_id") == null ? null : rs.getLong("user_id"));
        t.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        return t;
    }

    private static final String COLS = "id,tno,name,title,dept,status,user_id,create_time";

    public List<Teacher> page(String keyword, int offset, int size) {
        String kw = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return jdbc.query("SELECT " + COLS + " FROM biz_teacher WHERE status=1 AND (tno LIKE ? OR name LIKE ?) "
                + "ORDER BY tno LIMIT ? OFFSET ?", TeacherDao::map, kw, kw, size, offset);
    }

    public long count(String keyword) {
        String kw = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return jdbc.queryLong("SELECT COUNT(*) FROM biz_teacher WHERE status=1 AND (tno LIKE ? OR name LIKE ?)", kw, kw);
    }

    public Teacher findById(long id) {
        return jdbc.queryOne("SELECT " + COLS + " FROM biz_teacher WHERE id=? AND status=1", TeacherDao::map, id);
    }

    public Teacher findByTno(String tno) {
        return jdbc.queryOne("SELECT " + COLS + " FROM biz_teacher WHERE tno=? AND status=1", TeacherDao::map, tno);
    }

    /** 按登录账号查（教师登录后定位本人） */
    public Teacher findByUserId(long userId) {
        return jdbc.queryOne("SELECT " + COLS + " FROM biz_teacher WHERE user_id=? AND status=1", TeacherDao::map, userId);
    }

    public List<Teacher> findAll() {
        return jdbc.query("SELECT " + COLS + " FROM biz_teacher WHERE status=1 ORDER BY tno", TeacherDao::map);
    }

    public long insert(Teacher t) {
        return jdbc.insert("INSERT INTO biz_teacher(tno,name,title,dept,user_id) VALUES(?,?,?,?,?)",
                t.getTno(), t.getName(), t.getTitle(), t.getDept(), t.getUserId());
    }

    public int update(Teacher t) {
        return jdbc.update("UPDATE biz_teacher SET name=?, title=?, dept=? WHERE id=?",
                t.getName(), t.getTitle(), t.getDept(), t.getId());
    }

    public int delete(long id) {
        return jdbc.update("UPDATE biz_teacher SET status=0 WHERE id=?", id);
    }
}
