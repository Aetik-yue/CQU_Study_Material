package com.cqu.gradecloud.api.fallback;

import com.cqu.gradecloud.api.client.AuthInternalClient;
import com.cqu.gradecloud.api.dto.*;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * {@link AuthInternalClient} Resilience4j 熔断降级工厂。
 *
 * <p>区分读写语义：审计旁路与仪表盘统计查询触发降级时优雅返回空指标/成功占位，
 * 保障主业务不被非核心依赖拖垮；绑定账号写操作触发降级时明确返回 503，
 * 避免静默丢失账号一致性。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class AuthInternalClientFallbackFactory implements FallbackFactory<AuthInternalClient> {

    private static final Logger log = LoggerFactory.getLogger(AuthInternalClientFallbackFactory.class);

    @Override
    public AuthInternalClient create(Throwable cause) {
        log.warn("[Resilience4j Fallback] gradecloud-auth 调用触发降级: {}", cause.getMessage());
        return new AuthInternalClient() {
            @Override
            public Result<UserAuthDTO> getUserAuth(Long userId) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "认证服务暂不可用（熔断降级）");
            }

            @Override
            public Result<Long> createBoundAccount(BoundAccountCreateReq req) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "认证服务不可用，无法创建绑定账号");
            }

            @Override
            public Result<Void> resetBoundPassword(Long accountId, BoundPasswordResetReq req) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "认证服务不可用，无法重置密码");
            }

            @Override
            public Result<Void> deleteBoundAccount(Long accountId) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "认证服务不可用，无法删除绑定账号");
            }

            @Override
            public Result<Void> pushAudit(AuditLogPushReq req) {
                // 审计旁路降级：记录本地告警日志，不阻断核心业务主流程
                log.warn("[Audit Fallback] 远程审计落库降级丢弃: module={} op={}",
                        req.getModule(), req.getOperation());
                return Result.ok();
            }

            @Override
            public Result<Void> pushNotification(NotificationPushReq req) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "通知投递超时，将由本地消息表自动补偿");
            }

            @Override
            public Result<AuthOverviewDTO> getOverview(Long userId) {
                AuthOverviewDTO degraded = new AuthOverviewDTO();
                degraded.setTodayAuditCount(0L);
                degraded.setUnreadNotificationCount(0L);
                degraded.setTrend7d(Collections.emptyList());
                return Result.ok("认证统计已降级", degraded);
            }

            @Override
            public Result<Map<Long, String>> getUserNames(List<Long> userIds) {
                return Result.ok("用户名称查询降级", Collections.emptyMap());
            }
        };
    }
}
