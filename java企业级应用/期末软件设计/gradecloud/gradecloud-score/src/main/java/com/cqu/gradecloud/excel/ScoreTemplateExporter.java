package com.cqu.gradecloud.excel;

import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 成绩导入模板导出 Service（M6，XSSF 内存工作簿）。
 *
 * <p>契约（implement.md M6 / plan §5.1）：{@code GET /api/scores/template}
 * （权限码 score:import）返回 xlsx 二进制，两个 sheet：</p>
 * <ul>
 *   <li><strong>sheet1「填写说明」</strong>：字段规则表（字段 / 是否必填 /
 *       填写规则 / 示例）+ 导入语义说明（仅更新草稿行、已发布不可导入、
 *       分项留空保持原值等）；</li>
 *   <li><strong>sheet2「成绩录入模板」</strong>：数据表，表头固定五列
 *       {@code 学号|平时|期中|实验|期末}（{@link ScoreExcelImporter} 按表头
 *       文本定位列，顺序无关），第 2 行起为数据区，预置 3 行<strong>示例</strong>
 *       （学号用 2024039001-003 的无效样例，防止模板原样上传时误改真实草稿）。</li>
 * </ul>
 *
 * <p><strong>为什么用 XSSF 而不是 SXSSF</strong>（与 {@link ScoreExportService}
 * 的差异，契约钉死）：模板是固定小内容（两个 sheet、十余行），XSSF 内存写
 * 最简单且无滑动窗口临时文件，不需要 {@code dispose()}；close() 仍放 finally
 * 保证异常路径释放工作簿持有的样式/共享字符串资源。</p>
 *
 * <p>样式口径与 {@link ScoreExportService} 同族：表头加粗 + 天蓝实心底色 +
 * 居中 + 细边框、固定列宽；说明 sheet 首行同为表头样式，正文常规样式。
 * Content-Disposition 采用双文件名写法（ASCII 兜底 + filename* UTF-8 中文，
 * 附录A 坑 12 三浏览器实测口径）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class ScoreTemplateExporter {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(ScoreTemplateExporter.class);

    /** xlsx MIME（含 "spreadsheet"，smoke 断言依据，与 ScoreExportService 同值） */
    private static final String MIME_XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** 填写说明 sheet 名（sheet1） */
    private static final String SHEET_GUIDE = "填写说明";

    /** 成绩录入模板 sheet 名（sheet2；导入端按此名优先定位数据表） */
    private static final String SHEET_TEMPLATE = "成绩录入模板";

    /** 模板数据表表头（列顺序即输出顺序；导入端按文本匹配，不依赖顺序） */
    private static final String[] HEADERS = {"学号", "平时", "期中", "实验", "期末"};

    /** 填写说明表头 */
    private static final String[] GUIDE_HEADERS = {"字段", "是否必填", "填写规则", "示例"};

    /** 填写说明正文（字段 / 必填 / 规则 / 示例） */
    private static final String[][] GUIDE_ROWS = {
            {"学号", "是", "学生学号，必须存在于学生名册；同一文件内不可重复；"
                    + "仅能导入该生已选教学班的成绩行", "2024039501"},
            {"平时", "是", "0-100 的数值，支持一位小数；留空表示该分项不修改（保持原值）", "85"},
            {"期中", "是", "0-100 的数值，支持一位小数；留空表示该分项不修改（保持原值）", "88"},
            {"实验", "是", "0-100 的数值，支持一位小数；留空表示该分项不修改（保持原值）", "90"},
            {"期末", "是", "0-100 的数值，支持一位小数；留空表示该分项不修改（保持原值）", "86"},
    };

    /** 填写说明末尾的导入语义补充说明（合并整行的斜体灰字） */
    private static final String[] GUIDE_NOTES = {
            "导入语义：按 学号 + 教学班 定位成绩行；草稿行更新分项并自动重算总分/等级，"
                    + "已发布行整行失败（已发布不可导入），学号不存在或未选本班整行失败。",
            "数值越界（小于 0 或大于 100）与非数字的分项整行失败；四个分项全部留空的行无效。",
            "示例学号 2024039001-003 为无效样例，正式导入前请替换为真实学号。",
    };

    /** 模板数据表示例行（无效学号样例，防止原样上传误改真实数据） */
    private static final String[][] SAMPLE_ROWS = {
            {"2024039001", "85", "88", "90", "86"},
            {"2024039002", "78", "82", "85", "80"},
            {"2024039003", "90", "92", "88", "95"},
    };

    /** 列宽（单位 1/256 字符） */
    private static final int[] TEMPLATE_WIDTHS = {18 * 256, 12 * 256, 12 * 256, 12 * 256, 12 * 256};

    /** 说明 sheet 列宽 */
    private static final int[] GUIDE_WIDTHS = {10 * 256, 10 * 256, 70 * 256, 16 * 256};

    /**
     * 写出模板 xlsx 到响应流。
     *
     * <p>流程：建 XSSF 工作簿 → 写「填写说明」sheet → 写「成绩录入模板」
     * sheet → 设置响应头（MIME + 双文件名）直写 → finally close。
     * 本方法只做模板生成，不查库不审计（模板与班级/数据无关）。</p>
     *
     * @param response Servlet 响应（二进制流直写，不走 Result 包装）
     * @throws IOException 写出失败（客户端断连/响应流中断）
     */
    public void write(HttpServletResponse response) throws IOException {
        XSSFWorkbook workbook = new XSSFWorkbook();
        try {
            buildGuideSheet(workbook);
            buildTemplateSheet(workbook);
            // 响应头：MIME + 双文件名写法（ASCII 兜底 + filename* UTF-8 中文，坑 12）
            String encodedName = URLEncoder
                    .encode("成绩导入模板.xlsx", StandardCharsets.UTF_8)
                    .replace("+", "%20");
            response.setContentType(MIME_XLSX);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setHeader("Content-Disposition",
                    "attachment; filename=\"score-import-template.xlsx\""
                            + "; filename*=UTF-8''" + encodedName);
            workbook.write(response.getOutputStream());
            log.info("[score-template] template written: sheets=2 (guide + entry)");
        } finally {
            // XSSF 无 SXSSF 的滑动窗口临时文件（不需要 dispose），但工作簿持有的
            // 样式表/共享字符串等资源仍显式关闭；放 finally 保证 write() 抛
            // IOException（客户端断连）时同样释放
            workbook.close();
        }
    }

    /**
     * 构建 sheet1「填写说明」：表头 + 字段规则五行 + 语义说明（合并整行斜体灰字）。
     *
     * @param workbook 目标工作簿
     */
    private void buildGuideSheet(XSSFWorkbook workbook) {
        Sheet sheet = workbook.createSheet(SHEET_GUIDE);
        CellStyle headerStyle = headerStyle(workbook);
        CellStyle noteStyle = noteStyle(workbook);
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < GUIDE_HEADERS.length; i++) {
            writeText(headerRow, i, GUIDE_HEADERS[i], headerStyle);
            sheet.setColumnWidth(i, GUIDE_WIDTHS[i]);
        }
        int rowIndex = 1;
        for (String[] guide : GUIDE_ROWS) {
            Row row = sheet.createRow(rowIndex++);
            for (int i = 0; i < guide.length; i++) {
                writeText(row, i, guide[i], null);
            }
        }
        // 语义说明：每条一行、合并整行、斜体灰字（与导出权重说明行同风格）
        for (String note : GUIDE_NOTES) {
            Row row = sheet.createRow(rowIndex++);
            writeText(row, 0, note, noteStyle);
            sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(
                    row.getRowNum(), row.getRowNum(), 0, GUIDE_HEADERS.length - 1));
        }
    }

    /**
     * 构建 sheet2「成绩录入模板」：表头（学号|平时|期中|实验|期末）+ 3 行示例。
     *
     * <p>表头文本即导入端 {@link ScoreExcelImporter} 的列定位依据（按文本匹配，
     * 与列序无关）；数据区自第 2 行起（导入端口径：第 2 行起为数据）。</p>
     *
     * @param workbook 目标工作簿
     */
    private void buildTemplateSheet(XSSFWorkbook workbook) {
        Sheet sheet = workbook.createSheet(SHEET_TEMPLATE);
        CellStyle headerStyle = headerStyle(workbook);
        // 示例行斑马纹（偶数示例行浅灰实心，与导出同风格）
        CellStyle zebraStyle = workbook.createCellStyle();
        zebraStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        zebraStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < HEADERS.length; i++) {
            writeText(headerRow, i, HEADERS[i], headerStyle);
            sheet.setColumnWidth(i, TEMPLATE_WIDTHS[i]);
        }
        int rowIndex = 1;
        for (String[] sample : SAMPLE_ROWS) {
            Row row = sheet.createRow(rowIndex);
            CellStyle style = (rowIndex - 1) % 2 == 1 ? zebraStyle : null;
            for (int i = 0; i < sample.length; i++) {
                writeText(row, i, sample[i], style);
            }
            rowIndex++;
        }
    }

    /**
     * 写一个文本单元格（null 样式 = 默认样式）。
     *
     * @param row    目标行
     * @param index  列序号
     * @param value  文本（null 留空）
     * @param style  样式（null = 默认）
     */
    private void writeText(Row row, int index, String value, CellStyle style) {
        Cell cell = row.createCell(index);
        if (value != null) {
            cell.setCellValue(value);
        }
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    /**
     * 表头样式：加粗 + 天蓝实心底色 + 居中 + 细边框（与 ScoreExportService 同口径）。
     *
     * @param workbook 工作簿
     * @return 表头样式
     */
    private CellStyle headerStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.SKY_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    /**
     * 说明文字样式：斜体 + 灰色（口径说明，与表头/正文区分）。
     *
     * @param workbook 工作簿
     * @return 说明样式
     */
    private CellStyle noteStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setItalic(true);
        font.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
        style.setFont(font);
        return style;
    }
}
