package com.cqu.gradecloud.rbac.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 角色-权限关联实体（对应表 sys_role_permission）。
 *
 * <p>复合主键 (role_id, permission_id) 的纯关联表：没有单一自增 id 列，
 * 因此不标注 {@code @TableId}，全部字段按普通列映射；
 * 只做插入/按条件查询/按条件删除，不使用 updateById。
 * 角色授权变更后需清除 userPerms 权限缓存（M2 在 AuthorizationFacade 收口）。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("sys_role_permission")
public class SysRolePermission {

    /** 角色 id（联合主键之一），逻辑外键 sys_role.id */
    @TableField("role_id")
    private Long roleId;

    /** 权限 id（联合主键之一），逻辑外键 sys_permission.id */
    @TableField("permission_id")
    private Long permissionId;

    /**
     * 获取角色 id。
     *
     * @return 角色 id
     */
    public Long getRoleId() {
        return roleId;
    }

    /**
     * 设置角色 id。
     *
     * @param roleId 角色 id
     */
    public void setRoleId(Long roleId) {
        this.roleId = roleId;
    }

    /**
     * 获取权限 id。
     *
     * @return 权限 id
     */
    public Long getPermissionId() {
        return permissionId;
    }

    /**
     * 设置权限 id。
     *
     * @param permissionId 权限 id
     */
    public void setPermissionId(Long permissionId) {
        this.permissionId = permissionId;
    }
}
