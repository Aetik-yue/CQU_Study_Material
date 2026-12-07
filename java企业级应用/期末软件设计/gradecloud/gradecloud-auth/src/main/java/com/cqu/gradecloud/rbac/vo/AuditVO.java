package com.cqu.gradecloud.rbac.vo;

import java.time.LocalDateTime;

/**
 * 审计日志视图对象（GET /api/rbac/audits，M3）。
 *
 * <p>errorMsg 为脱敏字段：Service 组装时截断至 200 字符
 * （导入失败明细等长文本避免撑爆列表行，完整内容在 sys_audit_log.error_msg）。</p>
 *
 * @author 20240395严浩睿
 */
public class AuditVO {

    /** 日志 id（Long 全局序列化为字符串） */
    private Long id;

    /** 操作用户 id（匿名事件为 null） */
    private Long userId;

    /** 操作用户登录名（冗余列） */
    private String username;

    /** 业务模块（auth/authz/rbac/biz/score/error ...） */
    private String module;

    /** 操作名（login/publish/user.create ...） */
    private String operation;

    /** 操作对象标识 */
    private String target;

    /** 结果：1 成功 0 失败 */
    private Integer result;

    /** 失败原因摘要（已截断至 200 字符；成功为 null） */
    private String errorMsg;

    /** 客户端 IP */
    private String ip;

    /** 耗时毫秒 */
    private Integer durationMs;

    /** 操作时间 */
    private LocalDateTime createdAt;

    /**
     * 获取日志 id。
     *
     * @return 日志 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置日志 id。
     *
     * @param id 日志 id
     */
    public void setId(Long id) {
        this.id = id;
    }

    /**
     * 获取操作用户 id。
     *
     * @return 用户 id
     */
    public Long getUserId() {
        return userId;
    }

    /**
     * 设置操作用户 id。
     *
     * @param userId 用户 id
     */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

    /**
     * 获取操作用户名。
     *
     * @return 用户名
     */
    public String getUsername() {
        return username;
    }

    /**
     * 设置操作用户名。
     *
     * @param username 用户名
     */
    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * 获取业务模块。
     *
     * @return 模块名
     */
    public String getModule() {
        return module;
    }

    /**
     * 设置业务模块。
     *
     * @param module 模块名
     */
    public void setModule(String module) {
        this.module = module;
    }

    /**
     * 获取操作名。
     *
     * @return 操作名
     */
    public String getOperation() {
        return operation;
    }

    /**
     * 设置操作名。
     *
     * @param operation 操作名
     */
    public void setOperation(String operation) {
        this.operation = operation;
    }

    /**
     * 获取操作对象标识。
     *
     * @return 操作对象标识
     */
    public String getTarget() {
        return target;
    }

    /**
     * 设置操作对象标识。
     *
     * @param target 操作对象标识
     */
    public void setTarget(String target) {
        this.target = target;
    }

    /**
     * 获取结果。
     *
     * @return 1 成功 0 失败
     */
    public Integer getResult() {
        return result;
    }

    /**
     * 设置结果。
     *
     * @param result 结果
     */
    public void setResult(Integer result) {
        this.result = result;
    }

    /**
     * 获取失败原因摘要（截断版）。
     *
     * @return 失败原因摘要
     */
    public String getErrorMsg() {
        return errorMsg;
    }

    /**
     * 设置失败原因摘要（截断版）。
     *
     * @param errorMsg 失败原因摘要
     */
    public void setErrorMsg(String errorMsg) {
        this.errorMsg = errorMsg;
    }

    /**
     * 获取客户端 IP。
     *
     * @return 客户端 IP
     */
    public String getIp() {
        return ip;
    }

    /**
     * 设置客户端 IP。
     *
     * @param ip 客户端 IP
     */
    public void setIp(String ip) {
        this.ip = ip;
    }

    /**
     * 获取耗时毫秒。
     *
     * @return 耗时毫秒
     */
    public Integer getDurationMs() {
        return durationMs;
    }

    /**
     * 设置耗时毫秒。
     *
     * @param durationMs 耗时毫秒
     */
    public void setDurationMs(Integer durationMs) {
        this.durationMs = durationMs;
    }

    /**
     * 获取操作时间。
     *
     * @return 操作时间
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置操作时间。
     *
     * @param createdAt 操作时间
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
