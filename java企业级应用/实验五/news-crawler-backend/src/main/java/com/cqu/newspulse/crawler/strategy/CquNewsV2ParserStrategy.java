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
 * 重庆大学新闻网（news.cqu.edu.cn）解析策略实现。
 * 适配 /newsv2/*.html 与 /archives/{channel}/index.html 栏目页及 /archives/{channel}/content/ 详情页结构。
 */
@Component
public class CquNewsV2ParserStrategy implements NewsParserStrategy {

    private static final Pattern DATE_PATTERN = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})");
    private static final Pattern URL_DATE_PATTERN = Pattern.compile("/content/(\\d{4})/(\\d{2})/(\\d{2})/");

    @Override
    public String getParserType() {
        return "CQU_NEWS_V2";
    }

    @Override
    public List<String> extractArticleLinks(Document listDoc, String listUrl) {
        Set<String> links = new LinkedHashSet<>();
        Elements anchors = listDoc.select("a[href]");
        for (Element a : anchors) {
            String absUrl = a.absUrl("href").trim();
            if (absUrl.contains("/content/") && absUrl.endsWith(".html")) {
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

        // 1. 解析标题
        Element titleEl = detailDoc.selectFirst("h1.dtitle, h1");
        String title = titleEl != null ? titleEl.text().trim() : detailDoc.title().trim();
        if (title.isBlank()) {
            return null;
        }
        article.setTitle(title);

        // 2. 解析发布日期（优先读取 container.detail[data-inputtime]，其次 .dinfob，最后从 URL 正则回退）
        LocalDate pubDate = null;
        Element detailContainer = detailDoc.selectFirst("div.container.detail[data-inputtime]");
        if (detailContainer != null) {
            pubDate = parseDate(detailContainer.attr("data-inputtime"));
        }
        if (pubDate == null) {
            Element dinfoB = detailDoc.selectFirst(".dinfob");
            if (dinfoB != null) {
                pubDate = parseDate(dinfoB.text());
            }
        }
        if (pubDate == null) {
            Matcher m = URL_DATE_PATTERN.matcher(articleUrl);
            if (m.find()) {
                pubDate = LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            }
        }
        article.setPublishDate(pubDate != null ? pubDate : LocalDate.now());

        // 3. 解析供稿单位与作者
        Elements infoLinks = detailDoc.select(".dinfoa a");
        if (!infoLinks.isEmpty()) {
            article.setSourceDept(infoLinks.get(0).text().trim());
            if (infoLinks.size() > 1) {
                article.setAuthor(infoLinks.get(1).text().trim());
            }
        }
        if (article.getSourceDept() == null || article.getSourceDept().isBlank()) {
            article.setSourceDept("重庆大学新闻网");
        }
        if (article.getAuthor() == null || article.getAuthor().isBlank()) {
            article.setAuthor("重大新闻编辑部");
        }

        // 4. 解析正文容器
        Element contentEl = detailDoc.selectFirst("div.acontent");
        if (contentEl == null) {
            contentEl = detailDoc.selectFirst("div.content");
        }
        if (contentEl != null) {
            article.setContentHtml(contentEl.html());
            article.setContentText(contentEl.text().replaceAll("\\s+", " ").trim());
            Element firstImg = contentEl.selectFirst("img[src]");
            if (firstImg != null) {
                String cover = firstImg.absUrl("src");
                if (!cover.isBlank()) {
                    article.setCoverImageUrl(cover);
                }
            }
        } else {
            article.setContentHtml("<p>" + title + "</p>");
            article.setContentText(title);
        }

        return article;
    }

    private LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher m = DATE_PATTERN.matcher(text);
        if (m.find()) {
            return LocalDate.parse(m.group(1), DateTimeFormatter.ISO_LOCAL_DATE);
        }
        return null;
    }
}
