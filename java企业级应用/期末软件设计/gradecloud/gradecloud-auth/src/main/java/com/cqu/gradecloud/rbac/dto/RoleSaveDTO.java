package com.cqu.gradecloud.rbac.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 角色新增/修改请求体（POST/PUT /api/rbac/roles，M3）。
 *
 * <p>code 唯一（Service 校验重复返回 409）；data_scope 取值 ALL/SELF/NONE
 * （Service 以 {@code DataScope} 枚举校验，非法值返回 400）；
 * 内置角色 ADMIN/TEACHER/STUDENT（按 code 判定）禁止修改与删除。</p>
 *
 * @author 20240395严浩睿
 */
public class RoleSaveDTO {

    /** 角色码：2-32 位大写字母/数字/下划线，唯一 */
    @NotBlank(message = "角色码不能为空")
    @Pattern(regexp = "[A-Z0-9_]{2,32}", message = "角色码须为 2-32 位大写字母/数字/下划线")
    private String code;

    /** 角色名称 */
    @NotBlank(message = "角色名称不能为空")
    @Size(max = 50, message = "角色名称最长 50 字符")
    private String name;

    /** 父角色 id（0 表示根角色，缺省 0；Service 校验父角色存在） */
    private Long parentId;

    /** 数据权限范围：ALL 全部 / SELF 仅本人相关 / NONE 仅登录 */
    @NotBlank(message = "数据权限范围不能为空")
    private String dataScope;

    /** 状态：1 启用 0 禁用（缺省 1，Service 校验取值） */
    private Integer status;

    /** 备注（可选） */
    @Size(max = 200, message = "备注最长 200 字符")
    private String remark;

    /**
     * 获取角色码。
     *
     * @return 角色码
     */
    public String getCode() {
        return code;
    }

    /**
     * 设置角色码。
     *
     * @param code 角色码
     */
    public void setCode(String code) {
        this.code = code;
    }

    /**
     * 获取角色名称。
     *
     * @return 角色名称
     */
    public String getName() {
        return name;
    }

    /**
     * 设置角色名称。
     *
     * @param name 角色名称
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 获取父角色 id。
     *
     * @return 父角色 id（null 视为 0）
     */
    public Long getParentId() {
        return parentId;
    }

    /**
     * 设置父角色 id。
     *
     * @param parentId 父角色 id
     */
    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    /**
     * 获取数据权限范围。
     *
     * @return ALL / SELF / NONE
     */
    public String getDataScope() {
        return dataScope;
    }

    /**
     * 设置数据权限范围。
     *
     * @param dataScope 数据权限范围
     */
    public void setDataScope(String dataScope) {
        this.dataScope = dataScope;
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

    /**
     * 获取备注。
     *
     * @return 备注
     */
    public String getRemark() {
        return remark;
    }

    /**
     * 设置备注。
     *
     * @param remark 备注
     */
    public void setRemark(String remark) {
        this.remark = remark;
    }
}
