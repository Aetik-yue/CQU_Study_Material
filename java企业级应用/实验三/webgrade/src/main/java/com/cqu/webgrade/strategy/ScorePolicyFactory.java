package com.cqu.webgrade.strategy;

import com.cqu.webgrade.domain.entity.Course;

/**
 * 权重策略工厂（简单工厂）：按课程类型产出对应总分策略。
 */
public final class ScorePolicyFactory {

    private static final ScorePolicy DEFAULT = new DefaultScorePolicy();
    private static final ScorePolicy EXPERIMENT = new ExperimentScorePolicy();

    private ScorePolicyFactory() {}

    public static ScorePolicy of(Course course) {
        if (course != null && Course.TYPE_EXPERIMENT.equals(course.getCourseType())) {
            return EXPERIMENT;
        }
        return DEFAULT;
    }

    /** 默认策略（无课程上下文时） */
    public static ScorePolicy defaultPolicy() {
        return DEFAULT;
    }
}
