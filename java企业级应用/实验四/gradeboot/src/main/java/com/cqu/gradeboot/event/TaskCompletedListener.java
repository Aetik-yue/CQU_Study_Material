package com.cqu.gradeboot.event;

import com.cqu.gradeboot.biz.TaskStatus;
import com.cqu.gradeboot.rbac.entity.SysNotification;
import com.cqu.gradeboot.rbac.mapper.SysNotificationMapper;
import com.cqu.gradeboot.task.ScoreImportAsyncRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 任务完成事件监听器（独立于 AuditEventListener / ScorePublishedListener，M6）。
 *
 * <p>职责：消费 {@link TaskCompletedEvent}，给<strong>发起人</strong>写一条
 * sys_notification（type=TASK、title 按终态映射、content=结果摘要）——
 * 教师上传导入文件后关掉进度对话框，也能在通知中心看到导入结论
 * （implement.md M6：完成后写 sys_notification 给 operator）。</p>
 *
 * <p><strong>为什么独立于审计事件</strong>（与 {@link ScorePublishedListener}
 * 同构，implement.md M6 明确要求）：<strong>二者失败都 log.error 留痕且都
 * try-catch 不外抛，区别在时序与语义、不在日志级别</strong>（旧版"审计只
 * log.warn"叙事有误——log.warn 仅见于 {@link AuditPublisher#publish} 的发布
 * 动作兜底，落库失败一律 log.error）。审计（{@link AuditEventListener}）经
 * {@code @EventListener} 在业务事务内同步触发（落库再经 {@code @Async} 旁路），
 * 不绑定提交点，是<strong>可吞</strong>的旁路——审计丢一条不影响业务结论；
 * 任务通知是<strong>不可吞</strong>的业务承诺，必须
 * {@code @TransactionalEventListener(AFTER_COMMIT)} 挂在事务提交之后
 * （回滚则丢弃，绝不"任务没完成却通知完成"）。</p>
 *
 * <p><strong>时序口径</strong>：{@code @TransactionalEventListener(AFTER_COMMIT)}
 * ——通知只在状态流转事务<strong>提交后</strong>才写（回滚则丢弃）；
 * 配合事件发布点在状态机各自事务内，天然满足"提交后才承诺"。
 * 无 fallbackExecution：发布方恒在事务中（状态机方法均 @Transactional）。</p>
 *
 * <p><strong>线程池隔离</strong>：走独立 {@code notifyExecutor}
 * （core1/max2/queue1000，AsyncConfig M5.2 整改）——与审计/导入三池隔离，
 * 大批量导入跑在 taskExecutor 时通知落库不被挤占。</p>
 *
 * <p>附录A 坑 6：{@code @Async} 方法必须 public 且经代理调用——本监听方法由
 * ApplicationEventMulticaster 调起容器代理对象，不存在同类自调用。</p>
 *
 * <p><strong>标题口径</strong>（契约 title=导入完成/失败，M6 唯一任务类型
 * SCORE_IMPORT）：SUCCESS→「导入完成」、FAILED→「导入失败」、
 * CANCELLED→「导入已取消」（取消也是终态，发起人同样需要结论）；
 * 未知状态兜底「任务完成」。</p>
 *
 * <p><strong>M7 SSE 接入（M7.2 实现）</strong>：通知落库之后调
 * {@link com.cqu.gradeboot.notify.SsePushService#push}（operatorId, title,
 * content, TYPE_TASK）——implement.md M6 事件链"导入完成"→ M7.2：落库 +
 * emitter.send(Event:"notify", payload:{title, content, type})，教师上传
 * 导入文件后即可实时收到导入结论（3 秒内可达，type=TASK 映射 toast 语义色）。
 * 推送失败不外抛（断线用户刷新通知中心仍见已落库通知）。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class TaskCompletedListener {

    /** 日志记录器（通知失败必须 error 暴露，与审计的 warn 语义区分） */
    private static final Logger log = LoggerFactory.getLogger(TaskCompletedListener.class);

    /** 通知类型：TASK 任务（sys_notification.type 字典，M1.1） */
    private static final String TYPE_TASK = "TASK";

    /** 通知未读标记 */
    private static final int UNREAD = 0;

    /** 通知 Mapper */
    private final SysNotificationMapper sysNotificationMapper;

    /** SSE 推送服务（M7.2：通知落库后实时推送发起人） */
    private final com.cqu.gradeboot.notify.SsePushService ssePushService;

    /**
     * 构造注入。
     *
     * @param sysNotificationMapper 通知 Mapper
     * @param ssePushService        SSE 推送服务（M7.2 实时推送）
     */
    public TaskCompletedListener(SysNotificationMapper sysNotificationMapper,
                                 com.cqu.gradeboot.notify.SsePushService ssePushService) {
        this.sysNotificationMapper = sysNotificationMapper;
        this.ssePushService = ssePushService;
    }

    /**
     * 消费任务完成事件：事务提交后（AFTER_COMMIT）经 notifyExecutor 给发起人写
     * sys_notification。
     *
     * <p>失败策略：整体异常仅 log.error，<strong>不外抛</strong>——通知失败不
     * 阻断任何主流程（状态已提交），但必须 error 级留痕供排障与补偿。</p>
     *
     * @param event 任务完成事件（载荷含 operatorId 与摘要快照，无需回读 biz_task）
     */
    @Async("notifyExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
    public void onTaskCompleted(TaskCompletedEvent event) {
        try {
            // operatorId 为空的脏数据防御：无接收者则不写（sys_notification.user_id 非空）
            if (event.getOperatorId() == null) {
                log.warn("[task] skip completion notification without operatorId: taskNo={}",
                        event.getTaskNo());
                return;
            }
            String title = titleOf(event.getStatus());
            // content 直接取摘要（状态机侧已截断到 SUMMARY_MAX_LEN = 500 = content 列宽上限）；
            // 兜底再截一次，防未来其他发布方传入超长文本
            String content = truncate(event.getSummary(), ScoreImportAsyncRunner.SUMMARY_MAX_LEN);
            SysNotification row = new SysNotification();
            row.setUserId(event.getOperatorId()); // 发起人登录账号 id（载荷快照）
            row.setTitle(title);
            row.setContent(content);
            row.setType(TYPE_TASK);
            row.setIsRead(UNREAD);
            // createdAt/updatedAt 由 MetaObjectHandler strict 填充（null 才填）
            sysNotificationMapper.insert(row);
            log.info("[task] completion notification written: taskNo={} status={} operatorId={}",
                    event.getTaskNo(), event.getStatus(), event.getOperatorId());
            // M7.2 SSE 实时推送（落库之后）：发起人在线则秒级收到导入结论；
            // 不在线（无注册连接）时静默跳过——通知已落库，前端刷新/进页面可见。
            // type=TASK 与落库行同字典（前端 store 按 type 映射 toast 语义色）
            ssePushService.push(event.getOperatorId(), title, content, TYPE_TASK);
        } catch (Exception e) {
            // 通知失败不阻断主流程，但必须 error 级暴露（与审计 warn 语义区分）
            log.error("[task] failed to persist completion notification: taskNo={}",
                    event.getTaskNo(), e);
        }
    }

    /**
     * 终态 → 通知标题映射（M6 唯一任务类型 SCORE_IMPORT 口径）。
     *
     * @param status 终态状态名（SUCCESS/FAILED/CANCELLED）
     * @return 通知标题
     */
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

    /**
     * 文本截断到指定字符数（超出补省略号感不强，直接硬截——摘要是给通知
     * 中心的速览，完整明细在前端任务详情/失败明细表）。
     *
     * @param text  原文（null 返回空串）
     * @param limit 最大字符数
     * @return 截断后文本
     */
    private String truncate(String text, int limit) {
        if (text == null) {
            return "";
        }
        return text.length() <= limit ? text : text.substring(0, limit);
    }
}
