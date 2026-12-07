package com.cqu.gradecloud.api.dto;

/**
 * 教务基础数据统计计数内部 DTO（academic -> score 仪表盘）。
 *
 * @author 20240395严浩睿
 */
public class AcademicCountsDTO {
    private long studentCount;
    private long teacherCount;
    private long courseCount;
    private long classCount;

    public long getStudentCount() { return studentCount; }
    public void setStudentCount(long studentCount) { this.studentCount = studentCount; }
    public long getTeacherCount() { return teacherCount; }
    public void setTeacherCount(long teacherCount) { this.teacherCount = teacherCount; }
    public long getCourseCount() { return courseCount; }
    public void setCourseCount(long courseCount) { this.courseCount = courseCount; }
    public long getClassCount() { return classCount; }
    public void setClassCount(long classCount) { this.classCount = classCount; }
}
