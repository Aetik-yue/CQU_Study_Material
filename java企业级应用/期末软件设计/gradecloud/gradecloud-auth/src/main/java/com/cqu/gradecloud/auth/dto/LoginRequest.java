package com.cqu.gradecloud.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 登录请求体（POST /api/auth/login，JSR-380 校验）。
 *
 * <p>cid/code 为验证码批次与用户输入：验证码开关
 * （gradeboot.login.captcha-enabled）开启时二者必填（条件校验在
 * AuthController 逻辑中执行，JSR-380 无法表达跨字段条件）；开关关闭时忽略。</p>
 *
 * @author 20240395严浩睿
 */
public class LoginRequest {

    /** 登录名（必填，最长 50） */
    @NotBlank(message = "用户名不能为空")
    @Size(max = 50, message = "用户名过长")
    private String username;

    /** 明文密码（必填，最长 128，仅用于 PBKDF2 比对后丢弃） */
    @NotBlank(message = "密码不能为空")
    @Size(max = 128, message = "密码过长")
    private String password;

    /** 验证码批次 id（GET /api/auth/captcha 返回；开关开启时必填） */
    @Size(max = 64, message = "验证码批次 id 非法")
    private String cid;

    /** 用户输入的验证码（忽略大小写；开关开启时必填） */
    @Size(max = 8, message = "验证码非法")
    private String code;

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
     * 获取明文密码。
     *
     * @return 明文密码
     */
    public String getPassword() {
        return password;
    }

    /**
     * 设置明文密码。
     *
     * @param password 明文密码
     */
    public void setPassword(String password) {
        this.password = password;
    }

    /**
     * 获取验证码批次 id。
     *
     * @return 批次 id
     */
    public String getCid() {
        return cid;
    }

    /**
     * 设置验证码批次 id。
     *
     * @param cid 批次 id
     */
    public void setCid(String cid) {
        this.cid = cid;
    }

    /**
     * 获取用户输入的验证码。
     *
     * @return 验证码
     */
    public String getCode() {
        return code;
    }

    /**
     * 设置用户输入的验证码。
     *
     * @param code 验证码
     */
    public void setCode(String code) {
        this.code = code;
    }
}
