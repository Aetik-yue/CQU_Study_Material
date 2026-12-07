package com.cqu.webgrade.strategy;

import java.math.BigDecimal;

/**
 * 实验课权重策略：实验占比提高到 40%（平时 30% + 期中 10% + 实验 40% + 期末 20%）。
 * <p>
 * 与默认策略并存，展示"按课程类型切换策略"的扩展点。
 */
public class ExperimentScorePolicy extends AbstractScorePolicy {

    public ExperimentScorePolicy() {
        super(new BigDecimal[]{
                BigDecimal.valueOf(0.3), BigDecimal.valueOf(0.1),
                BigDecimal.valueOf(0.4), BigDecimal.valueOf(0.2)});
    }

    @Override
    public String name() {
        return "实验课权重(30/10/40/20)";
    }
}
