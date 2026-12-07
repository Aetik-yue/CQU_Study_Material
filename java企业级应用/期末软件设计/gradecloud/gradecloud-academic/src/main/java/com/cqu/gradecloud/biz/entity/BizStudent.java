package com.cqu.gradecloud.biz.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 学生实体（对应表 biz_student）。
 *
 * <p>sno 学号唯一；admin_class 为行政班（如 计算机2401）；
 * user_id 为可选绑定的登录账号（M4 支持新增学生时同步建 STUDENT 账号并回填）。
 * gender：1 男 0 女；status：1 在册 0 注销。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("biz_student")
public class BizStudent {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学号，唯一，如 2024039501 */
    private String sno;

    /** 姓名 */
    private String name;

    /** 性别：1 男 0 女 */
    private Integer gender;

    /** 专业 */
    private String major;

    /** 行政班，如 计算机2401 */
    private String adminClass;

    /** 手机号 */
    private String phone;

    /** 状态：1 在册 0 注销 */
    private Integer status;

    /** 绑定的登录账号 id，逻辑外键 sys_user.id，未绑定则为 NULL */
    private Long userId;

    /** 创建时间（插入时自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 更新时间（插入/更新时自动填充） */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /**
     * 获取主键。
     *
     * @return 主键 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置主键。
     *
     * @param id 主键 id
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
     * @param gender 1 男 0 女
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
     * @param status 1 在册 0 注销
     */
    public void setStatus(Integer status) {
        this.status = status;
    }

    /**
     * 获取绑定账号 id。
     *
     * @return 绑定的 sys_user.id，未绑定返回 null
     */
    public Long getUserId() {
        return userId;
    }

    /**
     * 设置绑定账号 id。
     *
     * @param userId 绑定的 sys_user.id
     */
    public void setUserId(Long userId) {
        this.userId = userId;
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

    /**
     * 获取更新时间。
     *
     * @return 更新时间
     */
    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    /**
     * 设置更新时间。
     *
     * @param updatedAt 更新时间
     */
    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
