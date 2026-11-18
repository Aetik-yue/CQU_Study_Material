package com.cqu.gradeboot.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradeboot.biz.entity.BizStudent;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.rbac.entity.SysNotification;
import com.cqu.gradeboot.rbac.mapper.SysNotificationMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 成绩发布事件监听器（独立于 AuditEventListener，M5.2）。
 *
 * <p>职责：消费 {@link ScorePublishedEvent}，<strong>逐生写 sys_notification</strong>
 * （type=SCORE、title="成绩发布"、content=课程名+班级名）——每位选课学生一条，
 * 学生端通知中心/红点据此展示。</p>
 *
 * <p><strong>id 换算口径</strong>：事件载荷 studentIds 是 biz_score.student_id
 * = <strong>学生档案 id</strong>（biz_student.id），而 sys_notification.user_id
 * 是<strong>登录账号 id</strong>（sys_user.id）——两套 id 不可混用（评审整改 A1
 * 同源教训）。本监听器先按档案批量查 biz_student.user_id 换算账号 id，
 * 未绑定登录账号的学生（种子 30 人中仅学生 1 绑定 s001）没有通知接收者，跳过。</p>
 *
 * <p><strong>为什么独立于审计事件</strong>（implement.md M5.2 明确要求）：
 * <strong>二者失败都 log.error 留痕且都 try-catch 不外抛，区别在时序与语义、
 * 不在日志级别</strong>（旧版"审计只 log.warn"叙事有误——log.warn 仅见于
 * {@link AuditPublisher#publish} 的发布动作兜底，落库失败一律 log.error）。
 * 审计（{@link AuditEventListener}）经 {@code @EventListener} 在业务事务内
 * 同步触发（落库再经 {@code @Async} 旁路），不绑定提交点，是<strong>可吞</strong>
 * 的旁路——审计丢一条不影响业务结论；而发布通知是对学生的<strong>不可吞</strong>
 * 业务承诺，必须 {@code @TransactionalEventListener(AFTER_COMMIT)} 挂在发布
 * 事务提交之后（回滚则丢弃，绝不"成绩没发布成、学生却收到已发布通知"）。</p>
 *
 * <p><strong>时序口径（M5.2 评审整改）</strong>：本监听用
 * {@link TransactionalEventListener#phase() = AFTER_COMMIT}——通知只在
 * <strong>发布事务提交之后</strong>才写。若发布事务回滚（commit 失败/异常），
 * 事务性事件直接丢弃，不会出现"成绩没发布成、学生却收到成绩已发布通知"的
 * 不一致。这与审计事件刻意不同：审计用 {@code @EventListener}（事务内同步
 * 旁路）且允许吞异常，因为审计允许"业务成功、审计丢一条"；通知必须
 * "提交后才承诺"，故挂在提交点。</p>
 *
 * <p><strong>线程池隔离（M5.2 评审整改）</strong>：通知走独立的
 * {@code notifyExecutor}（core1/max2/queue1000），与审计 {@code auditExecutor}
 * （core1/max2）、导入/长任务 {@code taskExecutor}（core2/queue100）三池隔离——
 * 批量发布的逐生写通知不会占满导入池队列，也不会把通知降级成审计旁路语义。</p>
 *
 * <p>附录A 坑 6：{@code @Async} 方法必须 public 且经代理调用——本监听方法由
 * ApplicationEventMulticaster 调起容器代理对象，不存在同类自调用。</p>
 *
 * <p>注意：{@code @TransactionalEventListener} 默认<strong>无事务时不投递</strong>
 * （不设 fallbackExecution）——发布端 ScoreService.publish 恒为 @Transactional，
 * 事件必在事务内发布，"无事务即无通知"正是本类想要的时序保证。</p>
 *
 * <p><strong>M7 SSE 接入（M7.2 实现）</strong>：通知落库循环之后调
 * {@link com.cqu.gradeboot.notify.SsePushService#pushToAccounts}（accountIds,
 * TITLE, content, TYPE_SCORE）——发布后在线学生 3 秒内收到实时推送
 * （implement.md M7.2 事件链：发布 → 落库 + emitter.send(Event:"notify",
 * payload:{title, content, type})，前端 EventSource onmessage 后红点 +1
 * 并按 type=SCORE 映射 ElNotification toast 语义色）。
 * 推送失败不外抛（断线用户刷新通知中心仍见已落库通知，见 push 失败语义）。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class ScorePublishedListener {

    /** 日志记录器（通知失败必须 error 暴露，与审计的 warn 语义区分） */
    private static final Logger log = LoggerFactory.getLogger(ScorePublishedListener.class);

    /** 通知标题（契约钉死："成绩发布"） */
    private static final String TITLE = "成绩发布";

    /** 通知类型：SCORE 成绩（sys_notification.type 字典） */
    private static final String TYPE_SCORE = "SCORE";

    /** 通知标题（未读 is_read=0） */
    private static final int UNREAD = 0;

    /** 通知 Mapper */
    private final SysNotificationMapper sysNotificationMapper;

    /** 学生 Mapper（档案 id -> 登录账号 id 换算） */
    private final BizStudentMapper bizStudentMapper;

    /** SSE 推送服务（M7.2：通知落库后实时推送在线学生） */
    private final com.cqu.gradeboot.notify.SsePushService ssePushService;

    /**
     * 构造注入。
     *
     * @param sysNotificationMapper 通知 Mapper
     * @param bizStudentMapper      学生 Mapper
     * @param ssePushService        SSE 推送服务（M7.2 实时推送）
     */
    public ScorePublishedListener(SysNotificationMapper sysNotificationMapper,
                                  BizStudentMapper bizStudentMapper,
                                  com.cqu.gradeboot.notify.SsePushService ssePushService) {
        this.sysNotificationMapper = sysNotificationMapper;
        this.bizStudentMapper = bizStudentMapper;
        this.ssePushService = ssePushService;
    }

    /**
     * 消费成绩发布事件：事务提交后（AFTER_COMMIT）经 notifyExecutor 线程池逐生写
     * sys_notification。
     *
     * <p>失败策略：单条/整体异常仅 log.error，<strong>不外抛</strong>——
     * 通知失败不阻断发布主流程（发布主事务已提交，成绩一致性由落库保证）；
     * 但必须 error 级留痕（区别于审计的 warn），供排障与补偿。</p>
     *
     * @param event 成绩发布事件（载荷含 studentIds 快照，无需回读 biz_score）
     */
    @Async("notifyExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
    public void onScorePublished(ScorePublishedEvent event) {
        try {
            String content = "《" + event.getCourseName() + "》教学班 " + event.getClassName()
                    + " 成绩已发布，请前往\"我的成绩\"查看名次。";
            // 一次性批量反查档案 -> 账号映射（禁止循环点查）；未绑定账号的学生跳过
            List<Long> studentIds = event.getStudentIds();
            Map<Long, BizStudent> studentById = studentIds.isEmpty() ? Map.of()
                    : bizStudentMapper.selectList(new LambdaQueryWrapper<BizStudent>()
                            .in(BizStudent::getId, studentIds)
                            .select(BizStudent::getId, BizStudent::getUserId))
                            .stream()
                            .collect(Collectors.toMap(BizStudent::getId, Function.identity(), (a, b) -> a));
            int written = 0;
            // M7.2：落库成功的账号 id 收集（推送接收者；未绑定账号学生不入列）
            List<Long> accountIds = new java.util.ArrayList<>();
            for (Long studentId : studentIds) {
                BizStudent student = studentById.get(studentId);
                // 无档案或未绑定登录账号：sys_notification.user_id 无合法接收者，跳过
                if (student == null || student.getUserId() == null) {
                    continue;
                }
                SysNotification row = new SysNotification();
                row.setUserId(student.getUserId()); // 登录账号 id（已换算，非档案 id）
                row.setTitle(TITLE);
                row.setContent(content);
                row.setType(TYPE_SCORE);
                row.setIsRead(UNREAD);
                // createdAt/updatedAt 由 MetaObjectHandler strict 填充（null 才填）
                sysNotificationMapper.insert(row);
                accountIds.add(student.getUserId());
                written++;
            }
            log.info("[score-publish] notifications written: classId={} students={} rows={}",
                    event.getClassId(), studentIds.size(), written);
            // M7.2 SSE 实时推送（落库之后）：在线学生秒级收到"成绩发布"事件推送；
            // 不在线（无注册连接）时静默跳过——通知已落库，前端刷新/进页面可见。
            // type=SCORE 与落库行同字典（前端 store 按 type 映射 toast 语义色）
            ssePushService.pushToAccounts(accountIds, TITLE, content, TYPE_SCORE);
        } catch (Exception e) {
            // 通知失败不阻断发布主流程，但必须 error 级暴露（与审计 warn 语义区分）
            log.error("[score-publish] failed to persist notifications: classId={}",
                    event.getClassId(), e);
        }
    }
}
