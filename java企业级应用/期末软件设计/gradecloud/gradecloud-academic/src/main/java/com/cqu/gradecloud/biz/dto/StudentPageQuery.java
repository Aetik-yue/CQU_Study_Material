package com.cqu.gradecloud.biz.dto;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 学生分页查询参数（GET /api/students，M4）。
 *
 * <p>keyword 继承自基类，语义为学号/姓名模糊匹配；adminClass 行政班精确过滤；
 * status 状态精确过滤。</p>
 *
 * @author 20240395严浩睿
 */
public class StudentPageQuery extends PageQuery {

    /** 行政班精确过滤（如 计算机2401，null 不过滤） */
    private String adminClass;

    /** 状态精确过滤：1 在册 0 注销（null 不过滤） */
    private Integer status;

    /**
     * 获取行政班过滤值。
     *
     * @return 行政班
     */
    public String getAdminClass() {
        return adminClass;
    }

    /**
     * 设置行政班过滤值。
     *
     * @param adminClass 行政班
     */
    public void setAdminClass(String adminClass) {
        this.adminClass = adminClass;
    }

    /**
     * 获取状态过滤值。
     *
     * @return 1/0 或 null
     */
    public Integer getStatus() {
        return status;
    }

    /**
     * 设置状态过滤值。
     *
     * @param status 状态
     */
    public void setStatus(Integer status) {
        this.status = status;
    }
}
