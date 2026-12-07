package com.cqu.gradecloud.strategy;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * 实验课权重策略：平时 15% / 期中 15% / 实验 30% / 期末 40%（M5.1）。
 *
 * <p>适用课程类型：EXPERIMENT（种子课程 CS203 数据库综合实验即此类型，
 * smoke-score 动态班挂该课程以覆盖本策略分支）。无状态单例（@Component）。</p>
 *
 * <p><strong>M5 架构评审整改（模板方法，plan §8）</strong>：总分算法骨架
 * （null 检查 → 加权 → setScale(1, HALF_UP)）上移至
 * {@link AbstractScorePolicy#total(BizScore)} 模板方法，本类只保留
 * 权重钩子 {@link #weights()}（WEIGHTS 常量随之成为本类唯一职责）——
 * 消除旧实现与 {@link DefaultScorePolicy} 逐字复制的三段式算法。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class ExperimentScorePolicy extends AbstractScorePolicy {

    /** 权重：平时 0.15 / 期中 0.15 / 实验 0.3 / 期末 0.4（和为 1） */
    private static final BigDecimal[] WEIGHTS = {
            new BigDecimal("0.15"),
            new BigDecimal("0.15"),
            new BigDecimal("0.3"),
            new BigDecimal("0.4")
    };

    /**
     * 获取实验课权重组（权重钩子实现；总分算法见
     * {@link AbstractScorePolicy#total(BizScore)} 模板方法）。
     *
     * @return [0.15, 0.15, 0.3, 0.4]
     */
    @Override
    public BigDecimal[] weights() {
        return WEIGHTS;
    }
}
