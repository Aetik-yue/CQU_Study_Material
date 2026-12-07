package com.cqu.webgrade.task;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.domain.entity.BizTask;
import com.cqu.webgrade.event.EventBus;
import com.cqu.webgrade.event.TaskFinishEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 异步任务执行器：提交 CSV 导入等任务到固定线程池，进度写 biz_task。
 * <p>
 * Servlet 提交后立即返回 taskId，前端轮询进度——HTTP 线程零阻塞。
 * 容器关闭时由 AppContextListener shutdownNow，在途任务被中断并标记 FAILED。
 */
public class TaskExecutor {

    private static final Logger log = LoggerFactory.getLogger(TaskExecutor.class);

    private final AppContext ctx;
    private final AtomicLong submitted = new AtomicLong();
    private final AtomicInteger running = new AtomicInteger();

    public TaskExecutor(AppContext ctx) {
        this.ctx = ctx;
    }

    /** 提交导入任务：先落 biz_task 拿 id，再投线程池 */
    public long submitScoreImport(String fileName, int totalRows, String creator,
                                  long classId, String csvContent) {
        BizTask t = new BizTask();
        t.setTaskType(BizTask.TYPE_SCORE_IMPORT);
        t.setTaskName("成绩导入：" + fileName);
        t.setTotalRows(totalRows);
        t.setCreator(creator);
        long id = ctx.bizTaskDao().insert(t);
        submitted.incrementAndGet();
        ctx.taskPool().submit(new CsvImportTask(id, classId, csvContent, creator));
        log.info("任务已提交: id={} type={} rows={} by {}", id, t.getTaskType(), totalRows, creator);
        return id;
    }

    /** 任务线程内调用：更新进度 */
    public static void progress(long taskId, int progress, int okRows, int failRows) {
        AppContext.get().bizTaskDao().progress(taskId, progress, okRows, failRows);
    }

    /** 任务线程内调用：终态 + 发布完成事件（通知发起人） */
    public static void finish(long taskId, boolean success, String resultMsg, String creator) {
        var dao = AppContext.get().bizTaskDao();
        dao.finish(taskId, success ? BizTask.STATUS_SUCCESS : BizTask.STATUS_FAILED, resultMsg);
        BizTask t = dao.findById(taskId);
        Long creatorUserId = null;
        if (creator != null) {
            var u = AppContext.get().userDao().findByUsername(creator);
            if (u != null) {
                creatorUserId = u.getId();
            }
        }
        EventBus.getInstance().post(new TaskFinishEvent(taskId,
                t == null ? ("任务#" + taskId) : t.getTaskName(), success, creator, creatorUserId, resultMsg));
    }

    // ===== 监控页指标 =====
    public long submittedCount() { return submitted.get(); }
    public int runningCount() { return running.get(); }
}
