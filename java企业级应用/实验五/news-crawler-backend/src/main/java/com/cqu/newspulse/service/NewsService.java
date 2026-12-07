package com.cqu.newspulse.service;

import com.cqu.newspulse.dto.DashboardStatsDto;
import com.cqu.newspulse.entity.NewsArticle;
import com.cqu.newspulse.repository.CrawlSourceRepository;
import com.cqu.newspulse.repository.NewsArticleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

/**
 * 新闻业务服务层：提供分页检索、详情阅读、点赞/收藏交互、热榜统计与 CSV 导出。
 */
@Service
public class NewsService {

    private final NewsArticleRepository articleRepository;
    private final CrawlSourceRepository sourceRepository;

    public NewsService(NewsArticleRepository articleRepository, CrawlSourceRepository sourceRepository) {
        this.articleRepository = articleRepository;
        this.sourceRepository = sourceRepository;
    }

    public Page<NewsArticle> search(
            String category,
            boolean starredOnly,
            String keyword,
            LocalDate startDate,
            LocalDate endDate,
            String sortBy,
            int page,
            int size) {
        Sort sort = switch (sortBy == null ? "latest" : sortBy) {
            case "hottest" -> Sort.by(Sort.Direction.DESC, "viewCount", "publishDate");
            case "mostLiked" -> Sort.by(Sort.Direction.DESC, "likedCount", "publishDate");
            default -> Sort.by(Sort.Direction.DESC, "publishDate", "id");
        };
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), sort);
        return articleRepository.searchArticles(category, starredOnly, keyword, startDate, endDate, pageable);
    }

    @Transactional
    public NewsArticle getDetailAndIncrementView(Long id) {
        NewsArticle article = articleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("新闻不存在: " + id));
        article.setViewCount(article.getViewCount() + 1);
        return articleRepository.save(article);
    }

    @Transactional
    public NewsArticle likeArticle(Long id) {
        NewsArticle article = articleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("新闻不存在: " + id));
        article.setLikedCount(article.getLikedCount() + 1);
        return articleRepository.save(article);
    }

    @Transactional
    public NewsArticle toggleStar(Long id) {
        NewsArticle article = articleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("新闻不存在: " + id));
        article.setStarred(!Boolean.TRUE.equals(article.getStarred()));
        return articleRepository.save(article);
    }

    @Transactional
    public void deleteArticle(Long id) {
        if (!articleRepository.existsById(id)) {
            throw new IllegalArgumentException("新闻不存在: " + id);
        }
        articleRepository.deleteById(id);
    }

    public List<NewsArticle> getHotRanking() {
        return articleRepository.findTop10ByOrderByViewCountDescPublishDateDesc();
    }

    public DashboardStatsDto getDashboardStats() {
        long totalArticles = articleRepository.count();
        long totalViews = 0;
        long totalLikes = 0;
        long totalStarred = 0;
        List<Object[]> eng = articleRepository.aggregateEngagement();
        if (!eng.isEmpty()) {
            Object[] row = eng.get(0);
            totalViews = ((Number) row[0]).longValue();
            totalLikes = ((Number) row[1]).longValue();
            totalStarred = ((Number) row[2]).longValue();
        }
        long activeSources = sourceRepository.findByEnabledTrue().size();

        List<Map<String, Object>> categoryDist = new ArrayList<>();
        for (Object[] row : articleRepository.countByCategory()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", row[0]);
            item.put("value", ((Number) row[1]).longValue());
            categoryDist.add(item);
        }

        List<Map<String, Object>> dailyTrend = new ArrayList<>();
        List<Object[]> trendRows = articleRepository.countByPublishDate(PageRequest.of(0, 14));
        Collections.reverse(trendRows);
        for (Object[] row : trendRows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", row[0].toString());
            item.put("count", ((Number) row[1]).longValue());
            dailyTrend.add(item);
        }

        // 统计全库高频关键词 Top 15
        Map<String, Long> kwCount = new HashMap<>();
        for (NewsArticle a : articleRepository.findAll()) {
            if (a.getKeywords() == null || a.getKeywords().isBlank()) continue;
            for (String kw : a.getKeywords().split(",")) {
                String t = kw.trim();
                if (!t.isEmpty()) {
                    kwCount.merge(t, 1L, Long::sum);
                }
            }
        }
        List<Map<String, Object>> topKeywords = kwCount.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .limit(15)
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("name", e.getKey());
                    m.put("value", e.getValue());
                    return m;
                })
                .toList();

        return new DashboardStatsDto(
                totalArticles, totalViews, totalLikes, totalStarred,
                activeSources, categoryDist, dailyTrend, topKeywords
        );
    }

    public String exportCsv(String category, String keyword) {
        List<NewsArticle> list = search(category, false, keyword, null, null, "latest", 0, 50).getContent();
        StringBuilder sb = new StringBuilder("\uFEFFID,栏目,标题,发布日期,供稿单位,作者,关键词,浏览量,点赞数,原文链接\n");
        for (NewsArticle a : list) {
            sb.append(a.getId()).append(',')
              .append(csvEscape(a.getCategory())).append(',')
              .append(csvEscape(a.getTitle())).append(',')
              .append(a.getPublishDate() != null ? a.getPublishDate() : "").append(',')
              .append(csvEscape(a.getSourceDept())).append(',')
              .append(csvEscape(a.getAuthor())).append(',')
              .append(csvEscape(a.getKeywords())).append(',')
              .append(a.getViewCount()).append(',')
              .append(a.getLikedCount()).append(',')
              .append(csvEscape(a.getSourceUrl())).append('\n');
        }
        return sb.toString();
    }

    private String csvEscape(String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
