package com.cqu.webgrade.filter;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.config.UrlPermissionMap;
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
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * 权限过滤器（责任链第五环，RBAC 核心）：URL 级鉴权。
 * <p>
 * 由 {@link UrlPermissionMap} 把请求路径映射为权限码（或组），
 * 未命中映射的路径仅需登录；命中但无码 → 403（页面/JSON）+ 审计 FAILURE。
 */
public class PermissionFilter implements Filter {

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        String[] codes = UrlPermissionMap.resolve(path(request));
        if (codes == null) {
            chain.doFilter(req, res);
            return;
        }

        Object u = request.getSession().getAttribute(AppConstants.SESSION_USER);
        if (u instanceof LoginUser lu) {
            for (String code : codes) {
                if (lu.hasPermission(code)) {
                    chain.doFilter(req, res);
                    return;
                }
            }
            // 无权访问
            EventBus.getInstance().post(AuditEvent.failure(lu.getId(), lu.getUsername(),
                    "鉴权", "ACCESS_DENIED", path(request),
                    "缺少权限码 " + String.join("/", codes), 0));
            deny(request, response);
            return;
        }
        // 未登录（正常已被 LoginFilter 拦下，防御性兜底）
        deny(request, response);
    }

    private void deny(HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        if (isAjax(request)) {
            response.setStatus(403);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"ok\":false,\"code\":403,\"msg\":\"无权访问该资源\"}");
        } else {
            request.getRequestDispatcher("/WEB-INF/views/error/403.jsp")
                    .forward(request, response);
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
}
