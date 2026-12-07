package com.cqu.gradecloud.rbac.dto;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 角色分页查询参数（GET /api/rbac/roles，M3）。
 *
 * <p>keyword 对 code / name 模糊匹配；status 可选精确过滤。</p>
 *
 * @author 20240395严浩睿
 */
public class RolePageQuery extends PageQuery {

    /** 状态过滤：1 启用 0 禁用（null 不过滤） */
    private Integer status;

    /**
     * 获取状态过滤值。
     *
     * @return 1/0 或 null
     */
    public Integer getStatus() {
        return status;
    }

    /**
     * 设置状态过滤值。
     *
     * @param status 状态过滤值
     */
    public void setStatus(Integer status) {
        this.status = status;
    }
}
