package com.cqu.gradecloud.task;

import com.cqu.gradecloud.api.dto.AuditLogPushReq;
import com.cqu.gradecloud.api.dto.StudentMetaDTO;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.biz.score.service.ScoreService;
import com.cqu.gradecloud.biz.service.AcademicMetaFacade;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.excel.ImportRow;
import com.cqu.gradecloud.excel.ScoreExcelImporter;
import com.cqu.gradecloud.task.dto.ImportPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 成绩导入异步执行器（运行于 {@code taskExecutor}，通过 {@link AcademicMetaFacade} 解析学号）。
 *
 * @author 20240395严浩睿
 */
@Component
public class ScoreImportAsyncRunner {

    private static final Logger log = LoggerFactory.getLogger(ScoreImportAsyncRunner.class);
    private static final int PROGRESS_FLUSH_EVERY = 10;
    private static final int MAX_FAILURE_DETAILS = 5;
    public static final int SUMMARY_MAX_LEN = 500;
    private static final BigDecimal SCORE_MAX = BigDecimal.valueOf(100);

    private final TaskService taskService;
    private final ScoreExcelImporter scoreExcelImporter;
    private final ScoreService scoreService;
    private final AcademicMetaFacade metaFacade;
    private final RemoteAuditPublisher auditPublisher;

    public ScoreImportAsyncRunner(TaskService taskService,
                                  ScoreExcelImporter scoreExcelImporter,
                                  ScoreService scoreService,
                                  AcademicMetaFacade metaFacade,
                                  RemoteAuditPublisher auditPublisher) {
        this.taskService = taskService;
        this.scoreExcelImporter = scoreExcelImporter;
        this.scoreService = scoreService;
        this.metaFacade = metaFacade;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 异步解析与逐行入库。
     */
    @Async("taskExecutor")
    public void run(ImportPayload payload) {
        Long taskId = payload.getTaskId();
        String taskNo = payload.getTaskNo();
        long begin = RemoteAuditPublisher.nowNanos();
        try {
            if (!taskService.start(taskId, payload.getTotalRows())) {
                log.info("[score-import] start CAS lost (cancelled before pickup): taskNo={}", taskNo);
                return;
            }
            List<ImportRow> rows;
            try {
                rows = scoreExcelImporter.parse(payload.getFileBytes());
            } catch (Exception e) {
                String summary = truncate("导入失败：" + e.getMessage());
                log.warn("[score-import] file-level parse failure: taskNo={} reason={}", taskNo, e.getMessage());
                taskService.fail(taskId, summary);
                auditFinish(payload, "task.import.failed", summary, begin);
                return;
            }
            if (rows.isEmpty()) {
                String summary = "导入失败：文件无数据行";
                taskService.fail(taskId, summary);
                auditFinish(payload, "task.import.failed", summary, begin);
                return;
            }
            processRows(payload, rows, begin);
        } catch (Exception e) {
            log.error("[score-import] unexpected runner failure: taskNo={}", taskNo, e);
            String summary = truncate("导入异常：" + e.getMessage());
            taskService.fail(taskId, summary);
            auditFinish(payload, "task.import.failed", summary, begin);
        }
    }

    private void processRows(ImportPayload payload, List<ImportRow> rows, long begin) {
        Long taskId = payload.getTaskId();
        String taskNo = payload.getTaskNo();
        int total = rows.size();
        Set<String> seenSno = new HashSet<>();
        List<String> details = new ArrayList<>();
        int success = 0;
        int failed = 0;
        int processed = 0;
        boolean cancelled = false;

        for (ImportRow row : rows) {
            if (taskService.isCancelled(taskId)) {
                cancelled = true;
                break;
            }
            String reason;
            try {
                reason = processRow(payload, row, seenSno);
            } catch (BizException e) {
                reason = e.getMessage();
            } catch (Exception e) {
                reason = "系统错误";
                log.error("[score-import] row failure: taskNo={} row={} sno={}",
                        taskNo, row.getRowNum(), row.getSno(), e);
            }
            if (reason == null) {
                success++;
            } else {
                failed++;
                if (details.size() < MAX_FAILURE_DETAILS) {
                    details.add("学号" + row.getSno() + "(" + reason + ")");
                }
            }
            processed++;
            if (processed % PROGRESS_FLUSH_EVERY == 0) {
                taskService.progress(taskId, processed, total);
            }
        }
        taskService.progress(taskId, processed, total);
        if (cancelled) {
            taskService.finishCancelled(taskId, success, failed,
                    buildSummary(success, failed, details, "已取消，", total - processed));
            auditFinish(payload, "task.import.cancelled", null, begin);
            return;
        }
        taskService.succeed(taskId, success, failed, buildSummary(success, failed, details, "", 0));
        auditFinish(payload, "task.import.done", null, begin);
    }

    private void auditFinish(ImportPayload payload, String operation, String errorMsg, long begin) {
        long durationMs = (System.nanoTime() - begin) / 1_000_000L;
        AuditLogPushReq req = new AuditLogPushReq();
        req.setUserId(payload.getOperatorId());
        req.setUsername(payload.getOperatorName());
        req.setModule("task");
        req.setOperation(operation);
        req.setTarget("taskNo=" + payload.getTaskNo() + ",classId=" + payload.getClassId());
        req.setResult(errorMsg == null ? 1 : 0);
        req.setErrorMsg(errorMsg);
        req.setIp("");
        req.setDurationMs((int) durationMs);
        auditPublisher.dispatch(req);
    }

    private String processRow(ImportPayload payload, ImportRow row, Set<String> seenSno) {
        String sno = row.getSno();
        if (sno.isEmpty()) {
            return "学号不能为空";
        }
        if (!seenSno.add(sno)) {
            return "文件内学号重复";
        }
        BigDecimal[] values = new BigDecimal[4];
        String[] raws = {row.getOrdinary(), row.getMidTerm(), row.getExperiment(), row.getFinalExam()};
        boolean any = false;
        for (int i = 0; i < raws.length; i++) {
            String raw = raws[i];
            if (raw == null || raw.isEmpty()) {
                continue;
            }
            BigDecimal value;
            try {
                value = new BigDecimal(raw);
            } catch (NumberFormatException e) {
                return "分数必须在0-100";
            }
            if (value.signum() < 0 || value.compareTo(SCORE_MAX) > 0) {
                return "分数必须在0-100";
            }
            values[i] = value;
            any = true;
        }
        if (!any) {
            return "请至少填写一个分项";
        }
        StudentMetaDTO student = metaFacade.getStudentBySno(sno);
        if (student == null) {
            return "学号不存在";
        }
        scoreService.applyImportRow(student.getId(), payload.getClassId(),
                values[0], values[1], values[2], values[3]);
        return null;
    }

    private String buildSummary(int success, int failed, List<String> details,
                                String prefix, int skipped) {
        StringBuilder sb = new StringBuilder();
        sb.append(prefix)
                .append("成功 ").append(success)
                .append(" 条，失败 ").append(failed).append(" 条");
        if (!details.isEmpty()) {
            sb.append("；失败明细：").append(String.join("，", details));
        }
        if (skipped > 0) {
            sb.append("（剩余 ").append(skipped).append(" 行跳过）");
        }
        return truncate(sb.toString());
    }

    private String truncate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= SUMMARY_MAX_LEN ? text : text.substring(0, SUMMARY_MAX_LEN);
    }
}
