package com.cqu.gradecloud.biz.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 成绩实体（对应表 biz_score）。
 *
 * <p>(student_id, class_id) 唯一约束 uk_sc：一名学生在同一教学班只有一条成绩。
 * 四分项 ordinary/mid_term/experiment/final_exam 均可空（未录完不计）；
 * total 为权重加权总分（默认策略 20/20/20/40，实验课策略 15/15/30/40）；
 * grade 等级 A/B/C/D/F 由总分推导。status：0 草稿（学生不可见）1 已发布；
 * 发布时回填 published_at。分数列用 BigDecimal（DECIMAL(5,1)）。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("biz_score")
public class BizScore {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学生 id，逻辑外键 biz_student.id */
    private Long studentId;

    /** 教学班 id，逻辑外键 biz_class.id */
    private Long classId;

    /** 平时成绩（0-100，可空） */
    private BigDecimal ordinary;

    /** 期中成绩（0-100，可空） */
    private BigDecimal midTerm;

    /** 实验成绩（0-100，可空） */
    private BigDecimal experiment;

    /** 期末成绩（0-100，可空） */
    private BigDecimal finalExam;

    /** 总成绩 = 四分项权重加权（可空，未录完不计） */
    private BigDecimal total;

    /** 等级：A(>=90) B(80-89) C(70-79) D(60-69) F(<60) */
    private String grade;

    /** 状态：0 草稿 1 已发布（发布后学生才可见） */
    private Integer status;

    /** 发布时间 */
    private LocalDateTime publishedAt;

    /** 创建时间（插入时自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 更新时间（插入/更新时自动填充） */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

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
     * 获取教学班 id。
     *
     * @return 教学班 id
     */
    public Long getClassId() {
        return classId;
    }

    /**
     * 设置教学班 id。
     *
     * @param classId 教学班 id
     */
    public void setClassId(Long classId) {
        this.classId = classId;
    }

    /**
     * 获取平时成绩。
     *
     * @return 平时成绩
     */
    public BigDecimal getOrdinary() {
        return ordinary;
    }

    /**
     * 设置平时成绩。
     *
     * @param ordinary 平时成绩
     */
    public void setOrdinary(BigDecimal ordinary) {
        this.ordinary = ordinary;
    }

    /**
     * 获取期中成绩。
     *
     * @return 期中成绩
     */
    public BigDecimal getMidTerm() {
        return midTerm;
    }

    /**
     * 设置期中成绩。
     *
     * @param midTerm 期中成绩
     */
    public void setMidTerm(BigDecimal midTerm) {
        this.midTerm = midTerm;
    }

    /**
     * 获取实验成绩。
     *
     * @return 实验成绩
     */
    public BigDecimal getExperiment() {
        return experiment;
    }

    /**
     * 设置实验成绩。
     *
     * @param experiment 实验成绩
     */
    public void setExperiment(BigDecimal experiment) {
        this.experiment = experiment;
    }

    /**
     * 获取期末成绩。
     *
     * @return 期末成绩
     */
    public BigDecimal getFinalExam() {
        return finalExam;
    }

    /**
     * 设置期末成绩。
     *
     * @param finalExam 期末成绩
     */
    public void setFinalExam(BigDecimal finalExam) {
        this.finalExam = finalExam;
    }

    /**
     * 获取总成绩。
     *
     * @return 总成绩
     */
    public BigDecimal getTotal() {
        return total;
    }

    /**
     * 设置总成绩。
     *
     * @param total 总成绩
     */
    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    /**
     * 获取等级。
     *
     * @return A/B/C/D/F
     */
    public String getGrade() {
        return grade;
    }

    /**
     * 设置等级。
     *
     * @param grade A/B/C/D/F
     */
    public void setGrade(String grade) {
        this.grade = grade;
    }

    /**
     * 获取发布状态。
     *
     * @return 0 草稿 1 已发布
     */
    public Integer getStatus() {
        return status;
    }

    /**
     * 设置发布状态。
     *
     * @param status 0 草稿 1 已发布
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

    /**
     * 获取更新时间。
     *
     * @return 更新时间
     */
    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    /**
     * 设置更新时间。
     *
     * @param updatedAt 更新时间
     */
    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
