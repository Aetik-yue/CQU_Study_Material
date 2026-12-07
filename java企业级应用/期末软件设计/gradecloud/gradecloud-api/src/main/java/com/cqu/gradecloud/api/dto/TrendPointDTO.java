package com.cqu.gradecloud.api.dto;

/**
 * 7日审计趋势单点 DTO。
 *
 * @author 20240395严浩睿
 */
public class TrendPointDTO {
    private String date;
    private long count;

    public TrendPointDTO() {}
    public TrendPointDTO(String date, long count) { this.date = date; this.count = count; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public long getCount() { return count; }
    public void setCount(long count) { this.count = count; }
}
