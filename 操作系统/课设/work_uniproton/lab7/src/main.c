#include "prt_typedef.h"
#include "prt_tick.h"
#include "prt_task.h"
#include "prt_sem.h"
#include "cpu_config.h"
#include "prt_gic_external.h"

extern U32 PRT_Printf(const char *format, ...);
extern void PRT_UartInit(void);
extern void CoreTimerInit(void);
extern U32 OsHwiInit(void);
extern U32 OsActivate(void);
extern U32 OsTskInit(void);
extern U32 OsSemInit(void);


static SemHandle sem_sync;
static SemHandle sem_del_test;

#ifndef LAB7_INIT_COUNT
#define LAB7_INIT_COUNT 0
#endif

void Test1TaskEntry()
{
    U32 cntVal = 0;
    U32 ret;

    PRT_SemGetCount(sem_sync, &cntVal);
    PRT_Printf("[E3-PRE-V] task1(prio=35) before Post: sem_cnt=%u\n", cntVal);
    ret = PRT_SemPost(sem_sync);
    PRT_SemGetCount(sem_sync, &cntVal);
    PRT_Printf("[E5-POST-V] task1(prio=35) after Post: ret=0x%x, sem_cnt=%u\n", ret, cntVal);

    U32 cnt = 5;
    while (cnt > 0) {
        PRT_Printf("task 1 run ... (rem=%u)\n", cnt);
        cnt--;
    }
    PRT_Printf("[DONE] task1 finished\n");
}

void Test2TaskEntry()
{
    U32 cntVal = 0;
    U32 ret;

    PRT_SemGetCount(sem_sync, &cntVal);
    PRT_Printf("[E1-PRE-P] task2(prio=30) before Pend(FOREVER): sem_cnt=%u\n", cntVal);
    ret = PRT_SemPend(sem_sync, OS_WAIT_FOREVER);
    PRT_SemGetCount(sem_sync, &cntVal);
    PRT_Printf("[E4-POST-P] task2(prio=30) resumed from Pend: ret=0x%x, sem_cnt=%u\n", ret, cntVal);

    U32 cnt = 5;
    while (cnt > 0) {
        PRT_Printf("task 2 run ... (rem=%u)\n", cnt);
        cnt--;
    }
    PRT_Printf("[DONE] task2 finished\n");
}

void WaiterForDelTest()
{
    PRT_Printf("[DEL-WAITER] prio=38 entering Pend on sem_del_test=%u\n", sem_del_test);
    U32 ret = PRT_SemPend(sem_del_test, OS_WAIT_FOREVER);
    PRT_Printf("[DEL-WAITER] awakened from sem_del_test: ret=0x%x\n", ret);
}

void BoundaryTestTaskEntry()
{
    U32 ret;
    SemHandle h1, h2;

    PRT_Printf("\n=== [Lab7 Boundary, Error Path & Delete/Reuse Tests] ===\n");

    /* 1. 创建初始计数为 0 的临时信号量 */
    ret = PRT_SemCreate(0, &sem_del_test);
    PRT_Printf("[B1-CREATE] sem_del_test=%u ret=0x%x\n", sem_del_test, ret);

    /* 2. timeout=0 且 count=0 的非阻塞失败 */
    ret = PRT_SemPend(sem_del_test, OS_NO_WAIT);
    PRT_Printf("[B2-NOWAIT] Pend(timeout=0) ret=0x%x (expected OS_ERRNO_SEM_UNAVAILABLE=0x%x)\n",
               ret, OS_ERRNO_SEM_UNAVAILABLE);

    /* 3. 有限超时拒绝且不破坏当前任务运行队列 */
    ret = PRT_SemPend(sem_del_test, 10);
    PRT_Printf("[B3-FINITE-TO] Pend(timeout=10) ret=0x%x (expected OS_ERRNO_SEM_FUNC_NOT_SUPPORT=0x%x), task still running OK\n",
               ret, OS_ERRNO_SEM_FUNC_NOT_SUPPORT);

    /* 4. 明显越界的非法句柄测试 */
    ret = PRT_SemPend((SemHandle)0xFFFF, OS_NO_WAIT);
    PRT_Printf("[B4-INVALID-HDL] Pend(0xFFFF) ret=0x%x (expected OS_ERRNO_SEM_INVALID=0x%x)\n",
               ret, OS_ERRNO_SEM_INVALID);

    /* 5. 有等待者时拒绝删除 -> Post 唤醒 -> 删除成功 -> 删除后访问报错 -> 重新创建验证复用 */
    struct TskInitParam wp = {0};
    wp.taskEntry = (TskEntryFunc)WaiterForDelTest;
    wp.taskPrio = 38; /* 高于本测试任务 (40)，Resume 后立刻抢占并阻塞于 sem_del_test */
    wp.stackSize = 0x1000;
    TskHandle waiterPid;
    PRT_TaskCreate(&waiterPid, &wp);
    PRT_TaskResume(waiterPid);

    ret = PRT_SemDelete(sem_del_test);
    PRT_Printf("[B5-DEL-BUSY] Delete with waiter ret=0x%x (expected OS_ERRNO_SEM_PENDED=0x%x)\n",
               ret, OS_ERRNO_SEM_PENDED);

    /* 唤醒等待者（优先级 38 会抢占并结束） */
    PRT_SemPost(sem_del_test);

    ret = PRT_SemDelete(sem_del_test);
    PRT_Printf("[B6-DEL-OK] Delete after waiter woke ret=0x%x (expected 0x0)\n", ret);

    ret = PRT_SemPost(sem_del_test);
    PRT_Printf("[B7-POST-AFTER-DEL] Post deleted sem ret=0x%x (expected OS_ERRNO_SEM_INVALID=0x%x)\n",
               ret, OS_ERRNO_SEM_INVALID);

    h1 = sem_del_test;
    ret = PRT_SemCreate(1, &h2);
    PRT_Printf("[B8-REUSE] Create after delete -> new handle=%u (old=%u, ret=0x%x)\n", h2, h1, ret);
    PRT_SemDelete(h2);
    PRT_Printf("=== [Lab7 All Tests Done] ===\n");
}

S32 main(void)
{

    // 初始化GIC
    OsGicConfigRegister((uintptr_t)OS_GIC_BASE_ADDR, (uintptr_t)OS_GICR_OFFSET, (uintptr_t)OS_GICR_STRIDE);
    OsHwiInit();

    // OsGicClearInt(TEST_CLK_INT); // 清除中断
    OsGicEnableInt(TEST_CLK_INT);

    // 启用Timer
    CoreTimerInit();
    // 任务系统初始化
    OsTskInit();
    OsSemInit(); // 参见demos/ascend310b/config/prt_config.c 系统初始化注册表

    PRT_UartInit();

    PRT_Printf("            _       _ _____      _             _             _   _ _   _ _   _           \n");
    PRT_Printf("  _ __ ___ (_)_ __ (_) ____|   _| | ___ _ __  | |__  _   _  | | | | \\ | | | | | ___ _ __ \n");
    PRT_Printf(" | '_ ` _ \\| | '_ \\| |  _|| | | | |/ _ \\ '__| | '_ \\| | | | | |_| |  \\| | | | |/ _ \\ '__|\n");
    PRT_Printf(" | | | | | | | | | | | |__| |_| | |  __/ |    | |_) | |_| | |  _  | |\\  | |_| |  __/ |   \n");
    PRT_Printf(" |_| |_| |_|_|_| |_|_|_____\\__,_|_|\\___|_|    |_.__/ \\__, | |_| |_|_| \\_|\\___/ \\___|_|   \n");
    PRT_Printf("                                                     |___/                               \n");

    // PRT_Printf("ctr-a h: print help of qemu emulator. ctr-a x: quit emulator.\n\n");

    PRT_Printf("=== [Lab7 Semaphore Sync Test: init_count=%u] ===\n", (U32)LAB7_INIT_COUNT);

    U32 ret;
    ret = PRT_SemCreate(LAB7_INIT_COUNT, &sem_sync);
    if (ret != OS_OK) {
        PRT_Printf("failed to create synchronization sem\n");
        return 1;
    }

    struct TskInitParam param = {0};

    // task 1 (prio 35)
    param.stackAddr = 0;
    param.taskEntry = (TskEntryFunc)Test1TaskEntry;
    param.taskPrio = 35;
    param.stackSize = 0x1000;

    TskHandle tskHandle1;
    ret = PRT_TaskCreate(&tskHandle1, &param);
    if (ret) {
        return ret;
    }
    ret = PRT_TaskResume(tskHandle1);
    if (ret) {
        return ret;
    }

    // task 2 (prio 30)
    param.stackAddr = 0;
    param.taskEntry = (TskEntryFunc)Test2TaskEntry;
    param.taskPrio = 30;
    param.stackSize = 0x1000;

    TskHandle tskHandle2;
    ret = PRT_TaskCreate(&tskHandle2, &param);
    if (ret) {
        return ret;
    }
    ret = PRT_TaskResume(tskHandle2);
    if (ret) {
        return ret;
    }

    // task 3: 独立边界/错误路径/删除复用测试任务 (prio 40, 在 task1/task2 后执行)
    param.stackAddr = 0;
    param.taskEntry = (TskEntryFunc)BoundaryTestTaskEntry;
    param.taskPrio = 40;
    param.stackSize = 0x1000;

    TskHandle tskHandle3;
    ret = PRT_TaskCreate(&tskHandle3, &param);
    if (ret) {
        return ret;
    }
    ret = PRT_TaskResume(tskHandle3);
    if (ret) {
        return ret;
    }

    // 启动调度
    OsActivate();

    // while(1);
    return 0;

}