package com.cqu.gradecloud.biz.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 课程实体（对应表 biz_course）。
 *
 * <p>cno 课程编号唯一；credit 学分用 BigDecimal（DECIMAL(3,1)），GPA 加权计算依据；
 * course_type 决定成绩权重策略（M5 策略模式）：REQUIRED 必修 / ELECTIVE 选修
 * 走默认 20/20/20/40，EXPERIMENT 实验课走 15/15/30/40。该表只有创建时间。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("biz_course")
public class BizCourse {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 课程编号，唯一，如 CS101 */
    private String cno;

    /** 课程名称 */
    private String name;

    /** 学分（2-4），GPA 加权计算用 */
    private BigDecimal credit;

    /** 学时 */
    private Integer hours;

    /** 课程类型：REQUIRED 必修 / ELECTIVE 选修 / EXPERIMENT 实验 */
    private String courseType;

    /** 创建时间（插入时自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 获取主键。
     *
     * @return 主键 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置主键。
     *
     * @param id 主键 id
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
     * @return REQUIRED / ELECTIVE / EXPERIMENT
     */
    public String getCourseType() {
        return courseType;
    }

    /**
     * 设置课程类型。
     *
     * @param courseType REQUIRED / ELECTIVE / EXPERIMENT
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
