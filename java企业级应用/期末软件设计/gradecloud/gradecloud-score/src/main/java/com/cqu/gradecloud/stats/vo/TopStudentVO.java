package com.cqu.gradecloud.stats.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.math.BigDecimal;

/**
 * 大屏班级 Top10 学生 VO（GET /api/stats/bigscreen 的 top10 数组元素，M5.4 契约字段）。
 *
 * <p>契约：{studentName, total}——每班总分前 10（ROW_NUMBER() OVER
 * (PARTITION BY class_id ORDER BY total DESC)）。</p>
 *
 * <p>classId 仅用于 Java 侧分组回填（Mapper 返回行需携带班级维度），
 * 标注 {@code @JsonIgnore} 保证导出载荷与契约字段一字不差。</p>
 *
 * @author 20240395严浩睿
 */
public class TopStudentVO {

    /** 所属教学班 id（仅 Service 分组用，不导出） */
    @JsonIgnore
    private Long classId;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private Long studentId;

    /** 学生姓名 */
    private String studentName;

    /** 加权总分（仅 status=1） */
    private BigDecimal total;

    /**
     * 获取所属教学班 id。
     *
     * @return 班级 id（不序列化）
     */
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }

    public Long getClassId() {
        return classId;
    }

    /**
     * 设置所属教学班 id。
     *
     * @param classId 班级 id
     */
    public void setClassId(Long classId) {
        this.classId = classId;
    }

    /**
     * 获取学生姓名。
     *
     * @return 姓名
     */
    public String getStudentName() {
        return studentName;
    }

    /**
     * 设置学生姓名。
     *
     * @param studentName 姓名
     */
    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    /**
     * 获取总分。
     *
     * @return 总分
     */
    public BigDecimal getTotal() {
        return total;
    }

    /**
     * 设置总分。
     *
     * @param total 总分
     */
    public void setTotal(BigDecimal total) {
        this.total = total;
    }
}
