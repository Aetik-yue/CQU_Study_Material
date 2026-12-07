package com.cqu.gradecloud.strategy;

import com.cqu.gradecloud.biz.entity.BizScore;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 成绩权重策略抽象基类（M5 架构评审整改：模板方法，补 plan §8 叙事 + 消 DRY）。
 *
 * <p><strong>模板方法模式（plan §8）</strong>：{@link #total(BizScore)} 是
 * <strong>模板方法</strong>——固定算法骨架对全部策略一致且禁止子类篡改：
 * <ol>
 *   <li><strong>null 检查</strong>：四分项任一为 null（未录完）→ 总分返回 null
 *       （"未录完不计"）；</li>
 *   <li><strong>加权求和</strong>：平时/期中/实验/期末 × 对应权重依次累加
 *       （权重来自抽象钩子 {@link #weights()}）；</li>
 *   <li><strong>精度收口</strong>：{@code setScale(1, RoundingMode.HALF_UP)}
 *       （与 DECIMAL(5,1) 对齐）。</li>
 * </ol>
 * 子类<strong>只需提供权重组</strong>（抽象钩子），不再各自复制
 * "null 检查 + 加权 + setScale"三段式代码（旧 Default/Experiment 两个实现
 * 逐字复制同一算法，改口径要改两处——DRY 整改）。</p>
 *
 * <p><strong>钩子可见性说明</strong>：钩子与接口 {@link ScorePolicy#weights()}
 * 同名同位且为 {@code public abstract}——接口 weights() 是公开契约
 * （导出表权重说明等消费点依赖它），子类若把钩子声明为 protected 会与
 * 接口公开方法冲突（Java 不允许削弱继承方法的可见性，编译报错），
 * 故钩子即接口方法的实现点，由子类以 public 给出。</p>
 *
 * <p>适用策略：{@link DefaultScorePolicy}（20/20/20/40）与
 * {@link ExperimentScorePolicy}（15/15/30/40）；策略选择仍收口在
 * {@link ScorePolicyFactory}，业务代码不感知具体策略类。</p>
 *
 * @author 20240395严浩睿
 */
public abstract class AbstractScorePolicy implements ScorePolicy {

    /**
     * 模板方法：固定算法骨架 + 权重钩子（plan §8）。
     *
     * <p>骨架步骤（对全部策略一致，{@code final} 禁止子类篡改）：
     * null 检查（未录完不计）→ 按 {@link #weights()} 加权求和 →
     * {@code setScale(1, HALF_UP)}。权重口径的差异全部下沉到子类钩子，
     * 算法本身单一事实源收口在本类。</p>
     *
     * @param score 成绩行（含四分项；实现只读取四分项，不回写）
     * @return 加权总分（保留 1 位小数，与 DECIMAL(5,1) 对齐）；四分项任一未录时返回 null
     */
    @Override
    public final BigDecimal total(BizScore score) {
        BigDecimal ordinary = score.getOrdinary();
        BigDecimal midTerm = score.getMidTerm();
        BigDecimal experiment = score.getExperiment();
        BigDecimal finalExam = score.getFinalExam();
        // 未录完不计：任一分项缺失则总分为 null（骨架步骤 1）
        if (ordinary == null || midTerm == null || experiment == null || finalExam == null) {
            return null;
        }
        // 加权求和：权重来自抽象钩子（骨架步骤 2）
        BigDecimal[] weights = weights();
        BigDecimal total = ordinary.multiply(weights[0])
                .add(midTerm.multiply(weights[1]))
                .add(experiment.multiply(weights[2]))
                .add(finalExam.multiply(weights[3]));
        // 精度收口（骨架步骤 3）：1 位小数，HALF_UP，与 DECIMAL(5,1) 对齐
        return total.setScale(1, RoundingMode.HALF_UP);
    }

    /**
     * 权重钩子（抽象）：子类提供本策略的权重组。
     *
     * <p>即接口 {@link ScorePolicy#weights()} 的实现点（公开契约，见类 Javadoc
     * "钩子可见性说明"）——数组顺序固定为 [平时, 期中, 实验, 期末]，和为 1。</p>
     *
     * @return [平时, 期中, 实验, 期末] 权重，和为 1
     */
    @Override
    public abstract BigDecimal[] weights();
}
