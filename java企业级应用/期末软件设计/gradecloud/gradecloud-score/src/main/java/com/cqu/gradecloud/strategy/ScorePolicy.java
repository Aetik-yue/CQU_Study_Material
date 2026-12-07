package com.cqu.gradecloud.strategy;

import com.cqu.gradecloud.biz.entity.BizScore;

import java.math.BigDecimal;

/**
 * 成绩权重策略接口（M5.1 策略模式，implement.md「ScorePolicy 接口：BigDecimal total(Score s)」）。
 *
 * <p>一门课程的<strong>课程类型</strong>（biz_course.course_type）决定总分计算口径：
 * 必修/选修走默认权重 {@link DefaultScorePolicy}（20/20/20/40），
 * 实验课走 {@link ExperimentScorePolicy}（15/15/30/40）；
 * 策略选择收口在 {@link ScorePolicyFactory}，业务代码不感知具体策略类。</p>
 *
 * <p>计分口径（BizScore 实体 Javadoc 同源）：四分项任一为 null（未录完）时
 * 总分返回 null——"未录完不计"；发布（M5 publish）前由 Service 先校验四项齐全，
 * 故发布链路上 total 恒有值。</p>
 *
 * <p><strong>M5 架构评审整改（模板方法，plan §8）</strong>：{@link #total} 的算法骨架
 * （null 检查 → 加权 → setScale(1, HALF_UP)）由抽象基类
 * {@link AbstractScorePolicy} 以模板方法统一收口，两个具体策略extends 它后
 * 只提供 {@link #weights()} 钩子；接口本身保持公开契约不变——
 * {@link #weights()} 是导出表权重说明（{@code ScoreExportService}）等
 * 真实消费点的依赖。</p>
 *
 * @author 20240395严浩睿
 */
public interface ScorePolicy {

    /**
     * 计算加权总分。
     *
     * @param score 成绩行（含四分项；实现只读取四分项，不回写）
     * @return 加权总分（保留 1 位小数，与 DECIMAL(5,1) 对齐）；四分项任一未录时返回 null
     */
    BigDecimal total(BizScore score);

    /**
     * 权重组（便于导出表头/前端展示权重口径）。
     *
     * <p>M5 架构评审整改后成为<strong>有真实消费点</strong>的契约：
     * {@code ScoreExportService} 在导出表表头下方输出权重说明行
     * （"总分=平时X%+期中X%+实验X%+期末X%"），权重即经
     * {@link ScorePolicyFactory} 取该班课程策略的本方法返回值换算。</p>
     *
     * @return [平时, 期中, 实验, 期末] 权重，和为 1
     */
    BigDecimal[] weights();
}
