package com.cqu.gradeboot.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * JWT 配置属性（@ConfigurationProperties(prefix = "jwt")，M2.1）。
 *
 * <p>从 application.yml 的 {@code jwt.*} 段绑定三项配置：</p>
 * <ul>
 *   <li>{@code secret}：HS256 签名密钥原文，字节数（UTF-8）必须 &ge; 32，
 *       否则 jjwt {@code Keys.hmacShaKeyFor} 启动即抛 WeakKeyException（附录A 坑 3）；</li>
 *   <li>{@code access-ttl-minutes}：accessToken 有效期（分钟），默认 2h；</li>
 *   <li>{@code refresh-ttl-days}：refreshToken 有效期（天），默认 7d，
 *       RefreshTokenService 签发时据此计算 sys_login_token.expires_at。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
@Component
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /** HS256 签名密钥（UTF-8 字节数必须 >= 32，见附录A 坑 3） */
    private String secret;

    /** accessToken 有效期（分钟） */
    private int accessTtlMinutes = 120;

    /** refreshToken 有效期（天） */
    private int refreshTtlDays = 7;

    /**
     * 获取签名密钥原文。
     *
     * @return 密钥字符串
     */
    public String getSecret() {
        return secret;
    }

    /**
     * 设置签名密钥原文（由 Spring 配置绑定调用）。
     *
     * @param secret 密钥字符串
     */
    public void setSecret(String secret) {
        this.secret = secret;
    }

    /**
     * 获取 accessToken 有效期（分钟）。
     *
     * @return 有效期分钟数
     */
    public int getAccessTtlMinutes() {
        return accessTtlMinutes;
    }

    /**
     * 设置 accessToken 有效期（分钟）。
     *
     * @param accessTtlMinutes 有效期分钟数
     */
    public void setAccessTtlMinutes(int accessTtlMinutes) {
        this.accessTtlMinutes = accessTtlMinutes;
    }

    /**
     * 获取 refreshToken 有效期（天）。
     *
     * @return 有效期天数
     */
    public int getRefreshTtlDays() {
        return refreshTtlDays;
    }

    /**
     * 设置 refreshToken 有效期（天）。
     *
     * @param refreshTtlDays 有效期天数
     */
    public void setRefreshTtlDays(int refreshTtlDays) {
        this.refreshTtlDays = refreshTtlDays;
    }
}
