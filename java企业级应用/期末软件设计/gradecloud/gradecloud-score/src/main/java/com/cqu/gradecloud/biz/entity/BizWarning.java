package com.cqu.gradecloud.biz.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 学业预警实体（对应表 biz_warning）。
 *
 * <p>由成绩发布事件触发 WarningEvaluator 异步生成快照（同人同类型未解决则更新），
 * 并推送站内通知。分包口径：biz_* 业务域实体归 biz/entity（本类），
 * sys_* 平台域实体归 rbac/entity。warning_type：COURSE_FAIL 单科不及格 /
 * GPA_LOW 绩点过低；level：HIGH / MID / LOW；status：NEW 未处理 / READ 已读 /
 * RESOLVED 已解决，handled_at 记录状态流转时间（未处理为 NULL）。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("biz_warning")
public class BizWarning {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学生 id，逻辑外键 biz_student.id */
    private Long studentId;

    /** 教学班 id（单科不及格预警时有值） */
    private Long classId;

    /** 课程 id（单科不及格预警时有值） */
    private Long courseId;

    /** 预警类型：COURSE_FAIL 单科不及格 / GPA_LOW 绩点过低 */
    private String warningType;

    /** 预警级别：HIGH / MID / LOW */
    private String level;

    /** 预警说明 */
    private String content;

    /** 处理状态：NEW 未处理 / READ 已读 / RESOLVED 已解决 */
    private String status;

    /** 处理时间（status 流转为 READ/RESOLVED 时的状态流转时间，未处理为 NULL） */
    private LocalDateTime handledAt;

    /** 生成时间（插入时自动填充） */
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
     * 获取学生 id。
     *
     * @return 学生 id
     */
    public Long getStudentId() {
        return studentId;
    }

    /**
     * 设置学生 id。
     *
     * @param studentId 学生 id
     */
    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    /**
     * 获取教学班 id。
     *
     * @return 教学班 id
     */
    public Long getClassId() {
        return classId;
    }

    /**
     * 设置教学班 id。
     *
     * @param classId 教学班 id
     */
    public void setClassId(Long classId) {
        this.classId = classId;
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
     * @param warningType COURSE_FAIL / GPA_LOW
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
     * @param level HIGH / MID / LOW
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
     * @param status NEW / READ / RESOLVED
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * 获取处理时间。
     *
     * @return 处理时间，未处理为 null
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
