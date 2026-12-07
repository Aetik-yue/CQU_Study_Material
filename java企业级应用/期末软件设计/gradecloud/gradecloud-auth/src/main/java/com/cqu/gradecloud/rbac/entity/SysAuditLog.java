package com.cqu.gradecloud.rbac.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 系统审计日志实体（对应表 sys_audit_log）。
 *
 * <p>审计通过 Spring Event 异步落库（event/AuditEventListener），
 * 不阻塞业务请求；业务写操作与鉴权失败均留痕。
 * username 冗余保存，防止用户删除后无法追溯。
 * result：1 成功 0 失败；该表只有创建时间（即操作时间）。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("sys_audit_log")
public class SysAuditLog {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作用户 id（匿名请求为 NULL） */
    private Long userId;

    /** 操作用户登录名（冗余） */
    private String username;

    /** 业务模块，如 score/rbac/biz */
    private String module;

    /** 操作名，如 publish/login */
    private String operation;

    /** 操作对象标识，如 classId=1 */
    private String target;

    /** 结果：1 成功 0 失败 */
    private Integer result;

    /** 失败原因摘要 */
    private String errorMsg;

    /** 客户端 IP（兼容 IPv6 的 45 长度） */
    private String ip;

    /** 耗时（毫秒） */
    private Integer durationMs;

    /** 操作时间（插入时自动填充） */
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
     * 获取操作用户登录名。
     *
     * @return 登录名
     */
    public String getUsername() {
        return username;
    }

    /**
     * 设置操作用户登录名。
     *
     * @param username 登录名
     */
    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * 获取业务模块。
     *
     * @return 业务模块
     */
    public String getModule() {
        return module;
    }

    /**
     * 设置业务模块。
     *
     * @param module 业务模块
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
     * @param result 1 成功 0 失败
     */
    public void setResult(Integer result) {
        this.result = result;
    }

    /**
     * 获取失败原因摘要。
     *
     * @return 失败原因
     */
    public String getErrorMsg() {
        return errorMsg;
    }

    /**
     * 设置失败原因摘要。
     *
     * @param errorMsg 失败原因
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
     * 获取耗时毫秒数。
     *
     * @return 耗时（毫秒）
     */
    public Integer getDurationMs() {
        return durationMs;
    }

    /**
     * 设置耗时毫秒数。
     *
     * @param durationMs 耗时（毫秒）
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
