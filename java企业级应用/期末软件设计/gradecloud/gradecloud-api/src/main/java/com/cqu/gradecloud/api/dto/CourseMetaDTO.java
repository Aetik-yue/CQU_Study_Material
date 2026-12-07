package com.cqu.gradecloud.api.dto;

import java.math.BigDecimal;

/**
 * 课程主数据内部 DTO（academic -> score）。
 *
 * @author 20240395严浩睿
 */
public class CourseMetaDTO {
    private Long id;
    private String cno;
    private String name;
    private BigDecimal credit;
    private Integer hours;
    private String courseType;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCno() { return cno; }
    public void setCno(String cno) { this.cno = cno; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public BigDecimal getCredit() { return credit; }
    public void setCredit(BigDecimal credit) { this.credit = credit; }
    public Integer getHours() { return hours; }
    public void setHours(Integer hours) { this.hours = hours; }
    public String getCourseType() { return courseType; }
    public void setCourseType(String courseType) { this.courseType = courseType; }
}
