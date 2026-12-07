package com.cqu.gradecloud.biz.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 教师实体（对应表 biz_teacher）。
 *
 * <p>tno 工号唯一；title 职称（副教授/讲师等）；dept 所属学院；
 * user_id 为可选绑定的登录账号（教师 t001 种子数据已绑定账号 id=2）。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("biz_teacher")
public class BizTeacher {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 工号，唯一，如 T001 */
    private String tno;

    /** 姓名 */
    private String name;

    /** 职称，如 副教授/讲师 */
    private String title;

    /** 所属学院 */
    private String dept;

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
     * 获取工号。
     *
     * @return 工号
     */
    public String getTno() {
        return tno;
    }

    /**
     * 设置工号。
     *
     * @param tno 工号
     */
    public void setTno(String tno) {
        this.tno = tno;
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
     * 获取职称。
     *
     * @return 职称
     */
    public String getTitle() {
        return title;
    }

    /**
     * 设置职称。
     *
     * @param title 职称
     */
    public void setTitle(String title) {
        this.title = title;
    }

    /**
     * 获取所属学院。
     *
     * @return 所属学院
     */
    public String getDept() {
        return dept;
    }

    /**
     * 设置所属学院。
     *
     * @param dept 所属学院
     */
    public void setDept(String dept) {
        this.dept = dept;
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
