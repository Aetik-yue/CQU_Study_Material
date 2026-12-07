package com.cqu.gradecloud.stats.vo;

import java.math.BigDecimal;
import java.util.List;

/**
 * 雷达图数据对 VO（GET /api/stats/radar/{studentId}，M5.3 契约字段）。
 *
 * <p>契约：{indicators, student, classAvg}——indicators 固定
 * ["平时","期中","实验","期末"]；student 为该学生本人四分项
 * （已发布行平均，某项全缺失为 null——ECharts radar 的 null 容错）；
 * classAvg 为该生成绩所属班级集合的全体已发布行四项平均。</p>
 *
 * <p>聚合口径：Java 侧平均（selectList 后逐项忽略 null 求均值）——
 * SQL AVG 无法区分"空集 0"与"全缺失 null"，radar 需要 null 语义。</p>
 *
 * @author 20240395严浩睿
 */
public class RadarVO {

    /** 指标名数组（固定 ["平时","期中","实验","期末"]） */
    private List<String> indicators;

    /** 学生本人四分项（顺序对应 indicators；某项无已发布数据为 null） */
    private List<BigDecimal> student;

    /** 班级四项均值（顺序对应 indicators；无数据为 0） */
    private List<BigDecimal> classAvg;

    /**
     * 获取指标名数组。
     *
     * @return 指标名
     */
    public List<String> getIndicators() {
        return indicators;
    }

    /**
     * 设置指标名数组。
     *
     * @param indicators 指标名
     */
    public void setIndicators(List<String> indicators) {
        this.indicators = indicators;
    }

    /**
     * 获取学生四分项。
     *
     * @return 四分项
     */
    public List<BigDecimal> getStudent() {
        return student;
    }

    /**
     * 设置学生四分项。
     *
     * @param student 四分项
     */
    public void setStudent(List<BigDecimal> student) {
        this.student = student;
    }

    /**
     * 获取班级均值。
     *
     * @return 四项均值
     */
    public List<BigDecimal> getClassAvg() {
        return classAvg;
    }

    /**
     * 设置班级均值。
     *
     * @param classAvg 四项均值
     */
    public void setClassAvg(List<BigDecimal> classAvg) {
        this.classAvg = classAvg;
    }
}
