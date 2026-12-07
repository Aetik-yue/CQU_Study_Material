package com.cqu.newspulse.crawler;

import com.cqu.newspulse.config.CrawlerProperties;
import com.cqu.newspulse.crawler.strategy.NewsParserFactory;
import com.cqu.newspulse.entity.CrawlSource;
import com.cqu.newspulse.entity.CrawlTaskLog;
import com.cqu.newspulse.repository.CrawlSourceRepository;
import com.cqu.newspulse.repository.CrawlTaskLogRepository;
import com.cqu.newspulse.repository.NewsArticleRepository;
import com.cqu.newspulse.security.HtmlSanitizer;
import com.cqu.newspulse.security.UrlSecurityValidator;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 重庆大学校园新闻爬虫服务实现。
 * 提供手动全量抓取、单源抓取及基于 @Scheduled 的定时增量抓取，并内置并发互斥锁防止重复调度。
 */
@Service
public class CquNewsCrawlerService extends AbstractNewsCrawlerTemplate {

    private final AtomicBoolean running = new AtomicBoolean(false);

    public CquNewsCrawlerService(
            CrawlerProperties properties,
            UrlSecurityValidator urlValidator,
            HtmlSanitizer htmlSanitizer,
            NewsParserFactory parserFactory,
            NewsArticleRepository articleRepository,
            CrawlSourceRepository sourceRepository,
            CrawlTaskLogRepository taskLogRepository,
            ApplicationEventPublisher eventPublisher) {
        super(properties, urlValidator, htmlSanitizer, parserFactory,
                articleRepository, sourceRepository, taskLogRepository, eventPublisher);
    }

    public boolean isRunning() {
        return running.get();
    }

    /**
     * 对所有已启用的数据源执行一次抓取。
     */
    public List<CrawlTaskLog> crawlAllEnabledSources(String triggerType) {
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("已有爬虫任务正在执行中，请稍候再试");
        }
        try {
            List<CrawlSource> sources = sourceRepository.findByEnabledTrue();
            List<CrawlTaskLog> logs = new ArrayList<>();
            for (CrawlSource source : sources) {
                logs.add(executeCrawlSource(source, triggerType));
            }
            return logs;
        } finally {
            running.set(false);
        }
    }

    /**
     * 对指定编码的数据源执行抓取。
     */
    public CrawlTaskLog crawlSingleSource(String sourceCode, String triggerType) {
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("已有爬虫任务正在执行中，请稍候再试");
        }
        try {
            CrawlSource source = sourceRepository.findBySourceCode(sourceCode)
                    .orElseThrow(() -> new IllegalArgumentException("未找到数据源: " + sourceCode));
            return executeCrawlSource(source, triggerType);
        } finally {
            running.set(false);
        }
    }

    /**
     * 定时增量抓取任务（默认每 30 分钟触发一次）。
     */
    @Scheduled(cron = "${app.crawler.schedule-cron:0 */30 * * * ?}")
    public void scheduledIncrementalCrawl() {
        if (!properties.getCrawler().isScheduleEnabled()) {
            return;
        }
        if (running.get()) {
            return;
        }
        crawlAllEnabledSources("SCHEDULED");
    }
}
