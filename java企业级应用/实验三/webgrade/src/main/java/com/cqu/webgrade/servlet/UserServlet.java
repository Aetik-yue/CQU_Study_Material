package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.filter.LoginFilter;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户管理 Servlet（/admin/users，rbac:user，ADMIN）。
 * act：list / save / updateStatus / resetPwd / assignRoles / delete
 */
@WebServlet(name = "UserServlet", urlPatterns = "/admin/users")
public class UserServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        var svc = LoginFilter.UserServiceHolder.instance();
        var userDao = AppContext.get().userDao();

        switch (act) {
            case "save" -> {
                List<Long> roleIds = parseIds(req.getParameterValues("roleIds"));
                svc.createUser(req.getParameter("username"), req.getParameter("password"),
                        req.getParameter("realName"), req.getParameter("email"),
                        req.getParameter("phone"), roleIds);
                flash(req.getSession(), "用户已创建");
                resp.sendRedirect("../admin/users");
            }
            case "updateStatus" -> {
                svc.updateStatus(StudentServlet.longParam(req, "id"),
                        "1".equals(req.getParameter("status")) ? 1 : 0);
                flash(req.getSession(), "状态已更新");
                resp.sendRedirect("../admin/users");
            }
            case "resetPwd" -> {
                svc.resetPassword(StudentServlet.longParam(req, "id"));
                flash(req.getSession(), "密码已重置为 123456");
                resp.sendRedirect("../admin/users");
            }
            case "assignRoles" -> {
                svc.assignRoles(StudentServlet.longParam(req, "id"), parseIds(req.getParameterValues("roleIds")));
                flash(req.getSession(), "角色已分配（用户重新登录后生效）");
                resp.sendRedirect("../admin/users");
            }
            case "delete" -> {
                svc.deleteUser(StudentServlet.longParam(req, "id"));
                flash(req.getSession(), "用户已删除");
                resp.sendRedirect("../admin/users");
            }
            default -> {
                int pageNo = StudentServlet.pageNo(req);
                String keyword = req.getParameter("keyword");
                var rows = userDao.page(keyword, (pageNo - 1) * AppConstantsHolder.SIZE, AppConstantsHolder.SIZE);
                var page = new com.cqu.webgrade.domain.dto.PageVO<>(pageNo, AppConstantsHolder.SIZE,
                        userDao.count(keyword), rows);
                prepareView(req);
                req.setAttribute("page", page);
                req.setAttribute("keyword", keyword);
                req.setAttribute("roles", svc.allRoles());
                req.getRequestDispatcher("/WEB-INF/views/rbac/user/list.jsp").forward(req, resp);
            }
        }
    }

    private static List<Long> parseIds(String[] vals) {
        List<Long> ids = new ArrayList<>();
        if (vals != null) {
            for (String v : vals) {
                try {
                    ids.add(Long.parseLong(v));
                } catch (Exception ignore) {
                    // 忽略非数字
                }
            }
        }
        return ids;
    }

    private static final class AppConstantsHolder {
        static final int SIZE = com.cqu.webgrade.config.AppConstants.DEFAULT_PAGE_SIZE;
    }
}
