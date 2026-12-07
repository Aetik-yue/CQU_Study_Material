package com.cqu.gradecloud.event;

import com.cqu.gradecloud.outbox.OutboxRelayService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 成绩发布事件通知触发器（运行于 {@code gradecloud-score}）。
 *
 * <p>成绩发布事务内已将各学生的站内通知原子写入 {@code biz_outbox_event}，
 * 事务提交后由本监听器在 {@code notifyExecutor} 线程池立即触发 {@link OutboxRelayService#flushPendingNow()}，
 * 实现低延迟 SSE 实时推送；若 {@code gradecloud-auth} 短暂不可用，定时补偿器仍会按指数退避重试。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class ScorePublishedListener {

    private static final Logger log = LoggerFactory.getLogger(ScorePublishedListener.class);

    private final OutboxRelayService outboxRelayService;

    public ScorePublishedListener(OutboxRelayService outboxRelayService) {
        this.outboxRelayService = outboxRelayService;
    }

    /**
     * 成绩发布事务提交后立即调度 Outbox 投递。
     *
     * @param event 成绩发布事件快照
     */
    @Async("notifyExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
    public void onScorePublished(ScorePublishedEvent event) {
        try {
            log.info("[notify] flushing outbox after score publish: classId={} students={}",
                    event.getClassId(), event.getStudentIds().size());
            outboxRelayService.flushPendingNow();
        } catch (Exception e) {
            log.error("[notify] failed to flush outbox on score publish: classId={}",
                    event.getClassId(), e);
        }
    }
}
