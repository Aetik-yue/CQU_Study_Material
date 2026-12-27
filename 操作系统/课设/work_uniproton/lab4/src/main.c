#include "prt_typedef.h"

extern U32 PRT_Printf(const char *format, ...);
extern void PRT_UartInit(void);

#define UART_REG_WRITE(value, addr)  (*(volatile U32 *)((uintptr_t)addr) = (U32)value)

const char Test_SVC_str[29] = "Hello, my first system call!";

S32 main(void)
{
    PRT_UartInit();

    PRT_Printf("            _       _ _____      _             _             _   _ _   _ _   _           \n");
    PRT_Printf("  _ __ ___ (_)_ __ (_) ____|   _| | ___ _ __  | |__  _   _  | | | | \\ | | | | | ___ _ __ \n");
    PRT_Printf(" | '_ ` _ \\| | '_ \\| |  _|| | | | |/ _ \\ '__| | '_ \\| | | | | |_| |  \\| | | | |/ _ \\ '__|\n");
    PRT_Printf(" | | | | | | | | | | | |__| |_| | |  __/ |    | |_) | |_| | |  _  | |\\  | |_| |  __/ |   \n");
    PRT_Printf(" |_| |_| |_|_|_| |_|_|_____\\__,_|_|\\___|_|    |_.__/ \\__, | |_| |_|_| \\_|\\___/ \\___|_|   \n");
    PRT_Printf("                                                     |___/                               \n");

    // PRT_Printf("ctr-a h: print help of qemu emulator. ctr-a x: quit emulator.\n\n");


    // 回到异常 EL0 级别，模拟系统调用，查看异常的处理，了解系统调用实现机制。
    // 《Bare-metal Boot Code for ARMv8-A Processors》
    PRT_Printf("=== [Lab4 SVC Test: Known (x8=1) & Unknown (x8=99)] ===\n");
    PRT_Printf("[PRE-EL0] &Test_SVC_str = 0x%lx\n", (unsigned long)&Test_SVC_str[0]);
    OS_EMBED_ASM(
        "MOV    X1, #0b00000\n"    // Determine the EL0 Execution state (AArch64 EL0t).
        "MSR    SPSR_EL1, X1\n"
        "ADR    x1, EL0Entry\n"    // Points to the first instruction of EL0 code
        "MSR    ELR_EL1, X1\n"
        "eret\n"                   // 返回到 EL0 级别
        "EL0Entry:\n"
        "MOV    x0, %0\n"          // 参数 1: 字符串地址
        "MOV    x8, #1\n"          // syscall number = 1 (已知调用)
        "SVC    #0\n"              // 触发同步异常进入 EL1 (VBAR+0x400, vecId=8)
        "MOV    x9, x0\n"          // 保存第 1 次系统调用返回值 (0)
        "MOV    x0, %1\n"          // 参数 1: 64位测试魔数，验证不截断
        "MOV    x8, #99\n"         // syscall number = 99 (未知调用)
        "SVC    #0x12\n"           // 带非零 imm16=0x12，验证 ISS=0x12 而调用号由 x8 传递
        "B      .\n"               // 演示结束进入原地循环（EL0 栈未单独配置）
        :: "r"(&Test_SVC_str[0]), "r"(0x123456789abcde00UL)
        : "x0", "x1", "x8", "x9"
    );


    // 在 EL1 级别上模拟系统调用
    // OS_EMBED_ASM("SVC 0");
    return 0;

}