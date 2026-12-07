package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.config.AppConstants;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 审计日志 Servlet（/admin/audit，rbac:audit，ADMIN）：多条件筛选 + 分页。
 * 三个来源：页面访问（PerformanceFilter）/ 业务写操作（动态代理切面）/ 安全事件（CSRF、限流、越权）。
 */
@WebServlet(name = "AuditServlet", urlPatterns = "/admin/audit")
public class AuditServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        int pageNo = StudentServlet.pageNo(req);
        String username = req.getParameter("username");
        String module = req.getParameter("module");
        String result = req.getParameter("result");
        boolean hidePolling = !"1".equals(req.getParameter("poll"));
        var dao = AppContext.get().auditLogDao();
        var rows = dao.page(username, module, result, hidePolling,
                (pageNo - 1) * AppConstants.DEFAULT_PAGE_SIZE, AppConstants.DEFAULT_PAGE_SIZE);
        var page = new com.cqu.webgrade.domain.dto.PageVO<>(pageNo, AppConstants.DEFAULT_PAGE_SIZE,
                dao.count(username, module, result, hidePolling), rows);
        prepareView(req);
        req.setAttribute("hidePolling", hidePolling);
        req.setAttribute("page", page);
        req.setAttribute("qUsername", username);
        req.setAttribute("qModule", module);
        req.setAttribute("qResult", result);
        req.getRequestDispatcher("/WEB-INF/views/rbac/audit/list.jsp").forward(req, resp);
    }
}
