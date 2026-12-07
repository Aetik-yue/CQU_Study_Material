package com.cqu.gradecloud.biz.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.cqu.gradecloud.common.NumberRawSerializer;

/**
 * 学生可选教学班卡片视图对象（GET /api/selects/available，评审整改 A2）。
 *
 * <p>字段口径与前端 gradeboot-ui/src/views/biz/selects/index.vue 学生卡片
 * 消费字段逐一对齐：id/classNo/name/courseName/teacherName/term/capacity/
 * enrolledCount（余量 = capacity - enrolledCount 由前端计算展示）。</p>
 *
 * <p>本端点仅 STUDENT 语义（学生选课页数据源，plan §5.1 /api/selects 可见角色
 * ADMIN、STUDENT(本人)——教师/管理员无"本人可选课"语义，Service 内强制
 * 学生档案绑定，非学生角色 403）。</p>
 *
 * @author 20240395严浩睿
 */
public class AvailableClassVO {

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

    /** 已选人数（biz_score 行数含草稿；计数字段，坑 25：NumberRawSerializer 保持数值） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long enrolledCount;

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
}
