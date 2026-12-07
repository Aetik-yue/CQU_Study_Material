package com.cqu.gradecloud.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.cqu.gradecloud.biz.TaskStatus;
import com.cqu.gradecloud.biz.entity.BizTask;
import com.cqu.gradecloud.biz.mapper.BizTaskMapper;
import com.cqu.gradecloud.event.TaskCompletedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 写侧任务状态机 bean 名称常量（组件扫描消歧的单一事实源）。
 *
 * <p>独立为顶层常量类而非 TaskService 体内常量：Java 类级注解
 * {@code @Service(...)} 的值<strong>无法引用同类体内声明的常量</strong>
 * （前向引用，编译报"找不到符号 BEAN_NAME"）——bean 名收口在本类，由
 * {@link TaskService} 的 {@code @Service} 与其常量 {@code BEAN_NAME} 共同引用，
 * 杜绝 "taskStateService" 字面量在注解/常量/Javadoc 三处漂移。</p>
 */
final class TaskStateServiceBean {

    /** 写侧任务状态机 bean 名（与 rbac.service.TaskService 简单类名消歧） */
    static final String BEAN_NAME = "taskStateService";

    private TaskStateServiceBean() {
    }
}

/**
 * 异步任务<strong>写侧</strong>状态机（M6，biz_task 状态流转唯一写入口）。
 *
 * <p><strong>读写边界定界（评审整改 B3，与 rbac/service/TaskService 类 Javadoc
 * 同口径）</strong>：biz_task 的<strong>查询</strong> API 留在
 * {@code rbac/service/TaskService}（GET /api/tasks，权限码 rbac:task，只读）；
 * M6 的<strong>写侧状态机</strong>（Excel 导入任务 QUEUED→RUNNING→
 * SUCCESS/FAILED/CANCELLED 的流转写库）收口在本类，两侧共用
 * {@link TaskStatus} 枚举作为 biz_task.status 字面量的唯一事实源，
 * 不得各自发明状态字符串。</p>
 *
 * <p><strong>同名双 Service 的 bean 名消歧（组件扫描坑）</strong>：本类与
 * {@code rbac.service.TaskService} 简单类名相同，组件扫描默认按去首字母
 * 小写的简单类名生成 bean 名会撞车
 * （{@code ConflictingBeanDefinitionException}，启动即失败）——故本类显式
 * 声明 bean 名 {@value #BEAN_NAME}（{@code @Service(TaskStateServiceBean.BEAN_NAME)}）。
 * 注入侧一律<strong>按类型</strong>（构造注入 + 全限定类名），不依赖 bean 名。</p>
 *
 * <p><strong>状态机</strong>（全部条件更新 CAS，终态不可逆）：</p>
 * <pre>
 *   create()  -> QUEUED
 *   start()   -> QUEUED  --CAS--> RUNNING        （false = 已被取消/终态，runner 直接收工）
 *   progress()-> RUNNING 行刷新进度               （status=RUNNING guard，终态行不被触碰）
 *   succeed() -> RUNNING --CAS--> SUCCESS        （0 行 = 并发取消抢先，放弃终态）
 *   fail()    -> QUEUED|RUNNING --CAS--> FAILED  （整文件级异常）
 *   cancel()  -> QUEUED|RUNNING --CAS--> CANCELLED（false = 已终态，调用方转 400）
 *   finishCancelled() -> CANCELLED 行补写计数/摘要（不翻状态，通知由 cancel() 已发）
 * </pre>
 *
 * <p><strong>事务与进度刷新频率口径</strong>：</p>
 * <ul>
 *   <li>本类每个方法独立短事务（{@code @Transactional}，默认传播 REQUIRED）——
 *       调用方（提交线程/异步 runner）均不在事务中，故每次调用即一次提交。
 *       <strong>progress 每 10 行（或收尾）才调用一次</strong>：逐行 flush 会把
 *       行处理退化成"每行两次 UPDATE + 两次事务提交"，大批量导入时事务开销
 *       主导；10 行一批在轮询可见性（前端 1.5s 一轮）与性能间取平衡
 *       （契约：至少每 10 行或每行 flush 一次，取性能合理者）。</li>
 *   <li>isCancelled 为只读短事务，逐行调用——取消必须在一行处理开始前被观察到
 *       （协作式取消语义：发现即停，不再多写一行）。</li>
 *   <li>整批<strong>不包大事务</strong>：单行异常只回滚该行自己的事务
 *       （失败隔离），已成功行不因尾部异常丢失；进度也才能对轮询端实时可见
 *       （大事务下 progress 更新要等最终提交才可见，进度条全程 0）。</li>
 * </ul>
 *
 * <p><strong>完成通知事件</strong>：succeed/fail/cancel 在<strong>各自事务内</strong>
 * 发布 {@link TaskCompletedEvent}（CAS 命中才发）——监听器挂
 * {@code @TransactionalEventListener(AFTER_COMMIT)}，只有状态流转真的提交后
 * 才写 sys_notification（回滚则丢弃，不会"任务没完成却通知完成"）；
 * 事件发布 try-catch 兜底只 log.error（通知失败暴露但不打穿状态流转，
 * 与 ScorePublishedListener 同语义，区别于审计的 warn 吞异常）。</p>
 *
 * @author 20240395严浩睿
 */
@Service(TaskStateServiceBean.BEAN_NAME)
public class TaskService {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    /** 任务类型：成绩导入（M6 唯一任务类型，契约钉死） */
    public static final String TASK_TYPE_SCORE_IMPORT = "SCORE_IMPORT";

    /**
     * 本 bean 的显式名称（组件扫描消歧）。
     *
     * <p>{@code rbac.service.TaskService}（读侧）与本类（写侧）简单类名相同，
     * 默认 bean 名（去首字母小写的简单类名）必然冲突——启动即
     * {@code ConflictingBeanDefinitionException}。显式命名后两 bean 共存，
     * 注入侧按类型解析（见类 Javadoc"同名双 Service 的 bean 名消歧"）。</p>
     */
    public static final String BEAN_NAME = TaskStateServiceBean.BEAN_NAME;

    /** taskNo 随机段字符集（Base36 大写，去掉易混字符后仍 30+ 个，碰撞可忽略） */
    private static final char[] TASK_NO_ALPHABET =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();

    /** taskNo 随机段长度 */
    private static final int TASK_NO_RANDOM_LEN = 4;

    /** taskNo 撞唯一键时的最大重试次数 */
    private static final int TASK_NO_MAX_ATTEMPTS = 5;

    /** taskNo 时间戳格式（秒级 + 4 位随机，同秒并发靠随机段区分） */
    private static final DateTimeFormatter TASK_NO_TIME =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** 随机源（taskNo 随机段） */
    private static final SecureRandom RANDOM = new SecureRandom();

    /** 任务 Mapper（biz_task） */
    private final BizTaskMapper bizTaskMapper;

    /** Spring 事件发布器（TaskCompletedEvent，事务内发布） */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 构造注入。
     *
     * @param bizTaskMapper  任务 Mapper
     * @param eventPublisher Spring 事件发布器
     */
    public TaskService(BizTaskMapper bizTaskMapper, ApplicationEventPublisher eventPublisher) {
        this.bizTaskMapper = bizTaskMapper;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 创建任务行（QUEUED 初始态）。
     *
     * <p>taskNo = {@code T + yyyyMMddHHmmss + 4 位 Base36 随机}（唯一键 uk）；
     * 撞唯一键（同秒同随机段的极端并发）重试生成，最多
     * {@value #TASK_NO_MAX_ATTEMPTS} 次。progress/success/failed 置 0，
     * finished_at 留空（终态才写）。</p>
     *
     * @param taskType   任务类型（如 {@value #TASK_TYPE_SCORE_IMPORT}）
     * @param operatorId 发起人登录账号 id（sys_user.id）
     * @param totalRows  总行数（提交端 quickCount 值；0 = 空文件，异步端落 FAILED）
     * @return 已持久化的任务行（含 id 与 taskNo）
     */
    @Transactional
    public BizTask create(String taskType, Long operatorId, int totalRows) {
        DuplicateKeyException last = null;
        for (int attempt = 1; attempt <= TASK_NO_MAX_ATTEMPTS; attempt++) {
            BizTask task = new BizTask();
            task.setTaskNo(generateTaskNo());
            task.setTaskType(taskType);
            task.setStatus(TaskStatus.QUEUED.name());
            task.setProgress(0);
            task.setTotal(totalRows);
            task.setSuccessCount(0);
            task.setFailedCount(0);
            task.setOperatorId(operatorId);
            try {
                bizTaskMapper.insert(task);
                return task;
            } catch (DuplicateKeyException e) {
                last = e; // taskNo 撞车：换随机段重试
            }
        }
        throw last == null
                ? new IllegalStateException("taskNo 生成重试次数耗尽")
                : last;
    }

    /**
     * QUEUED → RUNNING（携带权威总行数）。
     *
     * <p>CAS {@code WHERE id=? AND status='QUEUED'}：返回 false 说明任务在
     * 排队窗口已被取消（CANCELLED）或不存在——runner 收到 false 应直接收工
     * （取消方已写终态与通知，runner 不得再翻状态）。</p>
     *
     * @param taskId    任务 id
     * @param totalRows 权威总行数（异步端解析值，与提交端 quickCount 同源）
     * @return true = 已进入 RUNNING；false = 已取消/终态/不存在
     */
    @Transactional
    public boolean start(Long taskId, int totalRows) {
        LambdaUpdateWrapper<BizTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(BizTask::getId, taskId)
                .eq(BizTask::getStatus, TaskStatus.QUEUED.name())
                .set(BizTask::getStatus, TaskStatus.RUNNING.name())
                .set(BizTask::getTotal, totalRows);
        return bizTaskMapper.update(null, wrapper) > 0;
    }

    /**
     * 刷新进度（已处理行数 → 百分数，整数除法截断）。
     *
     * <p>{@code progress = processed * 100 / total}（total &le; 0 时记 0 防除零）；
     * {@code status='RUNNING'} guard——已取消/终态行不被进度刷新触碰
     * （协作式取消后进度冻结在取消点，语义更诚实）。</p>
     *
     * @param taskId    任务 id
     * @param processed 已处理行数
     * @param total     总行数
     */
    @Transactional
    public void progress(Long taskId, int processed, int total) {
        int percent = total <= 0 ? 0 : processed * 100 / total;
        LambdaUpdateWrapper<BizTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(BizTask::getId, taskId)
                .eq(BizTask::getStatus, TaskStatus.RUNNING.name())
                .set(BizTask::getProgress, percent);
        bizTaskMapper.update(null, wrapper);
    }

    /**
     * RUNNING → SUCCESS（成功终态），写计数/摘要/完成时间并发布完成事件。
     *
     * <p>CAS {@code WHERE id=? AND status='RUNNING'}：0 行 = 并发取消已抢先
     * 置 CANCELLED——放弃终态、<strong>不发事件</strong>（取消方已通知），
     * 仅 info 留痕（良性竞态，非错误）。</p>
     *
     * @param taskId       任务 id
     * @param successCount 成功行数
     * @param failedCount  失败行数
     * @param summary      结果摘要（调用方已截断到 500 字符内）
     */
    @Transactional
    public void succeed(Long taskId, int successCount, int failedCount, String summary) {
        LambdaUpdateWrapper<BizTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(BizTask::getId, taskId)
                .eq(BizTask::getStatus, TaskStatus.RUNNING.name())
                .set(BizTask::getStatus, TaskStatus.SUCCESS.name())
                .set(BizTask::getSuccessCount, successCount)
                .set(BizTask::getFailedCount, failedCount)
                .set(BizTask::getResultSummary, summary)
                .set(BizTask::getFinishedAt, LocalDateTime.now());
        if (bizTaskMapper.update(null, wrapper) == 0) {
            log.info("[task] succeed CAS affected 0 rows (cancelled concurrently?): taskId={}", taskId);
            return;
        }
        publishCompletion(taskId);
    }

    /**
     * QUEUED|RUNNING → FAILED（失败终态，整文件级异常路径）。
     *
     * <p>CAS 同时接受 QUEUED 与 RUNNING 两个前驱（解析可能发生在 start 之前
     * 的极端时序）；0 行 = 已终态/已取消，放弃并 info 留痕、不发事件。</p>
     *
     * @param taskId  任务 id
     * @param summary 失败原因摘要（调用方已截断到 500 字符内）
     */
    @Transactional
    public void fail(Long taskId, String summary) {
        LambdaUpdateWrapper<BizTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(BizTask::getId, taskId)
                .in(BizTask::getStatus, TaskStatus.QUEUED.name(), TaskStatus.RUNNING.name())
                .set(BizTask::getStatus, TaskStatus.FAILED.name())
                .set(BizTask::getResultSummary, summary)
                .set(BizTask::getFinishedAt, LocalDateTime.now());
        if (bizTaskMapper.update(null, wrapper) == 0) {
            log.info("[task] fail CAS affected 0 rows (already terminal): taskId={}", taskId);
            return;
        }
        publishCompletion(taskId);
    }

    /**
     * 取消任务：QUEUED|RUNNING → CANCELLED（M6 协作式取消的写侧入口）。
     *
     * <p>CAS {@code WHERE task_no=? AND status IN (QUEUED, RUNNING)}：
     * 已终态（SUCCESS/FAILED/CANCELLED）影响 0 行 → 返回 false，调用方
     * （TaskController.cancel）转 400"任务已终态，无法取消"（状态机边界）。
     * 命中即写 finished_at 与摘要"已取消"（排队态被取消时 runner 可能尚未
     * 拾起，摘要先占位；runner 观察到取消后会经 {@link #finishCancelled}
     * 补写更丰富的统计摘要，不翻状态）。</p>
     *
     * @param taskNo 任务编号
     * @return true = 取消成功；false = 任务不存在或已终态
     */
    @Transactional
    public boolean cancel(String taskNo) {
        LambdaUpdateWrapper<BizTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(BizTask::getTaskNo, taskNo)
                .in(BizTask::getStatus, TaskStatus.QUEUED.name(), TaskStatus.RUNNING.name())
                .set(BizTask::getStatus, TaskStatus.CANCELLED.name())
                .set(BizTask::getResultSummary, "已取消")
                .set(BizTask::getFinishedAt, LocalDateTime.now());
        if (bizTaskMapper.update(null, wrapper) == 0) {
            return false;
        }
        BizTask task = findByNo(taskNo);
        if (task != null) {
            publishCompletionEvent(task, "已取消");
        }
        return true;
    }

    /**
     * 取消后的计数/摘要补写（runner 观察到 CANCELLED 停止后调用）。
     *
     * <p>只补 success/failed/summary，<strong>不翻状态、不写 finished_at</strong>
     * （取消时刻由 {@link #cancel} 记录）；{@code status='CANCELLED'} guard
     * 保证不会误改其他状态行。0 行 = 行已被删/状态异常，忽略（取消语义已达成）。
     * <strong>不发布事件</strong>——取消通知已由 {@link #cancel} 发出。</p>
     *
     * @param taskId       任务 id
     * @param successCount 取消前已成功行数
     * @param failedCount  取消前已失败行数
     * @param summary      取消摘要（含"已取消"前缀与跳过行数）
     */
    @Transactional
    public void finishCancelled(Long taskId, int successCount, int failedCount, String summary) {
        LambdaUpdateWrapper<BizTask> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(BizTask::getId, taskId)
                .eq(BizTask::getStatus, TaskStatus.CANCELLED.name())
                .set(BizTask::getSuccessCount, successCount)
                .set(BizTask::getFailedCount, failedCount)
                .set(BizTask::getResultSummary, summary);
        bizTaskMapper.update(null, wrapper);
    }

    /**
     * 协作式取消探针：任务当前是否已被取消（runner 每行处理前调用）。
     *
     * <p>只读短事务；行不存在时返回 false（不视为取消，由后续 CAS 自然失败）。
     * 逐行一次的 SELECT 是取消语义的代价——发现即停，值得。</p>
     *
     * @param taskId 任务 id
     * @return true = 状态为 CANCELLED
     */
    @Transactional(readOnly = true)
    public boolean isCancelled(Long taskId) {
        BizTask task = bizTaskMapper.selectById(taskId);
        return task != null
                && TaskStatus.CANCELLED.name().equals(task.getStatus());
    }

    /**
     * 按任务编号查任务行（取消发布事件时取 operatorId/taskType 用）。
     *
     * @param taskNo 任务编号
     * @return 任务行；不存在返回 null
     */
    private BizTask findByNo(String taskNo) {
        return bizTaskMapper.selectOne(
                new LambdaQueryWrapper<BizTask>().eq(BizTask::getTaskNo, taskNo));
    }

    /**
     * 发布任务完成事件（succeed/fail 的 CAS 命中路径，事务内发布）。
     *
     * <p>回读任务行取 operatorId/taskType/taskNo 组装载荷；发布动作 try-catch
     * 兜底只 log.error——通知失败必须暴露（区别于审计 warn），但不打穿状态
     * 流转（状态已由本事务保证落库）。</p>
     *
     * @param taskId 任务 id
     */
    private void publishCompletion(Long taskId) {
        BizTask task = bizTaskMapper.selectById(taskId);
        if (task == null) {
            return;
        }
        publishCompletionEvent(task, task.getResultSummary());
    }

    /**
     * 组装并发布 {@link TaskCompletedEvent}（try-catch 兜底）。
     *
     * @param task    任务行（终态）
     * @param summary 摘要（取消路径传占位摘要，避免回读竞态）
     */
    private void publishCompletionEvent(BizTask task, String summary) {
        try {
            eventPublisher.publishEvent(new TaskCompletedEvent(
                    task.getTaskNo(),
                    task.getTaskType(),
                    task.getStatus(),
                    task.getOperatorId(),
                    summary));
        } catch (Exception e) {
            log.error("[task] publish TaskCompletedEvent failed: taskNo={}", task.getTaskNo(), e);
        }
    }

    /**
     * 生成 taskNo：{@code T + yyyyMMddHHmmss + 4 位 Base36 随机大写}。
     *
     * @return 任务编号（唯一性由唯一键 + 重试保证）
     */
    private String generateTaskNo() {
        StringBuilder random = new StringBuilder(TASK_NO_RANDOM_LEN);
        for (int i = 0; i < TASK_NO_RANDOM_LEN; i++) {
            random.append(TASK_NO_ALPHABET[RANDOM.nextInt(TASK_NO_ALPHABET.length)]);
        }
        return "T" + LocalDateTime.now().format(TASK_NO_TIME) + random;
    }
}
