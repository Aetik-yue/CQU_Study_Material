package com.cqu.gradecloud.biz.score.vo;

import com.cqu.gradecloud.common.NumberRawSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;

import java.math.BigDecimal;

/**
 * 班级排名行 VO（GET /api/rank/class/{id}，M5.3 契约字段）。
 *
 * <p>契约：{studentId, studentName, sno, total, rank, totalCount}——
 * RANK() OVER (ORDER BY total DESC) 窗口计算（并列同名次，后跳号），
 * 仅统计 status=1 已发布成绩。</p>
 *
 * <p>序列化口径（附录A 坑 25）：rank / totalCount 是<strong>名次/计数字段</strong>，
 * 必须字段级 {@code @JsonSerialize(NumberRawSerializer.class)} 豁免全局
 * Long→字符串策略，保持 JSON 数值（前端名次高亮/ECharts 拿到字符串会 NaN）；
 * studentId 主键保持全局字符串口径。</p>
 *
 * <p>本类同时作为 MyBatis @Select 的结果映射目标：列别名
 * student_id→studentId、`rank`（MySQL 8 保留字需反引号）→rank、
 * COUNT(*) OVER ()→totalCount（map-underscore-to-camel-case 开启）。</p>
 *
 * @author 20240395严浩睿
 */
public class RankVO {

    /** 学生档案 id（join biz_student；Long 全局序列化为字符串） */
    private Long studentId;

    /** 学生姓名 */
    private String studentName;

    /** 学号 */
    private String sno;

    /** 加权总分（仅 status=1） */
    private BigDecimal total;

    /** 名次（RANK() OVER (ORDER BY total DESC)，并列同名次；计数字段豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long rank;

    /** 班级参与排名总人数（COUNT(*) OVER ()；计数字段豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long totalCount;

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

    /**
     * 获取名次。
     *
     * @return 名次（并列同名次）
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
     * 获取参与排名总人数。
     *
     * @return 总人数
     */
    public Long getTotalCount() {
        return totalCount;
    }

    /**
     * 设置参与排名总人数。
     *
     * @param totalCount 总人数
     */
    public void setTotalCount(Long totalCount) {
        this.totalCount = totalCount;
    }
}
