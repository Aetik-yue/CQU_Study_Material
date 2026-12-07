package com.cqu.gradecloud.rbac.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 用户启停用请求体（PUT /api/rbac/users/{id}/status，M3）。
 *
 * <p>停用（status=0）时 Service 同时吊销该用户全部 refreshToken 并
 * evictUser 权限缓存（附录A 坑 29：禁用用户必须显式失效缓存，
 * 否则 5 分钟 TTL 窗口内旧快照仍可继续访问）。</p>
 *
 * @author 20240395严浩睿
 */
public class UserStatusDTO {

    /** 目标状态：1 启用 0 禁用 */
    @NotNull(message = "状态不能为空")
    private Integer status;

    /**
     * 获取目标状态。
     *
     * @return 1 启用 0 禁用
     */
    public Integer getStatus() {
        return status;
    }

    /**
     * 设置目标状态。
     *
     * @param status 目标状态
     */
    public void setStatus(Integer status) {
        this.status = status;
    }
}
