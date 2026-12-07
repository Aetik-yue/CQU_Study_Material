package com.cqu.gradecloud.biz.warn;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 预警分页查询参数（GET /api/warnings，M7.1 契约：分页 + level/type/status 过滤）。
 *
 * <p>继承 {@link PageQuery}（page/size/keyword 三件套，含 size 上限钳制）；
 * 三个过滤字段均可空（空 = 不限）：level（HIGH/MID/LOW）、type（warningType：
 * COURSE_FAIL/GPA_LOW）、status（NEW/READ/RESOLVED）。</p>
 *
 * <p>数据权限（TEACHER 仅任教班 / ADMIN 全部）在 Service 内按登录态强制，
 * 不接受任何班级/用户标识参数。</p>
 *
 * @author 20240395严浩睿
 */
public class WarningPageQuery extends PageQuery {

    /** 预警级别过滤（HIGH / MID / LOW，空不限） */
    private String level;

    /** 预警类型过滤（COURSE_FAIL / GPA_LOW，空不限） */
    private String type;

    /** 处理状态过滤（NEW / READ / RESOLVED，空不限） */
    private String status;

    /**
     * 获取级别过滤条件。
     *
     * @return 级别；空表示不限
     */
    public String getLevel() {
        return level;
    }

    /**
     * 设置级别过滤条件。
     *
     * @param level 级别
     */
    public void setLevel(String level) {
        this.level = level;
    }

    /**
     * 获取类型过滤条件。
     *
     * @return 类型；空表示不限
     */
    public String getType() {
        return type;
    }

    /**
     * 设置类型过滤条件。
     *
     * @param type 类型
     */
    public void setType(String type) {
        this.type = type;
    }

    /**
     * 获取状态过滤条件。
     *
     * @return 状态；空表示不限
     */
    public String getStatus() {
        return status;
    }

    /**
     * 设置状态过滤条件。
     *
     * @param status 状态
     */
    public void setStatus(String status) {
        this.status = status;
    }
}
