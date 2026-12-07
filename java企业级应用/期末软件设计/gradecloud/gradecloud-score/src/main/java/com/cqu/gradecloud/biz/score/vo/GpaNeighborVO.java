package com.cqu.gradecloud.biz.score.vo;

import com.cqu.gradecloud.common.NumberRawSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;

import java.math.BigDecimal;

/**
 * GPA 排名邻居行 VO（GET /api/rank/gpa 的 neighbors 数组元素，M5.3 契约字段）。
 *
 * <p>契约：{position, nameMasked, gpa}——排名前后各 1 人，
 * 姓名脱敏为"首字 + *"（如 张*）。</p>
 *
 * <p>序列化口径（坑 25）：position 是名次字段，豁免全局 Long→字符串。</p>
 *
 * @author 20240395严浩睿
 */
public class GpaNeighborVO {

    /** 邻居的行政班 GPA 名次（计数字段豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long position;

    /** 脱敏姓名（首字 + *，如 张*；隐私口径） */
    private String nameMasked;

    /** 邻居的加权 GPA（2 位小数） */
    private BigDecimal gpa;

    /**
     * 获取邻居名次。
     *
     * @return 名次
     */
    public Long getPosition() {
        return position;
    }

    /**
     * 设置邻居名次。
     *
     * @param position 名次
     */
    public void setPosition(Long position) {
        this.position = position;
    }

    /**
     * 获取脱敏姓名。
     *
     * @return 脱敏姓名
     */
    public String getNameMasked() {
        return nameMasked;
    }

    /**
     * 设置脱敏姓名。
     *
     * @param nameMasked 脱敏姓名
     */
    public void setNameMasked(String nameMasked) {
        this.nameMasked = nameMasked;
    }

    /**
     * 获取邻居 GPA。
     *
     * @return GPA
     */
    public BigDecimal getGpa() {
        return gpa;
    }

    /**
     * 设置邻居 GPA。
     *
     * @param gpa GPA
     */
    public void setGpa(BigDecimal gpa) {
        this.gpa = gpa;
    }
}
