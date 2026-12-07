package com.cqu.gradecloud.event;

import com.cqu.gradecloud.biz.TaskStatus;
import com.cqu.gradecloud.outbox.OutboxRelayService;
import com.cqu.gradecloud.task.ScoreImportAsyncRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 异步导入任务完成事件监听器（经 Outbox 本地事务消息表跨服务通知发起人）。
 *
 * @author 20240395严浩睿
 */
@Component
public class TaskCompletedListener {

    private static final Logger log = LoggerFactory.getLogger(TaskCompletedListener.class);
    private static final String TYPE_TASK = "TASK";

    private final OutboxRelayService outboxRelayService;

    public TaskCompletedListener(OutboxRelayService outboxRelayService) {
        this.outboxRelayService = outboxRelayService;
    }

    /**
     * 任务终态事务提交后，写入 Outbox 通知并立即尝试投递至认证通知服务。
     *
     * @param event 任务完成事件快照
     */
    @Async("notifyExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
    public void onTaskCompleted(TaskCompletedEvent event) {
        try {
            if (event.getOperatorId() == null) {
                log.warn("[task] skip completion notification without operatorId: taskNo={}",
                        event.getTaskNo());
                return;
            }
            String title = titleOf(event.getStatus());
            String content = truncate(event.getSummary(), ScoreImportAsyncRunner.SUMMARY_MAX_LEN);
            outboxRelayService.enqueueNotification(event.getOperatorId(), title, content, TYPE_TASK);
            outboxRelayService.flushPendingNow();
            log.info("[task] completion notification enqueued & flushed: taskNo={} status={} operatorId={}",
                    event.getTaskNo(), event.getStatus(), event.getOperatorId());
        } catch (Exception e) {
            log.error("[task] failed to enqueue completion notification: taskNo={}",
                    event.getTaskNo(), e);
        }
    }

    private String titleOf(String status) {
        if (TaskStatus.SUCCESS.name().equals(status)) {
            return "导入完成";
        }
        if (TaskStatus.FAILED.name().equals(status)) {
            return "导入失败";
        }
        if (TaskStatus.CANCELLED.name().equals(status)) {
            return "导入已取消";
        }
        return "任务完成";
    }

    private String truncate(String text, int limit) {
        if (text == null) {
            return "";
        }
        return text.length() <= limit ? text : text.substring(0, limit);
    }
}
