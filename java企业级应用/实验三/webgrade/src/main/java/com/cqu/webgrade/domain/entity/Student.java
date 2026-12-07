package com.cqu.webgrade.domain.entity;

/**
 * 学生实体（biz_student）：实验一 Student 模型落库版。
 */
public class Student extends BaseEntity {

    private String sno;
    private String name;
    private String gender;
    private String major;
    private String adminClass;
    private String phone;
    private Integer status;
    /** 绑定的登录账号 id（可空） */
    private Long userId;

    public String getSno() { return sno; }
    public void setSno(String sno) { this.sno = sno; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }
    public String getAdminClass() { return adminClass; }
    public void setAdminClass(String adminClass) { this.adminClass = adminClass; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
}
