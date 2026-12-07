package com.cqu.gradecloud.biz.dto;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 教师分页查询参数（GET /api/teachers，M4）。
 *
 * <p>keyword 语义为工号/姓名模糊匹配；dept 学院精确过滤。</p>
 *
 * @author 20240395严浩睿
 */
public class TeacherPageQuery extends PageQuery {

    /** 学院精确过滤（null 不过滤） */
    private String dept;

    /**
     * 获取学院过滤值。
     *
     * @return 学院
     */
    public String getDept() {
        return dept;
    }

    /**
     * 设置学院过滤值。
     *
     * @param dept 学院
     */
    public void setDept(String dept) {
        this.dept = dept;
    }
}
