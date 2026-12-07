package com.cqu.newspulse.crawler.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 爬虫完成事件监听器，解耦任务执行与审计日志/统计通知。
 */
@Component
public class CrawlStatisticsListener {

    private static final Logger log = LoggerFactory.getLogger(CrawlStatisticsListener.class);

    @EventListener
    public void onCrawlCompleted(CrawlCompletedEvent event) {
        var task = event.getTaskLog();
        log.info("[爬虫审计] 数据源={} 触发={} 状态={} 发现={} 新增={} 去重跳过={} 失败={} 耗时={}ms",
                task.getSourceCode(), task.getTriggerType(), task.getStatus(),
                task.getTotalFound(), task.getNewlySaved(), task.getSkippedDuplicate(),
                task.getFailedCount(), task.getDurationMs());
    }
}
