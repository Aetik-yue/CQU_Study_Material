#include "prt_task_external.h"
#include "prt_typedef.h"
#include "os_attr_armv8_external.h"
#include "prt_asm_cpu_external.h"
#include "os_cpu_armv8_external.h"
#include "prt_amp_task_internal.h"
#include "prt_tick.h"
#include "prt_sem.h"

OS_SEC_BSS struct TagOsRunQue g_runQueue;  // 核的局部运行队列
OS_SEC_DATA struct TagListObject g_tskDelayList = LIST_OBJECT_INIT(g_tskDelayList);
OS_SEC_DATA struct TagListObject g_tskRecyleList = LIST_OBJECT_INIT(g_tskRecyleList);

#define GET_TCB_TIMER(ptr) LIST_COMPONENT(ptr, struct TagTskCb, timerList)
extern void OsTskRecycle(void);

/*
* 描述：将任务添加到就绪队列, 调用者确保不会换核，并锁上rq
*/
OS_SEC_L0_TEXT void OsTskReadyAdd(struct TagTskCb *task)
{
    struct TagOsRunQue *rq = &g_runQueue;
    TSK_STATUS_SET(task, OS_TSK_READY);

    OS_TSK_EN_QUE(rq, task, 0);
    OsTskHighestSet();

    return;
}

/*
* 描述：将任务从就绪队列中移除，关中断外部保证
*/
OS_SEC_L0_TEXT void OsTskReadyDel(struct TagTskCb *taskCb)
{
    struct TagOsRunQue *runQue = &g_runQueue;
    TSK_STATUS_CLEAR(taskCb, OS_TSK_READY);

    OS_TSK_DE_QUE(runQue, taskCb, 0);
    OsTskHighestSet();

    return;
}

extern U32 PRT_Printf(const char *format, ...);
// src/core/kernel/task/prt_task_del.c
/*
* 描述：任务结束退出
*/
OS_SEC_L4_TEXT void OsTaskExit(struct TagTskCb *tsk)
{
    uintptr_t intSave = OsIntLock();

    OsTskReadyDel(tsk);

#ifdef LAB10_ENHANCED
    /* 创新 C3: 延迟回收机制 —— 不在自身栈上释放自己栈，挂入 g_tskRecyleList 待切走后由 Idle/Create 安全回收 */
    tsk->taskStatus = OS_TSK_UNUSED;
    tsk->taskSem = NULL;
    ListTailAdd(&tsk->pendList, &g_tskRecyleList);
#else
    PRT_Printf("exit\n");
#endif
    OsTskSchedule();

    OsIntRestore(intSave);
}

#ifdef LAB10_ENHANCED
/*
* 描述：创新 C2 - 按到期 Tick 升序将任务插入延时队列（调用者保证关中断）
*/
OS_SEC_TEXT void OsTskTimerAdd(struct TagTskCb *taskCb, uintptr_t timeout)
{
    struct TagTskCb *cur = NULL;
    U64 expire = PRT_TickGetCount() + (U64)timeout;
    taskCb->expirationTick = expire;

    LIST_FOR_EACH(cur, &g_tskDelayList, struct TagTskCb, timerList) {
        if (cur->expirationTick > expire) {
            /* 在 cur 之前插入 (ListTailAdd(&node, &cur->timerList) 将 node 挂于 cur 前驱之后) */
            ListTailAdd(&taskCb->timerList, &cur->timerList);
            return;
        }
    }
    ListTailAdd(&taskCb->timerList, &g_tskDelayList);
}

/*
* 描述：创新 C2 - Tick 中断扫描有序延时队列，唤醒到期延时任务及信号量超时任务（调用者保证关中断）
*/
OS_SEC_TEXT void OsTaskScan(void)
{
    U64 curTick = PRT_TickGetCount();
    bool needSched = FALSE;

    while (!ListEmpty(&g_tskDelayList)) {
        struct TagTskCb *taskCb = GET_TCB_TIMER(OS_LIST_FIRST(&g_tskDelayList));
        if (taskCb->expirationTick > curTick) {
            break;
        }

        ListDelete(&taskCb->timerList);

        if (TSK_STATUS_TST(taskCb, OS_TSK_DELAY)) {
            TSK_STATUS_CLEAR(taskCb, OS_TSK_DELAY);
        }

        if (TSK_STATUS_TST(taskCb, OS_TSK_TIMEOUT)) {
            TSK_STATUS_CLEAR(taskCb, OS_TSK_TIMEOUT);
            if (TSK_STATUS_TST(taskCb, OS_TSK_PEND)) {
                ListDelete(&taskCb->pendList);
                TSK_STATUS_CLEAR(taskCb, OS_TSK_PEND);
                taskCb->taskSem = NULL;
                taskCb->lastErr = OS_ERRNO_SEM_TIMEOUT;
            }
        }

        if ((taskCb->taskStatus & OS_TSK_BLOCK) == 0) {
            OsTskReadyAdd(taskCb);
            needSched = TRUE;
        }
    }

    if (needSched && ((UNI_FLAG & OS_FLG_BGD_ACTIVE) != 0)) {
        OsTskSchedule();
    }
}

/*
* 描述：创新 C2 - 完整实现 PRT_TaskDelay(tick)
*/
OS_SEC_L2_TEXT U32 PRT_TaskDelay(U32 tick)
{
    uintptr_t intSave;
    struct TagTskCb *runTsk;

    if (OS_INT_ACTIVE) {
        return OS_ERRNO_TSK_DELAY_IN_INT;
    }
    if (OS_TASK_LOCK_DATA != 0) {
        return OS_ERRNO_TSK_DELAY_IN_LOCK;
    }

    intSave = OsIntLock();
    runTsk = RUNNING_TASK;

    if (tick == 0) {
        /* 主动让出同优先级 CPU：移至就绪队列尾部并重调度 */
        OsTskReadyDel(runTsk);
        OsTskReadyAdd(runTsk);
    } else {
        OsTskReadyDel(runTsk);
        TSK_STATUS_SET(runTsk, OS_TSK_DELAY);
        OsTskTimerAdd(runTsk, tick);
    }

    OsTskSchedule();
    OsIntRestore(intSave);
    return OS_OK;
}
#endif

// src/core/kernel/task/prt_amp_task.c
/*
* 描述：如果快速切换后只有中断恢复，使用此接口
*/
OS_SEC_TEXT void OsTskScheduleFastPs(uintptr_t intSave)
{
    /* Find the highest task */
    OsTskHighestSet();

    /* In case that running is not highest then reschedule */
    if ((g_highestTask != RUNNING_TASK) && (g_uniTaskLock == 0)) {
        UNI_FLAG |= OS_FLG_TSK_REQ;

        /* only if there is not HWI or TICK the trap */
        if (OS_INT_INACTIVE) {
            OsTaskTrapFastPs(intSave);
        }
    }
}

extern U32 UartPrintf(const char *format, ...);
OS_SEC_TEXT void OsDisplayTasksInfo(void)
{
    struct TagTskCb *taskCb = NULL;
    U32 cnt = 0;

    UartPrintf("\nPID\t\tPriority\tStack Size\n");
    // 遍历g_runQueue队列，查找优先级最高的任务
    LIST_FOR_EACH(taskCb, &g_runQueue, struct TagTskCb, pendList) {
        cnt++;
        UartPrintf("%d\t\t%d\t\t%d\n", taskCb->taskPid, taskCb->priority, taskCb->stackSize);
    }
    UartPrintf("Total %d tasks (ready queue)\n", cnt);
}

#ifdef LAB10_ENHANCED
static const char *OsTskStateStr(U32 st)
{
    if (st & OS_TSK_RUNNING) return "RUNNING";
    if (st & OS_TSK_DELAY)   return "DELAY";
    if (st & OS_TSK_PEND)    return (st & OS_TSK_TIMEOUT) ? "PEND_TO" : "PEND";
    if (st & OS_TSK_SUSPEND) return "SUSPEND";
    if (st & OS_TSK_READY)   return "READY";
    return "OTHER";
}

OS_SEC_TEXT void OsDisplayAllTasksInfo(void)
{
    U32 cnt = 0;
    U32 idx;
    UartPrintf("\nPID\tPrio\tState\t\tStack\t\tTopOfStack\n");
    for (idx = 0; idx < OS_MAX_TCB_NUM - 1; idx++) {
        struct TagTskCb *t = &g_tskCbArray[idx];
        if (!TSK_IS_UNUSED(t)) {
            cnt++;
            UartPrintf("%u\t%u\t%-8s\t%u B\t\t0x%lx\n",
                       t->taskPid, t->priority, OsTskStateStr(t->taskStatus),
                       t->stackSize, (unsigned long)t->topOfStack);
        }
    }
    UartPrintf("Total active tasks: %u / max TCBs: %u\n", cnt, g_tskMaxNum + 1);
}
#endif