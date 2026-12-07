package com.cqu.gradecloud.rbac.vo;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 权限视图对象（GET /api/rbac/permissions 列表与 /tree，M3）。
 *
 * <p>tree 端点返回两级通用树（parentId=0 为根，OP 挂在对应 MENU 的 children 下）；
 * children 仅树模式组装，列表模式恒为 null（不序列化空数组噪音）。</p>
 *
 * @author 20240395严浩睿
 */
public class PermissionVO {

    /** 权限 id（Long 全局序列化为字符串） */
    private Long id;

    /** 权限码：MENU 为路由码，OP 为 模块:操作 格式 */
    private String code;

    /** 权限名称 */
    private String name;

    /** 类型：MENU / OP */
    private String type;

    /** 父权限 id */
    private Long parentId;

    /** 前端路由 path（仅 MENU） */
    private String path;

    /** 菜单图标名（仅 MENU） */
    private String icon;

    /** 排序号 */
    private Integer sort;

    /** 状态：1 启用 0 禁用 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 子权限列表（仅树模式组装） */
    private List<PermissionVO> children;

    /**
     * 获取权限 id。
     *
     * @return 权限 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置权限 id。
     *
     * @param id 权限 id
     */
    public void setId(Long id) {
        this.id = id;
    }

    /**
     * 获取权限码。
     *
     * @return 权限码
     */
    public String getCode() {
        return code;
    }

    /**
     * 设置权限码。
     *
     * @param code 权限码
     */
    public void setCode(String code) {
        this.code = code;
    }

    /**
     * 获取权限名称。
     *
     * @return 权限名称
     */
    public String getName() {
        return name;
    }

    /**
     * 设置权限名称。
     *
     * @param name 权限名称
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 获取类型。
     *
     * @return MENU / OP
     */
    public String getType() {
        return type;
    }

    /**
     * 设置类型。
     *
     * @param type 类型
     */
    public void setType(String type) {
        this.type = type;
    }

    /**
     * 获取父权限 id。
     *
     * @return 父权限 id
     */
    public Long getParentId() {
        return parentId;
    }

    /**
     * 设置父权限 id。
     *
     * @param parentId 父权限 id
     */
    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    /**
     * 获取路由 path。
     *
     * @return 路由 path
     */
    public String getPath() {
        return path;
    }

    /**
     * 设置路由 path。
     *
     * @param path 路由 path
     */
    public void setPath(String path) {
        this.path = path;
    }

    /**
     * 获取图标名。
     *
     * @return 图标名
     */
    public String getIcon() {
        return icon;
    }

    /**
     * 设置图标名。
     *
     * @param icon 图标名
     */
    public void setIcon(String icon) {
        this.icon = icon;
    }

    /**
     * 获取排序号。
     *
     * @return 排序号
     */
    public Integer getSort() {
        return sort;
    }

    /**
     * 设置排序号。
     *
     * @param sort 排序号
     */
    public void setSort(Integer sort) {
        this.sort = sort;
    }

    /**
     * 获取状态。
     *
     * @return 1 启用 0 禁用
     */
    public Integer getStatus() {
        return status;
    }

    /**
     * 设置状态。
     *
     * @param status 状态
     */
    public void setStatus(Integer status) {
        this.status = status;
    }

    /**
     * 获取创建时间。
     *
     * @return 创建时间
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置创建时间。
     *
     * @param createdAt 创建时间
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * 获取子权限列表（树模式）。
     *
     * @return 子权限列表；懒初始化保证树组装时非空
     */
    public List<PermissionVO> getChildren() {
        if (children == null) {
            children = new ArrayList<>();
        }
        return children;
    }

    /**
     * 设置子权限列表。
     *
     * @param children 子权限列表
     */
    public void setChildren(List<PermissionVO> children) {
        this.children = children;
    }
}
