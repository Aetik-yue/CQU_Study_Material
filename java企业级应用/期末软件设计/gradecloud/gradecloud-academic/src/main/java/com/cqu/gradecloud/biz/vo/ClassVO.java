package com.cqu.gradecloud.biz.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.cqu.gradecloud.common.NumberRawSerializer;

import java.time.LocalDateTime;

/**
 * 教学班视图对象（GET /api/classes 列表与 /{id} 单查，M4）。
 *
 * <p>courseName/teacherName/enrolledCount 为 Service 层批量组装的展示性关联字段
 * （implement.md M4：教学班列表展示"课程/教师/人数/容量"关联列，
 * 禁止前端循环请求）；enrolledCount 为已选人数（biz_score 行数，含草稿行），
 * 人数类计数字段按附录A 坑 25 标注 NumberRawSerializer 保持 JSON 数值。</p>
 *
 * @author 20240395严浩睿
 */
public class ClassVO {

    /** 教学班 id（Long 全局序列化为字符串） */
    private Long id;

    /** 教学班编号（唯一） */
    private String classNo;

    /** 教学班名称 */
    private String name;

    /** 课程 id */
    private Long courseId;

    /** 课程名称（批量组装） */
    private String courseName;

    /** 授课教师 id */
    private Long teacherId;

    /** 授课教师姓名（批量组装） */
    private String teacherName;

    /** 学期 */
    private String term;

    /** 容量 */
    private Integer capacity;

    /** 状态：1 开课中 0 已结课 */
    private Integer status;

    /** 已选人数（biz_score 行数含草稿；计数字段，坑 25：NumberRawSerializer 保持数值） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long enrolledCount;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /**
     * 获取教学班 id。
     *
     * @return 教学班 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置教学班 id。
     *
     * @param id 教学班 id
     */
    public void setId(Long id) {
        this.id = id;
    }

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
     * 获取课程名称。
     *
     * @return 课程名称
     */
    public String getCourseName() {
        return courseName;
    }

    /**
     * 设置课程名称。
     *
     * @param courseName 课程名称
     */
    public void setCourseName(String courseName) {
        this.courseName = courseName;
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
     * 获取授课教师姓名。
     *
     * @return 教师姓名
     */
    public String getTeacherName() {
        return teacherName;
    }

    /**
     * 设置授课教师姓名。
     *
     * @param teacherName 教师姓名
     */
    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName;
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

    /**
     * 获取已选人数。
     *
     * @return 已选人数
     */
    public Long getEnrolledCount() {
        return enrolledCount;
    }

    /**
     * 设置已选人数。
     *
     * @param enrolledCount 已选人数
     */
    public void setEnrolledCount(Long enrolledCount) {
        this.enrolledCount = enrolledCount;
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
