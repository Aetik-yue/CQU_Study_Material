package com.cqu.gradecloud.rbac.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.cqu.gradecloud.common.NumberRawSerializer;

import java.time.LocalDateTime;

/**
 * 角色列表/详情视图对象（GET /api/rbac/roles，M3）。
 *
 * <p>userCount（绑定用户数）与 permCount（权限码数）为 Service 层批量统计的
 * 计数字段，按附录A 坑 25 必须标注字段级 {@code @JsonSerialize(NumberRawSerializer)}
 * 豁免全局 Long-&gt;String 序列化，保持 JSON 数值输出（前端 el-table 数值列 /
 * 徽标组件要求数值型）。</p>
 *
 * @author 20240395严浩睿
 */
public class RoleVO {

    /** 角色 id（Long 全局序列化为字符串） */
    private Long id;

    /** 角色码（唯一） */
    private String code;

    /** 角色名称 */
    private String name;

    /** 父角色 id（0 表示根） */
    private Long parentId;

    /** 数据权限范围：ALL / SELF / NONE */
    private String dataScope;

    /** 状态：1 启用 0 禁用 */
    private Integer status;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 绑定用户数（计数字段，数值语义，坑 25：NumberRawSerializer 豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long userCount;

    /** 已授权限码数（计数字段，数值语义，坑 25：同上） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long permCount;

    /**
     * 获取角色 id。
     *
     * @return 角色 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置角色 id。
     *
     * @param id 角色 id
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
     * @return 父角色 id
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
     * 获取绑定用户数。
     *
     * @return 绑定用户数
     */
    public Long getUserCount() {
        return userCount;
    }

    /**
     * 设置绑定用户数。
     *
     * @param userCount 绑定用户数
     */
    public void setUserCount(Long userCount) {
        this.userCount = userCount;
    }

    /**
     * 获取已授权限码数。
     *
     * @return 权限码数
     */
    public Long getPermCount() {
        return permCount;
    }

    /**
     * 设置已授权限码数。
     *
     * @param permCount 权限码数
     */
    public void setPermCount(Long permCount) {
        this.permCount = permCount;
    }
}
