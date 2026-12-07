package com.cqu.newspulse.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 校园新闻文章实体类，对应数据库表 news_article。
 * 通过 urlHash (SHA-256) 唯一约束实现增量爬取时的快速去重。
 */
@Entity
@Table(name = "news_article", indexes = {
        @Index(name = "idx_article_category", columnList = "category"),
        @Index(name = "idx_article_pub_date", columnList = "publishDate"),
        @Index(name = "idx_article_crawled_at", columnList = "crawledAt")
})
public class NewsArticle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 原文 URL 的 SHA-256 摘要，用于唯一性校验与幂等去重 */
    @Column(nullable = false, unique = true, length = 64)
    private String urlHash;

    /** 新闻原始链接 */
    @Column(nullable = false, length = 512)
    private String sourceUrl;

    /** 所属数据源编码（如 focus, campus, publish） */
    @Column(nullable = false, length = 32)
    private String sourceCode;

    /** 新闻栏目分类名称 */
    @Column(nullable = false, length = 64)
    private String category;

    /** 新闻标题 */
    @Column(nullable = false, length = 256)
    private String title;

    /** 供稿单位 / 来源部门 */
    @Column(length = 128)
    private String sourceDept;

    /** 作者 / 记者 */
    @Column(length = 64)
    private String author;

    /** 发布日期 */
    private LocalDate publishDate;

    /** 自动提取的 120 字新闻摘要 */
    @Column(length = 512)
    private String summary;

    /** 经 Jsoup Safelist 清洗后的安全正文 HTML */
    @Lob
    @Column(columnDefinition = "CLOB")
    private String contentHtml;

    /** 纯文本正文，用于关键词提取与全文检索 */
    @Lob
    @Column(columnDefinition = "CLOB")
    private String contentText;

    /** 封面首图绝对 URL */
    @Column(length = 512)
    private String coverImageUrl;

    /** 自动提取的高频关键词（逗号分隔） */
    @Column(length = 256)
    private String keywords;

    /** 站内浏览量 */
    @Column(nullable = false)
    private Integer viewCount = 0;

    /** 点赞数 */
    @Column(nullable = false)
    private Integer likedCount = 0;

    /** 是否收藏置顶 */
    @Column(nullable = false)
    private Boolean starred = false;

    /** 爬取入库时间 */
    @Column(nullable = false)
    private LocalDateTime crawledAt;

    @PrePersist
    protected void onCreate() {
        if (crawledAt == null) {
            crawledAt = LocalDateTime.now();
        }
        if (viewCount == null) {
            viewCount = 0;
        }
        if (likedCount == null) {
            likedCount = 0;
        }
        if (starred == null) {
            starred = false;
        }
    }

    // --- Getters and Setters ---

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getUrlHash() { return urlHash; }
    public void setUrlHash(String urlHash) { this.urlHash = urlHash; }

    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }

    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getSourceDept() { return sourceDept; }
    public void setSourceDept(String sourceDept) { this.sourceDept = sourceDept; }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }

    public LocalDate getPublishDate() { return publishDate; }
    public void setPublishDate(LocalDate publishDate) { this.publishDate = publishDate; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    public String getContentHtml() { return contentHtml; }
    public void setContentHtml(String contentHtml) { this.contentHtml = contentHtml; }

    public String getContentText() { return contentText; }
    public void setContentText(String contentText) { this.contentText = contentText; }

    public String getCoverImageUrl() { return coverImageUrl; }
    public void setCoverImageUrl(String coverImageUrl) { this.coverImageUrl = coverImageUrl; }

    public String getKeywords() { return keywords; }
    public void setKeywords(String keywords) { this.keywords = keywords; }

    public Integer getViewCount() { return viewCount; }
    public void setViewCount(Integer viewCount) { this.viewCount = viewCount; }

    public Integer getLikedCount() { return likedCount; }
    public void setLikedCount(Integer likedCount) { this.likedCount = likedCount; }

    public Boolean getStarred() { return starred; }
    public void setStarred(Boolean starred) { this.starred = starred; }

    public LocalDateTime getCrawledAt() { return crawledAt; }
    public void setCrawledAt(LocalDateTime crawledAt) { this.crawledAt = crawledAt; }
}
