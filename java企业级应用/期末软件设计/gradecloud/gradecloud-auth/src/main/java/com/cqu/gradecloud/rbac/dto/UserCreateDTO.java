package com.cqu.gradecloud.rbac.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 新增用户请求体（POST /api/rbac/users，M3）。
 *
 * <p>username 唯一（Service 校验重复返回 409）；password 由 Service 用注入的
 * PasswordEncoder（PBKDF2）编码后落库；roleIds 可选，非空时校验角色存在并逐一绑定。</p>
 *
 * @author 20240395严浩睿
 */
public class UserCreateDTO {

    /** 登录名：3-32 位字母/数字/下划线，唯一 */
    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "[a-zA-Z0-9_]{3,32}", message = "用户名须为 3-32 位字母/数字/下划线")
    private String username;

    /** 初始密码：6-64 位，Service 编码为 PBKDF2 哈希 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度须为 6-64 位")
    private String password;

    /** 真实姓名（可选） */
    @Size(max = 50, message = "姓名最长 50 字符")
    private String realName;

    /** 电子邮箱（可选） */
    @Email(message = "邮箱格式不正确")
    private String email;

    /** 手机号（可选） */
    @Size(max = 20, message = "手机号最长 20 字符")
    private String phone;

    /** 状态：1 启用 0 禁用（缺省 1，Service 校验取值） */
    private Integer status;

    /** 初始角色 id 集合（可选，空表示暂不绑定角色） */
    private List<Long> roleIds;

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
     * 获取明文初始密码。
     *
     * @return 明文密码
     */
    public String getPassword() {
        return password;
    }

    /**
     * 设置明文初始密码。
     *
     * @param password 明文密码
     */
    public void setPassword(String password) {
        this.password = password;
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
     * 获取初始角色 id 集合。
     *
     * @return 角色 id 集合（可为 null）
     */
    public List<Long> getRoleIds() {
        return roleIds;
    }

    /**
     * 设置初始角色 id 集合。
     *
     * @param roleIds 角色 id 集合
     */
    public void setRoleIds(List<Long> roleIds) {
        this.roleIds = roleIds;
    }
}
