package com.cqu.webgrade.strategy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 权重策略抽象基类（模板方法）：公共逻辑=加权和+四舍五入一位小数，
 * 子类只需声明权重数组与名称。
 */
public abstract class AbstractScorePolicy implements ScorePolicy {

    /** 四分项权重：平时/期中/实验/期末，和为 1 */
    protected final BigDecimal[] weights;

    protected AbstractScorePolicy(BigDecimal[] weights) {
        this.weights = weights;
    }

    @Override
    public BigDecimal calcTotal(BigDecimal ordinary, BigDecimal mid, BigDecimal experiment, BigDecimal finalExam) {
        return nullOf(ordinary).multiply(weights[0])
                .add(nullOf(mid).multiply(weights[1]))
                .add(nullOf(experiment).multiply(weights[2]))
                .add(nullOf(finalExam).multiply(weights[3]))
                .setScale(1, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullOf(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    /** 读取第 i 个权重（0=平时 1=期中 2=实验 3=期末；发布回显用） */
    public BigDecimal weightAt(int i) {
        return weights[i];
    }
}
