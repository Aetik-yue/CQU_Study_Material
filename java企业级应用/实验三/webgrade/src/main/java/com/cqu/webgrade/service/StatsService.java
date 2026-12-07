package com.cqu.webgrade.service;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.dao.ScoreDao;

import java.util.List;

/**
 * 统计服务：聚合查询（服务端聚合，前端只渲染图表——非前后端分离）。
 */
public class StatsService {

    private final ScoreDao scoreDao;
    private final AppContext ctx;

    public StatsService(AppContext ctx) {
        this.ctx = ctx;
        this.scoreDao = ctx.scoreDao();
    }

    /** 班级统计卡片 */
    public ScoreDao.ClassStat classStat(long classId) {
        return scoreDao.classStat(classId);
    }

    /** 分数段分布 */
    public List<ScoreDao.Dist> distByClass(long classId) {
        return scoreDao.distByClass(classId);
    }

    /** 四分项班级均值（雷达图） */
    public java.math.BigDecimal[] stageAvgByClass(long classId) {
        return scoreDao.stageAvgByClass(classId);
    }

    /** 大屏 JSON：同课程各班平均分/及格率 + Top10 */
    public String bigscreenJson(long courseId) {
        var classDao = ctx.classDao();
        var classes = classDao.findByCourse(courseId);
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"classes\":[");
        boolean first = true;
        long topClassId = classes.isEmpty() ? 0 : classes.get(0).getId();
        for (var c : classes) {
            var st = scoreDao.classStat(c.getId());
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append("{\"id\":").append(c.getId())
                    .append(",\"name\":\"").append(escape(c.getClassName())).append("\"");
            if (st != null) {
                sb.append(",\"avg\":").append(round1(st.avg()))
                        .append(",\"passRate\":").append(String.format("%.1f", st.passRate()))
                        .append(",\"cnt\":").append(st.cnt());
            } else {
                sb.append(",\"avg\":0,\"passRate\":0,\"cnt\":0");
            }
            sb.append("}");
        }
        sb.append("],\"top\":[");
        // Top10 学生（总分降序）
        var topRows = ctx.jdbc().query("""
                SELECT st.name, s.total FROM biz_score s
                JOIN biz_student st ON st.id = s.student_id
                JOIN biz_class c ON c.id = s.class_id
                WHERE c.course_id=? AND s.status=1 AND s.total IS NOT NULL
                ORDER BY s.total DESC LIMIT 10
                """, rs -> new String[]{rs.getString(1), String.valueOf(rs.getBigDecimal(2))}, courseId);
        boolean f2 = true;
        for (String[] r : topRows) {
            if (!f2) {
                sb.append(",");
            }
            f2 = false;
            sb.append("{\"name\":\"").append(escape(r[0])).append("\",\"total\":").append(r[1]).append("}");
        }
        sb.append("]}");
        return sb.toString();
    }

    private static double round1(java.math.BigDecimal v) {
        return v == null ? 0 : Math.round(v.doubleValue() * 10) / 10.0;
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\"", "\\\"");
    }
}
