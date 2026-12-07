package com.cqu.gradecloud.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 教师修改请求体（PUT /api/teachers/{id}，M4）。
 *
 * @author 20240395严浩睿
 */
public class TeacherUpdateDTO {

    /** 工号（唯一性校验排除自身） */
    @NotBlank(message = "工号不能为空")
    @Size(max = 20, message = "工号最长 20 字符")
    private String tno;

    /** 姓名 */
    @NotBlank(message = "姓名不能为空")
    @Size(max = 50, message = "姓名最长 50 字符")
    private String name;

    /** 职称（可选） */
    @Size(max = 30, message = "职称最长 30 字符")
    private String title;

    /** 所属学院（可选） */
    @Size(max = 50, message = "学院最长 50 字符")
    private String dept;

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
}
