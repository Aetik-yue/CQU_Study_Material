package com.cqu.gradecloud.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 学生新增请求体（POST /api/students，M4）。
 *
 * <p>sno 学号唯一（重复 409）；bindUsername/bindPassword 可选——同时提供时
 * Service 在同一事务内创建 STUDENT 登录账号（sys_user + user_role）并回填
 * biz_student.user_id（implement.md M4：学生绑定账号）。</p>
 *
 * @author 20240395严浩睿
 */
public class StudentSaveDTO {

    /** 学号：4-20 位字母/数字，唯一 */
    @NotBlank(message = "学号不能为空")
    @Pattern(regexp = "[A-Za-z0-9]{4,20}", message = "学号须为 4-20 位字母/数字")
    private String sno;

    /** 姓名 */
    @NotBlank(message = "姓名不能为空")
    @Size(max = 50, message = "姓名最长 50 字符")
    private String name;

    /** 性别：1 男 0 女（Service 校验取值） */
    private Integer gender;

    /** 专业（可选） */
    @Size(max = 50, message = "专业最长 50 字符")
    private String major;

    /** 行政班（可选，如 计算机2401） */
    @Size(max = 20, message = "行政班最长 20 字符")
    private String adminClass;

    /** 手机号（可选） */
    @Size(max = 20, message = "手机号最长 20 字符")
    private String phone;

    /** 状态：1 在册 0 注销（缺省 1，Service 校验取值） */
    private Integer status;

    /** 同时绑定的登录账号名（可选；与 bindPassword 必须成对出现） */
    @Pattern(regexp = "[a-zA-Z0-9_]{3,32}", message = "账号名须为 3-32 位字母/数字/下划线")
    private String bindUsername;

    /** 同时绑定的登录账号密码（6-64 位，PBKDF2 编码落库） */
    @Size(min = 6, max = 64, message = "密码长度须为 6-64 位")
    private String bindPassword;

    /**
     * 获取学号。
     *
     * @return 学号
     */
    public String getSno() {
        return sno;
    }

    /**
     * 设置学号。
     *
     * @param sno 学号
     */
    public void setSno(String sno) {
        this.sno = sno;
    }

    /**
     * 获取姓名。
     *
     * @return 姓名
     */
    public String getName() {
        return name;
    }

    /**
     * 设置姓名。
     *
     * @param name 姓名
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 获取性别。
     *
     * @return 1 男 0 女
     */
    public Integer getGender() {
        return gender;
    }

    /**
     * 设置性别。
     *
     * @param gender 性别
     */
    public void setGender(Integer gender) {
        this.gender = gender;
    }

    /**
     * 获取专业。
     *
     * @return 专业
     */
    public String getMajor() {
        return major;
    }

    /**
     * 设置专业。
     *
     * @param major 专业
     */
    public void setMajor(String major) {
        this.major = major;
    }

    /**
     * 获取行政班。
     *
     * @return 行政班
     */
    public String getAdminClass() {
        return adminClass;
    }

    /**
     * 设置行政班。
     *
     * @param adminClass 行政班
     */
    public void setAdminClass(String adminClass) {
        this.adminClass = adminClass;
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
     * @return 1 在册 0 注销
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
     * 获取绑定账号名。
     *
     * @return 账号名（null 表示不绑定）
     */
    public String getBindUsername() {
        return bindUsername;
    }

    /**
     * 设置绑定账号名。
     *
     * @param bindUsername 账号名
     */
    public void setBindUsername(String bindUsername) {
        this.bindUsername = bindUsername;
    }

    /**
     * 获取绑定账号密码。
     *
     * @return 明文密码
     */
    public String getBindPassword() {
        return bindPassword;
    }

    /**
     * 设置绑定账号密码。
     *
     * @param bindPassword 明文密码
     */
    public void setBindPassword(String bindPassword) {
        this.bindPassword = bindPassword;
    }
}
