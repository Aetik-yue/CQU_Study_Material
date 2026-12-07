package com.cqu.gradecloud.rbac.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 系统权限实体（对应表 sys_permission，两级树形结构）。
 *
 * <p>type 区分两类节点：MENU 菜单（code 即前端路由 path，如 /score/center，
 * parent 为 0 根）；OP 操作码（code 为 {@code 模块:操作} 格式，如 score:edit，
 * 挂在对应 MENU 下）。MENU 用于前端动态菜单/路由渲染，OP 用于后端鉴权拦截。</p>
 *
 * <p>注意：type 为非保留字，可直接作列名与属性名；该表只有创建时间。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("sys_permission")
public class SysPermission {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 权限码：MENU 为路由 path，OP 为 模块:操作 格式 */
    private String code;

    /** 权限名称 */
    private String name;

    /** 类型：MENU 菜单 / OP 操作 */
    private String type;

    /** 父权限 id：MENU 的父为 0（根），OP 挂在对应 MENU 下 */
    private Long parentId;

    /** 前端路由 path（仅 MENU 有值） */
    private String path;

    /** 菜单图标名（仅 MENU） */
    private String icon;

    /** 排序号，越小越靠前 */
    private Integer sort;

    /** 状态：1 启用 0 禁用 */
    private Integer status;

    /** 创建时间（插入时自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 获取主键。
     *
     * @return 主键 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置主键。
     *
     * @param id 主键 id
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
     * 获取权限类型。
     *
     * @return MENU / OP
     */
    public String getType() {
        return type;
    }

    /**
     * 设置权限类型。
     *
     * @param type MENU / OP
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
     * @return 路由 path（仅 MENU）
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
     * 获取菜单图标名。
     *
     * @return 图标名（仅 MENU）
     */
    public String getIcon() {
        return icon;
    }

    /**
     * 设置菜单图标名。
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
     * @param status 1 启用 0 禁用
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
}
