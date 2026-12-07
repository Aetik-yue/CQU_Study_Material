package com.cqu.gradecloud.rbac.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 接口资源新增/修改请求体（POST/PUT /api/rbac/resources，M3）。
 *
 * <p>sys_resource 表标准 CRUD 的请求体；plan 口径：资源管理仅用于演示与
 * 资源级校验登记，不承载 URL 到权限码的映射（映射单一事实源是
 * PermissionInterceptor.RULES，见 plan §5.1 表注）。method 可空表示不限。</p>
 *
 * @author 20240395严浩睿
 */
public class ResourceSaveDTO {

    /** 资源码：2-64 位大写字母/数字/下划线/冒号，唯一 */
    @NotBlank(message = "资源码不能为空")
    @Pattern(regexp = "[A-Za-z0-9_:]{2,64}", message = "资源码须为 2-64 位字母/数字/下划线/冒号")
    private String code;

    /** 资源名称 */
    @NotBlank(message = "资源名称不能为空")
    @Size(max = 50, message = "资源名称最长 50 字符")
    private String name;

    /** 接口地址（支持 /api/scores/** 通配，可选） */
    @Size(max = 200, message = "接口地址最长 200 字符")
    private String url;

    /** HTTP 方法：GET/POST/PUT/DELETE，空表示不限（Service 校验取值） */
    @Pattern(regexp = "^(GET|POST|PUT|DELETE)$", message = "HTTP 方法仅支持 GET/POST/PUT/DELETE")
    private String method;

    /** 状态：1 启用 0 禁用（缺省 1，Service 校验取值） */
    private Integer status;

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
