package com.cqu.gradecloud.api.client;

import com.cqu.gradecloud.api.dto.*;
import com.cqu.gradecloud.api.fallback.AuthInternalClientFallbackFactory;
import com.cqu.gradecloud.common.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 认证授权与通知审计微服务（{@code gradecloud-auth}）OpenFeign 内部调用契约。
 *
 * @author 20240395严浩睿
 */
@FeignClient(name = "gradecloud-auth", contextId = "authInternalClient",
        fallbackFactory = AuthInternalClientFallbackFactory.class)
public interface AuthInternalClient {

    /** 查询指定用户的聚合权限快照（角色链 + 权限码 + 数据范围） */
    @GetMapping("/internal/auth/users/{userId}/auth")
    Result<UserAuthDTO> getUserAuth(@PathVariable("userId") Long userId);

    /** 创建绑定登录账号（学生/教师建档协同） */
    @PostMapping("/internal/auth/bound-accounts")
    Result<Long> createBoundAccount(@RequestBody BoundAccountCreateReq req);

    /** 重置绑定登录账号密码 */
    @PutMapping("/internal/auth/bound-accounts/{accountId}/password")
    Result<Void> resetBoundPassword(@PathVariable("accountId") Long accountId,
                                    @RequestBody BoundPasswordResetReq req);

    /** 删除绑定登录账号（含 Saga 补偿回滚场景） */
    @DeleteMapping("/internal/auth/bound-accounts/{accountId}")
    Result<Void> deleteBoundAccount(@PathVariable("accountId") Long accountId);

    /** 跨服务推送审计日志 */
    @PostMapping("/internal/audits")
    Result<Void> pushAudit(@RequestBody AuditLogPushReq req);

    /** 跨服务推送站内通知与 SSE 实时推送（含 eventNo 幂等去重） */
    @PostMapping("/internal/notifications")
    Result<Void> pushNotification(@RequestBody NotificationPushReq req);

    /** 拉取认证域仪表盘指标（今日审计数、7日趋势、本人未读通知数） */
    @GetMapping("/internal/auth/overview")
    Result<AuthOverviewDTO> getOverview(@RequestParam(value = "userId", required = false) Long userId);

    /** 批量解析用户展示名（realName 优先，兜底 username） */
    @PostMapping("/internal/auth/users/names")
    Result<Map<Long, String>> getUserNames(@RequestBody List<Long> userIds);
}
