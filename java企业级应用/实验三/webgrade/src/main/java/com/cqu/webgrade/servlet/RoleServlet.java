package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.entity.Role;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.ArrayList;
import java.util.List;

/**
 * 角色管理 Servlet（/admin/roles，rbac:role，ADMIN）。
 * act：list / save / assignPerms（权限树勾选）/ delete
 */
@WebServlet(name = "RoleServlet", urlPatterns = "/admin/roles")
public class RoleServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        var roleDao = AppContext.get().roleDao();
        var permDao = AppContext.get().permissionDao();

        switch (act) {
            case "save" -> {
                Role r = new Role();
                r.setRoleName(req.getParameter("roleName"));
                r.setRoleCode(req.getParameter("roleCode"));
                r.setDescription(req.getParameter("description"));
                roleDao.insert(r);
                flash(req.getSession(), "角色已创建");
                resp.sendRedirect("../admin/roles");
            }
            case "assignPerms" -> {
                long roleId = StudentServlet.longParam(req, "id");
                List<Long> permIds = new ArrayList<>();
                String[] vals = req.getParameterValues("permIds");
                if (vals != null) {
                    for (String v : vals) {
                        try {
                            permIds.add(Long.parseLong(v));
                        } catch (Exception ignore) {
                            // 忽略
                        }
                    }
                }
                roleDao.assignPermissions(roleId, permIds);
                // 菜单缓存失效：动态菜单实时生效
                MenuEvictor.evict();
                flash(req.getSession(), "权限已更新，相关用户重新登录后生效");
                resp.sendRedirect("../admin/roles");
            }
            case "delete" -> {
                roleDao.delete(StudentServlet.longParam(req, "id"));
                flash(req.getSession(), "角色已删除");
                resp.sendRedirect("../admin/roles");
            }
            default -> {
                prepareView(req);
                var roles = roleDao.findAll();
                req.setAttribute("roles", roles);
                // 角色-权限关联回显数据（评审：权限矩阵无 checked 逻辑，ROLE_ADMIN“全部权限”全空，
                // 误点保存会清空该角色全部权限）
                java.util.Map<Long, List<Long>> rolePermIds = new java.util.HashMap<>();
                for (Role r : roles) {
                    rolePermIds.put(r.getId(), roleDao.findPermissionIds(r.getId()));
                }
                req.setAttribute("rolePermIds", rolePermIds);
                req.setAttribute("permTree", com.cqu.webgrade.dao.PermissionDao.buildTree(permDao.findAll()));
                req.getRequestDispatcher("/WEB-INF/views/rbac/role/list.jsp").forward(req, resp);
            }
        }
    }

    static final class MenuEvictor {
        static void evict() {
            // 触发 MenuService 内部缓存重建（权限变更后菜单实时刷新）
            com.cqu.webgrade.config.AppContext.get().permissionDao(); // 确保上下文可用
            com.cqu.webgrade.service.MenuServiceAccessor.evict();
        }
    }
}
