package com.cqu.gradecloud.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.api.dto.AuditLogPushReq;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.auth.dto.LoginRequest;
import com.cqu.gradecloud.auth.dto.LogoutRequest;
import com.cqu.gradecloud.auth.dto.RefreshRequest;
import com.cqu.gradecloud.auth.dto.TokenResponse;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.notify.SsePushService;
import com.cqu.gradecloud.rbac.entity.SysUser;
import com.cqu.gradecloud.rbac.mapper.SysUserMapper;
import com.cqu.gradecloud.security.*;
import com.cqu.gradecloud.support.AuthorizationFacade;
import com.cqu.gradecloud.support.MenuNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 认证授权控制器（{@code /api/auth/**}，运行于 {@code gradecloud-auth}）。
 *
 * @author 20240395严浩睿
 */
@Tag(name = "auth", description = "认证授权：验证码/登录/刷新/登出/SSE 短 token/当前用户")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);
    private static final long SSE_TOKEN_TTL_MINUTES = 5L;
    private static final String DUMMY_HASH = new Pbkdf2PasswordEncoder().encode("dummy-fix-2026");

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;
    private final RefreshTokenService refreshTokenService;
    private final AuthorizationFacade authorizationFacade;
    private final CaptchaService captchaService;
    private final LoginGuard loginGuard;
    private final RemoteAuditPublisher auditPublisher;
    private final SsePushService ssePushService;

    public AuthController(SysUserMapper sysUserMapper,
                          PasswordEncoder passwordEncoder,
                          JwtTokenProvider jwtTokenProvider,
                          JwtProperties jwtProperties,
                          RefreshTokenService refreshTokenService,
                          AuthorizationFacade authorizationFacade,
                          CaptchaService captchaService,
                          LoginGuard loginGuard,
                          RemoteAuditPublisher auditPublisher,
                          SsePushService ssePushService) {
        this.sysUserMapper = sysUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtProperties = jwtProperties;
        this.refreshTokenService = refreshTokenService;
        this.authorizationFacade = authorizationFacade;
        this.captchaService = captchaService;
        this.loginGuard = loginGuard;
        this.auditPublisher = auditPublisher;
        this.ssePushService = ssePushService;
    }

    /**
     * 获取图形验证码：返回 {enabled, cid, image}。
     */
    @Operation(summary = "获取图形验证码", description = "返回 {enabled, cid, image}；开关关闭时 enabled=false")
    @GetMapping("/captcha")
    public Result<Map<String, Object>> captcha() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", captchaService.isEnabled());
        if (captchaService.isEnabled()) {
            CaptchaService.CaptchaImage image = captchaService.generate();
            data.put("cid", image.getCid());
            data.put("image", image.getImage());
        }
        return Result.ok(data);
    }

    /**
     * 用户名密码登录，签发 JWT 双 token。
     */
    @Operation(summary = "登录（双 token 签发）")
    @PostMapping("/login")
    public Result<TokenResponse> login(@Valid @RequestBody LoginRequest req) {
        long begin = RemoteAuditPublisher.nowNanos();
        String username = req.getUsername().trim();

        loginGuard.checkLocked(username);

        if (captchaService.isEnabled()) {
            if (!captchaService.verify(req.getCid(), req.getCode())) {
                loginGuard.recordFailure(username);
                pushLoginAudit(null, username, 0, "验证码错误或已过期", begin);
                throw new BizException(ErrorCode.UNAUTHORIZED, "验证码错误或已过期");
            }
        }

        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        String targetHash = (user == null || user.getPassword() == null) ? DUMMY_HASH : user.getPassword();
        if (!passwordEncoder.matches(req.getPassword(), targetHash)) {
            loginGuard.recordFailure(username);
            pushLoginAudit(user == null ? null : user.getId(), username, 0, "用户名或密码错误", begin);
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }

        if (user.getStatus() == null || user.getStatus() != 1) {
            pushLoginAudit(user.getId(), username, 0, "账号已禁用", begin);
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号已被禁用，请联系管理员");
        }

        loginGuard.reset(username);
        SysUser patch = new SysUser();
        patch.setId(user.getId());
        patch.setLastLoginAt(LocalDateTime.now());
        sysUserMapper.updateById(patch);

        LoginUser loginUser = authorizationFacade.loadLoginUser(user.getId());
        String accessToken = jwtTokenProvider.createAccess(
                loginUser.getUserId(), loginUser.getUsername(), loginUser.getRoles());
        String refreshToken = refreshTokenService.issue(loginUser.getUserId());

        pushLoginAudit(loginUser.getUserId(), username, 1, null, begin);
        log.info("[auth] login success: {}", username);
        return Result.ok(new TokenResponse(accessToken, refreshToken, jwtProperties.getAccessTtlMinutes()));
    }

    /**
     * 刷新 token（60s 幂等窗口 + 轮换检测）。
     */
    @Operation(summary = "刷新（refresh 轮换 + 重放检测）")
    @PostMapping("/refresh")
    public Result<TokenResponse> refresh(@Valid @RequestBody RefreshRequest req) {
        return Result.ok(refreshTokenService.rotate(req.getRefreshToken()));
    }

    /**
     * 退出登录并吊销当前会话与 SSE 长连接。
     */
    @Operation(summary = "登出（吊销 refresh + 驱逐 SSE 连接）")
    @PostMapping("/logout")
    public Result<Void> logout(@RequestBody(required = false) LogoutRequest req) {
        long begin = RemoteAuditPublisher.nowNanos();
        LoginUser current = UserContext.get();
        if (req != null && req.getRefreshToken() != null && !req.getRefreshToken().isBlank()) {
            refreshTokenService.revokeByRawToken(req.getRefreshToken());
        }
        if (current != null) {
            ssePushService.removeByUser(current.getUserId());
            auditPublisher.publishSuccess("auth", "logout", "userId=" + current.getUserId(), begin);
        }
        return Result.ok();
    }

    /**
     * 签发 SSE 专用 5 分钟短时 token。
     */
    @Operation(summary = "签发 SSE 专用短时 token")
    @GetMapping("/sse-token")
    public Result<Map<String, Object>> sseToken() {
        LoginUser current = UserContext.getRequired();
        String token = jwtTokenProvider.createAccess(
                current.getUserId(), current.getUsername(), current.getRoles(), SSE_TOKEN_TTL_MINUTES);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        data.put("expiresInMinutes", SSE_TOKEN_TTL_MINUTES);
        return Result.ok(data);
    }

    /**
     * 查询当前登录用户信息、权限码与动态菜单树。
     */
    @Operation(summary = "当前用户信息（权限快照 + 菜单树）")
    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        LoginUser user = UserContext.getRequired();
        SysUser row = sysUserMapper.selectById(user.getUserId());

        Map<String, Object> userInfo = new LinkedHashMap<>();
        userInfo.put("id", user.getUserId());
        userInfo.put("username", user.getUsername());
        userInfo.put("realName", row == null ? user.getUsername() : row.getRealName());
        userInfo.put("roles", new ArrayList<>(user.getRoles()));
        userInfo.put("dataScope", user.getDataScope());

        List<MenuNode> menus = authorizationFacade.menuTree(user.getUserId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", userInfo);
        data.put("permissions", new ArrayList<>(user.getPermissions()));
        data.put("menus", menus);
        return Result.ok(data);
    }

    private void pushLoginAudit(Long userId, String username, int result, String errorMsg, long beginNanos) {
        AuditLogPushReq logReq = new AuditLogPushReq();
        logReq.setUserId(userId);
        logReq.setUsername(username);
        logReq.setModule("auth");
        logReq.setOperation("login");
        logReq.setTarget(username);
        logReq.setResult(result);
        logReq.setErrorMsg(errorMsg);
        logReq.setIp(auditPublisher.currentIp());
        logReq.setDurationMs((int) ((System.nanoTime() - beginNanos) / 1_000_000L));
        auditPublisher.dispatch(logReq);
    }
}
