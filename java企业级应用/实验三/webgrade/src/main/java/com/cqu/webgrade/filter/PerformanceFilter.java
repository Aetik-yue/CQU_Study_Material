package com.cqu.webgrade.filter;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.event.AuditEvent;
import com.cqu.webgrade.event.EventBus;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * 性能过滤器（责任链第六环）：页面访问计时，异步写审计（duration_ms）。
 * <p>
 * 与 ServiceProxyFactory 审计切面互补：本过滤器记录"页面访问"耗时，
 * 切面记录"业务写操作"；审计页可按耗时排序发现慢页面。
 */
public class PerformanceFilter implements Filter {

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        String path = path(request);

        if (path.startsWith("/static") || path.equals("/captcha")) {
            chain.doFilter(req, res);
            return;
        }

        long start = System.currentTimeMillis();
        try {
            chain.doFilter(req, res);
        } finally {
            long cost = System.currentTimeMillis() - start;
            Object u = request.getSession(false) == null ? null
                    : request.getSession(false).getAttribute(AppConstants.SESSION_USER);
            String username = u instanceof LoginUser lu ? lu.getUsername() : "anonymous";
            Long userId = u instanceof LoginUser lu2 ? lu2.getId() : null;
            EventBus.getInstance().post(AuditEvent.success(userId, username, "访问",
                    request.getMethod(), path + (request.getQueryString() == null ? ""
                            : "?" + request.getQueryString()),
                    null, cost));
        }
    }

    private static String path(HttpServletRequest r) {
        String uri = r.getRequestURI();
        String ctx = r.getContextPath();
        return uri.startsWith(ctx) ? uri.substring(ctx.length()) : uri;
    }
}
