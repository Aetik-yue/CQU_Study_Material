package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.Score;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.List;

/**
 * 成绩预警 Servlet（/warnings，warn:view，TEACHER/ADMIN）。
 * 预警 = 已发布成绩中 total<60；实时聚合不落表；支持一键发送提醒通知。
 */
@WebServlet(name = "WarningServlet", urlPatterns = "/warnings")
public class WarningServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        Long teacherId = user.isTeacher() ? user.getTeacherId() : null;

        if ("remind".equals(act)) {
            doRemind(req, resp, user, teacherId);
            return;
        }

        List<Score> rows = AppContext.get().scoreDao().listWarnings(teacherId);
        prepareView(req);
        req.setAttribute("rows", rows);
        req.getRequestDispatcher("/WEB-INF/views/warnings/list.jsp").forward(req, resp);
    }

    /** 一键发送提醒（联动通知中心，防重发 7 天） */
    private void doRemind(HttpServletRequest req, HttpServletResponse resp, LoginUser user, Long teacherId) throws Exception {
        var ctx = AppContext.get();
        List<Score> rows = ctx.scoreDao().listWarnings(teacherId);
        var notificationDao = ctx.notificationDao();
        var studentDao = ctx.studentDao();
        int sent = 0;
        for (Score s : rows) {
            var stu = studentDao.findById(s.getStudentId());
            if (stu == null || stu.getUserId() == null) {
                continue;
            }
            if (notificationDao.existsRecent(stu.getUserId(), "WARNING", s.getClassId())) {
                continue;
            }
            notificationDao.insert(stu.getUserId(), "成绩预警提醒",
                    "您在 " + s.getClassName() + " 的综合成绩为 " + s.getTotal()
                            + "（不及格），请及时联系任课教师并加强学习。",
                    "WARN", "WARNING", s.getClassId());
            sent++;
        }
        flash(req.getSession(), "已发送 " + sent + " 条预警提醒（7 天内不重复发送）");
        resp.sendRedirect("warnings");
    }
}
