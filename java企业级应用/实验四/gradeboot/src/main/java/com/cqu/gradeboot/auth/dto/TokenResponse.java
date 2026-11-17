package com.cqu.gradeboot.auth.dto;

/**
 * 登录/刷新成功响应体（POST /api/auth/login、/api/auth/refresh）。
 *
 * <p>双 token 契约：accessToken 为 HS256 JWT（2h），refreshToken 为
 * 一次性随机串（7 天，服务端只存哈希）；expiresInMinutes 供前端安排
 * 静默续期节奏。前端成对保存，退出登录时吊销 refreshToken。</p>
 *
 * @author 20240395严浩睿
 */
public class TokenResponse {

    /** 访问令牌（HS256 JWT，claims：uid/uname/roles） */
    private String accessToken;

    /** 刷新令牌（一次性，轮换/重放检测依据） */
    private String refreshToken;

    /** accessToken 有效期（分钟，前端静默续期节奏参考） */
    private int expiresInMinutes;

    /**
     * 全字段构造。
     *
     * @param accessToken      访问令牌
     * @param refreshToken     刷新令牌
     * @param expiresInMinutes accessToken 有效期分钟数
     */
    public TokenResponse(String accessToken, String refreshToken, int expiresInMinutes) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresInMinutes = expiresInMinutes;
    }

    /**
     * 获取访问令牌。
     *
     * @return 访问令牌
     */
    public String getAccessToken() {
        return accessToken;
    }

    /**
     * 设置访问令牌。
     *
     * @param accessToken 访问令牌
     */
    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    /**
     * 获取刷新令牌。
     *
     * @return 刷新令牌
     */
    public String getRefreshToken() {
        return refreshToken;
    }

    /**
     * 设置刷新令牌。
     *
     * @param refreshToken 刷新令牌
     */
    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }

    /**
     * 获取 accessToken 有效期（分钟）。
     *
     * @return 有效期分钟数
     */
    public int getExpiresInMinutes() {
        return expiresInMinutes;
    }

    /**
     * 设置 accessToken 有效期（分钟）。
     *
     * @param expiresInMinutes 有效期分钟数
     */
    public void setExpiresInMinutes(int expiresInMinutes) {
        this.expiresInMinutes = expiresInMinutes;
    }
}
