package com.cqu.gradeboot.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 业务档案（学生/教师）重置绑定账号密码请求体（M4）。
 *
 * <p>学生 PUT /api/students/{id}/password 与教师 PUT /api/teachers/{id}/password
 * 共用本请求体；逻辑与 rbac 管理员重置密码同款（PBKDF2 编码 + LoginGuard.unlock
 * + 吊销全部 refreshToken）。</p>
 *
 * @author 20240395严浩睿
 */
public class ResetPasswordDTO {

    /** 新密码：6-64 位明文 */
    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度须为 6-64 位")
    private String password;

    /**
     * 获取新密码。
     *
     * @return 新密码明文
     */
    public String getPassword() {
        return password;
    }

    /**
     * 设置新密码。
     *
     * @param password 新密码明文
     */
    public void setPassword(String password) {
        this.password = password;
    }
}
