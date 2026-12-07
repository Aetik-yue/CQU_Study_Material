package com.cqu.gradecloud.biz.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 教学班新增/修改请求体（POST/PUT /api/classes，M4）。
 *
 * <p>classNo 唯一（重复 409）；courseId/teacherId 必须存在（400）；
 * status：1 开课中 0 已结课（学生选课仅限开课中）。</p>
 *
 * @author 20240395严浩睿
 */
public class ClassSaveDTO {

    /** 教学班编号：2-20 位字母/数字，唯一 */
    @NotBlank(message = "教学班编号不能为空")
    @Size(max = 20, message = "教学班编号最长 20 字符")
    private String classNo;

    /** 教学班名称 */
    @NotBlank(message = "教学班名称不能为空")
    @Size(max = 50, message = "教学班名称最长 50 字符")
    private String name;

    /** 课程 id（必须存在） */
    @NotNull(message = "课程不能为空")
    private Long courseId;

    /** 授课教师 id（必须存在） */
    @NotNull(message = "授课教师不能为空")
    private Long teacherId;

    /** 学期（可选，如 2024-2025-1） */
    @Size(max = 20, message = "学期最长 20 字符")
    private String term;

    /** 容量（1-500） */
    @NotNull(message = "容量不能为空")
    @Min(value = 1, message = "容量最小 1")
    @Max(value = 500, message = "容量最大 500")
    private Integer capacity;

    /** 状态：1 开课中 0 已结课（缺省 1，Service 校验取值） */
    private Integer status;

    /**
     * 获取教学班编号。
     *
     * @return 教学班编号
     */
    public String getClassNo() {
        return classNo;
    }

    /**
     * 设置教学班编号。
     *
     * @param classNo 教学班编号
     */
    public void setClassNo(String classNo) {
        this.classNo = classNo;
    }

    /**
     * 获取教学班名称。
     *
     * @return 教学班名称
     */
    public String getName() {
        return name;
    }

    /**
     * 设置教学班名称。
     *
     * @param name 教学班名称
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 获取课程 id。
     *
     * @return 课程 id
     */
    public Long getCourseId() {
        return courseId;
    }

    /**
     * 设置课程 id。
     *
     * @param courseId 课程 id
     */
    public void setCourseId(Long courseId) {
        this.courseId = courseId;
    }

    /**
     * 获取授课教师 id。
     *
     * @return 教师 id
     */
    public Long getTeacherId() {
        return teacherId;
    }

    /**
     * 设置授课教师 id。
     *
     * @param teacherId 教师 id
     */
    public void setTeacherId(Long teacherId) {
        this.teacherId = teacherId;
    }

    /**
     * 获取学期。
     *
     * @return 学期
     */
    public String getTerm() {
        return term;
    }

    /**
     * 设置学期。
     *
     * @param term 学期
     */
    public void setTerm(String term) {
        this.term = term;
    }

    /**
     * 获取容量。
     *
     * @return 容量
     */
    public Integer getCapacity() {
        return capacity;
    }

    /**
     * 设置容量。
     *
     * @param capacity 容量
     */
    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    /**
     * 获取状态。
     *
     * @return 1 开课中 0 已结课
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
}
