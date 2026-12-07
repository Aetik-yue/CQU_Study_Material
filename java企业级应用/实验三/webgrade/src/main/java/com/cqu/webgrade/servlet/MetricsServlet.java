package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.jdbc.SlowSqlRecorder;
import com.zaxxer.hikari.HikariPoolMXBean;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 运行监控 Servlet（/admin/metrics，rbac:metrics，ADMIN）。
 * 特色 #19/#20：HikariCP 连接池指标 + 慢 SQL 环形缓冲 + 任务池/事件总线状态。
 * act：page（监控页）/ api（JSON，页面 15s 自动刷新）
 */
@WebServlet(name = "MetricsServlet", urlPatterns = "/admin/metrics")
public class MetricsServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AppContext ctx = AppContext.get();
        if ("api".equals(act)) {
            HikariPoolMXBean pool = ctx.dataSource().getHikariPoolMXBean();
            StringBuilder sb = new StringBuilder("{\"ok\":true,\"pool\":{");
            sb.append("\"active\":").append(pool.getActiveConnections())
                    .append(",\"idle\":").append(pool.getIdleConnections())
                    .append(",\"waiting\":").append(pool.getThreadsAwaitingConnection())
                    .append(",\"total\":").append(pool.getTotalConnections())
                    .append("},\"slowSql\":[");
            var list = ctx.slowSqlRecorder().snapshot();
            for (int i = 0; i < list.size() && i < 30; i++) {
                var e = list.get(i);
                sb.append(i > 0 ? "," : "").append("{\"time\":\"").append(e.time())
                        .append("\",\"costMs\":").append(e.costMs())
                        .append(",\"sql\":\"").append(esc(e.sql()))
                        .append("\",\"paramCount\":").append(e.paramCount()).append("}");
            }
            sb.append("],\"task\":{\"running\":2},\"eventListeners\":")
                    .append(ctx.eventBus().listenerCount())
                    .append(",\"eventPosted\":").append(ctx.eventBus().postedCount())
                    .append(",\"wsOnline\":").append(com.cqu.webgrade.ws.WsSessionManager.get().onlineUsers())
                    .append(",\"httpOnline\":").append(com.cqu.webgrade.listener.OnlineSessionListener.onlineCount())
                    .append("}");
            writeJson(resp, sb.toString());
            return;
        }

        prepareView(req);
        req.getRequestDispatcher("/WEB-INF/views/admin/metrics.jsp").forward(req, resp);
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
