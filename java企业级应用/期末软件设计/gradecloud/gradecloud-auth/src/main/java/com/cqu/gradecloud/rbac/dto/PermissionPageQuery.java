package com.cqu.gradecloud.rbac.dto;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 权限分页查询参数（GET /api/rbac/permissions，M3）。
 *
 * <p>type 可选精确过滤（MENU/OP，非法值忽略）；keyword 对 code / name 模糊匹配
 * （前端树勾选回显场景用 keyword=权限码 反查 id）。</p>
 *
 * @author 20240395严浩睿
 */
public class PermissionPageQuery extends PageQuery {

    /** 类型过滤：MENU / OP（null 不过滤） */
    private String type;

    /**
     * 获取类型过滤值。
     *
     * @return MENU/OP 或 null
     */
    public String getType() {
        return type;
    }

    /**
     * 设置类型过滤值。
     *
     * @param type 类型过滤值
     */
    public void setType(String type) {
        this.type = type;
    }
}
