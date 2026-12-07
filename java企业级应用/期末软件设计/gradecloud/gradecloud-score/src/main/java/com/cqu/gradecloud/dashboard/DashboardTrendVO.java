package com.cqu.gradecloud.dashboard;

/**
 * 仪表盘趋势点 VO（GET /api/dashboard/stats 的 trend7d 数组元素，M7.3 契约字段）。
 *
 * <p>契约：{@code {date: "MM-dd", count}}——date 为近 7 天的月-日标签
 * （如 "11-18"）；count 为当日 sys_audit_log 新增条数（无审计的日期补 0，
 * 恒 7 个点，前端 ECharts 折线直接消费）。</p>
 *
 * <p>序列化口径（坑 25）：count 是计数字段，{@code @JsonSerialize(NumberRawSerializer)}
 * 豁免全局 Long→字符串（ECharts 拿到字符串会渲染 NaN）；本类同时作为
 * {@code SysAuditLogMapper.countByDay} 的结果映射目标（别名 date/{@code count}）。</p>
 *
 * @author 20240395严浩睿
 */
public class DashboardTrendVO {

    /** 日期标签（MM-dd，如 "11-18"） */
    private String date;

    /**
     * 当日审计条数（计数字段，豁免全局 Long→字符串序列化，保持 JSON 数值）。
     */
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(
            using = com.cqu.gradecloud.common.NumberRawSerializer.class)
    private Long count;

    /**
     * 构造（MyBatis 结果映射需要无参构造）。
     */
    public DashboardTrendVO() {
    }

    /**
     * 便捷构造。
     *
     * @param date  日期标签（MM-dd）
     * @param count 当日审计条数
     */
    public DashboardTrendVO(String date, Long count) {
        this.date = date;
        this.count = count;
    }

    /**
     * 获取日期标签。
     *
     * @return MM-dd
     */
    public String getDate() {
        return date;
    }

    /**
     * 设置日期标签。
     *
     * @param date MM-dd
     */
    public void setDate(String date) {
        this.date = date;
    }

    /**
     * 获取当日审计条数。
     *
     * @return 条数
     */
    public Long getCount() {
        return count;
    }

    /**
     * 设置当日审计条数。
     *
     * @param count 条数
     */
    public void setCount(Long count) {
        this.count = count;
    }
}
