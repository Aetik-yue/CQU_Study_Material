package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.entity.Resource;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 资源管理 Servlet（/admin/resources，rbac:res，ADMIN）。
 */
@WebServlet(name = "ResourceServlet", urlPatterns = "/admin/resources")
public class ResourceServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        var dao = AppContext.get().resourceDao();
        switch (act) {
            case "save" -> {
                Resource r = new Resource();
                r.setResourceName(req.getParameter("resourceName"));
                r.setResourceCode(req.getParameter("resourceCode"));
                r.setResourceType(req.getParameter("resourceType"));
                r.setResourcePath(req.getParameter("resourcePath"));
                r.setDescription(req.getParameter("description"));
                dao.insert(r);
                flash(req.getSession(), "资源已创建");
                resp.sendRedirect("../admin/resources");
            }
            case "delete" -> {
                dao.delete(StudentServlet.longParam(req, "id"));
                flash(req.getSession(), "资源已删除");
                resp.sendRedirect("../admin/resources");
            }
            default -> {
                int pageNo = StudentServlet.pageNo(req);
                String keyword = req.getParameter("keyword");
                var rows = dao.page(keyword, (pageNo - 1) * AppConstants.DEFAULT_PAGE_SIZE, AppConstants.DEFAULT_PAGE_SIZE);
                var page = new com.cqu.webgrade.domain.dto.PageVO<>(pageNo, AppConstants.DEFAULT_PAGE_SIZE,
                        dao.count(keyword), rows);
                prepareView(req);
                req.setAttribute("page", page);
                req.setAttribute("keyword", keyword);
                req.getRequestDispatcher("/WEB-INF/views/rbac/res/list.jsp").forward(req, resp);
            }
        }
    }
}
