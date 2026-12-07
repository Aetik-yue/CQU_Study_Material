package com.cqu.gradecloud.rbac.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 角色授权请求体（PUT /api/rbac/roles/{id}/permissions，M3）。
 *
 * <p>body 传完整目标权限 id 全集（前端权限树勾选回传，含 MENU 与 OP）：
 * Service 先删后插全量覆盖，传空数组即清空该角色全部权限。
 * 授权变更影响该角色下全部用户的权限快照，完成后 evictAllUsers()
 * 一刀切失效（受影响用户集合语义上等于"持有该角色的全部用户"）。</p>
 *
 * @author 20240395严浩睿
 */
public class RolePermissionAssignDTO {

    /** 目标权限 id 全集（不可为 null，空数组表示清空授权） */
    @NotNull(message = "权限 id 集合不能为空")
    private List<Long> permissionIds;

    /**
     * 获取目标权限 id 全集。
     *
     * @return 权限 id 集合
     */
    public List<Long> getPermissionIds() {
        return permissionIds;
    }

    /**
     * 设置目标权限 id 全集。
     *
     * @param permissionIds 权限 id 集合
     */
    public void setPermissionIds(List<Long> permissionIds) {
        this.permissionIds = permissionIds;
    }
}
