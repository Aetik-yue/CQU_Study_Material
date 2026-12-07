package com.cqu.gradecloud.biz.vo;

import java.time.LocalDateTime;

/**
 * 学生视图对象（GET /api/students，M4）。
 *
 * <p>username 为绑定登录账号名（Service 批量组装，未绑定为 null）；
 * 教学环境学号在 2^53 内，但 id 仍按全局 Long-&gt;String 契约序列化。</p>
 *
 * @author 20240395严浩睿
 */
public class StudentVO {

    /** 学生 id（Long 全局序列化为字符串） */
    private Long id;

    /** 学号（唯一） */
    private String sno;

    /** 姓名 */
    private String name;

    /** 性别：1 男 0 女 */
    private Integer gender;

    /** 专业 */
    private String major;

    /** 行政班 */
    private String adminClass;

    /** 手机号 */
    private String phone;

    /** 状态：1 在册 0 注销 */
    private Integer status;

    /** 绑定账号 id（未绑定 null） */
    private Long userId;

    /** 绑定账号名（Service 组装，未绑定 null） */
    private String username;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /**
     * 获取学生 id。
     *
     * @return 学生 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置学生 id。
     *
     * @param id 学生 id
     */
    public void setId(Long id) {
        this.id = id;
    }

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
     * 获取绑定账号 id。
     *
     * @return 账号 id
     */
    public Long getUserId() {
        return userId;
    }

    /**
     * 设置绑定账号 id。
     *
     * @param userId 账号 id
     */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

    /**
     * 获取绑定账号名。
     *
     * @return 账号名
     */
    public String getUsername() {
        return username;
    }

    /**
     * 设置绑定账号名。
     *
     * @param username 账号名
     */
    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * 获取创建时间。
     *
     * @return 创建时间
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置创建时间。
     *
     * @param createdAt 创建时间
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
