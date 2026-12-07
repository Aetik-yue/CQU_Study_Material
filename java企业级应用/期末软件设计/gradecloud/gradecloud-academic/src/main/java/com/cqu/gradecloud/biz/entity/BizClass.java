package com.cqu.gradecloud.biz.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 教学班实体（对应表 biz_class）。
 *
 * <p>一门课 x 一位教师 x 一个学期 = 一个教学班（选课与成绩的挂载单元）。
 * class_no 唯一；term 学期格式如 2024-2025-1；capacity 为选课人数上限；
 * status：1 开课中 0 已结课（退课仅限未发布成绩的班级，见 M4）。
 * 该表只有创建时间。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("biz_class")
public class BizClass {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 教学班编号，唯一，如 CL240101 */
    private String classNo;

    /** 教学班名称，如 数据结构-01班 */
    private String name;

    /** 课程 id，逻辑外键 biz_course.id */
    private Long courseId;

    /** 授课教师 id，逻辑外键 biz_teacher.id */
    private Long teacherId;

    /** 学期，如 2024-2025-1 */
    private String term;

    /** 容量（选课人数上限） */
    private Integer capacity;

    /** 状态：1 开课中 0 已结课 */
    private Integer status;

    /** 创建时间（插入时自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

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
     * @return 授课教师 id
     */
    public Long getTeacherId() {
        return teacherId;
    }

    /**
     * 设置授课教师 id。
     *
     * @param teacherId 授课教师 id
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
     * @param status 1 开课中 0 已结课
     */
    public void setStatus(Integer status) {
        this.status = status;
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
