package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.dto.PageVO;
import com.cqu.webgrade.domain.entity.Course;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.math.BigDecimal;

/**
 * 课程管理 Servlet（/courses，权限 course:list，ADMIN）。
 */
@WebServlet(name = "CourseServlet", urlPatterns = "/courses")
public class CourseServlet extends BaseServlet {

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
        PageVO<Course> page = StudentServlet.ServicesHolder.course().page(keyword, pageNo, AppConstants.DEFAULT_PAGE_SIZE);
        prepareView(req);
        req.setAttribute("page", page);
        req.setAttribute("keyword", keyword);
        req.getRequestDispatcher("/WEB-INF/views/course/list.jsp").forward(req, resp);
    }

    private void doSave(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Course c = bind(req, new Course());
        StudentServlet.ServicesHolder.course().create(c);
        flash(req.getSession(), "课程已新增：" + c.getCourseName());
        resp.sendRedirect("courses");
    }

    private void doUpdate(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Course c = bind(req, new Course());
        c.setId(StudentServlet.longParam(req, "id"));
        StudentServlet.ServicesHolder.course().update(c);
        flash(req.getSession(), "课程已更新：" + c.getCourseName());
        resp.sendRedirect("courses");
    }

    private void doRemove(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        StudentServlet.ServicesHolder.course().delete(StudentServlet.longParam(req, "id"));
        flash(req.getSession(), "课程已删除");
        resp.sendRedirect("courses");
    }

    private Course bind(HttpServletRequest req, Course c) {
        c.setCourseNo(req.getParameter("courseNo"));
        c.setCourseName(req.getParameter("courseName"));
        try {
            c.setCredit(new BigDecimal(req.getParameter("credit")));
        } catch (Exception e) {
            c.setCredit(BigDecimal.valueOf(2));
        }
        try {
            c.setHours(Integer.parseInt(req.getParameter("hours")));
        } catch (Exception e) {
            c.setHours(32);
        }
        c.setCourseType(req.getParameter("courseType"));
        return c;
    }
}
