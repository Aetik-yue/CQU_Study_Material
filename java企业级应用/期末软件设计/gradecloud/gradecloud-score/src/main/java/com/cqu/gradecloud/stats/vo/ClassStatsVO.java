package com.cqu.gradecloud.stats.vo;

import java.math.BigDecimal;
import java.util.List;

/**
 * 班级成绩统计 VO（GET /api/stats/class/{id}，M5.4 契约字段）。
 *
 * <p>契约：{avg, max, min, passRate, excellentRate, bins}——仅统计 status=1
 * 已发布成绩；passRate/excellentRate 为百分数（60 分及格、90 分优秀线），
 * 两位小数；bins 五段直方图（由 Service 补齐空段顺序）。</p>
 *
 * <p>序列化口径：avg/max/min/rate 全部 BigDecimal 数值
 * （write-bigdecimal-as-plain 压平，ECharts 可直接渲染，坑 13）。</p>
 *
 * <p>本类同时作为 MyBatis @Select 的结果映射目标（别名 avg/max/min/
 * passRate/excellentRate）。</p>
 *
 * @author 20240395严浩睿
 */
public class ClassStatsVO {

    /** 平均分 */
    private BigDecimal avg;

    /** 最高分 */
    private BigDecimal max;

    /** 最低分 */
    private BigDecimal min;

    /** 及格率（total >= 60 占比，百分数两位小数，如 86.67） */
    private BigDecimal passRate;

    /** 优秀率（total >= 90 占比，百分数两位小数） */
    private BigDecimal excellentRate;

    /** 五段直方图（Service 补齐空段，恒为 5 个元素按段序排列） */
    private List<BinVO> bins;

    /**
     * 获取平均分。
     *
     * @return 平均分
     */
    public BigDecimal getAvg() {
        return avg;
    }

    /**
     * 设置平均分。
     *
     * @param avg 平均分
     */
    public void setAvg(BigDecimal avg) {
        this.avg = avg;
    }

    /**
     * 获取最高分。
     *
     * @return 最高分
     */
    public BigDecimal getMax() {
        return max;
    }

    /**
     * 设置最高分。
     *
     * @param max 最高分
     */
    public void setMax(BigDecimal max) {
        this.max = max;
    }

    /**
     * 获取最低分。
     *
     * @return 最低分
     */
    public BigDecimal getMin() {
        return min;
    }

    /**
     * 设置最低分。
     *
     * @param min 最低分
     */
    public void setMin(BigDecimal min) {
        this.min = min;
    }

    /**
     * 获取及格率。
     *
     * @return 及格率（百分数）
     */
    public BigDecimal getPassRate() {
        return passRate;
    }

    /**
     * 设置及格率。
     *
     * @param passRate 及格率
     */
    public void setPassRate(BigDecimal passRate) {
        this.passRate = passRate;
    }

    /**
     * 获取优秀率。
     *
     * @return 优秀率（百分数）
     */
    public BigDecimal getExcellentRate() {
        return excellentRate;
    }

    /**
     * 设置优秀率。
     *
     * @param excellentRate 优秀率
     */
    public void setExcellentRate(BigDecimal excellentRate) {
        this.excellentRate = excellentRate;
    }

    /**
     * 获取分箱数组。
     *
     * @return 五段分箱
     */
    public List<BinVO> getBins() {
        return bins;
    }

    /**
     * 设置分箱数组。
     *
     * @param bins 五段分箱
     */
    public void setBins(List<BinVO> bins) {
        this.bins = bins;
    }
}
