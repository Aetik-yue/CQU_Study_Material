package com.cqu.gradecloud.stats.vo;

import com.cqu.gradecloud.common.NumberRawSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;

/**
 * 直方图分箱 VO（GET /api/stats/class/{id} 的 bins 数组元素，M5.4 契约字段）。
 *
 * <p>契约：{label, count}——label 取值固定五种："0-59" / "60-69" / "70-79" /
 * "80-89" / "90-100"；count 为该段已发布成绩行数。</p>
 *
 * <p>序列化口径（坑 25）：count 是计数字段，豁免全局 Long→字符串。
 * 同时作为 MyBatis @Select 的结果映射目标（别名 label/`count`）。</p>
 *
 * @author 20240395严浩睿
 */
public class BinVO {

    /** 分箱标签（"0-59"/"60-69"/"70-79"/"80-89"/"90-100"） */
    private String label;

    /** 该段人数（计数字段豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long count;

    /**
     * 获取分箱标签。
     *
     * @return 标签
     */
    public String getLabel() {
        return label;
    }

    /**
     * 设置分箱标签。
     *
     * @param label 标签
     */
    public void setLabel(String label) {
        this.label = label;
    }

    /**
     * 获取该段人数。
     *
     * @return 人数
     */
    public Long getCount() {
        return count;
    }

    /**
     * 设置该段人数。
     *
     * @param count 人数
     */
    public void setCount(Long count) {
        this.count = count;
    }
}
