package com.cqu.gradecloud.rbac.vo;

import java.time.LocalDateTime;

/**
 * 接口资源视图对象（GET /api/rbac/resources，M3）。
 *
 * <p>对应 sys_resource 表行；plan 口径：资源管理仅承载演示与资源级校验登记，
 * 不承载 URL 到权限码的映射。</p>
 *
 * @author 20240395严浩睿
 */
public class ResourceVO {

    /** 资源 id（Long 全局序列化为字符串） */
    private Long id;

    /** 资源码（唯一） */
    private String code;

    /** 资源名称 */
    private String name;

    /** 接口地址（支持通配） */
    private String url;

    /** HTTP 方法（空表示不限） */
    private String method;

    /** 状态：1 启用 0 禁用 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /**
     * 获取资源 id。
     *
     * @return 资源 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置资源 id。
     *
     * @param id 资源 id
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
     * @return GET/POST/PUT/DELETE 或 null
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
}
