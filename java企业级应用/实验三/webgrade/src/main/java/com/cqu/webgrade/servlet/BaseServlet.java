package com.cqu.webgrade.servlet;

import com.cqu.webgrade.exception.BizException;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.PrintWriter;

/**
 * 业务 Servlet 基类（模板方法模式）。
 * <p>
 * 统一约定：①action 参数名 act（缺省 list）②异常统一捕获——
 * AJAX 返回 JSON、普通请求 forward 错误提示 ③flash 消息（PRG 一次性提示）。
 * 子类实现 {@link #dispatch} 按 act 分发到私有方法。
 */
public abstract class BaseServlet extends HttpServlet {

    @Override
    protected final void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        handle(req, resp);
    }

    @Override
    protected final void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        handle(req, resp);
    }

    /** 模板方法：act 分发 + 统一异常处理 */
    private void handle(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String act = req.getParameter("act");
        if (act == null || act.isBlank()) {
            act = "list";
        }
        try {
            dispatch(act, req, resp);
        } catch (BizException e) {
            renderError(req, resp, e.getCode(), e.getMessage());
        } catch (Exception e) {
            logger().error("未预期异常: {} act={}", getClass().getSimpleName(), act, e);
            renderError(req, resp, 500, "系统繁忙，请稍后重试");
        }
    }

    /** 子类按 act 分发 */
    protected abstract void dispatch(String act, HttpServletRequest req, HttpServletResponse resp)
            throws Exception;

    // ===== 公共工具 =====

    /** 渲染页面前：装配动态菜单 + flash 消息（header.jsp 约定的 request 属性） */
    protected void prepareView(HttpServletRequest req) {
        var su = req.getSession().getAttribute(com.cqu.webgrade.config.AppConstants.SESSION_USER);
        if (su instanceof com.cqu.webgrade.domain.dto.LoginUser lu) {
            req.setAttribute("menuGroups", com.cqu.webgrade.service.MenuService.forCurrent(lu));
        }
        Object f = req.getSession().getAttribute(com.cqu.webgrade.config.AppConstants.SESSION_FLASH);
        if (f != null) {
            req.setAttribute("flashMsg", f);
            req.getSession().removeAttribute(com.cqu.webgrade.config.AppConstants.SESSION_FLASH);
        }
    }

    /** 当前登录用户（业务 Servlet 均在登录态下运行） */
    protected com.cqu.webgrade.domain.dto.LoginUser currentUser(HttpServletRequest req) {
        return (com.cqu.webgrade.domain.dto.LoginUser) req.getSession()
                .getAttribute(com.cqu.webgrade.config.AppConstants.SESSION_USER);
    }

    /** 渲染错误：AJAX→JSON；普通请求→403/500 错误页（带消息） */
    protected void renderError(HttpServletRequest req, HttpServletResponse resp, int code, String msg)
            throws IOException, ServletException {
        if (isAjax(req)) {
            resp.setStatus(code >= 400 && code < 600 ? code : 500);
            resp.setContentType("application/json;charset=UTF-8");
            resp.getWriter().write("{\"ok\":false,\"code\":" + code
                    + ",\"msg\":" + jsonQuote(msg) + "}");
        } else {
            req.setAttribute("errMsg", msg);
            req.getRequestDispatcher(code == 403
                    ? "/WEB-INF/views/error/403.jsp"
                    : "/WEB-INF/views/error/500.jsp").forward(req, resp);
        }
    }

    /** PRG flash 消息（写入 session，下次 GET 页面读取后清除） */
    protected void flash(HttpSession session, String msg) {
        session.setAttribute(AppConstantsHolder.FLASH, msg);
    }

    /** 读取并清除 flash 消息 */
    protected String takeFlash(HttpSession session) {
        Object m = session.getAttribute(AppConstantsHolder.FLASH);
        if (m != null) {
            session.removeAttribute(AppConstantsHolder.FLASH);
        }
        return m == null ? null : m.toString();
    }

    protected void setListAttrs(HttpServletRequest req, Object page, String keyword, String flashMsg) {
        req.setAttribute("page", page);
        req.setAttribute("keyword", keyword);
        req.setAttribute("flashMsg", flashMsg);
    }

    static boolean isAjax(HttpServletRequest r) {
        return "XMLHttpRequest".equals(r.getHeader("X-Requested-With"))
                || r.getHeader("X-CSRF-Token") != null
                || r.getRequestURI().contains("/api/");
    }

    /** 简易 JSON 字符串转义 */
    static String jsonQuote(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    /** 输出 JSON 响应 */
    protected void writeJson(HttpServletResponse resp, String json) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        PrintWriter w = resp.getWriter();
        w.write(json);
        w.flush();
    }

    /** 取 logger（日志用） */
    private org.slf4j.Logger logger() {
        return org.slf4j.LoggerFactory.getLogger(getClass());
    }

    /** 常量延迟引用（避免循环依赖样式问题） */
    static final class AppConstantsHolder {
        static final String FLASH = com.cqu.webgrade.config.AppConstants.SESSION_FLASH;
    }
}
