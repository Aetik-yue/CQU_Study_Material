package com.cqu.gradecloud.biz.score.vo;

import com.cqu.gradecloud.common.NumberRawSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 学生本人成绩单行 VO（GET /api/my/scores，M5.3 契约字段）。
 *
 * <p>契约：{studentId, classId, className, courseName, credit, teacherName,
 * ordinary, midTerm, experiment, finalExam, total, grade, status, publishedAt,
 * rank, totalCount}。</p>
 *
 * <p><strong>隐私口径（契约钉死）</strong>：rank / totalCount 仅在 status=1
 * （已发布）时计算返回，草稿行恒为 null——学生看不到未发布课程的名次。
 * SQL 侧由派生表（全班 status=1 行的 RANK()/COUNT(*) OVER 分区窗口）
 * LEFT JOIN 回本人行实现：派生表本就不含草稿行，故草稿天然得 null
 * （BizScoreMapper#selectMyScores，修复"WHERE 先于窗口致名次恒 1/1"缺陷）。</p>
 *
 * <p>序列化口径（坑 25）：rank/totalCount 名次/计数字段豁免全局 Long→字符串；
 * classId 主键保持全局字符串口径；credit BigDecimal 数值。</p>
 *
 * @author 20240395严浩睿
 */
public class MyScoreVO {

    /** 本人学生档案 id（M5 契约补齐新增；供学生端雷达取本人档案 id——
     * 与 GET /api/my/radar、GET /api/stats/radar/{studentId} 路径拼接口径一致；
     * RankService.myScores 组装时按登录态回填，Long 全局序列化为字符串） */
    private Long studentId;

    /** 教学班 id（Long 全局序列化为字符串） */
    private Long classId;

    /** 教学班名称（join biz_class） */
    private String className;

    /** 课程名称（join biz_course） */
    private String courseName;

    /** 课程学分（GPA 加权用；BigDecimal 数值） */
    private BigDecimal credit;

    /** 授课教师姓名（join biz_teacher） */
    private String teacherName;

    /** 平时成绩（未录为 null） */
    private BigDecimal ordinary;

    /** 期中成绩（未录为 null） */
    private BigDecimal midTerm;

    /** 实验成绩（未录为 null） */
    private BigDecimal experiment;

    /** 期末成绩（未录为 null） */
    private BigDecimal finalExam;

    /** 加权总分（未录齐为 null） */
    private BigDecimal total;

    /** 等级 A/B/C/D/F */
    private String grade;

    /** 状态：0 草稿 1 发布 */
    private Integer status;

    /** 发布时间（草稿为 null） */
    private LocalDateTime publishedAt;

    /** 名次（仅 status=1 时计算；草稿恒 null——隐私口径；名次字段豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long rank;

    /** 该班参与排名总人数（仅 status=1 时计算；计数字段豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long totalCount;

    /**
     * 获取本人学生档案 id。
     *
     * @return 本人学生档案 id
     */
    public Long getStudentId() {
        return studentId;
    }

    /**
     * 设置本人学生档案 id。
     *
     * @param studentId 本人学生档案 id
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
     * 获取教学班名称。
     *
     * @return 教学班名称
     */
    public String getClassName() {
        return className;
    }

    /**
     * 设置教学班名称。
     *
     * @param className 教学班名称
     */
    public void setClassName(String className) {
        this.className = className;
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
     * 获取课程学分。
     *
     * @return 学分
     */
    public BigDecimal getCredit() {
        return credit;
    }

    /**
     * 设置课程学分。
     *
     * @param credit 学分
     */
    public void setCredit(BigDecimal credit) {
        this.credit = credit;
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

    /**
     * 获取名次。
     *
     * @return 名次；草稿为 null
     */
    public Long getRank() {
        return rank;
    }

    /**
     * 设置名次。
     *
     * @param rank 名次
     */
    public void setRank(Long rank) {
        this.rank = rank;
    }

    /**
     * 获取该班参与排名总人数。
     *
     * @return 总人数；草稿为 null
     */
    public Long getTotalCount() {
        return totalCount;
    }

    /**
     * 设置该班参与排名总人数。
     *
     * @param totalCount 总人数
     */
    public void setTotalCount(Long totalCount) {
        this.totalCount = totalCount;
    }
}
