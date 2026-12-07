package com.cqu.newspulse.repository;

import com.cqu.newspulse.entity.NewsArticle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 新闻文章数据访问层，支持多条件动态分页检索与聚合统计。
 */
public interface NewsArticleRepository extends JpaRepository<NewsArticle, Long> {

    boolean existsByUrlHash(String urlHash);

    @Query("""
            SELECT n FROM NewsArticle n
            WHERE (:category IS NULL OR :category = '' OR n.category = :category)
              AND (:starredOnly = false OR n.starred = true)
              AND (:keyword IS NULL OR :keyword = '' OR
                   LOWER(n.title) LIKE LOWER(CONCAT('%', :keyword, '%')) OR
                   LOWER(n.summary) LIKE LOWER(CONCAT('%', :keyword, '%')) OR
                   LOWER(n.keywords) LIKE LOWER(CONCAT('%', :keyword, '%')) OR
                   LOWER(n.sourceDept) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:startDate IS NULL OR n.publishDate >= :startDate)
              AND (:endDate IS NULL OR n.publishDate <= :endDate)
            """)
    Page<NewsArticle> searchArticles(
            @Param("category") String category,
            @Param("starredOnly") boolean starredOnly,
            @Param("keyword") String keyword,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable
    );

    @Query("SELECT n.category, COUNT(n) FROM NewsArticle n GROUP BY n.category ORDER BY COUNT(n) DESC")
    List<Object[]> countByCategory();

    @Query("SELECT n.publishDate, COUNT(n) FROM NewsArticle n WHERE n.publishDate IS NOT NULL GROUP BY n.publishDate ORDER BY n.publishDate DESC")
    List<Object[]> countByPublishDate(Pageable pageable);

    @Query("SELECT COALESCE(SUM(n.viewCount), 0), COALESCE(SUM(n.likedCount), 0), COUNT(CASE WHEN n.starred = true THEN 1 END) FROM NewsArticle n")
    List<Object[]> aggregateEngagement();

    List<NewsArticle> findTop10ByOrderByViewCountDescPublishDateDesc();
}
