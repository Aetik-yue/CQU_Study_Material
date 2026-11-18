package com.cqu.gradeboot.profile;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改密码请求体（PUT /api/profile/password，M7.3）。
 *
 * <p>契约：body {@code {oldPassword, newPassword}}——旧密码 PBKDF2 比对
 * （错 400），新密码 6-64 字符（教学系统口令强度下限，@Size 校验失败走全局
 * 400 + 字段明细）。</p>
 *
 * @author 20240395严浩睿
 */
public class PasswordChangeDTO {

    /** 旧密码（明文，比对后即弃） */
    @NotBlank(message = "旧密码不能为空")
    private String oldPassword;

    /** 新密码（6-64 字符） */
    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 64, message = "新密码长度必须在 6-64 个字符之间")
    private String newPassword;

    /**
     * 获取旧密码。
     *
     * @return 旧密码
     */
    public String getOldPassword() {
        return oldPassword;
    }

    /**
     * 设置旧密码。
     *
     * @param oldPassword 旧密码
     */
    public void setOldPassword(String oldPassword) {
        this.oldPassword = oldPassword;
    }

    /**
     * 获取新密码。
     *
     * @return 新密码
     */
    public String getNewPassword() {
        return newPassword;
    }

    /**
     * 设置新密码。
     *
     * @param newPassword 新密码
     */
    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }
}
