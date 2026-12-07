package com.cqu.gradecloud.event;

/**
 * 任务完成事件（Spring Event 载荷，M6）。
 *
 * <p><strong>独立事件类，禁止复用 RemoteAuditPublisher</strong>（implement.md M6 /
 * 坑 27 语义区分，与 {@link ScorePublishedEvent} 同构）：审计事件允许静默失败
 * （旁路），而任务完成通知是对发起人的业务承诺——失败必须 log.error 暴露，
 * 二者失败语义不同，事件载荷与监听器均独立。</p>
 *
 * <p>由写侧状态机 {@code task/TaskService} 的 succeed/fail/cancel 在
 * <strong>各自事务内</strong>发布（CAS 命中才发）；监听器
 * {@link TaskCompletedListener} 以
 * {@code @TransactionalEventListener(phase = AFTER_COMMIT)} +
 * {@code @Async("notifyExecutor")} 在事务<strong>提交后</strong>给发起人写
 * sys_notification（type=TASK）——状态流转回滚则事件丢弃，不会出现
 * "任务没完成却发完成通知"的不一致（与 M5.2 发布通知同时序口径）。</p>
 *
 * <p>不可变载荷（全 final + 构造注入）：监听器在异步线程消费，不回读
 * biz_task；status 快照决定通知标题（SUCCESS→导入完成 / FAILED→导入失败 /
 * CANCELLED→导入已取消）。</p>
 *
 * @author 20240395严浩睿
 */
public class TaskCompletedEvent {

    /** 任务编号（biz_task.task_no） */
    private final String taskNo;

    /** 任务类型（如 SCORE_IMPORT） */
    private final String taskType;

    /** 终态状态名（SUCCESS / FAILED / CANCELLED，来自 TaskStatus 枚举） */
    private final String status;

    /** 发起人登录账号 id（sys_user.id，通知接收者） */
    private final Long operatorId;

    /** 结果摘要（通知 content 直接取材，已由状态机截断到 500 字符内） */
    private final String summary;

    /**
     * 构造不可变事件。
     *
     * @param taskNo     任务编号
     * @param taskType   任务类型
     * @param status     终态状态名（SUCCESS/FAILED/CANCELLED）
     * @param operatorId 发起人登录账号 id
     * @param summary    结果摘要（截断后）
     */
    public TaskCompletedEvent(String taskNo, String taskType, String status,
                              Long operatorId, String summary) {
        this.taskNo = taskNo;
        this.taskType = taskType;
        this.status = status;
        this.operatorId = operatorId;
        this.summary = summary;
    }

    /**
     * 获取任务编号。
     *
     * @return 任务编号
     */
    public String getTaskNo() {
        return taskNo;
    }

    /**
     * 获取任务类型。
     *
     * @return 任务类型
     */
    public String getTaskType() {
        return taskType;
    }

    /**
     * 获取终态状态名。
     *
     * @return SUCCESS / FAILED / CANCELLED
     */
    public String getStatus() {
        return status;
    }

    /**
     * 获取发起人登录账号 id。
     *
     * @return sys_user.id
     */
    public Long getOperatorId() {
        return operatorId;
    }

    /**
     * 获取结果摘要。
     *
     * @return 摘要文本（已截断）
     */
    public String getSummary() {
        return summary;
    }
}
