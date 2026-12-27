#include "prt_typedef.h"
#include "prt_tick.h"
#include "prt_config.h"
#include "cpu_config.h"
#include "prt_gic_external.h"

extern U32 PRT_Printf(const char *format, ...);
extern void PRT_UartInit(void);
extern void CoreTimerInit(void);
extern U32 OsHwiInit(void);
extern U64 g_timerFrequency;

static inline U64 ReadCntPct(void)
{
    U64 cnt;
    OS_EMBED_ASM("ISB\n MRS %0, CNTPCT_EL0" : "=r"(cnt) : : "memory");
    return cnt;
}

U64 delay_time = 10000;

S32 main(void)
{
    // 初始化 GICv3
    OsGicConfigRegister((uintptr_t)OS_GIC_BASE_ADDR, (uintptr_t)OS_GICR_OFFSET, (uintptr_t)OS_GICR_STRIDE);
    OsHwiInit();
    OsGicSetPriority(TEST_CLK_INT, 0);
    OsGicEnableInt(TEST_CLK_INT);

    // 启用 ARM Generic Physical Timer (EL1 Non-Secure, PPI 30)
    CoreTimerInit();

    PRT_UartInit();

    PRT_Printf("            _       _ _____      _             _             _   _ _   _ _   _           \n");
    PRT_Printf("  _ __ ___ (_)_ __ (_) ____|   _| | ___ _ __  | |__  _   _  | | | | \\ | | | | | ___ _ __ \n");
    PRT_Printf(" | '_ ` _ \\| | '_ \\| |  _|| | | | |/ _ \\ '__| | '_ \\| | | | | |_| |  \\| | | | |/ _ \\ '__|\n");
    PRT_Printf(" | | | | | | | | | | | |__| |_| | |  __/ |    | |_) | |_| | |  _  | |\\  | |_| |  __/ |   \n");
    PRT_Printf(" |_| |_| |_|_|_| |_|_|_____\\__,_|_|\\___|_|    |_.__/ \\__, | |_| |_|_| \\_|\\___/ \\___|_|   \n");
    PRT_Printf("                                                     |___/                               \n");

    U64 reload = g_timerFrequency / OS_TICK_PER_SECOND;
    PRT_Printf("=== [Lab5 Timer & Tick Verification] ===\n");
    PRT_Printf("[CFG] CNTFRQ_EL0=%lu Hz, OS_TICK_PER_SECOND=%u Hz, reload_cycle=%lu\n",
               (unsigned long)g_timerFrequency, (U32)OS_TICK_PER_SECOND, (unsigned long)reload);

    /* 1. 基线 10 次采样（修正为 U64 宽度，附带独立硬件计数器 CNTPCT_EL0 基准） */
    U64 cnt0 = ReadCntPct();
    U64 prev_tick = 0;
    for (int i = 0; i < 10; i++) {
        U64 tick = PRT_TickGetCount();
        U64 cnt = ReadCntPct();
        U64 elapsed_us = ((cnt - cnt0) * 1000000ULL) / g_timerFrequency;
        PRT_Printf("[%d] current tick=%lu (delta=%lu), hw_elapsed=%lu us\n",
                   i, (unsigned long)tick, (unsigned long)(tick - prev_tick), (unsigned long)elapsed_us);
        prev_tick = tick;

        /* 忙等待（不精确定时，验证相邻采样不回退） */
        volatile int spin = 200000;
        while (spin > 0) {
            PRT_TickGetCount();
            spin--;
        }
    }

    /* 2. 独立硬件时钟基准对照：等待精确 500 ms (CNTPCT_EL0 增量 = CNTFRQ_EL0 / 2) */
    U64 win_start_cnt = ReadCntPct();
    U64 win_start_tick = PRT_TickGetCount();
    U64 target_cnt = win_start_cnt + (g_timerFrequency / 2ULL); /* 500 ms */
    while (ReadCntPct() < target_cnt) {
        /* wait using independent hardware counter CNTPCT_EL0 without UART I/O */
    }
    U64 win_end_cnt = ReadCntPct();
    U64 win_end_tick = PRT_TickGetCount();
    U64 win_us = ((win_end_cnt - win_start_cnt) * 1000000ULL) / g_timerFrequency;
    U64 dtick = win_end_tick - win_start_tick;
    U64 expected_ticks = ((U64)OS_TICK_PER_SECOND) / 2ULL;

    PRT_Printf("[BENCH-500MS] hw_window=%lu us, start_tick=%lu, end_tick=%lu, delta_tick=%lu, expected=%lu\n",
               (unsigned long)win_us, (unsigned long)win_start_tick,
               (unsigned long)win_end_tick, (unsigned long)dtick, (unsigned long)expected_ticks);
    PRT_Printf("=== [Lab5 Done] ===\n");

    while (1) {
        OS_EMBED_ASM("wfi");
    }
    return 0;
}