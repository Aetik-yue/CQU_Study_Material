package com.cqu.webgrade.domain.entity;

import java.util.ArrayList;
import java.util.List;

/**
 * 权限实体（sys_permission）：权限树节点。
 * <p>
 * type=MENU 的节点驱动左侧动态菜单（path 即 URL，icon 为图标文案）；
 * type=OPERATION 的节点为按钮/接口级权限码。
 */
public class Permission extends BaseEntity {

    public static final String TYPE_MENU = "MENU";
    public static final String TYPE_OPERATION = "OPERATION";
    public static final String TYPE_RESOURCE = "RESOURCE";

    private String permissionName;
    private String permissionCode;
    private String permissionType;
    private Long parentId;
    private Long resourceId;
    private String path;
    private String icon;
    private Integer sortOrder;
    private Integer status;

    /** 子节点（内存组树用，非表字段） */
    private List<Permission> children = new ArrayList<>();

    public String getPermissionName() { return permissionName; }
    public void setPermissionName(String permissionName) { this.permissionName = permissionName; }
    public String getPermissionCode() { return permissionCode; }
    public void setPermissionCode(String permissionCode) { this.permissionCode = permissionCode; }
    public String getPermissionType() { return permissionType; }
    public void setPermissionType(String permissionType) { this.permissionType = permissionType; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public Long getResourceId() { return resourceId; }
    public void setResourceId(Long resourceId) { this.resourceId = resourceId; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public List<Permission> getChildren() { return children; }
    public void setChildren(List<Permission> children) { this.children = children; }
}
