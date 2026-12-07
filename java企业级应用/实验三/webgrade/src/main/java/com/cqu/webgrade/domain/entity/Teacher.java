package com.cqu.webgrade.domain.entity;

/**
 * 教师实体（biz_teacher）：实验一 Teacher 模型落库版。
 */
public class Teacher extends BaseEntity {

    private String tno;
    private String name;
    private String title;
    private String dept;
    private Integer status;
    /** 绑定的登录账号 id（可空） */
    private Long userId;

    public String getTno() { return tno; }
    public void setTno(String tno) { this.tno = tno; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDept() { return dept; }
    public void setDept(String dept) { this.dept = dept; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
}
