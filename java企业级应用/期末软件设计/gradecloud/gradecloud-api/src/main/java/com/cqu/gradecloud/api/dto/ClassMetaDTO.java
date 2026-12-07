package com.cqu.gradecloud.api.dto;

import java.math.BigDecimal;

/**
 * 教学班全量聚合视图内部 DTO（含课程与教师冗余快照，消除 score 跨库 JOIN）。
 *
 * @author 20240395严浩睿
 */
public class ClassMetaDTO {
    private Long id;
    private String classNo;
    private String name;
    private Long courseId;
    private String courseName;
    private String cno;
    private BigDecimal credit;
    private String courseType;
    private Long teacherId;
    private String teacherName;
    private String term;
    private Integer capacity;
    private Integer status;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getClassNo() { return classNo; }
    public void setClassNo(String classNo) { this.classNo = classNo; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public String getCourseName() { return courseName; }
    public void setCourseName(String courseName) { this.courseName = courseName; }
    public String getCno() { return cno; }
    public void setCno(String cno) { this.cno = cno; }
    public BigDecimal getCredit() { return credit; }
    public void setCredit(BigDecimal credit) { this.credit = credit; }
    public String getCourseType() { return courseType; }
    public void setCourseType(String courseType) { this.courseType = courseType; }
    public Long getTeacherId() { return teacherId; }
    public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
    public String getTeacherName() { return teacherName; }
    public void setTeacherName(String teacherName) { this.teacherName = teacherName; }
    public String getTerm() { return term; }
    public void setTerm(String term) { this.term = term; }
    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
