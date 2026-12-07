package com.cqu.newspulse.crawler.strategy;

import com.cqu.newspulse.entity.CrawlSource;
import com.cqu.newspulse.entity.NewsArticle;
import org.jsoup.nodes.Document;

import java.util.List;

/**
 * 新闻解析策略接口（策略模式 Strategy Pattern）。
 * 针对不同校内新闻站点或栏目页面结构，提供统一的列表链接抽取与详情页字段解析契约。
 */
public interface NewsParserStrategy {

    /**
     * 当前策略支持的解析类型标识（如 CQU_NEWS_V2）。
     */
    String getParserType();

    /**
     * 从列表页 DOM 中抽取去重后的新闻详情页绝对 URL 列表。
     */
    List<String> extractArticleLinks(Document listDoc, String listUrl);

    /**
     * 从详情页 DOM 中解析标题、日期、供稿部门、作者、正文及首图，封装为 NewsArticle（未清洗与未持久化前）。
     */
    NewsArticle parseArticleDetail(Document detailDoc, String articleUrl, CrawlSource source);
}
