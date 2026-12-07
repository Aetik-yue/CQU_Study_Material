package com.cqu.newspulse.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 爬虫任务执行日志实体类，对应数据库表 crawl_task_log。
 * 记录每次手动或定时抓取的命中数、去重跳过数、耗时与异常信息。
 */
@Entity
@Table(name = "crawl_task_log", indexes = {
        @Index(name = "idx_task_started_at", columnList = "startedAt")
})
public class CrawlTaskLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 目标数据源编码（ALL 表示全量任务） */
    @Column(nullable = false, length = 32)
    private String sourceCode;

    /** 触发方式：MANUAL / SCHEDULED / STARTUP */
    @Column(nullable = false, length = 20)
    private String triggerType;

    /** 执行状态：SUCCESS / PARTIAL / FAILED */
    @Column(nullable = false, length = 20)
    private String status;

    /** 列表页发现的候选链接总数 */
    @Column(nullable = false)
    private Integer totalFound = 0;

    /** 本次新入库新闻数量 */
    @Column(nullable = false)
    private Integer newlySaved = 0;

    /** 因 URL 哈希已存在而跳过的数量 */
    @Column(nullable = false)
    private Integer skippedDuplicate = 0;

    /** 抓取或解析失败的条数 */
    @Column(nullable = false)
    private Integer failedCount = 0;

    /** 任务总耗时（毫秒） */
    @Column(nullable = false)
    private Long durationMs = 0L;

    /** 错误摘要信息 */
    @Column(length = 512)
    private String errorMessage;

    @Column(nullable = false)
    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    // --- Getters and Setters ---

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }

    public String getTriggerType() { return triggerType; }
    public void setTriggerType(String triggerType) { this.triggerType = triggerType; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Integer getTotalFound() { return totalFound; }
    public void setTotalFound(Integer totalFound) { this.totalFound = totalFound; }

    public Integer getNewlySaved() { return newlySaved; }
    public void setNewlySaved(Integer newlySaved) { this.newlySaved = newlySaved; }

    public Integer getSkippedDuplicate() { return skippedDuplicate; }
    public void setSkippedDuplicate(Integer skippedDuplicate) { this.skippedDuplicate = skippedDuplicate; }

    public Integer getFailedCount() { return failedCount; }
    public void setFailedCount(Integer failedCount) { this.failedCount = failedCount; }

    public Long getDurationMs() { return durationMs; }
    public void setDurationMs(Long durationMs) { this.durationMs = durationMs; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }

    public LocalDateTime getFinishedAt() { return finishedAt; }
    public void setFinishedAt(LocalDateTime finishedAt) { this.finishedAt = finishedAt; }
}
