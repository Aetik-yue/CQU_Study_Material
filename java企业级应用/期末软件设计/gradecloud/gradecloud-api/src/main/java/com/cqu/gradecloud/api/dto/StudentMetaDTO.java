package com.cqu.gradecloud.api.dto;

/**
 * 学生主数据内部 DTO（academic -> score 跨库批量投影）。
 *
 * @author 20240395严浩睿
 */
public class StudentMetaDTO {
    private Long id;
    private String sno;
    private String name;
    private String major;
    private String adminClass;
    private Long userId;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getSno() { return sno; }
    public void setSno(String sno) { this.sno = sno; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }
    public String getAdminClass() { return adminClass; }
    public void setAdminClass(String adminClass) { this.adminClass = adminClass; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
}
