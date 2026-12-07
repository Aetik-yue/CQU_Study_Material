package com.cqu.gradecloud.api.support;

import com.cqu.gradecloud.api.client.AuthInternalClient;
import com.cqu.gradecloud.api.dto.UserAuthDTO;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.lang.Nullable;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.List;

/**
 * 下游业务微服务通用零信任请求上下文拦截器（order=1）。
 *
 * <p>核心职责：</p>
 * <ol>
 *   <li>读取 {@code X-Trace-Id} 写入 {@link UserContext} 与 SLF4J MDC；</li>
 *   <li>核验网关/内部 Feign 注入的 {@code X-Internal-Sign} HMAC-SHA256 签名，
 *       <strong>彻底阻断绕过网关直接访问下游微服务端口伪造身份头的越权行为</strong>；</li>
 *   <li>若请求携带已验证的 {@code X-User-Id}，优先通过本地权限查询器（auth 服务内置）或
 *       {@link AuthInternalClient}（academic/score 远程缓存）加载完整 {@link LoginUser} 写入 {@link UserContext}；</li>
 *   <li>{@code afterCompletion} 强制清理 {@link UserContext} 与 MDC，防止线程复用泄漏。</li>
 * </ol>
 *
 * @author 20240395严浩睿
 */
public class MicroserviceContextInterceptor implements HandlerInterceptor {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final List<String> ANON_WHITELIST = List.of(
            "/api/auth/captcha", "/api/auth/login", "/api/auth/refresh", "/api/ping",
            "/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"
    );

    private final JwtProperties jwtProperties;
    private final ObjectMapper objectMapper;
    private final LocalUserAuthResolver localResolver;
    private final ObjectProvider<AuthInternalClient> authClientProvider;

    public MicroserviceContextInterceptor(JwtProperties jwtProperties,
                                          ObjectMapper objectMapper,
                                          @Nullable LocalUserAuthResolver localResolver,
                                          ObjectProvider<AuthInternalClient> authClientProvider) {
        this.jwtProperties = jwtProperties;
        this.objectMapper = objectMapper;
        this.localResolver = localResolver;
        this.authClientProvider = authClientProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String traceId = request.getHeader(TraceConstants.HEADER_TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            traceId = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }
        UserContext.setTraceId(traceId);
        MDC.put(TraceConstants.MDC_TRACE_KEY, traceId);
        response.setHeader(TraceConstants.HEADER_TRACE_ID, traceId);

        String uri = request.getRequestURI();
        // /internal/** 内部 Feign 调用也必须通过 HMAC 零信任签名核验
        String caller = request.getHeader(TraceConstants.HEADER_INTERNAL_CALLER);
        String ts = request.getHeader(TraceConstants.HEADER_INTERNAL_TS);
        String sign = request.getHeader(TraceConstants.HEADER_INTERNAL_SIGN);
        String userIdHeader = request.getHeader(TraceConstants.HEADER_USER_ID);
        String usernameHeader = request.getHeader(TraceConstants.HEADER_USERNAME);

        boolean isAnonDocOrAuth = false;
        for (String pat : ANON_WHITELIST) {
            if (MATCHER.match(pat, uri)) {
                isAnonDocOrAuth = true;
                break;
            }
        }

        // 校验网关/内部服务 HMAC 签名（除开放端点外均强制零信任签名，防止绕过网关直连端口）
        boolean hasValidInternalSign = InternalSignUtil.verify(
                jwtProperties.getInternalSecret(),
                caller,
                userIdHeader == null ? "" : userIdHeader,
                usernameHeader == null ? "" : usernameHeader,
                ts,
                sign);

        if (!hasValidInternalSign) {
            // 对公开端点若从网关进入一定有有效签名；若是本地直连 Swagger/Actuator 文档，仅允许无用户头访问文档白名单
            if (uri.startsWith("/v3/api-docs") || uri.startsWith("/swagger-ui") || uri.startsWith("/actuator")) {
                return true;
            }
            writeError(response, ErrorCode.FORBIDDEN, "拒绝绕过网关直接访问下游微服务（内部签名校验失败）");
            return false;
        }

        if (userIdHeader != null && !userIdHeader.isBlank()) {
            long uid;
            try {
                uid = Long.parseLong(userIdHeader);
            } catch (NumberFormatException e) {
                writeError(response, ErrorCode.UNAUTHORIZED, "无效的用户身份头");
                return false;
            }
            LoginUser loginUser = resolveUser(uid);
            if (loginUser == null) {
                writeError(response, ErrorCode.UNAUTHORIZED, "账号不存在或已禁用");
                return false;
            }
            UserContext.set(loginUser);
        } else if (!isAnonDocOrAuth && !uri.startsWith("/internal/")) {
            writeError(response, ErrorCode.UNAUTHORIZED, "未登录或凭证已失效");
            return false;
        }
        return true;
    }

    private LoginUser resolveUser(long userId) {
        if (localResolver != null) {
            return localResolver.loadLoginUser(userId);
        }
        AuthInternalClient client = authClientProvider.getIfAvailable();
        if (client == null) {
            return null;
        }
        Result<UserAuthDTO> res = client.getUserAuth(userId);
        if (res == null || res.getCode() != 0 || res.getData() == null) {
            return null;
        }
        UserAuthDTO dto = res.getData();
        return new LoginUser(dto.getUserId(), dto.getUsername(),
                dto.getRoles(), dto.getPermissions(), dto.getDataScope());
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
        MDC.remove(TraceConstants.MDC_TRACE_KEY);
    }

    private void writeError(HttpServletResponse response, ErrorCode code, String msg) throws IOException {
        response.setStatus(code.getCode());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, msg)));
    }
}
