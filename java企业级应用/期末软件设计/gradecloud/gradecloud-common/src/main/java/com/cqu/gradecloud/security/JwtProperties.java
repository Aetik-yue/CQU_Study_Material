package com.cqu.gradecloud.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 微服务认证与内部零信任签名配置属性（绑定 {@code jwt.*}）。
 *
 * @author 20240395严浩睿
 */
@Component
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /** HS256 外部 JWT 签名密钥（UTF-8 字节数 >= 32） */
    private String secret = "gradecloud-jwt-secret-key-please-change-2026-cqu-03";

    /** 网关与微服务间 HMAC-SHA256 内部信任密钥（防绕过网关伪造请求头） */
    private String internalSecret = "gradecloud-internal-hmac-zero-trust-secret-2026";

    /** accessToken 有效期（分钟），默认 120 分钟 */
    private int accessTtlMinutes = 120;

    /** refreshToken 有效期（天），默认 7 天 */
    private int refreshTtlDays = 7;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getInternalSecret() {
        return internalSecret;
    }

    public void setInternalSecret(String internalSecret) {
        this.internalSecret = internalSecret;
    }

    public int getAccessTtlMinutes() {
        return accessTtlMinutes;
    }

    public void setAccessTtlMinutes(int accessTtlMinutes) {
        this.accessTtlMinutes = accessTtlMinutes;
    }

    public int getRefreshTtlDays() {
        return refreshTtlDays;
    }

    public void setRefreshTtlDays(int refreshTtlDays) {
        this.refreshTtlDays = refreshTtlDays;
    }
}
