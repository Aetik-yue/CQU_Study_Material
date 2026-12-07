package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.entity.Permission;
import com.cqu.webgrade.exception.BizException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 权限管理 Servlet（/admin/permissions，rbac:perm，ADMIN）。
 * act：list / save / delete（增删后菜单缓存失效）
 */
@WebServlet(name = "PermissionServlet", urlPatterns = "/admin/permissions")
public class PermissionServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        var dao = AppContext.get().permissionDao();

        switch (act) {
            case "save" -> {
                Permission p = new Permission();
                p.setPermissionName(req.getParameter("permissionName"));
                p.setPermissionCode(req.getParameter("permissionCode"));
                p.setPermissionType(req.getParameter("permissionType"));
                try {
                    p.setParentId(Long.parseLong(req.getParameter("parentId")));
                } catch (Exception e) {
                    p.setParentId(0L);
                }
                p.setPath(req.getParameter("path"));
                p.setSortOrder(Integer.parseInt(isBlank(req.getParameter("sortOrder")) ? "0" : req.getParameter("sortOrder")));
                if (p.getId() == null && dao.findIdByCode(p.getPermissionCode()) != null) {
                    throw new BizException("权限码已存在：" + p.getPermissionCode());
                }
                dao.insert(p);
                com.cqu.webgrade.service.MenuServiceAccessor.evict();
                flash(req.getSession(), "权限已创建");
                resp.sendRedirect("../admin/permissions");
            }
            case "delete" -> {
                dao.delete(StudentServlet.longParam(req, "id"));
                com.cqu.webgrade.service.MenuServiceAccessor.evict();
                flash(req.getSession(), "权限已删除");
                resp.sendRedirect("../admin/permissions");
            }
            default -> {
                prepareView(req);
                req.setAttribute("permTree", com.cqu.webgrade.dao.PermissionDao.buildTree(dao.findAll()));
                req.getRequestDispatcher("/WEB-INF/views/rbac/perm/list.jsp").forward(req, resp);
            }
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
