package com.cqu.webgrade.domain.entity;

/**
 * 教学班实体（biz_class）：实验一 ClassRoom 模型落库版。
 * <p>
 * 一门课 × 一位教师 × 一学期 = 一个教学班；学生通过选课记录挂到教学班。
 */
public class ClassRoom extends BaseEntity {

    private String classNo;
    private String className;
    private Long courseId;
    private Long teacherId;
    private String term;
    private Integer capacity;
    private Integer status;

    /** 关联展示字段（查询时 JOIN 填充，非本表列） */
    private String courseName;
    private String teacherName;
    /** 已选人数（查询时子查询填充） */
    private Integer selectedCount;

    public String getClassNo() { return classNo; }
    public void setClassNo(String classNo) { this.classNo = classNo; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public Long getTeacherId() { return teacherId; }
    public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
    public String getTerm() { return term; }
    public void setTerm(String term) { this.term = term; }
    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public String getCourseName() { return courseName; }
    public void setCourseName(String courseName) { this.courseName = courseName; }
    public String getTeacherName() { return teacherName; }
    public void setTeacherName(String teacherName) { this.teacherName = teacherName; }
    public Integer getSelectedCount() { return selectedCount; }
    public void setSelectedCount(Integer selectedCount) { this.selectedCount = selectedCount; }
}
