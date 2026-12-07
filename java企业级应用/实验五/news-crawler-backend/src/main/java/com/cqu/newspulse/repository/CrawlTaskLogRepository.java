package com.cqu.newspulse.repository;

import com.cqu.newspulse.entity.CrawlTaskLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 爬虫任务日志访问层。
 */
public interface CrawlTaskLogRepository extends JpaRepository<CrawlTaskLog, Long> {

    List<CrawlTaskLog> findTop30ByOrderByStartedAtDesc();
}
