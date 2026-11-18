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
import com.cqu.gradeboot.notify.SsePushService;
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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
 * <p>六个端点：验证码获取、登录（双 token 签发）、刷新（轮换 + 重放检测）、
 * 登出（吊销 refresh + 驱逐该账号全部 SSE 连接）、SSE 短时 token 签发
 * （M7 SSE 通道鉴权专用）、当前用户信息（权限快照 + 菜单树）。
 * 登录安全闭环：LoginGuard 锁定检查 &rarr; 验证码校验（可开关）&rarr;
 * PBKDF2 比对 &rarr; 账号启用校验 &rarr; 签发双 token &rarr; 成败均审计。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "auth", description = "认证授权：验证码/登录/刷新/登出/SSE 短 token/当前用户")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    /**
     * SSE 短时 token 有效期（分钟，M7 SSE 专用）。
     *
     * <p>口径（implement.md M2.1 JwtTokenProvider 四参重载 + 附录A 坑 11）：
     * SSE 端点 EventSource 无法携带 Authorization 头，token 只能走
     * {@code ?access_token=} query——进入 URL 就有被访问日志/代理日志留痕的
     * 风险，故该通道专用 token 的暴露面从常规 access 的 2 小时收敛到
     * <strong>5 分钟</strong>（即使留痕也仅在极短窗口内有效，且只读通知流）。</p>
     */
    private static final long SSE_TOKEN_TTL_MINUTES = 5L;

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
     * SSE 推送服务（登出时驱逐该账号全部在线连接）。
     *
     * <p>依赖方向说明：auth &rarr; notify（上层认证模块调用通知模块的数据面
     * 清理），notify 自身只依赖 security（UserContext），不构成包级环；
     * 反向把 SsePushService 注入 security 包的 RefreshTokenService 会让底层
     * 安全组件依赖上层通知模块（security &harr; notify 双向依赖），故驱逐动作
     * 放在调用点（本类 logout / ProfileService 改密）显式执行。</p>
     */
    private final SsePushService ssePushService;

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
     * @param ssePushService       SSE 推送服务（登出驱逐连接）
     */
    public AuthController(SysUserMapper sysUserMapper,
                          PasswordEncoder passwordEncoder,
                          JwtTokenProvider jwtTokenProvider,
                          JwtProperties jwtProperties,
                          RefreshTokenService refreshTokenService,
                          AuthorizationFacade authorizationFacade,
                          CaptchaService captchaService,
                          LoginGuard loginGuard,
                          AuditPublisher auditPublisher,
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
     *
     * <p>开关关闭（gradeboot.login.captcha-enabled=false）时返回 {enabled:false}，
     * 前端据此隐藏验证码输入框。</p>
     *
     * @return enabled + 验证码批次 id + base64 图片地址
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
    @Operation(summary = "登录（双 token 签发）", description = "锁定检查→验证码→PBKDF2 比对→签发 access+refresh；失败 401/锁定 423")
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
    @Operation(summary = "刷新（refresh 轮换 + 重放检测）", description = "旧 refresh 换新对；60s 幂等窗口内良性复用返回同一对；真重放 423 并吊销全部会话")
    @PostMapping("/refresh")
    public Result<TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return Result.ok(refreshTokenService.rotate(request.getRefreshToken()));
    }

    /**
     * 登出：吊销提交的 refreshToken（幂等）+ 驱逐该账号全部 SSE 连接 + LOGOUT 审计。
     *
     * <p>需要登录态（不在白名单）：userId 取 UserContext；即使 refreshToken 无效
     * 也返回成功（不暴露 token 有效性，前端本地态照常清理）。</p>
     *
     * <p><strong>SSE 驱逐（M7 评审整改）</strong>：refresh 吊销只终结"续期"能力，
     * 已建立的 SSE 长连接是无状态的（JWT 验签通过即持续推送），若不显式驱逐，
     * 登出后旧连接仍会收到实时通知（坑 16"退出后通知还推"的服务端半边）。
     * {@link SsePushService#removeByUser} 关闭该账号全部 emitter 并清理注册表，
     * 与前端 closeSse 成对构成完整闭环。</p>
     *
     * @param request 登出请求体（@Valid）
     * @return 恒成功
     */
    @Operation(summary = "登出（吊销 refresh + 驱逐 SSE 连接）", description = "需登录态；幂等——refreshToken 无效也返回成功，不暴露 token 有效性")
    @PostMapping("/logout")
    public Result<Void> logout(@Valid @RequestBody LogoutRequest request) {
        LoginUser current = UserContext.getRequired();
        refreshTokenService.revokeByRawToken(request.getRefreshToken());
        // 登出即会话终结：驱逐该账号全部 SSE 连接（多标签页多连接一并关闭）
        ssePushService.removeByUser(current.getUserId());
        auditPublisher.publish(AuditEvent.success(current.getUserId(), current.getUsername(),
                "auth", "logout", "userId=" + current.getUserId(), auditPublisher.currentIp(), 0L));
        log.info("[auth] logout: {}", current.getUsername());
        return Result.ok();
    }

    /**
     * 签发 SSE 专用短时 access token（M7 SSE 通道鉴权，登录即可）。
     *
     * <p>口径：{@code GET /api/auth/sse-token} 需登录态（不在匿名白名单、
     * PermissionInterceptor 无对应规则 = 登录即可，细粒度无必要——token 只用于
     * 建立本人通知流），用 {@link JwtTokenProvider#createAccess(long, String, Set, long)}
     * 四参重载按当前登录身份签发 <strong>5 分钟短 TTL</strong> 的 access token，
     * 返回 {@code {token, expiresInMinutes}}。</p>
     *
     * <p><strong>为什么 SSE 要专用短 token（附录A 坑 11 + M2.1 文档口径）</strong>：
     * EventSource 不能携带自定义 header，token 只能走
     * {@code /api/notifications/stream?access_token=} query——进 URL 就有被
     * 访问日志/代理日志留痕的风险。常规 access 是 2 小时，留痕窗口过大；本端点
     * 把 URL 暴露面收敛到 5 分钟，且该 token 只读（仅能建通知流）。实现落地后
     * JwtAuthInterceptor 的 SSE query 特判原样验签通过（同一把 HS256 密钥、
     * 同一 claims 结构，仅 exp 不同）。</p>
     *
     * @return {token, expiresInMinutes} 短时 access token
     * @throws BizException 未登录 401
     */
    @Operation(summary = "签发 SSE 专用短时 token", description = "5 分钟短 TTL access token，供 EventSource ?access_token= 建立通知流（收敛 URL 暴露面）")
    @GetMapping("/sse-token")
    public Result<Map<String, Object>> sseToken() {
        LoginUser current = UserContext.getRequired();
        String token = jwtTokenProvider.createAccess(
                current.getUserId(), current.getUsername(), current.getRoles(),
                SSE_TOKEN_TTL_MINUTES);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        data.put("expiresInMinutes", SSE_TOKEN_TTL_MINUTES);
        log.debug("[auth] sse-token issued: userId={} ttlMinutes={}",
                current.getUserId(), SSE_TOKEN_TTL_MINUTES);
        return Result.ok(data);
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
    @Operation(summary = "当前用户信息（权限快照 + 菜单树）", description = "返回 user/permissions/menus；前端动态路由与按钮级权限的数据源")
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
