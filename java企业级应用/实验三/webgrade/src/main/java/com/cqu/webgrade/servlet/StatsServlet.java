package com.cqu.webgrade.servlet;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.domain.entity.Score;
import com.cqu.webgrade.service.StatsService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.ArrayList;
import java.util.List;

/**
 * 统计分析 Servlet（/stats）：班级统计页（卡片+直方图）/ 班级对比大屏 / JSON 数据接口。
 * act：class（统计页）/ bigscreen（深色大屏）/ apiClass / apiRadar / apiBigscreen
 *      / apiClassProfile（班级四分项均值+等级构成，只读）/ apiDashboard（工作台角色图表，只读）
 */
@WebServlet(name = "StatsServlet", urlPatterns = {"/stats", "/api/stats/*"})
public class StatsServlet extends BaseServlet {

    @Override
    protected void dispatch(String act, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        StatsService stats = StatsHolder.INSTANCE;

        switch (act) {
            case "bigscreen" -> doBigscreen(req, resp, user, stats);
            case "apiClass" -> doApiClass(req, resp, stats);
            case "apiRadar" -> doApiRadar(req, resp, stats);
            case "apiBigscreen" -> doApiBigscreen(req, resp, stats);
            case "apiClassProfile" -> doApiClassProfile(req, resp, stats);
            case "apiDashboard" -> doApiDashboard(req, resp);
            default -> doClassStat(req, resp, user, stats);
        }
    }

    /** 班级统计页 */
    private void doClassStat(HttpServletRequest req, HttpServletResponse resp, LoginUser user, StatsService stats)
            throws Exception {
        Long classId = optionalLong(req, "classId");
        List<ClassRoom> classes = classListFor(user);
        if (classId == null && !classes.isEmpty()) {
            classId = classes.get(0).getId();
        }
        prepareView(req);
        req.setAttribute("classes", classes);
        req.setAttribute("classId", classId);
        req.getRequestDispatcher("/WEB-INF/views/stats/class.jsp").forward(req, resp);
    }

    /** 深色大屏页 */
    private void doBigscreen(HttpServletRequest req, HttpServletResponse resp, LoginUser user, StatsService stats)
            throws Exception {
        prepareView(req);
        req.setAttribute("classes", classListFor(user));
        req.getRequestDispatcher("/WEB-INF/views/stats/bigscreen.jsp").forward(req, resp);
    }

    /** 班级统计 JSON（直方图 + 卡片） */
    private void doApiClass(HttpServletRequest req, HttpServletResponse resp, StatsService stats) throws Exception {
        long classId = StudentServlet.longParam(req, "classId");
        var stat = stats.classStat(classId);
        var dist = stats.distByClass(classId);
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"cards\":{");
        if (stat == null) {
            sb.append("\"cnt\":0}");
        } else {
            sb.append("\"cnt\":").append(stat.cnt())
                    .append(",\"avg\":").append(num(stat.avg()))
                    .append(",\"max\":").append(num(stat.max()))
                    .append(",\"min\":").append(num(stat.min()))
                    .append(",\"passRate\":").append(String.format("%.1f", stat.passRate()))
                    .append(",\"excRate\":").append(String.format("%.1f", stat.excellentRate()))
                    .append("}");
        }
        sb.append(",\"dist\":[");
        for (int i = 0; i < dist.size(); i++) {
            var d = dist.get(i);
            sb.append(i > 0 ? "," : "").append("{\"range\":\"").append(d.range())
                    .append("\",\"count\":").append(d.count()).append("}");
        }
        sb.append("]}");
        writeJson(resp, sb.toString());
    }

    /**
     * 六维综合素质雷达图 JSON。
     * 六个维度：平时、期中、实验、期末、综合成绩、班级相对水平（该生总分在班内的百分位 0~100）。
     * 双系列：本人六维实色 vs 班级均值六维虚线——第六维班级均值为 50（相对水平的中位基准）。
     */
    private void doApiRadar(HttpServletRequest req, HttpServletResponse resp, StatsService stats) throws Exception {
        long classId = StudentServlet.longParam(req, "classId");
        long studentId = StudentServlet.longParam(req, "studentId");
        var ctx = AppContext.get();
        Score mine = ctx.scoreDao().findByStudentAndClass(studentId, classId);
        var classAvg = stats.stageAvgByClass(classId);

        // 第六维：班级相对水平 = 该生总分在班内（已发布）的百分位
        double percentile = 0;
        if (mine != null && mine.getTotal() != null) {
            Long lower = ctx.jdbc().queryLong(
                    "SELECT COUNT(*) FROM biz_score WHERE class_id=? AND status=1 AND total IS NOT NULL AND total < ?",
                    classId, mine.getTotal());
            Long total = ctx.jdbc().queryLong(
                    "SELECT COUNT(*) FROM biz_score WHERE class_id=? AND status=1 AND total IS NOT NULL",
                    classId);
            percentile = (total == null || total == 0) ? 0
                    : Math.round(lower * 1000.0 / total) / 10.0;
        }

        java.math.BigDecimal[] my = mine == null ? null : new java.math.BigDecimal[]{
                mine.getOrdinary(), mine.getMid(), mine.getExperiment(), mine.getFinalExam(),
                mine.getTotal(), java.math.BigDecimal.valueOf(percentile)};
        StringBuilder sb = new StringBuilder("{\"ok\":true,")
                .append("\"indicators\":[\"平时\",\"期中\",\"实验\",\"期末\",\"综合\",\"班级相对水平\"],")
                .append("\"classId\":").append(classId).append(",\"studentId\":").append(studentId).append(",");
        sb.append("\"student\":[").append(arr(my)).append("],");
        sb.append("\"classAvg\":[").append(arr(classAvg)).append(",50]}");
        writeJson(resp, sb.toString());
    }

    /** 大屏 JSON（同课程多班对比） */
    private void doApiBigscreen(HttpServletRequest req, HttpServletResponse resp, StatsService stats) throws Exception {
        long courseId = StudentServlet.longParam(req, "courseId");
        writeJson(resp, stats.bigscreenJson(courseId));
    }

    /**
     * 班级画像 JSON（只读，新增）：四分项均值 + 等级构成，供统计页副图渲染。
     * 数据全部来自 biz_score 已发布记录（status=1），无虚构。
     */
    private void doApiClassProfile(HttpServletRequest req, HttpServletResponse resp, StatsService stats) throws Exception {
        long classId = StudentServlet.longParam(req, "classId");
        var ctx = AppContext.get();
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"stageAvg\":[")
                .append(arr(stats.stageAvgByClass(classId))).append("],\"grade\":[");
        var rows = ctx.jdbc().query("""
                SELECT grade_level, COUNT(*) cnt FROM biz_score
                WHERE class_id=? AND status=1 AND total IS NOT NULL
                GROUP BY grade_level ORDER BY grade_level
                """, rs -> new String[]{rs.getString(1), String.valueOf(rs.getLong(2))}, classId);
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            sb.append(i > 0 ? "," : "").append("{\"level\":\"").append(r[0] == null ? "-" : r[0])
                    .append("\",\"count\":").append(r[1]).append("}");
        }
        sb.append("]}");
        writeJson(resp, sb.toString());
    }

    /**
     * 工作台图表 JSON（只读，新增，按角色）：
     * teacher=名下各班均分/及格率/人数；student=已发布课程总分；admin=系统规模与在线数。
     */
    private void doApiDashboard(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginUser user = currentUser(req);
        var ctx = AppContext.get();
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"role\":\"");
        if (user.isTeacher()) {
            sb.append("teacher\",\"items\":[");
            var classes = ctx.classDao().findByTeacher(user.getTeacherId());
            for (int i = 0; i < classes.size(); i++) {
                var c = classes.get(i);
                var st = StatsHolder.INSTANCE.classStat(c.getId());
                if (i > 0) {
                    sb.append(",");
                }
                sb.append("{\"name\":\"").append(escapeJson(c.getClassName())).append("\"");
                if (st != null) {
                    sb.append(",\"avg\":").append(num(st.avg()))
                            .append(",\"passRate\":").append(String.format("%.1f", st.passRate()))
                            .append(",\"cnt\":").append(st.cnt());
                } else {
                    sb.append(",\"avg\":0,\"passRate\":0,\"cnt\":0");
                }
                sb.append("}");
            }
        } else if (user.isStudent()) {
            sb.append("student\",\"items\":[");
            if (user.getStudentId() != null) {
                var rows = ctx.scoreDao().listPublishedByStudent(user.getStudentId());
                int n = 0;
                for (var s : rows) {
                    if (s.getTotal() == null) {
                        continue;
                    }
                    sb.append(n > 0 ? "," : "").append("{\"name\":\"").append(escapeJson(s.getClassName()))
                            .append("\",\"total\":").append(num(s.getTotal())).append("}");
                    n++;
                }
            }
        } else {
            sb.append("admin\",\"items\":[")
                    .append("{\"name\":\"系统用户\",\"value\":").append(ctx.userDao().countAll()).append("},")
                    .append("{\"name\":\"在册学生\",\"value\":").append(ctx.studentDao().countAll()).append("},")
                    .append("{\"name\":\"教学班\",\"value\":").append(ctx.classDao().findAll().size()).append("},")
                    .append("{\"name\":\"在线(WS)\",\"value\":").append(com.cqu.webgrade.ws.WsSessionManager.get().onlineUsers()).append("},")
                    .append("{\"name\":\"在线(HTTP)\",\"value\":").append(com.cqu.webgrade.listener.OnlineSessionListener.onlineCount()).append("}");
        }
        sb.append("]}");
        writeJson(resp, sb.toString());
    }

    /** 当前用户可见班级（教师限自己） */
    private List<ClassRoom> classListFor(LoginUser user) {
        if (user.isTeacher()) {
            return AppContext.get().classDao().findByTeacher(user.getTeacherId());
        }
        return AppContext.get().classDao().findAll();
    }

    private static String arr(java.math.BigDecimal[] vs) {
        if (vs == null) {
            return "null,null,null,null";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < vs.length; i++) {
            sb.append(i > 0 ? "," : "").append(num(vs[i]));
        }
        return sb.toString();
    }

    private static String escapeJson(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static double num(java.math.BigDecimal v) {
        return v == null ? 0 : Math.round(v.doubleValue() * 10) / 10.0;
    }

    private static Long optionalLong(HttpServletRequest req, String name) {
        String v = req.getParameter(name);
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(v);
        } catch (Exception e) {
            return null;
        }
    }

    private static final class StatsHolder {
        static final StatsService INSTANCE = new StatsService(AppContext.get());
    }
}
