package com.cqu.gradecloud.biz.score.vo;

import com.cqu.gradecloud.common.NumberRawSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;

import java.math.BigDecimal;
import java.util.List;

/**
 * 行政班 GPA 排名 VO（GET /api/rank/gpa，M5.3 契约字段）。
 *
 * <p>契约：{adminClass, gpa, rank, totalCount, neighbors, publishedCourseCount}。
 * GPA = Sigma(绩点 x 学分) / Sigma(学分)（{@code GpaPolicy}，仅 status=1）；
 * 行政班 = 本人 biz_student.admin_class；neighbors = 排名前后各 1 人（脱敏）；
 * publishedCourseCount = 本人已发布成绩的课程数。</p>
 *
 * <p>权限口径（plan §5.1 特例）：URL /api/rank/gpa 映射 my:score 而非 rank:view
 * ——rank:view 仅 TEACHER/ADMIN，学生的本人 GPA 名次走 my:score（STUDENT 全量授码），
 * 防 URL 级越权。序列化口径（坑 25）：rank/totalCount/publishedCourseCount
 * 均为计数/名次字段，逐字段豁免全局 Long→字符串。</p>
 *
 * @author 20240395严浩睿
 */
public class GpaRankVO {

    /** 本人行政班名（biz_student.admin_class，如 计算机2401） */
    private String adminClass;

    /** 本人加权 GPA（2 位小数；仅 status=1 已发布成绩参与） */
    private BigDecimal gpa;

    /** 本人在行政班的 GPA 名次（并列同名次；名次字段豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long rank;

    /** 行政班参与排名总人数（计数字段豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long totalCount;

    /** 排名前后各 1 人（脱敏；边界名次时可能只有 1 个或 0 个元素） */
    private List<GpaNeighborVO> neighbors;

    /** 本人已发布成绩的课程数（计数字段豁免字符串化） */
    @JsonSerialize(using = NumberRawSerializer.class)
    private Long publishedCourseCount;

    /**
     * 获取行政班名。
     *
     * @return 行政班名
     */
    public String getAdminClass() {
        return adminClass;
    }

    /**
     * 设置行政班名。
     *
     * @param adminClass 行政班名
     */
    public void setAdminClass(String adminClass) {
        this.adminClass = adminClass;
    }

    /**
     * 获取本人 GPA。
     *
     * @return GPA
     */
    public BigDecimal getGpa() {
        return gpa;
    }

    /**
     * 设置本人 GPA。
     *
     * @param gpa GPA
     */
    public void setGpa(BigDecimal gpa) {
        this.gpa = gpa;
    }

    /**
     * 获取本人名次。
     *
     * @return 名次
     */
    public Long getRank() {
        return rank;
    }

    /**
     * 设置本人名次。
     *
     * @param rank 名次
     */
    public void setRank(Long rank) {
        this.rank = rank;
    }

    /**
     * 获取行政班参与排名总人数。
     *
     * @return 总人数
     */
    public Long getTotalCount() {
        return totalCount;
    }

    /**
     * 设置行政班参与排名总人数。
     *
     * @param totalCount 总人数
     */
    public void setTotalCount(Long totalCount) {
        this.totalCount = totalCount;
    }

    /**
     * 获取邻居列表。
     *
     * @return 前后各 1 人的脱敏邻居
     */
    public List<GpaNeighborVO> getNeighbors() {
        return neighbors;
    }

    /**
     * 设置邻居列表。
     *
     * @param neighbors 邻居列表
     */
    public void setNeighbors(List<GpaNeighborVO> neighbors) {
        this.neighbors = neighbors;
    }

    /**
     * 获取本人已发布课程数。
     *
     * @return 已发布课程数
     */
    public Long getPublishedCourseCount() {
        return publishedCourseCount;
    }

    /**
     * 设置本人已发布课程数。
     *
     * @param publishedCourseCount 已发布课程数
     */
    public void setPublishedCourseCount(Long publishedCourseCount) {
        this.publishedCourseCount = publishedCourseCount;
    }
}
