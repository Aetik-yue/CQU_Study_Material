package com.cqu.gradecloud.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.api.dto.*;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.notify.SsePushService;
import com.cqu.gradecloud.rbac.entity.SysNotification;
import com.cqu.gradecloud.rbac.entity.SysRole;
import com.cqu.gradecloud.rbac.entity.SysUser;
import com.cqu.gradecloud.rbac.entity.SysUserRole;
import com.cqu.gradecloud.rbac.mapper.SysAuditLogMapper;
import com.cqu.gradecloud.rbac.mapper.SysNotificationMapper;
import com.cqu.gradecloud.rbac.mapper.SysRoleMapper;
import com.cqu.gradecloud.rbac.mapper.SysUserMapper;
import com.cqu.gradecloud.rbac.mapper.SysUserRoleMapper;
import com.cqu.gradecloud.rbac.entity.SysAuditLog;
import com.cqu.gradecloud.security.LoginGuard;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.PasswordEncoder;
import com.cqu.gradecloud.security.RefreshTokenService;
import com.cqu.gradecloud.support.AuthorizationFacade;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * {@code gradecloud-auth} 对内服务接口（供 Gateway 与 academic/score 通过 OpenFeign 调用）。
 *
 * @author 20240395严浩睿
 */
@RestController
@RequestMapping("/internal")
public class AuthInternalController {

    private static final DateTimeFormatter TREND_FMT = DateTimeFormatter.ofPattern("MM-dd");

    private final AuthorizationFacade authorizationFacade;
    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysAuditLogMapper sysAuditLogMapper;
    private final SysNotificationMapper sysNotificationMapper;
    private final PasswordEncoder passwordEncoder;
    private final LoginGuard loginGuard;
    private final RefreshTokenService refreshTokenService;
    private final RemoteAuditPublisher.LocalAuditSink localAuditSink;
    private final SsePushService ssePushService;

    public AuthInternalController(AuthorizationFacade authorizationFacade,
                                  SysUserMapper sysUserMapper,
                                  SysRoleMapper sysRoleMapper,
                                  SysUserRoleMapper sysUserRoleMapper,
                                  SysAuditLogMapper sysAuditLogMapper,
                                  SysNotificationMapper sysNotificationMapper,
                                  PasswordEncoder passwordEncoder,
                                  LoginGuard loginGuard,
                                  RefreshTokenService refreshTokenService,
                                  RemoteAuditPublisher.LocalAuditSink localAuditSink,
                                  SsePushService ssePushService) {
        this.authorizationFacade = authorizationFacade;
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.sysAuditLogMapper = sysAuditLogMapper;
        this.sysNotificationMapper = sysNotificationMapper;
        this.passwordEncoder = passwordEncoder;
        this.loginGuard = loginGuard;
        this.refreshTokenService = refreshTokenService;
        this.localAuditSink = localAuditSink;
        this.ssePushService = ssePushService;
    }

    @GetMapping("/auth/users/{userId}/auth")
    public Result<UserAuthDTO> getUserAuth(@PathVariable Long userId) {
        LoginUser u = authorizationFacade.loadLoginUser(userId);
        UserAuthDTO dto = new UserAuthDTO();
        dto.setUserId(u.getUserId());
        dto.setUsername(u.getUsername());
        dto.setRoles(u.getRoles());
        dto.setPermissions(u.getPermissions());
        dto.setDataScope(u.getDataScope());
        return Result.ok(dto);
    }

    @PostMapping("/auth/bound-accounts")
    @Transactional
    public Result<Long> createBoundAccount(@RequestBody BoundAccountCreateReq req) {
        long exists = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, req.getUsername()));
        if (exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "登录账号已存在：" + req.getUsername());
        }
        SysRole role = sysRoleMapper.selectOne(
                new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, req.getRoleCode()));
        if (role == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "内置角色缺失：" + req.getRoleCode());
        }
        SysUser user = new SysUser();
        user.setUsername(req.getUsername());
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setRealName(req.getRealName());
        user.setStatus(1);
        sysUserMapper.insert(user);

        SysUserRole ur = new SysUserRole();
        ur.setUserId(user.getId());
        ur.setRoleId(role.getId());
        sysUserRoleMapper.insert(ur);
        return Result.ok(user.getId());
    }

    @PutMapping("/auth/bound-accounts/{accountId}/password")
    @Transactional
    public Result<Void> resetBoundPassword(@PathVariable Long accountId,
                                           @RequestBody BoundPasswordResetReq req) {
        SysUser user = sysUserMapper.selectById(accountId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "绑定账号不存在：id=" + accountId);
        }
        SysUser patch = new SysUser();
        patch.setId(accountId);
        patch.setPassword(passwordEncoder.encode(req.getNewPassword()));
        sysUserMapper.updateById(patch);
        loginGuard.unlock(user.getUsername());
        refreshTokenService.revokeAllByUser(accountId);
        ssePushService.removeByUser(accountId);
        return Result.ok();
    }

    @DeleteMapping("/auth/bound-accounts/{accountId}")
    @Transactional
    public Result<Void> deleteBoundAccount(@PathVariable Long accountId) {
        sysUserRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, accountId));
        refreshTokenService.revokeAllByUser(accountId);
        ssePushService.removeByUser(accountId);
        sysUserMapper.deleteById(accountId);
        authorizationFacade.evictUser(accountId);
        return Result.ok();
    }

    @PostMapping("/audits")
    public Result<Void> pushAudit(@RequestBody AuditLogPushReq req) {
        localAuditSink.accept(req);
        return Result.ok();
    }

    /**
     * 接收 score 服务 Outbox 本地消息表投递的通知事件（通过 eventNo 唯一键实现幂等去重）。
     */
    @PostMapping("/notifications")
    public Result<Void> pushNotification(@RequestBody NotificationPushReq req) {
        SysNotification row = new SysNotification();
        row.setEventNo(req.getEventNo());
        row.setUserId(req.getUserId());
        row.setTitle(req.getTitle());
        row.setContent(req.getContent());
        row.setType(req.getType() == null ? "SYSTEM" : req.getType());
        row.setIsRead(0);
        row.setCreatedAt(LocalDateTime.now());
        try {
            sysNotificationMapper.insert(row);
        } catch (DuplicateKeyException dup) {
            // Outbox 重试幂等短路：已消费过的 eventNo 直接返回成功，不重复写库与推送
            return Result.ok();
        }
        ssePushService.push(req.getUserId(), row.getTitle(), row.getContent(), row.getType());
        return Result.ok();
    }

    @GetMapping("/auth/overview")
    public Result<AuthOverviewDTO> getOverview(@RequestParam(value = "userId", required = false) Long userId) {
        LocalDate today = LocalDate.now();
        LocalDateTime start = today.minusDays(6).atStartOfDay();
        List<TrendPointDTO> raw = sysAuditLogMapper.countByDay(start);
        Map<String, Long> map = new HashMap<>();
        for (TrendPointDTO t : raw) {
            map.put(t.getDate(), t.getCount());
        }
        List<TrendPointDTO> full7 = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            String label = today.minusDays(i).format(TREND_FMT);
            full7.add(new TrendPointDTO(label, map.getOrDefault(label, 0L)));
        }
        long todayCount = sysAuditLogMapper.selectCount(
                new LambdaQueryWrapper<SysAuditLog>().ge(SysAuditLog::getCreatedAt, today.atStartOfDay()));
        long unread = 0L;
        if (userId != null) {
            unread = sysNotificationMapper.selectCount(new LambdaQueryWrapper<SysNotification>()
                    .eq(SysNotification::getUserId, userId)
                    .eq(SysNotification::getIsRead, 0));
        }
        AuthOverviewDTO dto = new AuthOverviewDTO();
        dto.setTodayAuditCount(todayCount);
        dto.setUnreadNotificationCount(unread);
        dto.setTrend7d(full7);
        return Result.ok(dto);
    }

    @PostMapping("/auth/users/names")
    public Result<Map<Long, String>> getUserNames(@RequestBody List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Result.ok(Collections.emptyMap());
        }
        List<SysUser> users = sysUserMapper.selectBatchIds(userIds);
        Map<Long, String> result = new HashMap<>();
        for (SysUser u : users) {
            String display = (u.getRealName() != null && !u.getRealName().isBlank())
                    ? u.getRealName() : u.getUsername();
            result.put(u.getId(), display);
        }
        return Result.ok(result);
    }
}
