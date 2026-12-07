package com.cqu.newspulse.crawler;

import com.cqu.newspulse.config.CrawlerProperties;
import com.cqu.newspulse.crawler.event.CrawlCompletedEvent;
import com.cqu.newspulse.crawler.strategy.NewsParserFactory;
import com.cqu.newspulse.crawler.strategy.NewsParserStrategy;
import com.cqu.newspulse.crawler.util.KeywordExtractor;
import com.cqu.newspulse.entity.CrawlSource;
import com.cqu.newspulse.entity.CrawlTaskLog;
import com.cqu.newspulse.entity.NewsArticle;
import com.cqu.newspulse.repository.CrawlSourceRepository;
import com.cqu.newspulse.repository.CrawlTaskLogRepository;
import com.cqu.newspulse.repository.NewsArticleRepository;
import com.cqu.newspulse.security.HtmlSanitizer;
import com.cqu.newspulse.security.UrlSecurityValidator;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 抽象新闻爬虫模板类（模板方法模式 Template Method Pattern）。
 * 固化标准抓取流水线：
 * 1. SSRF URL 安全校验 -> 2. 拉取列表页 DOM -> 3. 策略抽取链接 ->
 * 4. SHA-256 增量去重 -> 5. 礼貌延时拉取详情页 -> 6. 策略解析字段 ->
 * 7. XSS 清洗与摘要/关键词提取 -> 8. 持久化入库与审计事件发布。
 */
public abstract class AbstractNewsCrawlerTemplate {

    protected final CrawlerProperties properties;
    protected final UrlSecurityValidator urlValidator;
    protected final HtmlSanitizer htmlSanitizer;
    protected final NewsParserFactory parserFactory;
    protected final NewsArticleRepository articleRepository;
    protected final CrawlSourceRepository sourceRepository;
    protected final CrawlTaskLogRepository taskLogRepository;
    protected final ApplicationEventPublisher eventPublisher;

    protected AbstractNewsCrawlerTemplate(
            CrawlerProperties properties,
            UrlSecurityValidator urlValidator,
            HtmlSanitizer htmlSanitizer,
            NewsParserFactory parserFactory,
            NewsArticleRepository articleRepository,
            CrawlSourceRepository sourceRepository,
            CrawlTaskLogRepository taskLogRepository,
            ApplicationEventPublisher eventPublisher) {
        this.properties = properties;
        this.urlValidator = urlValidator;
        this.htmlSanitizer = htmlSanitizer;
        this.parserFactory = parserFactory;
        this.articleRepository = articleRepository;
        this.sourceRepository = sourceRepository;
        this.taskLogRepository = taskLogRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 模板方法：执行单个数据源的完整抓取流程，不可被子类破坏骨架顺序。
     */
    public final CrawlTaskLog executeCrawlSource(CrawlSource source, String triggerType) {
        LocalDateTime startedAt = LocalDateTime.now();
        CrawlTaskLog taskLog = new CrawlTaskLog();
        taskLog.setSourceCode(source.getSourceCode());
        taskLog.setTriggerType(triggerType);
        taskLog.setStartedAt(startedAt);

        int totalFound = 0;
        int newlySaved = 0;
        int skippedDuplicate = 0;
        int failedCount = 0;

        try {
            urlValidator.validateOrThrow(source.getListUrl());
            NewsParserStrategy strategy = parserFactory.getStrategy(source.getParserType());
            Document listDoc = fetchDocument(source.getListUrl());
            List<String> links = strategy.extractArticleLinks(listDoc, source.getListUrl());
            int limit = properties.getCrawler().getMaxArticlesPerSource();
            if (links.size() > limit) {
                links = links.subList(0, limit);
            }
            totalFound = links.size();

            for (String articleUrl : links) {
                try {
                    urlValidator.validateOrThrow(articleUrl);
                    String urlHash = KeywordExtractor.sha256(articleUrl);
                    if (articleRepository.existsByUrlHash(urlHash)) {
                        skippedDuplicate++;
                        continue;
                    }

                    // 礼貌抓取延时，避免对校园网服务器造成瞬时压力
                    politeDelay();
                    Document detailDoc = fetchDocument(articleUrl);
                    NewsArticle article = strategy.parseArticleDetail(detailDoc, articleUrl, source);
                    if (article == null) {
                        failedCount++;
                        continue;
                    }

                    enrichAndSanitize(article, urlHash);
                    articleRepository.save(article);
                    newlySaved++;
                } catch (Exception ex) {
                    failedCount++;
                }
            }

            source.setLastCrawlTime(LocalDateTime.now());
            source.setTotalCrawled((source.getTotalCrawled() == null ? 0 : source.getTotalCrawled()) + newlySaved);
            sourceRepository.save(source);

            taskLog.setStatus(failedCount == 0 ? "SUCCESS" : (newlySaved > 0 ? "PARTIAL" : "FAILED"));
        } catch (Exception e) {
            taskLog.setStatus("FAILED");
            taskLog.setErrorMessage(truncate(e.getMessage(), 480));
        }

        LocalDateTime finishedAt = LocalDateTime.now();
        taskLog.setTotalFound(totalFound);
        taskLog.setNewlySaved(newlySaved);
        taskLog.setSkippedDuplicate(skippedDuplicate);
        taskLog.setFailedCount(failedCount);
        taskLog.setFinishedAt(finishedAt);
        taskLog.setDurationMs(Duration.between(startedAt, finishedAt).toMillis());

        CrawlTaskLog savedLog = taskLogRepository.save(taskLog);
        eventPublisher.publishEvent(new CrawlCompletedEvent(this, savedLog));
        return savedLog;
    }

    protected Document fetchDocument(String url) throws Exception {
        return Jsoup.connect(url)
                .userAgent(properties.getCrawler().getUserAgent())
                .timeout(properties.getCrawler().getTimeoutMs())
                .followRedirects(true)
                .get();
    }

    protected void enrichAndSanitize(NewsArticle article, String urlHash) {
        article.setUrlHash(urlHash);
        article.setContentHtml(htmlSanitizer.sanitize(article.getContentHtml(), article.getSourceUrl()));
        article.setSummary(KeywordExtractor.buildSummary(article.getContentText(), 120));
        article.setKeywords(KeywordExtractor.extractTopKeywords(article.getTitle(), article.getContentText(), 5));
    }

    protected void politeDelay() {
        long delay = properties.getCrawler().getRequestDelayMs();
        if (delay > 0) {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
