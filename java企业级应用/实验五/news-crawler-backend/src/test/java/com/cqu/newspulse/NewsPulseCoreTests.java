package com.cqu.newspulse;

import com.cqu.newspulse.config.CrawlerProperties;
import com.cqu.newspulse.crawler.strategy.CquNewsV2ParserStrategy;
import com.cqu.newspulse.crawler.util.KeywordExtractor;
import com.cqu.newspulse.entity.CrawlSource;
import com.cqu.newspulse.entity.NewsArticle;
import com.cqu.newspulse.security.HtmlSanitizer;
import com.cqu.newspulse.security.UrlSecurityValidator;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 核心模块单元测试：覆盖 SSRF 校验、XSS 清洗、关键词提取与 Jsoup 解析策略。
 */
class NewsPulseCoreTests {

    @Test
    void ssrfValidatorShouldAllowCampusHostAndBlockExternalOrLoopback() {
        CrawlerProperties props = new CrawlerProperties();
        UrlSecurityValidator validator = new UrlSecurityValidator(props);

        assertDoesNotThrow(() -> validator.validateOrThrow("https://news.cqu.edu.cn/newsv2/focus.html"));
        assertThrows(SecurityException.class, () -> validator.validateOrThrow("http://127.0.0.1:8080/admin"));
        assertThrows(SecurityException.class, () -> validator.validateOrThrow("https://evil.example.com/news"));
        assertThrows(SecurityException.class, () -> validator.validateOrThrow("file:///etc/passwd"));
    }

    @Test
    void htmlSanitizerShouldStripXssAndResolveRelativeImages() {
        HtmlSanitizer sanitizer = new HtmlSanitizer();
        String dirty = "<p>正文内容</p><img src='/uploadfile/2026/demo.jpg' onerror='alert(1)'><script>alert(2)</script>";
        String clean = sanitizer.sanitize(dirty, "https://news.cqu.edu.cn/archives/news2/content/2026/11/17/demo.html");

        assertFalse(clean.contains("<script>"));
        assertFalse(clean.contains("onerror"));
        assertTrue(clean.contains("https://news.cqu.edu.cn/uploadfile/2026/demo.jpg"));
    }

    @Test
    void parserStrategyShouldExtractTitleDateDeptAndContent() {
        String html = """
                <html><body>
                <div class="container detail" data-inputtime="2026-11-17">
                  <h1 class="dtitle">重庆大学举办人工智能赋能科研论坛</h1>
                  <div class="dinfo">
                    <div class="dinfoa"><p><a href="#">科学技术发展研究院</a> <a href="#">张三</a></p></div>
                    <div class="dinfob"><span>日期 : </span><span>2026-11-17</span></div>
                  </div>
                  <div class="acontent">
                    <p>人工智能技术正在深刻改变科学研究范式，论坛围绕大模型与科学计算展开研讨。</p>
                    <img src="/uploadfile/2026/11/pic.jpg"/>
                  </div>
                </div>
                </body></html>
                """;
        Document doc = Jsoup.parse(html, "https://news.cqu.edu.cn/archives/news2/content/2026/11/17/test.html");
        CrawlSource src = new CrawlSource();
        src.setSourceCode("focus");
        src.setCategoryName("重大要闻");

        CquNewsV2ParserStrategy strategy = new CquNewsV2ParserStrategy();
        NewsArticle article = strategy.parseArticleDetail(doc, doc.baseUri(), src);

        assertNotNull(article);
        assertEquals("重庆大学举办人工智能赋能科研论坛", article.getTitle());
        assertEquals(LocalDate.of(2026, 11, 17), article.getPublishDate());
        assertEquals("科学技术发展研究院", article.getSourceDept());
        assertEquals("张三", article.getAuthor());
        assertTrue(article.getCoverImageUrl().startsWith("https://news.cqu.edu.cn/"));
    }

    @Test
    void keywordExtractorShouldGenerateHashAndKeywords() {
        String h1 = KeywordExtractor.sha256("https://news.cqu.edu.cn/a.html");
        String h2 = KeywordExtractor.sha256("https://news.cqu.edu.cn/a.html");
        assertEquals(64, h1.length());
        assertEquals(h1, h2);

        String kws = KeywordExtractor.extractTopKeywords("人工智能赋能科学计算", "大模型与科学计算深度融合，人工智能助力创新。", 3);
        assertFalse(kws.isBlank());
    }
}
