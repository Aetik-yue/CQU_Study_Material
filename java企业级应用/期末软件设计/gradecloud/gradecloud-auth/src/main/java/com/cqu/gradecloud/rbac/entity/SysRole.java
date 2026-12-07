package com.cqu.gradecloud.rbac.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 系统角色实体（对应表 sys_role）。
 *
 * <p>内置角色 ADMIN/TEACHER/STUDENT（禁止删除）；parent_id 支持角色继承链
 * （0 表示根角色）；data_scope 决定业务数据权限范围：ALL 全部 / SELF 仅本人相关 /
 * NONE 仅登录无业务数据（与 schema.sql 列注释、M2 LoginUser.dataScope 枚举同口径）。
 * status：1 启用 0 禁用。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("sys_role")
public class SysRole {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 角色码，唯一（ADMIN/TEACHER/STUDENT） */
    private String code;

    /** 角色名称 */
    private String name;

    /** 父角色 id，0 表示根（角色继承链） */
    private Long parentId;

    /** 数据权限范围：ALL 全部 / SELF 仅本人相关 / NONE 仅登录无业务数据 */
    private String dataScope;

    /** 状态：1 启用 0 禁用 */
    private Integer status;

    /** 备注 */
    private String remark;

    /** 创建时间（插入时自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 更新时间（插入/更新时自动填充） */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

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
     * @return 父角色 id（0 表示根）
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
     * @param dataScope ALL / SELF / NONE
     */
    public void setDataScope(String dataScope) {
        this.dataScope = dataScope;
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
     * 获取更新时间。
     *
     * @return 更新时间
     */
    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    /**
     * 设置更新时间。
     *
     * @param updatedAt 更新时间
     */
    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
