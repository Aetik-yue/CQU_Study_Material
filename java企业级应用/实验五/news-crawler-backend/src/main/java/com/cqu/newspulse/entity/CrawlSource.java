package com.cqu.newspulse.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 爬虫数据源配置实体类，对应数据库表 crawl_source。
 * 支持动态启停数据源与策略路由（parserType）。
 */
@Entity
@Table(name = "crawl_source")
public class CrawlSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 数据源唯一编码（如 focus, campus） */
    @Column(nullable = false, unique = true, length = 32)
    private String sourceCode;

    /** 数据源显示名称 */
    @Column(nullable = false, length = 64)
    private String sourceName;

    /** 映射的新闻栏目分类 */
    @Column(nullable = false, length = 64)
    private String categoryName;

    /** 列表页抓取入口 URL */
    @Column(nullable = false, length = 512)
    private String listUrl;

    /** 解析器策略标识（如 CQU_NEWS_V2, CQU_MAIN_SITE） */
    @Column(nullable = false, length = 32)
    private String parserType;

    /** 是否启用定时及全量抓取 */
    @Column(nullable = false)
    private Boolean enabled = true;

    /** 最近一次成功抓取时间 */
    private LocalDateTime lastCrawlTime;

    /** 累计抓取入库条数 */
    @Column(nullable = false)
    private Integer totalCrawled = 0;

    // --- Getters and Setters ---

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }

    public String getSourceName() { return sourceName; }
    public void setSourceName(String sourceName) { this.sourceName = sourceName; }

    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

    public String getListUrl() { return listUrl; }
    public void setListUrl(String listUrl) { this.listUrl = listUrl; }

    public String getParserType() { return parserType; }
    public void setParserType(String parserType) { this.parserType = parserType; }

    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }

    public LocalDateTime getLastCrawlTime() { return lastCrawlTime; }
    public void setLastCrawlTime(LocalDateTime lastCrawlTime) { this.lastCrawlTime = lastCrawlTime; }

    public Integer getTotalCrawled() { return totalCrawled; }
    public void setTotalCrawled(Integer totalCrawled) { this.totalCrawled = totalCrawled; }
}
