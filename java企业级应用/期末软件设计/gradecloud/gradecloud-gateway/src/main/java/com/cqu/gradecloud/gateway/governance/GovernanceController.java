package com.cqu.gradecloud.gateway.governance;

import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.common.RoleCode;
import com.cqu.gradecloud.security.*;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.*;

/**
 * 微服务治理与监控聚合控制器（网关本地暴露 {@code /api/governance/**}）。
 *
 * <p>特色创新功能落点：向前端治理中心提供 Eureka 注册实例拓扑、各实例 Actuator 健康与
 * JVM 内存探测、网关路由命中率、Resilience4j 熔断器实时状态及熔断降级演练台，
 * 以及基于 {@code X-Trace-Id} 的全链路请求轨迹流。</p>
 *
 * @author 20240395严浩睿
 */
@RestController
@RequestMapping("/api/governance")
public class GovernanceController {

    private final DiscoveryClient discoveryClient;
    private final GatewayMetricsStore metricsStore;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;
    private final WebClient webClient;

    public GovernanceController(DiscoveryClient discoveryClient,
                                GatewayMetricsStore metricsStore,
                                CircuitBreakerRegistry circuitBreakerRegistry,
                                JwtTokenProvider jwtTokenProvider,
                                JwtProperties jwtProperties,
                                WebClient webClient) {
        this.discoveryClient = discoveryClient;
        this.metricsStore = metricsStore;
        this.circuitBreakerRegistry = circuitBreakerRegistry;
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtProperties = jwtProperties;
        this.webClient = webClient;
    }

    /**
     * 校验管理员权限（仅 ADMIN 可访问治理中心）。
     */
    private TokenPayload requireAdmin(ServerWebExchange exchange) {
        String auth = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (auth == null || !auth.startsWith("Bearer ")) {
            throw new com.cqu.gradecloud.common.BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        TokenPayload payload = jwtTokenProvider.parse(auth.substring(7).trim());
        if (!payload.getRoles().contains(RoleCode.ADMIN)) {
            throw new com.cqu.gradecloud.common.BizException(ErrorCode.FORBIDDEN, "仅管理员可访问微服务治理中心");
        }
        return payload;
    }

    /**
     * 获取微服务集群全景监控数据（服务实例拓扑 + 网关流量统计 + 熔断器状态 + 链路追踪）。
     */
    @GetMapping("/overview")
    public Mono<Result<Map<String, Object>>> overview(ServerWebExchange exchange) {
        TokenPayload admin = requireAdmin(exchange);
        List<String> serviceNames = discoveryClient.getServices();
        List<ServiceInstance> allInstances = new ArrayList<>();
        for (String svc : serviceNames) {
            allInstances.addAll(discoveryClient.getInstances(svc));
        }

        return Flux.fromIterable(allInstances)
                .flatMap(inst -> probeInstance(inst, admin))
                .collectList()
                .map(instances -> {
                    Map<String, Object> resp = new LinkedHashMap<>();
                    resp.put("serviceCount", serviceNames.size());
                    resp.put("instanceCount", instances.size());
                    resp.put("instances", instances);
                    resp.put("gatewayStats", Map.of(
                            "totalRequests", metricsStore.getTotalRequests(),
                            "blocked4xx5xx", metricsStore.getBlocked4xx5xx(),
                            "rateLimitedCount", metricsStore.getRateLimitedCount(),
                            "routeHits", metricsStore.getRouteHits()
                    ));
                    List<Map<String, Object>> breakers = new ArrayList<>();
                    for (CircuitBreaker cb : circuitBreakerRegistry.getAllCircuitBreakers()) {
                        CircuitBreaker.Metrics m = cb.getMetrics();
                        breakers.add(Map.of(
                                "name", cb.getName(),
                                "state", cb.getState().name(),
                                "failureRate", m.getFailureRate(),
                                "bufferedCalls", m.getNumberOfBufferedCalls(),
                                "failedCalls", m.getNumberOfFailedCalls()
                        ));
                    }
                    resp.put("circuitBreakers", breakers);
                    resp.put("recentTraces", metricsStore.getRecentTraces());
                    return Result.ok(resp);
                });
    }

    private Mono<Map<String, Object>> probeInstance(ServiceInstance inst, TokenPayload admin) {
        String healthUrl = inst.getUri() + "/actuator/health";
        String memUrl = inst.getUri() + "/actuator/metrics/jvm.memory.used";
        String ts = String.valueOf(System.currentTimeMillis());
        String uid = String.valueOf(admin.getUserId());
        String sign = InternalSignUtil.sign(jwtProperties.getInternalSecret(),
                "gradecloud-gateway", uid, admin.getUsername(), ts);

        Mono<String> healthMono = webClient.get().uri(healthUrl)
                .header(TraceConstants.HEADER_USER_ID, uid)
                .header(TraceConstants.HEADER_USERNAME, admin.getUsername())
                .header(TraceConstants.HEADER_INTERNAL_CALLER, "gradecloud-gateway")
                .header(TraceConstants.HEADER_INTERNAL_TS, ts)
                .header(TraceConstants.HEADER_INTERNAL_SIGN, sign)
                .retrieve()
                .bodyToMono(Map.class)
                .map(m -> String.valueOf(m.getOrDefault("status", "UP")))
                .timeout(Duration.ofSeconds(2))
                .onErrorReturn("DOWN");

        Mono<Double> memMono = webClient.get().uri(memUrl)
                .retrieve()
                .bodyToMono(Map.class)
                .map(m -> {
                    Object ms = m.get("measurements");
                    if (ms instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> first) {
                        Object v = first.get("value");
                        if (v instanceof Number n) {
                            return Math.round(n.doubleValue() / (1024 * 1024) * 10.0) / 10.0;
                        }
                    }
                    return 0.0;
                })
                .timeout(Duration.ofSeconds(2))
                .onErrorReturn(0.0);

        return Mono.zip(healthMono, memMono).map(t -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("serviceId", inst.getServiceId());
            item.put("instanceId", inst.getInstanceId());
            item.put("host", inst.getHost());
            item.put("port", inst.getPort());
            item.put("uri", inst.getUri().toString());
            item.put("status", t.getT1());
            item.put("jvmMemoryMb", t.getT2());
            return item;
        });
    }

    /**
     * 交互式 Resilience4j 熔断降级演练接口（通过网关向 score 服务发起模拟超时/异常或正常探测）。
     */
    @PostMapping("/circuit-drill")
    public Mono<Result<Map<String, Object>>> circuitDrill(
            ServerWebExchange exchange,
            @RequestParam(defaultValue = "false") boolean simulateFailure) {
        TokenPayload admin = requireAdmin(exchange);
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("scoreServiceDrill");
        long t0 = System.currentTimeMillis();

        String ts = String.valueOf(System.currentTimeMillis());
        String uid = String.valueOf(admin.getUserId());
        String sign = InternalSignUtil.sign(jwtProperties.getInternalSecret(),
                "gradecloud-gateway", uid, admin.getUsername(), ts);

        List<ServiceInstance> scoreInstances = discoveryClient.getInstances("gradecloud-score");
        if (scoreInstances.isEmpty()) {
            return Mono.just(Result.ok(Map.of(
                    "degraded", true,
                    "breakerState", cb.getState().name(),
                    "elapsedMs", System.currentTimeMillis() - t0,
                    "message", "Eureka 注册表中暂无 gradecloud-score 实例，直接触发本地降级兜底"
            )));
        }

        String url = scoreInstances.get(0).getUri() + "/internal/scores/health-probe?simulateFailure=" + simulateFailure;
        Mono<Result> call = webClient.get().uri(url)
                .header(TraceConstants.HEADER_USER_ID, uid)
                .header(TraceConstants.HEADER_USERNAME, admin.getUsername())
                .header(TraceConstants.HEADER_INTERNAL_CALLER, "gradecloud-gateway")
                .header(TraceConstants.HEADER_INTERNAL_TS, ts)
                .header(TraceConstants.HEADER_INTERNAL_SIGN, sign)
                .retrieve()
                .bodyToMono(Result.class)
                .timeout(Duration.ofSeconds(2));

        return call.transformDeferred(io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator.of(cb))
                .map(r -> {
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("degraded", false);
                    data.put("breakerState", cb.getState().name());
                    data.put("elapsedMs", System.currentTimeMillis() - t0);
                    data.put("message", "远程探测 gradecloud-score 成功：" + r.getMessage());
                    return Result.ok(data);
                })
                .onErrorResume(err -> {
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("degraded", true);
                    data.put("breakerState", cb.getState().name());
                    data.put("elapsedMs", System.currentTimeMillis() - t0);
                    data.put("message", "已触发 Resilience4j 快速失败降级兜底（原因：" + err.getClass().getSimpleName() + "）");
                    return Mono.just(Result.ok(data));
                });
    }

    /**
     * 网关健康兜底端点（当下游微服务不可用且触发路由 circuitBreaker 时转入此返回 503 标准 JSON）。
     */
    @RequestMapping("/fallback")
    public Mono<Result<Void>> gatewayFallback() {
        return Mono.just(Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "下游微服务暂时不可用，网关熔断降级生效"));
    }

    /**
     * 异常统一处理（网关本地控制器）。
     */
    @ExceptionHandler(com.cqu.gradecloud.common.BizException.class)
    public org.springframework.http.ResponseEntity<Result<Void>> handleBiz(com.cqu.gradecloud.common.BizException e) {
        return org.springframework.http.ResponseEntity.status(e.getErrorCode().getCode())
                .body(Result.fail(e.getErrorCode(), e.getMessage()));
    }
}
