package com.cqu.newspulse.security;

import com.cqu.newspulse.config.CrawlerProperties;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;

/**
 * URL 安全校验器，用于防范 SSRF（服务端请求伪造）攻击。
 * 1. 仅允许 http / https 协议；
 * 2. 仅允许白名单内的校园新闻域名（news.cqu.edu.cn / www.cqu.edu.cn）；
 * 3. 解析目标主机 IP，拦截内网、回环及链路本地地址。
 */
@Component
public class UrlSecurityValidator {

    private final CrawlerProperties properties;

    public UrlSecurityValidator(CrawlerProperties properties) {
        this.properties = properties;
    }

    public void validateOrThrow(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("目标 URL 不能为空");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (Exception e) {
            throw new IllegalArgumentException("非法的 URL 格式: " + rawUrl);
        }

        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new SecurityException("仅允许 HTTP/HTTPS 协议: " + scheme);
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new SecurityException("URL 缺少合法主机名");
        }

        String lowerHost = host.toLowerCase();
        boolean hostAllowed = properties.getCrawler().getAllowedHosts().stream()
                .anyMatch(allowed -> lowerHost.equalsIgnoreCase(allowed) || lowerHost.endsWith("." + allowed.toLowerCase()));
        if (!hostAllowed) {
            throw new SecurityException("目标域名不在白名单内，已拦截潜在 SSRF 请求: " + host);
        }

        try {
            InetAddress address = InetAddress.getByName(host);
            if (address.isLoopbackAddress() || address.isSiteLocalAddress()
                    || address.isLinkLocalAddress() || address.isAnyLocalAddress()) {
                throw new SecurityException("禁止访问内网或回环地址: " + address.getHostAddress());
            }
        } catch (SecurityException se) {
            throw se;
        } catch (Exception ignored) {
            // 若离线环境 DNS 不可达，交由后续抓取阶段统一处理超时异常
        }
    }
}
