package com.cqu.webgrade.domain.entity;

import java.time.LocalDateTime;

/**
 * 审计日志实体（sys_audit_log）：实验二 AuditLog 模型迁移。
 * <p>
 * 两个来源：PerformanceFilter 记页面访问耗时；动态代理切面记业务写操作。
 */
public class AuditLog extends BaseEntity {

    private Long userId;
    private String username;
    private String module;
    private String operation;
    private String targetObject;
    private String detail;
    private String result;
    private Long durationMs;
    private String errorMessage;
    private String client;

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getModule() { return module; }
    public void setModule(String module) { this.module = module; }
    public String getOperation() { return operation; }
    public void setOperation(String operation) { this.operation = operation; }
    public String getTargetObject() { return targetObject; }
    public void setTargetObject(String targetObject) { this.targetObject = targetObject; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public Long getDurationMs() { return durationMs; }
    public void setDurationMs(Long durationMs) { this.durationMs = durationMs; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public String getClient() { return client; }
    public void setClient(String client) { this.client = client; }

    /** 展示时间 = 创建时间（基类 createTime） */
    public LocalDateTime getTime() { return getCreateTime(); }
}
