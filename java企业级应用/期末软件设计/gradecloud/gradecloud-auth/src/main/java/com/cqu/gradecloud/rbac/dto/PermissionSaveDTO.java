package com.cqu.gradecloud.rbac.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 权限新增/修改请求体（POST/PUT /api/rbac/permissions，M3）。
 *
 * <p>type 仅 MENU/OP 两种（Service 校验）；MENU 类型必须携带前端路由 path
 * （implement.md M3：MENU 必填 path）；code 唯一（重复返回 409）。
 * 权限项增删改影响全量用户的权限快照，完成后 evictAllUsers()。</p>
 *
 * @author 20240395严浩睿
 */
public class PermissionSaveDTO {

    /** 权限码：MENU 为路由码（如 /rbac/users），OP 为 模块:操作 格式，唯一 */
    @NotBlank(message = "权限码不能为空")
    @Size(max = 64, message = "权限码最长 64 字符")
    private String code;

    /** 权限名称 */
    @NotBlank(message = "权限名称不能为空")
    @Size(max = 50, message = "权限名称最长 50 字符")
    private String name;

    /** 类型：MENU 菜单 / OP 操作（Service 校验取值） */
    @NotBlank(message = "类型不能为空")
    private String type;

    /** 父权限 id（0 表示根；OP 须挂在对应 MENU 下，Service 校验父存在） */
    private Long parentId;

    /** 前端路由 path（MENU 必填，OP 忽略） */
    @Size(max = 100, message = "path 最长 100 字符")
    private String path;

    /** 菜单图标名（仅 MENU，可选） */
    @Size(max = 50, message = "图标名最长 50 字符")
    private String icon;

    /** 排序号（越小越靠前，缺省 0） */
    private Integer sort;

    /** 状态：1 启用 0 禁用（缺省 1，Service 校验取值） */
    private Integer status;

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
     * @return 父权限 id（null 视为 0）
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
     * @return 1 启用 0 禁用（null 视为 1）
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
}
