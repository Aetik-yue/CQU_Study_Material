package com.cqu.webgrade.domain.entity;

/**
 * 角色实体（sys_role）：RBAC 的角色节点。
 */
public class Role extends BaseEntity {

    private String roleName;
    private String roleCode;
    /** 父角色 id（0 表示无；预留角色继承） */
    private Long parentId;
    private String description;
    private Integer status;

    public String getRoleName() { return roleName; }
    public void setRoleName(String roleName) { this.roleName = roleName; }
    public String getRoleCode() { return roleCode; }
    public void setRoleCode(String roleCode) { this.roleCode = roleCode; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
