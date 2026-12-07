package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.dto.PageVO;
import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.domain.entity.Course;
import com.cqu.webgrade.domain.entity.Teacher;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 教学班管理 Servlet（/classes，权限 class:list，ADMIN；教师经数据权限只看自己班）。
 * act：list / save / update / delete / detail（选课名单+成绩入口）
 */
@WebServlet(name = "ClassServlet", urlPatterns = "/classes")
public class ClassServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        switch (act) {
            case "save" -> doSave(req, resp);
            case "update" -> doUpdate(req, resp);
            case "delete" -> doRemove(req, resp);
            case "detail" -> doDetail(req, resp);
            default -> doList(req, resp);
        }
    }

    private void doList(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        int pageNo = StudentServlet.pageNo(req);
        String keyword = req.getParameter("keyword");
        PageVO<ClassRoom> page = StudentServlet.ServicesHolder.classService()
                .page(keyword, user, pageNo, AppConstants.DEFAULT_PAGE_SIZE);
        prepareView(req);
        req.setAttribute("page", page);
        req.setAttribute("keyword", keyword);
        req.setAttribute("courses", StudentServlet.ServicesHolder.coursesAll());
        req.setAttribute("teachers", StudentServlet.ServicesHolder.teacherAll());
        req.getRequestDispatcher("/WEB-INF/views/class/list.jsp").forward(req, resp);
    }

    private void doSave(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        ClassRoom c = bind(req, new ClassRoom());
        StudentServlet.ServicesHolder.classService().create(c);
        flash(req.getSession(), "教学班已新增：" + c.getClassName());
        resp.sendRedirect("classes");
    }

    private void doUpdate(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        ClassRoom c = bind(req, new ClassRoom());
        c.setId(StudentServlet.longParam(req, "id"));
        StudentServlet.ServicesHolder.classService().update(c, user);
        flash(req.getSession(), "教学班已更新");
        resp.sendRedirect("classes");
    }

    private void doRemove(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        StudentServlet.ServicesHolder.classService().delete(StudentServlet.longParam(req, "id"), user);
        flash(req.getSession(), "教学班已删除");
        resp.sendRedirect("classes");
    }

    /** 班级详情：选课名单 + 成绩录入/统计/导出入口 */
    private void doDetail(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long id = StudentServlet.longParam(req, "id");
        var c = StudentServlet.ServicesHolder.classService().getChecked(id, user);
        var rows = StudentServlet.ServicesHolder.select().listByClass(id, user);
        prepareView(req);
        req.setAttribute("clazz", c);
        req.setAttribute("rows", rows);
        req.getRequestDispatcher("/WEB-INF/views/class/detail.jsp").forward(req, resp);
    }

    private ClassRoom bind(HttpServletRequest req, ClassRoom c) {
        c.setClassNo(req.getParameter("classNo"));
        c.setClassName(req.getParameter("className"));
        c.setCourseId(StudentServlet.longParam(req, "courseId"));
        c.setTeacherId(StudentServlet.longParam(req, "teacherId"));
        c.setTerm(req.getParameter("term"));
        try {
            c.setCapacity(Integer.parseInt(req.getParameter("capacity")));
        } catch (Exception e) {
            c.setCapacity(60);
        }
        return c;
    }
}
