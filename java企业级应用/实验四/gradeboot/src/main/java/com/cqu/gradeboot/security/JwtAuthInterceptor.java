package com.cqu.gradeboot.security;

import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.Result;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.support.AuthorizationFacade;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.List;

/**
 * JWT 认证拦截器（三级鉴权第一级：登录态，M2.1，order=1）。
 *
 * <p>preHandle 流程：</p>
 * <ol>
 *   <li>OPTIONS 预检直接放行（CORS 场景预检不带业务凭证）；</li>
 *   <li>白名单路径放行（/api/auth/login、/api/auth/captcha、/api/auth/refresh、/api/ping
 *       —— ping 是 smoke-backend.bat 的健康轮询端点，必须保持匿名可达）；</li>
 *   <li>取 {@code Authorization: Bearer <jwt>} 解析；缺头/坏 token 用
 *       {@link #write401} 写回 401 Result JSON 并 return false；</li>
 *   <li>SSE 特例（plan §5.3 / 附录A 坑 11 口径）：{@code /api/notifications/stream}
 *       允许 {@code ?access_token=} query 参数替代请求头——EventSource 无法携带
 *       自定义 header，属已知取舍：token 走 URL 有进入访问日志/代理日志的风险，
 *       因此 SSE 走 5 分钟短 TTL access token（JwtTokenProvider.createAccess
 *       ttlMinutes 重载，M7 接入）且该端点只读；仅在该端点且无 Authorization
 *       头时启用；</li>
 *   <li>uid &rarr; {@link AuthorizationFacade#loadLoginUser}（userPerms 缓存聚合）
 *       &rarr; {@link UserContext#set} 注入 ThreadLocal。</li>
 * </ol>
 *
 * <p>afterCompletion <strong>必须</strong>调用 {@link UserContext#clear()}
 * （附录A 坑 4：Tomcat 线程池复用，不清理会把上一个用户身份泄漏给下一个请求，
 * 属安全事故级问题，任何后续改造不得移除该调用）。</p>
 *
 * @author 20240395严浩睿
 */
public class JwtAuthInterceptor implements HandlerInterceptor {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(JwtAuthInterceptor.class);

    /** Authorization 请求头前缀 */
    private static final String BEARER_PREFIX = "Bearer ";

    /** SSE 端点路径（唯一允许 access_token 走 query 的端点） */
    private static final String SSE_STREAM_PATH = "/api/notifications/stream";

    /** SSE query 参数名 */
    private static final String SSE_TOKEN_PARAM = "access_token";

    /** JWT 签发解析器（解析与校验 access token） */
    private final JwtTokenProvider tokenProvider;

    /** 权限聚合外观（uid -> LoginUser，userPerms 缓存） */
    private final AuthorizationFacade authorizationFacade;

    /** Jackson 序列化器（写 401 JSON 与全局返回体口径一致） */
    private final ObjectMapper objectMapper;

    /** 审计事件发布器（认证失败留痕，评审整改 A9：失败耗时真实计时） */
    private final AuditPublisher auditPublisher;

    /** 匿名放行白名单（构造传入，与 PermissionInterceptor 共享同一份） */
    private final List<String> whitelist;

    /**
     * 构造注入（由 WebMvcConfig 创建实例并传入白名单）。
     *
     * @param tokenProvider       JWT 解析器
     * @param authorizationFacade 权限聚合外观
     * @param objectMapper        Jackson 序列化器
     * @param auditPublisher      审计事件发布器
     * @param whitelist           匿名放行路径列表（精确匹配请求 URI）
     */
    public JwtAuthInterceptor(JwtTokenProvider tokenProvider,
                              AuthorizationFacade authorizationFacade,
                              ObjectMapper objectMapper,
                              AuditPublisher auditPublisher,
                              List<String> whitelist) {
        this.tokenProvider = tokenProvider;
        this.authorizationFacade = authorizationFacade;
        this.objectMapper = objectMapper;
        this.auditPublisher = auditPublisher;
        this.whitelist = whitelist;
    }

    /**
     * 请求前认证：解析 Bearer JWT 并注入 UserContext。
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  目标处理器
     * @return true 放行；false 已写回 401 JSON
     * @throws Exception 写响应失败等 IO 异常
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        long begin = System.nanoTime(); // 认证失败审计真实耗时起点（评审整改 A9）
        // CORS 预检不带凭证，直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        // 白名单精确匹配放行（登录/验证码/刷新/健康轮询）
        if (whitelist.contains(uri)) {
            return true;
        }
        String token = resolveToken(request);
        if (token == null) {
            return reject(response, request, uri, "未登录或凭证缺失",
                    (System.nanoTime() - begin) / 1_000_000L);
        }
        long userId;
        try {
            // 签名/过期/格式校验失败时 JwtTokenProvider 抛 BizException(401)
            userId = tokenProvider.parseUid(token);
        } catch (RuntimeException e) {
            return reject(response, request, uri, e.getMessage(),
                    (System.nanoTime() - begin) / 1_000_000L);
        }
        // 权限快照聚合（userPerms 缓存）；用户被禁用/删除时 Facade 抛 401
        LoginUser user = authorizationFacade.loadLoginUser(userId);
        UserContext.set(user);
        return true;
    }

    /**
     * 认证拒绝统一出口：写 401 JSON + 发布认证失败审计事件（异步落库留痕）。
     *
     * <p>审计口径：module=auth、operation=jwt_reject、result=0、target=请求 URI、
     * durationMs 为 preHandle 实际耗时（评审整改 A9：以 System.nanoTime 差值
     * 替代固定 0L）。匿名扫描/坏 token 会产生审计流水，属预期留痕行为。</p>
     *
     * <p>日志口径（评审整改第 2 轮 #3）：{@code log.debug} 只在本方法输出一次，
     * 不与 {@link #write401} 重复。</p>
     *
     * @param response   当前响应
     * @param request    当前请求
     * @param uri        请求 URI（审计 target）
     * @param message    拒绝原因（审计与响应体共用）
     * @param durationMs preHandle 已耗时毫秒
     * @return 恒 false（终结请求）
     * @throws IOException 写响应失败
     */
    private boolean reject(HttpServletResponse response, HttpServletRequest request, String uri,
                           String message, long durationMs) throws IOException {
        log.debug("[auth] reject: {}", message);
        auditPublisher.publishFail("auth", "jwt_reject", request.getMethod() + " " + uri,
                message, durationMs);
        return write401(response, message);
    }

    /**
     * 请求结束清理 ThreadLocal（坑 4：线程池复用防身份泄漏，不可移除）。
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  目标处理器
     * @param ex       处理过程异常（可为 null）
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        UserContext.clear();
    }

    /**
     * 从请求中提取 access token：优先 Authorization: Bearer 头；
     * SSE 端点回退 ?access_token= query 参数（取舍见类 Javadoc）。
     *
     * @param request 当前请求
     * @return token 字符串；缺失返回 null
     */
    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length()).trim();
        }
        if (SSE_STREAM_PATH.equals(request.getRequestURI())) {
            String queryToken = request.getParameter(SSE_TOKEN_PARAM);
            if (queryToken != null && !queryToken.isBlank()) {
                return queryToken.trim();
            }
        }
        return null;
    }

    /**
     * 写回 401 Result JSON（拦截器内不把异常抛出 Servlet 栈，直接手写响应体）。
     *
     * <p>日志口径（评审整改第 2 轮 #3）：认证拒绝的 {@code log.debug} 由唯一调用方
     * {@link #reject} 统一输出一次，本方法只负责写响应体，不再重复打日志。</p>
     *
     * @param response 当前响应
     * @param message  错误提示
     * @return 恒 false（终结请求）
     * @throws IOException 写响应失败
     */
    private boolean write401(HttpServletResponse response, String message) throws IOException {
        response.setStatus(ErrorCode.UNAUTHORIZED.getCode());
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getWriter(), Result.fail(ErrorCode.UNAUTHORIZED, message));
        return false;
    }
}
