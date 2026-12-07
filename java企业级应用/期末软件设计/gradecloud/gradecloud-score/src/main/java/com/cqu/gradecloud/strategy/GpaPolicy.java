package com.cqu.gradecloud.strategy;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 绩点（GPA）策略（M5.1/M5.3）。
 *
 * <p>分数 → 绩点映射表（plan §5.1 / implement.md M5.1 权威口径，
 * 左闭右开区间，100 封顶 4.0）：</p>
 * <pre>
 *   90-100 → 4.0   85-89 → 3.7   82-84 → 3.3   78-81 → 3.0   75-77 → 2.7
 *   72-74 → 2.3   68-71 → 2.0   64-67 → 1.5   60-63 → 1.0   &lt;60 → 0
 * </pre>
 *
 * <p>加权 GPA = Sigma(绩点 x 学分) / Sigma(学分)（仅统计 status=1 已发布成绩，
 * 由调用方保证入参只含已发布行）；学分和为 0（无已发布成绩）时 GPA 返回 0。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class GpaPolicy {

    /**
     * 单条成绩输入（score 总分 + 课程学分）。
     *
     * <p>用 record（Java 17）承载不可变值对；调用方从 biz_score.total 与
     * biz_course.credit 组装。</p>
     *
     * @param score  该课程总分（已发布行，非 null）
     * @param credit 该课程学分
     */
    public record Pair(BigDecimal score, BigDecimal credit) {
    }

    /**
     * 分数 → 绩点映射（映射表见类 Javadoc）。
     *
     * @param score 总分（null 防御为 0 绩点）
     * @return 绩点（0 / 1.0 / 1.5 / 2.0 / 2.3 / 2.7 / 3.0 / 3.3 / 3.7 / 4.0）
     */
    public BigDecimal gradePoint(BigDecimal score) {
        if (score == null) {
            return BigDecimal.ZERO;
        }
        // compareTo 而非 >=/< 的 BigDecimal 装箱比较（equals 含精度语义，禁用）
        if (score.compareTo(new BigDecimal("90")) >= 0) {
            return new BigDecimal("4.0");
        }
        if (score.compareTo(new BigDecimal("85")) >= 0) {
            return new BigDecimal("3.7");
        }
        if (score.compareTo(new BigDecimal("82")) >= 0) {
            return new BigDecimal("3.3");
        }
        if (score.compareTo(new BigDecimal("78")) >= 0) {
            return new BigDecimal("3.0");
        }
        if (score.compareTo(new BigDecimal("75")) >= 0) {
            return new BigDecimal("2.7");
        }
        if (score.compareTo(new BigDecimal("72")) >= 0) {
            return new BigDecimal("2.3");
        }
        if (score.compareTo(new BigDecimal("68")) >= 0) {
            return new BigDecimal("2.0");
        }
        if (score.compareTo(new BigDecimal("64")) >= 0) {
            return new BigDecimal("1.5");
        }
        if (score.compareTo(new BigDecimal("60")) >= 0) {
            return new BigDecimal("1.0");
        }
        return BigDecimal.ZERO;
    }

    /**
     * 计算加权 GPA = Sigma(绩点 x 学分) / Sigma(学分)。
     *
     * <p>空列表或学分和为 0 返回 0（调用方上屏口径由 VO 决定）；
     * 结果保留 2 位小数（HALF_UP，GPA 惯例精度）。</p>
     *
     * @param pairs 成绩-学分对列表（仅已发布成绩）
     * @return 加权 GPA（2 位小数）
     */
    public BigDecimal computeGpa(List<Pair> pairs) {
        if (pairs == null || pairs.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal weightedSum = BigDecimal.ZERO;
        BigDecimal creditSum = BigDecimal.ZERO;
        for (Pair pair : pairs) {
            BigDecimal point = gradePoint(pair.score());
            BigDecimal credit = pair.credit() == null ? BigDecimal.ZERO : pair.credit();
            weightedSum = weightedSum.add(point.multiply(credit));
            creditSum = creditSum.add(credit);
        }
        if (creditSum.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return weightedSum.divide(creditSum, 2, RoundingMode.HALF_UP);
    }
}
