package com.cqu.newspulse.controller;

import com.cqu.newspulse.crawler.CquNewsCrawlerService;
import com.cqu.newspulse.dto.ApiResponse;
import com.cqu.newspulse.dto.CrawlSourceRequest;
import com.cqu.newspulse.entity.CrawlSource;
import com.cqu.newspulse.entity.CrawlTaskLog;
import com.cqu.newspulse.repository.CrawlSourceRepository;
import com.cqu.newspulse.repository.CrawlTaskLogRepository;
import com.cqu.newspulse.security.UrlSecurityValidator;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 爬虫调度与数据源管理 REST 控制器。
 * 写操作端点由 AdminTokenInterceptor 保护。
 */
@RestController
@RequestMapping("/api/crawler")
public class CrawlerController {

    private final CquNewsCrawlerService crawlerService;
    private final CrawlSourceRepository sourceRepository;
    private final CrawlTaskLogRepository taskLogRepository;
    private final UrlSecurityValidator urlValidator;

    public CrawlerController(
            CquNewsCrawlerService crawlerService,
            CrawlSourceRepository sourceRepository,
            CrawlTaskLogRepository taskLogRepository,
            UrlSecurityValidator urlValidator) {
        this.crawlerService = crawlerService;
        this.sourceRepository = sourceRepository;
        this.taskLogRepository = taskLogRepository;
        this.urlValidator = urlValidator;
    }

    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> status() {
        return ApiResponse.ok(Map.of("running", crawlerService.isRunning()));
    }

    @GetMapping("/sources")
    public ApiResponse<List<CrawlSource>> listSources() {
        return ApiResponse.ok(sourceRepository.findAll());
    }

    @PostMapping("/sources")
    public ApiResponse<CrawlSource> addSource(@Valid @RequestBody CrawlSourceRequest req) {
        urlValidator.validateOrThrow(req.listUrl());
        if (sourceRepository.findBySourceCode(req.sourceCode()).isPresent()) {
            throw new IllegalArgumentException("数据源编码已存在: " + req.sourceCode());
        }
        CrawlSource source = new CrawlSource();
        source.setSourceCode(req.sourceCode());
        source.setSourceName(req.sourceName());
        source.setCategoryName(req.categoryName());
        source.setListUrl(req.listUrl());
        source.setParserType(req.parserType());
        source.setEnabled(true);
        return ApiResponse.ok("数据源添加成功", sourceRepository.save(source));
    }

    @PatchMapping("/sources/{sourceCode}/toggle")
    public ApiResponse<CrawlSource> toggleSource(@PathVariable String sourceCode) {
        CrawlSource source = sourceRepository.findBySourceCode(sourceCode)
                .orElseThrow(() -> new IllegalArgumentException("未找到数据源: " + sourceCode));
        source.setEnabled(!Boolean.TRUE.equals(source.getEnabled()));
        return ApiResponse.ok("状态已切换", sourceRepository.save(source));
    }

    @PostMapping("/run")
    public ApiResponse<List<CrawlTaskLog>> runAll() {
        return ApiResponse.ok("全量抓取任务完成", crawlerService.crawlAllEnabledSources("MANUAL"));
    }

    @PostMapping("/run/{sourceCode}")
    public ApiResponse<CrawlTaskLog> runSingle(@PathVariable String sourceCode) {
        return ApiResponse.ok("单源抓取任务完成", crawlerService.crawlSingleSource(sourceCode, "MANUAL"));
    }

    @GetMapping("/logs")
    public ApiResponse<List<CrawlTaskLog>> listLogs() {
        return ApiResponse.ok(taskLogRepository.findTop30ByOrderByStartedAtDesc());
    }
}
