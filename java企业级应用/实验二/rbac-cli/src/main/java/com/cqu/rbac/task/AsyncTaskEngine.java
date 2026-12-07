package com.cqu.rbac.task;

import com.cqu.rbac.common.constants.Constants;
import com.cqu.rbac.common.enums.BizTaskStatus;
import com.cqu.rbac.domain.entity.AuditLog;
import com.cqu.rbac.domain.entity.BizTask;
import com.cqu.rbac.service.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 异步任务引擎：把长时任务提交到固定大小的线程池执行，前台菜单不阻塞。
 *
 * <p>关键设计：</p>
 * <ul>
 *   <li>线程池线程命名 {@code biz-worker-N}，日志中可直接看到任务在后台线程执行；</li>
 *   <li>Worker 只更新存储与日志，<b>不直接打印控制台</b>（ConsolePrinter 非线程安全，避免打断前台输入）；</li>
 *   <li>任务进度写入 store，前台通过“任务列表”轮询查看；</li>
 *   <li>取消通过 {@link Future#cancel(boolean)} + 协作式中断标记实现；</li>
 *   <li>结果写入 CSV 文件，任务记录保存文件路径与摘要，实现“执行完后能返回结果”。</li>
 * </ul>
 */
public class AsyncTaskEngine {

    private static final Logger log = LoggerFactory.getLogger(AsyncTaskEngine.class);

    /** 结果文件最多 5000 行，避免演示时生成过大文件 */
    private static final int MAX_ROWS = 5000;

    private final TaskStore store;
    private final AuditService auditService;
    private final ExecutorService executor;
    private final int stageDelayMs;
    private final Path reportDir;

    /** 在途任务（任务 id → 运行时句柄） */
    private final Map<Long, TaskRuntime> running = new ConcurrentHashMap<>();

    public AsyncTaskEngine(TaskStore store, AuditService auditService,
                           int poolSize, int stageDelayMs, Path reportDir) {
        this.store = store;
        this.auditService = auditService;
        this.stageDelayMs = Math.max(100, stageDelayMs);
        this.reportDir = reportDir;
        AtomicInteger seq = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(Math.max(1, poolSize), r -> {
            Thread thread = new Thread(r, "biz-worker-" + seq.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        log.info("异步任务引擎已启动：线程池={}，阶段耗时={}ms，结果目录={}",
                Math.max(1, poolSize), this.stageDelayMs, reportDir.toAbsolutePath());
    }

    /** 提交任务（调用前任务已入库，id 必须存在） */
    public void submit(BizTask task) {
        if (task == null || task.getId() == null) {
            throw new IllegalArgumentException("任务未入库，无法提交到线程池");
        }
        TaskRuntime runtime = new TaskRuntime();
        running.put(task.getId(), runtime);
        try {
            runtime.future = executor.submit(() -> execute(task, runtime));
            log.info("任务 {} 已提交到线程池（提交人 {}）", task.getTaskNo(), task.getRequesterName());
        } catch (RejectedExecutionException e) {
            running.remove(task.getId());
            log.error("任务 {} 提交失败：线程池已关闭", task.getTaskNo(), e);
            markFailed(task, "线程池已关闭，任务未执行", System.currentTimeMillis());
        }
    }

    /** 取消任务；返回是否找到在途任务（已结束的任务返回 false） */
    public boolean cancel(Long taskId) {
        if (taskId == null) {
            return false;
        }
        TaskRuntime runtime = running.get(taskId);
        if (runtime == null) {
            return false;
        }
        runtime.cancelled.set(true);
        Future<?> future = runtime.future;
        if (future != null) {
            future.cancel(true);
        }
        log.info("任务 id={} 已请求取消（协作式中断）", taskId);
        return true;
    }

    /** 当前在途任务数 */
    public int activeCount() {
        return running.size();
    }

    /** 关闭线程池：先请求取消全部在途任务，再等待最多 3 秒 */
    public void shutdown() {
        for (TaskRuntime runtime : running.values()) {
            runtime.cancelled.set(true);
            Future<?> future = runtime.future;
            if (future != null) {
                future.cancel(true);
            }
        }
        executor.shutdownNow();
        try {
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                log.warn("异步任务线程池未在 3 秒内完全终止");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log.info("异步任务引擎已关闭");
    }

    // ---------------- Worker 执行 ----------------

    private void execute(BizTask task, TaskRuntime runtime) {
        long start = System.currentTimeMillis();
        try {
            if (runtime.cancelled.get()) {
                markCancelled(task, start);
                return;
            }
            task.setStartedAt(LocalDateTime.now());
            update(task, BizTaskStatus.RUNNING, 5);

            for (int progress : new int[]{25, 50, 75, 90}) {
                sleep(runtime);
                update(task, BizTaskStatus.RUNNING, progress);
            }
            sleep(runtime);
            if (runtime.cancelled.get()) {
                throw new InterruptedException("任务已取消");
            }

            Path report = generateReport(task);
            if (runtime.cancelled.get()) {
                deleteQuietly(report);
                markCancelled(task, start);
                return;
            }
            markSuccess(task, start);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            markCancelled(task, start);
        } catch (Exception e) {
            log.error("[{}] 任务 {} 执行失败", Thread.currentThread().getName(), task.getTaskNo(), e);
            markFailed(task, e.getMessage(), start);
        } finally {
            running.remove(task.getId());
        }
    }

    private void sleep(TaskRuntime runtime) throws InterruptedException {
        Thread.sleep(stageDelayMs);
        if (runtime.cancelled.get()) {
            throw new InterruptedException("任务已取消");
        }
    }

    /** 更新进度并落库/落盘；日志带线程名，作为“线程异步执行”的直接证据 */
    private void update(BizTask task, BizTaskStatus status, int progress) {
        task.setStatus(status);
        task.setProgress(progress);
        store.update(task);
        log.info("[{}] 任务 {} 进度 {}%（{}）", Thread.currentThread().getName(),
                task.getTaskNo(), progress, status.getDescription());
    }

    private void markSuccess(BizTask task, long start) {
        long duration = System.currentTimeMillis() - start;
        task.setStatus(BizTaskStatus.SUCCESS);
        task.setProgress(100);
        task.setFinishedAt(LocalDateTime.now());
        task.setDurationMs(duration);
        task.setErrorMessage(null);
        store.update(task);
        log.info("[{}] 任务 {} 执行成功，耗时 {}ms，结果={}", Thread.currentThread().getName(),
                task.getTaskNo(), duration, task.getResultPath());
        audit(task, "TASK_FINISH", "SUCCESS", null, duration);
    }

    private void markFailed(BizTask task, String error, long start) {
        long duration = System.currentTimeMillis() - start;
        task.setStatus(BizTaskStatus.FAILED);
        task.setFinishedAt(LocalDateTime.now());
        task.setDurationMs(duration);
        task.setErrorMessage(truncate(error == null ? "未知错误" : error, 400));
        try {
            store.update(task);
        } catch (Exception updateError) {
            log.error("任务 {} 失败状态落库失败", task.getTaskNo(), updateError);
        }
        log.error("[{}] 任务 {} 执行失败：{}", Thread.currentThread().getName(), task.getTaskNo(), error);
        audit(task, "TASK_FINISH", "FAILURE", error, duration);
    }

    private void markCancelled(BizTask task, long start) {
        BizTask latest = null;
        try {
            latest = store.findById(task.getId());
        } catch (Exception e) {
            log.warn("读取任务 {} 最新状态失败：{}", task.getTaskNo(), e.getMessage());
        }
        if (latest != null && latest.getStatus() != null && latest.getStatus().isTerminal()
                && latest.getStatus() != BizTaskStatus.CANCELLED) {
            return; // 已完成/已失败的任务不被取消覆盖
        }
        long duration = System.currentTimeMillis() - start;
        task.setStatus(BizTaskStatus.CANCELLED);
        task.setFinishedAt(LocalDateTime.now());
        task.setDurationMs(duration);
        task.setErrorMessage("用户取消或程序退出");
        try {
            store.update(task);
        } catch (Exception e) {
            log.warn("任务 {} 取消状态落库失败：{}", task.getTaskNo(), e.getMessage());
        }
        if (task.getResultPath() != null) {
            deleteQuietly(Path.of(task.getResultPath()));
        }
        log.info("[{}] 任务 {} 已取消", Thread.currentThread().getName(), task.getTaskNo());
    }

    // ---------------- 结果文件 ----------------

    /**
     * 生成模拟财务报表 CSV（UTF-8 BOM + CRLF，Excel 直接可读）。
     * <p>内容为演示数据，不涉及真实业务；结果路径与摘要回填到任务记录。</p>
     */
    private Path generateReport(BizTask task) throws IOException {
        Files.createDirectories(reportDir);
        Path file = reportDir.resolve("report_" + task.getTaskNo() + ".csv");
        int rows = Math.max(1, Math.min(task.getDetailRows() == null ? 200 : task.getDetailRows(), MAX_ROWS));
        String[] departments = {"财务部", "市场部", "研发部", "运营部", "人力资源部"};
        Random random = new Random(task.getTaskNo().hashCode());
        BigDecimal total = BigDecimal.ZERO;

        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("序号,期间,部门,金额\r\n");
        for (int i = 1; i <= rows; i++) {
            BigDecimal amount = BigDecimal.valueOf(1000 + random.nextInt(900000), 2);
            total = total.add(amount);
            sb.append(i).append(',')
                    .append(task.getPeriod() == null ? "-" : task.getPeriod()).append(',')
                    .append(departments[i % departments.length]).append(',')
                    .append(amount).append("\r\n");
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        task.setResultPath(file.toAbsolutePath().toString());
        task.setResultSummary("共 " + rows + " 行，合计 ¥" + String.format(Locale.ROOT, "%,.2f", total));
        return file;
    }

    private void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("删除结果文件失败：{} - {}", file, e.getMessage());
        }
    }

    // ---------------- 审计 ----------------

    /** 后台线程没有 SessionManager 的 ThreadLocal 会话，使用提交时捕获的操作人信息写审计 */
    private void audit(BizTask task, String operation, String result, String error, long duration) {
        try {
            AuditLog auditLog = AuditLog.builder()
                    .userId(task.getRequesterId())
                    .username(task.getRequesterName())
                    .module(Constants.MODULE_BUSINESS)
                    .operation(operation)
                    .targetObject("taskNo=" + task.getTaskNo())
                    .detail("任务=" + task.getTaskName() + "，结果=" + (task.getResultSummary() == null
                            ? "-" : task.getResultSummary()))
                    .result(result)
                    .durationMs(duration)
                    .errorMessage(truncate(error, Constants.AUDIT_ERROR_MAX_LEN))
                    .build();
            auditService.record(auditLog);
        } catch (Exception e) {
            log.warn("任务 {} 审计落库失败：{}", task.getTaskNo(), e.getMessage());
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    /** 在途任务运行时句柄 */
    private static final class TaskRuntime {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private volatile Future<?> future;
    }
}
