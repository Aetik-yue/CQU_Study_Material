package com.cqu.gradecloud.gateway.governance;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * 网关实时流量、路由命中计数与分布式调用链环形缓冲区（线程安全、零持久化开销）。
 *
 * @author 20240395严浩睿
 */
@Component
public class GatewayMetricsStore {

    private static final int MAX_TRACES = 60;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private final LongAdder totalRequests = new LongAdder();
    private final LongAdder blocked4xx5xx = new LongAdder();
    private final LongAdder rateLimitedCount = new LongAdder();
    private final Map<String, AtomicLong> routeHitMap = new ConcurrentHashMap<>();
    private final Deque<TraceRecord> recentTraces = new ConcurrentLinkedDeque<>();

    public void record(String traceId, String method, String path, String targetService,
                       String username, int status, long latencyMs) {
        totalRequests.increment();
        if (status >= 400) {
            blocked4xx5xx.increment();
        }
        if (status == 429) {
            rateLimitedCount.increment();
        }
        String svc = targetService == null ? "gateway-local" : targetService;
        routeHitMap.computeIfAbsent(svc, k -> new AtomicLong(0)).incrementAndGet();

        TraceRecord rec = new TraceRecord();
        rec.setTraceId(traceId);
        rec.setMethod(method);
        rec.setPath(path);
        rec.setTargetService(svc);
        rec.setUsername(username == null || username.isBlank() ? "anonymous" : username);
        rec.setStatusCode(status);
        rec.setLatencyMs(latencyMs);
        rec.setTimestamp(LocalDateTime.now().format(FMT));
        recentTraces.addFirst(rec);
        while (recentTraces.size() > MAX_TRACES) {
            recentTraces.pollLast();
        }
    }

    public long getTotalRequests() { return totalRequests.sum(); }
    public long getBlocked4xx5xx() { return blocked4xx5xx.sum(); }
    public long getRateLimitedCount() { return rateLimitedCount.sum(); }

    public Map<String, Long> getRouteHits() {
        Map<String, Long> copy = new ConcurrentHashMap<>();
        routeHitMap.forEach((k, v) -> copy.put(k, v.get()));
        return copy;
    }

    public List<TraceRecord> getRecentTraces() {
        return new ArrayList<>(recentTraces);
    }
}
