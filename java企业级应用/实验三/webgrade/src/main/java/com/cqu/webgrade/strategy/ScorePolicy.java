package com.cqu.webgrade.strategy;

import java.math.BigDecimal;

/**
 * 总分权重策略接口（策略模式，实验一成绩策略思想的 Web 化升级）。
 * <p>
 * 实验一中策略用于"随机生成"分项成绩；本系统将策略抽象落在
 * 总分计算上：不同课程类型使用不同权重组合，新增权重方案零侵入。
 */
public interface ScorePolicy {

    /**
     * 计算综合成绩。
     *
     * @param ordinary 平时成绩
     * @param mid      期中成绩
     * @param experiment 实验成绩
     * @param finalExam 期末成绩
     * @return 综合成绩（一位小数）
     */
    BigDecimal calcTotal(BigDecimal ordinary, BigDecimal mid, BigDecimal experiment, BigDecimal finalExam);

    /** 策略名称（展示用） */
    String name();
}
