package com.cqu.gradecloud.gateway.governance;

/**
 * 网关采集的实时分布式调用链追踪记录（供治理中心监控大屏展示）。
 *
 * @author 20240395严浩睿
 */
public class TraceRecord {
    private String traceId;
    private String method;
    private String path;
    private String targetService;
    private String username;
    private int statusCode;
    private long latencyMs;
    private String timestamp;

    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public String getTargetService() { return targetService; }
    public void setTargetService(String targetService) { this.targetService = targetService; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public int getStatusCode() { return statusCode; }
    public void setStatusCode(int statusCode) { this.statusCode = statusCode; }
    public long getLatencyMs() { return latencyMs; }
    public void setLatencyMs(long latencyMs) { this.latencyMs = latencyMs; }
    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
}
