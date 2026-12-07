package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.exception.BizException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.List;

/**
 * 异步任务管理 Servlet（/admin/tasks，ADMIN）。
 */
@WebServlet(name = "TaskServlet", urlPatterns = "/admin/tasks")
public class TaskServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        if ("apiOne".equals(act)) {
            long id = StudentServlet.longParam(req, "taskId");
            var t = AppContext.get().bizTaskDao().findById(id);
            if (t == null) {
                throw BizException.notFound("任务不存在");
            }
            writeJson(resp, "{\"ok\":true,\"status\":\"" + t.getStatus() + "\",\"progress\":" + t.getProgress()
                    + ",\"taskName\":\"" + t.getTaskName() + "\"}");
            return;
        }
        // 默认：任务列表
        var tasks = AppContext.get().bizTaskDao().findAll(100);
        prepareView(req);
        req.setAttribute("tasks", tasks);
        req.getRequestDispatcher("/WEB-INF/views/rbac/task/list.jsp").forward(req, resp);
    }
}
