package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.exception.BizException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 站内通知 Servlet（/notifications，登录即可）：通知列表 / 已读 / 未读数接口。
 */
@WebServlet(name = "NotificationServlet", urlPatterns = {"/notifications", "/api/notify/*"})
public class NotificationServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        var dao = AppContext.get().notificationDao();

        switch (act) {
            case "markRead" -> {
                long id = StudentServlet.longParam(req, "id");
                dao.markRead(id, user.getId());
                resp.sendRedirect("notifications");
            }
            case "markAllRead" -> {
                dao.markAllRead(user.getId());
                resp.sendRedirect("notifications");
            }
            case "apiUnread" -> {
                writeJson(resp, "{\"ok\":true,\"unread\":" + dao.countUnread(user.getId()) + "}");
            }
            default -> {
                int pageNo = StudentServlet.pageNo(req);
                int size = 15;
                var rows = dao.pageByUser(user.getId(), (pageNo - 1) * size, size);
                var page = new com.cqu.webgrade.domain.dto.PageVO<>(pageNo, size, dao.countByUser(user.getId()), rows);
                prepareView(req);
                req.setAttribute("page", page);
                req.getRequestDispatcher("/WEB-INF/views/notifications/list.jsp").forward(req, resp);
            }
        }
    }
}
