package com.cqu.webgrade.strategy;

import java.math.BigDecimal;

/**
 * 默认权重策略（实验一口径）：平时 20% + 期中 20% + 实验 20% + 期末 40%。
 */
public class DefaultScorePolicy extends AbstractScorePolicy {

    public DefaultScorePolicy() {
        super(new BigDecimal[]{
                BigDecimal.valueOf(0.2), BigDecimal.valueOf(0.2),
                BigDecimal.valueOf(0.2), BigDecimal.valueOf(0.4)});
    }

    @Override
    public String name() {
        return "默认权重(20/20/20/40)";
    }
}
