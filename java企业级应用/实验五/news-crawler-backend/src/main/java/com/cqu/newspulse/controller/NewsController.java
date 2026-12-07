package com.cqu.newspulse.controller;

import com.cqu.newspulse.dto.ApiResponse;
import com.cqu.newspulse.dto.DashboardStatsDto;
import com.cqu.newspulse.entity.NewsArticle;
import com.cqu.newspulse.service.NewsService;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/**
 * 新闻门户公开与交互 REST 控制器。
 */
@RestController
@RequestMapping("/api/news")
public class NewsController {

    private final NewsService newsService;

    public NewsController(NewsService newsService) {
        this.newsService = newsService;
    }

    @GetMapping
    public ApiResponse<Page<NewsArticle>> listNews(
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "false") boolean starredOnly,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "latest") String sortBy,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return ApiResponse.ok(newsService.search(category, starredOnly, keyword, startDate, endDate, sortBy, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<NewsArticle> getDetail(@PathVariable Long id) {
        return ApiResponse.ok(newsService.getDetailAndIncrementView(id));
    }

    @PostMapping("/{id}/like")
    public ApiResponse<NewsArticle> like(@PathVariable Long id) {
        return ApiResponse.ok("点赞成功", newsService.likeArticle(id));
    }

    @PostMapping("/{id}/star")
    public ApiResponse<NewsArticle> toggleStar(@PathVariable Long id) {
        return ApiResponse.ok("收藏状态已更新", newsService.toggleStar(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        newsService.deleteArticle(id);
        return ApiResponse.ok("删除成功", null);
    }

    @GetMapping("/hot")
    public ApiResponse<List<NewsArticle>> hotRanking() {
        return ApiResponse.ok(newsService.getHotRanking());
    }

    @GetMapping("/stats")
    public ApiResponse<DashboardStatsDto> stats() {
        return ApiResponse.ok(newsService.getDashboardStats());
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword) {
        String csv = newsService.exportCsv(category, keyword);
        byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=cqu-news-export.csv")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(bytes);
    }
}
