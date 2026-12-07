package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.filter.LoginFilter;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 个人中心 Servlet（/profile，登录即可）：改资料 / 改密码（旧密码校验）。
 */
@WebServlet(name = "ProfileServlet", urlPatterns = "/profile")
public class ProfileServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        var userDao = AppContext.get().userDao();

        switch (act) {
            case "saveProfile" -> {
                LoginFilter.UserServiceHolder.instance()
                        .updateProfile(user.getId(), req.getParameter("realName"),
                                req.getParameter("email"), req.getParameter("phone"));
                // 更新会话快照中的姓名
                var u = userDao.findById(user.getId());
                var fresh = LoginFilter.UserServiceHolder.instance().assemble(u);
                req.getSession().setAttribute(com.cqu.webgrade.config.AppConstants.SESSION_USER, fresh);
                flash(req.getSession(), "资料已更新");
                resp.sendRedirect("profile");
            }
            case "changePwd" -> {
                try {
                    LoginFilter.UserServiceHolder.instance().changePassword(user.getId(),
                            req.getParameter("oldPassword"), req.getParameter("newPassword"));
                    flash(req.getSession(), "密码已修改，下次登录生效");
                } catch (com.cqu.webgrade.exception.BizException e) {
                    flash(req.getSession(), e.getMessage());
                }
                resp.sendRedirect("profile");
            }
            default -> {
                var u = userDao.findById(user.getId());
                prepareView(req);
                req.setAttribute("me", u);
                req.setAttribute("myRoles", userDao.findRoles(user.getId()));
                req.getRequestDispatcher("/WEB-INF/views/profile/index.jsp").forward(req, resp);
            }
        }
    }
}
