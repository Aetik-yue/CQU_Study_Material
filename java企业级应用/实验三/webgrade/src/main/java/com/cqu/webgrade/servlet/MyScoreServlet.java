package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.Score;
import com.cqu.webgrade.exception.BizException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.List;

/**
 * 我的成绩 Servlet（/my/scores，学生端）：成绩单 + 四分项雷达图。
 */
@WebServlet(name = "MyScoreServlet", urlPatterns = "/my/scores")
public class MyScoreServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        if (!user.isStudent() || user.getStudentId() == null) {
            throw BizException.forbidden("该功能仅限学生");
        }
        List<Score> rows = AppContext.get().scoreDao().listPublishedByStudent(user.getStudentId());
        prepareView(req);
        req.setAttribute("rows", rows);
        req.setAttribute("studentId", user.getStudentId());
        req.getRequestDispatcher("/WEB-INF/views/my/score.jsp").forward(req, resp);
    }
}
