package com.cqu.gradecloud.profile;

import java.util.List;

/**
 * 个人中心视图对象（GET /api/profile，M7.3 契约字段）。
 *
 * <p>契约：{@code {id, username, realName, email, phone, roles}}——id/username
 * 只读展示（username 无修改入口，是会话与审计的身份锚点）；realName/email/phone
 * 经 PUT /api/profile 修改；roles 取当前登录快照角色码集合（前端做角色徽标）。</p>
 *
 * @author 20240395严浩睿
 */
public class ProfileVO {

    /** 用户 id（Long 全局序列化为字符串） */
    private Long id;

    /** 登录名（不可改） */
    private String username;

    /** 真实姓名 */
    private String realName;

    /** 电子邮箱 */
    private String email;

    /** 手机号 */
    private String phone;

    /** 角色码列表（当前登录快照） */
    private List<String> roles;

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
     * @return 邮箱
     */
    public String getEmail() {
        return email;
    }

    /**
     * 设置电子邮箱。
     *
     * @param email 邮箱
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
     * 获取角色码列表。
     *
     * @return 角色码列表
     */
    public List<String> getRoles() {
        return roles;
    }

    /**
     * 设置角色码列表。
     *
     * @param roles 角色码列表
     */
    public void setRoles(List<String> roles) {
        this.roles = roles;
    }
}
