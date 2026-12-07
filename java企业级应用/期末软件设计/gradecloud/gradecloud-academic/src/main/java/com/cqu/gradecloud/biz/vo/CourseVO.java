package com.cqu.gradecloud.biz.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 课程视图对象（GET /api/courses，M4）。
 *
 * @author 20240395严浩睿
 */
public class CourseVO {

    /** 课程 id（Long 全局序列化为字符串） */
    private Long id;

    /** 课程编号（唯一） */
    private String cno;

    /** 课程名称 */
    private String name;

    /** 学分（BigDecimal 保持 JSON 数值输出） */
    private BigDecimal credit;

    /** 学时 */
    private Integer hours;

    /** 课程类型：REQUIRED/ELECTIVE/EXPERIMENT */
    private String courseType;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /**
     * 获取课程 id。
     *
     * @return 课程 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置课程 id。
     *
     * @param id 课程 id
     */
    public void setId(Long id) {
        this.id = id;
    }

    /**
     * 获取课程编号。
     *
     * @return 课程编号
     */
    public String getCno() {
        return cno;
    }

    /**
     * 设置课程编号。
     *
     * @param cno 课程编号
     */
    public void setCno(String cno) {
        this.cno = cno;
    }

    /**
     * 获取课程名称。
     *
     * @return 课程名称
     */
    public String getName() {
        return name;
    }

    /**
     * 设置课程名称。
     *
     * @param name 课程名称
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 获取学分。
     *
     * @return 学分
     */
    public BigDecimal getCredit() {
        return credit;
    }

    /**
     * 设置学分。
     *
     * @param credit 学分
     */
    public void setCredit(BigDecimal credit) {
        this.credit = credit;
    }

    /**
     * 获取学时。
     *
     * @return 学时
     */
    public Integer getHours() {
        return hours;
    }

    /**
     * 设置学时。
     *
     * @param hours 学时
     */
    public void setHours(Integer hours) {
        this.hours = hours;
    }

    /**
     * 获取课程类型。
     *
     * @return REQUIRED/ELECTIVE/EXPERIMENT
     */
    public String getCourseType() {
        return courseType;
    }

    /**
     * 设置课程类型。
     *
     * @param courseType 课程类型
     */
    public void setCourseType(String courseType) {
        this.courseType = courseType;
    }

    /**
     * 获取创建时间。
     *
     * @return 创建时间
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置创建时间。
     *
     * @param createdAt 创建时间
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
