package com.cqu.newspulse.config;

import com.cqu.newspulse.crawler.CquNewsCrawlerService;
import com.cqu.newspulse.entity.CrawlSource;
import com.cqu.newspulse.repository.CrawlSourceRepository;
import com.cqu.newspulse.repository.NewsArticleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 系统启动初始化器：
 * 1. 若数据源表为空，自动预置 5 个重庆大学新闻网真实栏目；
 * 2. 若新闻表为空，异步触发一次冷启动抓取，确保首次打开网站即可浏览真实校园新闻。
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final CrawlSourceRepository sourceRepository;
    private final NewsArticleRepository articleRepository;
    private final CquNewsCrawlerService crawlerService;

    public DataInitializer(
            CrawlSourceRepository sourceRepository,
            NewsArticleRepository articleRepository,
            CquNewsCrawlerService crawlerService) {
        this.sourceRepository = sourceRepository;
        this.articleRepository = articleRepository;
        this.crawlerService = crawlerService;
    }

    @Override
    public void run(String... args) {
        if (sourceRepository.count() == 0) {
            List<CrawlSource> defaults = List.of(
                    buildSource("focus", "重大要闻", "重大要闻", "https://news.cqu.edu.cn/newsv2/focus.html", "CQU_NEWS_V2"),
                    buildSource("campus", "校园新闻", "校园新闻", "https://news.cqu.edu.cn/newsv2/campus.html", "CQU_NEWS_V2"),
                    buildSource("publish", "媒体重大", "媒体重大", "https://news.cqu.edu.cn/newsv2/publish.html", "CQU_NEWS_V2"),
                    buildSource("trnews", "科研教学", "科研教学", "https://news.cqu.edu.cn/archives/trnews/index.html", "CQU_NEWS_V2"),
                    buildSource("xynews", "院部动态", "院部动态", "https://news.cqu.edu.cn/archives/xynews/index.html", "CQU_NEWS_V2")
            );
            sourceRepository.saveAll(defaults);
            log.info("已初始化 {} 个重庆大学新闻网数据源", defaults.size());
        }

        if (articleRepository.count() == 0) {
            CompletableFuture.runAsync(() -> {
                try {
                    log.info("检测到本地新闻库为空，启动冷启动全量爬取...");
                    crawlerService.crawlAllEnabledSources("STARTUP");
                } catch (Exception e) {
                    log.warn("冷启动爬取异常: {}", e.getMessage());
                }
            });
        }
    }

    private CrawlSource buildSource(String code, String name, String category, String url, String parserType) {
        CrawlSource s = new CrawlSource();
        s.setSourceCode(code);
        s.setSourceName(name);
        s.setCategoryName(category);
        s.setListUrl(url);
        s.setParserType(parserType);
        s.setEnabled(true);
        return s;
    }
}
