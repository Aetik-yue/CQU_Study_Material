package com.cqu.webgrade.servlet.auth;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.filter.CsrfTokenFilter;
import com.cqu.webgrade.filter.LoginFilter;
import com.cqu.webgrade.security.RememberMeService;
import com.cqu.webgrade.servlet.BaseServlet;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * 认证 Servlet：GET 登录页 / POST 登录提交 / act=logout 登出。
 * <p>
 * 登录流程：验证码 → 账号密码（UserService，含失败锁定）→
 * changeSessionId 防会话固定 → 装配会话 → 可选记住我 Cookie → 重定向工作台。
 */
@WebServlet(name = "AuthServlet", urlPatterns = "/login")
public class AuthServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        switch (act) {
            case "logout" -> doLogout(req, resp);
            case "login" -> doLogin(req, resp);       // POST 提交（表单带 act=login）
            default -> showLoginPage(req, resp);      // GET 登录页
        }
    }

    /** 登录页（已登录则直接进工作台） */
    private void showLoginPage(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Object u = req.getSession(false) == null ? null
                : req.getSession(false).getAttribute(AppConstants.SESSION_USER);
        if (u instanceof LoginUser) {
            resp.sendRedirect(req.getContextPath() + "/dashboard");
            return;
        }
        req.setAttribute("errMsg", takeFlash(req.getSession()));
        req.getRequestDispatcher("/WEB-INF/views/auth/login.jsp").forward(req, resp);
    }

    /** 登录提交 */
    private void doLogin(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        String username = req.getParameter("username");
        String password = req.getParameter("password");
        String captcha = req.getParameter("captcha");
        boolean remember = "on".equals(req.getParameter("remember"));
        HttpSession session = req.getSession(true);

        // ① 验证码校验（用后即失效，防重放；失败回登录页）
        String expected = (String) session.getAttribute(AppConstants.SESSION_CAPTCHA);
        session.removeAttribute(AppConstants.SESSION_CAPTCHA);
        if (expected == null || captcha == null || !expected.equalsIgnoreCase(captcha.trim())) {
            session.setAttribute(AppConstants.SESSION_FLASH, "验证码错误");
            resp.sendRedirect("login");
            return;
        }

        // ② 账号密码（UserService 已由代理包装，自动审计）
        try {
            LoginUser lu = LoginFilter.UserServiceHolder.instance().login(username, password);

            // ③ 防会话固定：换 session id，重放 CSRF token
            String csrf = (String) session.getAttribute(AppConstants.SESSION_CSRF);
            req.changeSessionId();
            session = req.getSession(true);
            if (csrf != null) {
                session.setAttribute(AppConstants.SESSION_CSRF, csrf);
            }
            CsrfTokenFilter.rotate(session);
            session.setAttribute(AppConstants.SESSION_USER, lu);

            // ④ 记住我：签发 token 写 HttpOnly Cookie
            if (remember) {
                RememberMeService rm = new RememberMeService(
                        com.cqu.webgrade.config.AppContext.get().jdbc());
                rm.cleanupExpired();
                String token = rm.issue(lu.getId());
                Cookie c = new Cookie(AppConstants.COOKIE_REMEMBER, token);
                c.setHttpOnly(true);
                c.setPath(req.getContextPath().isEmpty() ? "/" : req.getContextPath());
                c.setMaxAge(AppConstants.REMEMBER_TTL_SECONDS);
                resp.addCookie(c);
            }

            resp.sendRedirect(req.getContextPath() + "/dashboard");
        } catch (com.cqu.webgrade.exception.BizException e) {
            session.setAttribute(AppConstants.SESSION_FLASH, e.getMessage());
            resp.sendRedirect("login");
        }
    }

    /** 登出：作废记住我 token → 失效会话 → 回登录页 */
    private void doLogout(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        String token = cookieValue(req, AppConstants.COOKIE_REMEMBER);
        if (token != null) {
            new RememberMeService(com.cqu.webgrade.config.AppContext.get().jdbc()).revoke(token);
        }
        var cu = com.cqu.webgrade.service.ServiceProxyFactory.CurrentUserHolder.get();
        com.cqu.webgrade.config.AppContext.get().eventBus().post(
                com.cqu.webgrade.event.AuditEvent.success(
                        cu == null ? null : cu.getId(), cu == null ? null : cu.getUsername(),
                        "认证", "LOGOUT", cu == null ? "-" : cu.getUsername(), null, 0));
        req.getSession(false).invalidate();
        resp.sendRedirect(req.getContextPath() + "/login");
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
}
