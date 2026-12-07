package com.cqu.gradecloud.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 学生修改请求体（PUT /api/students/{id}，M4）。
 *
 * <p>不含账号绑定与密码字段——账号绑定仅创建时可选建立，
 * 重置密码走 PUT /api/students/{id}/password。</p>
 *
 * @author 20240395严浩睿
 */
public class StudentUpdateDTO {

    /** 学号（唯一性校验排除自身） */
    @NotBlank(message = "学号不能为空")
    @Size(max = 20, message = "学号最长 20 字符")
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

    /** 行政班（可选） */
    @Size(max = 20, message = "行政班最长 20 字符")
    private String adminClass;

    /** 手机号（可选） */
    @Size(max = 20, message = "手机号最长 20 字符")
    private String phone;

    /** 状态：1 在册 0 注销（Service 校验取值） */
    private Integer status;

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
}
