package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.dto.PageVO;
import com.cqu.webgrade.domain.entity.Student;
import com.cqu.webgrade.exception.BizException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 学生管理 Servlet（/students，权限 student:list，ADMIN）。
 * act：list 分页搜索 / save 新增 / update 修改 / delete 删除 / detail 详情
 */
@WebServlet(name = "StudentServlet", urlPatterns = "/students")
public class StudentServlet extends BaseServlet {

    private com.cqu.webgrade.service.StudentService svc() {
        return ServicesHolder.student();
    }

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
        int pageNo = pageNo(req);
        String keyword = req.getParameter("keyword");
        String adminClass = req.getParameter("adminClass");
        PageVO<Student> page = svc().page(keyword, adminClass, pageNo, AppConstants.DEFAULT_PAGE_SIZE);
        prepareView(req);
        req.setAttribute("page", page);
        req.setAttribute("keyword", keyword);
        req.setAttribute("adminClass", adminClass);
        req.getRequestDispatcher("/WEB-INF/views/student/list.jsp").forward(req, resp);
    }

    private void doSave(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Student s = bind(req, new Student());
        svc().create(s);
        flash(req.getSession(), "学生已新增：" + s.getName());
        resp.sendRedirect("students");
    }

    private void doUpdate(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Student s = bind(req, new Student());
        s.setId(longParam(req, "id"));
        svc().update(s);
        flash(req.getSession(), "学生已更新：" + s.getName());
        resp.sendRedirect("students");
    }

    private void doRemove(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        long id = StudentServlet.longParam(req, "id");
        svc().delete(id);
        flash(req.getSession(), "学生已删除");
        resp.sendRedirect("students");
    }

    private Student bind(HttpServletRequest req, Student s) {
        s.setSno(req.getParameter("sno"));
        s.setName(req.getParameter("name"));
        s.setGender(req.getParameter("gender"));
        s.setMajor(req.getParameter("major"));
        s.setAdminClass(req.getParameter("adminClass"));
        s.setPhone(req.getParameter("phone"));
        return s;
    }

    // ===== 参数工具（各业务 Servlet 复用） =====

    static int pageNo(HttpServletRequest req) {
        try {
            int p = Integer.parseInt(req.getParameter("pageNo"));
            return Math.max(1, p);
        } catch (Exception e) {
            return 1;
        }
    }

    static long longParam(HttpServletRequest req, String name) {
        try {
            return Long.parseLong(req.getParameter(name));
        } catch (Exception e) {
            throw new BizException("参数 " + name + " 无效");
        }
    }

    /** 服务延迟持有者（AppContext 就绪后创建） */
    static final class ServicesHolder {
        private static volatile com.cqu.webgrade.service.StudentService studentSvc;
        private static volatile com.cqu.webgrade.service.TeacherService teacherSvc;
        private static volatile com.cqu.webgrade.service.CourseService courseSvc;
        private static volatile com.cqu.webgrade.service.ClassService classSvc;
        private static volatile com.cqu.webgrade.service.SelectService selectSvc;

        static com.cqu.webgrade.service.StudentService student() {
            if (studentSvc == null) {
                studentSvc = new com.cqu.webgrade.service.StudentService(ctx().studentDao());
            }
            return studentSvc;
        }

        static com.cqu.webgrade.service.TeacherService teacher() {
            if (teacherSvc == null) {
                teacherSvc = new com.cqu.webgrade.service.TeacherService(ctx().teacherDao());
            }
            return teacherSvc;
        }

        static com.cqu.webgrade.service.CourseService course() {
            if (courseSvc == null) {
                courseSvc = new com.cqu.webgrade.service.CourseService(ctx().courseDao());
            }
            return courseSvc;
        }

        static com.cqu.webgrade.service.ClassService classService() {
            if (classSvc == null) {
                classSvc = new com.cqu.webgrade.service.ClassService(ctx().classDao(), ctx().selectDao());
            }
            return classSvc;
        }

        static com.cqu.webgrade.service.SelectService select() {
            if (selectSvc == null) {
                selectSvc = new com.cqu.webgrade.service.SelectService(ctx().selectDao(), ctx().classDao(), ctx().scoreDao());
            }
            return selectSvc;
        }

        /** 全部教师（教学班表单下拉） */
        static java.util.List<com.cqu.webgrade.domain.entity.Teacher> teacherAll() {
            return ctx().teacherDao().findAll();
        }

        /** 全部课程（教学班表单下拉） */
        static java.util.List<com.cqu.webgrade.domain.entity.Course> coursesAll() {
            return ctx().courseDao().findAll();
        }

        /** 全部教学班（选课页下拉） */
        static java.util.List<com.cqu.webgrade.domain.entity.ClassRoom> classesAll() {
            return ctx().classDao().findAll();
        }

        private static com.cqu.webgrade.config.AppContext ctx() {
            return com.cqu.webgrade.config.AppContext.get();
        }
    }
}
