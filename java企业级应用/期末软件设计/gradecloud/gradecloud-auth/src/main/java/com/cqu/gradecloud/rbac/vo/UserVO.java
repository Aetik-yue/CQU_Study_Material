package com.cqu.gradecloud.rbac.vo;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户列表/详情视图对象（GET /api/rbac/users，M3）。
 *
 * <p>roleNames/roleIds 由 Service 层批量组装（页面 userIds 一批查出，
 * 禁止前端循环请求；roleIds 供分配角色对话框回显，评审整改 A3）；
 * password 哈希不外泄——VO 不含 password 字段。</p>
 *
 * @author 20240395严浩睿
 */
public class UserVO {

    /** 用户 id（Long 全局序列化为字符串防 JS 精度丢失） */
    private Long id;

    /** 登录名 */
    private String username;

    /** 真实姓名 */
    private String realName;

    /** 电子邮箱 */
    private String email;

    /** 手机号 */
    private String phone;

    /** 状态：1 启用 0 禁用 */
    private Integer status;

    /** 最后登录时间（AuthController 登录成功时刷新） */
    private LocalDateTime lastLoginAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 绑定角色名称列表（Service 批量组装） */
    private List<String> roleNames;

    /** 绑定角色 id 列表（Service 批量组装；分配角色对话框回显用，评审整改 A3） */
    private List<Long> roleIds;

    /**
     * 获取用户 id。
     *
     * @return 用户 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置用户 id。
     *
     * @param id 用户 id
     */
    public void setId(Long id) {
        this.id = id;
    }

    /**
     * 获取登录名。
     *
     * @return 登录名
     */
    public String getUsername() {
        return username;
    }

    /**
     * 设置登录名。
     *
     * @param username 登录名
     */
    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * 获取真实姓名。
     *
     * @return 真实姓名
     */
    public String getRealName() {
        return realName;
    }

    /**
     * 设置真实姓名。
     *
     * @param realName 真实姓名
     */
    public void setRealName(String realName) {
        this.realName = realName;
    }

    /**
     * 获取电子邮箱。
     *
     * @return 电子邮箱
     */
    public String getEmail() {
        return email;
    }

    /**
     * 设置电子邮箱。
     *
     * @param email 电子邮箱
     */
    public void setEmail(String email) {
        this.email = email;
    }

    /**
     * 获取手机号。
     *
     * @return 手机号
     */
    public String getPhone() {
        return phone;
    }

    /**
     * 设置手机号。
     *
     * @param phone 手机号
     */
    public void setPhone(String phone) {
        this.phone = phone;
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
     * 获取最后登录时间。
     *
     * @return 最后登录时间
     */
    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    /**
     * 设置最后登录时间。
     *
     * @param lastLoginAt 最后登录时间
     */
    public void setLastLoginAt(LocalDateTime lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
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
     * 获取绑定角色名称列表。
     *
     * @return 角色名列表
     */
    public List<String> getRoleNames() {
        return roleNames;
    }

    /**
     * 设置绑定角色名称列表。
     *
     * @param roleNames 角色名列表
     */
    public void setRoleNames(List<String> roleNames) {
        this.roleNames = roleNames;
    }

    /**
     * 获取绑定角色 id 列表。
     *
     * @return 角色 id 列表
     */
    public List<Long> getRoleIds() {
        return roleIds;
    }

    /**
     * 设置绑定角色 id 列表。
     *
     * @param roleIds 角色 id 列表
     */
    public void setRoleIds(List<Long> roleIds) {
        this.roleIds = roleIds;
    }
}
