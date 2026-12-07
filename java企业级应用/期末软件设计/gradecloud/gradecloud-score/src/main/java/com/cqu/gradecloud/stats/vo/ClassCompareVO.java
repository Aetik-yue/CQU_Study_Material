package com.cqu.gradecloud.stats.vo;

import java.math.BigDecimal;
import java.util.List;

/**
 * 大屏班级对比行 VO（GET /api/stats/bigscreen，M5.4 契约字段）。
 *
 * <p>契约：{classId, className, courseName, teacherName, avg, passRate,
 * excellentRate, top10}——全部教学班的已发布成绩对比（无已发布成绩的班不出现，
 * Mapper INNER JOIN 口径）；top10 为该班总分前 10 学生。</p>
 *
 * <p>序列化口径：avg/passRate/excellentRate BigDecimal 数值（坑 13，
 * ECharts 直接渲染）；classId 主键保持全局字符串口径。</p>
 *
 * <p>本类同时作为 MyBatis @Select 的结果映射目标（top10 由 Service 回填）。</p>
 *
 * @author 20240395严浩睿
 */
public class ClassCompareVO {

    /** 教学班 id（Long 全局序列化为字符串） */
    private Long classId;

    /** 教学班名称 */
    private String className;

    /** 课程名称 */
    private String courseName;

    /** 授课教师姓名 */
    private String teacherName;

    /** 该班已发布成绩平均分 */
    private BigDecimal avg;

    /** 及格率（百分数两位小数） */
    private BigDecimal passRate;

    /** 优秀率（百分数两位小数） */
    private BigDecimal excellentRate;

    /** 总分 Top10 学生（Service 按 Mapper 行分组回填，每班最多 10 人） */
    private List<TopStudentVO> top10;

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
     * 获取教学班名称。
     *
     * @return 教学班名称
     */
    public String getClassName() {
        return className;
    }

    /**
     * 设置教学班名称。
     *
     * @param className 教学班名称
     */
    public void setClassName(String className) {
        this.className = className;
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
     * 获取平均分。
     *
     * @return 平均分
     */
    public BigDecimal getAvg() {
        return avg;
    }

    /**
     * 设置平均分。
     *
     * @param avg 平均分
     */
    public void setAvg(BigDecimal avg) {
        this.avg = avg;
    }

    /**
     * 获取及格率。
     *
     * @return 及格率
     */
    public BigDecimal getPassRate() {
        return passRate;
    }

    /**
     * 设置及格率。
     *
     * @param passRate 及格率
     */
    public void setPassRate(BigDecimal passRate) {
        this.passRate = passRate;
    }

    /**
     * 获取优秀率。
     *
     * @return 优秀率
     */
    public BigDecimal getExcellentRate() {
        return excellentRate;
    }

    /**
     * 设置优秀率。
     *
     * @param excellentRate 优秀率
     */
    public void setExcellentRate(BigDecimal excellentRate) {
        this.excellentRate = excellentRate;
    }

    /**
     * 获取 Top10 学生数组。
     *
     * @return Top10
     */
    public List<TopStudentVO> getTop10() {
        return top10;
    }

    /**
     * 设置 Top10 学生数组。
     *
     * @param top10 Top10
     */
    public void setTop10(List<TopStudentVO> top10) {
        this.top10 = top10;
    }
}
