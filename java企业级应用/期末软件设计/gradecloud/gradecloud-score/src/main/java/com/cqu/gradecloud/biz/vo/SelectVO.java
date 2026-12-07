package com.cqu.gradecloud.biz.vo;

import java.time.LocalDateTime;

/**
 * 选课记录视图对象（GET /api/selects，M4）。
 *
 * <p>选课与成绩共用 biz_score 行（选课即建草稿行，M5 录分/M6 导入 upsert 该行），
 * 因此本 VO 同时携带成绩行主键与状态，供 M5/M6 复用；
 * studentName/courseName/className 等展示字段由 Service 批量组装（禁止前端循环请求）。</p>
 *
 * @author 20240395严浩睿
 */
public class SelectVO {

    /** 成绩/选课行 id（biz_score.id，Long 全局序列化为字符串） */
    private Long id;

    /** 学生 id */
    private Long studentId;

    /** 学生姓名（批量组装） */
    private String studentName;

    /** 学生学号（批量组装） */
    private String studentSno;

    /** 教学班 id */
    private Long classId;

    /** 教学班编号（批量组装） */
    private String classNo;

    /** 教学班名称（批量组装） */
    private String className;

    /** 课程 id */
    private Long courseId;

    /** 课程名称（批量组装） */
    private String courseName;

    /** 授课教师姓名（批量组装） */
    private String teacherName;

    /** 学期（批量组装） */
    private String term;

    /** 记录状态：0 草稿（已选未发布）1 已发布 */
    private Integer status;

    /** 发布时间（未发布 null） */
    private LocalDateTime publishedAt;

    /** 选课时间（成绩行创建时间） */
    private LocalDateTime createdAt;

    /**
     * 获取记录 id。
     *
     * @return biz_score 行 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置记录 id。
     *
     * @param id biz_score 行 id
     */
    public void setId(Long id) {
        this.id = id;
    }

    /**
     * 获取学生 id。
     *
     * @return 学生 id
     */
    public Long getStudentId() {
        return studentId;
    }

    /**
     * 设置学生 id。
     *
     * @param studentId 学生 id
     */
    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    /**
     * 获取学生姓名。
     *
     * @return 学生姓名
     */
    public String getStudentName() {
        return studentName;
    }

    /**
     * 设置学生姓名。
     *
     * @param studentName 学生姓名
     */
    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    /**
     * 获取学生学号。
     *
     * @return 学号
     */
    public String getStudentSno() {
        return studentSno;
    }

    /**
     * 设置学生学号。
     *
     * @param studentSno 学号
     */
    public void setStudentSno(String studentSno) {
        this.studentSno = studentSno;
    }

    /**
     * 获取教学班 id。
     *
     * @return 班级 id
     */
    public Long getClassId() {
        return classId;
    }

    /**
     * 设置教学班 id。
     *
     * @param classId 班级 id
     */
    public void setClassId(Long classId) {
        this.classId = classId;
    }

    /**
     * 获取教学班编号。
     *
     * @return 班级编号
     */
    public String getClassNo() {
        return classNo;
    }

    /**
     * 设置教学班编号。
     *
     * @param classNo 班级编号
     */
    public void setClassNo(String classNo) {
        this.classNo = classNo;
    }

    /**
     * 获取教学班名称。
     *
     * @return 班级名称
     */
    public String getClassName() {
        return className;
    }

    /**
     * 设置教学班名称。
     *
     * @param className 班级名称
     */
    public void setClassName(String className) {
        this.className = className;
    }

    /**
     * 获取课程 id。
     *
     * @return 课程 id
     */
    public Long getCourseId() {
        return courseId;
    }

    /**
     * 设置课程 id。
     *
     * @param courseId 课程 id
     */
    public void setCourseId(Long courseId) {
        this.courseId = courseId;
    }

    /**
     * 获取课程名称。
     *
     * @return 课程名称
     */
    public String getCourseName() {
        return courseName;
    }

    /**
     * 设置课程名称。
     *
     * @param courseName 课程名称
     */
    public void setCourseName(String courseName) {
        this.courseName = courseName;
    }

    /**
     * 获取授课教师姓名。
     *
     * @return 教师姓名
     */
    public String getTeacherName() {
        return teacherName;
    }

    /**
     * 设置授课教师姓名。
     *
     * @param teacherName 教师姓名
     */
    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName;
    }

    /**
     * 获取学期。
     *
     * @return 学期
     */
    public String getTerm() {
        return term;
    }

    /**
     * 设置学期。
     *
     * @param term 学期
     */
    public void setTerm(String term) {
        this.term = term;
    }

    /**
     * 获取记录状态。
     *
     * @return 0 草稿 1 已发布
     */
    public Integer getStatus() {
        return status;
    }

    /**
     * 设置记录状态。
     *
     * @param status 状态
     */
    public void setStatus(Integer status) {
        this.status = status;
    }

    /**
     * 获取发布时间。
     *
     * @return 发布时间
     */
    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    /**
     * 设置发布时间。
     *
     * @param publishedAt 发布时间
     */
    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    /**
     * 获取选课时间。
     *
     * @return 选课时间
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置选课时间。
     *
     * @param createdAt 选课时间
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
