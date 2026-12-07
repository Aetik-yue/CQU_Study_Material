package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.Student;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.util.List;

/**
 * 学生 DAO（biz_student）。
 */
public class StudentDao {

    private final JdbcTemplate jdbc;

    public StudentDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Student map(ResultSet rs) throws Exception {
        Student s = new Student();
        s.setId(rs.getLong("id"));
        s.setSno(rs.getString("sno"));
        s.setName(rs.getString("name"));
        s.setGender(rs.getString("gender"));
        s.setMajor(rs.getString("major"));
        s.setAdminClass(rs.getString("admin_class"));
        s.setPhone(rs.getString("phone"));
        s.setStatus(rs.getInt("status"));
        s.setUserId(rs.getObject("user_id") == null ? null : rs.getLong("user_id"));
        s.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        return s;
    }

    private static final String COLS =
            "id,sno,name,gender,major,admin_class,phone,status,user_id,create_time";

    public List<Student> page(String keyword, String adminClass, int offset, int size) {
        StringBuilder sb = new StringBuilder("SELECT " + COLS + " FROM biz_student WHERE status=1");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sb.append(" AND (sno LIKE ? OR name LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        if (adminClass != null && !adminClass.isBlank()) {
            sb.append(" AND admin_class=?");
            args.add(adminClass.trim());
        }
        sb.append(" ORDER BY sno LIMIT ? OFFSET ?");
        args.add(size);
        args.add(offset);
        return jdbc.query(sb.toString(), StudentDao::map, args.toArray());
    }

    public long count(String keyword, String adminClass) {
        StringBuilder sb = new StringBuilder("SELECT COUNT(*) FROM biz_student WHERE status=1");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sb.append(" AND (sno LIKE ? OR name LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        if (adminClass != null && !adminClass.isBlank()) {
            sb.append(" AND admin_class=?");
            args.add(adminClass.trim());
        }
        return jdbc.queryLong(sb.toString(), args.toArray());
    }

    public Student findById(long id) {
        return jdbc.queryOne("SELECT " + COLS + " FROM biz_student WHERE id=? AND status=1", StudentDao::map, id);
    }

    public Student findBySno(String sno) {
        return jdbc.queryOne("SELECT " + COLS + " FROM biz_student WHERE sno=? AND status=1", StudentDao::map, sno);
    }

    /** 按登录账号查（学生登录后定位本人） */
    public Student findByUserId(long userId) {
        return jdbc.queryOne("SELECT " + COLS + " FROM biz_student WHERE user_id=? AND status=1", StudentDao::map, userId);
    }

    public long insert(Student s) {
        return jdbc.insert("INSERT INTO biz_student(sno,name,gender,major,admin_class,phone,user_id) VALUES(?,?,?,?,?,?,?)",
                s.getSno(), s.getName(), s.getGender(), s.getMajor(), s.getAdminClass(), s.getPhone(), s.getUserId());
    }

    public int update(Student s) {
        return jdbc.update("UPDATE biz_student SET name=?, gender=?, major=?, admin_class=?, phone=? WHERE id=?",
                s.getName(), s.getGender(), s.getMajor(), s.getAdminClass(), s.getPhone(), s.getId());
    }

    /** 逻辑删除 */
    public int delete(long id) {
        return jdbc.update("UPDATE biz_student SET status=0 WHERE id=?", id);
    }

    public long countAll() {
        return jdbc.queryLong("SELECT COUNT(*) FROM biz_student WHERE status=1");
    }
}
