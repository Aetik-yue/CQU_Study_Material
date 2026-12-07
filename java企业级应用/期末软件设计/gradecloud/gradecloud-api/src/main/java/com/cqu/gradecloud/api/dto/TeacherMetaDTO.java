package com.cqu.gradecloud.api.dto;

/**
 * 教师主数据内部 DTO（academic -> score）。
 *
 * @author 20240395严浩睿
 */
public class TeacherMetaDTO {
    private Long id;
    private String tno;
    private String name;
    private String title;
    private String dept;
    private Long userId;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTno() { return tno; }
    public void setTno(String tno) { this.tno = tno; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDept() { return dept; }
    public void setDept(String dept) { this.dept = dept; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
}
