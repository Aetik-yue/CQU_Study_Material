package com.cqu.gradecloud.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 登出请求体（POST /api/auth/logout，JSR-380 校验）。
 *
 * <p>携带当前持有的 refreshToken 供服务端吊销；同时前端清空
 * Pinia/localStorage 与 EventSource（附录A 坑 16）。</p>
 *
 * @author 20240395严浩睿
 */
public class LogoutRequest {

    /** refreshToken 原文（必填） */
    @NotBlank(message = "refreshToken 不能为空")
    @Size(max = 256, message = "refreshToken 非法")
    private String refreshToken;

    /**
     * 获取 refreshToken 原文。
     *
     * @return refreshToken 原文
     */
    public String getRefreshToken() {
        return refreshToken;
    }

    /**
     * 设置 refreshToken 原文。
     *
     * @param refreshToken refreshToken 原文
     */
    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }
}
