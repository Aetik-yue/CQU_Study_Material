package com.cqu.gradeboot.task;

import com.cqu.gradeboot.MybatisLambdaCacheInitializer;
import com.cqu.gradeboot.biz.TaskStatus;
import com.cqu.gradeboot.biz.entity.BizTask;
import com.cqu.gradeboot.biz.mapper.BizTaskMapper;
import com.cqu.gradeboot.event.TaskCompletedEvent;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 任务状态机 CAS 单元测试（M8 收口，对应任务书 TaskStateMachineTest 条目）。
 *
 * <p>覆盖口径（implement.md M6 状态机权威表，全部条件更新 CAS）：</p>
 * <ul>
 *   <li><strong>start 非 QUEUED 返回 false</strong>：mock mapper update 返回 0
 *       模拟"排队窗口已被取消/已终态"的败者，断言返回 false；同时用
 *       ArgumentCaptor 捕获更新条件，断言 SQL 段<strong>确实携带
 *       status='QUEUED' 前驱守卫</strong>——"非 QUEUED 返回 false"的机制证据
 *       （不只验返回值，还验守卫本身存在）；</li>
 *   <li><strong>succeed 与 cancel 撞车</strong>：succeed 的 CAS 影响 0 行
 *       （并发取消抢先）时，断言<strong>不翻终态、不发布 TaskCompletedEvent</strong>
 *       （取消方已通知，双通知会是演示事故）；</li>
 *   <li><strong>cancel 终态拒绝</strong>：update 影响 0 行（已 SUCCESS/FAILED/
 *       CANCELLED）→ 返回 false（TaskController 转 400"任务已终态"），同样不发事件；</li>
 * <li><strong>isCancelled 语义</strong>：仅 CANCELLED 为 true；SUCCESS/行缺失
 *       均为 false（协作式取消探针，行不存在不视为取消）；</li>
 *   <li><strong>撞车成功路径对照</strong>：CAS 命中（update→1）时 succeed/cancel
 *       必须发布完成事件（回读任务行取 operatorId/taskType/taskNo）。</li>
 * </ul>
 *
 * <p>选型说明：TaskService（task 包，写侧状态机）的协作方只有
 * BizTaskMapper 与 ApplicationEventPublisher 两个接口，用 Mockito 纯单元测试
 * 即可精确控制"CAS 命中/落败"两条路径——真实库里极难稳定复现并发撞车窗口，
 * 而 mock update 返回值正是该竞态的最小充分模拟（CAS 的行数语义）。</p>
 *
 * @author 20240395严浩睿
 */
class TaskStateMachineTest {

    /** 任务 Mapper mock（CAS 行数由测试控制） */
    private BizTaskMapper bizTaskMapper;

    /** 事件发布器 mock（验证"败者不发事件"） */
    private ApplicationEventPublisher eventPublisher;

    /** 被测状态机（写侧，bean 名 taskStateService） */
    private com.cqu.gradeboot.task.TaskService taskService;

    /**
     * 初始化 MP lambda 缓存（纯单测无 Spring 容器，wrapper 构建前必须显式初始化，
     * 否则 "can not find lambda cache"——见 MybatisLambdaCacheInitializer 说明）。
     */
    @BeforeAll
    static void initLambdaCache() {
        MybatisLambdaCacheInitializer.init(BizTask.class);
    }

    /**
     * 每例前重建 mock 与被测实例（状态无关，全部桩在例内定义）。
     */
    @BeforeEach
    void setUp() {
        bizTaskMapper = mock(BizTaskMapper.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        taskService = new com.cqu.gradeboot.task.TaskService(bizTaskMapper, eventPublisher);
    }

    /**
     * 构造任务行（供 selectById/selectOne 回读桩）。
     *
     * @param id     任务 id
     * @param taskNo 任务编号
     * @param status 状态字面量
     * @return BizTask 实例
     */
    private BizTask task(Long id, String taskNo, String status) {
        BizTask task = new BizTask();
        task.setId(id);
        task.setTaskNo(taskNo);
        task.setTaskType(com.cqu.gradeboot.task.TaskService.TASK_TYPE_SCORE_IMPORT);
        task.setStatus(status);
        task.setOperatorId(2L);
        task.setResultSummary("摘要");
        return task;
    }

    /**
     * start：CAS 命中 QUEUED → RUNNING 返回 true；守卫条件必须真的在 SQL 里。
     */
    @Test
    @DisplayName("start 命中：QUEUED→RUNNING，CAS 守卫携带 status=QUEUED 前驱")
    void startCasHit() {
        when(bizTaskMapper.update(any(), any())).thenReturn(1);

        assertTrue(taskService.start(7L, 15), "CAS 命中必须返回 true");

        // 机制证据：更新参数必须带 status='QUEUED' 前驱守卫与 RUNNING 目标态——
        // 这正是"非 QUEUED 状态 start 返回 false"的来源（CAS 守卫真实存在）
        ArgumentCaptor<LambdaUpdateWrapper<BizTask>> captor = wrapperCaptor();
        verify(bizTaskMapper).update(isNull(), captor.capture());
        // MP 的 wrapper 把条件值收在 paramNameValuePairs（SQL 段为占位符），
        // 且 eq 类条件值是惰性注册的——必须先物化 SQL 段再读参数
        // （对 MP 内部 SQL 文本格式零耦合，只断言条件值本身）
        var params = materializedParams(captor.getValue());
        assertTrue(params.containsValue("QUEUED"),
                "start 的 CAS 条件必须守卫 QUEUED 前驱");
        assertTrue(params.containsValue("RUNNING"),
                "start 的目标状态必须是 RUNNING");
    }

    /**
     * start 非 QUEUED：update 影响 0 行（已被取消/终态/不存在）→ false，
     * runner 应收工（不得再翻状态）。
     */
    @Test
    @DisplayName("start 非 QUEUED：CAS 落败返回 false（已被取消/终态）")
    void startCasMissReturnsFalse() {
        when(bizTaskMapper.update(any(), any())).thenReturn(0);
        assertFalse(taskService.start(7L, 15), "非 QUEUED（或已终态）start 必须返回 false");
    }

    /**
     * succeed 撞车：CAS 落败（并发取消抢先置 CANCELLED）→ 不翻终态、
     * 不发布完成事件（良性竞态仅 info 留痕）。
     */
    @Test
    @DisplayName("succeed 与 cancel 撞车：CAS 败者不翻终态、不发事件")
    void succeedLosesToCancelNoTerminalNoEvent() {
        // update 影响 0 行 = 行已被并发取消置 CANCELLED
        when(bizTaskMapper.update(any(), any())).thenReturn(0);

        taskService.succeed(7L, 10, 2, "成功 10 失败 2");

        // 败者语义：放弃终态（不抛异常中断 runner）+ 绝不发布完成事件
        verify(eventPublisher, never()).publishEvent(any());
        verify(bizTaskMapper, never()).selectById(anyLong());
    }

    /**
     * succeed 命中：CAS 成功 → 回读任务行并发布 TaskCompletedEvent。
     */
    @Test
    @DisplayName("succeed 命中：CAS 成功回读任务行并发布完成事件")
    void succeedCasHitPublishesEvent() {
        when(bizTaskMapper.update(any(), any())).thenReturn(1);
        when(bizTaskMapper.selectById(7L)).thenReturn(task(7L, "T202601010000ABCD", TaskStatus.SUCCESS.name()));

        taskService.succeed(7L, 10, 2, "成功 10 失败 2");

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertInstanceOf(TaskCompletedEvent.class, eventCaptor.getValue(),
                "CAS 命中必须发布 TaskCompletedEvent");
    }

    /**
     * cancel 终态拒绝：update 影响 0 行（已 SUCCESS/FAILED/CANCELLED）→ false，
     * 调用方转 400"任务已终态，无法取消"。
     */
    @Test
    @DisplayName("cancel 终态拒绝：已终态任务 CAS 落败返回 false 且不发事件")
    void cancelOnTerminalRejected() {
        when(bizTaskMapper.update(any(), any())).thenReturn(0);

        assertFalse(taskService.cancel("T202601010000ABCD"), "终态任务取消必须返回 false");

        verify(eventPublisher, never()).publishEvent(any());
        // 败者路径不应回读任务行（无事件可发）
        verify(bizTaskMapper, never()).selectOne(any());
    }

    /**
     * cancel 命中：QUEUED|RUNNING → CANCELLED，写摘要并发布取消事件
     * （守卫必须同时接受两个非终态前驱）。
     */
    @Test
    @DisplayName("cancel 命中：QUEUED|RUNNING→CANCELLED 并发布取消事件")
    void cancelCasHitPublishesEvent() {
        when(bizTaskMapper.update(any(), any())).thenReturn(1);
        when(bizTaskMapper.selectOne(any())).thenReturn(
                task(7L, "T202601010000ABCD", TaskStatus.CANCELLED.name()));

        assertTrue(taskService.cancel("T202601010000ABCD"), "非终态任务取消必须成功");

        ArgumentCaptor<LambdaUpdateWrapper<BizTask>> captor = wrapperCaptor();
        verify(bizTaskMapper).update(isNull(), captor.capture());
        // 守卫必须同时接受 QUEUED 与 RUNNING 两个非终态前驱（in 条件），
        // 目标态为 CANCELLED——先物化 SQL 段再断言参数值集合（MP 惰性注册口径）
        var params = materializedParams(captor.getValue());
        assertTrue(params.containsValue("QUEUED"),
                "cancel 的 CAS 守卫必须接受 QUEUED 前驱");
        assertTrue(params.containsValue("RUNNING"),
                "cancel 的 CAS 守卫必须接受 RUNNING 前驱");
        assertTrue(params.containsValue("CANCELLED"),
                "cancel 的目标状态必须是 CANCELLED");

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertInstanceOf(TaskCompletedEvent.class, eventCaptor.getValue(),
                "取消成功必须发布完成事件（通知前端任务已取消）");
    }

    /**
     * isCancelled 语义：仅 CANCELLED 为 true；RUNNING/SUCCESS/行缺失均 false。
     */
    @Test
    @DisplayName("isCancelled 语义：仅 CANCELLED 为 true，行缺失不视为取消")
    void isCancelledSemantics() {
        when(bizTaskMapper.selectById(7L))
                .thenReturn(task(7L, "T1", TaskStatus.CANCELLED.name()));
        assertTrue(taskService.isCancelled(7L), "CANCELLED 必须识别为已取消");

        when(bizTaskMapper.selectById(8L))
                .thenReturn(task(8L, "T2", TaskStatus.RUNNING.name()));
        assertFalse(taskService.isCancelled(8L), "RUNNING 不是取消");

        when(bizTaskMapper.selectById(9L))
                .thenReturn(task(9L, "T3", TaskStatus.SUCCESS.name()));
        assertFalse(taskService.isCancelled(9L), "SUCCESS 不是取消");

        when(bizTaskMapper.selectById(10L)).thenReturn(null);
        assertFalse(taskService.isCancelled(10L), "行不存在不视为取消（由后续 CAS 自然失败）");
    }

    /**
     * fail 撞车：已终态行 CAS 落败 → 不发事件（与 succeed 败者同口径）。
     */
    @Test
    @DisplayName("fail 撞车：已终态 CAS 落败返回且不发事件")
    void failOnTerminalNoEvent() {
        when(bizTaskMapper.update(any(), any())).thenReturn(0);
        taskService.fail(7L, "解析失败：文件损坏");
        verify(eventPublisher, never()).publishEvent(any());
    }

    /**
     * fail 命中：QUEUED|RUNNING → FAILED 并发布事件（整文件级异常路径）。
     */
    @Test
    @DisplayName("fail 命中：CAS 成功发布 FAILED 完成事件")
    void failCasHitPublishesEvent() {
        when(bizTaskMapper.update(any(), any())).thenReturn(1);
        when(bizTaskMapper.selectById(7L))
                .thenReturn(task(7L, "T202601010000ABCD", TaskStatus.FAILED.name()));

        taskService.fail(7L, "解析失败：文件损坏");

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertInstanceOf(TaskCompletedEvent.class, eventCaptor.getValue());
    }

    /**
     * 构造 LambdaUpdateWrapper 捕获器（泛型擦除安全写法）。
     *
     * @return 捕获器
     */
    @SuppressWarnings("unchecked")
    private ArgumentCaptor<LambdaUpdateWrapper<BizTask>> wrapperCaptor() {
        return ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
    }

    /**
     * 物化 wrapper 的 SQL 段并返回其条件参数集合。
     *
     * <p>MP 的 wrapper 对 {@code eq/in} 等条件是<strong>惰性注册</strong>参数的
     * （实测：未物化 SQL 段前 {@code getParamNameValuePairs()} 只含 set 值），
     * 故断言 CAS 守卫前必须先调用 {@code getSqlSegment()/getSqlSet()} 触发注册。</p>
     *
     * @param wrapper 被测更新条件包装器
     * @return 物化后的参数名值对
     */
    private java.util.Map<String, Object> materializedParams(
            LambdaUpdateWrapper<BizTask> wrapper) {
        wrapper.getSqlSegment();
        wrapper.getSqlSet();
        return wrapper.getParamNameValuePairs();
    }
}
