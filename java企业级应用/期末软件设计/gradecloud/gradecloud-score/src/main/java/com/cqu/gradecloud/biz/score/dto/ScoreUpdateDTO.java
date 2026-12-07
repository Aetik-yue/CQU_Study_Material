package com.cqu.gradecloud.biz.score.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

/**
 * 成绩分项录入请求体（PUT /api/scores/{scoreId}，M5.2）。
 *
 * <p>四个分项字段<strong>均可空 = 不修改该项</strong>（部分更新语义）；
 * 传值范围 0-100（@DecimalMin/@DecimalMax，@Valid 校验失败返回 400 字段明细）。
 * 更新成功后 Service 按课程类型策略重算 total 与 grade。</p>
 *
 * @author 20240395严浩睿
 */
public class ScoreUpdateDTO {

    /** 平时成绩（0-100，null = 不修改） */
    @DecimalMin(value = "0.0", message = "平时成绩不能小于 0")
    @DecimalMax(value = "100.0", message = "平时成绩不能大于 100")
    private BigDecimal ordinary;

    /** 期中成绩（0-100，null = 不修改） */
    @DecimalMin(value = "0.0", message = "期中成绩不能小于 0")
    @DecimalMax(value = "100.0", message = "期中成绩不能大于 100")
    private BigDecimal midTerm;

    /** 实验成绩（0-100，null = 不修改） */
    @DecimalMin(value = "0.0", message = "实验成绩不能小于 0")
    @DecimalMax(value = "100.0", message = "实验成绩不能大于 100")
    private BigDecimal experiment;

    /** 期末成绩（0-100，null = 不修改） */
    @DecimalMin(value = "0.0", message = "期末成绩不能小于 0")
    @DecimalMax(value = "100.0", message = "期末成绩不能大于 100")
    private BigDecimal finalExam;

    /**
     * 获取平时成绩。
     *
     * @return 平时成绩；null 表示不修改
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
     * @return 期中成绩；null 表示不修改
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
     * @return 实验成绩；null 表示不修改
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
     * @return 期末成绩；null 表示不修改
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
}
