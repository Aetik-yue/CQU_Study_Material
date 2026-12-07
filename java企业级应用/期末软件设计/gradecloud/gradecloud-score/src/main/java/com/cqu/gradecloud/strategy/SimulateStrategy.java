package com.cqu.gradecloud.strategy;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;

/**
 * 成绩模拟生成策略（M5.1，迁移实验一随机生成思路）。
 *
 * <p>按<strong>正态分布</strong> N(mu=75, sigma=12) 生成单个分项，
 * 截断在 [40, 98] 区间（重采样拒绝法：落在区间外直接重新采样，
 * 保证分布仍近似正态而非边界堆积）；保留 1 位小数（HALF_UP）。</p>
 *
 * <p>随机源用 {@link SecureRandom}（安全随机数实践；模拟数据虽非安全敏感，
 * 但 SecureRandom 无额外成本且避免 Random 常见种子里程碑问题）。
 * 无状态单例（@Component），线程安全。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class SimulateStrategy {

    /** 正态均值 mu（教师录分场景的典型班级平均水平） */
    private static final double MEAN = 75.0;

    /** 正态标准差 sigma（决定分数离散度，12 分约覆盖 51-99 的主体区间） */
    private static final double SIGMA = 12.0;

    /** 分项下限（截断） */
    private static final double LOWER = 40.0;

    /** 分项上限（截断） */
    private static final double UPPER = 98.0;

    /** 安全随机源（SecureRandom 实例本身线程安全） */
    private final SecureRandom random = new SecureRandom();

    /**
     * 生成一个模拟分项（正态 mu=75 sigma=12，截断 40-98，1 位小数）。
     *
     * @return 模拟分项（40.0 - 98.0）
     */
    public BigDecimal nextScore() {
        double value;
        // 重采样拒绝法：落在 [LOWER, UPPER] 之外直接重新采样，不做边界钳制，
        // 避免截断处堆积（保留正态形状）
        do {
            value = random.nextGaussian() * SIGMA + MEAN;
        } while (value < LOWER || value > UPPER);
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP);
    }
}
