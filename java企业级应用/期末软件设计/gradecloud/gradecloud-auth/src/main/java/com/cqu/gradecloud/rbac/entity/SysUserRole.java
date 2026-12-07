package com.cqu.gradecloud.rbac.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 用户-角色关联实体（对应表 sys_user_role）。
 *
 * <p>复合主键 (user_id, role_id) 的纯关联表：没有单一自增 id 列，
 * 因此不标注 {@code @TableId}，全部字段按普通列映射；
 * 只做插入/按条件查询/按条件删除，不使用 updateById。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("sys_user_role")
public class SysUserRole {

    /** 用户 id（联合主键之一），逻辑外键 sys_user.id */
    @TableField("user_id")
    private Long userId;

    /** 角色 id（联合主键之一），逻辑外键 sys_role.id */
    @TableField("role_id")
    private Long roleId;

    /**
     * 获取用户 id。
     *
     * @return 用户 id
     */
    public Long getUserId() {
        return userId;
    }

    /**
     * 设置用户 id。
     *
     * @param userId 用户 id
     */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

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
}
