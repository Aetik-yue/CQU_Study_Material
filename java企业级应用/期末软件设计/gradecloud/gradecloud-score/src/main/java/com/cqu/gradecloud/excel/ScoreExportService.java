package com.cqu.gradecloud.excel;

import com.cqu.gradecloud.api.dto.ClassMetaDTO;
import com.cqu.gradecloud.biz.score.service.ScoreService;
import com.cqu.gradecloud.biz.score.vo.ScoreEntryVO;
import com.cqu.gradecloud.biz.service.AcademicMetaFacade;
import com.cqu.gradecloud.biz.service.DataScopeResolver;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import com.cqu.gradecloud.strategy.ScorePolicyFactory;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFRow;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 班级成绩 Excel 流式导出 Service（SXSSFWorkbook，跨服务拉取课程策略元数据）。
 *
 * @author 20240395严浩睿
 */
@Service
public class ScoreExportService {

    private static final Logger log = LoggerFactory.getLogger(ScoreExportService.class);
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String MIME_XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String[] HEADERS = {
            "学号", "姓名", "平时", "期中", "实验", "期末", "总分", "等级", "状态", "发布时间"
    };
    private static final int[] COLUMN_WIDTHS = {
            16 * 256, 12 * 256, 10 * 256, 10 * 256,
            10 * 256, 10 * 256, 10 * 256, 8 * 256, 10 * 256, 20 * 256
    };

    private final ScoreService scoreService;
    private final AcademicMetaFacade metaFacade;
    private final ScorePolicyFactory scorePolicyFactory;
    private final DataScopeResolver dataScopeResolver;

    public ScoreExportService(ScoreService scoreService,
                              AcademicMetaFacade metaFacade,
                              ScorePolicyFactory scorePolicyFactory,
                              DataScopeResolver dataScopeResolver) {
        this.scoreService = scoreService;
        this.metaFacade = metaFacade;
        this.scorePolicyFactory = scorePolicyFactory;
        this.dataScopeResolver = dataScopeResolver;
    }

    /**
     * 导出指定教学班成绩单为 .xlsx 文件流。
     */
    public void export(Long classId, HttpServletResponse response) throws IOException {
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        ClassMetaDTO clazz = metaFacade.getClassById(classId);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + classId);
        }
        List<ScoreEntryVO> entries = scoreService.listEntries(classId);
        String weightNote = buildWeightNote(scorePolicyFactory.weightsOf(clazz.getCourseType()));

        SXSSFWorkbook workbook = new SXSSFWorkbook(100);
        try {
            SXSSFSheet sheet = workbook.createSheet("成绩表");
            sheet.createFreezePane(0, 1);

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.SKY_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            CellStyle zebraStyle = workbook.createCellStyle();
            zebraStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            zebraStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle noteStyle = workbook.createCellStyle();
            Font noteFont = workbook.createFont();
            noteFont.setItalic(true);
            noteFont.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
            noteStyle.setFont(noteFont);

            SXSSFRow headerRow = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, COLUMN_WIDTHS[i]);
            }

            SXSSFRow noteRow = sheet.createRow(1);
            Cell noteCell = noteRow.createCell(0);
            noteCell.setCellValue(weightNote);
            noteCell.setCellStyle(noteStyle);
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, HEADERS.length - 1));

            int rowIndex = 2;
            for (ScoreEntryVO entry : entries) {
                SXSSFRow row = sheet.createRow(rowIndex);
                CellStyle style = (rowIndex - 2) % 2 == 1 ? zebraStyle : null;
                writeCell(row, 0, entry.getSno(), style);
                writeCell(row, 1, entry.getStudentName(), style);
                writeCell(row, 2, entry.getOrdinary(), style);
                writeCell(row, 3, entry.getMidTerm(), style);
                writeCell(row, 4, entry.getExperiment(), style);
                writeCell(row, 5, entry.getFinalExam(), style);
                writeCell(row, 6, entry.getTotal(), style);
                writeCell(row, 7, entry.getGrade(), style);
                writeCell(row, 8, statusText(entry.getStatus()), style);
                writeCell(row, 9, entry.getPublishedAt() == null
                        ? null : DATE_TIME_FORMATTER.format(entry.getPublishedAt()), style);
                rowIndex++;
            }

            String encodedName = URLEncoder
                    .encode(clazz.getName() + "-成绩.xlsx", StandardCharsets.UTF_8)
                    .replace("+", "%20");
            response.setContentType(MIME_XLSX);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setHeader("Content-Disposition",
                    "attachment; filename=\"scores-" + classId + ".xlsx\""
                            + "; filename*=UTF-8''" + encodedName);
            workbook.write(response.getOutputStream());
            log.info("[score-export] classId={} rows={} exported", classId, entries.size());
        } finally {
            workbook.dispose();
        }
    }

    private void writeCell(SXSSFRow row, int index, Object value, CellStyle style) {
        Cell cell = row.createCell(index);
        if (value == null) {
            cell.setBlank();
        } else if (value instanceof BigDecimal decimal) {
            cell.setCellValue(decimal.doubleValue());
        } else {
            cell.setCellValue(String.valueOf(value));
        }
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    private String statusText(Integer status) {
        if (status == null) {
            return "";
        }
        return status == 1 ? "已发布" : "草稿";
    }

    private String buildWeightNote(BigDecimal[] weights) {
        return "总分=平时" + percentText(weights[0])
                + "+期中" + percentText(weights[1])
                + "+实验" + percentText(weights[2])
                + "+期末" + percentText(weights[3]);
    }

    private String percentText(BigDecimal weight) {
        return weight.multiply(BigDecimal.valueOf(100))
                .stripTrailingZeros()
                .toPlainString() + "%";
    }
}
