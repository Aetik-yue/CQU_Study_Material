package com.cqu.webgrade.servlet;

import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.domain.entity.Score;
import com.cqu.webgrade.service.ScoreService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 成绩 Servlet（/scores，教师）：班级选择 / 成绩矩阵录入 / 模拟生成 / 发布 / Excel 导出。
 * act：list（默认，选班级）/ edit（矩阵页）/ saveRow（保存一行）/ generate / publish / exportXls
 */
@WebServlet(name = "ScoreServlet", urlPatterns = "/scores")
public class ScoreServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        switch (act) {
            case "edit" -> doEdit(req, resp);
            case "saveRow" -> doSaveRow(req, resp);
            case "generate" -> doGenerate(req, resp);
            case "publish" -> doPublish(req, resp);
            case "exportXls" -> doExportXls(req, resp);
            default -> doList(req, resp);
        }
    }

    /** 班级选择列表（默认页）：我的任教班级 + 录入进度 */
    private void doList(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        List<ClassRoom> classes = scoreSvc().myClasses(user);
        Map<Long, int[]> progress = new HashMap<>();
        for (ClassRoom c : classes) {
            List<Score> rows = scoreSvc().listByClass(c.getId(), user);
            int complete = 0;
            for (Score s : rows) {
                if (s.isComplete()) {
                    complete++;
                }
            }
            progress.put(c.getId(), new int[]{complete, rows.size()});
        }
        prepareView(req);
        req.setAttribute("classes", classes);
        req.setAttribute("progress", progress);
        req.getRequestDispatcher("/WEB-INF/views/score/list.jsp").forward(req, resp);
    }

    /** 成绩矩阵编辑页 */
    private void doEdit(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");
        var clazz = StudentServlet.ServicesHolder.classService().getChecked(classId, user);
        List<Score> rows = scoreSvc().listByClass(classId, user);
        prepareView(req);
        req.setAttribute("clazz", clazz);
        req.setAttribute("rows", rows);
        req.getRequestDispatcher("/WEB-INF/views/score/edit.jsp").forward(req, resp);
    }

    /** 保存一行分项成绩（AJAX） */
    private void doSaveRow(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");
        long studentId = StudentServlet.longParam(req, "studentId");
        try {
            scoreSvc().saveStage(classId, studentId,
                    req.getParameter("ordinary"), req.getParameter("mid"),
                    req.getParameter("experiment"), req.getParameter("finalExam"), user);
            writeJson(resp, "{\"ok\":true}");
        } catch (com.cqu.webgrade.exception.BizException e) {
            writeJson(resp, "{\"ok\":false,\"msg\":" + jsonQuote(e.getMessage()) + "}");
        }
    }

    /** 一键模拟生成缺失分项 */
    private void doGenerate(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");
        int n = scoreSvc().generateMissing(classId, user);
        flash(req.getSession(), "已为 " + n + " 名学生模拟生成缺失分项（演示功能）");
        resp.sendRedirect("scores?act=edit&classId=" + classId);
    }

    /** 发布成绩 */
    private void doPublish(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");
        int n = scoreSvc().publish(classId, user);
        flash(req.getSession(), "已发布 " + n + " 名学生成绩，学生端已可查看");
        resp.sendRedirect("scores?act=edit&classId=" + classId);
    }

    /** Excel 导出（POI SXSSF，P1 特色） */
    private void doExportXls(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");
        var exporter = new com.cqu.webgrade.task.ExcelExporter();
        exporter.exportClassScores(classId, user, resp);
    }

    private static ScoreService scoreSvc() {
        return ScoreHolder.INSTANCE;
    }

    private static final class ScoreHolder {
        static final ScoreService INSTANCE = new ScoreService(
                com.cqu.webgrade.config.AppContext.get().scoreDao(),
                com.cqu.webgrade.config.AppContext.get().classDao(),
                com.cqu.webgrade.config.AppContext.get().courseDao(),
                com.cqu.webgrade.config.AppContext.get().selectDao(),
                com.cqu.webgrade.config.AppContext.get().eventBus());
    }
}
