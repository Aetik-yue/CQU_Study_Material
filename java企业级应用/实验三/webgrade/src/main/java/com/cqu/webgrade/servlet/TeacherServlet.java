package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.dto.PageVO;
import com.cqu.webgrade.domain.entity.Teacher;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 教师管理 Servlet（/teachers，权限 teacher:list，ADMIN）。
 */
@WebServlet(name = "TeacherServlet", urlPatterns = "/teachers")
public class TeacherServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        switch (act) {
            case "save" -> doSave(req, resp);
            case "update" -> doUpdate(req, resp);
            case "delete" -> doRemove(req, resp);
            default -> doList(req, resp);
        }
    }

    private void doList(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        int pageNo = StudentServlet.pageNo(req);
        String keyword = req.getParameter("keyword");
        PageVO<Teacher> page = StudentServlet.ServicesHolder.teacher().page(keyword, pageNo, AppConstants.DEFAULT_PAGE_SIZE);
        prepareView(req);
        req.setAttribute("page", page);
        req.setAttribute("keyword", keyword);
        req.getRequestDispatcher("/WEB-INF/views/teacher/list.jsp").forward(req, resp);
    }

    private void doSave(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Teacher t = new Teacher();
        t.setTno(req.getParameter("tno"));
        t.setName(req.getParameter("name"));
        t.setTitle(req.getParameter("title"));
        t.setDept(req.getParameter("dept"));
        StudentServlet.ServicesHolder.teacher().create(t);
        flash(req.getSession(), "教师已新增：" + t.getName());
        resp.sendRedirect("teachers");
    }

    private void doUpdate(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Teacher t = new Teacher();
        t.setId(StudentServlet.longParam(req, "id"));
        t.setTno(req.getParameter("tno"));
        t.setName(req.getParameter("name"));
        t.setTitle(req.getParameter("title"));
        t.setDept(req.getParameter("dept"));
        StudentServlet.ServicesHolder.teacher().update(t);
        flash(req.getSession(), "教师已更新：" + t.getName());
        resp.sendRedirect("teachers");
    }

    private void doRemove(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        StudentServlet.ServicesHolder.teacher().delete(StudentServlet.longParam(req, "id"));
        flash(req.getSession(), "教师已删除");
        resp.sendRedirect("teachers");
    }
}
