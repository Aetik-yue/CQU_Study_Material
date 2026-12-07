package com.cqu.gradecloud.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 教师新增请求体（POST /api/teachers，M4）。
 *
 * <p>tno 工号唯一（重复 409）；bindUsername/bindPassword 可选——成对提供时
 * Service 在同一事务内创建 TEACHER 登录账号并回填 biz_teacher.user_id
 * （与学生绑定账号同构）。</p>
 *
 * @author 20240395严浩睿
 */
public class TeacherSaveDTO {

    /** 工号：4-20 位字母/数字，唯一 */
    @NotBlank(message = "工号不能为空")
    @Pattern(regexp = "[A-Za-z0-9]{4,20}", message = "工号须为 4-20 位字母/数字")
    private String tno;

    /** 姓名 */
    @NotBlank(message = "姓名不能为空")
    @Size(max = 50, message = "姓名最长 50 字符")
    private String name;

    /** 职称（可选，如 副教授/讲师） */
    @Size(max = 30, message = "职称最长 30 字符")
    private String title;

    /** 所属学院（可选） */
    @Size(max = 50, message = "学院最长 50 字符")
    private String dept;

    /** 同时绑定的登录账号名（可选；与 bindPassword 成对出现） */
    @Pattern(regexp = "[a-zA-Z0-9_]{3,32}", message = "账号名须为 3-32 位字母/数字/下划线")
    private String bindUsername;

    /** 同时绑定的登录账号密码（6-64 位） */
    @Size(min = 6, max = 64, message = "密码长度须为 6-64 位")
    private String bindPassword;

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
