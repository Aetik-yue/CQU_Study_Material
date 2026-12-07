package com.cqu.rbac.domain.dto;

import com.cqu.rbac.common.enums.DataScope;

/**
 * 角色新增/修改 DTO。
 */
public class RoleDTO {

    /** 角色 id（修改时必填） */
    private Long id;
    /** 角色名称 */
    private String roleName;
    /** 角色编码 */
    private String roleCode;
    /** 父角色 id（0 表示顶级，用于角色继承） */
    private Long parentId;
    /** 描述 */
    private String description;
    /** 数据权限范围：ALL 全部 / SELF 仅本人 / NONE 无 */
    private DataScope dataScope;
    /** 状态：1 启用 / 0 禁用 */
    private Integer status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRoleName() {
        return roleName;
    }

    public void setRoleName(String roleName) {
        this.roleName = roleName;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public void setRoleCode(String roleCode) {
        this.roleCode = roleCode;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public DataScope getDataScope() {
        return dataScope;
    }

    public void setDataScope(DataScope dataScope) {
        this.dataScope = dataScope;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return "RoleDTO{id=" + id + ", roleCode='" + roleCode + "', dataScope=" + dataScope + "}";
    }
}
