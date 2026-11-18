/*
 * 成绩导入测试夹具生成器（M6，一次性 Java + POI 生成后保留备查）。
 *
 * 生成物（两个夹具，按输出路径名区分：文件名含 "bulk" 生成取消回归夹具，否则样本夹具）：
 *
 * (A) test/fixtures/score-import-sample.xlsx —— smoke-import.bat check 1-10 的上传素材。
 *
 * 夹具内容（两个 sheet，模拟"下载模板 -> 填写 -> 上传"的真实回流）：
 *   sheet1「填写说明」：占位说明（导入端按 sheet 名定位数据表，验证不会误选说明页）；
 *   sheet2「成绩录入模板」：表头 学号|平时|期中|实验|期末（第 1 行），
 *     第 2 行起 8 行数据，分项写数值单元格（验证 DataFormatter 读数路径）：
 *       行2  2024039522  85/88/90/86  -> 成功（CL240203 草稿行，档案 id 22）
 *       行3  2024039524  78/82/85/80  -> 成功（草稿行，档案 id 24）
 *       行4  2024039526  90/92/88/95  -> 成功（草稿行，档案 id 26）
 *       行5  2024039528  66/70/72/68  -> 成功（草稿行，档案 id 28）
 *       行6  2024039530  55/60/58/62  -> 成功（草稿行，档案 id 30）
 *       行7  2024999999  80/80/80/80  -> 失败：学号不存在
 *       行8  2024039502  120/80/80/80 -> 失败：分数必须在0-100（越界先于存在性判定）
 *       行9  2024039510  80/80/80/80  -> 失败：已发布不可导入
 *
 * 行9 学号选定口径（M6 四维评审整改：让"已发布不可导入"分支有真实覆盖）：
 *   原行9 复用行8 的 2024039502，但导入端 processRow 的校验顺序是
 *   「空学号 -> 文件内学号重复 -> 数值越界 -> ... -> 落库(已发布)」，
 *   故第二次出现的 2024039502 会先命中"文件内学号重复"而非"已发布"，
 *   导致"已发布不可导入"分支永不被触达（假覆盖）。改为一个<不在文件中重复出现>
 *   的<strong>已发布</strong>学号即可真实走完校验链后在 applyImportRow 抛"已发布不可导入"。
 *   查库选定：CL240203(class_id=6) 已发布行(status=1)为 biz_score id76-85
 *   (学号 2024039502..2024039520)，其中 <strong>2024039510</strong>
 *   (档案 biz_student id=10，成绩行 biz_score id=80，ordinary=88.0/total=85.0/grade=B)
 *   未被行8(2024039502)占用，选之作行9；smoke-import 新增 mysql 断言该行
 *   ordinary 保持种子值 88.0 不被导入改写。
 *
 * 预期（smoke-import 断言口径）：成功 5 条，失败 3 条；
 *   档案 22 草稿行分项更新为 85/88/90/86，总分 = 85*.15+88*.15+90*.30+86*.40
 *   = 87.35 -> HALF_UP 1 位小数 = 87.4，等级 B（class 6 课程 CS203 为
 *   EXPERIMENT 类型，15/15/30/40 策略）。
 *
 * (B) test/fixtures/score-import-bulk.xlsx —— smoke-import.bat check 11-13 取消回归夹具。
 *
 * 用途（头注释说明）：把导入任务拖到<可被取消>的时长——1500 行数据，
 *   每行都走完整校验 + 失败记录（逐行 isCancelled 探针 + 进度 flush），
 *   使异步 runner 运行数秒，测试可在任务 RUNNING 中POST cancel 命中 CANCELLED 分支。
 *   构成：前 5 行 = 当前 CL240203 草稿行学号(2024039522/24/26/28/30，有效、会成功，
 *   写入后由 cleanup 恢复)；其后 1495 行 = 重复学号 2024039530(命中行5，
 *   第二次起判"文件内学号重复" -> 失败)。5 + 1495 = 1500。
 *   学号 2024039530 仅在本夹具失败明细出现(样本夹具失败明细为 2024999999/02/10)，
 *   故取消通知可按 ASCII 学号 2024039530 在 GBK bat 内匹配(中文"已取消"无法落 bat)。
 *
 * 生成命令（在 gradeboot 目录执行；POI 最小依赖集取自本地 m2 仓库——
 * 不用 mvn dependency:build-classpath 的全量 cp：其长度超 cmd 8191 字符
 * 上限会被静默截断，尾部的 POI jar 丢失导致"程序包不存在"）：
 *   set "M2=%USERPROFILE%\.m2\repository"
 *   set "POI_CP=%M2%\org\apache\poi\poi-ooxml\5.2.5\poi-ooxml-5.2.5.jar;%M2%\org\apache\poi\poi\5.2.5\poi-5.2.5.jar;%M2%\org\apache\poi\poi-ooxml-lite\5.2.5\poi-ooxml-lite-5.2.5.jar;%M2%\org\apache\xmlbeans\xmlbeans\5.2.0\xmlbeans-5.2.0.jar;%M2%\org\apache\commons\commons-compress\1.25.0\commons-compress-1.25.0.jar;%M2%\commons-io\commons-io\2.15.0\commons-io-2.15.0.jar;%M2%\org\apache\commons\commons-collections4\4.4\commons-collections4-4.4.jar;%M2%\commons-codec\commons-codec\1.18.0\commons-codec-1.18.0.jar;%M2%\org\apache\commons\commons-math3\3.6.1\commons-math3-3.6.1.jar;%M2%\com\zaxxer\SparseBitSet\1.3\SparseBitSet-1.3.jar;%M2%\com\github\virtuald\curvesapi\1.08\curvesapi-1.08.jar;%M2%\org\apache\logging\log4j\log4j-api\2.24.3\log4j-api-2.24.3.jar"
 *   %JAVA_HOME%\bin\javac -encoding UTF-8 -cp "%POI_CP%" -d "%TEMP%\genfix-classes" test\gen-fixture.java
 *   %JAVA_HOME%\bin\java -Dfile.encoding=UTF-8 -cp "%POI_CP%;%TEMP%\genfix-classes" GenFixture test\fixtures\score-import-sample.xlsx
 *   %JAVA_HOME%\bin\java -Dfile.encoding=UTF-8 -cp "%POI_CP%;%TEMP%\genfix-classes" GenFixture test\fixtures\score-import-bulk.xlsx
 *
 * 注意：本文件不参与 Maven 构建（位于 src 之外的 test/ 目录），仅作生成器留存。
 * 类声明为非 public——javac 允许非 public 类与文件名不一致（文件名按交付物
 * 约定固定为 gen-fixture.java），运行入口仍为 java GenFixture。
 */
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileOutputStream;
import java.io.OutputStream;

class GenFixture {

    /** 表头（与 ScoreTemplateExporter / ScoreExcelImporter 契约一致） */
    private static final String[] HEADERS = {"学号", "平时", "期中", "实验", "期末"};

    /** 样本夹具数据行：学号 + 四个分项（数值）；预期 5 成功 / 3 失败（见类 Javadoc 行2-9 口径） */
    private static final String[][] SAMPLE_ROWS = {
            {"2024039522", "85", "88", "90", "86"},
            {"2024039524", "78", "82", "85", "80"},
            {"2024039526", "90", "92", "88", "95"},
            {"2024039528", "66", "70", "72", "68"},
            {"2024039530", "55", "60", "58", "62"},
            {"2024999999", "80", "80", "80", "80"},
            {"2024039502", "120", "80", "80", "80"},
            // 行9：已发布不可导入——选用未在文件中重复的已发布学号 2024039510
            // （查库：CL240203 已发布行 id80/档案 id10/ordinary=88.0），避开行8 的
            // 2024039502，否则先命中"文件内学号重复"使该分支无实覆盖（详见类 Javadoc）。
            {"2024039510", "80", "80", "80", "80"},
    };

    /** 取消回归夹具的有效草稿学号行（前 5 行，会成功并改写草稿，cleanup 负责恢复） */
    private static final String[][] BULK_VALID_ROWS = {
            {"2024039522", "60", "61", "62", "63"},
            {"2024039524", "64", "65", "66", "67"},
            {"2024039526", "68", "69", "70", "71"},
            {"2024039528", "72", "73", "74", "75"},
            {"2024039530", "76", "77", "78", "79"},
    };

    /** 取消回归夹具的重复学号（命中 BULK_VALID_ROWS 行5 的 2024039530，第二次起判"文件内学号重复"） */
    private static final String BULK_DUP_SNO = "2024039530";

    /** 取消回归夹具重复学号行数（5 有效 + 1495 重复 = 1500） */
    private static final int BULK_DUP_COUNT = 1495;

    /** 取消回归夹具总行数 */
    private static final int BULK_TOTAL = BULK_VALID_ROWS.length + BULK_DUP_COUNT;

    /**
     * 入口：按输出路径生成夹具 xlsx（文件名含 "bulk" → 取消回归夹具，否则样本夹具）。
     *
     * @param args args[0] = 输出路径（缺省 score-import-sample.xlsx）
     * @throws Exception 写文件失败
     */
    public static void main(String[] args) throws Exception {
        String path = args.length > 0 ? args[0] : "score-import-sample.xlsx";
        String[][] rows;
        String note;
        if (path.toLowerCase().contains("bulk")) {
            rows = buildBulkRows();
            note = BULK_TOTAL + " data rows (5 valid draft snos + " + BULK_DUP_COUNT
                    + " duplicate sno) - cancel regression fixture (long enough to cancel mid-run)";
        } else {
            rows = SAMPLE_ROWS;
            note = "8 data rows: expect 5 success / 3 failed";
        }
        writeWorkbook(path, rows);
        System.out.println("fixture written: " + path + " (" + note + ")");
    }

    /**
     * 组装取消回归夹具数据行：前 5 行有效草稿学号 + 其后 1495 行重复学号。
     *
     * @return 1500 行数据（学号 + 四分项）
     */
    private static String[][] buildBulkRows() {
        String[][] rows = new String[BULK_TOTAL][];
        for (int i = 0; i < BULK_VALID_ROWS.length; i++) {
            rows[i] = BULK_VALID_ROWS[i];
        }
        for (int i = BULK_VALID_ROWS.length; i < BULK_TOTAL; i++) {
            rows[i] = new String[]{BULK_DUP_SNO, "80", "80", "80", "80"};
        }
        return rows;
    }

    /**
     * 写出夹具 xlsx（填写说明 sheet + 成绩录入模板 sheet）。
     *
     * @param path 输出路径
     * @param rows 数据行（学号 + 四分项）
     * @throws Exception 写文件失败
     */
    private static void writeWorkbook(String path, String[][] rows) throws Exception {
        try (Workbook workbook = new XSSFWorkbook();
             OutputStream out = new FileOutputStream(path)) {
            // sheet1 填写说明（占位）：验证导入端按 sheet 名定位数据表
            Sheet guide = workbook.createSheet("填写说明");
            Row note = guide.createRow(0);
            note.createCell(0).setCellValue("fixture guide sheet (not the data sheet)");

            // sheet2 成绩录入模板：表头 + 数据行（学号文本，分项数值）
            Sheet sheet = workbook.createSheet("成绩录入模板");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                // 学号写文本单元格（学号是字符串语义，防数值化丢前导零）
                row.createCell(0).setCellValue(rows[r][0]);
                // 分项写数值单元格（走 DataFormatter 读数路径，防科学计数）
                for (int c = 1; c <= 4; c++) {
                    row.createCell(c).setCellValue(Double.parseDouble(rows[r][c]));
                }
            }
            workbook.write(out);
        }
    }
}
