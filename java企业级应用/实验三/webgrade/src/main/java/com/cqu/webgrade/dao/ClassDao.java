package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.util.List;

/**
 * 教学班 DAO（biz_class）：列表联课程/教师名与已选人数。
 */
public class ClassDao {

    private final JdbcTemplate jdbc;

    public ClassDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String BASE = """
            SELECT c.id, c.class_no, c.class_name, c.course_id, c.teacher_id, c.term, c.capacity, c.status, c.create_time,
                   co.course_name, t.name AS teacher_name,
                   (SELECT COUNT(*) FROM biz_score s WHERE s.class_id=c.id) AS selected_count
            FROM biz_class c
            JOIN biz_course co ON co.id = c.course_id
            JOIN biz_teacher t ON t.id = c.teacher_id
            """;

    private static ClassRoom map(ResultSet rs) throws Exception {
        ClassRoom c = new ClassRoom();
        c.setId(rs.getLong("id"));
        c.setClassNo(rs.getString("class_no"));
        c.setClassName(rs.getString("class_name"));
        c.setCourseId(rs.getLong("course_id"));
        c.setTeacherId(rs.getLong("teacher_id"));
        c.setTerm(rs.getString("term"));
        c.setCapacity(rs.getInt("capacity"));
        c.setStatus(rs.getInt("status"));
        c.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        c.setCourseName(rs.getString("course_name"));
        c.setTeacherName(rs.getString("teacher_name"));
        c.setSelectedCount(rs.getInt("selected_count"));
        return c;
    }

    /** 分页（teacherId 可空 = 全部） */
    public List<ClassRoom> page(String keyword, Long teacherId, int offset, int size) {
        StringBuilder sb = new StringBuilder(BASE + " WHERE c.status=1");
        List<Object> args = new java.util.ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sb.append(" AND (c.class_no LIKE ? OR c.class_name LIKE ? OR co.course_name LIKE ?)");
            String kw = "%" + keyword.trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (teacherId != null) {
            sb.append(" AND c.teacher_id=?");
            args.add(teacherId);
        }
        sb.append(" ORDER BY c.id LIMIT ? OFFSET ?");
        args.add(size);
        args.add(offset);
        return jdbc.query(sb.toString(), ClassDao::map, args.toArray());
    }

    public long count(String keyword, Long teacherId) {
        StringBuilder sb = new StringBuilder("""
                SELECT COUNT(*) FROM biz_class c JOIN biz_course co ON co.id=c.course_id
                WHERE c.status=1
                """);
        List<Object> args = new java.util.ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sb.append(" AND (c.class_no LIKE ? OR c.class_name LIKE ? OR co.course_name LIKE ?)");
            String kw = "%" + keyword.trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (teacherId != null) {
            sb.append(" AND c.teacher_id=?");
            args.add(teacherId);
        }
        return jdbc.queryLong(sb.toString(), args.toArray());
    }

    public ClassRoom findById(long id) {
        return jdbc.queryOne(BASE + " WHERE c.id=? AND c.status=1", ClassDao::map, id);
    }

    public ClassRoom findByClassNo(String classNo) {
        return jdbc.queryOne(BASE + " WHERE c.class_no=? AND c.status=1", ClassDao::map, classNo);
    }

    /** 某教师任教班级（数据权限） */
    public List<ClassRoom> findByTeacher(long teacherId) {
        return jdbc.query(BASE + " WHERE c.status=1 AND c.teacher_id=? ORDER BY c.id", ClassDao::map, teacherId);
    }

    /** 某课程全部班级（大屏对比） */
    public List<ClassRoom> findByCourse(long courseId) {
        return jdbc.query(BASE + " WHERE c.status=1 AND c.course_id=? ORDER BY c.id", ClassDao::map, courseId);
    }

    public List<ClassRoom> findAll() {
        return jdbc.query(BASE + " WHERE c.status=1 ORDER BY c.id", ClassDao::map);
    }

    public long insert(ClassRoom c) {
        return jdbc.insert("INSERT INTO biz_class(class_no,class_name,course_id,teacher_id,term,capacity) VALUES(?,?,?,?,?,?)",
                c.getClassNo(), c.getClassName(), c.getCourseId(), c.getTeacherId(), c.getTerm(), c.getCapacity());
    }

    public int update(ClassRoom c) {
        return jdbc.update("UPDATE biz_class SET class_no=?, class_name=?, course_id=?, teacher_id=?, term=?, capacity=? WHERE id=?",
                c.getClassNo(), c.getClassName(), c.getCourseId(), c.getTeacherId(), c.getTerm(), c.getCapacity(), c.getId());
    }

    public int delete(long id) {
        return jdbc.update("UPDATE biz_class SET status=0 WHERE id=?", id);
    }
}
