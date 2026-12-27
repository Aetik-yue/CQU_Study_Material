#include "prt_typedef.h"
#include "prt_shell.h"
#include "prt_tick.h"
#include "prt_task.h"
#include "prt_sem.h"
#include "cpu_config.h"
#include "prt_gic_external.h"

extern U32 PRT_Printf(const char *format, ...);
extern void PRT_UartInit(void);
extern void UartPutChar(unsigned char ch);
extern void CoreTimerInit(void);
extern U32 OsHwiInit(void);
extern U32 OsActivate(void);
extern U32 OsTskInit(void);
extern U32 OsSemInit(void);
extern U32 ShellTaskInit(ShellCB *shellCB);
extern U32 PRT_UartInterruptInit(void);
#ifdef LAB10_ENHANCED
extern void OsDumpMmuInfo(U64 codeVa, U64 stackVa);
#endif

ShellCB g_shellCB;

S32 main(void)
{
    U32 ret;

    // 初始化 GICv3
    OsGicConfigRegister((uintptr_t)OS_GIC_BASE_ADDR, (uintptr_t)OS_GICR_OFFSET, (uintptr_t)OS_GICR_STRIDE);
    ret = OsHwiInit();
    if (ret != OS_OK) {
        return (S32)ret;
    }

    OsGicSetPriority(TEST_CLK_INT, 0);
    OsGicEnableInt(TEST_CLK_INT);

    // 启用 Timer
    CoreTimerInit();

    // 任务与信号量系统初始化
    ret = OsTskInit();
    if (ret != OS_OK) {
        return (S32)ret;
    }
    ret = OsSemInit();
    if (ret != OS_OK) {
        return (S32)ret;
    }

    PRT_UartInit();
    ret = PRT_UartInterruptInit();
    if (ret != OS_OK) {
        PRT_Printf("PRT_UartInterruptInit failed: 0x%x\n", ret);
        return (S32)ret;
    }

    PRT_Printf("            _       _ _____      _             _             _   _ _   _ _   _           \n");
    PRT_Printf("  _ __ ___ (_)_ __ (_) ____|   _| | ___ _ __  | |__  _   _  | | | | \\ | | | | | ___ _ __ \n");
    PRT_Printf(" | '_ ` _ \\| | '_ \\| |  _|| | | | |/ _ \\ '__| | '_ \\| | | | | |_| |  \\| | | | |/ _ \\ '__|\n");
    PRT_Printf(" | | | | | | | | | | | |__| |_| | |  __/ |    | |_) | |_| | |  _  | |\\  | |_| |  __/ |   \n");
    PRT_Printf(" |_| |_| |_|_|_| |_|_|_____\\__,_|_|\\___|_|    |_.__/ \\__, | |_| |_|_| \\_|\\___/ \\___|_|   \n");
    PRT_Printf("                                                     |___/                               \n");

#ifdef LAB10_ENHANCED
    U64 sctlr = 0;
    OS_EMBED_ASM("MRS %0, SCTLR_EL1" : "=r"(sctlr));
    PRT_Printf("[miniEuler-QEMU Enhanced] MMU=%u D-Cache=%u I-Cache=%u | PL011=0x%x IRQ=%u | Type 'help'\n",
               (U32)(sctlr & 1U), (U32)((sctlr >> 2) & 1U), (U32)((sctlr >> 12) & 1U),
               (U32)UART_BASE_ADDR, (U32)UART_INT_NUM);
#else
    U64 sctlr = 0;
    OS_EMBED_ASM("MRS %0, SCTLR_EL1" : "=r"(sctlr));
    PRT_Printf("[miniEuler-QEMU Baseline] MMU=%u D-Cache=%u I-Cache=%u | PL011=0x%x IRQ=%u\n",
               (U32)(sctlr & 1U), (U32)((sctlr >> 2) & 1U), (U32)((sctlr >> 12) & 1U),
               (U32)UART_BASE_ADDR, (U32)UART_INT_NUM);
#endif

    ret = ShellTaskInit(&g_shellCB);
    if (ret != OS_OK) {
        PRT_Printf("ShellTaskInit failed: 0x%x\n", ret);
        return (S32)ret;
    }

    // 启动调度
    OsActivate();
    return 0;
}