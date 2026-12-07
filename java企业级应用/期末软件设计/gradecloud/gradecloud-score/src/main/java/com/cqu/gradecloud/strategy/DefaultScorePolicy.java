package com.cqu.gradecloud.strategy;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * 默认权重策略：平时 20% / 期中 20% / 实验 20% / 期末 40%（M5.1）。
 *
 * <p>适用课程类型：REQUIRED 必修 / ELECTIVE 选修（含未知类型的兜底，
 * 见 {@link ScorePolicyFactory}）。无状态单例（@Component），
 * 可安全并发调用。</p>
 *
 * <p><strong>M5 架构评审整改（模板方法，plan §8）</strong>：总分算法骨架
 * （null 检查 → 加权 → setScale(1, HALF_UP)）上移至
 * {@link AbstractScorePolicy#total(BizScore)} 模板方法，本类只保留
 * 权重钩子 {@link #weights()}（WEIGHTS 常量随之成为本类唯一职责）——
 * 消除旧实现与 {@link ExperimentScorePolicy} 逐字复制的三段式算法。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class DefaultScorePolicy extends AbstractScorePolicy {

    /** 权重：平时 0.2 / 期中 0.2 / 实验 0.2 / 期末 0.4（和为 1） */
    private static final BigDecimal[] WEIGHTS = {
            new BigDecimal("0.2"),
            new BigDecimal("0.2"),
            new BigDecimal("0.2"),
            new BigDecimal("0.4")
    };

    /**
     * 获取默认权重组（权重钩子实现；总分算法见
     * {@link AbstractScorePolicy#total(BizScore)} 模板方法）。
     *
     * @return [0.2, 0.2, 0.2, 0.4]
     */
    @Override
    public BigDecimal[] weights() {
        return WEIGHTS;
    }
}
