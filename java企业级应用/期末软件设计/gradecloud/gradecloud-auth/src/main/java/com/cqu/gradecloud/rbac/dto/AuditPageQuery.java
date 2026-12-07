package com.cqu.gradecloud.rbac.dto;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 审计日志分页查询参数（GET /api/rbac/audits，M3；评审整改 B6 与
 * RolePageQuery/TaskPageQuery 等命名统一）。
 *
 * <p>多条件过滤：module 模糊、username 模糊、result 精确（1 成功 0 失败）、
 * from/to 时间段（支持 yyyy-MM-dd 与 yyyy-MM-dd HH:mm:ss 两种格式）；
 * preset 为预设快捷时段（today/yesterday/week），给定时覆盖 from/to。</p>
 *
 * @author 20240395严浩睿
 */
public class AuditPageQuery extends PageQuery {

    /** 业务模块过滤（模糊匹配，如 rbac/biz/auth） */
    private String module;

    /** 操作用户名过滤（模糊匹配，审计表 username 冗余列） */
    private String username;

    /** 结果过滤：1 成功 0 失败（null 不过滤，非法值由 Service 校验） */
    private Integer result;

    /** 预设快捷时段：today / yesterday / week（可选） */
    private String preset;

    /** 时间段起点（yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss，含端点） */
    private String from;

    /** 时间段终点（yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss，日期格式按当天 24 点前含端点） */
    private String to;

    /**
     * 获取模块过滤值。
     *
     * @return 模块名（可为 null）
     */
    public String getModule() {
        return module;
    }

    /**
     * 设置模块过滤值。
     *
     * @param module 模块名
     */
    public void setModule(String module) {
        this.module = module;
    }

    /**
     * 获取用户名过滤值。
     *
     * @return 用户名（可为 null）
     */
    public String getUsername() {
        return username;
    }

    /**
     * 设置用户名过滤值。
     *
     * @param username 用户名
     */
    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * 获取结果过滤值。
     *
     * @return 1/0 或 null
     */
    public Integer getResult() {
        return result;
    }

    /**
     * 设置结果过滤值。
     *
     * @param result 结果过滤值
     */
    public void setResult(Integer result) {
        this.result = result;
    }

    /**
     * 获取预设时段名。
     *
     * @return today/yesterday/week 或 null
     */
    public String getPreset() {
        return preset;
    }

    /**
     * 设置预设时段名。
     *
     * @param preset 预设时段名
     */
    public void setPreset(String preset) {
        this.preset = preset;
    }

    /**
     * 获取时间段起点。
     *
     * @return 起点时间字符串
     */
    public String getFrom() {
        return from;
    }

    /**
     * 设置时间段起点。
     *
     * @param from 起点时间字符串
     */
    public void setFrom(String from) {
        this.from = from;
    }

    /**
     * 获取时间段终点。
     *
     * @return 终点时间字符串
     */
    public String getTo() {
        return to;
    }

    /**
     * 设置时间段终点。
     *
     * @param to 终点时间字符串
     */
    public void setTo(String to) {
        this.to = to;
    }
}
