package com.cqu.gradeboot.strategy;

import com.cqu.gradeboot.biz.entity.BizScore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 成绩权重策略 + 等级换算单元测试（M8 收口，对应 implement.md M8 测试清单第二条）。
 *
 * <p>覆盖口径（implement.md M5.1 权威值）：</p>
 * <ul>
 *   <li><strong>Default 策略 20/20/20/40</strong>：精确值逐项断言
 *       （90/80/70/60 → 18+16+14+24 = 72.0），含 HALF_UP 舍入案例；</li>
 *   <li><strong>Experiment 策略 15/15/30/40</strong>：精确值断言，
 *       <strong>75.5 案例与 smoke-score check 11 同口径</strong>
 *       （80/70/90/65 → 12+10.5+27+26 = 75.5，冒烟与单测钉死同一数值）；</li>
 *   <li><strong>null 分项行为</strong>：四项任一为 null → total 返回 null
 *       （"未录完不计"契约，模板方法骨架步骤 1）；</li>
 *   <li><strong>computeGrade 边界</strong>：89.5→B、90→A、59.5→F、60→D
 *       （等级换算单一事实源 ScorePolicyFactory.computeGrade）。</li>
 * </ul>
 *
 * <p>选型说明：策略类是纯计算组件（模板方法 + 权重钩子），等级换算是静态纯函数，
 * 无容器依赖，纯单元测试最快且断言最精确；权重数组本身（和为 1）也一并断言，
 * 防止未来改权重时和值漂移。</p>
 *
 * @author 20240395严浩睿
 */
class ScorePolicyTest {

    /** 默认策略（20/20/20/40） */
    private final DefaultScorePolicy defaultPolicy = new DefaultScorePolicy();

    /** 实验课策略（15/15/30/40） */
    private final ExperimentScorePolicy experimentPolicy = new ExperimentScorePolicy();

    /**
     * 构造成绩行（四分项，null = 未录）。
     *
     * @param ordinary   平时
     * @param midTerm    期中
     * @param experiment 实验
     * @param finalExam  期末
     * @return BizScore 实例
     */
    private BizScore score(BigDecimal ordinary, BigDecimal midTerm,
                           BigDecimal experiment, BigDecimal finalExam) {
        BizScore score = new BizScore();
        score.setOrdinary(ordinary);
        score.setMidTerm(midTerm);
        score.setExperiment(experiment);
        score.setFinalExam(finalExam);
        return score;
    }

    /**
     * 整数分项便捷构造（避免调用点满屏 BigDecimal.valueOf）。
     *
     * @param ordinary   平时
     * @param midTerm    期中
     * @param experiment 实验
     * @param finalExam  期末
     * @return BizScore 实例
     */
    private BizScore score(int ordinary, int midTerm, int experiment, int finalExam) {
        return score(BigDecimal.valueOf(ordinary), BigDecimal.valueOf(midTerm),
                BigDecimal.valueOf(experiment), BigDecimal.valueOf(finalExam));
    }

    /**
     * 混合分项构造（整数 + 末位 BigDecimal，测 HALF_UP 舍入专用）。
     *
     * @param ordinary   平时
     * @param midTerm    期中
     * @param experiment 实验
     * @param finalExam  期末
     * @return BizScore 实例
     */
    private BizScore score(int ordinary, int midTerm, int experiment, BigDecimal finalExam) {
        return score(BigDecimal.valueOf(ordinary), BigDecimal.valueOf(midTerm),
                BigDecimal.valueOf(experiment), finalExam);
    }

    /**
     * Default 策略精确值：20/20/20/40 权重与加权结果。
     */
    @Test
    @DisplayName("Default 策略 20/20/20/40：权重组与加权精确值")
    void defaultPolicyExactValues() {
        // 权重组契约：顺序 [平时, 期中, 实验, 期末]，和恒为 1
        BigDecimal[] weights = defaultPolicy.weights();
        assertEquals(4, weights.length, "权重组必须是四段");
        assertEquals(0, weights[0].compareTo(new BigDecimal("0.2")));
        assertEquals(0, weights[1].compareTo(new BigDecimal("0.2")));
        assertEquals(0, weights[2].compareTo(new BigDecimal("0.2")));
        assertEquals(0, weights[3].compareTo(new BigDecimal("0.4")));
        assertEquals(0, weights[0].add(weights[1]).add(weights[2]).add(weights[3])
                        .compareTo(BigDecimal.ONE), "权重和必须为 1");

        // 90/80/70/60 → 90*.2 + 80*.2 + 70*.2 + 60*.4 = 18+16+14+24 = 72.0
        BigDecimal total = defaultPolicy.total(score(90, 80, 70, 60));
        assertEquals(0, total.compareTo(new BigDecimal("72.0")), "Default 加权必须精确等于 72.0");

        // 满分案例：100/100/100/100 → 100.0（上限不被权重扭曲）
        total = defaultPolicy.total(score(100, 100, 100, 100));
        assertEquals(0, total.compareTo(new BigDecimal("100.0")), "满分加权必须仍是 100.0");

        // HALF_UP 舍入案例：85/75/65/62.25 → 17+15+13+24.9 = 69.9（1 位小数收口）
        total = defaultPolicy.total(score(85, 75, 65, new BigDecimal("62.25")));
        assertEquals(0, total.compareTo(new BigDecimal("69.9")), "1 位小数 HALF_UP 收口");
        assertEquals(1, total.scale(), "total 必须保持 1 位小数（与 DECIMAL(5,1) 对齐）");
    }

    /**
     * Experiment 策略精确值：15/15/30/40 权重，75.5 案例与 smoke-score check 11 同口径。
     */
    @Test
    @DisplayName("Experiment 策略 15/15/30/40：75.5 案例与 smoke-score check 11 同口径")
    void experimentPolicyExactValues() {
        BigDecimal[] weights = experimentPolicy.weights();
        assertEquals(0, weights[0].compareTo(new BigDecimal("0.15")));
        assertEquals(0, weights[1].compareTo(new BigDecimal("0.15")));
        assertEquals(0, weights[2].compareTo(new BigDecimal("0.3")));
        assertEquals(0, weights[3].compareTo(new BigDecimal("0.4")));
        assertEquals(0, weights[0].add(weights[1]).add(weights[2]).add(weights[3])
                        .compareTo(BigDecimal.ONE), "权重和必须为 1");

        // 80/70/90/65 → 80*.15 + 70*.15 + 90*.3 + 65*.4 = 12+10.5+27+26 = 75.5
        // （smoke-score check 11 与 smoke-m7 check 8 均钉死此值，防权重漂移）
        BigDecimal total = experimentPolicy.total(score(80, 70, 90, 65));
        assertEquals(0, total.compareTo(new BigDecimal("75.5")),
                "Experiment 加权必须精确等于 75.5（与冒烟同口径）");

        // 40/40/40/50 → 6+6+12+20 = 44.0（smoke-m7 check 8 钉死值）
        total = experimentPolicy.total(score(40, 40, 40, 50));
        assertEquals(0, total.compareTo(new BigDecimal("44.0")), "smoke-m7 check 8 同口径值");

        // 实验课权重差异可观测：同一组分下 Default 与 Experiment 结果必须不同
        // （否则说明两个策略被误实现为同一套权重）
        BigDecimal underDefault = defaultPolicy.total(score(80, 70, 90, 65));
        assertNotEquals(0, underDefault.compareTo(new BigDecimal("75.5")),
                "同一组分在 Default 策略下不应得到 Experiment 的结果");
    }

    /**
     * null 分项行为：四项任一缺失 → total 为 null（"未录完不计"）。
     *
     * <p>本方法统一走 BigDecimal 入口（bd 工厂 + 显式 null），避免 int/null
     * 混合重载的歧义。</p>
     */
    @Test
    @DisplayName("null 分项：任一分项未录 → total 返回 null（未录完不计）")
    void nullComponentYieldsNullTotal() {
        // 全 null
        assertNull(defaultPolicy.total(score(null, null, null, null)), "四项全缺必须 null");
        // 仅缺期末
        assertNull(defaultPolicy.total(score(bd(90), bd(80), bd(70), null)), "缺期末必须 null");
        // 仅缺平时
        assertNull(defaultPolicy.total(score(null, bd(80), bd(70), bd(60))), "缺平时必须 null");
        // 仅缺期中
        assertNull(defaultPolicy.total(score(bd(90), null, bd(70), bd(60))), "缺期中必须 null");
        // 仅缺实验
        assertNull(defaultPolicy.total(score(bd(90), bd(80), null, bd(60))), "缺实验必须 null");
        // Experiment 策略同口径（模板方法骨架对两策略一致）
        assertNull(experimentPolicy.total(score(bd(80), bd(70), bd(90), null)),
                "Experiment 缺项同样 null");
    }

    /**
     * 整数 → BigDecimal 便捷工厂。
     *
     * @param value 整数分项
     * @return BigDecimal 实例
     */
    private static BigDecimal bd(int value) {
        return BigDecimal.valueOf(value);
    }

    /**
     * computeGrade 等级换算边界：A≥90、B≥80、C≥70、D≥60、F&lt;60。
     */
    @Test
    @DisplayName("computeGrade 边界：89.5→B、90→A、59.5→F、60→D")
    void computeGradeBoundaries() {
        // ---- 上线边界（左闭右开，等值归上档）----
        assertEquals("A", ScorePolicyFactory.computeGrade(new BigDecimal("90")), "90 必须归 A");
        assertEquals("A", ScorePolicyFactory.computeGrade(new BigDecimal("100")), "100 仍归 A");
        assertEquals("B", ScorePolicyFactory.computeGrade(new BigDecimal("89.5")), "89.5 归 B");
        assertEquals("B", ScorePolicyFactory.computeGrade(new BigDecimal("80")), "80 必须归 B");
        assertEquals("C", ScorePolicyFactory.computeGrade(new BigDecimal("79.9")), "79.9 归 C");
        assertEquals("C", ScorePolicyFactory.computeGrade(new BigDecimal("70")), "70 必须归 C");
        assertEquals("D", ScorePolicyFactory.computeGrade(new BigDecimal("69.9")), "69.9 归 D");
        assertEquals("D", ScorePolicyFactory.computeGrade(new BigDecimal("60")), "60 必须归 D");
        assertEquals("F", ScorePolicyFactory.computeGrade(new BigDecimal("59.5")), "59.5 归 F");
        assertEquals("F", ScorePolicyFactory.computeGrade(new BigDecimal("0")), "0 归 F");
        // null 语义：未录完不计等级
        assertNull(ScorePolicyFactory.computeGrade(null), "null 总分 → null 等级");
    }

    /**
     * 策略工厂选择口径：EXPERIMENT → 实验策略；REQUIRED/ELECTIVE/null/未知 → 默认策略。
     */
    @Test
    @DisplayName("策略工厂：EXPERIMENT 走实验策略，其余（含 null）兜底默认策略")
    void factorySelectsByCourseType() {
        ScorePolicyFactory factory = new ScorePolicyFactory(defaultPolicy, experimentPolicy);
        assertSame(experimentPolicy, factory.of("EXPERIMENT"), "EXPERIMENT 必须命中实验策略");
        assertSame(defaultPolicy, factory.of("REQUIRED"), "REQUIRED 走默认策略");
        assertSame(defaultPolicy, factory.of("ELECTIVE"), "ELECTIVE 走默认策略");
        assertSame(defaultPolicy, factory.of(null), "null 兜底默认策略");
        assertSame(defaultPolicy, factory.of("UNKNOWN-TYPE"), "未知类型兜底默认策略");
        // weightsOf 与 of 同源（导出表权重说明行的取数口径）
        assertEquals(0, factory.weightsOf("EXPERIMENT")[2].compareTo(new BigDecimal("0.3")),
                "weightsOf 必须按课程类型选策略");
    }

    /**
     * recalc 回写口径：总分与等级一并回写成绩行（录入/生成/发布三处复用点）。
     *
     * <p>75.5 落在 [70,80) → 等级 C（与 data.sql 种子 75.5→C 口径一致）。</p>
     */
    @Test
    @DisplayName("recalc：总分与等级一并回写成绩行（75.5 → C）")
    void recalcWritesTotalAndGrade() {
        ScorePolicyFactory factory = new ScorePolicyFactory(defaultPolicy, experimentPolicy);
        BizScore row = score(80, 70, 90, 65); // EXPERIMENT 权重下 75.5 → C
        factory.recalc(row, "EXPERIMENT");
        assertEquals(0, row.getTotal().compareTo(new BigDecimal("75.5")), "total 必须回写");
        assertEquals("C", row.getGrade(), "75.5 在 [70,80) 区间，等级必须为 C");
    }
}
