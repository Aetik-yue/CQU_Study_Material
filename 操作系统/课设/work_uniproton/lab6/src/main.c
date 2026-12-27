#include "prt_typedef.h"
#include "prt_tick.h"
#include "prt_task.h"
#include "cpu_config.h"
#include "prt_gic_external.h"

extern U32 PRT_Printf(const char *format, ...);
extern void PRT_UartInit(void);
extern void CoreTimerInit(void);
extern U32 OsHwiInit(void);
extern U32 OsActivate(void);
extern U32 OsTskInit(void);

void Test1TaskEntry()
{
    PRT_Printf("[RUN] task1 entered (tick=%lu)\n", (unsigned long)PRT_TickGetCount());

    U32 cnt = 10;
    while (cnt > 0) {
        PRT_Printf("task 1 run ... (rem=%u)\n", cnt);
        cnt--;
    }
    PRT_Printf("[DONE] task1 returning -> OsTaskExit\n");
}

void Test2TaskEntry()
{
    PRT_Printf("[RUN] task2 entered (tick=%lu)\n", (unsigned long)PRT_TickGetCount());

    U32 cnt = 10;
    while (cnt > 0) {
        PRT_Printf("task 2 run ... (rem=%u)\n", cnt);
        cnt--;
    }
    PRT_Printf("[DONE] task2 returning -> OsTaskExit\n");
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

    PRT_UartInit();

    PRT_Printf("            _       _ _____      _             _             _   _ _   _ _   _           \n");
    PRT_Printf("  _ __ ___ (_)_ __ (_) ____|   _| | ___ _ __  | |__  _   _  | | | | \\ | | | | | ___ _ __ \n");
    PRT_Printf(" | '_ ` _ \\| | '_ \\| |  _|| | | | |/ _ \\ '__| | '_ \\| | | | | |_| |  \\| | | | |/ _ \\ '__|\n");
    PRT_Printf(" | | | | | | | | | | | |__| |_| | |  __/ |    | |_) | |_| | |  _  | |\\  | |_| |  __/ |   \n");
    PRT_Printf(" |_| |_| |_|_|_| |_|_|_____\\__,_|_|\\___|_|    |_.__/ \\__, | |_| |_|_| \\_|\\___/ \\___|_|   \n");
    PRT_Printf("                                                     |___/                               \n");

    // PRT_Printf("ctr-a h: print help of qemu emulator. ctr-a x: quit emulator.\n\n");

    U32 ret;
    struct TskInitParam param = {0};

#ifdef LAB6_SWAP_PRIO
    const U16 prio1 = 35;
    const U16 prio2 = 30;
    const char *mode_str = "SWAPPED (task1=35, task2=30)";
#elif defined(LAB6_EQUAL_PRIO)
    const U16 prio1 = 30;
    const U16 prio2 = 30;
    const char *mode_str = "EQUAL (task1=30, task2=30, no RR timeslice)";
#else
    const U16 prio1 = 30;
    const U16 prio2 = 35;
    const char *mode_str = "BASELINE (task1=30, task2=35)";
#endif
    PRT_Printf("=== [Lab6 Priority Scheduling: %s] ===\n", mode_str);

    // task 1
    param.stackAddr = 0;
    param.taskEntry = (TskEntryFunc)Test1TaskEntry;
    param.taskPrio = prio1;
    param.stackSize = 0x1000; //固定4096，参见prt_task_init.c的OsMemAllocAlign

    TskHandle tskHandle1;
    ret = PRT_TaskCreate(&tskHandle1, &param);
    PRT_Printf("[CREATE] task1 pid=%u prio=%u ret=%u (SUSPEND|INUSE)\n", tskHandle1, prio1, ret);
    if (ret) {
        return ret;
    }

    ret = PRT_TaskResume(tskHandle1);
    PRT_Printf("[RESUME] task1 pid=%u ret=%u (READY)\n", tskHandle1, ret);
    if (ret) {
        return ret;
    }

    // task 2
    param.stackAddr = 0;
    param.taskEntry = (TskEntryFunc)Test2TaskEntry;
    param.taskPrio = prio2;
    param.stackSize = 0x1000; //固定4096，参见prt_task_init.c的OsMemAllocAlign

    TskHandle tskHandle2;
    ret = PRT_TaskCreate(&tskHandle2, &param);
    PRT_Printf("[CREATE] task2 pid=%u prio=%u ret=%u (SUSPEND|INUSE)\n", tskHandle2, prio2, ret);
    if (ret) {
        return ret;
    }

    ret = PRT_TaskResume(tskHandle2);
    PRT_Printf("[RESUME] task2 pid=%u ret=%u (READY)\n", tskHandle2, ret);
    if (ret) {
        return ret;
    }

    PRT_Printf("[ACTIVATE] calling OsActivate() -> OsFirstTimeSwitch\n");
    // 启动调度
    OsActivate();

    // while(1);
    return 0;

}