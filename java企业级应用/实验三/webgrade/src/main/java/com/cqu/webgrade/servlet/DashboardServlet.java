package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.listener.OnlineSessionListener;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作台 Servlet（/dashboard，登录即可）：按角色渲染仪表盘卡片与待办。
 */
@WebServlet(name = "DashboardServlet", urlPatterns = "/dashboard")
public class DashboardServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        var ctx = AppContext.get();
        Map<String, Object> cards = new HashMap<>();

        if (user.isTeacher()) {
            var classes = ctx.classDao().findByTeacher(user.getTeacherId());
            int draftClasses = 0;
            for (var c : classes) {
                var rows = ctx.scoreDao().listByClass(c.getId());
                boolean allPublished = rows.stream().allMatch(s -> s.getStatus() != null && s.getStatus() == 1);
                if (!rows.isEmpty() && !allPublished) {
                    draftClasses++;
                }
            }
            cards.put("classes", classes.size());
            cards.put("draftClasses", draftClasses);
            cards.put("warnings", ctx.scoreDao().listWarnings(user.getTeacherId()).size());
        } else if (user.isStudent()) {
            // studentId 可能为空（学生账号未绑定业务身份时的防御）
            Long sid = user.getStudentId();
            var my = sid == null ? java.util.List.<com.cqu.webgrade.domain.entity.Score>of()
                    : ctx.scoreDao().listPublishedByStudent(sid);
            cards.put("courses", my.size());
            double avg = my.stream().filter(s -> s.getTotal() != null)
                    .mapToDouble(s -> s.getTotal().doubleValue()).average().orElse(0);
            cards.put("avg", Math.round(avg * 10) / 10.0);
            cards.put("unread", ctx.notificationDao().countUnread(user.getId()));
        } else {
            cards.put("users", ctx.userDao().countAll());
            cards.put("students", ctx.studentDao().countAll());
            cards.put("classes", ctx.classDao().findAll().size());
            cards.put("online", OnlineSessionListener.onlineCount());
        }
        cards.put("unread", ctx.notificationDao().countUnread(user.getId()));

        prepareView(req);
        req.setAttribute("cards", cards);
        req.setAttribute("recentAudit", ctx.auditLogDao().page(null, null, null, 0, 8));
        req.getRequestDispatcher("/WEB-INF/views/dashboard/index.jsp").forward(req, resp);
    }
}
