package com.cqu.gradecloud.rbac.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 修改用户请求体（PUT /api/rbac/users/{id}，M3）。
 *
 * <p>不含密码字段——密码修改走独立的重置密码端点（PUT /{id}/password）；
 * username 可选修改：内置管理员（admin）的用户名禁止修改（Service 校验），
 * 其他用户改名需通过唯一性校验。全部字段可选，仅更新显式传入的字段。</p>
 *
 * @author 20240395严浩睿
 */
public class UserUpdateDTO {

    /** 新登录名（可选，不传不改名；admin 禁改） */
    @Pattern(regexp = "[a-zA-Z0-9_]{3,32}", message = "用户名须为 3-32 位字母/数字/下划线")
    private String username;

    /** 真实姓名（可选） */
    @Size(max = 50, message = "姓名最长 50 字符")
    private String realName;

    /** 电子邮箱（可选） */
    @Email(message = "邮箱格式不正确")
    private String email;

    /** 手机号（可选） */
    @Size(max = 20, message = "手机号最长 20 字符")
    private String phone;

    /** 状态：1 启用 0 禁用（可选，不传不改；Service 校验取值） */
    private Integer status;

    /**
     * 获取新登录名。
     *
     * @return 新登录名（null 表示不修改）
     */
    public String getUsername() {
        return username;
    }

    /**
     * 设置新登录名。
     *
     * @param username 新登录名
     */
    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * 获取真实姓名。
     *
     * @return 真实姓名（null 表示不修改）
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
     * @return 电子邮箱（null 表示不修改）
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
     * @return 手机号（null 表示不修改）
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
     * @return 1 启用 0 禁用（null 表示不修改）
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
