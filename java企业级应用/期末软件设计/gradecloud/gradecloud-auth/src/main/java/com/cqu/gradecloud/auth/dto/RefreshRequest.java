package com.cqu.gradecloud.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 刷新请求体（POST /api/auth/refresh，JSR-380 校验）。
 *
 * <p>携带当前持有的 refreshToken（随机 hex 原文）；服务端轮换成功返回新对，
 * 旧 token 立即失效——再次提交同一旧 token 判定重放，返回 423 并吊销该账号
 * 全部会话。</p>
 *
 * @author 20240395严浩睿
 */
public class RefreshRequest {

    /** refreshToken 原文（必填，64 字符 hex） */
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
