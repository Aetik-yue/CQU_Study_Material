package com.cqu.gradeboot.rbac.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 管理员重置用户密码请求体（PUT /api/rbac/users/{id}/password，M3）。
 *
 * <p>Service 编码新密码后同步调用 LoginGuard.unlock（强制解锁被锁账号，
 * M2.1 约定"解锁走管理员重置密码"）并吊销该用户全部 refreshToken。</p>
 *
 * @author 20240395严浩睿
 */
public class UserResetPasswordDTO {

    /** 新密码：6-64 位明文，Service 编码为 PBKDF2 哈希落库 */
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
