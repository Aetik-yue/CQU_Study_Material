package com.cqu.gradecloud.strategy;

import com.cqu.gradecloud.biz.entity.BizScore;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * 成绩策略工厂（M5.1）：按课程类型（biz_course.course_type）选择总分策略。
 *
 * <p>映射口径：EXPERIMENT → {@link ExperimentScorePolicy}（15/15/30/40）；
 * REQUIRED / ELECTIVE / <strong>未知或 null 兜底</strong> → {@link DefaultScorePolicy}
 * （20/20/20/40）。等级换算（A/B/C/D/F）与课程类型无关，一并收口在本类
 * {@link #computeGrade(BigDecimal)}（单一事实源，禁止散落）。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class ScorePolicyFactory {

    /** 实验课类型常量（biz_course.course_type 列，VARCHAR） */
    private static final String TYPE_EXPERIMENT = "EXPERIMENT";

    /** 默认策略（无状态单例，构造注入复用） */
    private final DefaultScorePolicy defaultScorePolicy;

    /** 实验课策略（无状态单例，构造注入复用） */
    private final ExperimentScorePolicy experimentScorePolicy;

    /**
     * 构造注入两个具体策略。
     *
     * @param defaultScorePolicy     默认策略
     * @param experimentScorePolicy  实验课策略
     */
    public ScorePolicyFactory(DefaultScorePolicy defaultScorePolicy,
                              ExperimentScorePolicy experimentScorePolicy) {
        this.defaultScorePolicy = defaultScorePolicy;
        this.experimentScorePolicy = experimentScorePolicy;
    }

    /**
     * 按课程类型选择总分策略。
     *
     * @param courseType 课程类型（biz_course.course_type；null/未知兜底默认策略）
     * @return 对应策略实例
     */
    public ScorePolicy of(String courseType) {
        if (TYPE_EXPERIMENT.equals(courseType)) {
            return experimentScorePolicy;
        }
        // REQUIRED / ELECTIVE / 未知 / null 一律默认策略（兜底口径）
        return defaultScorePolicy;
    }

    /**
     * 按课程类型获取权重组（M5 架构评审整改：weights() 的第一个真实消费点）。
     *
     * <p>导出表权重说明行（{@code ScoreExportService}，表头下方一行
     * "总分=平时X%+期中X%+实验X%+期末X%"）经本方法取该班课程策略的
     * 权重再换算百分比——策略选择仍收口在本类，调用方不感知具体策略类，
     * 与 {@link #recalc} 同口径（按 course_type 选策略）。</p>
     *
     * @param courseType 课程类型（biz_course.course_type；null/未知兜底默认策略）
     * @return [平时, 期中, 实验, 期末] 权重，和为 1
     */
    public BigDecimal[] weightsOf(String courseType) {
        return of(courseType).weights();
    }

    /**
     * 总分 → 等级换算（收口方法，与策略权重无关）：
     * A ≥90、B ≥80、C ≥70、D ≥60、F &lt;60；total 为 null 返回 null。
     *
     * @param total 加权总分（可为 null）
     * @return 等级字母 A/B/C/D/F；total 为 null 时返回 null
     */
    public static String computeGrade(BigDecimal total) {
        if (total == null) {
            return null;
        }
        if (total.compareTo(new BigDecimal("90")) >= 0) {
            return "A";
        }
        if (total.compareTo(new BigDecimal("80")) >= 0) {
            return "B";
        }
        if (total.compareTo(new BigDecimal("70")) >= 0) {
            return "C";
        }
        if (total.compareTo(new BigDecimal("60")) >= 0) {
            return "D";
        }
        return "F";
    }

    /**
     * 便捷重载：按课程类型对成绩行计算总分 + 等级并回写（重算收口，
     * 供录入/生成/发布三处复用，消除三处复制）。
     *
     * @param score      成绩行（四分项可能已变更）
     * @param courseType 该班课程类型
     */
    public void recalc(BizScore score, String courseType) {
        BigDecimal total = of(courseType).total(score);
        score.setTotal(total);
        score.setGrade(computeGrade(total));
    }
}
