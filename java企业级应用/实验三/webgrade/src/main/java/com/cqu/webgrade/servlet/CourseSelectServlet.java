package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.Course;
import com.cqu.webgrade.exception.BizException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 选课 Servlet（/selects）：学生选课/退课/我的选课；ADMIN/教师看班级名单。
 * act：my（学生我的选课+可选课程）/ select / drop / listByClass
 */
@WebServlet(name = "CourseSelectServlet", urlPatterns = "/selects")
public class CourseSelectServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        switch (act) {
            case "select" -> doSelect(req, resp);
            case "drop" -> doDrop(req, resp);
            case "listByClass" -> doListByClass(req, resp);
            default -> doMy(req, resp);
        }
    }

    /** 我的选课 + 可选课程列表（选课大厅） */
    private void doMy(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        var selectSvc = StudentServlet.ServicesHolder.select();
        var myRows = selectSvc.myList(user);

        // 全部班级 + 我已选班级 id 集合（JSP 判断按钮状态）
        var allClasses = StudentServlet.ServicesHolder.classesAll();
        List<Long> myClassIds = myRows.stream().map(com.cqu.webgrade.dao.SelectDao.SelectRow::classId).toList();
        prepareView(req);
        req.setAttribute("myRows", myRows);
        req.setAttribute("allClasses", allClasses);
        req.setAttribute("myClassIds", myClassIds);
        req.getRequestDispatcher("/WEB-INF/views/select/my.jsp").forward(req, resp);
    }

    private void doSelect(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");
        StudentServlet.ServicesHolder.select().select(classId, user);
        flash(req.getSession(), "选课成功");
        resp.sendRedirect("selects");
    }

    private void doDrop(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");
        StudentServlet.ServicesHolder.select().drop(classId, user);
        flash(req.getSession(), "已退课");
        resp.sendRedirect("selects");
    }

    /** 班级名单（班级详情页内嵌使用，也可独立访问） */
    private void doListByClass(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");
        var rows = StudentServlet.ServicesHolder.select().listByClass(classId, user);
        prepareView(req);
        req.setAttribute("rows", rows);
        req.setAttribute("clazz", StudentServlet.ServicesHolder.classService().getChecked(classId, user));
        req.getRequestDispatcher("/WEB-INF/views/class/detail.jsp").forward(req, resp);
    }
}
