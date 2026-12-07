package com.cqu.gradecloud.biz.mapper.row;

import java.math.BigDecimal;

/**
 * 行政班 GPA 排名的成绩行投影（Mapper @Select 结果映射，非导出 VO）。
 *
 * <p>一行 = 某行政班学生在某门已发布课程的总分与该课学分；
 * Java 侧（RankService）按 studentId 分组后交给 {@code GpaPolicy.computeGpa}
 * 做加权计算——绩点映射是 Java 分段逻辑，放 SQL CASE 会复制一份口径。</p>
 *
 * @author 20240395严浩睿
 */
public class GpaScoreRow {

    /** 学生档案 id */
    private Long studentId;

    /** 学生姓名（脱敏邻居展示用） */
    private String studentName;

    /** 该课程加权总分（仅 status=1 且 total 非空的行） */
    private BigDecimal total;

    /** 该课程学分（biz_course.credit） */
    private BigDecimal credit;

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
     * 获取课程总分。
     *
     * @return 总分
     */
    public BigDecimal getTotal() {
        return total;
    }

    /**
     * 设置课程总分。
     *
     * @param total 总分
     */
    public void setTotal(BigDecimal total) {
        this.total = total;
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
}
