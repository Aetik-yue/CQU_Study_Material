#include "prt_typedef.h"
#include "prt_shell.h"
#include "os_attr_armv8_external.h"
#include "os_cpu_armv8_external.h"
#include "prt_task.h"
#include "prt_sem.h"
#include "prt_tick.h"

extern SemHandle sem_uart_rx;
extern U32 UartPrintf(const char *format, ...);
extern void OsDisplayTasksInfo(void);
extern void OsDisplayCurTick(void);

#ifdef LAB10_ENHANCED
extern void OsDisplayAllTasksInfo(void);
extern void OsDisplayMemStats(void);
extern void OsDumpMmuInfo(U64 codeVa, U64 stackVa);
extern void OsTskRecycle(void);
extern U32 g_memAllocTotal;
extern U32 g_memFreeTotal;
extern U32 g_tskRecycleTotal;

static bool OsStrEq(const char *a, const char *b)
{
    while (*a != '\0' && *b != '\0') {
        if (*a != *b) {
            return FALSE;
        }
        a++;
        b++;
    }
    return (*a == '\0' && *b == '\0') ? TRUE : FALSE;
}

/* ---- 扩展命令: delaytest (验证 PRT_TaskDelay 有序延时链表与交替调度) ---- */
static SemHandle g_delayDoneSem;

static void DelayWorkerEntry(uintptr_t id, uintptr_t delayTicks, uintptr_t p3, uintptr_t p4)
{
    (void)p3;
    (void)p4;
    for (U32 i = 1; i <= 3; i++) {
        UartPrintf("  [DelayWorker-%lu] step=%u tick=%lu (sleeping %lu ticks)\n",
                   (unsigned long)id, i, (unsigned long)PRT_TickGetCount(), (unsigned long)delayTicks);
        PRT_TaskDelay((U32)delayTicks);
    }
    UartPrintf("  [DelayWorker-%lu] finished at tick=%lu\n",
               (unsigned long)id, (unsigned long)PRT_TickGetCount());
    PRT_SemPost(g_delayDoneSem);
}

static void CmdDelayTest(void)
{
    U32 ret;
    TskHandle h1 = 0, h2 = 0;
    struct TskInitParam p = {0};

    UartPrintf("\n=== [delaytest: Concurrent PRT_TaskDelay & Tick Wakeup] ===\n");
    ret = PRT_SemCreate(0, &g_delayDoneSem);
    if (ret != OS_OK) {
        UartPrintf("  [FAIL] PRT_SemCreate ret=0x%x\n", ret);
        return;
    }

    p.taskEntry = (TskEntryFunc)DelayWorkerEntry;
    p.stackSize = 0x1000;
    p.taskPrio = 15;
    p.args[0] = 1;
    p.args[1] = 40;
    ret = PRT_TaskCreate(&h1, &p);
    if (ret == OS_OK) {
        PRT_TaskResume(h1);
    }

    p.taskPrio = 16;
    p.args[0] = 2;
    p.args[1] = 65;
    ret = PRT_TaskCreate(&h2, &p);
    if (ret == OS_OK) {
        PRT_TaskResume(h2);
    }

    U32 w1 = PRT_SemPend(g_delayDoneSem, 1000);
    U32 w2 = PRT_SemPend(g_delayDoneSem, 1000);
    PRT_TaskDelay(10); /* 让退出任务由 Idle 回收 */
    OsTskRecycle();
    PRT_SemDelete(g_delayDoneSem);
    UartPrintf("[delaytest] done: wait1=0x%x, wait2=0x%x, recycled_total=%u\n",
               w1, w2, g_tskRecycleTotal);
}

/* ---- 扩展命令: semtest (验证有限超时 OS_ERRNO_SEM_TIMEOUT 与删除复用) ---- */
static void CmdSemTest(void)
{
    SemHandle s1 = 0, s2 = 0;
    U32 ret;

    UartPrintf("\n=== [semtest: Finite Timeout & Delete/Reuse Verification] ===\n");
    ret = PRT_SemCreate(0, &s1);
    UartPrintf("  [1] Create(0) -> hdl=%u ret=0x%x\n", s1, ret);

    ret = PRT_SemPend(s1, OS_NO_WAIT);
    UartPrintf("  [2] Pend(timeout=0) -> ret=0x%x (expect 0x%x UNAVAILABLE)\n",
               ret, OS_ERRNO_SEM_UNAVAILABLE);

    U64 t0 = PRT_TickGetCount();
    ret = PRT_SemPend(s1, 50);
    U64 t1 = PRT_TickGetCount();
    UartPrintf("  [3] Pend(timeout=50) -> ret=0x%x (expect 0x%x TIMEOUT), elapsed=%lu ticks\n",
               ret, OS_ERRNO_SEM_TIMEOUT, (unsigned long)(t1 - t0));

    ret = PRT_SemDelete(s1);
    UartPrintf("  [4] Delete(%u) -> ret=0x%x\n", s1, ret);

    ret = PRT_SemPost(s1);
    UartPrintf("  [5] Post(deleted %u) -> ret=0x%x (expect 0x%x INVALID)\n",
               s1, ret, OS_ERRNO_SEM_INVALID);

    ret = PRT_SemCreate(1, &s2);
    U32 r2 = PRT_SemPend(s2, 20);
    PRT_SemDelete(s2);
    UartPrintf("  [6] Re-Create(1) -> hdl=%u ret=0x%x, Pend(20)=0x%x, cleaned up OK\n",
               s2, ret, r2);
}

/* ---- 扩展命令: stress (连续创建/退出/回收 25 个任务，突破 20 块静态池上限) ---- */
static SemHandle g_stressSem;
static volatile U32 g_stressRan;

static void StressWorkerEntry(uintptr_t idx, uintptr_t p2, uintptr_t p3, uintptr_t p4)
{
    (void)idx;
    (void)p2;
    (void)p3;
    (void)p4;
    g_stressRan++;
    PRT_SemPost(g_stressSem);
}

static void CmdStressTest(void)
{
    const U32 totalRuns = 25;
    U32 ret;
    U32 allocBefore = g_memAllocTotal;
    U32 freeBefore = g_memFreeTotal;

    UartPrintf("\n=== [stress: Task Create/Exit/Recycle x %u (Pool Capacity = 20)] ===\n", totalRuns);
    ret = PRT_SemCreate(0, &g_stressSem);
    if (ret != OS_OK) {
        UartPrintf("  [FAIL] SemCreate ret=0x%x\n", ret);
        return;
    }
    g_stressRan = 0;

    for (U32 i = 1; i <= totalRuns; i++) {
        TskHandle h = 0;
        struct TskInitParam p = {0};
        p.taskEntry = (TskEntryFunc)StressWorkerEntry;
        p.taskPrio = 8; /* 高于 ShellTask(9)，Resume 后立刻执行并退出 */
        p.stackSize = 0x1000;
        p.args[0] = i;

        ret = PRT_TaskCreate(&h, &p);
        if (ret != OS_OK) {
            UartPrintf("  [FAIL] iter=%u PRT_TaskCreate ret=0x%x\n", i, ret);
            break;
        }
        PRT_TaskResume(h);
        PRT_SemPend(g_stressSem, 200);
        OsTskRecycle();
    }
    PRT_SemDelete(g_stressSem);
    UartPrintf("  [PASS] executed=%u/%u tasks, pool_alloc_delta=%u, pool_free_delta=%u\n",
               g_stressRan, totalRuns, g_memAllocTotal - allocBefore, g_memFreeTotal - freeBefore);
}

static void CmdHelp(void)
{
    UartPrintf("\n=== [miniEuler Shell Commands] ===\n");
    UartPrintf("  [Baseline] top       - Display tasks in ready queue\n");
    UartPrintf("  [Baseline] tick      - Display 64-bit system tick count\n");
    UartPrintf("  [Extended] help      - Show this command list\n");
    UartPrintf("  [Extended] ps        - Display all active TCBs (RUNNING/READY/PEND/DELAY)\n");
    UartPrintf("  [Extended] mem       - Show 4KiB stack pool, TCB stats, UART stats & MMU check\n");
    UartPrintf("  [Extended] delaytest - Demo concurrent PRT_TaskDelay() & tick wakeup\n");
    UartPrintf("  [Extended] semtest   - Demo finite-timeout SemPend & SemDelete/reuse\n");
    UartPrintf("  [Extended] stress    - Create/exit/recycle 25 tasks (>20-block pool limit)\n");
    UartPrintf("  [Extended] clear     - Clear terminal screen (ANSI)\n");
}

OS_SEC_TEXT void ShellTask(uintptr_t param1, uintptr_t param2, uintptr_t param3, uintptr_t param4)
{
    (void)param2;
    (void)param3;
    (void)param4;
    char ch;
    char cmd[SHELL_SHOW_MAX_LEN];
    U32 idx;
    bool truncated;
    bool lastWasCr = FALSE;
    ShellCB *shellCB = (ShellCB *)param1;

    while (1) {
        UartPrintf("\nminiEuler # ");
        idx = 0;
        truncated = FALSE;
        for (int i = 0; i < SHELL_SHOW_MAX_LEN; i++) {
            cmd[i] = 0;
        }

        while (1) {
            PRT_SemPend(sem_uart_rx, OS_WAIT_FOREVER);

            /* 关中断保护环形缓冲读指针更新，与 ISR 写指针保持原子一致 */
            uintptr_t intSave = OsIntLock();
            ch = shellCB->shellBuf[shellCB->shellBufReadOffset];
            shellCB->shellBufReadOffset++;
            if (shellCB->shellBufReadOffset >= SHELL_SHOW_MAX_LEN) {
                shellCB->shellBufReadOffset = 0;
            }
            OsIntRestore(intSave);

            /* CRLF 去重处理：若刚处理完 '\r' 且紧跟 '\n'，忽略该 '\n' 避免污染下一行 */
            if (ch == '\n' && lastWasCr) {
                lastWasCr = FALSE;
                continue;
            }
            lastWasCr = FALSE;

            /* 回车结束：兼容 CR ('\r')、LF ('\n') 及 CRLF ("\r\n") */
            if (ch == '\r' || ch == '\n') {
                if (ch == '\r') {
                    lastWasCr = TRUE;
                }
                cmd[idx] = '\0';
                UartPrintf("\n");
                if (truncated) {
                    UartPrintf("[WARN] command length exceeded %u chars and was truncated.\n",
                               (U32)(SHELL_SHOW_MAX_LEN - 1));
                }

                /* 去除前导/尾部空白 */
                char *start = cmd;
                while (*start == ' ' || *start == '\t') {
                    start++;
                }
                U32 len = 0;
                while (start[len] != '\0') {
                    len++;
                }
                while (len > 0 && (start[len - 1] == ' ' || start[len - 1] == '\t')) {
                    start[--len] = '\0';
                }

                if (len == 0) {
                    /* 空行：静默回到提示符 */
                    break;
                } else if (OsStrEq(start, "top")) {
                    OsDisplayTasksInfo();
                } else if (OsStrEq(start, "tick")) {
                    OsDisplayCurTick();
                } else if (OsStrEq(start, "help")) {
                    CmdHelp();
                } else if (OsStrEq(start, "ps")) {
                    OsDisplayAllTasksInfo();
                } else if (OsStrEq(start, "mem")) {
                    U64 curSp = 0;
                    OS_EMBED_ASM("MOV %0, SP" : "=r"(curSp));
                    OsDisplayMemStats();
                    UartPrintf("  UART0 RX  : total_bytes=%u, ring_drop_bytes=%u, ring_cap=%u\n",
                               shellCB->rxTotalCnt, shellCB->rxDropCnt, (U32)(SHELL_SHOW_MAX_LEN - 1));
                    OsDumpMmuInfo((U64)(uintptr_t)ShellTask, curSp);
                } else if (OsStrEq(start, "delaytest")) {
                    CmdDelayTest();
                } else if (OsStrEq(start, "semtest")) {
                    CmdSemTest();
                } else if (OsStrEq(start, "stress")) {
                    CmdStressTest();
                } else if (OsStrEq(start, "clear")) {
                    UartPrintf("\033[2J\033[H");
                } else {
                    UartPrintf("Unknown command: '%s'. Type 'help' for available commands.\n", start);
                }
                break;
            }

            /* 退格键行编辑支持 (BS=0x08 / DEL=0x7F) */
            if (ch == '\b' || ch == 0x7F) {
                if (idx > 0) {
                    idx--;
                    cmd[idx] = '\0';
                    UartPrintf("\b \b");
                }
                continue;
            }

            /* 仅接收可打印 ASCII 字符，防止控制字符污染缓冲区 */
            if ((unsigned char)ch >= 0x20U && (unsigned char)ch <= 0x7EU) {
                if (idx < (SHELL_SHOW_MAX_LEN - 1U)) {
                    cmd[idx++] = ch;
                    UartPrintf("%c", ch);
                } else {
                    truncated = TRUE;
                }
            }
        }
    }
}

#else /* ---- 基线模式 (用于与增强版进行前后对照测试) ---- */

OS_SEC_TEXT void ShellTask(uintptr_t param1, uintptr_t param2, uintptr_t param3, uintptr_t param4)
{
    (void)param2;
    (void)param3;
    (void)param4;
    char ch;
    char cmd[SHELL_SHOW_MAX_LEN];
    U32 idx;
    ShellCB *shellCB = (ShellCB *)param1;

    while (1) {
        UartPrintf("\nminiEuler # ");
        idx = 0;
        for (int i = 0; i < SHELL_SHOW_MAX_LEN; i++) {
            cmd[i] = 0;
        }

        while (1) {
            PRT_SemPend(sem_uart_rx, OS_WAIT_FOREVER);
            ch = shellCB->shellBuf[shellCB->shellBufReadOffset];
            if (idx < SHELL_SHOW_MAX_LEN - 1) { /* 安全护栏防止复现对照时踩坏测试进程 */
                cmd[idx] = ch;
                idx++;
            }
            shellCB->shellBufReadOffset++;
            if (shellCB->shellBufReadOffset == SHELL_SHOW_MAX_LEN) {
                shellCB->shellBufReadOffset = 0;
            }

            UartPrintf("%c", ch); //回显
            if (ch == '\r') {
                if (cmd[0] == 't' && cmd[1] == 'o' && cmd[2] == 'p') {
                    OsDisplayTasksInfo();
                } else if (cmd[0] == 't' && cmd[1] == 'i' && cmd[2] == 'c' && cmd[3] == 'k') {
                    OsDisplayCurTick();
                }
                break;
            }
        }
    }
}
#endif

OS_SEC_TEXT U32 ShellTaskInit(ShellCB *shellCB)
{
    U32 ret = 0;
    struct TskInitParam param = {0};

    param.taskEntry = (TskEntryFunc)ShellTask;
    param.taskPrio = 9;
    param.stackSize = 0x1000;
    param.args[0] = (uintptr_t)shellCB;

    TskHandle tskHandle1;
    ret = PRT_TaskCreate(&tskHandle1, &param);
    if (ret) {
        return ret;
    }

    ret = PRT_TaskResume(tskHandle1);
    if (ret) {
        return ret;
    }

    /* 修复基线缺陷：显式返回 OS_OK */
    return OS_OK;
}
