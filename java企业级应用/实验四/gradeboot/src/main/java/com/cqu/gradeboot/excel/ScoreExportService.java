package com.cqu.gradeboot.excel;

import com.cqu.gradeboot.biz.entity.BizClass;
import com.cqu.gradeboot.biz.entity.BizCourse;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizCourseMapper;
import com.cqu.gradeboot.biz.score.service.ScoreService;
import com.cqu.gradeboot.biz.score.vo.ScoreEntryVO;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import com.cqu.gradeboot.biz.service.DataScopeResolver;
import com.cqu.gradeboot.strategy.ScorePolicyFactory;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.VerticalAlignment;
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
 * 班级成绩 Excel 导出 Service（M5.2，SXSSF 流式写）。
 *
 * <p>样式口径（契约 + implement.md M5.2）：表头加粗 + 底色（天蓝实心）+ 居中、
 * 冻结首行（createFreezePane）、固定列宽；数据行斑马纹（偶数行浅灰实心）；
 * 状态列输出中文（草稿/已发布），发布时间格式 yyyy-MM-dd HH:mm:ss。</p>
 *
 * <p><strong>权重说明行（M5 架构评审整改：weights() 死接口 → 真实消费点）</strong>：
 * 表头行（第 1 行）下方固定输出一行权重口径说明
 * （第 2 行，斜体灰字、合并整行）：
 * {@code 总分=平时X%+期中X%+实验X%+期末X%}——权重经
 * {@link ScorePolicyFactory#weightsOf(String)} 取<strong>该班课程类型</strong>
 * 对应策略的 {@code ScorePolicy.weights()} 换算百分比（Default 策略
 * 20/20/20/40，Experiment 策略 15/15/30/40；未知类型兜底默认策略）。
 * 这是接口 weights() 的第一个真实消费点（报告素材：导出表自带权重口径，
 * 教师导出的成绩单无需再口头说明计分规则），数据行自第 3 行起。</p>
 *
 * <p><strong>附录A 坑 12</strong>：SXSSFWorkbook 使用滑动窗口临时文件，
 * 必须在 finally 中 {@code dispose()} 清理临时文件（否则磁盘泄漏）；
 * Content-Disposition 采用
 * {@code attachment; filename="ascii.xlsx"; filename*=UTF-8''<urlencoded>}
 * 双写法（三浏览器实测口径），中文班级名经 URLEncoder 编码且 + 号替换为 %20。</p>
 *
 * <p>数据权限：复用 {@code DataScopeResolver.assertClassReadable}
 * （TEACHER 仅任教班 / ADMIN 放行）——导出只读不审计。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class ScoreExportService {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(ScoreExportService.class);

    /** 发布时间列输出格式（与全局 Jackson 口径一致） */
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** xlsx MIME（含 "spreadsheet"，smoke 断言依据） */
    private static final String MIME_XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** 表头（列顺序即输出顺序） */
    private static final String[] HEADERS = {
            "学号", "姓名", "平时", "期中", "实验", "期末", "总分", "等级", "状态", "发布时间"
    };

    /** 列宽（单位 1/256 字符，学号列稍宽） */
    private static final int[] COLUMN_WIDTHS = {16 * 256, 12 * 256, 10 * 256, 10 * 256,
            10 * 256, 10 * 256, 10 * 256, 8 * 256, 10 * 256, 20 * 256};

    /** 班级成绩 Service（含数据权限校验的取数入口） */
    private final ScoreService scoreService;

    /** 教学班 Mapper（文件名取班级名） */
    private final BizClassMapper bizClassMapper;

    /** 课程 Mapper（course_type 决定权重策略 → 权重说明行口径） */
    private final BizCourseMapper bizCourseMapper;

    /** 成绩策略工厂（权重说明行取该班课程策略的权重，策略选择收口） */
    private final ScorePolicyFactory scorePolicyFactory;

    /** 数据权限判定组件（导出前的班级读权限断言） */
    private final DataScopeResolver dataScopeResolver;

    /**
     * 构造注入。
     *
     * @param scoreService      成绩 Service
     * @param bizClassMapper    教学班 Mapper
     * @param bizCourseMapper   课程 Mapper（权重说明行的课程类型解析）
     * @param scorePolicyFactory 成绩策略工厂（权重说明行的权重来源）
     * @param dataScopeResolver 数据权限组件
     */
    public ScoreExportService(ScoreService scoreService,
                              BizClassMapper bizClassMapper,
                              BizCourseMapper bizCourseMapper,
                              ScorePolicyFactory scorePolicyFactory,
                              DataScopeResolver dataScopeResolver) {
        this.scoreService = scoreService;
        this.bizClassMapper = bizClassMapper;
        this.bizCourseMapper = bizCourseMapper;
        this.scorePolicyFactory = scorePolicyFactory;
        this.dataScopeResolver = dataScopeResolver;
    }

    /**
     * 导出班级成绩 xlsx 到响应流。
     *
     * <p>流程：<strong>读权限断言先行</strong>（越权统一 403，不区分"不存在"与
     * "无权"——与 {@code listEntries} / {@code DataScopeResolver} 同口径：
     * 班级不存在时 TEACHER 同样落到 403，避免用 404/403 差异探测班级是否存在）
     * → 班级存在性（404，仅 ADMIN 越权盲区外的兜底）→ 取成绩行 → 解析该班课程
     * 类型并经 {@link ScorePolicyFactory#weightsOf(String)} 取策略权重 →
     * SXSSF 写工作簿（表头样式/冻结首行/列宽/斑马纹/<strong>权重说明行</strong>）
     * → 设置响应头直写 → finally dispose。</p>
     *
     * <p>行结构（Excel 1-based）：第 1 行表头、<strong>第 2 行权重说明</strong>
     * （{@code 总分=平时X%+期中X%+实验X%+期末X%}，M5 架构评审整改：
     * weights() 的第一个真实消费点）、第 3 行起为成绩数据行（斑马纹隔行，
     * 首个数据行无条纹，与整改前视觉一致）。</p>
     *
     * @param classId  教学班 id
     * @param response Servlet 响应
     * @throws IOException 写出失败
     */
    public void export(Long classId, HttpServletResponse response) throws IOException {
        LoginUser user = UserContext.getRequired();
        // 读权限断言必须在"班级是否存在"判定之前：越权统一 403（不区分不存在与无权），
        // 与 listEntries 的顺序一致（M5.2 评审整改：原实现先查存在性再鉴权，
        // 使无权重试可用 404/403 差异探测班级 id）
        dataScopeResolver.assertClassReadable(user, classId);
        // 班级必须存在（导出文件名需要班级名；能走到这里说明已通过读权限断言）
        BizClass clazz = bizClassMapper.selectById(classId);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + classId);
        }
        List<ScoreEntryVO> entries = scoreService.listEntries(classId);
        // 权重说明行口径（M5 架构评审整改）：按该班课程类型取策略权重
        // （策略选择收口在工厂，与 recalc 同口径；课程缺失/未知类型兜底默认策略）
        String courseType = null;
        BizCourse course = clazz.getCourseId() == null
                ? null : bizCourseMapper.selectById(clazz.getCourseId());
        if (course != null) {
            courseType = course.getCourseType();
        }
        String weightNote = buildWeightNote(scorePolicyFactory.weightsOf(courseType));

        // SXSSF 滑动窗口 100 行（内存占用恒定，行数规模友好）
        SXSSFWorkbook workbook = new SXSSFWorkbook(100);
        try {
            SXSSFSheet sheet = workbook.createSheet("成绩表");
            // 冻结首行（表头滚动时恒可见，契约钉死口径）
            sheet.createFreezePane(0, 1);

            // 表头样式：加粗 + 天蓝实心底色 + 居中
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

            // 斑马纹样式（偶数数据行浅灰实心）
            CellStyle zebraStyle = workbook.createCellStyle();
            zebraStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            zebraStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // 权重说明行样式：斜体 + 灰色（口径说明，与表头/数据行区分）
            CellStyle noteStyle = workbook.createCellStyle();
            Font noteFont = workbook.createFont();
            noteFont.setItalic(true);
            noteFont.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
            noteStyle.setFont(noteFont);

            // 表头行
            SXSSFRow headerRow = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
                // 固定列宽（契约钉死口径）
                sheet.setColumnWidth(i, COLUMN_WIDTHS[i]);
            }

            // 权重说明行（第 2 行，M5 架构评审整改：weights() 第一个真实消费点）：
            // 文本写入首列并合并整行——窄列不会截断说明文字；
            // 内容 = "总分=平时X%+期中X%+实验X%+期末X%"，权重取自该班课程策略
            SXSSFRow noteRow = sheet.createRow(1);
            Cell noteCell = noteRow.createCell(0);
            noteCell.setCellValue(weightNote);
            noteCell.setCellStyle(noteStyle);
            sheet.addMergedRegion(
                    new CellRangeAddress(1, 1, 0, HEADERS.length - 1));

            // 数据行（斑马纹隔行；权重说明行占第 2 行，数据自第 3 行起；
            // 斑马纹按数据行序号计算——首个数据行无条纹，与整改前视觉一致）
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

            // 响应头：MIME + 双文件名写法（ASCII 兜底 + filename* UTF-8 中文，坑 12）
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
            // 坑 12：SXSSFWorkbook 的滑动窗口会把超窗行落盘到系统临时目录，
            // 必须 dispose 清理。放 finally 而不是只写在 write() 之后——
            // write() 抛 IOException（客户端断连/响应流中断）时异常路径同样要
            // 回收临时文件，否则每次失败导出都在 temp 目录泄漏文件。
            // 不再用 try-with-resources：close() 的清理语义是隐式的，
            // 显式 dispose 把"必须清理"变成本方法自己的不变量。
            workbook.dispose();
        }
    }

    /**
     * 写一个单元格（数值用双写数值型，文本用字符串；null 跳过留空）。
     *
     * @param row    目标行
     * @param index  列序号
     * @param value  值（BigDecimal/String；null 留空）
     * @param style  样式（null = 默认样式）
     */
    private void writeCell(SXSSFRow row, int index, Object value, CellStyle style) {
        Cell cell = row.createCell(index);
        if (value == null) {
            cell.setBlank();
        } else if (value instanceof java.math.BigDecimal decimal) {
            cell.setCellValue(decimal.doubleValue());
        } else {
            cell.setCellValue(String.valueOf(value));
        }
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    /**
     * 状态列中文文本。
     *
     * @param status 0/1/null
     * @return 草稿 / 已发布 / 空串
     */
    private String statusText(Integer status) {
        if (status == null) {
            return "";
        }
        return status == 1 ? "已发布" : "草稿";
    }

    /**
     * 构造权重说明行文本：{@code 总分=平时X%+期中X%+实验X%+期末X%}。
     *
     * <p>M5 架构评审整改：weights() 死接口的第一个真实消费点——导出表
     * 自带权重口径，教师分发的成绩单无需再口头说明计分规则。
     * 分项标签顺序与 {@link #HEADERS} 中分项列（平时/期中/实验/期末）一致。</p>
     *
     * @param weights [平时, 期中, 实验, 期末] 权重（和为 1，来自该班课程策略）
     * @return 权重说明文本，如 "总分=平时20%+期中20%+实验20%+期末40%"
     */
    private String buildWeightNote(BigDecimal[] weights) {
        return "总分=平时" + percentText(weights[0])
                + "+期中" + percentText(weights[1])
                + "+实验" + percentText(weights[2])
                + "+期末" + percentText(weights[3]);
    }

    /**
     * 权重（0-1 小数）→ 百分比文本（不带小数点尾巴）：0.2 → "20%"、
     * 0.15 → "15%"、0.3 → "30%"（×100 后 stripTrailingZeros 去尾零）。
     *
     * @param weight 权重（0-1，和为 1）
     * @return 百分比文本（如 "20%"）
     */
    private String percentText(BigDecimal weight) {
        return weight.multiply(BigDecimal.valueOf(100))
                .stripTrailingZeros()
                .toPlainString() + "%";
    }
}
