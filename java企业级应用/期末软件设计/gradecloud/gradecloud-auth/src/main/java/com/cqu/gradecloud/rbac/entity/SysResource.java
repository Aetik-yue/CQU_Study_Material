package com.cqu.gradecloud.rbac.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 系统接口资源实体（对应表 sys_resource）。
 *
 * <p>URL 级资源登记：url 支持 {@code /api/scores/**} 通配，method 为空表示
 * 不限 HTTP 方法；供 M2 的 PermissionInterceptor 做前缀到权限码的映射。
 * 该表只有创建时间。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("sys_resource")
public class SysResource {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 资源码，唯一 */
    private String code;

    /** 资源名称 */
    private String name;

    /** 接口地址，支持 /api/scores/** 通配 */
    private String url;

    /** HTTP 方法：GET/POST/PUT/DELETE，空表示不限 */
    private String method;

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
     * 获取资源码。
     *
     * @return 资源码
     */
    public String getCode() {
        return code;
    }

    /**
     * 设置资源码。
     *
     * @param code 资源码
     */
    public void setCode(String code) {
        this.code = code;
    }

    /**
     * 获取资源名称。
     *
     * @return 资源名称
     */
    public String getName() {
        return name;
    }

    /**
     * 设置资源名称。
     *
     * @param name 资源名称
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 获取接口地址。
     *
     * @return 接口地址
     */
    public String getUrl() {
        return url;
    }

    /**
     * 设置接口地址。
     *
     * @param url 接口地址
     */
    public void setUrl(String url) {
        this.url = url;
    }

    /**
     * 获取 HTTP 方法。
     *
     * @return GET/POST/PUT/DELETE 或 null（不限）
     */
    public String getMethod() {
        return method;
    }

    /**
     * 设置 HTTP 方法。
     *
     * @param method HTTP 方法
     */
    public void setMethod(String method) {
        this.method = method;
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
