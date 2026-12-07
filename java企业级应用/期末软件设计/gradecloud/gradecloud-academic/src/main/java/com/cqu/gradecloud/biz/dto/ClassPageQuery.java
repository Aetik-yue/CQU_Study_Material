package com.cqu.gradecloud.biz.dto;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 教学班分页查询参数（GET /api/classes，M4；评审整改 B6 与
 * StudentPageQuery/TeacherPageQuery 等命名统一）。
 *
 * <p>keyword 对 classNo/name 模糊匹配；term 精确过滤；status 精确过滤。
 * 数据权限（TEACHER 仅本人任教班）在 Service 内按 dataScope 强制追加，
 * 不由查询参数控制。</p>
 *
 * @author 20240395严浩睿
 */
public class ClassPageQuery extends PageQuery {

    /** 学期精确过滤（null 不过滤） */
    private String term;

    /** 状态过滤：1 开课中 0 已结课（null 不过滤） */
    private Integer status;

    /**
     * 获取学期过滤值。
     *
     * @return 学期
     */
    public String getTerm() {
        return term;
    }

    /**
     * 设置学期过滤值。
     *
     * @param term 学期
     */
    public void setTerm(String term) {
        this.term = term;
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
