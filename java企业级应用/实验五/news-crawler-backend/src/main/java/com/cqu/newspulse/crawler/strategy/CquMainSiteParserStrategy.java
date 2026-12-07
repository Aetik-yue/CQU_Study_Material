package com.cqu.newspulse.crawler.strategy;

import com.cqu.newspulse.entity.CrawlSource;
import com.cqu.newspulse.entity.NewsArticle;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 重庆大学主站（www.cqu.edu.cn/info/）解析策略实现。
 * 演示策略模式对多站点的可扩展性。
 */
@Component
public class CquMainSiteParserStrategy implements NewsParserStrategy {

    private static final Pattern DATE_PATTERN = Pattern.compile("(\\d{4}[-/]\\d{2}[-/]\\d{2})");

    @Override
    public String getParserType() {
        return "CQU_MAIN_SITE";
    }

    @Override
    public List<String> extractArticleLinks(Document listDoc, String listUrl) {
        Set<String> links = new LinkedHashSet<>();
        Elements anchors = listDoc.select("a[href]");
        for (Element a : anchors) {
            String absUrl = a.absUrl("href").trim();
            if (absUrl.contains("/info/") && absUrl.endsWith(".htm")) {
                links.add(absUrl);
            }
        }
        return new ArrayList<>(links);
    }

    @Override
    public NewsArticle parseArticleDetail(Document detailDoc, String articleUrl, CrawlSource source) {
        NewsArticle article = new NewsArticle();
        article.setSourceUrl(articleUrl);
        article.setSourceCode(source.getSourceCode());
        article.setCategory(source.getCategoryName());

        Element titleEl = detailDoc.selectFirst("h1, h2.title, .article-title");
        String title = titleEl != null ? titleEl.text().trim() : detailDoc.title().trim();
        if (title.isBlank()) {
            return null;
        }
        article.setTitle(title);

        Matcher m = DATE_PATTERN.matcher(detailDoc.text());
        if (m.find()) {
            String normalized = m.group(1).replace('/', '-');
            article.setPublishDate(LocalDate.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE));
        } else {
            article.setPublishDate(LocalDate.now());
        }

        article.setSourceDept("重庆大学主站");
        article.setAuthor("学校办公室");

        Element contentEl = detailDoc.selectFirst(".v_news_content, .wp_articlecontent, article");
        if (contentEl != null) {
            article.setContentHtml(contentEl.html());
            article.setContentText(contentEl.text().replaceAll("\\s+", " ").trim());
            Element img = contentEl.selectFirst("img[src]");
            if (img != null && !img.absUrl("src").isBlank()) {
                article.setCoverImageUrl(img.absUrl("src"));
            }
        } else {
            article.setContentHtml("<p>" + title + "</p>");
            article.setContentText(title);
        }
        return article;
    }
}
