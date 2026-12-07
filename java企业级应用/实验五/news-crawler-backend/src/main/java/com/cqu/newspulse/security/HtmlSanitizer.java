package com.cqu.newspulse.security;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

/**
 * HTML 安全清洗与资源地址标准化工具。
 * 使用 Jsoup Safelist 移除 script、iframe、on* 事件及 javascript: 伪协议，防止存储型 XSS。
 */
@Component
public class HtmlSanitizer {

    private static final Safelist NEWS_SAFELIST = Safelist.relaxed()
            .addTags("section", "article", "figure", "figcaption")
            .addAttributes("img", "src", "alt", "title", "width", "height")
            .addAttributes("a", "href", "title", "target")
            .addAttributes("p", "style")
            .addProtocols("img", "src", "http", "https")
            .addProtocols("a", "href", "http", "https");

    /**
     * 先将正文中的相对链接/图片路径补全为绝对 URL，再执行 XSS 白名单清洗。
     */
    public String sanitize(String rawHtml, String baseUri) {
        if (rawHtml == null || rawHtml.isBlank()) {
            return "";
        }
        Document doc = Jsoup.parseBodyFragment(rawHtml, baseUri);
        for (Element img : doc.select("img[src]")) {
            String abs = img.absUrl("src");
            if (!abs.isBlank()) {
                img.attr("src", abs);
            }
        }
        for (Element a : doc.select("a[href]")) {
            String abs = a.absUrl("href");
            if (!abs.isBlank()) {
                a.attr("href", abs);
                a.attr("target", "_blank");
            }
        }
        return Jsoup.clean(doc.body().html(), baseUri, NEWS_SAFELIST);
    }
}
