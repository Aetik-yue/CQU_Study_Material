package com.cqu.gradecloud.biz.score.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 成绩发布请求体（POST /api/scores/publish，M5.2）。
 *
 * <p>发布前置校验（Service）：全班成绩行四分项齐全（缺 → 400
 * "还有 N 名学生成绩未录完"）；通过后全部重算、status=1、回填 published_at，
 * 并发布 {@code ScorePublishedEvent} 触发学生通知。</p>
 *
 * @author 20240395严浩睿
 */
public class PublishDTO {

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
