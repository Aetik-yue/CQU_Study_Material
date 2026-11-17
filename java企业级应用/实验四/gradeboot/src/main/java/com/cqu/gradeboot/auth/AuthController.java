package com.cqu.gradeboot.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradeboot.auth.dto.LoginRequest;
import com.cqu.gradeboot.auth.dto.LogoutRequest;
import com.cqu.gradeboot.auth.dto.RefreshRequest;
import com.cqu.gradeboot.auth.dto.TokenResponse;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.Result;
import com.cqu.gradeboot.event.AuditEvent;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.rbac.entity.SysUser;
import com.cqu.gradeboot.rbac.mapper.SysUserMapper;
import com.cqu.gradeboot.security.CaptchaService;
import com.cqu.gradeboot.security.JwtProperties;
import com.cqu.gradeboot.security.JwtTokenProvider;
import com.cqu.gradeboot.security.LoginGuard;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.Pbkdf2PasswordEncoder;
import com.cqu.gradeboot.security.RefreshTokenService;
import com.cqu.gradeboot.security.UserContext;
import com.cqu.gradeboot.security.PasswordEncoder;
import com.cqu.gradeboot.support.AuthorizationFacade;
import com.cqu.gradeboot.support.MenuNode;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 认证接口（/api/auth/**，M2.1）。
 *
 * <p>五个端点：验证码获取、登录（双 token 签发）、刷新（轮换 + 重放检测）、
 * 登出（吊销 refresh）、当前用户信息（权限快照 + 菜单树）。
 * 登录安全闭环：LoginGuard 锁定检查 &rarr; 验证码校验（可开关）&rarr;
 * PBKDF2 比对 &rarr; 账号启用校验 &rarr; 签发双 token &rarr; 成败均审计。</p>
 *
 * @author 20240395严浩睿
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    /**
     * 预置 dummy 口令哈希（评审整改 A5：登录时序侧信道消除）。
     *
     * <p>用户不存在时短路跳过 PBKDF2 比对会让"账号不存在"与"密码错误"的
     * 响应耗时出现可测量差异（PBKDF2 10000 迭代毫秒级），攻击者可借此批量
     * 探测账号是否存在。用户不存在时改为与该 dummy 哈希跑一次同代价比对，
     * 两条失败路径耗时对齐；类常量在类加载时生成一次（约几十毫秒，
     * 不影响启动），不重复生成盐值哈希。</p>
     */
    private static final String DUMMY_HASH = new Pbkdf2PasswordEncoder().encode("dummy-fix-2026");

    /** 用户 Mapper */
    private final SysUserMapper sysUserMapper;

    /** 密码编码器（PBKDF2，SecurityBeans 容器单例） */
    private final PasswordEncoder passwordEncoder;

    /** JWT 签发器 */
    private final JwtTokenProvider jwtTokenProvider;

    /** JWT 配置（expiresInMinutes 返回给前端） */
    private final JwtProperties jwtProperties;

    /** refreshToken 服务（签发/轮换/吊销） */
    private final RefreshTokenService refreshTokenService;

    /** 权限聚合外观（me 接口菜单树） */
    private final AuthorizationFacade authorizationFacade;

    /** 验证码服务 */
    private final CaptchaService captchaService;

    /** 登录失败防护 */
    private final LoginGuard loginGuard;

    /** 审计事件发布器 */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param sysUserMapper        用户 Mapper
     * @param passwordEncoder      密码编码器
     * @param jwtTokenProvider     JWT 签发器
     * @param jwtProperties        JWT 配置
     * @param refreshTokenService  refreshToken 服务
     * @param authorizationFacade  权限聚合外观
     * @param captchaService       验证码服务
     * @param loginGuard           登录失败防护
     * @param auditPublisher       审计事件发布器
     */
    public AuthController(SysUserMapper sysUserMapper,
                          PasswordEncoder passwordEncoder,
                          JwtTokenProvider jwtTokenProvider,
                          JwtProperties jwtProperties,
                          RefreshTokenService refreshTokenService,
                          AuthorizationFacade authorizationFacade,
                          CaptchaService captchaService,
                          LoginGuard loginGuard,
                          AuditPublisher auditPublisher) {
        this.sysUserMapper = sysUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtProperties = jwtProperties;
        this.refreshTokenService = refreshTokenService;
        this.authorizationFacade = authorizationFacade;
        this.captchaService = captchaService;
        this.loginGuard = loginGuard;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 获取图形验证码：返回 {enabled, cid, image}。
     *
     * <p>开关关闭（gradeboot.login.captcha-enabled=false）时返回 {enabled:false}，
     * 前端据此隐藏验证码输入框。</p>
     *
     * @return enabled + 验证码批次 id + base64 图片地址
     */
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
     * 登录：锁定检查 &rarr; 验证码（可开关）&rarr; PBKDF2 比对 &rarr; 启用校验
     * &rarr; 签发双 token（refresh 落库哈希）&rarr; 刷 last_login_at &rarr; 审计。
     *
     * <p>失败口径：锁定 423；验证码错 401（计数失败）；密码错 401"用户名或密码错误"
     * （不泄露账号是否存在，计数失败）；账号禁用 401（不计数）。成败均发审计事件
     * （module=auth、operation=login）。</p>
     *
     * @param request 登录请求体（@Valid JSR-380）
     * @return 双 token 响应
     * @throws BizException 锁定 423 / 凭证无效 401 / 参数非法 400
     */
    @PostMapping("/login")
    public Result<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        String username = request.getUsername();
        long begin = System.currentTimeMillis();
        // 1) 锁定检查（连续失败达阈值直接 423）
        loginGuard.checkLocked(username);
        // 2) 验证码校验（开关开启时启用；错误同样计数防绕过密码穷举）
        if (captchaService.isEnabled()) {
            if (!captchaService.verify(request.getCid(), request.getCode())) {
                loginGuard.recordFailure(username);
                auditLoginFail(username, "captcha mismatch", begin);
                throw new BizException(ErrorCode.UNAUTHORIZED, "验证码错误或已过期");
            }
        }
        // 3) 查用户并做 PBKDF2 恒定时间比对（评审整改 A5：用户不存在时与 DUMMY_HASH
        //    跑同代价比对，消除"账号不存在"短路的时序侧信道；统一失败消息为
        //    "用户名或密码错误"，不泄露账号是否存在）
        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        String storedHash = (user == null || user.getPassword() == null) ? DUMMY_HASH : user.getPassword();
        if (!passwordEncoder.matches(request.getPassword(), storedHash)) {
            loginGuard.recordFailure(username);
            auditLoginFail(username, "username or password mismatch", begin);
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        // 4) 账号启用校验（禁用账号不计数锁定，直接拒绝）
        if (user.getStatus() == null || user.getStatus() != 1) {
            auditLoginFail(username, "account disabled", begin);
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号已被禁用，请联系管理员");
        }
        // 5) 聚合权限快照（角色继承链并集，签发 claims 与审计复用）
        LoginUser loginUser = authorizationFacade.loadLoginUser(user.getId());
        // 6) 签发双 token：access（HS256）+ refresh（SecureRandom 256bit，哈希落库）
        String accessToken = jwtTokenProvider.createAccess(
                loginUser.getUserId(), loginUser.getUsername(), loginUser.getRoles());
        String refreshToken = refreshTokenService.issue(loginUser.getUserId());
        // 7) 更新最后登录时间 + 清零失败计数
        user.setLastLoginAt(LocalDateTime.now());
        sysUserMapper.updateById(user);
        loginGuard.reset(username);
        // 8) 成功审计（异步落库）
        auditPublisher.publish(AuditEvent.success(loginUser.getUserId(), username, "auth", "login",
                "userId=" + loginUser.getUserId(), auditPublisher.currentIp(),
                System.currentTimeMillis() - begin));
        log.info("[auth] login success: {}", username);
        return Result.ok(new TokenResponse(accessToken, refreshToken, jwtProperties.getAccessTtlMinutes()));
    }

    /**
     * 刷新：轮换 refreshToken（旧作废 + 换新）并重新聚合权限签发完整新对。
     *
     * <p>轮换、权限重聚合、access 签发与旋转幂等窗口（评审整改 A2，附录A 坑 28）
     * 收敛在 {@link RefreshTokenService#rotate}：60 秒内同旧 token 的良性复用
     * （多标签页并发）幂等返回同一新对；窗口过期 / logout 后复用判真重放
     * （吊销全部 + 审计 + 423）。</p>
     *
     * @param request 刷新请求体（@Valid）
     * @return 新的双 token 对
     * @throws BizException 无效/过期 401；真重放 423
     */
    @PostMapping("/refresh")
    public Result<TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return Result.ok(refreshTokenService.rotate(request.getRefreshToken()));
    }

    /**
     * 登出：吊销提交的 refreshToken（幂等）+ LOGOUT 审计。
     *
     * <p>需要登录态（不在白名单）：userId 取 UserContext；即使 refreshToken 无效
     * 也返回成功（不暴露 token 有效性，前端本地态照常清理）。</p>
     *
     * @param request 登出请求体（@Valid）
     * @return 恒成功
     */
    @PostMapping("/logout")
    public Result<Void> logout(@Valid @RequestBody LogoutRequest request) {
        LoginUser current = UserContext.getRequired();
        refreshTokenService.revokeByRawToken(request.getRefreshToken());
        auditPublisher.publish(AuditEvent.success(current.getUserId(), current.getUsername(),
                "auth", "logout", "userId=" + current.getUserId(), auditPublisher.currentIp(), 0L));
        log.info("[auth] logout: {}", current.getUsername());
        return Result.ok();
    }

    /**
     * 当前用户信息：权限快照 + MENU 菜单树（前端动态路由数据源）。
     *
     * <p>返回 {user:{id,username,realName,roles,dataScope}, permissions:[...],
     * menus:[...]}；realName 取 sys_user.real_name（快照不含展示字段，
     * 主键点查补齐）。</p>
     *
     * @return 用户信息 + 权限码列表 + 菜单树
     * @throws BizException 未登录 401
     */
    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        LoginUser user = UserContext.getRequired();
        SysUser row = sysUserMapper.selectById(user.getUserId());
        Map<String, Object> userInfo = new LinkedHashMap<>();
        userInfo.put("id", user.getUserId());
        userInfo.put("username", user.getUsername());
        userInfo.put("realName", row == null ? null : row.getRealName());
        userInfo.put("roles", new ArrayList<>(user.getRoles()));
        userInfo.put("dataScope", user.getDataScope());
        List<MenuNode> menus = authorizationFacade.menuTree(user.getUserId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", userInfo);
        data.put("permissions", new ArrayList<>(user.getPermissions()));
        data.put("menus", menus);
        return Result.ok(data);
    }

    /**
     * 登录失败审计（异步落库，模块 auth、操作 login、result=0）。
     *
     * @param username 登录名
     * @param reason   失败原因摘要
     * @param begin    请求开始时间戳（计算耗时）
     */
    private void auditLoginFail(String username, String reason, long begin) {
        auditPublisher.publish(AuditEvent.fail(null, username, "auth", "login",
                "username=" + username, reason, auditPublisher.currentIp(),
                System.currentTimeMillis() - begin));
    }
}
