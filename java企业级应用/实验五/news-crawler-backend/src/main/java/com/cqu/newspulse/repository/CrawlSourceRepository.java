package com.cqu.newspulse.repository;

import com.cqu.newspulse.entity.CrawlSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 爬虫数据源配置访问层。
 */
public interface CrawlSourceRepository extends JpaRepository<CrawlSource, Long> {

    Optional<CrawlSource> findBySourceCode(String sourceCode);

    List<CrawlSource> findByEnabledTrue();
}
