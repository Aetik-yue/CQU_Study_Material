package com.cqu.gradecloud.gateway.filter;

import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.gateway.governance.GatewayMetricsStore;
import com.cqu.gradecloud.security.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Spring Cloud Gateway 全局边缘安全、令牌桶限流、零信任 HMAC 签发与链路追踪过滤器。
 *
 * <p>核心流水线：</p>
 * <ol>
 *   <li>生成或继承 16 位 {@code X-Trace-Id}；</li>
 *   <li><strong>清洗客户端伪造的所有内部头</strong>（X-User-Id/X-Internal-Sign 等），防请求头注入攻击；</li>
 *   <li>内存滑动令牌桶限流（单 IP 每秒最多 80 次请求，突发 160）；</li>
 *   <li>对非白名单的 {@code /api/**} 请求统一执行边缘 JWT 验签（含 SSE query {@code ?access_token=} 口子）；</li>
 *   <li>使用 {@link InternalSignUtil} 签发带 5 分钟时间戳的 {@code X-Internal-Sign} 下发下游微服务；</li>
 *   <li>请求结束后采集耗时与状态码进入 {@link GatewayMetricsStore} 供治理中心实时监控。</li>
 * </ol>
 *
 * @author 20240395严浩睿
 */
@Component
public class GatewaySecurityAndTraceFilter implements GlobalFilter, Ordered {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final List<String> WHITELIST = List.of(
            "/api/auth/captcha", "/api/auth/login", "/api/auth/refresh", "/api/ping",
            "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
            "/auth-docs/**", "/academic-docs/**", "/score-docs/**",
            "/actuator/**"
    );

    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;
    private final ObjectMapper objectMapper;
    private final GatewayMetricsStore metricsStore;

    /** 轻量级单 IP 令牌桶状态表 */
    private final Map<String, double[]> ipBuckets = new ConcurrentHashMap<>();

    public GatewaySecurityAndTraceFilter(JwtTokenProvider jwtTokenProvider,
                                         JwtProperties jwtProperties,
                                         ObjectMapper objectMapper,
                                         GatewayMetricsStore metricsStore) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtProperties = jwtProperties;
        this.objectMapper = objectMapper;
        this.metricsStore = metricsStore;
    }

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startNs = System.nanoTime();
        ServerHttpRequest req = exchange.getRequest();
        String path = req.getURI().getPath();
        String method = req.getMethod().name();

        String traceId = req.getHeaders().getFirst(TraceConstants.HEADER_TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }
        final String finalTraceId = traceId;
        exchange.getResponse().getHeaders().set(TraceConstants.HEADER_TRACE_ID, finalTraceId);

        if ("OPTIONS".equalsIgnoreCase(method)) {
            return chain.filter(exchange);
        }

        // 静态资源直放
        if (!path.startsWith("/api/") && !path.startsWith("/v3/") && !path.startsWith("/swagger-ui")
                && !path.startsWith("/actuator")) {
            return chain.filter(exchange);
        }

        // 1. 令牌桶限流（每秒补充 80，桶容量 160）
        String clientIp = req.getRemoteAddress() == null ? "local" : req.getRemoteAddress().getAddress().getHostAddress();
        if (!tryAcquireToken(clientIp)) {
            metricsStore.record(finalTraceId, method, path, "rate-limiter", "anonymous", 429, 1L);
            return writeError(exchange.getResponse(), ErrorCode.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS.getMessage());
        }

        boolean isWhitelisted = false;
        for (String pat : WHITELIST) {
            if (MATCHER.match(pat, path)) {
                isWhitelisted = true;
                break;
            }
        }

        // 2. 边缘 JWT 解析
        TokenPayload payload = null;
        String token = extractBearer(req);
        if (token == null && path.startsWith("/api/notifications/stream")) {
            token = req.getQueryParams().getFirst("access_token");
        }

        if (token != null && !token.isBlank()) {
            try {
                payload = jwtTokenProvider.parse(token);
            } catch (BizException ex) {
                if (!isWhitelisted) {
                    metricsStore.record(finalTraceId, method, path, "gateway-auth", "invalid-token", 401, 1L);
                    return writeError(exchange.getResponse(), ErrorCode.UNAUTHORIZED, ex.getMessage());
                }
            }
        } else if (!isWhitelisted) {
            metricsStore.record(finalTraceId, method, path, "gateway-auth", "anonymous", 401, 1L);
            return writeError(exchange.getResponse(), ErrorCode.UNAUTHORIZED, "缺少有效 Bearer Token");
        }

        // 3. 剥离客户端可能伪造的内部头，注入经过校验的身份上下文与 HMAC 内部信任签名
        final TokenPayload verifiedUser = payload;
        String uid = verifiedUser == null ? "" : String.valueOf(verifiedUser.getUserId());
        String uname = verifiedUser == null ? "" : verifiedUser.getUsername();
        String roles = verifiedUser == null ? "" : String.join(",", verifiedUser.getRoles());
        String ts = String.valueOf(System.currentTimeMillis());
        String sign = InternalSignUtil.sign(
                jwtProperties.getInternalSecret(), "gradecloud-gateway", uid, uname, ts);

        ServerHttpRequest mutatedReq = req.mutate().headers(h -> {
            h.remove(TraceConstants.HEADER_USER_ID);
            h.remove(TraceConstants.HEADER_USERNAME);
            h.remove(TraceConstants.HEADER_USER_ROLES);
            h.remove(TraceConstants.HEADER_INTERNAL_CALLER);
            h.remove(TraceConstants.HEADER_INTERNAL_TS);
            h.remove(TraceConstants.HEADER_INTERNAL_SIGN);
            h.set(TraceConstants.HEADER_TRACE_ID, finalTraceId);
            h.set(TraceConstants.HEADER_INTERNAL_CALLER, "gradecloud-gateway");
            h.set(TraceConstants.HEADER_INTERNAL_TS, ts);
            h.set(TraceConstants.HEADER_INTERNAL_SIGN, sign);
            if (verifiedUser != null) {
                h.set(TraceConstants.HEADER_USER_ID, uid);
                h.set(TraceConstants.HEADER_USERNAME, uname);
                h.set(TraceConstants.HEADER_USER_ROLES, roles);
            }
        }).build();

        return chain.filter(exchange.mutate().request(mutatedReq).build())
                .doFinally(sig -> {
                    long latencyMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
                    int status = exchange.getResponse().getStatusCode() == null
                            ? 200 : exchange.getResponse().getStatusCode().value();
                    Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
                    String target = route == null ? "gateway" : route.getId();
                    metricsStore.record(finalTraceId, method, path, target, uname, status, latencyMs);
                });
    }

    private String extractBearer(ServerHttpRequest req) {
        String auth = req.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        return null;
    }

    private synchronized boolean tryAcquireToken(String ip) {
        long now = System.currentTimeMillis();
        double[] bucket = ipBuckets.computeIfAbsent(ip, k -> new double[]{160.0, (double) now});
        double elapsedSec = (now - bucket[1]) / 1000.0;
        bucket[0] = Math.min(160.0, bucket[0] + elapsedSec * 80.0);
        bucket[1] = now;
        if (bucket[0] >= 1.0) {
            bucket[0] -= 1.0;
            return true;
        }
        return false;
    }

    private Mono<Void> writeError(ServerHttpResponse response, ErrorCode code, String msg) {
        response.setStatusCode(HttpStatus.valueOf(code.getCode()));
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsString(Result.fail(code, msg)).getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException e) {
            bytes = ("{\"code\":" + code.getCode() + ",\"message\":\"" + msg + "\"}").getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buf = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buf));
    }
}
