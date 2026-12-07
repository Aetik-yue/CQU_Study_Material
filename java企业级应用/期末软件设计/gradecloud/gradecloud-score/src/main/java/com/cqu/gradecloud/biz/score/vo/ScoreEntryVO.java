package com.cqu.gradecloud.biz.score.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 班级成绩表行 VO（GET /api/classes/{id}/scores，M5.2 契约字段）。
 *
 * <p>契约（前后端钉死）：{scoreId, studentId, studentName, sno, ordinary,
 * midTerm, experiment, finalExam, total, grade, status, publishedAt}。
 * BigDecimal 分项/总分保持 JSON 数值（write-bigdecimal-as-plain 压平）；
 * status Integer：0 草稿 1 发布；publishedAt 草稿为 null。</p>
 *
 * <p>序列化口径（附录A 坑 25）：scoreId/studentId 是 Long 主键——保持全工程
 * 统一的 Long→字符串精度保护（JacksonConfig），<strong>不加</strong>
 * NumberRawSerializer（仅计数/名次字段豁免）。</p>
 *
 * <p>"无成绩行的选课学生也要出现"：选课即建 biz_score 行（四项全 NULL 草稿），
 * join biz_student 后天然覆盖；未录行四项/总分为 null。</p>
 *
 * @author 20240395严浩睿
 */
public class ScoreEntryVO {

    /** 成绩行 id（biz_score.id，Long 全局序列化为字符串） */
    private Long scoreId;

    /** 学生档案 id（biz_student.id，Long 全局序列化为字符串） */
    private Long studentId;

    /** 学生姓名（join biz_student） */
    private String studentName;

    /** 学号（join biz_student，列表排序键） */
    private String sno;

    /** 平时成绩（未录为 null） */
    private BigDecimal ordinary;

    /** 期中成绩（未录为 null） */
    private BigDecimal midTerm;

    /** 实验成绩（未录为 null） */
    private BigDecimal experiment;

    /** 期末成绩（未录为 null） */
    private BigDecimal finalExam;

    /** 加权总分（按课程类型策略计算；未录齐为 null） */
    private BigDecimal total;

    /** 等级 A/B/C/D/F（未计总分时为 null） */
    private String grade;

    /** 状态：0 草稿 1 发布（Integer 数值） */
    private Integer status;

    /** 发布时间（草稿为 null；全局 yyyy-MM-dd HH:mm:ss 格式） */
    private LocalDateTime publishedAt;

    /**
     * 获取成绩行 id。
     *
     * @return 成绩行 id
     */
    public Long getScoreId() {
        return scoreId;
    }

    /**
     * 设置成绩行 id。
     *
     * @param scoreId 成绩行 id
     */
    public void setScoreId(Long scoreId) {
        this.scoreId = scoreId;
    }

    /**
     * 获取学生档案 id。
     *
     * @return 学生档案 id
     */
    public Long getStudentId() {
        return studentId;
    }

    /**
     * 设置学生档案 id。
     *
     * @param studentId 学生档案 id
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
     * 获取学号。
     *
     * @return 学号
     */
    public String getSno() {
        return sno;
    }

    /**
     * 设置学号。
     *
     * @param sno 学号
     */
    public void setSno(String sno) {
        this.sno = sno;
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
     * 获取加权总分。
     *
     * @return 总分
     */
    public BigDecimal getTotal() {
        return total;
    }

    /**
     * 设置加权总分。
     *
     * @param total 总分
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
     * @param grade 等级
     */
    public void setGrade(String grade) {
        this.grade = grade;
    }

    /**
     * 获取状态。
     *
     * @return 0 草稿 1 发布
     */
    public Integer getStatus() {
        return status;
    }

    /**
     * 设置状态。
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
}
