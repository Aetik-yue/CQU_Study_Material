package com.cqu.webgrade.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 应用未就绪提示（数据库未启动时的 fail-soft 引导页）。
 */
@WebServlet(name = "NotReadyServlet", urlPatterns = "/notready")
public class NotReadyServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Object err = req.getServletContext().getAttribute("APP_ERROR");
        req.setAttribute("errMsg", err == null ? "未知错误" : err.toString());
        req.getRequestDispatcher("/WEB-INF/views/error/notready.jsp").forward(req, resp);
    }
}
