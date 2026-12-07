package com.cqu.newspulse.dto;

import java.util.List;
import java.util.Map;

/**
 * 数据可视化看板统计 DTO。
 */
public record DashboardStatsDto(
        long totalArticles,
        long totalViews,
        long totalLikes,
        long totalStarred,
        long activeSources,
        List<Map<String, Object>> categoryDistribution,
        List<Map<String, Object>> dailyTrend,
        List<Map<String, Object>> topKeywords
) {}
