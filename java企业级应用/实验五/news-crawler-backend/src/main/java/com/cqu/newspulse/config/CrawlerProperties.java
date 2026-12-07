package com.cqu.newspulse.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 爬虫与安全配置属性绑定类，读取 application.yml 中 app.crawler 与 app.security 前缀配置。
 */
@Component
@ConfigurationProperties(prefix = "app")
public class CrawlerProperties {

    private Crawler crawler = new Crawler();
    private Security security = new Security();

    public Crawler getCrawler() { return crawler; }
    public void setCrawler(Crawler crawler) { this.crawler = crawler; }

    public Security getSecurity() { return security; }
    public void setSecurity(Security security) { this.security = security; }

    public static class Crawler {
        private String userAgent = "Mozilla/5.0";
        private int timeoutMs = 12000;
        private int maxArticlesPerSource = 15;
        private long requestDelayMs = 120;
        private List<String> allowedHosts = new ArrayList<>(List.of("news.cqu.edu.cn", "www.cqu.edu.cn"));
        private boolean scheduleEnabled = true;

        public String getUserAgent() { return userAgent; }
        public void setUserAgent(String userAgent) { this.userAgent = userAgent; }

        public int getTimeoutMs() { return timeoutMs; }
        public void setTimeoutMs(int timeoutMs) { this.timeoutMs = timeoutMs; }

        public int getMaxArticlesPerSource() { return maxArticlesPerSource; }
        public void setMaxArticlesPerSource(int maxArticlesPerSource) { this.maxArticlesPerSource = maxArticlesPerSource; }

        public long getRequestDelayMs() { return requestDelayMs; }
        public void setRequestDelayMs(long requestDelayMs) { this.requestDelayMs = requestDelayMs; }

        public List<String> getAllowedHosts() { return allowedHosts; }
        public void setAllowedHosts(List<String> allowedHosts) { this.allowedHosts = allowedHosts; }

        public boolean isScheduleEnabled() { return scheduleEnabled; }
        public void setScheduleEnabled(boolean scheduleEnabled) { this.scheduleEnabled = scheduleEnabled; }
    }

    public static class Security {
        private String adminToken = "CQU-NewsPulse-2026";

        public String getAdminToken() { return adminToken; }
        public void setAdminToken(String adminToken) { this.adminToken = adminToken; }
    }
}
