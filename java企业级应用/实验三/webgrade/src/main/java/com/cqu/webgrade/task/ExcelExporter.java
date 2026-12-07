package com.cqu.webgrade.task;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.domain.entity.Course;
import com.cqu.webgrade.domain.entity.Score;
import com.cqu.webgrade.event.AuditEvent;
import com.cqu.webgrade.exception.BizException;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Excel 导出器（P1 特色，POI SXSSF 流式写出）。
 * <p>
 * 教师端导出班级成绩矩阵：表头样式/冻结首行/斑马纹/末行统计；
 * 文件名 UTF-8 编码（filename*），中文不乱码。
 */
public class ExcelExporter {

    private static final Logger log = LoggerFactory.getLogger(ExcelExporter.class);

    /** 导出某班级成绩（数据权限校验在 ScoreService.listByClass 内完成） */
    public void exportClassScores(long classId, LoginUser user, HttpServletResponse resp) throws IOException {
        var ctx = AppContext.get();
        ClassRoom clazz = ctx.classDao().findById(classId);
        if (clazz == null) {
            throw BizException.notFound("教学班不存在");
        }
        List<Score> rows = new ScoreServiceProxy().scores(classId, user);
        Course course = ctx.courseDao().findById(clazz.getCourseId());
        String fileName = (clazz.getClassName() + "-成绩表.xlsx");

        try (SXSSFWorkbook wb = new SXSSFWorkbook(100)) {
            Sheet sheet = wb.createSheet("成绩");

            // 表头样式：加粗 + 底色 + 居中
            CellStyle headStyle = wb.createCellStyle();
            Font headFont = wb.createFont();
            headFont.setBold(true);
            headStyle.setFont(headFont);
            headStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headStyle.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);

            String[] headers = {"序号", "学号", "姓名", "行政班", "平时", "期中", "实验", "期末", "总分", "等级", "状态"};
            Row head = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell c = head.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(headStyle);
            }

            // 数据行（斑马纹隔行底色）
            CellStyle zebra = wb.createCellStyle();
            zebra.setFillForegroundColor(IndexedColors.AQUA.getIndex());
            zebra.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            double sum = 0;
            int n = 0;
            for (int i = 0; i < rows.size(); i++) {
                Score s = rows.get(i);
                Row r = sheet.createRow(i + 1);
                r.createCell(0).setCellValue(i + 1);
                r.createCell(1).setCellValue(s.getStudentSno());
                r.createCell(2).setCellValue(s.getStudentName());
                r.createCell(3).setCellValue("");
                r.createCell(4).setCellValue(num(s.getOrdinary()));
                r.createCell(5).setCellValue(num(s.getMid()));
                r.createCell(6).setCellValue(num(s.getExperiment()));
                r.createCell(7).setCellValue(num(s.getFinalExam()));
                r.createCell(8).setCellValue(num(s.getTotal()));
                r.createCell(9).setCellValue(s.getGradeLevel() == null ? "-" : s.getGradeLevel());
                r.createCell(10).setCellValue(s.getStatus() != null && s.getStatus() == 1 ? "已发布" : "草稿");
                if (i % 2 == 1) {
                    for (int cIdx = 0; cIdx < headers.length; cIdx++) {
                        r.getCell(cIdx).setCellStyle(zebra);
                    }
                }
                if (s.getTotal() != null) {
                    sum += s.getTotal().doubleValue();
                    n++;
                }
            }

            // 末行统计
            if (n > 0) {
                Row stat = sheet.createRow(rows.size() + 1);
                stat.createCell(2).setCellValue("平均分");
                Cell avg = stat.createCell(8);
                avg.setCellValue(Math.round(sum / n * 10) / 10.0);
            }

            sheet.createFreezePane(0, 1);           // 冻结表头
            for (int i = 0; i < headers.length; i++) {
                sheet.setColumnWidth(i, 12 * 256);
            }
            sheet.setColumnWidth(2, 14 * 256);

            // 响应头（filename* 编码中文名）
            resp.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            resp.setHeader("Content-Disposition",
                    "attachment; filename*=UTF-8''" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));
            wb.write(resp.getOutputStream());
            wb.dispose();
        }

        ctx.eventBus().post(AuditEvent.success(user.getId(), user.getUsername(), "成绩",
                "EXPORT", clazz.getClassName(), "导出 " + rows.size() + " 条成绩", 0));
        log.info("导出成绩表: class={} rows={} by {}", clazz.getClassName(), rows.size(), user.getUsername());
    }

    private static double num(java.math.BigDecimal v) {
        return v == null ? 0 : v.doubleValue();
    }

    /** 复用 ScoreService 的数据权限查询（避免循环依赖，静态内部桥接） */
    private static final class ScoreServiceProxy {
        List<Score> scores(long classId, LoginUser user) {
            return new com.cqu.webgrade.service.ScoreService(
                    AppContext.get().scoreDao(), AppContext.get().classDao(),
                    AppContext.get().courseDao(), AppContext.get().selectDao(),
                    AppContext.get().eventBus()).listByClass(classId, user);
        }
    }
}
