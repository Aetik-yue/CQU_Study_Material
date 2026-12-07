package com.cqu.gradecloud.api.dto;

import java.util.List;

/**
 * 认证服务仪表盘聚合指标（score 仪表盘经 Feign 拉取）。
 *
 * @author 20240395严浩睿
 */
public class AuthOverviewDTO {
    private long todayAuditCount;
    private long unreadNotificationCount;
    private List<TrendPointDTO> trend7d;

    public long getTodayAuditCount() { return todayAuditCount; }
    public void setTodayAuditCount(long todayAuditCount) { this.todayAuditCount = todayAuditCount; }
    public long getUnreadNotificationCount() { return unreadNotificationCount; }
    public void setUnreadNotificationCount(long unreadNotificationCount) { this.unreadNotificationCount = unreadNotificationCount; }
    public List<TrendPointDTO> getTrend7d() { return trend7d; }
    public void setTrend7d(List<TrendPointDTO> trend7d) { this.trend7d = trend7d; }
}
