package com.cqu.gradecloud.biz.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * 课程新增/修改请求体（POST/PUT /api/courses，M4）。
 *
 * <p>cno 课程编号唯一（重复 409）；course_type 取值 REQUIRED 必修 / ELECTIVE 选修 /
 * EXPERIMENT 实验（Service 校验，决定 M5 成绩权重策略）。</p>
 *
 * @author 20240395严浩睿
 */
public class CourseSaveDTO {

    /** 课程编号：4-20 位字母/数字（与 sno/tno 风格对齐，评审整改 C3），唯一 */
    @NotBlank(message = "课程编号不能为空")
    @Pattern(regexp = "[A-Za-z0-9]{4,20}", message = "课程编号须为 4-20 位字母/数字")
    private String cno;

    /** 课程名称 */
    @NotBlank(message = "课程名称不能为空")
    @Size(max = 50, message = "课程名称最长 50 字符")
    private String name;

    /** 学分 0.5-10.0（教学示例口径，与校验注解一致，评审整改 C3；GPA 加权计算依据） */
    @NotNull(message = "学分不能为空")
    @DecimalMin(value = "0.5", message = "学分最小 0.5")
    @DecimalMax(value = "10.0", message = "学分最大 10.0")
    private BigDecimal credit;

    /** 学时（8-200） */
    @NotNull(message = "学时不能为空")
    @Min(value = 8, message = "学时最小 8")
    @Max(value = 200, message = "学时最大 200")
    private Integer hours;

    /** 课程类型：REQUIRED 必修 / ELECTIVE 选修 / EXPERIMENT 实验 */
    @NotBlank(message = "课程类型不能为空")
    private String courseType;

    /**
     * 获取课程编号。
     *
     * @return 课程编号
     */
    public String getCno() {
        return cno;
    }

    /**
     * 设置课程编号。
     *
     * @param cno 课程编号
     */
    public void setCno(String cno) {
        this.cno = cno;
    }

    /**
     * 获取课程名称。
     *
     * @return 课程名称
     */
    public String getName() {
        return name;
    }

    /**
     * 设置课程名称。
     *
     * @param name 课程名称
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 获取学分。
     *
     * @return 学分
     */
    public BigDecimal getCredit() {
        return credit;
    }

    /**
     * 设置学分。
     *
     * @param credit 学分
     */
    public void setCredit(BigDecimal credit) {
        this.credit = credit;
    }

    /**
     * 获取学时。
     *
     * @return 学时
     */
    public Integer getHours() {
        return hours;
    }

    /**
     * 设置学时。
     *
     * @param hours 学时
     */
    public void setHours(Integer hours) {
        this.hours = hours;
    }

    /**
     * 获取课程类型。
     *
     * @return REQUIRED/ELECTIVE/EXPERIMENT
     */
    public String getCourseType() {
        return courseType;
    }

    /**
     * 设置课程类型。
     *
     * @param courseType 课程类型
     */
    public void setCourseType(String courseType) {
        this.courseType = courseType;
    }
}
