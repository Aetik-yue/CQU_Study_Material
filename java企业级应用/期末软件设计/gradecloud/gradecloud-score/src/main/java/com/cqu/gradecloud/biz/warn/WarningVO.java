package com.cqu.gradecloud.biz.warn;

import java.time.LocalDateTime;

/**
 * 学业预警视图对象（GET /api/warnings 列表元素 / GET /api/my/warnings，M7.1 契约字段）。
 *
 * <p>契约：{@code {id, studentId, studentName, sno, className, courseName, warningType,
 * level, content, status, handledAt, createdAt}}——studentName/sno 来自 biz_student
 * （Service 批量组装，M4"VO 组装禁止前端循环请求"口径）；className/courseName 对
 * GPA_LOW 预警为 null（其 class_id/course_id 恒 NULL）；warningType：COURSE_FAIL
 * 单科不及格 / GPA_LOW 绩点过低；level：HIGH / MID / LOW；status：NEW 未处理 /
 * READ 已读 / RESOLVED 已解决；handledAt 未处理为 null。</p>
 *
 * <p>id/studentId 是 Long（全局序列化为字符串，防 JS 精度丢失）。</p>
 *
 * @author 20240395严浩睿
 */
public class WarningVO {

    /** 预警主键（Long 全局序列化为字符串） */
    private Long id;

    /** 学生档案 id（biz_student.id） */
    private Long studentId;

    /** 学生姓名（biz_student.name） */
    private String studentName;

    /** 学号（biz_student.sno） */
    private String sno;

    /** 教学班名（GPA_LOW 为 null） */
    private String className;

    /** 课程名（GPA_LOW 为 null） */
    private String courseName;

    /** 预警类型：COURSE_FAIL / GPA_LOW */
    private String warningType;

    /** 预警级别：HIGH / MID / LOW */
    private String level;

    /** 预警说明 */
    private String content;

    /** 处理状态：NEW / READ / RESOLVED */
    private String status;

    /** 处理时间（status 流转为 READ/RESOLVED 的时刻，未处理为 null） */
    private LocalDateTime handledAt;

    /** 生成时间 */
    private LocalDateTime createdAt;

    /**
     * 获取预警主键。
     *
     * @return 主键 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置预警主键。
     *
     * @param id 主键 id
     */
    public void setId(Long id) {
        this.id = id;
    }

    /**
     * 获取学生档案 id。
     *
     * @return 学生档案 id
     */
    public Long getStudentId() {
        return studentId;
    }

    /**
     * 设置学生档案 id。
     *
     * @param studentId 学生档案 id
     */
    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    /**
     * 获取学生姓名。
     *
     * @return 学生姓名
     */
    public String getStudentName() {
        return studentName;
    }

    /**
     * 设置学生姓名。
     *
     * @param studentName 学生姓名
     */
    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    /**
     * 获取学号。
     *
     * @return 学号
     */
    public String getSno() {
        return sno;
    }

    /**
     * 设置学号。
     *
     * @param sno 学号
     */
    public void setSno(String sno) {
        this.sno = sno;
    }

    /**
     * 获取教学班名。
     *
     * @return 教学班名（GPA_LOW 为 null）
     */
    public String getClassName() {
        return className;
    }

    /**
     * 设置教学班名。
     *
     * @param className 教学班名
     */
    public void setClassName(String className) {
        this.className = className;
    }

    /**
     * 获取课程名。
     *
     * @return 课程名（GPA_LOW 为 null）
     */
    public String getCourseName() {
        return courseName;
    }

    /**
     * 设置课程名。
     *
     * @param courseName 课程名
     */
    public void setCourseName(String courseName) {
        this.courseName = courseName;
    }

    /**
     * 获取预警类型。
     *
     * @return COURSE_FAIL / GPA_LOW
     */
    public String getWarningType() {
        return warningType;
    }

    /**
     * 设置预警类型。
     *
     * @param warningType 预警类型
     */
    public void setWarningType(String warningType) {
        this.warningType = warningType;
    }

    /**
     * 获取预警级别。
     *
     * @return HIGH / MID / LOW
     */
    public String getLevel() {
        return level;
    }

    /**
     * 设置预警级别。
     *
     * @param level 预警级别
     */
    public void setLevel(String level) {
        this.level = level;
    }

    /**
     * 获取预警说明。
     *
     * @return 预警说明
     */
    public String getContent() {
        return content;
    }

    /**
     * 设置预警说明。
     *
     * @param content 预警说明
     */
    public void setContent(String content) {
        this.content = content;
    }

    /**
     * 获取处理状态。
     *
     * @return NEW / READ / RESOLVED
     */
    public String getStatus() {
        return status;
    }

    /**
     * 设置处理状态。
     *
     * @param status 处理状态
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * 获取处理时间。
     *
     * @return 处理时间；未处理为 null
     */
    public LocalDateTime getHandledAt() {
        return handledAt;
    }

    /**
     * 设置处理时间。
     *
     * @param handledAt 处理时间
     */
    public void setHandledAt(LocalDateTime handledAt) {
        this.handledAt = handledAt;
    }

    /**
     * 获取生成时间。
     *
     * @return 生成时间
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置生成时间。
     *
     * @param createdAt 生成时间
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
