package com.cqu.webgrade.filter;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.dao.UserDao;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.security.RememberMeService;
import com.cqu.webgrade.service.ServiceProxyFactory;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;

/**
 * 登录过滤器（责任链第四环）：未登录拦截 + 记住我自动登录（P1 特色）。
 * <p>
 * 放行：/login、/captcha、/static、/error、/（index 跳转）。
 * 自动登录：无会话但有 rm_token Cookie → 校验哈希表 → 装配会话 →
 * changeSessionId 防会话固定 → token 轮换 → 审计"自动登录"。
 */
public class LoginFilter implements Filter {

    private static final String[] PUBLIC_PATHS = {"/login", "/captcha", "/static/", "/error", "/notready"};

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        String path = path(request);

        // 应用未就绪（数据库未启动）：一切请求引导到提示页
        Object ready = request.getServletContext().getAttribute("APP_READY");
        if (!Boolean.TRUE.equals(ready) && !path.startsWith("/notready")) {
            response.sendRedirect(request.getContextPath() + "/notready");
            return;
        }

        if (isPublic(path)) {
            chain.doFilter(req, res);
            return;
        }

        HttpSession session = request.getSession(true);
        Object user = session.getAttribute(AppConstants.SESSION_USER);
        if (user instanceof LoginUser lu) {
            try {
                // 绑定当前用户上下文：动态代理审计切面从此取操作人
                ServiceProxyFactory.CurrentUserHolder.set(lu);
                chain.doFilter(req, res);
            } finally {
                ServiceProxyFactory.CurrentUserHolder.clear();
            }
            return;
        }

        // 尝试记住我自动登录
        if (tryRememberMe(request, response, session)) {
            try {
                ServiceProxyFactory.CurrentUserHolder.set(
                        (LoginUser) request.getSession().getAttribute(AppConstants.SESSION_USER));
                chain.doFilter(req, res);
            } finally {
                ServiceProxyFactory.CurrentUserHolder.clear();
            }
            return;
        }

        // 未登录：AJAX 401 JSON，普通请求 302 登录页
        if (isAjax(request)) {
            response.setStatus(401);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"ok\":false,\"code\":401,\"msg\":\"请先登录\"}");
        } else {
            response.sendRedirect(request.getContextPath() + "/login");
        }
    }

    /** 记住我自动登录；成功返回 true */
    private boolean tryRememberMe(HttpServletRequest request, HttpServletResponse response, HttpSession session) {
        String token = cookieValue(request, AppConstants.COOKIE_REMEMBER);
        if (token == null) {
            return false;
        }
        try {
            RememberMeService rm = new RememberMeService(com.cqu.webgrade.config.AppContext.get().jdbc());
            RememberMeService.VerifyResult vr = rm.verify(token);
            if (vr == null) {
                clearCookie(response);
                return false;
            }
            UserDao userDao = com.cqu.webgrade.config.AppContext.get().userDao();
            var u = userDao.findById(vr.userId());
            if (u == null || !u.isEnabled()) {
                clearCookie(response);
                return false;
            }
            UserServiceHolder.instance().markLoginOk(u.getId(), u.getUsername());

            // 防会话固定：换 id 后重放会话属性
            String csrf = (String) session.getAttribute(AppConstants.SESSION_CSRF);
            request.changeSessionId();
            session = request.getSession(true);
            if (csrf != null) {
                session.setAttribute(AppConstants.SESSION_CSRF, csrf);
            }
            LoginUser lu = UserServiceHolder.instance().assemble(u);
            session.setAttribute(AppConstants.SESSION_USER, lu);

            // token 轮换写回 Cookie
            Cookie c = new Cookie(AppConstants.COOKIE_REMEMBER, vr.newToken());
            c.setHttpOnly(true);
            c.setPath(request.getContextPath().isEmpty() ? "/" : request.getContextPath());
            c.setMaxAge(AppConstants.REMEMBER_TTL_SECONDS);
            response.addCookie(c);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void clearCookie(HttpServletResponse response) {
        Cookie c = new Cookie(AppConstants.COOKIE_REMEMBER, "");
        c.setMaxAge(0);
        c.setPath("/");
        response.addCookie(c);
    }

    private static String cookieValue(HttpServletRequest r, String name) {
        Cookie[] cs = r.getCookies();
        if (cs == null) {
            return null;
        }
        for (Cookie c : cs) {
            if (name.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    static boolean isPublic(String path) {
        for (String p : PUBLIC_PATHS) {
            if (path.equals(p) || path.startsWith(p)) {
                return true;
            }
        }
        return path.equals("/");
    }

    private static String path(HttpServletRequest r) {
        String uri = r.getRequestURI();
        String ctx = r.getContextPath();
        return uri.startsWith(ctx) ? uri.substring(ctx.length()) : uri;
    }

    private static boolean isAjax(HttpServletRequest r) {
        return "XMLHttpRequest".equals(r.getHeader("X-Requested-With"))
                || path(r).startsWith("/api/");
    }

    /** 用户服务延迟持有者（AppContext 就绪后创建；AuthServlet 复用） */
    public static final class UserServiceHolder {
        private static volatile com.cqu.webgrade.service.UserServiceOps instance;

        public static com.cqu.webgrade.service.UserServiceOps instance() {            if (instance == null) {
                synchronized (UserServiceHolder.class) {
                    if (instance == null) {
                        var ctx = com.cqu.webgrade.config.AppContext.get();
                        var svc = new com.cqu.webgrade.service.UserService(ctx.userDao(), ctx.teacherDao(),
                                ctx.studentDao(), ctx.passwordEncoder(), ctx.eventBus());
                        instance = com.cqu.webgrade.service.ServiceProxyFactory.wrap(
                                com.cqu.webgrade.service.UserServiceOps.class, svc);
                    }
                }
            }
            return instance;
        }
    }
}
