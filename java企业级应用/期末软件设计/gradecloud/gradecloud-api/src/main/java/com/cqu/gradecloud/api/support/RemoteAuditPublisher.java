package com.cqu.gradecloud.api.support;

import com.cqu.gradecloud.api.client.AuthInternalClient;
import com.cqu.gradecloud.api.dto.AuditLogPushReq;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.concurrent.CompletableFuture;

/**
 * 跨微服务统一审计发布器（优先本地钩子直落，非 auth 服务异步 Feign 推送至 auth 集中入库）。
 *
 * @author 20240395严浩睿
 */
public class RemoteAuditPublisher {

    private static final Logger log = LoggerFactory.getLogger(RemoteAuditPublisher.class);

    private final LocalAuditSink localAuditSink;
    private final ObjectProvider<AuthInternalClient> authClientProvider;

    public RemoteAuditPublisher(LocalAuditSink localAuditSink,
                                ObjectProvider<AuthInternalClient> authClientProvider) {
        this.localAuditSink = localAuditSink;
        this.authClientProvider = authClientProvider;
    }

    public static long nowNanos() {
        return System.nanoTime();
    }

    public void publishSuccess(String module, String operation, String target, long beginNanos) {
        long durationMs = (System.nanoTime() - beginNanos) / 1_000_000L;
        LoginUser user = UserContext.get();
        AuditLogPushReq req = new AuditLogPushReq();
        req.setUserId(user == null ? null : user.getUserId());
        req.setUsername(user == null ? null : user.getUsername());
        req.setModule(module);
        req.setOperation(operation);
        req.setTarget(target);
        req.setResult(1);
        req.setIp(currentIp());
        req.setDurationMs((int) durationMs);
        dispatch(req);
    }

    public void publishFail(String module, String operation, String target, String errorMsg, long durationMs) {
        LoginUser user = UserContext.get();
        AuditLogPushReq req = new AuditLogPushReq();
        req.setUserId(user == null ? null : user.getUserId());
        req.setUsername(user == null ? null : user.getUsername());
        req.setModule(module);
        req.setOperation(operation);
        req.setTarget(target);
        req.setResult(0);
        req.setErrorMsg(errorMsg);
        req.setIp(currentIp());
        req.setDurationMs((int) durationMs);
        dispatch(req);
    }

    public void dispatch(AuditLogPushReq req) {
        if (localAuditSink != null) {
            try {
                localAuditSink.accept(req);
            } catch (Exception e) {
                log.warn("[audit] local sink failed: {}", e.getMessage());
            }
            return;
        }
        AuthInternalClient client = authClientProvider.getIfAvailable();
        if (client == null) {
            return;
        }
        String traceId = UserContext.getTraceId();
        LoginUser user = UserContext.get();
        CompletableFuture.runAsync(() -> {
            try {
                UserContext.setTraceId(traceId);
                if (user != null) {
                    UserContext.set(user);
                }
                client.pushAudit(req);
            } catch (Exception e) {
                log.warn("[audit] remote push failed: {}", e.getMessage());
            } finally {
                UserContext.clear();
            }
        });
    }

    public String currentIp() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
            HttpServletRequest req = attrs.getRequest();
            String xff = req.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                return xff.split(",")[0].trim();
            }
            return req.getRemoteAddr();
        } catch (Exception e) {
            return "";
        }
    }

    public interface LocalAuditSink {
        void accept(AuditLogPushReq req);
    }
}
