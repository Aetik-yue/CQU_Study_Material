package com.cqu.gradecloud.api.dto;

/**
 * 跨服务异步审计日志推送 DTO（academic/score -> auth）。
 *
 * @author 20240395严浩睿
 */
public class AuditLogPushReq {
    private Long userId;
    private String username;
    private String module;
    private String operation;
    private String target;
    private Integer result;
    private String errorMsg;
    private String ip;
    private Integer durationMs;

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getModule() { return module; }
    public void setModule(String module) { this.module = module; }
    public String getOperation() { return operation; }
    public void setOperation(String operation) { this.operation = operation; }
    public String getTarget() { return target; }
    public void setTarget(String target) { this.target = target; }
    public Integer getResult() { return result; }
    public void setResult(Integer result) { this.result = result; }
    public String getErrorMsg() { return errorMsg; }
    public void setErrorMsg(String errorMsg) { this.errorMsg = errorMsg; }
    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }
    public Integer getDurationMs() { return durationMs; }
    public void setDurationMs(Integer durationMs) { this.durationMs = durationMs; }
}
