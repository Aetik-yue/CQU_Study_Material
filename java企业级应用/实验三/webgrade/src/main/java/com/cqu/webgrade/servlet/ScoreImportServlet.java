package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.exception.BizException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

/**
 * 成绩 CSV 批量导入 Servlet（/scores/import，@MultipartConfig，P0 特色）。
 * act：page（导入页）/ apiSubmit（AJAX 上传）/ apiProgress（进度轮询）
 */
@WebServlet(name = "ScoreImportServlet", urlPatterns = "/scores/import")
@MultipartConfig(maxFileSize = 1024 * 1024)  // 上限 1MB
public class ScoreImportServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        switch (act) {
            case "apiSubmit" -> doSubmit(req, resp);
            case "apiProgress" -> doProgress(req, resp);
            default -> doPage(req, resp);
        }
    }

    private void doPage(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");
        ClassRoom clazz = StudentServlet.ServicesHolder.classService().getChecked(classId, user);
        prepareView(req);
        req.setAttribute("clazz", clazz);
        req.getRequestDispatcher("/WEB-INF/views/score/import.jsp").forward(req, resp);
    }

    /** 上传 CSV → 提交异步任务 → 返回 taskId */
    private void doSubmit(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        long classId = StudentServlet.longParam(req, "classId");

        Part part = req.getPart("file");
        if (part == null || part.getSize() == 0) {
            throw new BizException("请选择要上传的 CSV 文件");
        }
        String name = part.getSubmittedFileName();
        if (name == null || !name.toLowerCase().endsWith(".csv")) {
            throw new BizException("仅支持 .csv 文件");
        }
        String content;
        try (InputStream in = part.getInputStream(); Scanner sc = new Scanner(in, StandardCharsets.UTF_8)) {
            content = sc.useDelimiter("\\A").next();
        }
        int lineCount = (int) content.lines().filter(l -> !l.isBlank()).count();

        long taskId = new com.cqu.webgrade.task.TaskExecutor(AppContext.get())
                .submitScoreImport(name, lineCount, user.getUsername(), classId, content);
        writeJson(resp, "{\"ok\":true,\"taskId\":" + taskId + "}");
    }

    /** 进度轮询 */
    private void doProgress(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        long taskId = StudentServlet.longParam(req, "taskId");
        var t = AppContext.get().bizTaskDao().findById(taskId);
        if (t == null) {
            throw BizException.notFound("任务不存在");
        }
        writeJson(resp, "{\"ok\":true,\"status\":\"" + t.getStatus()
                + "\",\"progress\":" + t.getProgress()
                + ",\"okRows\":" + t.getOkRows()
                + ",\"failRows\":" + t.getFailRows()
                + ",\"resultMsg\":" + jsonQuote(t.getResultMsg()) + "}");
    }
}
