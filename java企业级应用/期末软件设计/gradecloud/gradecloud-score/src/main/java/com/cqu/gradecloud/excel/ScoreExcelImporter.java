package com.cqu.gradecloud.excel;

import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 成绩导入 Excel 解析器（M6，POI XSSF 只读）。
 *
 * <p>契约（implement.md M6）：{@code POST /api/scores/import} 上传的 xlsx 在
 * 异步线程内经本类解析——<strong>DataFormatter 读单元格防科学计数</strong>、
 * <strong>表头定位</strong>（按表头文本匹配列，第 2 行起为数据）、
 * <strong>空行跳过</strong>、<strong>rowNum 物理行号</strong>供失败明细定位。</p>
 *
 * <p>两个入口（同源实现，保证计数与解析永不漂移）：</p>
 * <ul>
 *   <li>{@link #quickCount(byte[])}：提交同步调用，只数数据行数（不校验表头
 *       细节之外的业务规则），用于立即返回 {@code ImportStartVO.totalRows}
 *       与建任务行的 total 列——"先落 QUEUED 立即返回，解析在异步"契约下
 *       让前端拿到真实总行数；</li>
 *   <li>{@link #parse(byte[])}：异步线程完整解析，产出 {@link ImportRow} 列表
 *       供行级校验/落库。</li>
 * </ul>
 * <p>两者共用 {@link #locateSheet} + {@link #collectRows}，同一份字节数组
 * 必然得到同一行集（确定性），total 与 progress 分母一致。</p>
 *
 * <p><strong>数据表定位规则</strong>（顺序）：优先 sheet 名
 * {@value #SHEET_TEMPLATE}（模板 sheet2 名）→ 否则扫描各 sheet 第 1 行首列
 * 含「学号」的 sheet → 否则取第一个 sheet（表头校验会给出明确报错）。
 * 填写说明 sheet（sheet1）不会被误选。</p>
 *
 * <p><strong>失败语义</strong>：文件级异常（打不开/非 xlsx/无工作表/表头缺列）
 * 一律抛 {@link BizException}(400)——提交端 quickCount 捕获后转 400 快速失败
 * （不建任务行）；异步端 parse 捕获后由 runner 落 FAILED 任务
 * （契约：整文件级异常 → FAILED + summary 原因）。</p>
 *
 * <p>附录A 坑 12：DataFormatter 读数值单元格防 "85.0"/科学计数文本；
 * 显式 {@code Locale.ROOT} 固定小数点口径（默认 locale 下某些语系会把
 * 小数点格式化成逗号，导致 BigDecimal 解析误判"非数字"）。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class ScoreExcelImporter {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(ScoreExcelImporter.class);

    /** 模板数据表 sheet 名（与 ScoreTemplateExporter.SHEET_TEMPLATE 一致） */
    private static final String SHEET_TEMPLATE = "成绩录入模板";

    /** 表头列名：学号 */
    private static final String COL_SNO = "学号";

    /** 表头列名：四分项（顺序即 ImportRow 字段顺序） */
    private static final String[] COL_COMPONENTS = {"平时", "期中", "实验", "期末"};

    /** 数据区起始行（0-based）：第 1 行表头，第 2 行起为数据（契约钉死） */
    private static final int FIRST_DATA_ROW_INDEX = 1;

    /**
     * 单元格格式化器（Locale.ROOT 固定小数点口径，防默认 locale 把 85.5
     * 格式化成 "85,5" 误判非数字；实例无状态可复用）。
     */
    private final DataFormatter formatter = new DataFormatter(Locale.ROOT);

    /**
     * 快速计数（提交同步调用）：返回数据行数（表头后非空行）。
     *
     * <p>与 {@link #parse} 共用定位/收集逻辑，同一字节数组结果一致；
     * 文件级异常抛 {@link BizException}(400)（提交端转 400 快速失败）。</p>
     *
     * @param content xlsx 字节数组（提交时从 MultipartFile 一次性读出）
     * @return 数据行数（0 = 空 sheet，任务行仍会创建并由异步端落 FAILED）
     * @throws BizException 400 文件无法解析（非 xlsx/打不开/无工作表/表头缺列）
     */
    public int quickCount(byte[] content) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
            Sheet sheet = locateSheet(workbook);
            return collectRows(sheet).size();
        } catch (BizException e) {
            throw e; // 表头缺列等语义错误原样上抛（消息已面向用户）
        } catch (Exception e) {
            // 非 xlsx/损坏 zip/加密等：统一"无法解析"（附录A 坑 12 的读取侧防线）
            throw new BizException(ErrorCode.BAD_REQUEST, "无法解析 Excel 文件（仅支持 .xlsx 格式）");
        }
    }

    /**
     * 完整解析（异步线程调用）：返回数据行列表（空行已跳过）。
     *
     * @param content xlsx 字节数组
     * @return 数据行列表（按物理行序；空表返回空列表——由调用方落 FAILED）
     * @throws BizException 400 文件无法解析（打不开/无工作表/表头缺列）
     */
    public List<ImportRow> parse(byte[] content) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
            List<ImportRow> rows = collectRows(locateSheet(workbook));
            log.info("[score-import] excel parsed: dataRows={}", rows.size());
            return rows;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "无法解析 Excel 文件（仅支持 .xlsx 格式）");
        }
    }

    /**
     * 定位数据表：模板 sheet 名优先 → 首列含「学号」的 sheet → 第一个 sheet。
     *
     * @param workbook 已打开的工作簿
     * @return 数据表（恒非 null；无 sheet 抛 400）
     * @throws BizException 400 工作簿没有任何工作表
     */
    private Sheet locateSheet(XSSFWorkbook workbook) {
        int count = workbook.getNumberOfSheets();
        if (count == 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Excel 文件中没有工作表");
        }
        Sheet named = workbook.getSheet(SHEET_TEMPLATE);
        if (named != null) {
            return named;
        }
        for (int i = 0; i < count; i++) {
            Sheet sheet = workbook.getSheetAt(i);
            Row header = sheet.getRow(0);
            if (header != null && cellText(header, 0).contains(COL_SNO)) {
                return sheet;
            }
        }
        // 无显式匹配：取第一个 sheet，交给表头校验给出明确错误消息
        return workbook.getSheetAt(0);
    }

    /**
     * 收集数据行（表头后非空行；空行跳过；rowNum 记物理行号）。
     *
     * <p>列定位经 {@link #mapColumns} 按表头文本完成，与列序无关；
     * 「空行」判定：学号与四个分项单元格<strong>全部为空</strong>才跳过
     * （学号有值但分项全空的行保留——由行级校验判"请至少填写一个分项"）。</p>
     *
     * @param sheet 数据表
     * @return 数据行列表
     * @throws BizException 400 表头行缺失或缺少必需列
     */
    private List<ImportRow> collectRows(Sheet sheet) {
        int[] cols = mapColumns(sheet);
        List<ImportRow> rows = new ArrayList<>();
        for (int r = FIRST_DATA_ROW_INDEX; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue; // 物理空行跳过
            }
            String sno = cellText(row, cols[0]);
            String ordinary = cellText(row, cols[1]);
            String midTerm = cellText(row, cols[2]);
            String experiment = cellText(row, cols[3]);
            String finalExam = cellText(row, cols[4]);
            if (sno.isEmpty() && ordinary.isEmpty() && midTerm.isEmpty()
                    && experiment.isEmpty() && finalExam.isEmpty()) {
                continue; // 全空行跳过（不计入 total）
            }
            ImportRow importRow = new ImportRow();
            importRow.setRowNum(r + 1); // Excel 1-based 物理行号（含表头行）
            importRow.setSno(sno);
            importRow.setOrdinary(ordinary);
            importRow.setMidTerm(midTerm);
            importRow.setExperiment(experiment);
            importRow.setFinalExam(finalExam);
            rows.add(importRow);
        }
        return rows;
    }

    /**
     * 表头列定位：第 1 行（0-based 0）按文本匹配五列，返回列下标数组
     * {@code [学号, 平时, 期中, 实验, 期末]}。
     *
     * @param sheet 数据表
     * @return 五列的下标数组
     * @throws BizException 400 表头行为空 / 缺「学号」列 / 缺分项列
     */
    private int[] mapColumns(Sheet sheet) {
        Row header = sheet.getRow(0);
        if (header == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "表头行为空，请使用下载的导入模板");
        }
        int snoCol = -1;
        int[] componentCols = {-1, -1, -1, -1};
        int last = header.getLastCellNum();
        for (int c = 0; c < last; c++) {
            String text = cellText(header, c);
            if (COL_SNO.equals(text)) {
                snoCol = c;
            }
            for (int i = 0; i < COL_COMPONENTS.length; i++) {
                if (COL_COMPONENTS[i].equals(text)) {
                    componentCols[i] = c;
                }
            }
        }
        if (snoCol < 0) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "表头缺少「学号」列，请使用下载的导入模板");
        }
        for (int i = 0; i < COL_COMPONENTS.length; i++) {
            if (componentCols[i] < 0) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "表头缺少「" + COL_COMPONENTS[i] + "」列，请使用下载的导入模板");
            }
        }
        return new int[]{snoCol, componentCols[0], componentCols[1], componentCols[2], componentCols[3]};
    }

    /**
     * 读单元格文本（DataFormatter + Locale.ROOT + trim；null 单元格/空单元格
     * 返回空串）。
     *
     * <p>坑 12：数值单元格（POI CELL_TYPE_NUMERIC）经 DataFormatter 格式化，
     * 85 → "85"、85.5 → "85.5"，不会出现科学计数文本；公式单元格取其缓存
     * 计算值文本。</p>
     *
     * @param row  目标行
     * @param col  列下标
     * @return 单元格文本（空串 = 空/不存在）
     */
    private String cellText(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) {
            return "";
        }
        return formatter.formatCellValue(cell).trim();
    }
}
