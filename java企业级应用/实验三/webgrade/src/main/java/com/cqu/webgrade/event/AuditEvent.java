package com.cqu.webgrade.event;

/**
 * 审计事件：性能过滤器与业务切面发布，由 AuditListener 异步落库。
 */
public record AuditEvent(Long userId, String username, String module, String operation,
                         String targetObject, String detail, String result,
                         long durationMs, String errorMessage, String client) {

    public static AuditEvent success(Long userId, String username, String module, String operation,
                                     String targetObject, String detail, long durationMs) {
        return new AuditEvent(userId, username, module, operation, targetObject, detail,
                "SUCCESS", durationMs, null, "WEB");
    }

    public static AuditEvent failure(Long userId, String username, String module, String operation,
                                     String targetObject, String errorMessage, long durationMs) {
        return new AuditEvent(userId, username, module, operation, targetObject, null,
                "FAILURE", durationMs, errorMessage, "WEB");
    }
}
