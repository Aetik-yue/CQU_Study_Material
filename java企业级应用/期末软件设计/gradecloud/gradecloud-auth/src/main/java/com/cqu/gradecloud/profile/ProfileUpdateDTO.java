package com.cqu.gradecloud.profile;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 个人资料修改请求体（PUT /api/profile，M7.3）。
 *
 * <p>契约：body {@code {realName, email, phone}}——<strong>username 不可改</strong>
 * （登录名是会话与审计的身份锚点，修改入口不暴露）；三字段均可空，
 * <strong>空 = 不修改</strong>（部分更新语义，与 ScoreUpdateDTO 同口径），
 * 显式传空串则清空该字段（手机号/邮箱可注销）。</p>
 *
 * @author 20240395严浩睿
 */
public class ProfileUpdateDTO {

    /** 真实姓名（空 = 不改） */
    private String realName;

    /** 电子邮箱（空 = 不改） */
    private String email;

    /** 手机号（空 = 不改） */
    private String phone;

    /**
     * 获取真实姓名。
     *
     * @return 真实姓名；null 表示不修改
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
     * @return 邮箱；null 表示不修改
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
     * @return 手机号；null 表示不修改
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
}
