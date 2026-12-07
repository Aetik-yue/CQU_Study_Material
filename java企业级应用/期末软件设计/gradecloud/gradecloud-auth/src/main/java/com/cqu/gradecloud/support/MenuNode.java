package com.cqu.gradecloud.support;

import java.util.ArrayList;
import java.util.List;

/**
 * 菜单节点 VO（GET /api/auth/me 返回的 MENU 权限树节点，M2.1）。
 *
 * <p>由 {@link AuthorizationFacade#menuTree(Long)} 从 sys_permission
 * （type=MENU、status=1）按 sort 排序组装；前端 permission store 据此渲染
 * 侧边菜单并生成动态路由（MENU code 即前端路由 path）。</p>
 *
 * @author 20240395严浩睿
 */
public class MenuNode {

    /** 权限 id（sys_permission.id） */
    private Long id;

    /** 权限码 / 路由 path（MENU 两字段同值） */
    private String code;

    /** 菜单名称 */
    private String name;

    /** 前端路由 path */
    private String path;

    /** 菜单图标名（Element Plus 图标） */
    private String icon;

    /** 排序号（越小越靠前） */
    private Integer sort;

    /** 子菜单（按 sort 升序；叶子为空列表） */
    private List<MenuNode> children = new ArrayList<>();

    /**
     * 全字段构造。
     *
     * @param id    权限 id
     * @param code  权限码
     * @param name  菜单名称
     * @param path  路由 path
     * @param icon  图标名
     * @param sort  排序号
     */
    public MenuNode(Long id, String code, String name, String path, String icon, Integer sort) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.path = path;
        this.icon = icon;
        this.sort = sort;
    }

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
     * 获取菜单名称。
     *
     * @return 菜单名称
     */
    public String getName() {
        return name;
    }

    /**
     * 设置菜单名称。
     *
     * @param name 菜单名称
     */
    public void setName(String name) {
        this.name = name;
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
     * 获取子菜单列表。
     *
     * @return 子菜单（按 sort 升序）
     */
    public List<MenuNode> getChildren() {
        return children;
    }

    /**
     * 设置子菜单列表。
     *
     * @param children 子菜单列表
     */
    public void setChildren(List<MenuNode> children) {
        this.children = children;
    }
}
