package com.cqu.webgrade.domain.entity;

/**
 * 课程实体（biz_course）：实验一 Course 模型落库版。
 * <p>
 * courseType 影响{@link com.cqu.webgrade.strategy.ScorePolicyFactory} 的总分权重策略选择。
 */
public class Course extends BaseEntity {

    public static final String TYPE_REQUIRED = "必修";
    public static final String TYPE_ELECTIVE = "选修";
    public static final String TYPE_EXPERIMENT = "实验";

    private String courseNo;
    private String courseName;
    private java.math.BigDecimal credit;
    private Integer hours;
    private String courseType;
    private Integer status;

    public String getCourseNo() { return courseNo; }
    public void setCourseNo(String courseNo) { this.courseNo = courseNo; }
    public String getCourseName() { return courseName; }
    public void setCourseName(String courseName) { this.courseName = courseName; }
    public java.math.BigDecimal getCredit() { return credit; }
    public void setCredit(java.math.BigDecimal credit) { this.credit = credit; }
    public Integer getHours() { return hours; }
    public void setHours(Integer hours) { this.hours = hours; }
    public String getCourseType() { return courseType; }
    public void setCourseType(String courseType) { this.courseType = courseType; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
