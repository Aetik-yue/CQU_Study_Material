package com.cqu.webgrade.task;

import com.cqu.webgrade.config.AppContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.List;

/**
 * CSV 成绩导入任务（在工作线程执行）。
 * <p>
 * CSV 格式：学号,平时,期中,实验,期末（首行可为表头，自动跳过）。
 * 逐行校验：学号存在且已选该班；分数 0~100 或空（空=跳过该项）。
 * 每 5 行心跳一次进度；结束后汇总失败明细写入任务结果。
 */
public class CsvImportTask implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(CsvImportTask.class);

    private final long taskId;
    private final long classId;
    private final String csvContent;
    private final String creator;

    public CsvImportTask(long taskId, long classId, String csvContent, String creator) {
        this.taskId = taskId;
        this.classId = classId;
        this.csvContent = csvContent;
        this.creator = creator;
    }

    @Override
    public void run() {
        var ctx = AppContext.get();
        ctx.bizTaskDao().markRunning(taskId);
        List<String> lines = csvContent.split("\r?\n").length == 0
                ? List.of() : List.of(csvContent.split("\r?\n"));
        var studentDao = ctx.studentDao();
        var scoreDao = ctx.scoreDao();

        int total = 0, ok = 0, fail = 0;
        StringBuilder failMsg = new StringBuilder();

        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (total == 0 && (line.contains("学号") || line.toLowerCase().contains("sno"))) {
                continue; // 表头行
            }
            total++;
            String[] cols = line.split("[,，]", -1); // 兼容中文逗号
            String sno = cols.length > 0 ? cols[0].trim() : "";
            try {
                var stu = studentDao.findBySno(sno);
                if (stu == null) {
                    throw new IllegalArgumentException("学号不存在");
                }
                var score = scoreDao.findByStudentAndClass(stu.getId(), classId);
                if (score == null) {
                    throw new IllegalArgumentException("该学生未选择此教学班");
                }
                if (score.getStatus() != null && score.getStatus() == 1) {
                    throw new IllegalArgumentException("成绩已发布，禁止导入覆盖");
                }
                if (cols.length > 1 && !cols[1].isBlank()) {
                    score.setOrdinary(parse(cols[1], "平时"));
                    score.setOrdinaryTime(java.time.LocalDateTime.now());
                }
                if (cols.length > 2 && !cols[2].isBlank()) {
                    score.setMid(parse(cols[2], "期中"));
                    score.setMidTime(java.time.LocalDateTime.now());
                }
                if (cols.length > 3 && !cols[3].isBlank()) {
                    score.setExperiment(parse(cols[3], "实验"));
                    score.setExperimentTime(java.time.LocalDateTime.now());
                }
                if (cols.length > 4 && !cols[4].isBlank()) {
                    score.setFinalExam(parse(cols[4], "期末"));
                    score.setFinalTime(java.time.LocalDateTime.now());
                }
                scoreDao.upsert(score);
                ok++;
            } catch (Exception e) {
                fail++;
                if (failMsg.length() < 400) {
                    failMsg.append("第").append(total).append("行(").append(sno).append("): ")
                            .append(e.getMessage()).append("；");
                }
            }

            // 每 5 行或最后一行：心跳进度
            if (total % 5 == 0) {
                TaskExecutor.progress(taskId, total * 100 / Math.max(1, lines.size() - 1), ok, fail);
            }
        }

        String result = fail == 0
                ? "导入完成：成功 " + ok + " 行"
                : "成功 " + ok + " 行，失败 " + fail + " 行。明细：" + failMsg;
        TaskExecutor.finish(taskId, fail == 0 || ok > 0, result, creator);
        log.info("CSV 导入完成: task={} ok={} fail={}", taskId, ok, fail);
    }

    private static BigDecimal parse(String v, String label) {
        try {
            BigDecimal d = new BigDecimal(v.trim());
            if (d.doubleValue() < 0 || d.doubleValue() > 100) {
                throw new IllegalArgumentException(label + "成绩超出 0~100");
            }
            return d;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + "成绩格式错误：" + v);
        }
    }
}
