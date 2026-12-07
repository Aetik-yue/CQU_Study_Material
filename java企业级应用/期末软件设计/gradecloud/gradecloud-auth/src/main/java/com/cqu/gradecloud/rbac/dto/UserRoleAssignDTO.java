package com.cqu.gradecloud.rbac.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 用户分配角色请求体（PUT /api/rbac/users/{id}/roles，M3）。
 *
 * <p>body 传完整目标角色 id 集合：Service 先删后插（全量覆盖语义），
 * 传空数组即清空该用户全部角色。分配完成后 evictUser 使权限快照失效
 * （附录A 坑 7：失效收口在 AuthorizationFacade）。</p>
 *
 * @author 20240395严浩睿
 */
public class UserRoleAssignDTO {

    /** 目标角色 id 全集（不可为 null，空数组表示清空绑定） */
    @NotNull(message = "角色 id 集合不能为空")
    private List<Long> roleIds;

    /**
     * 获取目标角色 id 全集。
     *
     * @return 角色 id 集合
     */
    public List<Long> getRoleIds() {
        return roleIds;
    }

    /**
     * 设置目标角色 id 全集。
     *
     * @param roleIds 角色 id 集合
     */
    public void setRoleIds(List<Long> roleIds) {
        this.roleIds = roleIds;
    }
}
