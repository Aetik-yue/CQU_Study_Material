package com.cqu.gradeboot.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradeboot.biz.entity.BizStudent;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.biz.score.service.ScoreService;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.event.AuditEvent;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.excel.ImportRow;
import com.cqu.gradeboot.excel.ScoreExcelImporter;
import com.cqu.gradeboot.task.dto.ImportPayload;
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
 * 成绩导入<strong>异步执行器</strong>（M6，@Async("taskExecutor")）。
 *
 * <p>编排流程（契约钉死）：</p>
 * <pre>
 *   start（QUEUED→RUNNING；已被取消则直接收工）
 *     → parse（POI 完整解析；整文件级异常 → FAILED + summary 原因）
 *     → 逐行：isCancelled 探针 → 行级校验 → upsert（ScoreService.applyImportRow）
 *       · 单行异常只记 failed 继续（失败隔离，不中断整批）
 *       · 每 10 行 progress flush（含收尾 flush → 100）
 *     → succeed / finishCancelled（发完成事件 → 通知发起人；完成审计埋点）
 * </pre>
 *
 * <p><strong>行级 upsert 语义</strong>（按 (学号→student_id, classId) 找
 * biz_score 行）：学号不存在 → 失败"学号不存在"；数值越界/非数字 → 失败
 * "分数必须在0-100"；文件内重复学号第二次起 → 失败"文件内学号重复"；
 * 行已发布 → {@code ScoreService.applyImportRow} 抛"已发布不可导入"；
 * 草稿行 → 字段级更新 + {@code ScorePolicyFactory.recalc} 重算
 * （单一入口，本类不复制任何重算逻辑）。</p>
 *
 * <p><strong>取消（协作式）</strong>：每行处理前 {@code isCancelled} 探针，
 * 发现 CANCELLED 立即停（剩余行跳过、summary 记"已取消"）；终态写
 * {@code finishCancelled}（不翻状态——取消时刻与通知归 cancel()）。
 * 若 succeed 的 CAS 与并发取消撞车（0 行），放弃终态让取消方结论成立。</p>
 *
 * <p><strong>线程模型</strong>：本方法运行在 taskExecutor 工作线程，
 * <strong>UserContext 不可用</strong>（ThreadLocal 不跨线程）——身份已由
 * {@link ImportPayload} 快照；每个状态流转/行落库各自短事务（见
 * {@link TaskService} 事务口径）。</p>
 *
 * <p>附录A 坑 6：{@code @Async} 方法必须 public 且经代理调用——由
 * {@link ScoreImportSubmitService} 经容器注入的本 bean 代理调起。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class ScoreImportAsyncRunner {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(ScoreImportAsyncRunner.class);

    /** 进度刷新间隔（行）：每 10 行 flush 一次（契约：至少每 10 行或每行，取性能合理者） */
    private static final int PROGRESS_FLUSH_EVERY = 10;

    /** 失败明细最多保留条数（摘要只展示前 5 条） */
    private static final int MAX_FAILURE_DETAILS = 5;

    /**
     * 摘要最大字符数（biz_task.result_summary VARCHAR(500) 上限）。
     *
     * <p>public 供 {@code event.TaskCompletedListener} 引用：完成通知的 content
     * 直接取本摘要，其兜底再截断复用同一上限（content 列同为 VARCHAR(500)），
     * 避免两处各写 500 字面量漂移。</p>
     */
    public static final int SUMMARY_MAX_LEN = 500;

    /** 分数上界（含） */
    private static final BigDecimal SCORE_MAX = BigDecimal.valueOf(100);

    /** 写侧任务状态机 */
    private final TaskService taskService;

    /** Excel 解析器（异步端完整解析） */
    private final ScoreExcelImporter scoreExcelImporter;

    /** 成绩 Service（导入行写入口：字段级 CAS + recalc 单一入口） */
    private final ScoreService scoreService;

    /** 学生 Mapper（学号 → 档案 id） */
    private final BizStudentMapper bizStudentMapper;

    /** 审计事件发布器（任务完成埋点；异步线程无 UserContext，用载荷身份快照） */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param taskService         写侧任务状态机
     * @param scoreExcelImporter  Excel 解析器
     * @param scoreService        成绩 Service（applyImportRow）
     * @param bizStudentMapper    学生 Mapper
     * @param auditPublisher      审计发布器
     */
    public ScoreImportAsyncRunner(TaskService taskService,
                                  ScoreExcelImporter scoreExcelImporter,
                                  ScoreService scoreService,
                                  BizStudentMapper bizStudentMapper,
                                  AuditPublisher auditPublisher) {
        this.taskService = taskService;
        this.scoreExcelImporter = scoreExcelImporter;
        this.scoreService = scoreService;
        this.bizStudentMapper = bizStudentMapper;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 异步执行导入任务（taskExecutor 工作线程入口）。
     *
     * <p>整体兜底：任何逃逸出逐行 catch 的异常都落 FAILED 终态 + error 日志
     * （不允许任务永远停在 RUNNING——进度轮询端收不到终态会无限轮询）。</p>
     *
     * @param payload 导入任务载荷（身份快照 + 文件字节 + 目标班级）
     */
    @Async("taskExecutor")
    public void run(ImportPayload payload) {
        Long taskId = payload.getTaskId();
        String taskNo = payload.getTaskNo();
        long begin = AuditPublisher.nowNanos(); // 完成审计计时起点（契约：beginNanos 模式）
        try {
            // 排队窗口已被取消/终态：cancel() 已写终态与通知，runner 直接收工
            if (!taskService.start(taskId, payload.getTotalRows())) {
                log.info("[score-import] start CAS lost (cancelled before pickup): taskNo={}", taskNo);
                return;
            }
            List<ImportRow> rows;
            try {
                rows = scoreExcelImporter.parse(payload.getFileBytes());
            } catch (Exception e) {
                // 整文件级异常（打不开/空 sheet/表头缺列）：FAILED + summary 原因（契约）
                String summary = truncate("导入失败：" + e.getMessage());
                log.warn("[score-import] file-level parse failure: taskNo={} reason={}",
                        taskNo, e.getMessage());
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
            // 兜底：绝不把任务留在 RUNNING（轮询端会无限等终态）
            log.error("[score-import] unexpected runner failure: taskNo={}", taskNo, e);
            String summary = truncate("导入异常：" + e.getMessage());
            taskService.fail(taskId, summary);
            auditFinish(payload, "task.import.failed", summary, begin);
        }
    }

    /**
     * 逐行处理主循环（校验 → upsert → 进度刷新 → 终态）。
     *
     * @param payload 任务载荷
     * @param rows    数据行列表（空行已跳过）
     * @param begin   审计计时起点（{@link AuditPublisher#nowNanos()}，完成埋点用）
     */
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
            // 协作式取消探针：每行处理前检查，发现即停（剩余行跳过）
            if (taskService.isCancelled(taskId)) {
                cancelled = true;
                break;
            }
            String reason;
            try {
                reason = processRow(payload, row, seenSno);
            } catch (BizException e) {
                // 业务规则失败（已发布不可导入/未选本班等）：记 failed 继续（失败隔离）
                reason = e.getMessage();
            } catch (Exception e) {
                // 单行系统异常同样不中断整批：记 failed + error 留痕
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
            // 进度刷新：每 10 行一次（收尾那次在循环外统一 flush）
            if (processed % PROGRESS_FLUSH_EVERY == 0) {
                taskService.progress(taskId, processed, total);
            }
        }
        // 收尾进度 flush（total <= 10 的小文件靠这一次到 100）
        taskService.progress(taskId, processed, total);
        if (cancelled) {
            // 取消终态：只补计数/摘要，不翻状态（cancel() 已写 CANCELLED + 通知）
            taskService.finishCancelled(taskId, success, failed,
                    buildSummary(success, failed, details, "已取消，", total - processed));
            auditFinish(payload, "task.import.cancelled", null, begin);
            log.info("[score-import] cancelled by operator: taskNo={} processed={}/{}",
                    taskNo, processed, total);
            return;
        }
        taskService.succeed(taskId, success, failed,
                buildSummary(success, failed, details, "", 0));
        auditFinish(payload, "task.import.done", null, begin);
        log.info("[score-import] done: taskNo={} success={} failed={} total={}",
                taskNo, success, failed, total);
    }

    /**
     * 任务完成审计埋点（契约：import 提交 + 取消 + 完成三处审计的"完成"侧）。
     *
     * <p><strong>异步线程身份口径</strong>：runner 运行在 taskExecutor 工作线程，
     * {@code UserContext}（ThreadLocal）为空——{@code AuditPublisher.publishSuccess}
     * 的便捷口径会取到 null 身份，故此处走全参数工厂
     * {@link AuditEvent#success}，身份取 {@link ImportPayload} 提交线程的快照
     * （operatorId/operatorName）。IP 同理：异步线程无请求上下文，
     * {@code currentIp()} 静默返回空串（审计 IP 对后台任务无意义，登录态提交
     * 时点的 IP 已由提交审计记录）。</p>
     *
     * <p>失败语义：FAILED 终态记 result=0 并带 summary 原因；SUCCESS/CANCELLED
     * 记 result=1（任务本身正常走完生命周期，行级失败数在 target 里体现，
     * 不算审计失败）。</p>
     *
     * @param payload   任务载荷（身份快照）
     * @param operation 操作名（task.import.done / failed / cancelled）
     * @param errorMsg  失败原因（成功/取消传 null）
     * @param begin     计时起点（{@link AuditPublisher#nowNanos()} 返回值）
     */
    private void auditFinish(ImportPayload payload, String operation, String errorMsg, long begin) {
        long durationMs = (System.nanoTime() - begin) / 1_000_000L;
        AuditEvent event = errorMsg == null
                ? AuditEvent.success(payload.getOperatorId(), payload.getOperatorName(),
                        "task", operation,
                        "taskNo=" + payload.getTaskNo() + ",classId=" + payload.getClassId(),
                        auditPublisher.currentIp(), durationMs)
                : AuditEvent.fail(payload.getOperatorId(), payload.getOperatorName(),
                        "task", operation,
                        "taskNo=" + payload.getTaskNo() + ",classId=" + payload.getClassId(),
                        errorMsg, auditPublisher.currentIp(), durationMs);
        auditPublisher.publish(event);
    }

    /**
     * 单行处理：行级校验 → 学号解析 → upsert 落库。
     *
     * <p>校验顺序（契约口径）：空学号 → 文件内重复 → 数值越界/非数字 →
     * 分项全空 → 学号不存在 → 落库（已发布/未选本班由 applyImportRow 抛）。
     * 顺序含义：同一行多重问题时，报告最靠近"文件格式"的原因。</p>
     *
     * @param payload  任务载荷（取 classId）
     * @param row      数据行
     * @param seenSno  文件内已见学号集合（重复判定，调用方持有）
     * @return null = 成功；非 null = 失败原因（记入 failed 明细）
     * @throws BizException 落库层业务失败（已发布不可导入/该学生未选本班课程）
     */
    private String processRow(ImportPayload payload, ImportRow row, Set<String> seenSno) {
        String sno = row.getSno();
        if (sno.isEmpty()) {
            return "学号不能为空";
        }
        if (!seenSno.add(sno)) {
            return "文件内学号重复";
        }
        BigDecimal[] values = new BigDecimal[4];
        String[] raws = {row.getOrdinary(), row.getMidTerm(),
                row.getExperiment(), row.getFinalExam()};
        boolean any = false;
        for (int i = 0; i < raws.length; i++) {
            String raw = raws[i];
            if (raw == null || raw.isEmpty()) {
                continue; // 空单元格 = 该分项不修改（与 PUT 部分更新同语义）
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
        BizStudent student = bizStudentMapper.selectOne(new LambdaQueryWrapper<BizStudent>()
                .eq(BizStudent::getSno, sno));
        if (student == null) {
            return "学号不存在";
        }
        // 草稿行字段级更新 + 重算（ScoreService/ScorePolicyFactory 单一入口，
        // 禁止在本类复制重算逻辑）；已发布行在此抛 BizException"已发布不可导入"
        scoreService.applyImportRow(student.getId(), payload.getClassId(),
                values[0], values[1], values[2], values[3]);
        return null;
    }

    /**
     * 组装结果摘要（契约格式 + 500 字符截断）：
     * {@code 成功 N 条，失败 M 条}（有失败时 {@code ；失败明细：学号XXX(原因)，...}
     * 前 5 条）；取消时加「已取消，」前缀与「（剩余 K 行跳过）」后缀。
     *
     * @param success  成功行数
     * @param failed   失败行数
     * @param details  失败明细（已含"学号XXX(原因)"格式，最多前 5 条）
     * @param prefix   前缀（取消场景传"已取消，"，否则空串）
     * @param skipped  跳过行数（取消场景的剩余行，否则 0）
     * @return 摘要（≤500 字符）
     */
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

    /**
     * 摘要截断到 500 字符（biz_task.result_summary VARCHAR(500) 上限，
     * 与 TaskCompletedListener 的 content 兜底截断同口径）。
     *
     * @param text 原文（null 返回空串）
     * @return 截断后文本
     */
    private String truncate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= SUMMARY_MAX_LEN ? text : text.substring(0, SUMMARY_MAX_LEN);
    }
}
