package com.cqu.newspulse.crawler.event;

import com.cqu.newspulse.entity.CrawlTaskLog;
import org.springframework.context.ApplicationEvent;

/**
 * 爬虫任务完成事件（观察者模式 Observer Pattern）。
 */
public class CrawlCompletedEvent extends ApplicationEvent {

    private final CrawlTaskLog taskLog;

    public CrawlCompletedEvent(Object source, CrawlTaskLog taskLog) {
        super(source);
        this.taskLog = taskLog;
    }

    public CrawlTaskLog getTaskLog() {
        return taskLog;
    }
}
