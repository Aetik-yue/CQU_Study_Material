package com.cqu.gradecloud.biz.vo;

import java.time.LocalDateTime;

/**
 * 教师视图对象（GET /api/teachers，M4）。
 *
 * @author 20240395严浩睿
 */
public class TeacherVO {

    /** 教师 id（Long 全局序列化为字符串） */
    private Long id;

    /** 工号（唯一） */
    private String tno;

    /** 姓名 */
    private String name;

    /** 职称 */
    private String title;

    /** 所属学院 */
    private String dept;

    /** 绑定账号 id（未绑定 null） */
    private Long userId;

    /** 绑定账号名（Service 组装，未绑定 null） */
    private String username;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /**
     * 获取教师 id。
     *
     * @return 教师 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置教师 id。
     *
     * @param id 教师 id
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
     * @return 学院
     */
    public String getDept() {
        return dept;
    }

    /**
     * 设置所属学院。
     *
     * @param dept 学院
     */
    public void setDept(String dept) {
        this.dept = dept;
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
