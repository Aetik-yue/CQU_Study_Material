package com.cqu.gradecloud.biz.score.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 成绩模拟生成请求体（POST /api/scores/generate，M5.2）。
 *
 * <p>对目标教学班全部<strong>草稿行</strong>（status=0）按
 * {@code SimulateStrategy} 正态生成分项并重算 total/grade；
 * 已发布行自动跳过（幂等可重复调用）。</p>
 *
 * @author 20240395严浩睿
 */
public class SimulateDTO {

    /** 目标教学班 id（本人任教班或 ADMIN） */
    @NotNull(message = "classId 不能为空")
    @Positive(message = "classId 必须为正整数")
    private Long classId;

    /**
     * 获取教学班 id。
     *
     * @return 教学班 id
     */
    public Long getClassId() {
        return classId;
    }

    /**
     * 设置教学班 id。
     *
     * @param classId 教学班 id
     */
    public void setClassId(Long classId) {
        this.classId = classId;
    }
}
