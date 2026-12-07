package com.cqu.webgrade.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 接口限流过滤器（滑动窗口算法，P1 特色）。
 * <p>
 * 规则：/login 的 POST 10 次/分钟/IP；其余 300 次/分钟/IP。
 * 超限返回 429（页面或 JSON），并周期性清理过期窗口防内存膨胀。
 */
public class RateLimitFilter implements Filter {

    private static final int LOGIN_LIMIT = 10;
    private static final int GLOBAL_LIMIT = 300;
    private static final long WINDOW_MS = 60_000L;

    /** key = rule|ip → 窗口内请求时间戳队列 */
    private final Map<String, Deque<Long>> windows = new ConcurrentHashMap<>();
    private volatile long lastCleanup = System.currentTimeMillis();

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        String ip = clientIp(request);
        boolean isLogin = "/login".equals(path(request)) && "POST".equalsIgnoreCase(request.getMethod());
        int limit = isLogin ? LOGIN_LIMIT : GLOBAL_LIMIT;
        String rule = isLogin ? "login" : "global";

        cleanupIfNeeded();

        Deque<Long> window = windows.computeIfAbsent(rule + "|" + ip, k -> new ArrayDeque<>());
        long now = System.currentTimeMillis();
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() > WINDOW_MS) {
                window.pollFirst();
            }
            if (window.size() >= limit) {
                response.setStatus(429);
                if (isAjax(request)) {
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"ok\":false,\"code\":429,\"msg\":\"请求过于频繁，请稍后再试\"}");
                } else {
                    response.sendRedirect(request.getContextPath() + "/error/429.html");
                }
                return;
            }
            window.addLast(now);
        }
        chain.doFilter(req, res);
    }

    /** 每 60 秒或窗口表过大时全表清理 */
    private void cleanupIfNeeded() {
        long now = System.currentTimeMillis();
        if (now - lastCleanup < WINDOW_MS && windows.size() < 10_000) {
            return;
        }
        lastCleanup = now;
        Iterator<Map.Entry<String, Deque<Long>>> it = windows.entrySet().iterator();
        while (it.hasNext()) {
            Deque<Long> w = it.next().getValue();
            synchronized (w) {
                if (w.isEmpty() || now - w.peekLast() > WINDOW_MS) {
                    it.remove();
                }
            }
        }
    }

    private static String path(HttpServletRequest r) {
        String uri = r.getRequestURI();
        String ctx = r.getContextPath();
        return uri.startsWith(ctx) ? uri.substring(ctx.length()) : uri;
    }

    private static boolean isAjax(HttpServletRequest r) {
        return "XMLHttpRequest".equals(r.getHeader("X-Requested-With"))
                || r.getHeader("X-CSRF-Token") != null
                || path(r).startsWith("/api/");
    }

    /** 提取客户端 IP（本机部署直连场景，无代理链） */
    static String clientIp(HttpServletRequest r) {
        String xff = r.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String addr = r.getRemoteAddr();
        return "0:0:0:0:0:0:0:1".equals(addr) ? "127.0.0.1" : addr;
    }
}
